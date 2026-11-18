package com.beswatch.app.debug

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoveryCoordinator
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.discovery.WebDiscoveryStatus
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PrototypeWebFlowTest {
    private val source = WebDiscoverySource(
        key = PrototypePlaybackCandidateProvider.SOURCE_KEY,
        label = "Kontrollü Prototip",
        url = "https://example.com/film/big-buck-bunny",
        support = WebSourceSupport(
            adapterId = "prototype-fixture",
            reachability = WebReachability.REACHABLE,
            autoSearch = WebAutoSearch.SUPPORTED,
            permission = WebPermission.GRANTED,
        ),
    )
    private val request = DiscoveryRequest.movie(10378, "Big Buck Bunny", "Big Buck Bunny", "2008", "tt1254207")

    @Before fun reset() {
        PlaybackHostRegistry.clear()
        PlaybackSessionStore.clear()
    }

    @After fun cleanup() {
        PlaybackHostRegistry.clear()
        PlaybackSessionStore.clear()
    }

    @Test fun fixtureDiscoveryProducesAControlledCandidateWhoseHostsMustBeGranted() = runBlocking {
        val result = WebDiscoveryCoordinator(
            adapters = listOf(PrototypeFixtureDiscoveryAdapter()),
            hostResolver = { listOf("93.184.216.34") },
        ).discover(listOf(source), request).single()
        assertEquals(WebDiscoveryStatus.FOUND, result.status)
        assertEquals("https://example.com/film/big-buck-bunny", result.pageUrl)

        val candidate = PrototypePlaybackCandidateProvider.candidateFor(
            PrototypePlaybackCandidateProvider.SOURCE_KEY,
            10378,
            result,
        )
        assertNotNull(candidate)
        requireNotNull(candidate)
        assertEquals(PlaybackAuthorization.GRANTED, candidate.authorization)
        assertEquals(PlaybackCapability.DIRECT_HLS, candidate.capability)
        assertEquals("tmdb:movie:10378", candidate.tmdbKey)
        assertEquals(setOf("test-streams.mux.dev"), candidate.allowedHosts)

        assertTrue(
            PlaybackHostRegistry.register(
                PrototypePlaybackResolver.id,
                setOf("test-streams.mux.dev"),
            ),
        )
        val resolved = PrototypePlaybackResolver.resolve(candidate)
        assertEquals("https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", resolved.uri)
        assertEquals(
            setOf("test-streams.mux.dev"),
            PlaybackHostRegistry.authorizedHosts(
                PrototypePlaybackResolver.id,
                candidate.allowedHosts + resolved.allowedHosts,
            ),
        )
        val session = PlaybackSessionStore.create(
            listOf(candidate),
            PrototypePlaybackResolver.id,
            candidate.tmdbKey,
            "Big Buck Bunny",
            subject = candidate.subject,
        )
        assertEquals(1, PlaybackSessionStore.get(session)?.candidates?.size)
    }

    @Test fun resolverCannotAddAnUnregisteredCdnHost() {
        PlaybackHostRegistry.register(PrototypePlaybackResolver.id, setOf("test-streams.mux.dev"))
        assertNull(
            PlaybackHostRegistry.authorizedHosts(
                PrototypePlaybackResolver.id,
                setOf("test-streams.mux.dev", "new-cdn.example"),
            ),
        )
    }

    @Test fun fixtureProviderRejectsForeignSourceAndFixtureDiscoveryIsMovieOnly() = runBlocking {
        val result = WebDiscoveryCoordinator(
            adapters = listOf(PrototypeFixtureDiscoveryAdapter()),
            hostResolver = { listOf("93.184.216.34") },
        ).discover(listOf(source), request).single()
        assertNull(PrototypePlaybackCandidateProvider.candidateFor("fullhdfilm-live", 10378, result))
        assertEquals(
            WebDiscoveryStatus.NOT_FOUND,
            WebDiscoveryCoordinator(
                adapters = listOf(PrototypeFixtureDiscoveryAdapter()),
                hostResolver = { listOf("93.184.216.34") },
            ).discover(
                listOf(source),
                DiscoveryRequest.episode(
                    subject = com.beswatch.app.data.playback.PlaybackSubject.SeriesEpisode(1, 0, 1),
                    seriesTitle = "Fixture Show",
                    seriesOriginalTitle = null,
                    firstAirYear = "2020",
                    episodeTitle = "Pilot",
                    airDate = "2020-01-01",
                ),
            ).single().status,
        )
    }
}
