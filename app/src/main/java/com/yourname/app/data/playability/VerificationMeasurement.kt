package com.yourname.app.data.playability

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
        val firstNonemptyRailPreDrawMillis: Long?
    ) {
        fun count(outcome: Outcome) = outcomes.count { it == outcome }
        /** Fixed fields and enum names only: safe for bounded debug diagnostics. */
        fun diagnostic() = "end=$end window=$windowSize " +
            Outcome.values().joinToString(" ") { "$it=${count(it)}" } +
            " published=$publishedCards totalMs=$totalMillis firstRailPreDrawMs=$firstNonemptyRailPreDrawMillis"
    }

    val windowSize = size
    private val startedAt = clock()
    private val outcomes = arrayOfNulls<Outcome>(size)
    private val started = BooleanArray(size)
    private var end = End.COMPLETED
    private var endedAt: Long? = null
    private var published = 0
    private var firstVisible: Long? = null

    @Synchronized internal fun started(index: Int) { started[index] = true }
    @Synchronized internal fun completed(index: Int, outcome: Outcome) { outcomes[index] = outcome }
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
        return Summary(outcomes.size, Collections.unmodifiableList(outcomes.indices.map { index ->
            outcomes[index] ?: when (end) {
                End.DEADLINE -> if (started[index]) Outcome.ACTIVE_DEADLINE else Outcome.QUEUED_DEADLINE
                End.EARLY_ABORT -> Outcome.QUEUED_EARLY_ABORT
                End.RATE_LIMIT -> Outcome.QUEUED_RATE_LIMIT
                End.CANCELLED -> if (started[index]) Outcome.ACTIVE_CANCELLED else Outcome.QUEUED_CANCELLED
                End.COMPLETED -> error("Completed pass has an unobserved item")
            }
        }), end, (finished - startedAt).coerceAtLeast(0), published, firstVisible)
    }
}
