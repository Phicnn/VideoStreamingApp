package com.beswatch.app.data.playability

import com.beswatch.app.data.catalog.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PlayabilityContinuationTest {
    private val source = HomeSource("list", "https://example.org/list", HomeProvider.M3U)
    // Deliberate normalized duplicates: rotating the input instead of scheduling would change keys.
    private val items = (0..3).map { HomeSourceItem("id$it", "Same title", null,
        "https://example.org/video.mp4?signature=$it", SourceContentIdentity.pending(ContentProvider.M3U)) }
    private fun verified(item: HomeSourceItem) = PlayabilityRecord(source.key, source.provider, item.id,
        PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, 10_000, 60_000)

    @Test fun schedulingRotatesButCacheDeliveryKeysAndOutcomeIndicesStayCanonical() = runBlocking {
        val store = PlayabilityStore()
        val keys = PlayabilityKey.keys(source, items)
        store.record(verified(items[1]).copy(contentKey = keys[1]))
        val starts = mutableListOf<Int>()
        val delivered = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(store = store, clock = { 10_000 }, verifier = { _, item ->
            assertEquals("cache arrives before the first pending probe", "id1", delivered.first())
            verified(item)
        })
        val measurement = coordinator.measurement(items.size)
        coordinator.verifyProgressively(source, items, probeStartIndex = 2,
            onProbeStarted = { starts += it }, measurement = measurement) { delivered += it.id }
        assertEquals(listOf(2, 3, 0), starts)
        assertEquals(listOf("id1", "id2", "id3", "id0"), delivered)
        assertEquals(VerificationMeasurement.Outcome.CACHE_VERIFIED, measurement.summary()!!.outcomes[1])
        for (index in listOf(0, 2, 3)) {
            assertEquals(VerificationMeasurement.Outcome.NEW_VERIFIED, measurement.summary()!!.outcomes[index])
        }
        keys.forEach { assertTrue(store.isFresh(source.key, it, 10_000)) }
        assertEquals(items, coordinator.freshness(source, items).items)
    }

    @Test fun cancelledRotatedPassCannotStartQueuedProbesAfterLateResultsReleasePermits() = runBlocking {
        withTimeout(5_000) {
            val started = mutableListOf<Int>()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val inside = AtomicInteger()
            val peak = AtomicInteger()
            val coordinator = PlayabilityCoordinator(clock = { 10_000 }, verifier = { _, item ->
                val concurrent = inside.incrementAndGet()
                peak.updateAndGet { maxOf(it, concurrent) }
                if (concurrent == 2) entered.complete(Unit)
                try { withContext(NonCancellable) { release.await() } } finally { inside.decrementAndGet() }
                verified(item)
            })
            val job = launch {
                coordinator.verifyProgressively(source, items, probeStartIndex = 2,
                    onProbeStarted = { started += it }) {}
            }
            entered.await()
            assertEquals(listOf(2, 3), started)
            job.cancel()
            release.complete(Unit)
            job.join()
            assertEquals("cancelled queued entries cannot advance continuation", listOf(2, 3), started)
            assertEquals(2, peak.get())
            assertEquals(0, inside.get())
        }
    }
}
