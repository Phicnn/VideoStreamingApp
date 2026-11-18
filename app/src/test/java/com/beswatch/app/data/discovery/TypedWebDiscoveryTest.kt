package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.playback.PlaybackSubject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TypedWebDiscoveryTest {
    private val support = WebSourceSupport(
        adapterId = "fixture",
        reachability = WebReachability.REACHABLE,
        autoSearch = WebAutoSearch.SUPPORTED,
        permission = WebPermission.GRANTED,
    )

    private fun source() = WebDiscoverySource(
        "web-fixture",
        "Web · fixture.test",
        "https://fixture.test/",
        support,
    )

    private fun episodeRequest(season: Int = 0, episode: Int = 1) = DiscoveryRequest.episode(
        subject = PlaybackSubject.SeriesEpisode(7, season, episode),
        seriesTitle = "Test Dizisi",
        seriesOriginalTitle = "Test Show",
        firstAirYear = "2024",
        episodeTitle = "Pilot",
        airDate = "2024-01-02",
        imdbId = "tt1234567",
    )

    private fun adapter(
        hit: (DiscoveryRequest) -> DiscoveryHit?,
        hits: AtomicInteger = AtomicInteger(),
    ) = object : WebDiscoveryAdapter {
        override val id = "fixture"
        override fun allowedHosts(source: WebDiscoverySource) = setOf("fixture.test")
        override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
        override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
            hits.incrementAndGet()
            return hit(request)
        }
    }

    private fun discover(
        request: DiscoveryRequest,
        calls: AtomicInteger = AtomicInteger(),
        hit: (DiscoveryRequest) -> DiscoveryHit?,
    ): WebDiscoveryResult = runBlocking {
        WebDiscoveryCoordinator(
            adapters = listOf(adapter(hit, calls)),
            hostResolver = { listOf("93.184.216.34") },
        ).discover(listOf(source()), request).single()
    }

    @Test fun exactEpisodeIdentityIncludingSeasonZeroIsFound() {
        val result = discover(episodeRequest(season = 0, episode = 3)) { request ->
            DiscoveryHit(
                title = "Test Dizisi",
                year = "2024",
                imdbId = "tt1234567",
                requestedUrl = "https://fixture.test/show/s0e3",
                finalUrl = "https://fixture.test/show/s0e3",
                mediaType = DiscoveryMediaType.SERIES_EPISODE,
                seasonNumber = request.episode!!.seasonNumber,
                episodeNumber = request.episode!!.episodeNumber,
            )
        }
        assertEquals(WebDiscoveryStatus.FOUND, result.status)
        assertEquals("https://fixture.test/show/s0e3", result.pageUrl)
    }

    @Test fun wrongOrMissingSeasonEpisodeNeverBecomesFound() {
        for (season in listOf<Int?>(null, 0, 2)) {
            val result = discover(episodeRequest(season = 1, episode = 3)) {
                DiscoveryHit(
                    title = "Test Dizisi",
                    year = "2024",
                    requestedUrl = "https://fixture.test/show",
                    mediaType = DiscoveryMediaType.SERIES_EPISODE,
                    seasonNumber = season,
                    episodeNumber = if (season == null) null else 3,
                )
            }
            assertEquals(WebDiscoveryStatus.NOT_FOUND, result.status)
        }
    }

    @Test fun titleAndSeasonWithoutExactEpisodeIsRejected() {
        val result = discover(episodeRequest(season = 1, episode = 3)) {
            DiscoveryHit(
                title = "Test Dizisi",
                year = "2024",
                requestedUrl = "https://fixture.test/show",
                mediaType = DiscoveryMediaType.SERIES_EPISODE,
                seasonNumber = 1,
                episodeNumber = 7,
            )
        }
        assertEquals(WebDiscoveryStatus.NOT_FOUND, result.status)
    }

    @Test fun movieHitDoesNotMatchEpisodeAndEpisodeHitDoesNotMatchMovie() {
        val episodeResult = discover(episodeRequest()) {
            DiscoveryHit(
                title = "Test Dizisi",
                year = "2024",
                requestedUrl = "https://fixture.test/movie",
                mediaType = DiscoveryMediaType.MOVIE,
            )
        }
        assertEquals(WebDiscoveryStatus.NOT_FOUND, episodeResult.status)

        val movieResult = discover(DiscoveryRequest("Test Dizisi", "Test Show", "2024", "tt1234567")) {
            DiscoveryHit(
                title = "Test Dizisi",
                year = "2024",
                requestedUrl = "https://fixture.test/show",
                mediaType = DiscoveryMediaType.SERIES_EPISODE,
                seasonNumber = 0,
                episodeNumber = 1,
            )
        }
        assertEquals(WebDiscoveryStatus.NOT_FOUND, movieResult.status)
    }

    @Test fun unauthorizedSourceMakesZeroSearchRequests() {
        val calls = AtomicInteger()
        val adapter = adapter(hit = { error("search must not run") }, hits = calls)
        val blocked = source().copy(
            support = support.copy(permission = WebPermission.DENIED),
        )
        val result = runBlocking {
            WebDiscoveryCoordinator(
                adapters = listOf(adapter),
                hostResolver = { listOf("93.184.216.34") },
            ).discover(listOf(blocked), episodeRequest()).single()
        }
        assertEquals(WebDiscoveryStatus.PERMISSION_DENIED, result.status)
        assertEquals(0, calls.get())
    }

    @Test fun subjectFactoryProducesTypedEpisodeAndNoAmbiguity() {
        val request = episodeRequest(season = 0, episode = 1)
        assertEquals(DiscoveryMediaType.SERIES_EPISODE, request.mediaType)
        assertTrue(request.episode != null)
        assertEquals("tmdb:tv:7:s00e01", request.episode!!.libraryKey)
    }
}
