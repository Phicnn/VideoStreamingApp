package com.beswatch.app.data.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionStoreTest {
    private fun candidate(id: String = "c1") = PlaybackCandidate(
        candidateId = id,
        sourceKey = "source",
        tmdbKey = "tmdb:movie:42",
        pageUrl = "https://page.fixture.test/movie",
        resolverId = "fixture",
        authorization = PlaybackAuthorization.GRANTED,
        allowedHosts = setOf("media.fixture.test"),
    )

    @org.junit.Before fun clear() = PlaybackSessionStore.clear()
    @org.junit.After fun cleanup() = PlaybackSessionStore.clear()

    @Test fun sessionCarriesCandidatesWithoutLeakingIntoIntent() {
        val id = PlaybackSessionStore.create(listOf(candidate()), "fixture", "tmdb:movie:42", "Film")
        val session = requireNotNull(PlaybackSessionStore.get(id))
        assertEquals("tmdb:movie:42", session.tmdbKey)
        assertEquals("fixture", session.resolverId)
        assertFalse("No resolved URL is stored before resolution", session.candidates.single().pageUrl.isBlank())
        assertEquals(1, session.candidates.size)
        assertNotEquals(id, PlaybackSessionStore.create(listOf(candidate("c2")), "fixture", "tmdb:movie:42", "Film"))
    }

    @Test fun sessionExpiresAndCanBeRemoved() {
        val id = PlaybackSessionStore.create(listOf(candidate()), "fixture", "tmdb:movie:42", "Film", nowMillis = 1_000)
        assertNull(PlaybackSessionStore.get(id, nowMillis = 61_000))
        val live = PlaybackSessionStore.create(listOf(candidate()), "fixture", "tmdb:movie:42", "Film", nowMillis = 2_000)
        assertTrue(PlaybackSessionStore.get(live, nowMillis = 3_000) != null)
        PlaybackSessionStore.remove(live)
        assertNull(PlaybackSessionStore.get(live, nowMillis = 3_000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun moreThanThreeCandidatesAreRejected() {
        PlaybackSessionStore.create(
            (1..4).map { candidate("c$it") }, "fixture", "tmdb:movie:42", "Film",
        )
    }

    @Test fun productionProviderAndResolverAreEmpty() {
        assertNull(PlaybackCandidateProviders.production())
        PlaybackResolverRegistry.clear()
        assertNull(PlaybackResolverRegistry.find("fixture"))
    }
}
