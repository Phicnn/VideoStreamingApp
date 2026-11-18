package com.beswatch.app.ui

import android.content.Context
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.playability.VerificationMeasurement

/** Observed operation results, never an availability claim about the entire source. */
internal object SourceHealthText {
    fun reason(context: Context, kind: ArchiveErrorKind?): String = context.getString(when (kind) {
        ArchiveErrorKind.ACCESS -> R.string.source_health_access
        ArchiveErrorKind.NETWORK -> R.string.source_health_network
        ArchiveErrorKind.TIMEOUT -> R.string.source_health_timeout
        ArchiveErrorKind.PARSE -> R.string.source_health_parse
        ArchiveErrorKind.UNAVAILABLE -> R.string.source_health_unavailable
        ArchiveErrorKind.RATE_LIMIT -> R.string.source_health_rate_limit
        null -> R.string.source_health_unknown
    })

    fun verification(context: Context, summary: VerificationMeasurement.Summary?): List<String> {
        if (summary == null) return emptyList()
        val lines = mutableListOf<String>()
        val failures = summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE)
        if (failures > 0) {
            val reasons = ArchiveErrorKind.values().filter { summary.failureCount(it) > 0 }
                .map { reason(context, it) }.toMutableList()
            if (summary.failureUnknown > 0) reasons += reason(context, null)
            lines += context.getString(R.string.source_health_verify_failures, failures, reasons.joinToString(" · "))
        }
        when (summary.end) {
            VerificationMeasurement.End.DEADLINE -> lines += context.getString(R.string.home_sources_verify_timeout)
            VerificationMeasurement.End.EARLY_ABORT, VerificationMeasurement.End.RATE_LIMIT -> {
                val untested = summary.count(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT) +
                    summary.count(VerificationMeasurement.Outcome.QUEUED_RATE_LIMIT)
                if (untested > 0) lines += context.getString(R.string.source_health_untested, untested)
            }
            else -> Unit
        }
        return lines
    }
}
