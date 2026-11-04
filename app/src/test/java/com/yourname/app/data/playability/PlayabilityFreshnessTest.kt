package com.yourname.app.data.playability

import com.yourname.app.data.catalog.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PlayabilityFreshnessTest {
    private val source = HomeSource("list", "https://example.org/list", HomeProvider.M3U)
    private fun item(id: String) = HomeSourceItem(id, "Same title", null, "https://example.org/video.mp4",
        SourceContentIdentity.pending(ContentProvider.M3U))
    private fun record(key: String, checked: Long, ttl: Long = 100) = PlayabilityRecord(source.key,
        source.provider, key, PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, checked, ttl)

    @Test fun exactBoundaryAndClockJumpsUseActualWallClock() {
        var wall = 1_000L
        val store = PlayabilityStore()
        val entry = item("a")
        store.record(record(PlayabilityKey.of(source, entry), wall))
        val coordinator = PlayabilityCoordinator(store = store, clock = { wall })
        assertEquals(100L, coordinator.freshness(source, listOf(entry)).expiresInMillis)
        wall = 1_099
        assertEquals(1L, coordinator.freshness(source, listOf(entry)).expiresInMillis)
        wall = 1_100
        assertTrue(coordinator.freshness(source, listOf(entry)).items.isEmpty())
        assertNull(coordinator.freshness(source, listOf(entry)).expiresInMillis)
        wall = 999 // A future checkedAt is stale after a backwards wall-clock jump.
        assertTrue(coordinator.freshness(source, listOf(entry)).items.isEmpty())
        wall = 50_000
        assertTrue(coordinator.freshness(source, listOf(entry)).items.isEmpty())
    }

    @Test fun filteredDuplicateM3uStillUsesItsOriginalWindowOccurrenceKey() {
        val entries = listOf(item("a"), item("b"))
        val keys = PlayabilityKey.keys(source, entries)
        val store = PlayabilityStore()
        store.record(record(keys[0], 1_000, 100))
        store.record(record(keys[1], 1_000, 200))
        val coordinator = PlayabilityCoordinator(store = store, clock = { 1_100 })
        val fresh = coordinator.freshness(source, entries, listOf(entries[1]))
        assertEquals(listOf(entries[1]), fresh.items)
        assertEquals(100L, fresh.expiresInMillis)
    }

    @Test fun completedProbeGetsCompletionTimestampEvenAfterALongPass() = runBlocking {
        var wall = 1_000L
        val entry = item("a")
        val store = PlayabilityStore()
        val coordinator = PlayabilityCoordinator(store = store, clock = { wall }, verifier = { _, _ ->
            wall = 10_000
            record("verifier-key", 1_000)
        })
        val delivered = mutableListOf<HomeSourceItem>()
        coordinator.verifyProgressively(source, listOf(entry)) { delivered += it }
        assertEquals(listOf(entry), delivered)
        assertEquals(10_000L, store.get(source.key, PlayabilityKey.of(source, entry))!!.checkedAtMillis)
        assertEquals(100L, coordinator.freshness(source, listOf(entry)).expiresInMillis)
        wall = 10_100
        assertTrue(coordinator.freshness(source, listOf(entry)).items.isEmpty())
    }

    @Test fun ensureFreshFinalDecisionUsesCompletionClockInsteadOfCapturedPassClock() = runBlocking {
        var wall = 1_000L
        val entry = item("a")
        val coordinator = PlayabilityCoordinator(clock = { wall }, verifier = { _, _ ->
            wall = 10_000
            record("verifier-key", 1_000)
        })
        assertEquals(listOf(entry), coordinator.ensureFresh(source, listOf(entry)))
    }
}
