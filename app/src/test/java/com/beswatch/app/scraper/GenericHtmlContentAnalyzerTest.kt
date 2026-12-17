package com.beswatch.app.scraper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * POC-01 offline fixture matrix for [GenericHtmlContentAnalyzer]. No network, no playback proof:
 * the analyzer may only report content/media candidates, never STREAM_VERIFIED/PLAYBACK_CONFIRMED.
 * Robolectric supplies the real org.json implementation used by the production JSON-LD parser.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GenericHtmlContentAnalyzerTest {

    private val analyzer = GenericHtmlContentAnalyzer()

    @Test fun jsonLdMovieProducesContentAndHlsCandidate() {
        val result = analyzer.analyze(
            "https://film.example/film/aile-plani-the-family-plan/",
            resource("generic_jsonld_movie.html"),
        )

        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, result.status)
        assertEquals("Aile Planı", result.title)
        assertEquals("2023", result.year)
        assertEquals(listOf("https://cdn.film.example/media/aile-plani/master.m3u8"), result.mediaCandidates)
        assertEquals("https://img.film.example/poster/aile-plani.jpg", result.posterUrl)
        assertTrue(result.candidates.isEmpty())
    }

    @Test fun openGraphAndH1FallbackProduceContentOnly() {
        val result = analyzer.analyze(
            "https://film.example/film/yildizlararasi/",
            resource("generic_opengraph_h1.html"),
        )

        assertEquals(GenericHtmlStatus.CONTENT_FOUND, result.status)
        assertEquals("Yıldızlararası", result.title)
        assertEquals("2014", result.year)
        assertTrue(result.mediaCandidates.isEmpty())
        assertTrue(result.iframeCandidates.isEmpty())
        assertEquals("https://img.film.example/poster/interstellar.jpg", result.posterUrl)
    }

    @Test fun directHtml5Mp4IsResolvedAgainstTheBaseUrl() {
        val result = analyzer.analyze(
            "https://film.example/film/aile-plani/",
            resource("generic_html5_mp4.html"),
        )

        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, result.status)
        assertEquals("Aile Planı", result.title)
        assertEquals(listOf("https://film.example/media/aile-plani/movie.mp4"), result.mediaCandidates)
    }

    @Test fun directHlsIsResolvedAgainstTheBaseUrl() {
        val result = analyzer.analyze(
            "https://film.example/film/aile-plani/",
            resource("generic_hls.html"),
        )

        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, result.status)
        assertEquals(listOf("https://film.example/film/stream/aile-plani/master.m3u8"), result.mediaCandidates)
    }

    @Test fun iframeOnlyPageReturnsAPlayerCandidateWithoutDirectMedia() {
        val result = analyzer.analyze(
            "https://film.example/film/aile-plani/",
            resource("generic_iframe_only.html"),
        )

        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, result.status)
        assertEquals("Aile Planı", result.title)
        assertTrue(result.mediaCandidates.isEmpty())
        assertEquals(listOf("https://film.example/player/1?ref=film"), result.iframeCandidates)
    }

    @Test fun brokenJsonLdIsUnsupportedInsteadOfCrashing() {
        val result = analyzer.analyze(
            "https://film.example/film/aile-plani/",
            resource("generic_broken_jsonld.html"),
        )

        assertEquals(GenericHtmlStatus.UNSUPPORTED, result.status)
        assertNull(result.title)
        assertTrue(result.mediaCandidates.isEmpty())
        assertTrue(result.iframeCandidates.isEmpty())
        assertTrue(result.reason!!.contains("JSON-LD"))
    }

    @Test fun explicitItemListCatalogIsCatalogFoundAndNotAmbiguous() {
        val result = analyzer.analyze(
            "https://film.example/katalog/",
            resource("generic_catalog_itemlist.html"),
        )

        assertEquals(GenericHtmlStatus.CATALOG_FOUND, result.status)
        assertEquals(
            setOf(
                "https://film.example/film/aile-plani/",
                "https://film.example/film/yildizlararasi/",
            ),
            result.catalogLinks.toSet(),
        )
        assertNull("catalog must not select one content", result.title)
        assertTrue(result.mediaCandidates.isEmpty())
    }

    @Test fun duplicateOrInvalidItemListLinksAreNotACatalog() {
        fun items(vararg urls: String): String = urls.mapIndexed { index, url ->
            """{"@type":"ListItem","position":${index + 1},"url":"$url","name":"Item ${index + 1}"}"""
        }.joinToString(",")

        fun html(vararg urls: String) = """
            <!DOCTYPE html><html><head><script type="application/ld+json">
            {"@context":"https://schema.org","@type":"ItemList","itemListElement":[${items(*urls)}]}
            </script></head><body></body></html>
        """.trimIndent()

        val duplicate = analyzer.analyze("https://film.example/katalog/", html("/film/a/", "/film/a/"))
        assertEquals(GenericHtmlStatus.UNSUPPORTED, duplicate.status)
        assertTrue(duplicate.catalogLinks.isEmpty())

        val oneValidOneInvalid = analyzer.analyze(
            "https://film.example/katalog/",
            html("/film/a/", "http://film.example/film/b/"),
        )
        assertEquals(GenericHtmlStatus.UNSUPPORTED, oneValidOneInvalid.status)
        assertTrue(oneValidOneInvalid.catalogLinks.isEmpty())

        val oneItem = analyzer.analyze("https://film.example/katalog/", html("/film/a/"))
        assertEquals(GenericHtmlStatus.UNSUPPORTED, oneItem.status)
        assertTrue(oneItem.catalogLinks.isEmpty())

        val sameResolvedUrl = analyzer.analyze(
            "https://film.example/katalog/",
            html("./film/a/", "film/a/"),
        )
        assertEquals(GenericHtmlStatus.UNSUPPORTED, sameResolvedUrl.status)
        assertTrue(sameResolvedUrl.catalogLinks.isEmpty())
    }

    @Test fun multipleDistinctFilmCandidatesAreAmbiguousAndSelectNothing() {
        val result = analyzer.analyze(
            "https://film.example/list/",
            resource("generic_ambiguous.html"),
        )

        assertEquals(GenericHtmlStatus.AMBIGUOUS, result.status)
        assertNull(result.title)
        assertNull(result.year)
        assertEquals(2, result.candidates.size)
        assertEquals(setOf("Aile Planı", "Yıldızlararası"), result.candidates.map { it.title }.toSet())
        assertTrue(result.mediaCandidates.isEmpty())
    }

    @Test fun missingMetadataIsUnsupported() {
        val result = analyzer.analyze(
            "https://film.example/notice",
            resource("generic_missing_metadata.html"),
        )

        assertEquals(GenericHtmlStatus.UNSUPPORTED, result.status)
        assertNull(result.title)
        assertNull(result.year)
        assertTrue(result.mediaCandidates.isEmpty())
        assertTrue(result.iframeCandidates.isEmpty())
    }

    @Test fun unsafeAndRelativeInvalidCandidatesAreRejected() {
        val result = analyzer.analyze(
            "https://film.example/film/guvenli-film/",
            resource("generic_unsafe_urls.html"),
        )

        assertEquals(GenericHtmlStatus.CONTENT_FOUND, result.status)
        assertEquals("Güvenli Film", result.title)
        assertTrue("http/javascript/userinfo/private/data URLs must be rejected", result.mediaCandidates.isEmpty())
        assertTrue(result.iframeCandidates.isEmpty())
        assertNull("non-HTTPS poster must be rejected", result.posterUrl)
    }

    @Test fun magnetOrTorrentOnlyPageIsUnsupportedWithReason() {
        val result = analyzer.analyze(
            "https://film.example/torrent-film/",
            resource("generic_magnet_only.html"),
        )

        assertEquals(GenericHtmlStatus.UNSUPPORTED, result.status)
        assertTrue(result.mediaCandidates.isEmpty())
        assertTrue(result.iframeCandidates.isEmpty())
        assertTrue(result.reason!!.contains("magnet", ignoreCase = true))
    }

    @Test fun multipleMediaCandidatesAreListedWithoutAmbiguity() {
        val html = """
            <!DOCTYPE html>
            <html><body>
              <h1>Aile Planı</h1>
              <video>
                <source src="/media/aile-plani/movie.mp4" type="video/mp4">
                <source src="/media/aile-plani/master.m3u8" type="application/x-mpegURL">
              </video>
            </body></html>
        """.trimIndent()

        val result = analyzer.analyze("https://film.example/film/aile-plani/", html)

        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, result.status)
        assertEquals(
            listOf(
                "https://film.example/media/aile-plani/movie.mp4",
                "https://film.example/media/aile-plani/master.m3u8",
            ),
            result.mediaCandidates,
        )
    }

    @Test fun malformedBaseUrlIsAParseError() {
        val html = resource("generic_jsonld_movie.html")

        assertEquals(GenericHtmlStatus.PARSE_ERROR, analyzer.analyze("not-a-url", html).status)
        assertEquals(GenericHtmlStatus.PARSE_ERROR, analyzer.analyze("http://film.example/film/x/", html).status)
        assertEquals(
            GenericHtmlStatus.PARSE_ERROR,
            analyzer.analyze("https://user:pass@film.example/film/x/", html).status,
        )
    }

    @Test fun blankHtmlIsAParseError() {
        assertEquals(GenericHtmlStatus.PARSE_ERROR, analyzer.analyze("https://film.example/", "   ").status)
        assertEquals(GenericHtmlStatus.PARSE_ERROR, analyzer.analyze("https://film.example/", "").status)
    }

    private fun resource(name: String): String =
        javaClass.getResourceAsStream("/scraper/$name")
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: error("Missing fixture resource: scraper/$name")
}
