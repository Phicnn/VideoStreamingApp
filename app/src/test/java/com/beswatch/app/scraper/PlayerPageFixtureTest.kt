package com.beswatch.app.scraper

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Offline POC-2A/2B fixture checks. No network, JavaScript execution or opaque-value decoding. */
class PlayerPageFixtureTest {

    @Test
    fun dataLazySrcIsUsedWhenSrcIsAbsent() {
        val page = parseMovieDocument(
            Jsoup.parse("""<div id="plx"><iframe data-lazy-src="https://media.example.test/lazy"></iframe></div>""")
        )

        assertEquals("https://media.example.test/lazy", page.embedUrl)
    }

    @Test
    fun srcWinsOverDataSrcWhenBothExist() {
        val page = parseMovieDocument(
            Jsoup.parse(
                """<div id="plx"><iframe src="https://media.example.test/src" data-src="https://media.example.test/data"></iframe></div>"""
            )
        )

        assertEquals("https://media.example.test/src", page.embedUrl)
    }

    @Test
    fun f1AilePageParsesLinkedTitleBreadcrumbYearPosterAndDataSrcPlayer() {
        val html = resource("F1_aile_film_page.html")
        val page = parseMovieDocument(Jsoup.parse(html, "https://www.fullhdfilmizlesene.now/film/aile-plani-the-family-plan/"))

        assertEquals("Aile Planı", page.parsedTitle)
        assertEquals("Aile Planı", page.title)
        assertEquals("2023", page.year)
        assertNotEquals("2026", page.year)
        assertEquals(
            "https://img.fullhdfilmizlesene.now/poster/izle/aile-plani-the-family-plan-82434.jpg",
            page.posterUrl,
        )
        assertEquals("https://rapidvid.org/vx/v1x4cd8615f", page.playerPageUrl)
        assertEquals(listOf("https://rapidvid.org/vx/v1x4cd8615f"), page.iframeCandidates)
    }

    @Test
    fun f3IframeFragmentHasPlayerButNoTitleYearOrPoster() {
        val html = resource("F3_tehlikeli_page_fragment.html")
        val page = parseMovieDocument(Jsoup.parse(html, "https://www.fullhdfilmizlesene.now/"))

        assertNull(page.parsedTitle)
        assertNull(page.year)
        assertEquals("", page.posterUrl)
        assertEquals("https://rapidvid.org/vod/v1x067190ed", page.playerPageUrl)
        assertEquals(listOf("https://rapidvid.org/vod/v1x067190ed"), page.iframeCandidates)
    }

    @Test
    fun f2JwPlayerWithOpaqueConfigIsUnresolved() {
        val player = PlayerPageInspector.inspect(resource("F2_aile_vx_player_sanitized.html"))

        assertEquals(PlayerKind.JW_PLAYER, player.playerKind)
        assertEquals(StreamTypeHint.UNKNOWN, player.streamTypeHint)
        assertEquals(PlayerResolutionStatus.MEDIA_UNRESOLVED, player.resolutionStatus)
        assertTrue(player.mediaCandidates.isEmpty())
        assertTrue(player.subtitleLabels.isEmpty())
    }

    @Test
    fun f4TehlikeliJwPlayerDeclaresHlsButOpaqueFileIsUnresolved() {
        val player = PlayerPageInspector.inspect(resource("F4_tehlikeli_vod_player_sanitized.html"))

        assertEquals(PlayerKind.JW_PLAYER, player.playerKind)
        assertEquals(StreamTypeHint.HLS, player.streamTypeHint)
        assertEquals(PlayerResolutionStatus.MEDIA_UNRESOLVED, player.resolutionStatus)
        assertTrue(player.mediaCandidates.isEmpty())
        assertEquals(listOf("Türkçe Altyazı", "İngilizce Altyazı"), player.subtitleLabels.map { it.trim() })
    }

    @Test
    fun f5BallerinaJwPlayerDeclaresHlsButOpaqueFileIsUnresolved() {
        val player = PlayerPageInspector.inspect(resource("F5_ballerina_vod_player_sanitized.html"))

        assertEquals(PlayerKind.JW_PLAYER, player.playerKind)
        assertEquals(StreamTypeHint.HLS, player.streamTypeHint)
        assertEquals(PlayerResolutionStatus.MEDIA_UNRESOLVED, player.resolutionStatus)
        assertTrue(player.mediaCandidates.isEmpty())
        assertEquals(listOf("Türkçe Altyazı", "İngilizce Altyazı"), player.subtitleLabels.map { it.trim() })
    }

    @Test
    fun directHlsInPlayerMarkupIsMediaFound() {
        val player = PlayerPageInspector.inspect(
            """
            <div id="player"></div>
            <script type="text/plain">
              jwplayer.key = "test";
              jwSetup.sources = [{file: "https://media.example.test/movie.m3u8", type: "hls"}];
            </script>
            """
        )

        assertEquals(PlayerKind.JW_PLAYER, player.playerKind)
        assertEquals(StreamTypeHint.HLS, player.streamTypeHint)
        assertEquals(PlayerResolutionStatus.MEDIA_FOUND, player.resolutionStatus)
        assertEquals(listOf("https://media.example.test/movie.m3u8"), player.mediaCandidates)
    }

    @Test
    fun html5PlayerWithDirectMp4IsMediaFound() {
        val player = PlayerPageInspector.inspect(
            """
            <video controls>
              <source src="https://media.example.test/movie.mp4" type="video/mp4">
            </video>
            """
        )

        assertEquals(PlayerKind.HTML5_VIDEO, player.playerKind)
        assertEquals(StreamTypeHint.MP4, player.streamTypeHint)
        assertEquals(PlayerResolutionStatus.MEDIA_FOUND, player.resolutionStatus)
        assertEquals(listOf("https://media.example.test/movie.mp4"), player.mediaCandidates)
    }

    @Test
    fun opaqueAvValueIsReportedUnresolvedWithoutDecoding() {
        val player = PlayerPageInspector.inspect(
            """
            <div id="player"></div>
            <script type="text/plain">
              jwplayer.key = "test";
              jwSetup.sources = [{file: av("opaque-value"), type: "hls"}];
            </script>
            """
        )

        assertEquals(PlayerKind.JW_PLAYER, player.playerKind)
        assertEquals(StreamTypeHint.HLS, player.streamTypeHint)
        assertEquals(PlayerResolutionStatus.MEDIA_UNRESOLVED, player.resolutionStatus)
        assertTrue(player.mediaCandidates.isEmpty())
    }

    @Test
    fun plxPrimaryIframeWinsOverGenericDecoy() {
        val page = parseMovieDocument(
            Jsoup.parse(
                """
                <h1 class="film-title">Film</h1>
                <div id="plx"><iframe data-src="https://rapidvid.org/vx/primary"></iframe></div>
                <iframe src="https://ads.example.test/decoy"></iframe>
                """
            )
        )

        assertEquals("https://rapidvid.org/vx/primary", page.embedUrl)
        assertEquals(listOf("https://rapidvid.org/vx/primary"), page.iframeCandidates)
    }

    @Test
    fun relativeDataSrcResolvesOnlyInFetchedDocument() {
        val html = """<div id="plx"><iframe data-src="../player/1"></iframe></div>"""
        val doc = Jsoup.parse(html, "https://site.example/film/page")

        assertEquals("../player/1", parseMovieDocument(doc).embedUrl)
        assertEquals("https://site.example/player/1", parseFetchedMovieDocument(doc).embedUrl)
    }

    @Test
    fun malformedHtmlStillFindsDataSrcPlayer() {
        val html = """<div id="plx"><iframe data-src="https://media.example.test/player/1">"""
        val page = parseMovieDocument(Jsoup.parse(html))

        assertEquals("https://media.example.test/player/1", page.embedUrl)
    }

    private fun resource(name: String): String =
        javaClass.getResourceAsStream("/scraper/$name")
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: error("Missing fixture resource: scraper/$name")
}
