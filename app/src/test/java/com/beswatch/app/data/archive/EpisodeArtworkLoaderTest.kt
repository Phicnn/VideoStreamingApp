package com.beswatch.app.data.archive

import android.graphics.Bitmap
import kotlinx.coroutines.*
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
class EpisodeArtworkLoaderTest {
    private fun request(url: String = "https://dynamic.fixture.test/frame", current: () -> Boolean = { true }):
        EpisodeArtworkPolicy.Request {
        val v = EpisodeArtworkFixtures.video(url = url)
        return EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(listOf(v)), current = current).request(v)!!
    }

    private open class Connection(url: URL, val bytes: ByteArray, val mime: String? = "image/png") : HttpURLConnection(url) {
        val disconnected = AtomicBoolean()
        override fun connect() = Unit
        override fun usingProxy() = false
        override fun disconnect() { disconnected.set(true) }
        override fun getResponseCode() = 200
        override fun getContentType() = mime
        override fun getContentLengthLong() = bytes.size.toLong()
        override fun getInputStream(): InputStream = ByteArrayInputStream(bytes)
    }

    private fun image(width: Int = 16, height: Int = 8, format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use {
            bitmap.compress(format, 90, it)
            bitmap.recycle()
            it.toByteArray()
        }
    }

    @Test fun dynamicCrossOriginRedirectKeepsOnlyDestinationSignedQueryAndNoCredentialFields() = runBlocking {
        val urls = mutableListOf<String>()
        val connections = mutableListOf<Connection>()
        val target = "https://different-cdn.fixture.test/frame?Signature=dest%2Bvalue+one&x=%2f"
        val loader = ArchiveThumbnailLoader({ uri, live ->
            assertTrue(live())
            urls.add(uri.toString())
            object : Connection(uri.toURL(), image()) {
                override fun getResponseCode() = if (urls.size == 1) 302 else 200
                override fun getHeaderField(name: String?) = if (name == "Location") target else null
            }.also(connections::add)
        }, { error("Episode must not enter legacy opener") })
        assertNotNull(loader.loadEpisode(request("https://first.fixture.test/start?sourceSecret=synthetic")))
        assertEquals(listOf("https://first.fixture.test/start?sourceSecret=synthetic", target), urls)
        connections.forEach {
            assertEquals(setOf("Accept", "User-Agent"), it.requestProperties.keys)
            assertTrue(it.disconnected.get())
            assertEquals(5000, it.connectTimeout)
            assertEquals(5000, it.readTimeout)
            assertFalse(it.instanceFollowRedirects)
        }
    }

    @Test fun redirectsHaveExistingFiveRedirectBudgetAndRejectMalformedDowngradeAndUserinfo() = runBlocking {
        for (destination in listOf("http://other.fixture.test/a", "https://user@other.fixture.test/a",
            "https://other.fixture.test:0/a", "file:///frame", "bad path", "/loop")) {
            var count = 0
            val loader = ArchiveThumbnailLoader({ uri, _ ->
                count++
                object : Connection(uri.toURL(), image()) {
                    override fun getResponseCode() = 302
                    override fun getHeaderField(name: String?) = destination
                }
            }, { error("No legacy fallback") })
            assertNull(loader.loadEpisode(request()))
            assertEquals(if (destination == "/loop") 6 else 1, count)
        }
    }

    @Test fun eachRedirectReentersPublicDnsAdmissionAndPrivateDestinationNeverConnects() = runBlocking {
        var calls = 0
        var dns = 0
        val loader = ArchiveThumbnailLoader({ uri, live ->
            calls++
            if (calls > 1) openArtworkConnection(uri, live) { dns++; listOf("127.0.0.1") }
            else object : Connection(uri.toURL(), image()) {
                override fun getResponseCode() = 302
                override fun getHeaderField(name: String?) = "https://changed.fixture.test/frame"
            }
        }, { error("No fallback") })
        assertNull(loader.loadEpisode(request()))
        assertEquals(2, calls)
        assertEquals(1, dns)
    }

    @Test fun jpegAndPngRequireMatchingMimeAndRealDecodedFormat() = runBlocking {
        for ((mime, bytes, accepted) in listOf(
            Triple("image/png", image(), true),
            Triple("image/png; charset=binary", image(), true),
            Triple("image/jpeg", image(format = Bitmap.CompressFormat.JPEG), true),
            Triple("image/jpeg", image(), false),
            Triple("image/png", image(format = Bitmap.CompressFormat.JPEG), false),
            Triple("image/webp", image(format = Bitmap.CompressFormat.WEBP), false),
            Triple("image/png", image(format = Bitmap.CompressFormat.WEBP), false),
            Triple("text/html", image(), false), Triple(null, image(), false),
            Triple("image/png", "<html>not an image</html>".toByteArray(), false),
        )) {
            val loader = ArchiveThumbnailLoader({ uri, _ -> Connection(uri.toURL(), bytes, mime) }, { error("Legacy") })
            assertEquals("MIME=$mime", accepted, loader.loadEpisode(request()) != null)
        }
    }

    @Test fun advertisedStreamingAndExactByteBoundaryPreserve524288Limit() = runBlocking {
        val limit = 524_288
        for (advertised in listOf(true, false)) {
            val loader = ArchiveThumbnailLoader({ uri, _ -> object : Connection(uri.toURL(), ByteArray(limit + 1)) {
                override fun getContentLengthLong() = if (advertised) bytes.size.toLong() else -1L
                override fun getInputStream(): InputStream {
                    check(!advertised) { "Oversized advertised response must not be read" }
                    return super.getInputStream()
                }
            } }, { error("Legacy") })
            assertNull(loader.loadEpisode(request()))
        }
        val exact = image().copyOf(limit)
        val loader = ArchiveThumbnailLoader({ uri, _ -> Connection(uri.toURL(), exact) }, { error("Legacy") })
        assertNotNull(loader.loadEpisode(request()))
    }

    @Test fun sourcePixelsDecodeDimensionsAndAllocationStayBounded() = runBlocking {
        val large = image(2048, 1024)
        val loader = ArchiveThumbnailLoader({ uri, _ -> Connection(uri.toURL(), large) }, { error("Legacy") })
        val b = loader.loadEpisode(request())!!
        assertTrue(b.width <= 512 && b.height <= 512 && b.allocationByteCount <= 512 * 512 * 4)
        val huge = image(5000, 4001)
        assertNull(ArchiveThumbnailLoader({ uri, _ -> Connection(uri.toURL(), huge) }, { error("Legacy") }).loadEpisode(request()))
    }

    @Test fun legacySuccessCannotBypassEpisodePolicyMimeOrConnectionValidation() = runBlocking {
        var legacy = 0
        var episode = 0
        val url = "https://assets.fanart.tv/fanart/signed-frame.jpg?sig=synthetic%2Bquery"
        val loader = ArchiveThumbnailLoader({ uri, _ ->
            episode++
            assertEquals(url, uri.toString()) // episode path NEVER applies preview rewriting
            Connection(uri.toURL(), image(), "text/html")
        }, { target -> legacy++; Connection(target, image()) })
        assertNotNull(loader.loadUrl(url))
        assertNull(loader.loadEpisode(request(url)))
        assertNull(loader.loadEpisode(request(url)))
        assertEquals(1, legacy)
        assertEquals(2, episode)
    }

    @Test fun currentAdmissionIsRequiredBeforeCacheHitAndPublication() = runBlocking {
        var current = true
        var calls = 0
        val r = request(current = { current })
        val loader = ArchiveThumbnailLoader({ uri, _ -> calls++; Connection(uri.toURL(), image()) }, { error("Legacy") })
        val first = loader.loadEpisode(r)!!
        assertSame(first, loader.loadEpisode(r))
        current = false
        assertNull(loader.loadEpisode(r))
        assertEquals(1, calls)

        current = true
        val uncached = request("https://dynamic.fixture.test/new", current = { current })
        val stale = ArchiveThumbnailLoader({ uri, _ -> object : Connection(uri.toURL(), image()) {
            override fun getInputStream(): InputStream {
                current = false
                return super.getInputStream()
            }
        } }, { error("Legacy") })
        assertNull(stale.loadEpisode(uncached))
    }

    @Test fun legacyAndEpisodeBitmapsShareOneFourMiBLru() = runBlocking {
        var legacy = 0
        var episode = 0
        val bytes = image(512, 512)
        val loader = ArchiveThumbnailLoader({ uri, _ -> episode++; Connection(uri.toURL(), bytes) },
            { url -> legacy++; Connection(url, bytes) })
        for (i in 1..4) assertNotNull(loader.loadUrl("https://legacy.fixture.test/$i"))
        val r = request()
        assertNotNull(loader.loadEpisode(r))
        assertNotNull(loader.loadUrl("https://legacy.fixture.test/1"))
        assertEquals(5, legacy) // episode allocation evicted oldest legacy entry in SAME LRU
        assertEquals(1, episode)
    }

    @Test fun legacyAndEpisodeRequestsShareTwoPermitsAndCancellationDisconnects() = runBlocking {
        withTimeout(10_000) {
            val entered = CountDownLatch(2)
            val release = CountDownLatch(1)
            val active = AtomicInteger()
            val peak = AtomicInteger()
            fun connection(url: URL) = object : Connection(url, image()) {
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
            }
            val loader = ArchiveThumbnailLoader({ uri, _ -> connection(uri.toURL()) }, ::connection)
            val jobs = listOf(
                async(Dispatchers.Default) { loader.loadUrl("https://legacy.fixture.test/one") },
                async(Dispatchers.Default) { loader.loadEpisode(request()) },
                async(Dispatchers.Default) { loader.loadEpisode(request("https://dynamic.fixture.test/two")) },
            )
            try {
                withContext(Dispatchers.IO) { assertTrue(entered.await(5, TimeUnit.SECONDS)) }
                assertEquals(2, active.get())
            } finally { release.countDown() }
            assertTrue(jobs.awaitAll().all { it != null })
            assertEquals(2, peak.get())
        }
    }

    @Test fun cancellationDisconnectsEpisodeBlockingReadWithoutPublishing() = runBlocking {
        withTimeout(6000) {
            val entered = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            lateinit var c: Connection
            val loader = ArchiveThumbnailLoader({ uri, _ ->
                object : Connection(uri.toURL(), byteArrayOf()) {
                    override fun getInputStream() = object : InputStream() {
                        override fun read() = -1
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            entered.complete(Unit)
                            check(release.await(4, TimeUnit.SECONDS))
                            return -1
                        }
                    }
                    override fun disconnect() { super.disconnect(); release.countDown() }
                }.also { c = it }
            }, { error("Legacy") })
            val job = launch { assertNull(loader.loadEpisode(request())) }
            entered.await()
            job.cancelAndJoin()
            assertTrue(c.disconnected.get())
        }
    }
}
