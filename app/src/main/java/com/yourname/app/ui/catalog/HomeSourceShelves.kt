package com.yourname.app.ui.catalog

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Parcelable
import android.os.SystemClock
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
import com.yourname.app.R
import com.yourname.app.data.archive.*
import com.yourname.app.data.catalog.*
import com.yourname.app.ui.M3uCatalogAdapter
import com.yourname.app.ui.archive.ArchiveDetailsActivity
import com.yourname.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.roundToInt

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
    private val index: CatalogIndexStore?
) {
    private class Shelf(val source: HomeSource, val root: LinearLayout, val status: TextView, val retry: Button, val rail: RecyclerView) {
        var items = emptyList<HomeSourceItem>()
        var request: Job? = null
        var ready = false
        var retryAt = 0L
        var pending: HomeSourceItem? = null
        var capture: Job? = null
    }
    private val shelves = linkedMapOf<String, Shelf>()
    private val permits = Semaphore(2)
    private val states = saved?.getBundle("home.sources.states") ?: Bundle()
    private var generation = 0
    private var active = false
    private var visible = true
    private var launching = false
    private var pendingFocus: String? = null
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
        reconciliation = activity.lifecycleScope.launch { index?.reconcile() }
        shelves.keys.filter { it !in keys }.toList().forEach { key ->
            shelves.remove(key)?.let { it.request?.cancel(); it.capture?.cancel(); (it.rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(false); container.removeView(it.root) }
            states.remove(key)
        }
        for ((index, source) in sources.withIndex()) {
            shelves[source.key]?.takeIf { it.source != source }?.let {
                states.putParcelable(source.key, it.rail.layoutManager?.onSaveInstanceState())
                it.request?.cancel()
                it.capture?.cancel()
                (it.rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(false)
                container.removeView(it.root)
                shelves.remove(source.key)
            }
            val shelf = shelves[source.key] ?: create(source).also { shelves[source.key] = it }
            if (container.indexOfChild(shelf.root) != index) {
                container.removeView(shelf.root); container.addView(shelf.root, index)
            }
            if (!shelf.ready && shelf.request?.isActive != true) fetch(shelf)
            if (shelf.ready && shelf.retry.visibility != View.VISIBLE && shelf.request?.isActive != true) {
                shelf.pending = null
                shelf.status.setText(R.string.home_sources_ready)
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
        val status = TextView(activity).apply { setTextColor(activity.getColor(R.color.app_text_secondary)) }
        val retry = retryButton().apply { visibility = View.GONE }
        val rail = RecyclerView(activity).apply {
            layoutManager = LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false)
            isSaveEnabled = false
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { height = dp(220) }
        }
        root.addView(heading); root.addView(status); root.addView(retry); root.addView(rail)
        val shelf = Shelf(source, root, status, retry, rail)
        shelf.retryAt = states.getLong(source.key + ":retry", 0)
        retry.setOnFocusChangeListener { _, focused -> if (focused) selected(token(source, "@retry")) }
        retry.setOnClickListener { shelf.pending?.let { play(shelf, it) } ?: fetch(shelf) }
        rail.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> restoreFocus() }
        rail.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { view.post { restoreFocus() } }
            override fun onChildViewDetachedFromWindow(view: View) {}
        })
        return shelf
    }
    private fun cooldown(shelf: Shelf): Boolean {
        if (SystemClock.elapsedRealtime() >= shelf.retryAt) return false
        shelf.status.setText(R.string.source_rate_limit); shelf.retry.visibility = View.VISIBLE
        if (shelf.items.isEmpty()) shelf.rail.visibility = View.GONE
        return true
    }
    /** An empty shelf must not reserve the 220 dp rail; a failed re-load keeps already loaded cards. */
    private fun syncRail(shelf: Shelf, hasItems: Boolean) { shelf.rail.visibility = if (hasItems) View.VISIBLE else View.GONE }
    private fun fetch(shelf: Shelf) {
        if (!active || shelf.request?.isActive == true || cooldown(shelf)) return
        shelf.pending = null
        shelf.status.setText(R.string.home_sources_loading); shelf.retry.visibility = View.GONE
        if (shelf.items.isEmpty()) syncRail(shelf, false)
        val version = generation
        shelf.request = activity.lifecycleScope.launch {
            try {
                val items = permits.withPermit { load(shelf.source) }.distinctBy { it.id }.take(HomeSources.MAX_ITEMS)
                if (!current(version) || shelves[shelf.source.key] !== shelf) return@launch
                shelf.items = items; shelf.ready = true
                shelf.rail.adapter = M3uCatalogAdapter(items.map { M3uCatalogItem(it.title, it.playbackUrl.orEmpty(), it.poster) }, activity.lifecycleScope,
                    { thumbnail(it, shelf.source.provider == HomeProvider.TILVIDS) }, { index ->
                        if (pendingFocus == null) items.getOrNull(index)?.let { selected(token(shelf.source, it.id)) }
                    }, { index -> items.getOrNull(index)?.let { play(shelf, it) } }, horizontal = true)
                BundleCompat.getParcelable(states, shelf.source.key, Parcelable::class.java)?.let { shelf.rail.layoutManager?.onRestoreInstanceState(it) }
                shelf.status.setText(if (items.isEmpty()) R.string.home_sources_no_items else R.string.home_sources_ready)
                syncRail(shelf, items.isNotEmpty())
                updateImages(); restoreFocus()
                // The optional metadata commit never blocks card actions or supplies cached launch records.
                shelf.capture?.cancel()
                shelf.capture = activity.lifecycleScope.launch {
                    if (current(version) && shelves[shelf.source.key] === shelf) index?.capture(shelf.source, items)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { if (current(version) && shelves[shelf.source.key] === shelf) failed(shelf, failure) }
        }
    }
    private fun failed(shelf: Shelf, failure: Exception) {
        val kind = (failure as? ArchiveFailure)?.kind
        if (kind == ArchiveErrorKind.RATE_LIMIT) shelf.retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 30) * 1000
        shelf.status.setText(when (kind) {
            ArchiveErrorKind.RATE_LIMIT -> R.string.source_rate_limit
            ArchiveErrorKind.ACCESS -> R.string.source_access_error
            ArchiveErrorKind.UNAVAILABLE -> R.string.source_unavailable
            else -> R.string.source_results_error
        })
        shelf.retry.visibility = View.VISIBLE
        syncRail(shelf, shelf.items.isNotEmpty())
        (shelf.rail.adapter as? M3uCatalogAdapter)?.setBusy(false)
        restoreFocus()
    }
    private fun play(shelf: Shelf, item: HomeSourceItem) {
        if (!active || !visible || launching || shelf.request?.isActive == true || item !in shelf.items || cooldown(shelf)) return
        val target = token(shelf.source, item.id)
        selected(target); saveStates()
        if (shelf.source.provider == HomeProvider.ARCHIVE) {
            val identifier = item.identity.legacyArchiveAlias?.let(ContentId::fromLegacyArchiveAlias)?.archiveIdentifier ?: return
            launching = true; launch(ArchiveDetailsActivity.intent(activity, identifier), target); return
        }
        if (shelf.source.provider != HomeProvider.TILVIDS) {
            ArchivePlayerActivity.streamIntent(activity, item.playbackUrl.orEmpty(), item.title)?.let { launching = true; launch(it, target) }
            return
        }
        shelf.pending = item; shelf.status.setText(R.string.url_resolving); shelf.retry.visibility = View.GONE
        (shelf.rail.adapter as? M3uCatalogAdapter)?.setBusy(true)
        val version = generation
        shelf.request = activity.lifecycleScope.launch {
            try {
                val uuid = item.identity.takeIf { it.provider == ContentProvider.TILVIDS }?.providerLocalId
                    ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                val url = permits.withPermit { resolve(uuid) }
                if (!current(version) || shelves[shelf.source.key] !== shelf) return@launch
                val intent = ArchivePlayerActivity.streamIntent(activity, url, item.title) ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                shelf.pending = null; launching = true; launch(intent, target)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { if (current(version) && shelves[shelf.source.key] === shelf) failed(shelf, failure) }
        }
    }
    fun setVisible(value: Boolean) {
        visible = value
        if (!value) stop() else if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) resume()
        updateImages()
    }
    private fun updateImages() { shelves.values.forEach { (it.rail.adapter as? M3uCatalogAdapter)?.apply { setImagesEnabled(active && visible && !launching); if (!launching && it.request?.isActive != true) setBusy(false) } } }
    fun focusedToken(): String? = shelves.values.firstNotNullOfOrNull { shelf ->
        if (shelf.retry.hasFocus()) token(shelf.source, "@retry") else (shelf.rail.findFocus()?.tag as? Int)?.let { index -> shelf.items.getOrNull(index)?.let { token(shelf.source, it.id) } }
    }
    fun focusedRail(): RecyclerView? = shelves.values.firstOrNull { it.rail.hasFocus() }?.rail
    fun requestFocus(target: String) { pendingFocus = target; restoreFocus() }
    fun userInteraction() { pendingFocus = null }
    private fun restoreFocus() {
        val target = pendingFocus ?: return
        if (!active || !visible || launching || container.isInTouchMode || !container.isAttachedToWindow) return
        val shelf = shelves.values.firstOrNull { target.startsWith("real:" + it.source.key + "\n") }
        if (shelf == null) {
            if (activity.findViewById<View>(R.id.catalogFeatureDetails).requestFocus()) pendingFocus = null
            return
        }
        val id = target.substringAfter('\n')
        if (id == "@retry") { if (shelf.retry.visibility == View.VISIBLE && shelf.retry.requestFocus()) pendingFocus = null; return }
        val index = shelf.items.indexOfFirst { it.id == id }
        if (index < 0) {
            if (shelf.ready && activity.findViewById<View>(R.id.catalogFeatureDetails).requestFocus()) pendingFocus = null
            return
        }
        val manager = shelf.rail.layoutManager as LinearLayoutManager
        val card = manager.findViewByPosition(index)
        if (card != null && card.isLaidOut && !card.isLayoutRequested) { if (card.requestFocus()) pendingFocus = null }
        else { manager.scrollToPosition(index); shelf.rail.requestLayout() }
    }
    private fun saveStates() { shelves.values.forEach { shelf ->
        states.putParcelable(shelf.source.key, shelf.rail.layoutManager?.onSaveInstanceState())
        states.putLong(shelf.source.key + ":retry", shelf.retryAt)
    } }
    fun save(out: Bundle) { saveStates(); out.putBundle("home.sources.states", states) }
    fun stop() {
        saveStates(); active = false; generation++; reconciliation?.cancel()
        shelves.values.forEach { it.request?.cancel(); it.capture?.cancel() }
        updateImages()
    }
    private fun retryButton() = Button(activity).apply {
        setText(R.string.archive_retry)
        minHeight = dp(48)
        backgroundTintList = null
        setBackgroundResource(R.drawable.catalog_card_background)
        setTextColor(activity.getColor(R.color.app_text_primary))
    }
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).roundToInt()
}
