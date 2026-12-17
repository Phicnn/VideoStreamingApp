package com.beswatch.app.data.archive

import android.graphics.Bitmap
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArchiveThumbnailLoaderTest {
    @Test fun artworkTransportIdentifiesApplicationOnEveryHopWithoutCredentials() = runBlocking {
        val connections = mutableListOf<FakeConnection>()
        val loader = ArchiveThumbnailLoader { url ->
            object : FakeConnection(url, png(16, 8)) {
                override fun getResponseCode(): Int {
                    if (getRequestProperty("User-Agent") != "BESWatch/1.0 (Android)") return 403
                    assertEquals("image/*", getRequestProperty("Accept"))
                    assertEquals(setOf("Accept", "User-Agent"), requestProperties.keys)
                    return if (url.path == "/start") 302 else 200
                }
                override fun getHeaderField(name: String?) =
                    if (name == "Location") "https://media.kitsu.app/art.jpg" else null
            }.also { connections.add(it) }
        }
        assertNotNull(loader.loadUrl("https://images.invalid/start"))
        assertEquals(2, connections.size)
        assertTrue(connections.all { it.disconnected.get() && !it.useCaches && !it.instanceFollowRedirects })
    }

    @Test fun suppliedFanartIdentityUsesDocumentedBoundedPreviewAndCachesByOriginalUrl() = runBlocking {
        val original = "https://assets.fanart.tv/fanart/the-apothecary-diaries-652a3cdd58995.jpg"
        val calls = mutableListOf<String>()
        val loader = ArchiveThumbnailLoader { url ->
            calls.add(url.toString())
            object : FakeConnection(url, png(400, 570)) {
                override fun getContentLengthLong() =
                    if (url.path.startsWith("/fanart/")) 894_340L else super.getContentLengthLong()
                override fun getInputStream(): InputStream {
                    check(!url.path.startsWith("/fanart/")) { "Oversized original must not be read" }
                    return super.getInputStream()
                }
            }
        }
        val bitmap = loader.loadUrl(original)
        assertNotNull(bitmap)
        assertEquals(200, bitmap!!.width)
        assertEquals(285, bitmap.height)
        assertSame(bitmap, loader.loadUrl(original))
        assertEquals(listOf(original.replace("/fanart/", "/bigpreview/")), calls)
    }

    @Test fun previewSelectionIsExactOriginUnsignedFileOnlyAndPreservesOtherArtwork() = runBlocking {
        val unchanged = listOf(
            "https://assets.fanart.tv.evil.invalid/fanart/image.jpg",
            "https://other.invalid/fanart/image.jpg",
            "http://assets.fanart.tv/fanart/image.jpg",
            "https://assets.fanart.tv:444/fanart/image.jpg",
            "https://assets.fanart.tv/fanart/image.jpg?signature=fixture%2Bvalue",
            "https://assets.fanart.tv/fanart/image.jpg#fragment",
            "https://assets.fanart.tv/fanart/nested/image.jpg",
            "https://assets.fanart.tv/fanart/%69mage.jpg",
            "https://assets.fanart.tv/other/fanart/image.jpg",
            "https://assets.fanart.tv/bigpreview/image.jpg",
            "https://image.tmdb.org/t/p/w500/movie.jpg",
            "https://image.tmdb.org/t/p/w500/series.jpg",
            "https://media.kitsu.app/anime/poster_images/12/medium.jpg",
            "https://tilvids.com/lazy-static/thumbnails/image.jpg",
        )
        val expected = unchanged + listOf("https://assets.fanart.tv:443/bigpreview/image.png")
        val calls = mutableListOf<String>()
        val loader = ArchiveThumbnailLoader { url ->
            calls.add(url.toString())
            FakeConnection(url, png(8, 8))
        }
        for (url in unchanged + "https://assets.fanart.tv:443/fanart/image.png") {
            assertNotNull(loader.loadUrl(url, sameOriginOnly = true))
        }
        assertEquals(expected, calls)
    }

    @Test fun rejectedPreviewNeverFallsBackToOriginalOrRetriesAndFailureIsNotSuccessfulCache() = runBlocking {
        for (code in listOf(403, 404, 429, 503)) {
            var calls = 0
            val original = "https://assets.fanart.tv/fanart/unavailable.jpg"
            val loader = ArchiveThumbnailLoader { url ->
                assertEquals("/bigpreview/unavailable.jpg", url.path)
                calls++
                object : FakeConnection(url, png(16, 8)) {
                    override fun getResponseCode() = if (calls == 1) code else 200
                    override fun getInputStream(): InputStream {
                        check(calls != 1) { "Failed response must not be decoded" }
                        return super.getInputStream()
                    }
                }
            }
            assertNull(loader.loadUrl(original))
            assertEquals(1, calls)
            val recovered = loader.loadUrl(original)
            assertNotNull(recovered)
            assertSame(recovered, loader.loadUrl(original))
            assertEquals(2, calls)
        }
    }

    @Test fun timeoutAndMalformedArtworkStayUncachedWithoutAutomaticRetries() = runBlocking {
        for (timeout in listOf(false, true)) {
            var calls = 0
            val loader = ArchiveThumbnailLoader { url ->
                calls++
                if (timeout) throw java.net.SocketTimeoutException("Fixture timeout")
                FakeConnection(url, byteArrayOf(1, 2, 3))
            }
            assertNull(loader.loadUrl("https://images.invalid/unavailable"))
            assertEquals(1, calls)
            assertNull(loader.loadUrl("https://images.invalid/unavailable"))
            assertEquals(2, calls)
        }
    }

    @Test fun successfulArtworkCacheEvictsWithinExistingFourMiBAllocationBudget() = runBlocking {
        var calls = 0
        val bytes = png(512, 512)
        val loader = ArchiveThumbnailLoader { url -> calls++; FakeConnection(url, bytes) }
        for (index in 1..5) assertNotNull(loader.loadUrl("https://images.invalid/$index"))
        assertEquals(5, calls)
        assertNotNull(loader.loadUrl("https://images.invalid/1"))
        assertEquals(6, calls)
    }

    @Test fun fixedHttpsRequestDecodesOffMainAndReusesMemoryCache() = runBlocking {
        val bytes = png(32, 16)
        val calls = AtomicInteger()
        lateinit var connection: FakeConnection
        val loader = ArchiveThumbnailLoader { url ->
            assertEquals("https://archive.org/services/img/film_1", url.toExternalForm())
            assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
            calls.incrementAndGet()
            FakeConnection(url, bytes).also { connection = it }
        }
        val bitmap = loader.load("film_1")!!
        assertEquals(32, bitmap.width)
        assertEquals(16, bitmap.height)
        assertSame(bitmap, loader.load("film_1"))
        assertEquals(1, calls.get())
        assertEquals(5_000, connection.connectTimeout)
        assertEquals(5_000, connection.readTimeout)
        assertFalse(connection.instanceFollowRedirects)
        assertTrue(connection.disconnected.get())
    }

    @Test fun invalidIdentifiersNeverOpenConnectionsAndRedirectErrorsKeepPlaceholder() = runBlocking {
        var calls = 0
        val invalid = ArchiveThumbnailLoader { error("Must not open $it") }
        for (id in listOf("", "../escape", "https://example.com", "bad:id")) assertNull(invalid.load(id))
        for (code in listOf(301, 302, 404, 500)) {
            val loader = ArchiveThumbnailLoader { url ->
                calls++
                object : FakeConnection(url, byteArrayOf()) {
                    override fun getResponseCode() = code
                    override fun getInputStream(): InputStream = error("Must not read failed/redirected response")
                }
            }
            assertNull(loader.load("film"))
        }
        assertEquals(4, calls)
        assertNull(ArchiveThumbnailLoader { throw java.io.IOException("Offline") }.load("film"))
    }

    @Test fun advertisedAndStreamingByteLimitsAndMalformedImagesAreRejected() = runBlocking {
        val oversized = ByteArray(512 * 1024 + 1)
        val advertised = ArchiveThumbnailLoader { url -> object : FakeConnection(url, oversized) {
            override fun getInputStream(): InputStream = error("Advertised oversized body must not be read")
        } }
        assertNull(advertised.load("film"))
        val streaming = ArchiveThumbnailLoader { url -> object : FakeConnection(url, oversized) {
            override fun getContentLengthLong() = -1L
        } }
        assertNull(streaming.load("film"))
        assertNull(ArchiveThumbnailLoader { url -> FakeConnection(url, "not an image".toByteArray()) }.load("film"))
    }

    @Test fun largeImagesAreSampledWithinDecodedPixelBudget() {
        val loader = ArchiveThumbnailLoader()
        val bitmap = loader.decode(png(2048, 1024))!!
        assertTrue(bitmap.width <= 512 && bitmap.height <= 512)
        assertTrue(bitmap.allocationByteCount <= 512 * 512 * 4)
        assertNull(loader.decode(ByteArray(512 * 1024 + 1)))
    }

    @Test fun cancellationDisconnectsAnInflightBlockingRead() = runBlocking {
        withTimeout(5_000) {
            val entered = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            lateinit var connection: FakeConnection
            val loader = ArchiveThumbnailLoader { url -> object : FakeConnection(url, byteArrayOf()) {
                override fun getInputStream() = object : InputStream() {
                    override fun read(): Int = -1
                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        entered.complete(Unit)
                        check(release.await(4, TimeUnit.SECONDS))
                        return -1
                    }
                }
                override fun disconnect() { super.disconnect(); release.countDown() }
            }.also { connection = it } }
            val job = launch { loader.load("film") }
            entered.await()
            job.cancelAndJoin()
            assertTrue(connection.disconnected.get())
        }
    }

    @Test fun onlyTwoConnectionsCanRunAtOnce() = runBlocking {
        val active = AtomicInteger()
        val peak = AtomicInteger()
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        val loader = ArchiveThumbnailLoader { url -> object : FakeConnection(url, png(8, 8)) {
            private val counted = AtomicBoolean()
            override fun getResponseCode(): Int {
                counted.set(true)
                peak.accumulateAndGet(active.incrementAndGet(), ::maxOf)
                entered.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                return 200
            }
            override fun disconnect() {
                if (counted.compareAndSet(true, false)) active.decrementAndGet()
                super.disconnect()
            }
        } }
        val jobs = (1..3).map { async(Dispatchers.Default) { loader.load("film$it") } }
        withContext(Dispatchers.IO) {
            try { assertTrue(entered.await(5, TimeUnit.SECONDS)); assertEquals(2, active.get()) }
            finally { release.countDown() }
        }
        assertTrue(jobs.awaitAll().all { it != null })
        assertTrue(peak.get() <= 2)
    }

    @Test fun urlArtworkUsesValidatedBoundedRedirectsAndSeparatePolicyCaches() = runBlocking {
        val calls = mutableListOf<String>()
        val connections = mutableListOf<FakeConnection>()
        val loader = ArchiveThumbnailLoader { url ->
            calls.add(url.toString())
            object : FakeConnection(url, png(16, 8)) {
                override fun getResponseCode() = if (url.path == "/start") 302 else 200
                override fun getHeaderField(name: String?) = if (name == "Location") "/art.png?sig=one" else null
            }.also { connections.add(it) }
        }
        val bitmap = loader.loadUrl("https://images.invalid/start")!!
        assertSame(bitmap, loader.loadUrl("https://images.invalid/start"))
        assertEquals(listOf("https://images.invalid/start", "https://images.invalid/art.png?sig=one"), calls)
        assertTrue(connections.all { !it.instanceFollowRedirects && it.disconnected.get() })
        assertTrue(connections.all { it.getRequestProperty("Authorization") == null && it.getRequestProperty("Cookie") == null })
        assertNotNull(loader.loadUrl("https://images.invalid/start", sameOriginOnly = true))
        assertEquals(4, calls.size)
    }

    @Test fun invalidArtworkAndUnsafeRedirectsNeverFetchTargets() = runBlocking {
        val invalid = ArchiveThumbnailLoader { error("Invalid URL opened: $it") }
        for (url in listOf("", "file:///art", "https://user:secret@images.invalid/art", "https://images.invalid:0/art", "https://images.invalid:99999/art"))
            assertNull(invalid.loadUrl(url))
        for (target in listOf("http://images.invalid/art", "file:///art", "https://user@other.invalid/art", "https://other.invalid:0/art", "bad path")) {
            var calls = 0
            val loader = ArchiveThumbnailLoader { url ->
                calls++
                object : FakeConnection(url, byteArrayOf()) {
                    override fun getResponseCode() = 302
                    override fun getHeaderField(name: String?) = target
                    override fun getInputStream(): InputStream = error("Redirect body read")
                }
            }
            assertNull(loader.loadUrl("https://images.invalid/start"))
            assertEquals(1, calls)
        }
        var calls = 0
        val offOrigin = ArchiveThumbnailLoader { url -> calls++; object : FakeConnection(url, byteArrayOf()) {
            override fun getResponseCode() = 302
            override fun getHeaderField(name: String?) = "https://other.invalid/art"
        } }
        assertNull(offOrigin.loadUrl("https://tilvids.com/art", sameOriginOnly = true))
        assertEquals(1, calls)
    }

    @Test fun redirectLoopsAndNonImagesKeepPlaceholderWithinSharedByteLimits() = runBlocking {
        var calls = 0
        val loop = ArchiveThumbnailLoader { url -> calls++; object : FakeConnection(url, byteArrayOf()) {
            override fun getResponseCode() = 302
            override fun getHeaderField(name: String?) = "/loop"
        } }
        assertNull(loop.loadUrl("https://images.invalid/start"))
        assertEquals(6, calls)
        for (bytes in listOf("<html>not artwork</html>".toByteArray(), ByteArray(512 * 1024 + 1))) {
            val loader = ArchiveThumbnailLoader { url -> object : FakeConnection(url, bytes) {
                override fun getContentLengthLong() = -1L
            } }
            assertNull(loader.loadUrl("https://images.invalid/art"))
        }
    }

    private open class FakeConnection(url: URL, private val bytes: ByteArray) : HttpURLConnection(url) {
        val disconnected = AtomicBoolean()
        override fun connect() = Unit
        override fun usingProxy() = false
        override fun disconnect() { disconnected.set(true) }
        override fun getResponseCode() = 200
        override fun getContentLengthLong() = bytes.size.toLong()
        override fun getInputStream(): InputStream = ByteArrayInputStream(bytes)
    }

    private fun png(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            bitmap.recycle()
            output.toByteArray()
        }
    }
}
