package com.yourname.app.data.archive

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

internal class ArchiveThumbnailLoader(
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    private val requests = Semaphore(2)
    private val cache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    suspend fun load(identifier: String): Bitmap? {
        if (!ArchiveSource.validIdentifier(identifier)) return null
        cache.get(identifier)?.let { return it }
        return withContext(Dispatchers.IO) {
            requests.withPermit {
                cache.get(identifier)?.let { return@withPermit it }
                try {
                    withTimeout(12_000) {
                        val bytes = fetch(identifier) ?: return@withTimeout null
                        currentCoroutineContext().ensureActive()
                        val bitmap = decode(bytes) ?: return@withTimeout null
                        currentCoroutineContext().ensureActive()
                        cache.put(identifier, bitmap)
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

    private suspend fun fetch(identifier: String): ByteArray? = coroutineScope {
        val connection = openConnection(URL("https://archive.org/services/img/$identifier"))
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.setRequestProperty("Accept", "image/*")
        val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { runCatching { connection.disconnect() } }
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK || connection.contentLengthLong > MAX_BYTES) return@coroutineScope null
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
