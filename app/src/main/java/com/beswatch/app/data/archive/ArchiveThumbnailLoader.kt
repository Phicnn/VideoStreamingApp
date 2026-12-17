package com.beswatch.app.data.archive

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI

internal class ArchiveThumbnailLoader(
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    private var openEpisodeConnection: (URI, () -> Boolean) -> HttpURLConnection =
        { uri, live -> openArtworkConnection(uri, live) }

    internal constructor(
        episodeConnection: (URI, () -> Boolean) -> HttpURLConnection,
        legacyConnection: (URL) -> HttpURLConnection,
    ) : this(legacyConnection) {
        openEpisodeConnection = episodeConnection
    }
    private val requests = Semaphore(2)
    private val cache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    suspend fun load(identifier: String): Bitmap? {
        if (!ArchiveSource.validIdentifier(identifier)) return null
        return loadImage("archive:$identifier", URL("https://archive.org/services/img/$identifier"), false, true)
    }

    suspend fun loadUrl(value: String, sameOriginOnly: Boolean = false): Bitmap? {
        val safe = SubmittedUrlHistoryStore.validUrl(value) ?: return null
        return loadImage("url:$sameOriginOnly:$safe", artworkUrl(URI(safe)).toURL(), true, sameOriginOnly)
    }

    suspend fun loadEpisode(request: EpisodeArtworkPolicy.Request): Bitmap? {
        if (!request.admitted()) return null
        val uri = EpisodeArtworkPolicy.publicUrl(request.url) ?: return null
        return loadImage(request.cacheKey, uri.toURL(), true, false, request)
            ?.takeIf { request.admitted() }
    }

    private fun artworkUrl(original: URI): URI {
        // fanart.tv documents /bigpreview/ as the same upload's 400px preview.
        // Use it within our unchanged byte/pixel budgets, not a proxy or a metadata replacement.
        // https://github.com/fanart-tv/fanart.tv-api#image-previews
        if (!original.scheme.equals("https", true) || !original.host.equals("assets.fanart.tv", true) ||
            original.port !in listOf(-1, 443) || original.rawQuery != null || original.rawFragment != null ||
            !FANART_IMAGE.matches(original.rawPath.orEmpty())) return original
        return URI(original.toString().replaceFirst("/fanart/", "/bigpreview/"))
    }

    private suspend fun loadImage(
        key: String, url: URL, redirects: Boolean, sameOriginOnly: Boolean,
        episode: EpisodeArtworkPolicy.Request? = null,
    ): Bitmap? {
        fun admitted() = episode?.admitted() != false
        if (!admitted()) return null
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            requests.withPermit {
                if (!admitted()) return@withPermit null
                cache.get(key)?.let { return@withPermit it }
                try {
                    withTimeout(12_000) {
                        val result = fetch(url, redirects, sameOriginOnly, episode) ?: return@withTimeout null
                        currentCoroutineContext().ensureActive()
                        if (!admitted()) return@withTimeout null
                        val bitmap = decode(result.bytes, result.mime) ?: return@withTimeout null
                        currentCoroutineContext().ensureActive()
                        if (!admitted()) return@withTimeout null
                        cache.put(key, bitmap)
                        bitmap
                    }
                } catch (_: TimeoutCancellationException) {
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private class ImageBytes(val bytes: ByteArray, val mime: String?)

    private suspend fun fetch(
        url: URL, redirects: Boolean, sameOriginOnly: Boolean, episode: EpisodeArtworkPolicy.Request?,
    ): ImageBytes? {
        var current = url.toURI()
        repeat(if (redirects) 6 else 1) { hop ->
            var next: URI? = null
            val bytes = coroutineScope {
                currentCoroutineContext().ensureActive()
                if (episode?.admitted() == false) return@coroutineScope null
                val connection = if (episode == null) openConnection(current.toURL())
                    else openEpisodeConnection(current, episode::admitted)
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("Accept", "image/*")
                connection.setRequestProperty("User-Agent", "BESWatch/1.0 (Android)")
                val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                    try { awaitCancellation() } finally { runCatching { connection.disconnect() } }
                }
                try {
                    currentCoroutineContext().ensureActive()
                    val status = connection.responseCode
                    if (redirects && status in listOf(301, 302, 303, 307, 308)) {
                        if (hop == 5) return@coroutineScope null
                        val location = connection.getHeaderField("Location") ?: return@coroutineScope null
                        val target = runCatching { current.resolve(location) }.getOrNull() ?: return@coroutineScope null
                        if (episode != null) {
                            // A redirect gets its OWN query only, never the source query/credentials.
                            next = EpisodeArtworkPolicy.publicUrl(target.toString()) ?: return@coroutineScope null
                            return@coroutineScope null
                        }
                        val safe = SubmittedUrlHistoryStore.validUrl(target.toString()) ?: return@coroutineScope null
                        val uri = URI(safe)
                        if (current.scheme.equals("https", true) && uri.scheme.equals("http", true)) return@coroutineScope null
                        if (sameOriginOnly && (!uri.scheme.equals(url.protocol, true) || !uri.host.equals(url.host, true) ||
                            (if (uri.port == -1) uri.toURL().defaultPort else uri.port) != (if (url.port == -1) url.defaultPort else url.port))) return@coroutineScope null
                        next = uri
                        return@coroutineScope null
                    }
                    if (status != HttpURLConnection.HTTP_OK || connection.contentLengthLong > MAX_BYTES) return@coroutineScope null
                    val mime = if (episode == null) null else connection.contentType
                        ?.substringBefore(';')?.trim()?.lowercase()
                    if (episode != null && mime !in setOf("image/jpeg", "image/png")) return@coroutineScope null
                    val bytes = ByteArrayOutputStream()
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (bytes.size() + count > MAX_BYTES) return@coroutineScope null
                            bytes.write(buffer, 0, count)
                        }
                    }
                    ImageBytes(bytes.toByteArray(), mime)
                } finally {
                    cancellation.cancel()
                    runCatching { connection.disconnect() }
                }
            }
            current = next ?: return bytes
        }
        return null
    }

    internal fun decode(bytes: ByteArray, requiredMime: String? = null): Bitmap? {
        if (bytes.size > MAX_BYTES) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (requiredMime != null && (bounds.outMimeType != requiredMime ||
                !matchesFormat(bytes, requiredMime))) return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
            bounds.outWidth.toLong() * bounds.outHeight > MAX_SOURCE_PIXELS) return null
        var sample = 1
        while ((bounds.outWidth + sample - 1) / sample > MAX_EDGE || (bounds.outHeight + sample - 1) / sample > MAX_EDGE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        if (bitmap.width > MAX_EDGE || bitmap.height > MAX_EDGE || bitmap.allocationByteCount > MAX_EDGE * MAX_EDGE * 4) {
            bitmap.recycle()
            return null
        }
        return bitmap
    }

    private fun matchesFormat(bytes: ByteArray, mime: String): Boolean = when (mime) {
        "image/jpeg" -> bytes.size >= 3 && bytes[0] == 0xff.toByte() &&
            bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte()
        "image/png" -> bytes.size >= 8 && bytes.copyOfRange(0, 8)
            .contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 13, 10, 26, 10))
        else -> false
    }

    private companion object {
        val FANART_IMAGE = Regex("/fanart/[A-Za-z0-9_-]+\\.(jpg|jpeg|png|webp)")
        const val MAX_BYTES = 512 * 1024
        const val MAX_SOURCE_PIXELS = 20_000_000L
        const val MAX_EDGE = 512
    }
}
