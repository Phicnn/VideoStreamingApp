package com.beswatch.app.data.archive

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class M3uCatalogRepositoryTest {
    @Test fun resumeIdsAreExplicitUniqueAndCannotComeFromQuotedValues() {
        val items = M3uCatalogRepository.parse("""
            #EXTM3U
            #EXTINF:-1 tvg-id="keep-1",First
            a.mp4?sig=rotating
            #EXTINF:-1 tvg-id="duplicate",Second
            b.mp4
            #EXTINF:-1 tvg-id="duplicate",Same URL
            b.mp4
            #EXTINF:-1 group-title="text tvg-id='fake'",No identity
            c.mp4
            #EXTINF:-1 tvg-id="https://example.invalid/key",Unsafe id
            d.mp4
        """.trimIndent(), "https://fixture.invalid/list.m3u")
        assertEquals(listOf("keep-1", null, null, null), items.map { it.resumeId })
    }

    @Test fun subtitleMetadataRequiresExplicitMediaTypeAndCompleteUnambiguousId() {
        val items = M3uCatalogRepository.parse("""
            #EXTM3U
            #EXTINF:-1 filmhub-content-type="movie" filmhub-tmdb-id="42",Film
            a.mp4
            #EXTINF:-1 tvg-id="show-s1e2" filmhub-content-type="episode" filmhub-imdb-id="tt0944947" filmhub-season="1" filmhub-episode="2",Episode 2
            b.mp4
            #EXTINF:-1 tvg-id="show-s1e3" filmhub-content-type="episode" filmhub-imdb-id="tt0944947" filmhub-season="1",Missing episode
            c.mp4
            #EXTINF:-1 filmhub-content-type="movie" filmhub-imdb-id="tt0944947" filmhub-tmdb-id="42",Two IDs
            d.mp4
            #EXTINF:-1 group-title="filmhub-content-type='movie' filmhub-tmdb-id='42'",Quoted text
            e.mp4
            #EXTINF:-1 filmhub-tmdb-id="42",Unknown type
            f.mp4
        """.trimIndent(), "https://fixture.invalid/list.m3u")
        assertEquals("42", items[0].subtitleIdentity?.id)
        assertNull(items[0].resumeId)
        assertEquals("show-s1e2", items[1].resumeId)
        val episode = items[1].subtitleIdentity!!
        assertEquals("tt0944947", episode.id)
        assertEquals(1, episode.season)
        assertEquals(2, episode.episode)
        assertTrue(items.drop(2).all { it.subtitleIdentity == null })
        assertEquals("show-s1e3", items[2].resumeId)
    }

    @Test fun quotedCommasBomCrLfRelativeUrlsAndBlankMetadataAreParsed() {
        val text = "\uFEFF#EXTM3U\r\n#EXTINF:-1 tvg-name=\"A,B\" tvg-logo=\"../art,a.jpg\", Film, title\r\n../video.mp4?sig=one#part\r\n#EXTINF:0, \r\n#comment\r\n\r\nsecond.m3u8?token=two\r\n"
        val items = M3uCatalogRepository.parse(text, "https://list.invalid/new/list.m3u")
        assertEquals(2, items.size)
        assertEquals("Film, title", items[0].title)
        assertEquals("https://list.invalid/video.mp4?sig=one#part", items[0].videoUrl)
        assertEquals("https://list.invalid/art,a.jpg", items[0].posterUrl)
        assertEquals("Video 2", items[1].title)
    }
    @Test fun uniqueDedupPrecedesCapAndTitlesAreBounded() {
        val text = buildString {
            repeat(2001) { append("same.mp4\n") }
            for (index in 1..2100) append("#EXTINF:0,${"x".repeat(260)}\nv$index.mp4\n")
        }
        val items = M3uCatalogRepository.parse(text, "https://list.invalid/list.m3u")
        assertEquals(2000, items.size)
        assertEquals(2000, items.map { it.videoUrl }.distinct().size)
        assertEquals(240, items[1].title.length)
    }
    @Test fun invalidCredentialsDashAndHtmlAreExcludedWhileHlsIsWholeStream() {
        val items = M3uCatalogRepository.parse("https://user:secret@cdn.invalid/a.mp4\nfile:///a.mp4\nhttps://cdn.invalid:0/a.mp4\nmovie.mpd\npage.html\nvideo.m3u8?sig=valid\n", "https://list.invalid/list.m3u")
        assertEquals(listOf("https://list.invalid/video.m3u8?sig=valid"), items.map { it.videoUrl })
        assertTrue(M3uCatalogRepository.supports("https://list.invalid/LIST.M3U?token=x"))
        assertFalse(M3uCatalogRepository.supports("https://list.invalid/a.m3u8"))
        assertTrue(M3uCatalogRepository.isHls("https://list.invalid/a.m3u8?token=x"))
        assertTrue(runCatching { M3uCatalogRepository.parse("#EXTM3U\n#EXT-X-TARGETDURATION:10\na.ts", "https://list.invalid/a.m3u") }.isFailure)
    }
    @Test fun redirectsResolveItemsAndArtworkAgainstFinalBase() = runBlocking {
        val requested = mutableListOf<String>()
        val connections = mutableListOf<Fake>()
        val repository = M3uCatalogRepository { url ->
            requested.add(url.toString())
            (if (connections.isEmpty()) Fake(url, status = 302, location = "/redirect/list.m3u")
            else Fake(url, "#EXTINF:0 tvg-logo='art.jpg',Film\nvideo.mp4?sig=private".toByteArray())).also { connections.add(it) }
        }
        val item = repository.load("https://list.invalid/start.m3u").single()
        assertEquals("https://list.invalid/redirect/video.mp4?sig=private", item.videoUrl)
        assertEquals("https://list.invalid/redirect/art.jpg", item.posterUrl)
        assertEquals(2, requested.size); assertTrue(connections.all { it.disconnected && !it.instanceFollowRedirects })
    }
    @Test fun unsafeAndExcessiveRedirectsAndHttpErrorsFail() = runBlocking {
        for (location in listOf("http://list.invalid/list.m3u", "https://user:secret@list.invalid/a", "file:///a")) {
            val repository = M3uCatalogRepository { url -> Fake(url, status = 302, location = location) }
            assertTrue(runCatching { repository.load("https://list.invalid/a.m3u") }.isFailure)
        }
        var calls = 0
        val loop = M3uCatalogRepository { url -> calls++; Fake(url, status = 302, location = "/loop.m3u") }
        assertTrue(runCatching { loop.load("https://list.invalid/a.m3u") }.isFailure)
        assertEquals(6, calls)
        assertTrue(runCatching { M3uCatalogRepository { url -> Fake(url, status = 403) }.load("https://list.invalid/a.m3u") }.isFailure)
    }
    @Test fun advertisedAndUnknownStreamingByteBoundsFail() = runBlocking {
        val oversized = ByteArray(M3uCatalogRepository.MAX_PLAYLIST_BYTES + 1) { 65 }
        for (unknown in listOf(false, true)) {
            val repository = M3uCatalogRepository { url -> object : Fake(url, oversized) {
                override fun getContentLengthLong() = if (unknown) -1L else oversized.size.toLong()
            } }
            assertTrue(runCatching { repository.load("https://list.invalid/a.m3u") }.isFailure)
        }
    }
    @Test fun cancellationAndFinalDeadlineDisconnectBlockingRead() = runBlocking {
        withTimeout(5_000) {
            for (deadline in listOf(false, true)) {
                val entered = CompletableDeferred<Unit>(); val release = CountDownLatch(1)
                lateinit var connection: Fake
                val repository = M3uCatalogRepository(if (deadline) 100 else 30000) { url -> object : Fake(url) {
                    override fun getInputStream() = object : InputStream() {
                        override fun read() = -1
                        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                            entered.complete(Unit); check(release.await(3, TimeUnit.SECONDS)); return -1
                        }
                    }
                    override fun disconnect() { super.disconnect(); release.countDown() }
                }.also { connection = it } }
                val task = async { runCatching { repository.load("https://list.invalid/a.m3u") } }
                entered.await()
                if (deadline) assertTrue(task.await().isFailure) else task.cancelAndJoin()
                assertTrue(connection.disconnected)
            }
        }
    }
    private open class Fake(url: URL, private val body: ByteArray = byteArrayOf(), private val status: Int = 200, private val location: String? = null) : HttpURLConnection(url) {
        @Volatile var disconnected = false
        override fun connect() {}
        override fun usingProxy() = false
        override fun disconnect() { disconnected = true }
        override fun getResponseCode() = status
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getContentLengthLong() = body.size.toLong()
        override fun getInputStream(): InputStream = ByteArrayInputStream(body)
    }
}
