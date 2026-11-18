package com.beswatch.app.data.playability

import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.*
import com.beswatch.app.data.playability.VerificationMeasurement.End
import com.beswatch.app.data.playability.VerificationMeasurement.Outcome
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
        assertEquals("the failure histogram must reconcile with completed failures",
            summary.count(Outcome.COMPLETED_FAILURE),
            ArchiveErrorKind.values().sumOf { summary.failureCount(it) } + summary.failureUnknown)
    }

    private fun assertZeroHistogram(summary: VerificationMeasurement.Summary) {
        ArchiveErrorKind.values().forEach { assertEquals(0, summary.failureCount(it)) }
        assertEquals(0, summary.failureUnknown)
    }

    private fun histogram(summary: VerificationMeasurement.Summary) =
        summary.diagnostic().substringAfter("failureKinds=").substringBefore(" published=")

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
        assertEquals(1, summary.failureCount(ArchiveErrorKind.NETWORK))
        ArchiveErrorKind.values().filter { it != ArchiveErrorKind.NETWORK }
            .forEach { assertEquals(0, summary.failureCount(it)) }
        assertEquals(0, summary.failureUnknown)
        assertEquals("ACCESS:0,NETWORK:1,TIMEOUT:0,PARSE:0,UNAVAILABLE:0,RATE_LIMIT:0,UNKNOWN:0",
            histogram(summary))
        assertEquals(5, summary.publishedCards)
        assertEquals(250L, summary.totalMillis)
        assertEquals(70L, summary.firstNonemptyRailPreDrawMillis)
        elapsed = 900
        measurement.visibleCard()
        assertEquals(summary, measurement.summary())
        val diagnostic = summary.diagnostic()
        assertFalse(diagnostic.contains("http"))
        assertFalse(diagnostic.contains("archive:"))
        assertFalse(diagnostic.contains(PlayabilityKey.of(source, items[0])))
        assertFalse(diagnostic.contains(items[0].title))
        assertFalse(diagnostic.contains("example.org"))
        assertFalse(diagnostic.contains("Title"))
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
        assertZeroHistogram(summary)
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
        assertEquals(1, summary.failureCount(ArchiveErrorKind.RATE_LIMIT))
        assertEquals(0, summary.failureUnknown)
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
        assertEquals(4, summary.failureCount(ArchiveErrorKind.RATE_LIMIT))
        assertEquals(0, summary.failureUnknown)
        assertEquals(2, summary.count(Outcome.QUEUED_EARLY_ABORT))
    }

    @Test fun cleanPassHasAnAllZeroFailureHistogram() = runBlocking {
        val coordinator = PlayabilityCoordinator(verifier = { _, item -> record(item) })
        val measurement = coordinator.measurement(6)
        coordinator.verifyProgressively(source, items, measurement = measurement) {}
        val summary = measurement.summary()!!
        reconciles(summary)
        assertEquals(6, summary.count(Outcome.NEW_VERIFIED))
        assertZeroHistogram(summary)
        assertEquals("ACCESS:0,NETWORK:0,TIMEOUT:0,PARSE:0,UNAVAILABLE:0,RATE_LIMIT:0,UNKNOWN:0",
            histogram(summary))
    }

    @Test fun aFailedRecordWithoutAKindCountsAsUnknown() = runBlocking {
        val coordinator = PlayabilityCoordinator(verifier = { from, item ->
            PlayabilityRecord(from.key, from.provider, item.id, PlayabilityState.FAILED, null, 10_000, 0L, null)
        })
        val measurement = coordinator.measurement(1)
        coordinator.verifyProgressively(source, listOf(items[0]), measurement = measurement) {}
        val summary = measurement.summary()!!
        assertEquals(1, summary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(1, summary.failureUnknown)
        ArchiveErrorKind.values().forEach { assertEquals(0, summary.failureCount(it)) }
        assertEquals("ACCESS:0,NETWORK:0,TIMEOUT:0,PARSE:0,UNAVAILABLE:0,RATE_LIMIT:0,UNKNOWN:1",
            histogram(summary))
    }

    @Test fun mixedFailureKindsInOneWindowPropagateEndToEnd() = runBlocking {
        val coordinator = PlayabilityCoordinator(verifier = { _, item -> when (item) {
            items[0] -> record(item, ArchiveErrorKind.NETWORK)
            items[2] -> record(item, ArchiveErrorKind.TIMEOUT)
            else -> record(item)
        } })
        val measurement = coordinator.measurement(6)
        coordinator.verifyProgressively(source, items, measurement = measurement) {}
        val summary = measurement.summary()!!
        reconciles(summary)
        assertEquals(2, summary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(1, summary.failureCount(ArchiveErrorKind.NETWORK))
        assertEquals(1, summary.failureCount(ArchiveErrorKind.TIMEOUT))
        ArchiveErrorKind.values().filter { it != ArchiveErrorKind.NETWORK && it != ArchiveErrorKind.TIMEOUT }
            .forEach { assertEquals(0, summary.failureCount(it)) }
        assertEquals(0, summary.failureUnknown)
        assertEquals("ACCESS:0,NETWORK:1,TIMEOUT:1,PARSE:0,UNAVAILABLE:0,RATE_LIMIT:0,UNKNOWN:0",
            histogram(summary))
    }

    @Test fun equalPassesProduceIdenticalDiagnostics() = runBlocking {
        suspend fun pass(): String {
            val coordinator = PlayabilityCoordinator(clock = { 10_000 }, monotonicClock = { 500 },
                verifier = { _, item -> record(item, if (item == items[1]) ArchiveErrorKind.TIMEOUT else null) })
            val measurement = coordinator.measurement(6)
            coordinator.verifyProgressively(source, items, measurement = measurement) {}
            return measurement.summary()!!.diagnostic()
        }
        assertEquals(pass(), pass())
    }

    @Test fun aTwoHundredItemFailureWindowKeepsTheSameFixedHistogramAndABoundedDiagnostic() = runBlocking {
        val wideItems = (0 until 200).map { index -> HomeSourceItem("wide$index", "Wide $index", null,
            "https://example.org/wide$index.mp4", SourceContentIdentity.pending(ContentProvider.M3U)) }
        val wideCoordinator = PlayabilityCoordinator(clock = { 10_000 }, monotonicClock = { 500 },
            verifier = { _, item -> record(item, ArchiveErrorKind.TIMEOUT) })
        val wide = wideCoordinator.measurement(200)
        wideCoordinator.verifyProgressively(source, wideItems, measurement = wide) {}
        val wideSummary = wide.summary()!!

        val narrowCoordinator = PlayabilityCoordinator(clock = { 10_000 }, monotonicClock = { 500 },
            verifier = { _, item -> record(item, ArchiveErrorKind.TIMEOUT) })
        val narrow = narrowCoordinator.measurement(6)
        narrowCoordinator.verifyProgressively(source, items, measurement = narrow) {}
        val narrowSummary = narrow.summary()!!

        val wideHistogram = "failureKinds=" + histogram(wideSummary)
        val narrowHistogram = "failureKinds=" + histogram(narrowSummary)
        assertEquals("the histogram token is byte-identical across windows", narrowHistogram, wideHistogram)
        assertEquals(7, wideHistogram.substringAfter("failureKinds=").split(',').size)
        assertEquals(4, wideSummary.failureCount(ArchiveErrorKind.TIMEOUT))
        // Every existing diagnostic field is retained, so the whole line stays bounded (observed 324/328).
        assertTrue("the diagnostic must stay bounded", wideSummary.diagnostic().length <= 360)
        assertTrue(narrowSummary.diagnostic().length <= 360)
    }

    @Test fun mixedFailureHistogramsAreWindowIndependentInShapeButNotCounts() = runBlocking {
        // Window 6: three different failures separated by verified items, so no early abort.
        val narrowCoordinator = PlayabilityCoordinator(verifier = { _, item -> when (item) {
            items[0] -> record(item, ArchiveErrorKind.TIMEOUT)
            items[2] -> record(item, ArchiveErrorKind.UNAVAILABLE)
            items[4] -> record(item, ArchiveErrorKind.NETWORK)
            else -> record(item)
        } })
        val narrow = narrowCoordinator.measurement(6)
        narrowCoordinator.verifyProgressively(source, items, measurement = narrow) {}
        val narrowSummary = narrow.summary()!!

        // Window 200: a different mix and different window size, still no four consecutive failures.
        val wideItems = (0 until 200).map { index -> HomeSourceItem("wide$index", "Wide $index", null,
            "https://example.org/wide$index.mp4", SourceContentIdentity.pending(ContentProvider.M3U)) }
        val wideKinds = mapOf("wide0" to ArchiveErrorKind.UNAVAILABLE, "wide50" to ArchiveErrorKind.PARSE,
            "wide100" to ArchiveErrorKind.RATE_LIMIT, "wide150" to ArchiveErrorKind.UNAVAILABLE)
        val wideCoordinator = PlayabilityCoordinator(clock = { 10_000 }, monotonicClock = { 500 },
            verifier = { _, item -> record(item, wideKinds[item.id]) })
        val wide = wideCoordinator.measurement(200)
        wideCoordinator.verifyProgressively(source, wideItems, measurement = wide) {}
        val wideSummary = wide.summary()!!

        assertEquals(End.COMPLETED, narrowSummary.end)
        assertEquals(End.COMPLETED, wideSummary.end)
        val narrowToken = histogram(narrowSummary)
        val wideToken = histogram(wideSummary)
        assertEquals("ACCESS:0,NETWORK:1,TIMEOUT:1,PARSE:0,UNAVAILABLE:1,RATE_LIMIT:0,UNKNOWN:0", narrowToken)
        assertEquals("ACCESS:0,NETWORK:0,TIMEOUT:0,PARSE:1,UNAVAILABLE:2,RATE_LIMIT:1,UNKNOWN:0", wideToken)
        assertNotEquals("counts differ between the two mixes", narrowToken, wideToken)

        val expectedOrder = ArchiveErrorKind.values().map { it.name } + "UNKNOWN"
        fun keys(token: String) = token.split(',').map { it.substringBefore(':') }
        assertEquals(expectedOrder, keys(narrowToken))
        assertEquals(expectedOrder, keys(wideToken))
        assertEquals(7, keys(wideToken).size)

        fun assertInvariant(summary: VerificationMeasurement.Summary) {
            assertEquals(summary.count(Outcome.COMPLETED_FAILURE),
                ArchiveErrorKind.values().sumOf { summary.failureCount(it) } + summary.failureUnknown)
        }
        assertEquals(3, narrowSummary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(4, wideSummary.count(Outcome.COMPLETED_FAILURE))
        assertInvariant(narrowSummary)
        assertInvariant(wideSummary)
    }

    @Test fun deadlineAfterACompletedFailureKeepsItsKindAndCountsNoCutItems() = runBlocking {
        val coordinator = PlayabilityCoordinator(clock = { 10_000 },
            verifier = { _, item ->
                if (item == items[0]) record(item, ArchiveErrorKind.TIMEOUT) else awaitCancellation()
            })
        val measurement = coordinator.measurement(6)
        coordinator.verifyProgressively(source, items, measurement = measurement, deadlineMillis = 100) { fail() }
        val summary = measurement.summary()!!

        reconciles(summary)
        assertEquals(End.DEADLINE, summary.end)
        assertEquals(1, summary.count(Outcome.COMPLETED_FAILURE))
        assertEquals(1, summary.failureCount(ArchiveErrorKind.TIMEOUT))
        ArchiveErrorKind.values().filter { it != ArchiveErrorKind.TIMEOUT }
            .forEach { assertEquals(0, summary.failureCount(it)) }
        assertEquals(0, summary.failureUnknown)
        // The five cut items are deadline outcomes, not failures, and contribute to no bucket.
        assertEquals(5, summary.count(Outcome.ACTIVE_DEADLINE) + summary.count(Outcome.QUEUED_DEADLINE))
        assertEquals("ACCESS:0,NETWORK:0,TIMEOUT:1,PARSE:0,UNAVAILABLE:0,RATE_LIMIT:0,UNKNOWN:0",
            histogram(summary))
        assertEquals(summary.count(Outcome.COMPLETED_FAILURE),
            ArchiveErrorKind.values().sumOf { summary.failureCount(it) } + summary.failureUnknown)
    }
}
