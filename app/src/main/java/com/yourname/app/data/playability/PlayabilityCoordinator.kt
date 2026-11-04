package com.yourname.app.data.playability

import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.catalog.HomeSource
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.HomeSources
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Turns a loaded catalogue page into the subset that has current probe evidence.
 *
 * A record is reusable only while [PlayabilityStore.isFresh] accepts it, so a stale or failed record
 * is re-verified instead of trusted. Verification is bounded twice: at most [MAX_CONCURRENT] probes
 * run at the same time across every caller sharing this coordinator (a [Semaphore] held for the whole
 * probe, not just its start), and at most [HomeSources.MAX_SHELF_ITEMS] entries are considered per call.
 *
 * The coordinator owns the record key, not the verifier: it stores each outcome under
 * [PlayabilityKey] and stamps it with the caller's clock, so the freshness check that decides what
 * the catalogue may render uses exactly the same key and time base that wrote the record.
 */
class PlayabilityCoordinator(
    private val verifier: PlayabilityVerifier = DefaultPlayabilityVerifier(),
    private val store: PlayabilityStore = PlayabilityStore(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val persister: PlayabilityPersister? = null,
    private val monotonicClock: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private val permits = Semaphore(MAX_CONCURRENT)

    fun measurement(size: Int) = VerificationMeasurement(size.coerceAtMost(HomeSources.MAX_SHELF_ITEMS), monotonicClock)

    data class Freshness(val items: List<HomeSourceItem>, val expiresInMillis: Long?)

    /** Keys always come from the original bounded window, including duplicate M3U occurrences. */
    fun freshness(source: HomeSource, window: List<HomeSourceItem>, candidates: List<HomeSourceItem> = window): Freshness {
        val now = clock()
        val limited = window.take(HomeSources.MAX_SHELF_ITEMS)
        val keys = PlayabilityKey.keys(source, limited)
        val selected = candidates.toHashSet()
        var remaining: Long? = null
        val fresh = limited.filterIndexed { index, item ->
            val record = if (item in selected) store.fresh(source.key, keys[index], now) else null
            if (record != null) {
                val ttl = record.ttlMillis - (now - record.checkedAtMillis)
                remaining = remaining?.coerceAtMost(ttl) ?: ttl
                true
            } else false
        }
        return Freshness(fresh, remaining)
    }

    /**
     * Verifies every missing or stale entry and returns only the items with a fresh VERIFIED record,
     * in catalogue order. No record is fabricated for an item whose probe failed.
     */
    suspend fun ensureFresh(
        source: HomeSource,
        items: List<HomeSourceItem>,
        now: Long = clock()
    ): List<HomeSourceItem> {
        // The persisted evidence must be in memory before the pending set is computed (one read per process).
        persister?.hydrateOnce(store, now)
        val limited = items.take(HomeSources.MAX_SHELF_ITEMS)
        if (limited.isEmpty()) return limited
        val keys = PlayabilityKey.keys(source, limited)
        val pending = limited.indices.filter { !store.isFresh(source.key, keys[it], now) }
        if (pending.isNotEmpty()) {
            coroutineScope {
                pending.map { index ->
                    async {
                        // A cancelled scope must not start the probes it had not begun yet.
                        currentCoroutineContext().ensureActive()
                        val record = permits.withPermit { verify(source, limited[index], keys[index]) }
                        store.record(record)
                    }
                }.awaitAll()
            }
        }
        return freshness(source, limited).items
    }

    /**
     * Progressive variant of [ensureFresh] for the catalogue: entries that are already fresh are
     * delivered immediately, before any probe starts, and every entry that verifies afterwards is
     * delivered as its probe completes. Failed probes are recorded but never delivered.
     *
     * A run of [ABORT_AFTER_FAILURES] consecutive failures aborts the rest of the page: the head of
     * a dead shelf is a strong enough signal that probing the remaining entries would only extend
     * the wait. Probes that already started are allowed to finish and are still recorded; nothing is
     * delivered after the abort. Cancellation stops probing and delivery immediately.
     *
     * A RATE_LIMIT outcome offers [onRateLimited] the record. Returning true stops the rest of the
     * page (a single-origin provider is being throttled); returning false keeps the ordinary
     * consecutive-failure rule, so providers with one host per row are unaffected.
     * [probeStartIndex] changes pending scheduling only. [onProbeStarted] is a non-blocking observer
     * called with the original window index after a permit and cancellation checks, before probing.
     */
    suspend fun verifyProgressively(
        source: HomeSource,
        items: List<HomeSourceItem>,
        now: Long = clock(),
        onRateLimited: suspend (PlayabilityRecord) -> Boolean = { false },
        measurement: VerificationMeasurement = measurement(items.size),
        deadlineMillis: Long? = null,
        probeStartIndex: Int = 0,
        onProbeStarted: (Int) -> Unit = {},
        onVerified: suspend (HomeSourceItem) -> Unit
    ) {
        require(items.size.coerceAtMost(HomeSources.MAX_SHELF_ITEMS) == measurement.windowSize)
        require(probeStartIndex == 0 || probeStartIndex in 0 until measurement.windowSize)
        // The diagnostic must show where the pass was asked to begin, not only where it happened to.
        measurement.probeStart(probeStartIndex)
        var reason = VerificationMeasurement.End.COMPLETED
        try {
            val pass: suspend () -> Unit = {
                // Hydration is included in the pass duration and deadline.
                persister?.hydrateOnce(store, now)
                val limited = items.take(HomeSources.MAX_SHELF_ITEMS)
                val keys = PlayabilityKey.keys(source, limited)
                // A FAILED record re-enters pending (it is not fresh); re-probing it is not new
                // evidence and must neither extend nor reset the consecutive-failure run.
                val knownFailures = BooleanArray(limited.size) { index -> store.isFailed(source.key, keys[index]) }
                val pending = ArrayList<Int>(limited.size)
                for (index in limited.indices) {
                    if (store.isFresh(source.key, keys[index], clock())) {
                        measurement.completed(index, VerificationMeasurement.Outcome.CACHE_VERIFIED)
                        currentCoroutineContext().ensureActive()
                        onVerified(limited[index])
                    } else {
                        pending += index
                    }
                }
                val failures = AtomicInteger()
                val aborted = AtomicBoolean(false)
                coroutineScope {
                    val passContext = currentCoroutineContext()
                    // Rotate scheduling only; keys, cache delivery and observations keep original indices.
                    pending.sortedBy { (it - probeStartIndex + limited.size) % limited.size }.map { index ->
                        async {
                            currentCoroutineContext().ensureActive()
                            if (aborted.get()) return@async
                            val record = permits.withPermit {
                                // Main.immediate can release a permit while sibling cancellation is still propagating.
                                passContext.ensureActive()
                                if (aborted.get()) return@withPermit null
                                currentCoroutineContext().ensureActive()
                                measurement.started(index)
                                onProbeStarted(index)
                                verify(source, limited[index], keys[index])
                            } ?: return@async
                            // Completed outcomes remain distinct even if delivery is suppressed by abort.
                            store.record(record)
                            measurement.completed(index, if (record.state == PlayabilityState.VERIFIED)
                                VerificationMeasurement.Outcome.NEW_VERIFIED
                            else VerificationMeasurement.Outcome.COMPLETED_FAILURE, record.failure)
                            if (record.state == PlayabilityState.VERIFIED) {
                                failures.set(0)
                                if (!aborted.get() && record.isFresh(clock())) {
                                    currentCoroutineContext().ensureActive()
                                    onVerified(limited[index])
                                }
                            } else if (record.failure == ArchiveErrorKind.RATE_LIMIT && onRateLimited(record)) {
                                if (aborted.compareAndSet(false, true)) reason = VerificationMeasurement.End.RATE_LIMIT
                            } else if (!knownFailures[index] && failures.incrementAndGet() >= ABORT_AFTER_FAILURES) {
                                if (aborted.compareAndSet(false, true)) reason = VerificationMeasurement.End.EARLY_ABORT
                            }
                        }
                    }.awaitAll()
                }
            }
            if (deadlineMillis == null) pass()
            else if (withTimeoutOrNull(deadlineMillis) { pass(); true } == null) reason = VerificationMeasurement.End.DEADLINE
        } catch (cancelled: CancellationException) {
            reason = VerificationMeasurement.End.CANCELLED
            throw cancelled
        } finally {
            measurement.finish(reason)
        }
    }

    /** Explicit, non-blocking evidence flush (shelf stop / registry reconcile). */
    fun flushEvidence() { persister?.flushAsync() }

    private suspend fun verify(source: HomeSource, item: HomeSourceItem, key: String): PlayabilityRecord {
        currentCoroutineContext().ensureActive()
        val recorded = try {
            verifier.verify(source, item)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The verifier maps its own failures; anything unexpected is still "not playable", never evidence.
            PlayabilityRecord(source.key, source.provider, key, PlayabilityState.FAILED, null, clock(), 0L,
                ArchiveErrorKind.NETWORK)
        }
        // TTL begins when this probe completes, rather than when the whole page pass began.
        return recorded.copy(sourceKey = source.key, provider = source.provider, contentKey = key, checkedAtMillis = clock())
    }

    companion object {
        const val MAX_CONCURRENT = 2
        /** Four straight dead results are treated as a dead page, not as four unlucky rows. */
        const val ABORT_AFTER_FAILURES = 4
    }
}
