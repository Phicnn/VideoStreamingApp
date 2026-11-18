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
        return loadImage("url:$sameOriginOnly:$safe", URI(safe).toURL(), true, sameOriginOnly)
    }

    private suspend fun loadImage(key: String, url: URL, redirects: Boolean, sameOriginOnly: Boolean): Bitmap? {
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            requests.withPermit {
                cache.get(key)?.let { return@withPermit it }
                try {
                    withTimeout(12_000) {
                        val bytes = fetch(url, redirects, sameOriginOnly) ?: return@withTimeout null
                        currentCoroutineContext().ensureActive()
                        val bitmap = decode(bytes) ?: return@withTimeout null
                        currentCoroutineContext().ensureActive()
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

    private suspend fun fetch(url: URL, redirects: Boolean, sameOriginOnly: Boolean): ByteArray? {
        var current = url.toURI()
        repeat(if (redirects) 6 else 1) { hop ->
            var next: URI? = null
            val bytes = coroutineScope {
                currentCoroutineContext().ensureActive()
                val connection = openConnection(current.toURL())
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("Accept", "image/*")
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
                        val safe = SubmittedUrlHistoryStore.validUrl(target.toString()) ?: return@coroutineScope null
                        val uri = URI(safe)
                        if (current.scheme.equals("https", true) && uri.scheme.equals("http", true)) return@coroutineScope null
                        if (sameOriginOnly && (!uri.scheme.equals(url.protocol, true) || !uri.host.equals(url.host, true) ||
                            (if (uri.port == -1) uri.toURL().defaultPort else uri.port) != (if (url.port == -1) url.defaultPort else url.port))) return@coroutineScope null
                        next = uri
                        return@coroutineScope null
                    }
                    if (status != HttpURLConnection.HTTP_OK || connection.contentLengthLong > MAX_BYTES) return@coroutineScope null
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
                    bytes.toByteArray()
                } finally {
                    cancellation.cancel()
                    runCatching { connection.disconnect() }
                }
            }
            current = next ?: return bytes
        }
        return null
    }

    internal fun decode(bytes: ByteArray): Bitmap? {
        if (bytes.size > MAX_BYTES) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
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

    private companion object {
        const val MAX_BYTES = 512 * 1024
        const val MAX_SOURCE_PIXELS = 20_000_000L
        const val MAX_EDGE = 512
    }
}
