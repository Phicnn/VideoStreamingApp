package com.beswatch.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeNavigationTest {
    private val episodes = mapOf(
        0 to listOf(EpisodeRef(0, 1), EpisodeRef(0, 2)),
        1 to listOf(EpisodeRef(1, 1), EpisodeRef(1, 2), EpisodeRef(1, 3)),
        2 to listOf(EpisodeRef(2, 1)),
        99 to listOf(EpisodeRef(99, 4)),
    )

    @Test fun nextEpisodeStaysInSeasonThenAdvancesToTheNextRealSeason() {
        assertEquals(EpisodeRef(1, 2), EpisodeNavigation.next(1, 1, episodes))
        assertEquals(EpisodeRef(1, 3), EpisodeNavigation.next(1, 2, episodes))
        assertEquals(EpisodeRef(2, 1), EpisodeNavigation.next(1, 3, episodes))
        assertEquals(EpisodeRef(99, 4), EpisodeNavigation.next(2, 1, episodes))
        assertNull(EpisodeNavigation.next(99, 4, episodes))
    }

    @Test fun seasonSpecialZeroAndLargeNumbersArePreserved() {
        assertEquals(EpisodeRef(0, 2), EpisodeNavigation.previous(1, 1, episodes))
        assertEquals(EpisodeRef(0, 2), EpisodeNavigation.next(0, 1, episodes))
        assertEquals(EpisodeRef(99, 4), EpisodeNavigation.next(2, 99, episodes))
    }
}
