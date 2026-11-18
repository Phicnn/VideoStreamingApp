package com.beswatch.app.data.playback

import com.beswatch.app.data.discovery.DiscoveryHit
import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoveryResult
import com.beswatch.app.data.discovery.WebDiscoveryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSubjectTest {
    @Test fun movieAndEpisodeKeysAreCanonicalAndDistinct() {
        assertEquals("tmdb:movie:42", PlaybackSubject.Movie(42).libraryKey)
        assertEquals(
            "tmdb:tv:42:s00e01",
            PlaybackSubject.SeriesEpisode(42, 0, 1).libraryKey,
        )
        assertEquals(
            "tmdb:tv:42:s01e02",
            PlaybackSubject.SeriesEpisode(42, 1, 2).libraryKey,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun movieRequiresPositiveTmdbId() {
        PlaybackSubject.Movie(0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun episodeRejectsNegativeSeason() {
        PlaybackSubject.SeriesEpisode(42, -1, 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun episodeRejectsNegativeEpisode() {
        PlaybackSubject.SeriesEpisode(42, 0, -1)
    }

    @Test fun sessionCarriesTypedEpisodeAndResumeHintWithoutChangingIntentTransport() {
        val subject = PlaybackSubject.SeriesEpisode(42, 0, 1)
        val candidate = PlaybackCandidate(
            candidateId = "episode-candidate",
            sourceKey = "fixture",
            tmdbKey = subject.libraryKey,
            pageUrl = "https://fixture.test/show",
            resolverId = "fixture",
            authorization = PlaybackAuthorization.GRANTED,
            allowedHosts = setOf("fixture.test"),
            subject = subject,
        )
        PlaybackSessionStore.clear()
        val id = PlaybackSessionStore.create(
            candidates = listOf(candidate),
            resolverId = "fixture",
            tmdbKey = subject.libraryKey,
            title = "Dizi S0E1",
            subject = subject,
            posterUrl = null,
            startPositionMillis = 12_000,
        )
        val session = requireNotNull(PlaybackSessionStore.get(id))
        assertEquals(subject, session.subject)
        assertEquals(12_000, session.startPositionMillis)
        assertEquals("tmdb:tv:42:s00e01", session.tmdbKey)
        assertEquals(subject, session.candidates.single().subject)
        PlaybackSessionStore.clear()
    }

    @Test fun legacyMovieProviderStillWorksAndEpisodeHasNoImplicitCandidate() {
        val movieProvider = object : PlaybackCandidateProvider {
            override fun candidateFor(
                sourceKey: String,
                movieTmdbId: Int,
                discovery: WebDiscoveryResult,
            ) = PlaybackCandidate(
                candidateId = "movie",
                sourceKey = sourceKey,
                tmdbKey = "tmdb:movie:$movieTmdbId",
                pageUrl = "https://fixture.test/movie",
                authorization = PlaybackAuthorization.GRANTED,
                subject = PlaybackSubject.Movie(movieTmdbId),
            )
        }
        val discovery = WebDiscoveryResult(
            "fixture", "Fixture", WebDiscoveryStatus.FOUND, "https://fixture.test/movie",
        )
        assertEquals(
            "movie",
            movieProvider.candidateFor("fixture", PlaybackSubject.Movie(7), discovery)?.candidateId,
        )
        assertNull(
            movieProvider.candidateFor(
                "fixture",
                PlaybackSubject.SeriesEpisode(7, 0, 1),
                discovery,
            ),
        )
        assertTrue(PlaybackCandidateProviders.production() == null)
    }
}

/** Compile-only guard that the legacy constructor remains source-compatible. */
private fun legacyDiscoveryRequest() = DiscoveryRequest("Film", null, "2024")

/** Compile-only guard that old movie hits remain valid. */
private fun legacyDiscoveryHit() = DiscoveryHit("Film", null, "2024", null, "https://fixture.test/movie")
