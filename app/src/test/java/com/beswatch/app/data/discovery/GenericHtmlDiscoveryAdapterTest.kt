package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.scraper.GenericHtmlStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * POC-02A offline tests for the generic adapter and its coordinator integration. Fetch is always
 * injected; no test touches the network or the parser's playback/verification layers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GenericHtmlDiscoveryAdapterTest {

    private val permittedSupport = WebSourceSupport(
        adapterId = GenericHtmlDiscoveryAdapter.ID,
        reachability = WebReachability.REACHABLE,
        autoSearch = WebAutoSearch.SUPPORTED,
        permission = WebPermission.GRANTED,
    )

    private fun source(url: String = MOVIE_PAGE) =
        WebDiscoverySource("site-film.example", "Web · film.example", url, permittedSupport)

    private fun request(title: String = "Aile Planı", year: String? = "2023") =
        DiscoveryRequest(title = title, originalTitle = null, year = year, imdbId = null)

    private fun adapter(html: String?): GenericHtmlDiscoveryAdapter =
        GenericHtmlDiscoveryAdapter(fetch = { html })

    private fun resolver(host: String): List<String> = listOf("93.184.216.34")

    @Test fun moviePageLookupKeepsAnalyzerStatusAndSeparatesMediaFromIframes() = runBlocking {
        val adapter = adapter(fixture("generic_jsonld_movie.html"))
        val lookup = adapter.lookup(source(), request())

        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, lookup.status)
        assertEquals("Aile Planı", lookup.title)
        assertEquals("2023", lookup.year)
        assertEquals(listOf("https://cdn.film.example/media/aile-plani/master.m3u8"), lookup.mediaCandidates)
        assertTrue(lookup.iframeCandidates.isEmpty())
        assertNotNull(lookup.hit)
        assertEquals("Aile Planı", lookup.hit!!.title)
        assertEquals(MOVIE_PAGE, lookup.hit!!.finalUrl)
    }

    @Test fun iframeOnlyLookupExposesThePlayerCandidateWithoutDirectMedia() = runBlocking {
        val adapter = adapter(fixture("generic_iframe_only.html"))
        val lookup = adapter.lookup(source(IFRAME_PAGE), request(year = null))

        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, lookup.status)
        assertTrue(lookup.mediaCandidates.isEmpty())
        assertEquals(listOf("https://film.example/player/1?ref=film"), lookup.iframeCandidates)
        assertNotNull(lookup.hit)
        assertEquals(IFRAME_PAGE, lookup.hit!!.finalUrl)
    }

    @Test fun wrongOrMissingPageYearNeverProducesAHit() = runBlocking {
        val moviePage = adapter(fixture("generic_jsonld_movie.html"))
        assertNull(moviePage.lookup(source(), request(year = "2014")).hit)
        assertNull(moviePage.lookup(source(), request(title = "Yıldızlararası", year = "2023")).hit)

        // A page without a year cannot satisfy a year-bearing request (iframe fixture has no year).
        val noYearPage = adapter(fixture("generic_iframe_only.html"))
            .lookup(source(IFRAME_PAGE), request(year = "2023"))
        assertNull(noYearPage.hit)

        // Existing coordinator rule: a request without a year matches on title alone.
        assertNotNull(moviePage.lookup(source(), request(year = null)).hit)
    }

    @Test fun ambiguousPagePreservesStatusAndProducesNoHit() = runBlocking {
        val adapter = adapter(fixture("generic_ambiguous.html"))
        val lookup = adapter.lookup(
            WebDiscoverySource("site-film.example", "Web", "https://film.example/list/", permittedSupport),
            request(),
        )

        assertEquals(GenericHtmlStatus.AMBIGUOUS, lookup.status)
        assertNull(lookup.hit)
    }

    @Test fun brokenJsonLdAndBlankFetchReturnSafeDiagnostics() = runBlocking {
        val broken = adapter(fixture("generic_broken_jsonld.html"))
            .lookup(source(), request())
        assertEquals(GenericHtmlStatus.UNSUPPORTED, broken.status)
        assertNull(broken.hit)

        val blank = adapter(null).lookup(source(), request())
        assertEquals(GenericHtmlStatus.PARSE_ERROR, blank.status)
        assertNull(blank.hit)

        val throwing = GenericHtmlDiscoveryAdapter(fetch = { error("network down") })
            .lookup(source(), request())
        assertEquals(GenericHtmlStatus.PARSE_ERROR, throwing.status)
        assertNull(throwing.hit)
    }

    @Test fun coordinatorUsesTheGenericAdapterForAPermittedSourceAndRecordsDetails() = runBlocking {
        val adapter = adapter(fixture("generic_jsonld_movie.html"))
        val coordinator = WebDiscoveryCoordinator(adapters = listOf(adapter), hostResolver = ::resolver)

        val result = coordinator.discover(listOf(source()), request()).single()

        assertEquals(WebDiscoveryStatus.FOUND, result.status)
        assertNotNull(adapter.lookupFor("site-film.example"))
        val details = adapter.lookupFor("site-film.example")!!
        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, details.status)
        assertEquals(listOf("https://cdn.film.example/media/aile-plani/master.m3u8"), details.mediaCandidates)
    }

    @Test fun unpermittedSourcePerformsNoFetchThroughTheCoordinator() = runBlocking {
        var fetches = 0
        val adapter = GenericHtmlDiscoveryAdapter(fetch = { fetches++; fixture("generic_jsonld_movie.html") })
        val coordinator = WebDiscoveryCoordinator(adapters = listOf(adapter), hostResolver = ::resolver)
        val unpermitted = WebDiscoverySource(
            "site-film.example",
            "Web · film.example",
            MOVIE_PAGE,
            WebSourceSupport(
                adapterId = null,
                reachability = WebReachability.REACHABLE,
                autoSearch = WebAutoSearch.UNSUPPORTED,
                permission = WebPermission.DENIED,
            ),
        )

        val result = coordinator.discover(listOf(unpermitted), request()).single()

        assertEquals(WebDiscoveryStatus.UNSUPPORTED, result.status)
        assertEquals(0, fetches)
    }

    @Test fun perRunDetailsCanBeClearedAndConsumedOnlyOnce() = runBlocking {
        val adapter = adapter(fixture("generic_jsonld_movie.html"))
        adapter.lookup(source(), request())
        assertNotNull(adapter.lookupFor("site-film.example"))

        adapter.beginRun()
        assertNull(adapter.lookupFor("site-film.example"))

        adapter.lookup(source(), request())
        assertNotNull(adapter.consumeLookup("site-film.example"))
        assertNull(adapter.lookupFor("site-film.example"))
    }

    @Test fun coordinatorTitleMismatchStillRejectsTheGenericHit() = runBlocking {
        val adapter = adapter(fixture("generic_jsonld_movie.html"))
        val coordinator = WebDiscoveryCoordinator(adapters = listOf(adapter), hostResolver = ::resolver)

        val result = coordinator.discover(listOf(source()), request(title = "Yıldızlararası", year = "2023")).single()

        assertEquals(WebDiscoveryStatus.NOT_FOUND, result.status)
        assertFalse(adapter.lookupFor("site-film.example")?.hit != null)
    }

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/scraper/$name")?.bufferedReader()?.use { it.readText() }
            ?: error("Missing fixture $name")

    private companion object {
        private const val MOVIE_PAGE = "https://film.example/film/aile-plani-the-family-plan/"
        private const val IFRAME_PAGE = "https://film.example/film/aile-plani/"
    }
}
