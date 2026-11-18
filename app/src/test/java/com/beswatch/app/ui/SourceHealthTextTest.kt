package com.beswatch.app.ui

import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.playability.VerificationMeasurement
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SourceHealthTextTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun mixedObservedReasonsIncludeUnknownButNotQueuedEntriesAsFailures() {
        val measurement = VerificationMeasurement(5) { 0L }
        measurement.completed(0, VerificationMeasurement.Outcome.COMPLETED_FAILURE, ArchiveErrorKind.ACCESS)
        measurement.completed(1, VerificationMeasurement.Outcome.COMPLETED_FAILURE, ArchiveErrorKind.TIMEOUT)
        measurement.completed(2, VerificationMeasurement.Outcome.COMPLETED_FAILURE)
        measurement.finish(VerificationMeasurement.End.EARLY_ABORT)
        val text = SourceHealthText.verification(context, measurement.summary()).joinToString("\n")
        assertTrue(text.contains("3 içeriğin doğrulaması başarısız"))
        assertTrue(text.contains("Erişim reddedildi"))
        assertTrue(text.contains("Yanıt bekleme süresi doldu"))
        assertTrue(text.contains("Nedeni belirlenemedi"))
        assertTrue(text.contains("2 içerik henüz kontrol edilmedi"))
        assertFalse(text.contains(context.getString(R.string.home_sources_verify_timeout)))
    }

    @Test fun deadlineWithoutCompletedFailuresDoesNotInventCause() {
        val measurement = VerificationMeasurement(2) { 0L }
        measurement.started(0)
        measurement.finish(VerificationMeasurement.End.DEADLINE)
        assertEquals(listOf(context.getString(R.string.home_sources_verify_timeout)),
            SourceHealthText.verification(context, measurement.summary()))
    }

    @Test fun everyKnownReasonAndUnknownHasDistinctSafeText() {
        val labels = (ArchiveErrorKind.values().map { SourceHealthText.reason(context, it) } + SourceHealthText.reason(context, null))
        assertEquals(7, labels.distinct().size)
        assertTrue(labels.none { it.contains("http") || it.contains("Exception") })
    }
}
