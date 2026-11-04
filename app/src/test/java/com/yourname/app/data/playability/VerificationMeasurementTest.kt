package com.yourname.app.data.playability

import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.catalog.*
import com.yourname.app.data.playability.VerificationMeasurement.End
import com.yourname.app.data.playability.VerificationMeasurement.Outcome
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class VerificationMeasurementTest {
    private val source = HomeSource("list", "https://example.org/list", HomeProvider.M3U)
    private val items = (0..5).map { HomeSourceItem("id$it", "Title $it", null,
        "https://example.org/$it.mp4", SourceContentIdentity.pending(ContentProvider.M3U)) }
    private fun record(item: HomeSourceItem, failure: ArchiveErrorKind? = null) = PlayabilityRecord(
        source.key, source.provider, item.id,
        if (failure == null) PlayabilityState.VERIFIED else PlayabilityState.FAILED,
        if (failure == null) PlayabilityEvidence.STREAM_PROBE else null,
        10_000, if (failure == null) PlayabilityTtl.of(source.provider) else 0, failure)

    private fun reconciles(summary: VerificationMeasurement.Summary) {
        assertEquals(6, summary.windowSize)
        assertEquals(6, Outcome.values().sumOf { summary.count(it) })
    }

    @Test fun cacheSuccessFailureAndMonotonicTimingAreSeparateFromPublication() = runBlocking {
        var elapsed = 100L
        val store = PlayabilityStore()
        store.record(record(items[0]).copy(contentKey = PlayabilityKey.of(source, items[0])))
        val coordinator = PlayabilityCoordinator(store = store, clock = { 10_000 }, monotonicClock = { elapsed },
            verifier = { _, item -> record(item, if (item == items[1]) ArchiveErrorKind.NETWORK else null) })
        val measurement = coordinator.measurement(6)
        var published = 0
        coordinator.verifyProgressively(source, items, measurement = measurement) {
            measurement.published(++published)
            // Simulate the UI observation on a later frame, independently of the callback.
            if (published == 1) { elapsed = 170; measurement.visibleCard() }
            elapsed = 350
        }
        val summary = measurement.summary()!!
        reconciles(summary)
        assertEquals(1, summary.count(Outcome.CACHE_VERIFIED))
        assertEquals(4, summary.count(Outcome.NEW_VERIFIED))
        assertEquals(1, summary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(5, summary.publishedCards)
        assertEquals(250L, summary.totalMillis)
        assertEquals(70L, summary.firstNonemptyRailPreDrawMillis)
        elapsed = 900
        measurement.visibleCard()
        assertEquals(summary, measurement.summary())
        assertFalse(summary.diagnostic().contains("example.org"))
        assertFalse(summary.diagnostic().contains("Title"))
    }

    @Test fun deadlineDistinguishesTwoActiveFromFourQueuedWithoutWritingFailures() = runBlocking {
        val store = PlayabilityStore()
        val coordinator = PlayabilityCoordinator(store = store, clock = { 10_000 },
            verifier = { _, _ -> awaitCancellation() })
        val measurement = coordinator.measurement(6)
        coordinator.verifyProgressively(source, items, measurement = measurement, deadlineMillis = 100) { fail() }
        val summary = measurement.summary()!!
        reconciles(summary)
        assertEquals(End.DEADLINE, summary.end)
        assertEquals(2, summary.count(Outcome.ACTIVE_DEADLINE))
        assertEquals(4, summary.count(Outcome.QUEUED_DEADLINE))
        assertEquals(0, summary.count(Outcome.COMPLETED_FAILURE))
        assertNull(summary.firstNonemptyRailPreDrawMillis)
        items.forEach { assertNull(store.get(source.key, PlayabilityKey.of(source, it))) }
    }

    @Test fun lifecycleCancellationIsNotADeadlineOrFailedProbe() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        var calls = 0
        val coordinator = PlayabilityCoordinator(verifier = { _, _ ->
            if (++calls == 2) entered.complete(Unit)
            awaitCancellation()
        })
        val measurement = coordinator.measurement(6)
        val job = launch { coordinator.verifyProgressively(source, items, measurement = measurement) {} }
        entered.await(); job.cancelAndJoin()
        val summary = measurement.summary()!!
        reconciles(summary)
        assertEquals(End.CANCELLED, summary.end)
        assertEquals(2, summary.count(Outcome.ACTIVE_CANCELLED))
        assertEquals(4, summary.count(Outcome.QUEUED_CANCELLED))
        assertEquals(0, summary.count(Outcome.COMPLETED_FAILURE))
    }

    @Test fun earlyAbortMarksOnlyCompletedProbesFailed() = runBlocking {
        val coordinator = PlayabilityCoordinator(verifier = { _, item -> record(item, ArchiveErrorKind.NETWORK) })
        val measurement = coordinator.measurement(6)
        coordinator.verifyProgressively(source, items, measurement = measurement) { fail() }
        val summary = measurement.summary()!!
        reconciles(summary)
        assertEquals(End.EARLY_ABORT, summary.end)
        assertEquals(4, summary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(2, summary.count(Outcome.QUEUED_EARLY_ABORT))
    }

    @Test fun rateLimitCountsCompletedSuccessEvenWhenItsDeliveryIsSuppressed() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val coordinator = PlayabilityCoordinator(verifier = { _, item ->
            if (item == items[0]) { release.await(); record(item) }
            else record(item, ArchiveErrorKind.RATE_LIMIT)
        })
        val measurement = coordinator.measurement(6)
        coordinator.verifyProgressively(source, items, measurement = measurement,
            onRateLimited = { release.complete(Unit); true }) { fail("abort suppresses delivery") }
        val summary = measurement.summary()!!
        reconciles(summary)
        assertEquals(End.RATE_LIMIT, summary.end)
        assertEquals(1, summary.count(Outcome.NEW_VERIFIED))
        assertEquals(1, summary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(4, summary.count(Outcome.QUEUED_RATE_LIMIT))
        assertEquals(0, summary.publishedCards)
    }

    @Test fun rateLimitWithoutSingleOriginPolicyUsesOrdinaryAbort() = runBlocking {
        val coordinator = PlayabilityCoordinator(verifier = { _, item -> record(item, ArchiveErrorKind.RATE_LIMIT) })
        val measurement = coordinator.measurement(6)
        coordinator.verifyProgressively(source, items, measurement = measurement) {}
        val summary = measurement.summary()!!
        assertEquals(End.EARLY_ABORT, summary.end)
        assertEquals(4, summary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(2, summary.count(Outcome.QUEUED_EARLY_ABORT))
    }
}
