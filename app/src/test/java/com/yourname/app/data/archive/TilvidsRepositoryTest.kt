package com.yourname.app.data.archive

import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TilvidsRepositoryTest {
    @Test fun onlyExactHttpsRootHostsSelectProvider() {
        for (url in listOf("https://tilvids.com", "https://tilvids.com/", "https://www.tilvids.com:443/")) assertTrue(url, TilvidsRepository.supports(url))
        for (url in listOf("http://tilvids.com/", "https://tilvids.com:8443/", "https://user@tilvids.com/", "https://tilvids.com.evil/", "https://tilvids.com/videos", "https://tilvids.com/?q=1", "https://tilvids.com/#x")) assertFalse(url, TilvidsRepository.supports(url))
    }
    @Test fun listRoutesAreFixedAndPaginationIsBounded() = runBlocking {
        val routes = mutableListOf<String>()
        val repository = TilvidsRepository { url -> routes.add(url.toString()); Fake(url, pageJson(1000)) }
        assertTrue(repository.list(0).hasMore)
        assertFalse(repository.list(4).hasMore)
        assertEquals("https://tilvids.com/api/v1/videos?start=0&count=20&sort=-publishedAt", routes.first())
        assertTrue(routes.last().contains("start=80"))
        assertTrue(runCatching { repository.list(5) }.isFailure)
        assertTrue(runCatching { repository.playback("../private") }.isFailure)
        assertEquals(2, routes.size)
    }
    @Test fun malformedFieldsFailAndLiveRowsAreExcluded() {
        val json = JSONObject(pageJson(20))
        json.getJSONArray("data").getJSONObject(0).put("isLive", true)
        assertEquals(19, TilvidsRepository.parsePage(json.toString(), 0).items.size)
        json.getJSONArray("data").getJSONObject(1).put("uuid", "not-a-uuid")
        assertEquals(ArchiveErrorKind.PARSE, failure { TilvidsRepository.parsePage(json.toString(), 0) }.kind)
        assertEquals(ArchiveErrorKind.PARSE, failure { TilvidsRepository.parsePage("not json", 0) }.kind)
    }
    @Test fun optionalArtworkIsResolvedLocallyAndMalformedArtworkNeverDropsVideos() {
        val json = JSONObject(pageJson(20))
        val rows = json.getJSONArray("data")
        rows.getJSONObject(0).put("thumbnailPath", "/static/thumbnails/one.jpg")
        val bad = listOf<Any>("https://evil.invalid/a.jpg", "//evil.invalid/a.jpg", "http://tilvids.com/a.jpg",
            "https://user@tilvids.com/a.jpg", "https://tilvids.com:8443/a.jpg", "bad path", 42, JSONObject.NULL)
        bad.forEachIndexed { index, value -> rows.getJSONObject(index + 1).put("thumbnailPath", value) }
        val items = TilvidsRepository.parsePage(json.toString(), 0).items
        assertEquals(20, items.size)
        assertEquals("https://tilvids.com/static/thumbnails/one.jpg", items.first().posterUrl)
        assertTrue(items.drop(1).all { it.posterUrl == null })
        assertEquals("https://tilvids.com/art.jpg", TilvidsRepository.thumbnailUrl("https://tilvids.com/art.jpg"))
    }
    @Test fun catalogueSearchEncodesTheQueryAndKeepsTheSameBoundedPageShape() = runBlocking {
        val routes = mutableListOf<String>()
        val repository = TilvidsRepository { url -> routes.add(url.toString()); Fake(url, pageJson(20)) }
        assertEquals(20, repository.search("işık & gölge", 1).items.size)
        assertEquals("https://tilvids.com/api/v1/search/videos?search=i%C5%9F%C4%B1k+%26+g%C3%B6lge&start=20&count=20", routes.single())
        assertTrue(runCatching { repository.search("   ", 0) }.isFailure)
        assertTrue(runCatching { repository.search("x", 5) }.isFailure)
        assertEquals(1, routes.size)
    }
    @Test fun publicDetailPrefersHlsThenMp4AndKeepsSignedQuery() = runBlocking {
        val json = detail()
        val path = mutableListOf<String>()
        val repository = TilvidsRepository { url -> path.add(url.toString()); Fake(url, json.toString()) }
        assertEquals("https://cdn.invalid/video.m3u8?sig=one", repository.playback(id(1)))
        assertEquals("https://tilvids.com/api/v1/videos/"+id(1), path.single())
        json.put("streamingPlaylists", JSONArray().put(JSONObject().put("playlistUrl", "https://user:secret@cdn.invalid/video.m3u8")))
        assertEquals("https://cdn.invalid/video.mp4?sig=two", TilvidsRepository.parsePlayback(json.toString(), id(1)))
    }
    @Test fun restrictedPasswordBlacklistedLiveOrNoPlayableDetailNeverReturnsStream() {
        val versions = listOf(detail().put("privacy", JSONObject().put("id", 3)), detail().put("requiresPassword", true),
            detail().put("blacklisted", true), detail().put("isLive", true),
            detail().put("files", JSONArray()).put("streamingPlaylists", JSONArray()))
        for (json in versions) assertEquals(ArchiveErrorKind.UNAVAILABLE, failure { TilvidsRepository.parsePlayback(json.toString(), id(1)) }.kind)
        assertEquals(ArchiveErrorKind.PARSE, failure { TilvidsRepository.parsePlayback(detail().toString(), id(2)) }.kind)
    }
    @Test fun typedHttpFailuresAndRetryAfterAreSurfaced() = runBlocking {
        for ((status, kind) in listOf(401 to ArchiveErrorKind.ACCESS, 403 to ArchiveErrorKind.ACCESS, 404 to ArchiveErrorKind.UNAVAILABLE, 429 to ArchiveErrorKind.RATE_LIMIT, 500 to ArchiveErrorKind.NETWORK, 302 to ArchiveErrorKind.NETWORK)) {
            val repository = TilvidsRepository { url -> Fake(url, status = status) }
            val failure = runCatching { repository.list(0) }.exceptionOrNull() as ArchiveFailure
            assertEquals(kind, failure.kind)
            if (status == 429) assertEquals(45L, failure.retryAfterSeconds)
        }
    }
    @Test fun advertisedAndStreamingSizeLimitsRejectBodies() = runBlocking {
        for (unknown in listOf(false, true)) {
            val repository = TilvidsRepository { url -> object : Fake(url, "x".repeat(512 * 1024 + 1)) {
                override fun getContentLengthLong() = if (unknown) -1 else super.getContentLengthLong()
            } }
            assertEquals(ArchiveErrorKind.PARSE, (runCatching { repository.list(0) }.exceptionOrNull() as ArchiveFailure).kind)
        }
    }
    @Test fun cancellationAndDeadlineDisconnectPendingApiRead() = runBlocking {
        withTimeout(5000) {
            for (deadline in listOf(false, true)) {
                val entered = CompletableDeferred<Unit>(); val release = CountDownLatch(1)
                lateinit var connection: Fake
                val repository = TilvidsRepository(if (deadline) 100 else 20000) { url -> object : Fake(url) {
                    override fun getInputStream() = object : InputStream() {
                        override fun read() = -1
                        override fun read(buffer: ByteArray, offset: Int, length: Int): Int { entered.complete(Unit); check(release.await(3, TimeUnit.SECONDS)); return -1 }
                    }
                    override fun disconnect() { super.disconnect(); release.countDown() }
                }.also { connection = it } }
                val task = async { runCatching { repository.list(0) } }
                entered.await()
                if (deadline) assertEquals(ArchiveErrorKind.TIMEOUT, (task.await().exceptionOrNull() as ArchiveFailure).kind) else task.cancelAndJoin()
                assertTrue(connection.disconnected)
            }
        }
    }
    private fun failure(action: () -> Unit) = runCatching(action).exceptionOrNull() as ArchiveFailure
    private fun id(index: Int) = "00000000-0000-0000-0000-"+index.toString().padStart(12, '0')
    private fun pageJson(total: Int): String = JSONObject().put("total", total).put("data", JSONArray().apply {
        for (index in 1..20) put(JSONObject().put("uuid", id(index)).put("name", "Video $index").put("isLive", false))
    }).toString()
    private fun detail() = JSONObject().put("uuid", id(1)).put("privacy", JSONObject().put("id", 1)).put("isLive", false)
        .put("requiresPassword", false).put("blacklisted", false)
        .put("streamingPlaylists", JSONArray().put(JSONObject().put("playlistUrl", "https://cdn.invalid/video.m3u8?sig=one")))
        .put("files", JSONArray().put(JSONObject().put("fileUrl", "https://cdn.invalid/video.mp4?sig=two")))
    private open class Fake(url: URL, private val body: String = "", private val status: Int = 200) : HttpURLConnection(url) {
        @Volatile var disconnected = false
        override fun connect() {}
        override fun usingProxy() = false
        override fun disconnect() { disconnected = true }
        override fun getResponseCode() = status
        override fun getContentLengthLong() = body.toByteArray().size.toLong()
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
        override fun getHeaderField(name: String?) = if (name == "Retry-After") "45" else null
    }
}
