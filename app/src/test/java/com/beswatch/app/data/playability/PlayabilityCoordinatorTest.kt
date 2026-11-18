package com.beswatch.app.data.playability

import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.SourceContentIdentity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PlayabilityCoordinatorTest {
    private val now = 10_000L
    private val source = HomeSource("list", "https://example.org/list.m3u", HomeProvider.M3U)

    @Test fun probesRunAtMostTwoAtATimeAndOnlyUpToTheShelfCeiling() = runBlocking {
        withTimeout(5_000) {
            val inside = AtomicInteger()
            val peak = AtomicInteger()
            val twoInside = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val calls = AtomicInteger()
            val coordinator = PlayabilityCoordinator(
                verifier = { from, item ->
                    calls.incrementAndGet()
                    val concurrent = inside.incrementAndGet()
                    peak.updateAndGet { maxOf(it, concurrent) }
                    if (concurrent == PlayabilityCoordinator.MAX_CONCURRENT) twoInside.complete(Unit)
                    try { release.await() } finally { inside.decrementAndGet() }
                    verified(from, item)
                },
                clock = { now })
            val task = async { coordinator.ensureFresh(source, (0 until HomeSources.MAX_SHELF_ITEMS + 50).map { item(it) }, now) }
            twoInside.await()
            assertEquals(PlayabilityCoordinator.MAX_CONCURRENT, peak.get())
            assertEquals(PlayabilityCoordinator.MAX_CONCURRENT, inside.get())
            release.complete(Unit)
            val rendered = task.await()
            // The page exceeds the ceiling, so removing the clamp would render and probe every item.
            assertEquals(HomeSources.MAX_SHELF_ITEMS, rendered.size)
            assertEquals(HomeSources.MAX_SHELF_ITEMS, calls.get())
            assertTrue(peak.get() <= PlayabilityCoordinator.MAX_CONCURRENT)
        }
    }

    @Test fun freshRecordsSkipTheVerifierAndStaleRecordsAreReVerified() = runBlocking {
        val store = PlayabilityStore()
        val verifiedIds = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, item -> verifiedIds += item.id; verified(from, item) },
            store = store,
            clock = { now })
        val items = (0 until 2).map { item(it) }
        val keys = PlayabilityKey.keys(source, items)
        store.record(verified(source, items[0]).copy(contentKey = keys[0], checkedAtMillis = now - 1))
        // Exactly at the provider TTL is already stale: the window is half-open.
        store.record(verified(source, items[1]).copy(contentKey = keys[1],
            checkedAtMillis = now - PlayabilityTtl.of(HomeProvider.M3U)))

        val rendered = coordinator.ensureFresh(source, items, now)

        assertEquals(listOf("id1"), verifiedIds)
        assertEquals(listOf("id0", "id1"), rendered.map { it.id })
        assertTrue(store.isFresh(source.key, keys[0], now))
        assertTrue(store.isFresh(source.key, keys[1], now))
    }

    @Test fun cancelledScopeStopsFurtherProbes() = runBlocking {
        withTimeout(5_000) {
            val entered = CompletableDeferred<Unit>()
            val calls = AtomicInteger()
            val coordinator = PlayabilityCoordinator(
                verifier = { _, _ ->
                    calls.incrementAndGet()
                    entered.complete(Unit)
                    awaitCancellation()
                },
                clock = { now })
            val task = async { runCatching { coordinator.ensureFresh(source, (0 until 10).map { item(it) }, now) } }
            entered.await()
            delay(100)
            assertEquals(PlayabilityCoordinator.MAX_CONCURRENT, calls.get())
            task.cancelAndJoin()
            val stoppedAt = calls.get()
            delay(100)
            assertEquals("no probe may start after cancellation", stoppedAt, calls.get())
            assertTrue(stoppedAt <= PlayabilityCoordinator.MAX_CONCURRENT)
        }
    }

    @Test fun anUnexpectedVerifierFailureIsRecordedAsFailedAndNeverRendered() = runBlocking {
        val store = PlayabilityStore()
        val coordinator = PlayabilityCoordinator(
            verifier = { _, _ -> error("unexpected verifier crash") },
            store = store,
            clock = { now })
        val items = listOf(item(0))

        val rendered = coordinator.ensureFresh(source, items, now)

        assertTrue(rendered.isEmpty())
        val record = store.get(source.key, PlayabilityKey.of(source, items[0]))
        assertEquals(PlayabilityState.FAILED, record?.state)
        assertEquals(ArchiveErrorKind.NETWORK, record?.failure)
        assertEquals(0L, record?.ttlMillis)
    }

    @Test fun freshRecordsAreDeliveredBeforeAnyProbeStarts() = runBlocking {
        withTimeout(5_000) {
            val store = PlayabilityStore()
            val items = (0 until 2).map { item(it) }
            val keys = PlayabilityKey.keys(source, items)
            store.record(verified(source, items[0]).copy(contentKey = keys[0], checkedAtMillis = now - 1))
            val probeStarted = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val delivered = mutableListOf<String>()
            val coordinator = PlayabilityCoordinator(
                verifier = { from, entry -> probeStarted.complete(Unit); release.await(); verified(from, entry) },
                store = store,
                clock = { now })

            val task = async { coordinator.verifyProgressively(source, items, now) { delivered += it.id } }

            probeStarted.await()
            assertEquals("the fresh card is visible before the probe started", listOf("id0"), delivered)
            release.complete(Unit)
            task.await()
            assertEquals(listOf("id0", "id1"), delivered)
        }
    }

    @Test fun verifiedItemsAreDeliveredAsTheirProbesComplete() = runBlocking {
        withTimeout(5_000) {
            val gates = (0 until 2).associate { "id$it" to CompletableDeferred<Unit>() }
            val entered = mutableListOf<String>()
            val delivered = mutableListOf<String>()
            val coordinator = PlayabilityCoordinator(
                verifier = { from, entry -> entered += entry.id; gates.getValue(entry.id).await(); verified(from, entry) },
                clock = { now })

            val task = async { coordinator.verifyProgressively(source, (0 until 2).map { item(it) }, now) { delivered += it.id } }
            while (entered.size < 2) yield()
            gates.getValue("id1").complete(Unit)
            while (delivered.isEmpty()) yield()
            assertEquals(listOf("id1"), delivered)
            gates.getValue("id0").complete(Unit)
            task.await()
            assertEquals(listOf("id1", "id0"), delivered)
        }
    }

    @Test fun fourConsecutiveFailuresAbortTheRestOfThePage() = runBlocking {
        val calls = mutableListOf<String>()
        val delivered = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, entry -> calls += entry.id; failed(from, entry) },
            clock = { now })

        coordinator.verifyProgressively(source, (0 until 10).map { item(it) }, now) { delivered += it.id }

        assertEquals(PlayabilityCoordinator.ABORT_AFTER_FAILURES, calls.size)
        assertTrue("aborted entries are never delivered", delivered.isEmpty())
    }

    @Test fun cancellationStopsDeliveryAndProbingButKeepsCompletedRecords() = runBlocking {
        withTimeout(5_000) {
            val store = PlayabilityStore()
            val items = (0 until 10).map { item(it) }
            val entered = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Unit>()
            val calls = AtomicInteger()
            val delivered = mutableListOf<String>()
            val coordinator = PlayabilityCoordinator(
                verifier = { from, entry ->
                    calls.incrementAndGet()
                    if (entry.id == "id0") { entered.complete(Unit); gate.await() }
                    verified(from, entry)
                },
                store = store,
                clock = { now })

            val task = async { coordinator.verifyProgressively(source, items, now) { delivered += it.id } }
            entered.await()
            while (delivered.isEmpty()) yield()
            task.cancelAndJoin()
            val deliveredAtCancel = delivered.toList()
            val callsAtCancel = calls.get()
            gate.complete(Unit)
            delay(100)

            assertEquals(deliveredAtCancel, delivered)
            assertEquals("no probe may start after cancellation", callsAtCancel, calls.get())
            assertTrue(deliveredAtCancel.contains("id1"))
            assertNotNull(store.get(source.key, PlayabilityKey.of(source, item(1))))
            assertEquals(PlayabilityState.VERIFIED, store.get(source.key, PlayabilityKey.of(source, item(1)))?.state)
        }
    }

    @Test fun progressiveUnexpectedVerifierFailureIsFailedNetworkAndNeverDelivered() = runBlocking {
        val store = PlayabilityStore()
        val entry = item(0)
        val delivered = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { _, _ -> error("unexpected verifier crash") },
            store = store,
            clock = { now })

        coordinator.verifyProgressively(source, listOf(entry), now) { delivered += it.id }

        assertTrue(delivered.isEmpty())
        val record = store.get(source.key, PlayabilityKey.of(source, entry))
        assertEquals(PlayabilityState.FAILED, record?.state)
        assertEquals(ArchiveErrorKind.NETWORK, record?.failure)
    }

    @Test fun knownFailuresDoNotCountTowardTheAbort() = runBlocking {
        val items = (0 until 5).map { item(it) }
        val store = PlayabilityStore()
        (0..3).forEach { index ->
            store.record(PlayabilityRecord(source.key, source.provider, PlayabilityKey.of(source, items[index]),
                PlayabilityState.FAILED, null, now, 0L, ArchiveErrorKind.UNAVAILABLE))
        }
        val calls = mutableListOf<String>()
        val delivered = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, entry ->
                calls += entry.id
                if (entry == items[4]) verified(from, entry) else failed(from, entry)
            }, store = store, clock = { now })
        val measurement = coordinator.measurement(5)
        coordinator.verifyProgressively(source, items, measurement = measurement) { delivered += it.id }

        assertEquals(listOf(items[4].id), delivered)
        assertEquals(5, calls.size)
        val summary = measurement.summary()!!
        assertEquals(VerificationMeasurement.End.COMPLETED, summary.end)
        assertEquals(0, summary.count(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT))
        assertEquals(4, summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
    }

    @Test fun interleavedKnownFailureNeitherIncrementsNorResetsTheNewFailureStreak() = runBlocking {
        val items = (0 until 7).map { item(it) }
        val store = PlayabilityStore()
        store.record(failed(source, items[2]).copy(contentKey = PlayabilityKey.of(source, items[2])))
        val calls = mutableListOf<String>()
        val delivered = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, entry -> calls += entry.id; failed(from, entry) },
            store = store, clock = { now })
        val measurement = coordinator.measurement(items.size)

        coordinator.verifyProgressively(source, items, measurement = measurement) { delivered += it.id }

        // Four new failures span the known failure at index 2. Counting it aborts at index 3;
        // resetting on it instead probes through index 6. Neither may change the exact stop at 4.
        assertEquals(listOf("id0", "id1", "id2", "id3", "id4"), calls)
        assertTrue(delivered.isEmpty())
        val summary = measurement.summary()!!
        assertEquals(VerificationMeasurement.End.EARLY_ABORT, summary.end)
        assertEquals(5, summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
        assertEquals(2, summary.count(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT))
        assertEquals(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT, summary.outcomes[5])
        assertEquals(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT, summary.outcomes[6])
    }

    @Test fun slowGoodProbeIsNotSuppressedByFastKnownFailures() = runBlocking {
        withTimeout(5_000) {
            val items = (0 until 5).map { item(it) }
            val store = PlayabilityStore()
            (0..3).forEach { index ->
                store.record(PlayabilityRecord(source.key, source.provider, PlayabilityKey.of(source, items[index]),
                    PlayabilityState.FAILED, null, now, 0L, ArchiveErrorKind.UNAVAILABLE))
            }
            val entered = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Unit>()
            val delivered = mutableListOf<String>()
            val coordinator = PlayabilityCoordinator(
                verifier = { from, entry ->
                    if (entry == items[4]) { entered.complete(Unit); gate.await(); verified(from, entry) }
                    else failed(from, entry)
                }, store = store, clock = { now })
            val task = async { coordinator.verifyProgressively(source, items) { delivered += it.id } }
            entered.await()
            gate.complete(Unit)
            task.await()

            assertEquals(listOf(items[4].id), delivered)
            assertEquals(PlayabilityState.VERIFIED, store.get(source.key, PlayabilityKey.of(source, items[4]))?.state)
        }
    }

    @Test fun continuationFromIndexFiveProbesTheRestAndVerifiesSix() = runBlocking {
        val items = (0 until 7).map { item(it) }
        val store = PlayabilityStore()
        (0..5).forEach { index ->
            store.record(PlayabilityRecord(source.key, source.provider, PlayabilityKey.of(source, items[index]),
                PlayabilityState.FAILED, null, now, 0L, ArchiveErrorKind.UNAVAILABLE))
        }
        val started = mutableListOf<Int>()
        val delivered = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, entry -> if (entry == items[6]) verified(from, entry) else failed(from, entry) },
            store = store, clock = { now })
        val measurement = coordinator.measurement(7)
        coordinator.verifyProgressively(source, items, probeStartIndex = 5, measurement = measurement,
            onProbeStarted = { started += it }) { delivered += it.id }

        assertEquals(listOf(5, 6), started.take(2))
        assertEquals(listOf(items[6].id), delivered)
        val summary = measurement.summary()!!
        assertEquals(5, summary.probeStart)
        assertEquals(5, summary.firstProbe)
        assertEquals(PlayabilityState.VERIFIED, store.get(source.key, PlayabilityKey.of(source, items[6]))?.state)
    }

    private fun item(index: Int) = HomeSourceItem("id$index", "Title $index", null,
        "https://cdn.example.org/$index.mp4", SourceContentIdentity.pending(ContentProvider.M3U))

    private fun verified(source: HomeSource, item: HomeSourceItem, checkedAt: Long = now) =
        PlayabilityRecord(source.key, source.provider, item.id, PlayabilityState.VERIFIED,
            PlayabilityEvidence.STREAM_PROBE, checkedAt, PlayabilityTtl.of(source.provider))

    private fun failed(source: HomeSource, item: HomeSourceItem) =
        PlayabilityRecord(source.key, source.provider, item.id, PlayabilityState.FAILED, null, now, 0L,
            ArchiveErrorKind.UNAVAILABLE)
}
