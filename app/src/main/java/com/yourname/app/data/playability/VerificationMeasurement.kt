package com.yourname.app.data.playability

import com.yourname.app.data.archive.ArchiveErrorKind
import java.util.Collections

/** Run-local observations only; never persisted as playability evidence. No content identifiers. */
class VerificationMeasurement internal constructor(size: Int, private val clock: () -> Long) {
    enum class Outcome {
        CACHE_VERIFIED, NEW_VERIFIED, COMPLETED_FAILURE,
        ACTIVE_DEADLINE, QUEUED_DEADLINE, QUEUED_EARLY_ABORT, QUEUED_RATE_LIMIT,
        ACTIVE_CANCELLED, QUEUED_CANCELLED
    }
    enum class End { COMPLETED, EARLY_ABORT, RATE_LIMIT, DEADLINE, CANCELLED }
    data class Summary(
        val windowSize: Int,
        val outcomes: List<Outcome>,
        val end: End,
        val totalMillis: Long,
        val publishedCards: Int,
        /** From verification pass start, including hydration/cache; never app launch duration. */
        val firstNonemptyRailPreDrawMillis: Long?,
        /** Fixed histogram over every [ArchiveErrorKind]; never a per-item list. */
        val failureCounts: Map<ArchiveErrorKind, Int>,
        /** COMPLETED_FAILURE records that arrived without a kind: a bug, never a cause. */
        val failureUnknown: Int,
        /** The probeStartIndex the pass was asked to use (0 for a canonical pass). */
        val probeStart: Int,
        /** The first index that actually started probing; 0 when nothing was probed. */
        val firstProbe: Int
    ) {
        fun count(outcome: Outcome) = outcomes.count { it == outcome }
        fun failureCount(kind: ArchiveErrorKind) = failureCounts[kind] ?: 0
        /** Fixed fields and enum names only: safe for bounded debug diagnostics. */
        fun diagnostic() = "end=$end window=$windowSize " +
            Outcome.values().joinToString(" ") { "$it=${count(it)}" } +
            " failureKinds=" + ArchiveErrorKind.values().joinToString(",") { "$it:${failureCount(it)}" } +
            ",UNKNOWN:${failureUnknown}" +
            " published=$publishedCards totalMs=$totalMillis firstRailPreDrawMs=$firstNonemptyRailPreDrawMillis" +
            " probeStart=$probeStart firstProbe=$firstProbe"
    }

    val windowSize = size
    private val startedAt = clock()
    private val outcomes = arrayOfNulls<Outcome>(size)
    private val started = BooleanArray(size)
    private val failureKinds = arrayOfNulls<ArchiveErrorKind>(size)
    private var probeStartIndex = 0
    private var firstProbeIndex: Int? = null
    private var end = End.COMPLETED
    private var endedAt: Long? = null
    private var published = 0
    private var firstVisible: Long? = null

    @Synchronized internal fun probeStart(index: Int) { probeStartIndex = index }
    @Synchronized internal fun started(index: Int) {
        started[index] = true
        if (firstProbeIndex == null) firstProbeIndex = index
    }
    @Synchronized internal fun completed(index: Int, outcome: Outcome, failure: ArchiveErrorKind? = null) {
        outcomes[index] = outcome
        // Only a completed failure carries a cause; deadline/cancel/queued fallbacks never do.
        failureKinds[index] = if (outcome == Outcome.COMPLETED_FAILURE) failure else null
    }
    @Synchronized internal fun finish(reason: End) {
        end = reason
        endedAt = clock()
    }
    @Synchronized fun published(count: Int) { published = count }
    /** First nonempty rail pre-draw with a visible attached card; not proof of presentation. */
    @Synchronized fun visibleCard() {
        if (firstVisible == null) firstVisible = (clock() - startedAt).coerceAtLeast(0)
    }
    @Synchronized fun summary(): Summary? {
        val finished = endedAt ?: return null
        val resolved = outcomes.indices.map { index ->
            outcomes[index] ?: when (end) {
                End.DEADLINE -> if (started[index]) Outcome.ACTIVE_DEADLINE else Outcome.QUEUED_DEADLINE
                End.EARLY_ABORT -> Outcome.QUEUED_EARLY_ABORT
                End.RATE_LIMIT -> Outcome.QUEUED_RATE_LIMIT
                End.CANCELLED -> if (started[index]) Outcome.ACTIVE_CANCELLED else Outcome.QUEUED_CANCELLED
                End.COMPLETED -> error("Completed pass has an unobserved item")
            }
        }
        val counts = LinkedHashMap<ArchiveErrorKind, Int>()
        ArchiveErrorKind.values().forEach { counts[it] = 0 }
        var unknown = 0
        resolved.indices.forEach { index ->
            if (resolved[index] == Outcome.COMPLETED_FAILURE) {
                val kind = failureKinds[index]
                if (kind == null) unknown++ else counts[kind] = (counts[kind] ?: 0) + 1
            }
        }
        return Summary(outcomes.size, Collections.unmodifiableList(resolved), end,
            (finished - startedAt).coerceAtLeast(0), published, firstVisible,
            failureCounts = counts, failureUnknown = unknown,
            probeStart = probeStartIndex, firstProbe = firstProbeIndex ?: 0)
    }
}
