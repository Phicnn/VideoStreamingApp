package com.beswatch.app.debug

import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.discovery.WebHealth
import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class FullHdFilmDiscoveryAdapterTest {
    private val source = WebDiscoverySource(
        key = "fullhdfilm-live",
        label = "FullHDFilm",
        url = "https://www.fullhdfilmizlesene.now/",
        support = WebSourceSupport(
            adapterId = "fullhdfilm-discovery",
            reachability = WebReachability.UNKNOWN,
            autoSearch = WebAutoSearch.SUPPORTED,
            permission = WebPermission.GRANTED,
        ),
    )
    private val request = DiscoveryRequest.movie(10378, "Big Buck Bunny", "Big Buck Bunny", "2008", "tt1254207")

    @Test fun autocompleteJsonIsMatchedWithoutFetchingTheMoviePage() = runBlocking {
        val adapter = FullHdFilmDiscoveryAdapter(
            fetcher = HttpFetcher { _, _ ->
                HttpResponse(
                    200,
                    """[{"baslik":"Big Buck Bunny","altbaslik":"Big Buck Bunny","yil":"2008","dizilink":"big-buck-bunny","prefix":"film"}]""",
                )
            },
        )
        val hit = adapter.search(source, request)
        assertEquals("https://www.fullhdfilmizlesene.now/film/big-buck-bunny/", hit?.finalUrl)
        assertEquals("tt1254207", hit?.imdbId)
    }

    @Test fun cloudflareChallengeIsReportedAsBlockedAndVanillaBodyIsNotParsedAsJson() = runBlocking {
        val blocked = FullHdFilmDiscoveryAdapter(
            fetcher = HttpFetcher { _, _ -> HttpResponse(403, "Just a moment...") },
        )
        assertEquals(WebHealth.BLOCKED, blocked.health(source))
        assertNull(
            FullHdFilmDiscoveryAdapter(
                fetcher = HttpFetcher { _, _ -> HttpResponse(200, "exit") },
            ).search(source, request),
        )
    }

    @Test fun http200ReachableIsReportedWithoutClaimingSearchSuccess() = runBlocking {
        val adapter = FullHdFilmDiscoveryAdapter(
            fetcher = HttpFetcher { _, _ -> HttpResponse(200, "<html>home</html>") },
        )
        assertEquals(WebHealth.REACHABLE, adapter.health(source))
        assertNull(adapter.search(source, request))
    }
}
