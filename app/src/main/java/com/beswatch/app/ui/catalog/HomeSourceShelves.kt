package com.beswatch.app.ui.catalog

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.content.pm.ApplicationInfo
import android.util.Log
import android.view.ViewTreeObserver
import android.os.Bundle
import android.os.Parcelable
import android.os.SystemClock
import android.text.TextUtils
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.*
import com.beswatch.app.data.catalog.*
import com.beswatch.app.data.playability.PlayabilityCoordinator
import com.beswatch.app.data.playability.VerificationMeasurement
import com.beswatch.app.ui.M3uCatalogAdapter
import com.beswatch.app.ui.SourceHealthText
import com.beswatch.app.ui.SourceResultsActivity
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.roundToInt
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

/** Home only: display catalogue metadata; resolve playback exclusively after a card click. */
internal class HomeSourceShelves(
    private val activity: CatalogHomeActivity,
    private val container: LinearLayout,
    private val readSources: () -> List<HomeSource>,
    private val load: suspend (HomeSource) -> List<HomeSourceItem>,
    private val thumbnail: suspend (String, Boolean) -> Bitmap?,
    private val resolve: suspend (String) -> String,
    private val selected: (String) -> Unit,
    private val launch: (Intent, String) -> Unit,
    saved: Bundle?,
    private val index: CatalogIndexStore?,
    private val playability: PlayabilityCoordinator = PlayabilityCoordinator()
) {
    private data class Continuation(val provider: HomeProvider, val revision: Long, val next: Int, val fingerprint: String)
    private class Shelf(val source: HomeSource, val root: LinearLayout, val status: TextView, val retry: Button, val rail: RecyclerView, val showAll: Button) {
        var items = emptyList<HomeSourceItem>()
        var window = emptyList<HomeSourceItem>()
        /** Restored anchor stays frozen until an explicit Retry consumes it or its window changes. */
        var restored: Continuation? = null
        /** Continuation for an explicit Retry of this exact ordered window. */
        var nextProbeIndex = 0
        var expiry: Job? = null
        var verifying = false
        var passId = 0
        var reverifyPending = false
        var measurement: VerificationMeasurement? = null
        var frameObserver: ViewTreeObserver.OnPreDrawListener? = null
        var firstFrameObserved = false
        /** Covers only the catalogue page load; a progressive verification pass must not live here. */
        var request: Job? = null
        /** The gated progressive verification pass, separate so loaded cards stay actionable. */
        var verify: Job? = null
        /** A Tilvids detail resolution started from a card click. */
        var action: Job? = null
        /** True from fetch() start until the loaded page is in hand. */
        var loading = false
        var ready = false
        /** The loaded page holds entries beyond the verified window/full rail, so offer the CTA. */
        var hasMore = false
        /** This pass left candidates untested; a partial rail must offer explicit continuation. */
        var incomplete = false
        var retryAt = 0L
        var pending: HomeSourceItem? = null
        var capture: Job? = null
    }
    private val shelves = linkedMapOf<String, Shelf>()
    /** Latest completed run per shelf; observations stay in memory, never in saved state/evidence. */
    internal fun verificationSummaries() = shelves.values.mapNotNull { it.measurement?.summary() }
    private val permits = Semaphore(2)
    private val states = saved?.getBundle("home.sources.states") ?: Bundle()
    private val hashPattern = Regex("[0-9a-f]{64}")
    private val restoredContinuations = readContinuations(saved)
    private var generation = 0
    private var active = false
    private var visible = true
    private var launching = false
    private var pendingFocus: String? = null
    /**
     * The card a progressive update must keep focused once the pass that follows its list change has
     * settled. The data-set notification can detach and rebuild the focused holder after the
     * synchronous restore, so this marker lets the next layout/attach pass finish the job. It is
     * cleared by user interaction, so focus the user moved is never stolen back.
     */
    private var pendingUpdateFocus: String? = null
    private var reconciliation: Job? = null
    private fun token(source: HomeSource, id: String) = "real:" + source.key + "\n" + id
    private fun current(value: Int) = active && value == generation && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    fun resume() {
        if (!visible) return
        active = true; launching = false
        val sources = try { readSources().distinctBy { it.key }.take(HomeSources.MAX_SOURCES) }
        catch (_: Exception) {
            stop(); active = true
            container.removeAllViews(); shelves.clear()
            val retry = retryButton().apply { setText(R.string.home_sources_read_error); setOnClickListener { resume() } }
            container.addView(retry); return
        }
        val keys = sources.map { it.key }
        reconciliation?.cancel()
        reconciliation = activity.lifecycleScope.launch {
            index?.reconcile()
            // The enabled set may have changed; prune and persist the evidence snapshot.
            playability.flushEvidence()
        }
        shelves.keys.filter { it !in keys }.toList().forEach { key ->
            shelves.remove(key)?.let { clearFrameObserver(it); it.expiry?.cancel(); it.request?.cancel(); it.verify?.cancel(); it.action?.cancel(); it.capture?.cancel(); (it.rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(false); container.removeView(it.root) }
            states.remove(key)
        }
        for ((index, source) in sources.withIndex()) {
            shelves[source.key]?.takeIf { it.source != source }?.let {
                states.putParcelable(source.key, it.rail.layoutManager?.onSaveInstanceState())
                it.passId++
                it.reverifyPending = false
                clearFrameObserver(it)
                it.expiry?.cancel()
                it.request?.cancel()
                it.verify?.cancel()
                it.action?.cancel()
                it.capture?.cancel()
                (it.rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(false)
                container.removeView(it.root)
                shelves.remove(source.key)
            }
            val shelf = shelves[source.key] ?: create(source).also { shelves[source.key] = it }
            if (container.indexOfChild(shelf.root) != index) {
                container.removeView(shelf.root); container.addView(shelf.root, index)
            }
            refreshFreshness(shelf)
            if (!shelf.ready && !shelf.loading && !shelf.verifying) {
                if (shelf.window.isEmpty()) fetch(shelf) else startVerification(shelf)
            }
            // Only an already rendered rail is re-announced; a ready shelf may legitimately be empty
            // (no items, none playable or routed to the full-list CTA) and must keep that message.
            if (shelf.ready && shelf.items.isNotEmpty() && shelf.retry.visibility != View.VISIBLE &&
                shelf.request?.isActive != true && !shelf.verifying && shelf.action?.isActive != true) {
                shelf.pending = null
                setStatus(shelf, readyStatus(shelf, shelf.items, shelf.window))
            }
        }
        if (sources.isEmpty()) {
            container.removeAllViews()
            container.addView(TextView(activity).apply { setText(R.string.home_sources_empty); setTextColor(activity.getColor(R.color.app_text_secondary)) })
        } else {
            for (index in container.childCount - 1 downTo 0) if (container.getChildAt(index) !in shelves.values.map { it.root }) container.removeViewAt(index)
        }
        updateImages(); restoreFocus()
    }
    private fun create(source: HomeSource): Shelf {
        val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val heading = TextView(activity).apply {
            text = source.label; textSize = 20f; setTextColor(activity.getColor(R.color.app_text_primary)); setPadding(0, dp(12), 0, dp(4))
        }
        ViewCompat.setAccessibilityHeading(heading, true)
        val status = TextView(activity).apply {
            setTextColor(activity.getColor(R.color.app_text_secondary))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val retry = retryButton().apply { visibility = View.GONE }
        val rail = RecyclerView(activity).apply {
            layoutManager = LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false)
            isSaveEnabled = false
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { height = dp(220) }
        }
        // The full-list path for a source above the safety ceiling; it sits after the rail so the
        // rail keeps child index 3 and every other shelf control stays where it was.
        val showAll = retryButton().apply {
            setText(R.string.catalog_my_list_view_all)
            visibility = View.GONE
        }
        root.addView(heading); root.addView(status); root.addView(retry); root.addView(rail); root.addView(showAll)
        val shelf = Shelf(source, root, status, retry, rail, showAll)
        hashFields(listOf(source.key))?.let { key ->
            shelf.restored = restoredContinuations.remove(key)?.takeIf { it.provider == source.provider && it.revision == source.revision }
        }
        shelf.retryAt = states.getLong(source.key + ":retry", 0)
        retry.setOnFocusChangeListener { _, focused -> if (focused) selected(token(source, "@retry")) }
        retry.setOnClickListener { shelf.pending?.let { play(shelf, it) } ?: fetch(shelf, continueVerification = true) }
        showAll.setOnFocusChangeListener { _, focused -> if (focused) selected(token(source, "@all")) }
        showAll.setOnClickListener { openAll(shelf) }
        rail.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> restoreFocus() }
        rail.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { view.post { restoreFocus() } }
            override fun onChildViewDetachedFromWindow(view: View) {}
        })
        return shelf
    }
    private fun cooldown(shelf: Shelf): Boolean {
        if (SystemClock.elapsedRealtime() >= shelf.retryAt) return false
        if (shelf.measurement?.summary()?.end != VerificationMeasurement.End.RATE_LIMIT)
            setStatus(shelf, activity.getString(R.string.source_rate_limit))
        shelf.retry.visibility = View.VISIBLE
        if (shelf.items.isEmpty()) shelf.rail.visibility = View.GONE
        return true
    }
    /** An empty shelf must not reserve the 220 dp rail; a failed re-load keeps already loaded cards. */
    private fun syncRail(shelf: Shelf, hasItems: Boolean) { shelf.rail.visibility = if (hasItems) View.VISIBLE else View.GONE }
    /**
     * Single-origin providers verify only a short leading window; multi-host playlists keep the whole
     * page. The window is what the shelf may show, so its length also decides the "Tümünü gör" CTA.
     */
    private fun verifyWindow(source: HomeSource, loaded: List<HomeSourceItem>): List<HomeSourceItem> =
        if (source.provider == HomeProvider.ARCHIVE || source.provider == HomeProvider.TILVIDS)
            loaded.take(HomeSources.VERIFY_WINDOW)
        else loaded
    /**
     * The continuation cursor is valid only for the same ordered window. Identity instances are not
     * structurally comparable (a real load rebuilds them), so compare the accepted observable fields:
     * order, metadata and signed URL changes must reset the cursor.
     */
    private fun sameWindow(a: List<HomeSourceItem>, b: List<HomeSourceItem>): Boolean =
        a.size == b.size && a.indices.all { index ->
            val left = a[index]
            val right = b[index]
            left.id == right.id && left.title == right.title &&
                left.poster == right.poster && left.playbackUrl == right.playbackUrl
        }
    private fun fetch(shelf: Shelf, continueVerification: Boolean = false) {
        if (!active || shelf.loading || cooldown(shelf)) return
        val previousWindow = shelf.window
        val nextProbeIndex = if (continueVerification) shelf.nextProbeIndex else 0
        shelf.pending = null
        shelf.loading = true
        shelf.reverifyPending = false
        shelf.passId++
        shelf.expiry?.cancel()
        // A new load supersedes whatever the previous page was still verifying.
        shelf.verify?.cancel()
        shelf.verifying = false
        clearFrameObserver(shelf)
        shelf.measurement = null
        shelf.incomplete = false
        setStatus(shelf, activity.getString(R.string.home_sources_loading)); shelf.retry.visibility = View.GONE
        shelf.showAll.visibility = View.GONE
        if (shelf.items.isEmpty()) syncRail(shelf, false)
        val version = generation
        shelf.request = activity.lifecycleScope.launch {
            val loaded = try {
                // The provider's natural page is kept intact: the shelf needs the true count to choose
                // between a rail and the full-list path, so nothing is trimmed below the safety ceiling.
                permits.withPermit { load(shelf.source) }.distinctBy { it.id }
            } catch (cancelled: CancellationException) {
                if (current(version) && shelves[shelf.source.key] === shelf) shelf.loading = false
                throw cancelled
            } catch (failure: Exception) {
                if (current(version) && shelves[shelf.source.key] === shelf) {
                    shelf.loading = false
                    failed(shelf, failure)
                }
                return@launch
            }
            if (!current(version) || shelves[shelf.source.key] !== shelf) return@launch
            // The page is in hand, so the load job ends here. Only the verification of a gated page
            // continues, in its own job, which keeps every already revealed card clickable.
            shelf.loading = false
            if (loaded.size > HomeSources.MAX_SHELF_ITEMS) {
                // Above the safety ceiling no rail is built and nothing is probed on Home; the
                // shelf reports the true count and offers the provider's existing full list.
                shelf.window = emptyList()
                shelf.nextProbeIndex = 0
                shelf.restored = null
                shelf.hasMore = false
                publishAll(shelf, loaded.size)
            } else {
                // Archive/Tilvids render only their verified leading window; M3U/HLS verify the page.
                val windowed = verifyWindow(shelf.source, loaded)
                val restored = shelf.restored?.takeIf { it.next in windowed.indices && it.fingerprint == windowFingerprint(windowed) }
                val startIndex = if (!continueVerification) 0 else restored?.next
                    ?: if (sameWindow(windowed, previousWindow)) nextProbeIndex else 0
                shelf.restored = if (continueVerification) null else restored
                shelf.nextProbeIndex = if (!continueVerification && restored != null) restored.next else startIndex
                shelf.window = windowed
                shelf.hasMore = windowed.size < loaded.size
                if (windowed.isEmpty()) publish(shelf, emptyList(), windowed)
                else startVerification(shelf, startIndex)
            }
            if (!current(version) || shelves[shelf.source.key] !== shelf) return@launch
            // The optional metadata commit never blocks card actions or supplies cached launch records.
            // It records the loaded page, so a temporary probe failure cannot drop catalogue metadata.
            shelf.capture?.cancel()
            shelf.capture = activity.lifecycleScope.launch {
                if (current(version) && shelves[shelf.source.key] === shelf) index?.capture(shelf.source, loaded)
            }
        }
    }
    /** A single lifecycle-owned wake-up; the delay is monotonic, freshness is always wall-clock based. */
    private fun scheduleExpiry(shelf: Shelf) {
        shelf.expiry?.cancel()
        shelf.expiry = null
        if (!active || !visible || launching || shelf.loading || shelves[shelf.source.key] !== shelf) return
        val remaining = playability.freshness(shelf.source, shelf.window, shelf.items).expiresInMillis ?: return
        val version = generation
        shelf.expiry = activity.lifecycleScope.launch {
            delay(remaining)
            if (current(version) && !launching && shelves[shelf.source.key] === shelf) refreshFreshness(shelf)
        }
    }
    private fun refreshFreshness(shelf: Shelf) {
        if (!active || !visible || launching || shelf.loading || shelves[shelf.source.key] !== shelf) return
        val fresh = playability.freshness(shelf.source, shelf.window, shelf.items).items
        if (fresh.size != shelf.items.size) {
            val expired = shelf.items.any { it in shelf.window && it !in fresh }
            shelf.pending = null
            if (shelf.verifying) renderCards(shelf, fresh) else publish(shelf, fresh, shelf.window)
            if (expired) requestReverification(shelf)
        }
        scheduleExpiry(shelf)
    }
    private fun requestReverification(shelf: Shelf) {
        if (!active || !visible || launching || shelf.loading || shelf.window.isEmpty() || shelves[shelf.source.key] !== shelf) return
        if (shelf.verifying) shelf.reverifyPending = true
        else if (!cooldown(shelf)) startVerification(shelf)
    }
    private fun startVerification(shelf: Shelf, probeStartIndex: Int = 0) {
        if (!active || !visible || launching || shelf.loading || shelf.verifying || shelf.window.isEmpty()) return
        shelf.verifying = true
        val passId = ++shelf.passId
        shelf.reverifyPending = false
        shelf.retry.visibility = View.GONE
        clearFrameObserver(shelf)
        val version = generation
        // Assign before starting: Main.immediate may complete a pass or launch the coalesced pass inline.
        val job = activity.lifecycleScope.launch(start = CoroutineStart.LAZY) {
            try {
                revealProgressively(shelf, shelf.window, version, probeStartIndex)
            } finally {
                if (passId == shelf.passId) {
                    shelf.verifying = false
                    if (current(version) && !launching && !shelf.loading && shelves[shelf.source.key] === shelf) {
                        val again = shelf.reverifyPending
                        shelf.reverifyPending = false
                        if (again && !cooldown(shelf)) startVerification(shelf) else scheduleExpiry(shelf)
                    }
                }
            }
        }
        shelf.verify = job
        job.start()
    }
    private fun freshSelection(shelf: Shelf, item: HomeSourceItem): Boolean {
        if (item in playability.freshness(shelf.source, shelf.window, listOf(item)).items && item in shelf.items) return true
        refreshFreshness(shelf)
        return false
    }
    /**
     * Gated reveals in two phases: [PlayabilityCoordinator.verifyProgressively] hands over the
     * already-fresh cards before it probes anything, then every card whose probe verifies. The list
     * is always rebuilt in catalogue order, so the shelf only grows and never shuffles.
     */
    private suspend fun revealProgressively(shelf: Shelf, loaded: List<HomeSourceItem>, version: Int, probeStartIndex: Int) {
        val passId = shelf.passId
        // A cancelled phase leaves a partial list; it must not be treated as a completed load.
        shelf.ready = false
        setStatus(shelf, activity.getString(R.string.home_sources_verifying))
        val measurement = playability.measurement(loaded.size)
        shelf.measurement = measurement
        shelf.firstFrameObserved = false
        val verified = playability.freshness(shelf.source, loaded, shelf.items).items.map { it.id }.toHashSet()
        var rateLimited = false
        // Every Home pass has a total deadline; only single-origin providers apply source cooldown.
        val singleOrigin = shelf.source.provider == HomeProvider.ARCHIVE || shelf.source.provider == HomeProvider.TILVIDS
        try {
            playability.verifyProgressively(shelf.source, loaded,
                measurement = measurement,
                deadlineMillis = HomeSources.VERIFY_DEADLINE_MILLIS,
                probeStartIndex = probeStartIndex,
                onProbeStarted = { index ->
                    if (current(version) && !launching && shelf.passId == passId && shelves[shelf.source.key] === shelf) {
                        if (shelf.restored == null) shelf.nextProbeIndex = (index + 1) % loaded.size
                    }
                },
                onVerified = { item ->
                    if (current(version) && shelves[shelf.source.key] === shelf) {
                        refreshFreshness(shelf)
                        verified += item.id
                        val fresh = playability.freshness(shelf.source, loaded, loaded.filter { it.id in verified }).items
                        renderCards(shelf, fresh)
                        scheduleExpiry(shelf)
                    }
                },
                onRateLimited = { record ->
                    if (singleOrigin) {
                        shelf.retryAt = SystemClock.elapsedRealtime() + (record.retryAfterSeconds ?: 30L) * 1000
                        rateLimited = true
                    }
                    singleOrigin
                })
        } finally {
            logMeasurement(shelf, measurement)
        }
        val summary = measurement.summary()!!
        val deadline = summary.end == VerificationMeasurement.End.DEADLINE
        if (!current(version) || shelves[shelf.source.key] !== shelf) return
        refreshFreshness(shelf)
        val items = playability.freshness(shelf.source, loaded, loaded.filter { it.id in verified }).items
        shelf.incomplete = deadline || summary.count(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT) > 0 ||
            summary.count(VerificationMeasurement.Outcome.QUEUED_RATE_LIMIT) > 0
        publish(shelf, items, loaded)
        when {
            rateLimited -> {
                shelf.retry.visibility = View.VISIBLE
            }
        }
        restoreFocus()
    }
    /** Replaces the cards in place, keeping a focused card focused and the list in catalogue order. */
    private fun renderCards(shelf: Shelf, items: List<HomeSourceItem>) {
        if (items == shelf.items && shelf.rail.adapter != null) {
            if (shelf.verifying) shelf.measurement?.published(items.size)
            syncRail(shelf, items.isNotEmpty())
            observeFirstCard(shelf)
            updateImages(); restoreFocus()
            return
        }
        // Holder tags still refer to the previous layout until RecyclerView consumes the update.
        // Keep the content identity already captured for that frame; real input clears this marker.
        val updatingId = pendingUpdateFocus?.takeIf { it.startsWith("real:" + shelf.source.key + "\n") }?.substringAfter('\n')
        val focusedId = updatingId ?: if (shelf.rail.hasFocus()) {
            (shelf.rail.findFocus()?.tag as? Int)?.let { index -> shelf.items.getOrNull(index)?.id }
        } else null
        val focusedIndex = shelf.items.indexOfFirst { it.id == focusedId }
        shelf.items = items
        if (shelf.verifying) shelf.measurement?.published(items.size)
        val cards = items.map { M3uCatalogItem(it.title, it.playbackUrl.orEmpty(), it.poster) }
        // Arm the restore before the list change: the data-set notification can drop focus at once.
        val nextFocus = focusedId?.let { id -> items.firstOrNull { it.id == id }?.id
            ?: items.getOrNull(focusedIndex.coerceAtMost(items.lastIndex))?.id }
        val target = nextFocus?.let { token(shelf.source, it) }
        if (focusedId != null && items.isEmpty()) {
            clearFocusRestore()
            if (!container.isInTouchMode) activity.findViewById<View>(R.id.catalogFeatureDetails).requestFocus()
        }
        if (target != null) { pendingFocus = target; pendingUpdateFocus = target }
        val adapter = shelf.rail.adapter as? M3uCatalogAdapter
        if (adapter == null) {
            shelf.rail.adapter = M3uCatalogAdapter(cards, activity.lifecycleScope,
                { thumbnail(it, shelf.source.provider == HomeProvider.TILVIDS) }, { index ->
                    if (pendingFocus == null) shelf.items.getOrNull(index)?.let { selected(token(shelf.source, it.id)) }
                }, { index -> shelf.items.getOrNull(index)?.let { play(shelf, it) } }, horizontal = true)
            BundleCompat.getParcelable(states, shelf.source.key, Parcelable::class.java)?.let { shelf.rail.layoutManager?.onRestoreInstanceState(it) }
        } else adapter.submit(cards)
        syncRail(shelf, items.isNotEmpty())
        observeFirstCard(shelf)
        if (target != null) {
            restoreFocus()
            // The pass that follows the list change can still detach and rebuild the focused holder;
            // finish the restore once that pass has settled instead of trusting the synchronous call.
            shelf.rail.post { restoreUpdateFocus(shelf, target) }
        }
        updateImages(); restoreFocus()
    }
    private fun clearFrameObserver(shelf: Shelf) {
        shelf.frameObserver?.let { if (shelf.rail.viewTreeObserver.isAlive) shelf.rail.viewTreeObserver.removeOnPreDrawListener(it) }
        shelf.frameObserver = null
    }
    /** First nonempty rail pre-draw with a visible attached card, not proof of screen presentation. */
    private fun observeFirstCard(shelf: Shelf) {
        val measurement = shelf.measurement ?: return
        if (shelf.firstFrameObserved || shelf.frameObserver != null || shelf.items.isEmpty()) return
        val observer = ViewTreeObserver.OnPreDrawListener {
            if (!active || !visible || shelf.measurement !== measurement || shelves[shelf.source.key] !== shelf) {
                clearFrameObserver(shelf)
            } else if (shelf.rail.isAttachedToWindow && shelf.rail.isShown && (0 until shelf.rail.childCount).any {
                val card = shelf.rail.getChildAt(it)
                card.isShown && card.isLaidOut && card.getGlobalVisibleRect(Rect())
            }) {
                measurement.visibleCard()
                shelf.firstFrameObserved = true
                clearFrameObserver(shelf)
                logMeasurement(shelf, measurement)
            }
            true
        }
        shelf.frameObserver = observer
        shelf.rail.viewTreeObserver.addOnPreDrawListener(observer)
    }
    private fun logMeasurement(shelf: Shelf, measurement: VerificationMeasurement) {
        if (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            measurement.summary()?.let { Log.d("HomeVerification", "provider=${shelf.source.provider} " + it.diagnostic()) }
        }
    }
    private fun publish(shelf: Shelf, items: List<HomeSourceItem>, loaded: List<HomeSourceItem>) {
        renderCards(shelf, items)
        shelf.ready = true
        shelf.showAll.visibility = if (shelf.hasMore || shelf.incomplete) View.VISIBLE else View.GONE
        setStatus(shelf, readyStatus(shelf, items, loaded))
        if (shelf.incomplete || (items.isEmpty() && loaded.isNotEmpty())) shelf.retry.visibility = View.VISIBLE
        restoreFocus()
    }
    private fun readyStatus(shelf: Shelf, items: List<HomeSourceItem>, loaded: List<HomeSourceItem>): String {
        val details = SourceHealthText.verification(activity, shelf.measurement?.summary())
        val headline = when {
            items.isNotEmpty() -> countStatus(items.size)
            shelf.incomplete -> null
            loaded.isNotEmpty() -> activity.getString(R.string.home_sources_none_playable)
            else -> activity.getString(R.string.home_sources_no_items)
        }
        return (listOfNotNull(headline) + details).joinToString("\n")
    }
    /**
     * A page above [HomeSources.MAX_SHELF_ITEMS] is never a rail: the count is reported without any
     * cap language and the only action is the provider's existing full-list screen.
     */
    private fun publishAll(shelf: Shelf, total: Int) {
        renderCards(shelf, emptyList())
        shelf.ready = true
        shelf.showAll.visibility = View.VISIBLE
        setStatus(shelf, activity.resources.getQuantityString(R.plurals.home_sources_total_count, total, total))
        restoreFocus()
    }
    /** Avoid duplicate live-region text events; card insertions leave the status untouched. */
    private fun setStatus(shelf: Shelf, text: CharSequence) {
        if (!TextUtils.equals(shelf.status.text, text)) shelf.status.text = text
    }
    /** The one ready-status format: the number of cards this shelf actually renders. */
    private fun countStatus(count: Int) =
        activity.resources.getQuantityString(R.plurals.home_sources_count, count, count)
    private fun failed(shelf: Shelf, failure: Exception) {
        val kind = (failure as? ArchiveFailure)?.kind
        if (kind == ArchiveErrorKind.RATE_LIMIT) shelf.retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 30) * 1000
        setStatus(shelf, activity.getString(R.string.source_health_operation_failed, SourceHealthText.reason(activity, kind)))
        shelf.retry.visibility = View.VISIBLE
        val fresh = playability.freshness(shelf.source, shelf.window, shelf.items).items
        if (fresh.size != shelf.items.size) renderCards(shelf, fresh)
        syncRail(shelf, shelf.items.isNotEmpty())
        (shelf.rail.adapter as? M3uCatalogAdapter)?.setBusy(false)
        scheduleExpiry(shelf)
        restoreFocus()
    }
    private fun play(shelf: Shelf, item: HomeSourceItem) {
        // Only the load makes loaded cards inert; a running verification pass must never block play.
        if (!active || !visible || launching || shelf.loading || shelf.action?.isActive == true || item !in shelf.items || cooldown(shelf)) return
        if (!freshSelection(shelf, item)) return
        val target = token(shelf.source, item.id)
        selected(target); saveStates()
        if (shelf.source.provider == HomeProvider.ARCHIVE) {
            val identifier = item.identity.legacyArchiveAlias?.let(ContentId::fromLegacyArchiveAlias)?.archiveIdentifier ?: return
            launchSelected(ArchiveDetailsActivity.intent(activity, identifier), target); return
        }
        if (shelf.source.provider != HomeProvider.TILVIDS) {
            ArchivePlayerActivity.sourceStreamIntent(activity, shelf.source, item)?.let { launchSelected(it, target) }
            return
        }
        shelf.pending = item; setStatus(shelf, activity.getString(R.string.url_resolving)); shelf.retry.visibility = View.GONE
        (shelf.rail.adapter as? M3uCatalogAdapter)?.setBusy(true)
        val version = generation
        shelf.action = activity.lifecycleScope.launch {
            try {
                val uuid = item.identity.takeIf { it.provider == ContentProvider.TILVIDS }?.providerLocalId
                    ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                val url = permits.withPermit { resolve(uuid) }
                if (!current(version) || shelves[shelf.source.key] !== shelf) return@launch
                if (!freshSelection(shelf, item)) { shelf.pending = null; return@launch }
                val intent = ArchivePlayerActivity.sourceStreamIntent(activity, shelf.source, item, url)
                    ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                shelf.pending = null; launchSelected(intent, target)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { if (current(version) && shelves[shelf.source.key] === shelf) failed(shelf, failure) }
            finally {
                shelf.action = null
                if (current(version) && shelves[shelf.source.key] === shelf) updateImages()
            }
        }
    }
    private fun launchSelected(intent: Intent, target: String) {
        launching = true
        stop()
        launch(intent, target)
    }
    /** Opens the provider's existing full-list screen; Home does not own a second list activity. */
    private fun openAll(shelf: Shelf) {
        if (!active || !visible || launching || shelf.request?.isActive == true || shelf.showAll.visibility != View.VISIBLE) return
        val target = token(shelf.source, "@all")
        selected(target); saveStates()
        val intent = when (shelf.source.provider) {
            // Archive has its own catalogue screen; every URL-backed provider reuses source results.
            HomeProvider.ARCHIVE -> ArchiveCatalogActivity.intent(activity)
            HomeProvider.TILVIDS, HomeProvider.M3U, HomeProvider.HLS -> SourceResultsActivity.intent(activity, shelf.source.url)
            HomeProvider.WEB -> return
        }
        launchSelected(intent, target)
    }
    fun setVisible(value: Boolean) {
        visible = value
        if (!value) stop() else if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) resume()
        updateImages()
    }
    private fun updateImages() { shelves.values.forEach { shelf -> (shelf.rail.adapter as? M3uCatalogAdapter)?.apply { setImagesEnabled(active && visible && !launching); if (!launching && !shelf.loading && shelf.action?.isActive != true) setBusy(false) } } }
    fun focusedToken(): String? = shelves.values.firstNotNullOfOrNull { shelf ->
        when {
            shelf.retry.hasFocus() -> token(shelf.source, "@retry")
            shelf.showAll.hasFocus() -> token(shelf.source, "@all")
            else -> (shelf.rail.findFocus()?.tag as? Int)?.let { index -> shelf.items.getOrNull(index)?.let { token(shelf.source, it.id) } }
        }
    }
    fun focusedRail(): RecyclerView? = shelves.values.firstOrNull { it.rail.hasFocus() }?.rail
    fun requestFocus(target: String) { pendingUpdateFocus = null; pendingFocus = target; restoreFocus() }
    fun userInteraction() { clearFocusRestore() }
    /** Drops both the explicit and the update-specific restore tokens; focus then stays where it is. */
    private fun clearFocusRestore() { pendingFocus = null; pendingUpdateFocus = null }
    private fun abandonUpdateFocus(target: String) {
        if (pendingFocus == target) pendingFocus = null
        if (pendingUpdateFocus == target) pendingUpdateFocus = null
    }
    /**
     * Finishes the card restore a progressive [renderCards] started once the pass that follows its
     * list change has settled. It only ever targets the same catalogue entry and never takes focus
     * the user (or another control) now holds; user interaction clears the marker first.
     */
    private fun restoreUpdateFocus(shelf: Shelf, target: String) {
        if (pendingUpdateFocus != target) return
        if (!active || !visible || launching || container.isInTouchMode || !container.isAttachedToWindow ||
            shelves[shelf.source.key] !== shelf) { abandonUpdateFocus(target); return }
        // The list change has not been laid out yet: keep the tokens for the pass that follows it.
        if (shelf.rail.isLayoutRequested || shelf.rail.hasPendingAdapterUpdates()) return
        val id = target.substringAfter('\n')
        if (shelf.items.none { it.id == id }) { abandonUpdateFocus(target); return }
        val focused = shelf.rail.findFocus()
        val focusedCardId = (focused?.tag as? Int)?.let { shelf.items.getOrNull(it)?.id }
        // RecyclerView may retain the old adapter position or give another control focus during a reset.
        // Actual user interaction clears the restore marker through userInteraction().
        if (focusedCardId == id) { abandonUpdateFocus(target); return }
        pendingFocus = target
        restoreFocus()
    }
    private fun restoreFocus() {
        val target = pendingFocus ?: return
        if (!active || !visible || launching || container.isInTouchMode || !container.isAttachedToWindow) return
        val shelf = shelves.values.firstOrNull { target.startsWith("real:" + it.source.key + "\n") }
        if (shelf == null) {
            if (activity.findViewById<View>(R.id.catalogFeatureDetails).requestFocus()) clearFocusRestore()
            return
        }
        val id = target.substringAfter('\n')
        if (id == "@retry") { if (shelf.retry.visibility == View.VISIBLE && shelf.retry.requestFocus()) clearFocusRestore(); return }
        if (id == "@all") { if (shelf.showAll.visibility == View.VISIBLE && shelf.showAll.requestFocus()) clearFocusRestore(); return }
        val index = shelf.items.indexOfFirst { it.id == id }
        if (index < 0) {
            if (shelf.ready && activity.findViewById<View>(R.id.catalogFeatureDetails).requestFocus()) clearFocusRestore()
            return
        }
        val manager = shelf.rail.layoutManager as LinearLayoutManager
        // The data-set change that armed this token has not been laid out yet; focusing now would be
        // undone when the holder is detached and rebuilt, so keep the token for the retry pass.
        if (target == pendingUpdateFocus && (shelf.rail.isLayoutRequested || shelf.rail.hasPendingAdapterUpdates())) {
            manager.scrollToPosition(index); shelf.rail.requestLayout()
            return
        }
        val card = manager.findViewByPosition(index)
        if (card != null && card.isLaidOut && !card.isLayoutRequested) { if (card.requestFocus()) clearFocusRestore() }
        else { manager.scrollToPosition(index); shelf.rail.requestLayout() }
    }
    private fun saveStates() { shelves.values.forEach { shelf ->
        states.putParcelable(shelf.source.key, shelf.rail.layoutManager?.onSaveInstanceState())
        states.putLong(shelf.source.key + ":retry", shelf.retryAt)
    } }
    /** UTF-8 length framing preserves field/order/null boundaries without storing catalogue text. */
    private fun hashFields(fields: List<String?>): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        val encoder = Charsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
        val frame = ByteBuffer.allocate(4)
        fun length(value: Int) { frame.clear(); frame.putInt(value); digest.update(frame.array()) }
        length(fields.size)
        for (field in fields) {
            digest.update(if (field == null) 0.toByte() else 1.toByte())
            if (field != null) {
                val bytes = encoder.encode(CharBuffer.wrap(field))
                length(bytes.remaining())
                digest.update(bytes)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: CharacterCodingException) { null }
    private fun windowFingerprint(window: List<HomeSourceItem>): String? =
        hashFields(listOf(window.size.toString()) + window.flatMap { listOf(it.id, it.title, it.poster, it.playbackUrl) })

    private fun readContinuations(saved: Bundle?): MutableMap<String, Continuation> {
        val result = linkedMapOf<String, Continuation>()
        val records = try { saved?.getBundle("home.sources.continuations") } catch (_: RuntimeException) { null }
        val keys = try { records?.keySet()?.take(HomeSources.MAX_SOURCES).orEmpty() } catch (_: RuntimeException) { emptyList() }
        for (key in keys) try {
            if (!hashPattern.matches(key)) continue
            val record = records?.getBundle(key) ?: continue
            if (record.getInt("version", -1) != 1) continue
            val provider = HomeProvider.values().firstOrNull { it.name == record.getString("provider") } ?: continue
            val revision = record.getLong("revision", -1L)
            val next = record.getInt("next", -1)
            val fingerprint = record.getString("window") ?: continue
            if (revision < 0 || next !in 0 until HomeSources.MAX_SHELF_ITEMS || !hashPattern.matches(fingerprint)) continue
            result[key] = Continuation(provider, revision, next, fingerprint)
        } catch (_: RuntimeException) { /* Malformed framework state is never a continuation. */ }
        return result
    }
    fun save(out: Bundle) {
        saveStates()
        out.putBundle("home.sources.states", states)
        val records = Bundle()
        for (shelf in shelves.values.take(HomeSources.MAX_SOURCES)) {
            val key = hashFields(listOf(shelf.source.key)) ?: continue
            val descriptor = if (shelf.window.size in 1..HomeSources.MAX_SHELF_ITEMS && shelf.nextProbeIndex in shelf.window.indices) {
                windowFingerprint(shelf.window)?.let { Continuation(shelf.source.provider, shelf.source.revision, shelf.nextProbeIndex, it) }
            } else shelf.restored
            if (descriptor == null) continue
            records.putBundle(key, Bundle().apply {
                putInt("version", 1)
                putString("provider", descriptor.provider.name)
                putLong("revision", descriptor.revision)
                putInt("next", descriptor.next)
                putString("window", descriptor.fingerprint)
            })
        }
        // Fresh nested Bundles prevent later callbacks in this activity from mutating the snapshot.
        out.putBundle("home.sources.continuations", records)
    }
    fun stop() {
        saveStates(); active = false; generation++; reconciliation?.cancel()
        clearFocusRestore()
        shelves.values.forEach { shelf ->
            shelf.reverifyPending = false
            shelf.passId++
            shelf.expiry?.cancel()
            clearFrameObserver(shelf)
            shelf.request?.cancel(); shelf.verify?.cancel(); shelf.action?.cancel(); shelf.capture?.cancel()
            shelf.loading = false
            shelf.verifying = false
        }
        // Explicit evidence flush: survives activity destruction and does not block the main thread.
        playability.flushEvidence()
        updateImages()
    }
    private fun retryButton() = Button(activity).apply {
        setText(R.string.archive_retry)
        // Same string is sentence case elsewhere on Home; keep the shelf button consistent.
        transformationMethod = null
        minHeight = dp(48)
        backgroundTintList = null
        setBackgroundResource(R.drawable.catalog_card_background)
        setTextColor(activity.getColor(R.color.app_text_primary))
    }
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).roundToInt()
}
