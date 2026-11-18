package com.beswatch.app.debug

import com.beswatch.app.data.discovery.DiscoveryMediaType
import com.beswatch.app.data.discovery.DiscoveryRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FullHdFilmMatcherTest {
    private fun request(
        title: String = "Big Buck Bunny",
        original: String = "Big Buck Bunny",
        year: String? = "2008",
    ) = DiscoveryRequest.movie(10378, title, original, year, "tt1254207")

    private fun row(
        title: String,
        original: String?,
        year: String?,
        path: String = "big-buck-bunny",
        prefix: String? = "film",
    ) = FullHdFilmRow(title, original, year, path, prefix)

    @Test fun exactTurkishAndOriginalTitlesMatchWithCanonicalRequestIdentity() {
        val hit = FullHdFilmMatcher.best(
            request(),
            listOf(row("Big Buck Bunny", "Big Buck Bunny", "2008")),
        )
        assertEquals("Big Buck Bunny", hit?.title)
        assertEquals("https://www.fullhdfilmizlesene.now/film/big-buck-bunny/", hit?.finalUrl)
        assertEquals(DiscoveryMediaType.MOVIE, hit?.mediaType)
        assertEquals("tt1254207", hit?.imdbId)
    }

    @Test fun localizedSiteTitleMatchesThroughDeclaredOriginalTitle() {
        val hit = FullHdFilmMatcher.best(
            request("The Pilot", "The Pilot: A Battle for Survival", "2021"),
            listOf(row("Pilot", "The Pilot", "2021", "the-pilot-letchik")),
        )
        assertEquals("https://www.fullhdfilmizlesene.now/film/the-pilot-letchik/", hit?.finalUrl)
    }

    @Test fun subtitleHeavyQueryMatchesTerseSiteRow() {
        val hit = FullHdFilmMatcher.best(
            request("The Pilot: A Battle for Survival", "The Pilot: A Battle for Survival", "2021"),
            listOf(row("The Pilot", null, "2021", "the-pilot-letchik")),
        )
        assertEquals("The Pilot: A Battle for Survival", hit?.title)
    }

    @Test fun sameYearUnrelatedTitleIsRejected() {
        assertNull(
            FullHdFilmMatcher.best(
                request("Inception", "Inception", "2010"),
                listOf(row("Vasiyetname", "Last Will", "2010", "vasiyetname")),
            ),
        )
    }

    @Test fun wrongYearAndMissingYearRowsAreRejected() {
        assertNull(
            FullHdFilmMatcher.best(
                request("Inception", "Inception", "2010"),
                listOf(row("Inception", "Inception", "2013", "inception")),
            ),
        )
        assertNull(
            FullHdFilmMatcher.best(
                request("Inception", "Inception", "2010"),
                listOf(row("Inception", "Inception", null, "inception")),
            ),
        )
    }

    @Test fun tvPrefixAndUnsafePathAreRejected() {
        assertNull(
            FullHdFilmMatcher.best(
                request(),
                listOf(row("Big Buck Bunny", "Big Buck Bunny", "2008", prefix = "dizi")),
            ),
        )
        assertNull(
            FullHdFilmMatcher.best(
                request(),
                listOf(row("Big Buck Bunny", "Big Buck Bunny", "2008", path = "../evil")),
            ),
        )
    }

    @Test fun emptyRowsNeverProduceAHit() {
        assertNull(FullHdFilmMatcher.best(request(), emptyList()))
    }
}
