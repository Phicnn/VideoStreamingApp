package com.beswatch.app.ui.catalog

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.text.InputFilter
import android.text.TextUtils
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.doOnPreDraw
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.*
import com.beswatch.app.data.catalog.*
import com.beswatch.app.data.playability.*
import com.beswatch.app.databinding.ActivitySourceSearchBinding
import com.beswatch.app.ui.M3uCatalogAdapter
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.security.MessageDigest
import java.util.Locale

/** Title search over the bounded, freshly verified windows this screen loads, plus an explicit provider-catalogue search. */
open class SourceSearchActivity : AppCompatActivity() {
    private class Run(val source: HomeSource) {
        var window = emptyList<HomeSourceItem>()
        var tokens = emptyList<String>()
        val verified = hashSetOf<String>()
        var next = 0
        var done = false
        var partial = false
        var error = false
        var failures = 0
        var retryAt = 0L
    }
    private data class Row(val run: Run, val item: HomeSourceItem, val token: String, val catalogue: Boolean = false)
    private lateinit var binding: ActivitySourceSearchBinding
    private lateinit var cards: M3uCatalogAdapter
    private lateinit var coordinator: PlayabilityCoordinator
    private val thumbnails = ArchiveThumbnailLoader()
    private val loads = Semaphore(2)
    private var runs = linkedMapOf<String, Run>()
    private var rows = emptyList<Row>()
    private var request: Job? = null
    private var expiry: Job? = null
    private var action: Job? = null
    private var actionId = 0
    private var generation = 0
    private var active = false
    private var launching = false
    private var busy = false
    private var registryError = false
    private var selected: String? = null
    private var restoreToken: String? = null
    /** Hashed key of the source chip in effect; null means every verified source. */
    private var filter: String? = null
    private var filterSignature: String? = null
    /** Catalogue (provider-wide) search results, kept apart from the local window rows. */
    private var catalogueJob: Job? = null
    private var catalogueRows = emptyList<Row>()
    private var catalogueBusy = false
    private var catalogueSearched = false
    private var catalogueErrors = 0
    /** How many candidates the last catalogue search actually looked at, capped per source. */
    private var catalogueTried = 0
    private var catalogueTruncated = false
    /** Query the catalogue pass belongs to, plus per-source paging state for "Daha fazla". */
    private var catalogueQuery = ""
    private val cataloguePages = mutableMapOf<String, Int>()
    private val catalogueHasMore = mutableMapOf<String, Boolean>()
    private var catalogueMore = false
    private var cataloguePartial = false

    protected open fun readEnabledSources() = SourceRegistryStore(this).enabledSources()
        .filter { it.provider != HomeProvider.WEB }
    protected open suspend fun loadSource(source: HomeSource) = HomeSources.load(source)
    protected open fun createCoordinator() = CataloguePlayability.coordinator(applicationContext)
    protected open suspend fun resolveTilvids(uuid: String) = TilvidsRepository().playback(uuid)
    protected open suspend fun loadThumbnail(url: String, tilvids: Boolean): Bitmap? {
        if (tilvids && TilvidsRepository.thumbnailUrl(url) == null) return null
        return thumbnails.loadUrl(url, sameOriginOnly = tilvids)
    }
    private fun current(version: Int) = active && !launching && version == generation &&
        lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySourceSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)
        coordinator = createCoordinator()
        ViewCompat.setAccessibilityHeading(binding.sourceSearchHeading, true)
        binding.sourceSearchItems.layoutManager = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        cards = M3uCatalogAdapter(emptyList(), lifecycleScope, { url ->
            loadThumbnail(url, rows.firstOrNull { it.item.poster == url }?.run?.source?.provider == HomeProvider.TILVIDS)
        }, { index ->
            if (!binding.sourceSearchItems.hasPendingAdapterUpdates()) rows.getOrNull(index)?.let { selected = it.token }
        }, { index -> if (!binding.sourceSearchItems.hasPendingAdapterUpdates()) rows.getOrNull(index)?.let(::play) }, itemWidthDp = 150, imageHeightDp = 92)
        binding.sourceSearchItems.adapter = cards
        val query = runCatching { savedInstanceState?.getString("query") }.getOrNull().orEmpty().take(ArchiveRepository.MAX_TITLE_QUERY_LENGTH)
        selected = runCatching { savedInstanceState?.getString("selected") }.getOrNull()?.takeIf { it.matches(Regex("[a-f0-9]{64}")) }
        filter = runCatching { savedInstanceState?.getString("filter") }.getOrNull()?.takeIf { it.matches(Regex("[a-f0-9]{64}")) }
        restoreToken = selected.takeIf { runCatching { savedInstanceState?.getBoolean("resultFocus") }.getOrNull() == true }
        binding.sourceSearchQuery.filters = arrayOf(InputFilter.LengthFilter(ArchiveRepository.MAX_TITLE_QUERY_LENGTH))
        binding.sourceSearchQuery.setText(query)
        val cursor = runCatching { savedInstanceState?.getInt("cursor", query.length) }.getOrNull() ?: query.length
        binding.sourceSearchQuery.setSelection(cursor.coerceIn(0, query.length))
        binding.sourceSearchQuery.doAfterTextChanged {
            restoreToken = null; selected = null
            catalogueJob?.cancel(); catalogueRows = emptyList(); catalogueBusy = false; catalogueSearched = false; catalogueErrors = 0; catalogueTried = 0; catalogueTruncated = false; catalogueMore = false; cataloguePages.clear(); catalogueHasMore.clear()
            actionId++; action?.cancel(); busy = false
            binding.sourceSearchItems.scrollToPosition(0)
            if (active) render()
        }
        binding.sourceSearchQuery.setOnFocusChangeListener { _, focused -> if (focused) restoreToken = null }
        binding.sourceSearchQuery.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(binding.sourceSearchQuery.windowToken, 0)
                searchCatalogue()
                true
            } else false
        }
        binding.sourceSearchClear.setOnClickListener { binding.sourceSearchQuery.setText("") }
        binding.sourceSearchCatalogue.setOnClickListener { searchCatalogue() }
        binding.sourceSearchMore.setOnClickListener { loadMoreCatalogue() }
        binding.sourceSearchBack.setOnClickListener { finish() }
        binding.sourceSearchRetry.setOnClickListener { refresh(true) }
        binding.sourceSearchItems.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { view.post { restoreFocus() } }
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        // On a television the soft keyboard would cover the results before anything is typed, so only a
        // touch device focuses the field on entry; a remote reaches it with D-pad when it wants to type.
        if (restoreToken == null && binding.root.isInTouchMode) binding.sourceSearchQuery.requestFocus()
    }

    override fun onResume() { super.onResume(); active = true; launching = false; cards.setImagesEnabled(true); refresh(false) }
    private fun enabled(): List<HomeSource> = try {
        readEnabledSources().distinctBy { it.key }.take(HomeSources.MAX_SOURCES).also { registryError = false }
    } catch (_: Exception) { registryError = true; emptyList() }
    private fun refresh(manual: Boolean) {
        val sources = enabled()
        generation++; request?.cancel(); expiry?.cancel(); actionId++; action?.cancel(); busy = false
        val version = generation
        val previous = runs
        runs = linkedMapOf<String, Run>().apply { sources.forEach { source ->
            put(source.key, Run(source).apply { retryAt = previous[source.key]?.takeIf { it.source == source }?.retryAt ?: 0 })
        } }
        render()
        request = lifecycleScope.launch {
            runs.values.map { run -> launch { loadAndVerify(run, previous[run.source.key], manual, version) } }.joinAll()
            if (current(version)) render()
        }
    }
    private suspend fun loadAndVerify(run: Run, previous: Run?, manual: Boolean, version: Int) {
        try {
            if (SystemClock.elapsedRealtime() < run.retryAt) { run.error = true; return }
            val loaded = loads.withPermit {
                currentCoroutineContext().ensureActive()
                if (!current(version)) throw CancellationException()
                loadSource(run.source)
            }.distinctBy { it.id }
            if (!current(version) || runs[run.source.key] !== run) return
            val limit = if (run.source.provider in listOf(HomeProvider.ARCHIVE, HomeProvider.TILVIDS)) HomeSources.VERIFY_WINDOW else HomeSources.MAX_SHELF_ITEMS
            run.window = loaded.take(limit)
            run.tokens = PlayabilityKey.keys(run.source, run.window).map { token(run.source, it) }
            run.partial = loaded.size > run.window.size
            val same = previous?.takeIf { it.source == run.source }?.window?.let { old ->
                old.size == run.window.size && old.indices.all { i ->
                    val a = old[i]; val b = run.window[i]
                    a.id == b.id && a.title == b.title && a.poster == b.poster && a.playbackUrl == b.playbackUrl
                }
            } == true
            val start = if (manual && same) previous!!.next else 0
            run.next = start
            val measurement = coordinator.measurement(run.window.size)
            coordinator.verifyProgressively(run.source, run.window, measurement = measurement,
                deadlineMillis = HomeSources.VERIFY_DEADLINE_MILLIS, probeStartIndex = start,
                onProbeStarted = { index -> if (current(version) && runs[run.source.key] === run) run.next = (index + 1) % run.window.size },
                onRateLimited = { record ->
                    val single = run.source.provider in listOf(HomeProvider.ARCHIVE, HomeProvider.TILVIDS)
                    if (single && current(version)) { run.retryAt = SystemClock.elapsedRealtime() + (record.retryAfterSeconds ?: 30) * 1000; run.error = true }
                    single
                }) { item -> if (current(version) && runs[run.source.key] === run) { run.verified += item.id; render() } }
            val summary = measurement.summary()!!
            run.failures = summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE)
            run.partial = run.partial || summary.end == VerificationMeasurement.End.DEADLINE ||
                summary.count(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT) > 0 || summary.count(VerificationMeasurement.Outcome.QUEUED_RATE_LIMIT) > 0
        } catch (cancel: CancellationException) { throw cancel }
        catch (failure: Exception) {
            run.error = true
            if (failure is ArchiveFailure && failure.kind == ArchiveErrorKind.RATE_LIMIT)
                run.retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 30) * 1000
        } finally { run.done = true; if (current(version) && runs[run.source.key] === run) render() }
    }
    private fun render() {
        if (!active || launching) return
        val allowed = enabled()
        val freshRows = runs.values.filter { it.source in allowed }.flatMap { run ->
            val fresh = coordinator.freshness(run.source, run.window).items.filter { it.id in run.verified }
            if (fresh.size < run.verified.size) run.partial = true
            run.window.mapIndexedNotNull { index, item -> if (item in fresh) Row(run, item, run.tokens[index]) else null }
        }
        if (binding.sourceSearchItems.hasFocus() && restoreToken == null)
            (binding.sourceSearchItems.findFocus()?.tag as? Int)?.let { rows.getOrNull(it)?.token }?.let { restoreToken = it }
        val live = runs.values.filter { it.source in allowed }
        if (filter != null && !registryError && live.none { sourceToken(it.source) == filter } &&
            catalogueRows.none { sourceToken(it.run.source) == filter }) filter = null
        val query = binding.sourceSearchQuery.text.toString()
        val matching = freshRows.filter { matchesTitle(it.item.title, query) }
        // Catalogue rows obey exactly the same rules as local ones: still verified right now, still
        // title-matched, and subject to the chosen source filter. An expired catalogue row is dropped
        // here instead of lingering as a card that cannot be clicked.
        val catalogueMatching = catalogueRows.filter { row ->
            row.run.source in allowed && matchesTitle(row.item.title, query) &&
                row.item in coordinator.freshness(row.run.source, row.run.window, listOf(row.item)).items
        }
        if (catalogueMatching.size != catalogueRows.size) catalogueRows = catalogueMatching
        val matchedAll = (matching + catalogueMatching).distinctBy { it.run.source.key to it.item.id }
        val visibleLocal = matching.filter { filter == null || sourceToken(it.run.source) == filter }
        val visibleCatalogue = catalogueMatching.filter { filter == null || sourceToken(it.run.source) == filter }
        val seen = visibleLocal.map { it.run.source.key to it.item.id }.toSet()
        rows = visibleLocal + visibleCatalogue.filter { (it.run.source.key to it.item.id) !in seen }
        val allSources = (live.map { it.source } + catalogueRows.map { it.run.source }).distinctBy { it.key }
        renderFilters(matchedAll, allSources)
        cards.submit(rows.map { M3uCatalogItem(it.item.title + "\n" + it.run.source.label, it.item.playbackUrl.orEmpty(), it.item.poster) })
        cards.setBusy(busy)
        val loading = runs.values.count { !it.done }
        val partial = runs.values.count { it.partial }
        val errors = runs.values.count { it.error }
        val failures = runs.values.sumOf { it.failures }
        binding.sourceSearchStatus.accessibilityLiveRegion = if (loading > 0) View.ACCESSIBILITY_LIVE_REGION_NONE else View.ACCESSIBILITY_LIVE_REGION_POLITE
        // One primary line says what the grid shows; at most one compact detail line adds the caveats.
        // The old shape stacked up to thirteen newline-joined clauses before the results.
        val primary = when {
            catalogueBusy -> getString(R.string.source_search_catalogue_busy)
            !catalogueBusy && catalogueSearched && catalogueRows.isNotEmpty() -> getString(R.string.source_search_catalogue_count, catalogueRows.size, catalogueTried)
            !catalogueBusy && catalogueSearched && catalogueRows.isEmpty() && catalogueErrors == 0 -> getString(R.string.source_search_catalogue_none)
            filter != null && rows.isEmpty() && matchedAll.isNotEmpty() -> getString(R.string.source_search_filter_none)
            registryError -> getString(R.string.home_sources_read_error)
            allowed.isEmpty() -> getString(R.string.home_sources_empty)
            else -> getString(R.string.source_search_count, rows.size)
        }
        val details = listOfNotNull(
            getString(R.string.source_search_loading, loading).takeIf { loading > 0 },
            getString(R.string.source_search_partial, partial).takeIf { partial > 0 },
            when {
                errors > 0 && failures > 0 -> getString(R.string.source_search_errors, errors, failures)
                errors > 0 -> getString(R.string.source_search_load_errors, errors)
                failures > 0 -> getString(R.string.source_search_verify_failures, failures)
                else -> null
            },
            getString(R.string.source_search_catalogue_errors, catalogueErrors).takeIf { catalogueErrors > 0 },
            getString(R.string.source_search_catalogue_truncated, MAX_CATALOGUE_CANDIDATES).takeIf { catalogueTruncated },
            getString(R.string.source_rate_limit).takeIf { runs.values.any { it.retryAt > SystemClock.elapsedRealtime() } }
        )
        val text = if (details.isEmpty()) primary else primary + "\n" + details.joinToString(" · ")
        if (!TextUtils.equals(binding.sourceSearchStatus.text, text)) binding.sourceSearchStatus.text = text
        // Retry offers to finish a pass that could not complete. When cards are already on screen and only
        // verification failures happened, it is noise: the user can re-run the catalogue instead.
        binding.sourceSearchRetry.visibility =
            if (loading == 0 && (registryError || rows.isEmpty() || partial > 0 || errors > 0)) View.VISIBLE else View.GONE
        binding.sourceSearchCatalogue.visibility =
            if (binding.sourceSearchQuery.text.toString().trim().length >= CATALOGUE_MIN_QUERY && !catalogueBusy) View.VISIBLE else View.GONE
        binding.sourceSearchMore.visibility = if (catalogueMore && !catalogueBusy) View.VISIBLE else View.GONE
        binding.sourceSearchItems.doOnPreDraw { restoreFocus() }
        expiry?.cancel()
        val localRemaining = runs.values.filter { it.source in allowed }.mapNotNull { coordinator.freshness(it.source, it.window,
            it.window.filter { item -> item.id in it.verified }).expiresInMillis }.minOrNull()
        val catalogueRemaining = catalogueRows.mapNotNull { row ->
            coordinator.freshness(row.run.source, row.run.window, listOf(row.item)).expiresInMillis
        }.minOrNull()
        val remaining = listOfNotNull(localRemaining, catalogueRemaining).minOrNull()
        if (remaining != null) { val version = generation; expiry = lifecycleScope.launch { delay(remaining); if (current(version)) render() } }
    }
    /**
     * Source chips are a purely local view over rows that are already loaded, verified and title-matched:
     * choosing one never triggers a load, a probe or a re-verification.
     */
    private fun renderFilters(matched: List<Row>, allSources: List<HomeSource>) {
        // Chips come from every live source, not only from sources that currently match, so the source the
        // user filtered on stays visible (and switchable) even when it has zero matches right now.
        val counts = allSources.map { source ->
            sourceToken(source) to (source to matched.count { it.run.source.key == source.key })
        }
        val visible = counts.filter { (token, counted) -> counted.second > 0 || token == filter }
        val show = visible.size > 1 || filter != null
        val scroll = binding.sourceSearchFilterScroll
        val container = binding.sourceSearchFilters
        if (!show) {
            val hadChipFocus = container.hasFocus()
            if (scroll.visibility != View.GONE) { scroll.visibility = View.GONE; container.removeAllViews(); filterSignature = null }
            // The row disappears while a chip held focus: hand focus to the query, never let it fall to Back.
            if (hadChipFocus) binding.sourceSearchQuery.requestFocus()
            return
        }
        scroll.visibility = View.VISIBLE
        val signature = (listOf(filter ?: "-") + visible.map { "${it.first}:${it.second.second}" }).joinToString("|")
        if (signature == filterSignature) return
        // Rebuilding deletes the focused button, so remember which chip held focus and restore it afterwards.
        val focusedTag = (container.findFocus() as? Button)?.tag as? String
        filterSignature = signature
        container.removeAllViews()
        container.addView(chip(getString(R.string.source_search_filter_all, matched.size), filter == null, ALL_SOURCES_TAG) {
            filter = null
            restoreToken = null
            binding.sourceSearchItems.scrollToPosition(0)
            render()
        })
        visible.forEach { (token, counted) ->
            container.addView(chip(getString(R.string.source_search_filter_item, counted.first.label, counted.second), filter == token, token) {
                filter = if (filter == token) null else token
                restoreToken = null
                binding.sourceSearchItems.scrollToPosition(0)
                render()
            })
        }
        if (focusedTag != null) {
            (container.findViewWithTag<Button>(focusedTag) ?: container.getChildAt(0) as? Button)?.requestFocus()
        }
    }
    private fun chip(text: CharSequence, selectedChip: Boolean, tag: String, onClick: () -> Unit) = Button(this).apply {
        setText(text)
        this.tag = tag
        setBackgroundResource(R.drawable.catalog_chip_background)
        setTextColor(getColor(R.color.app_text_primary))
        isAllCaps = false
        minHeight = (48 * resources.displayMetrics.density).toInt()
        minWidth = (48 * resources.displayMetrics.density).toInt()
        isSelected = selectedChip
        contentDescription = if (selectedChip) getString(R.string.source_search_filter_selected, text) else text
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { marginEnd = (8 * resources.displayMetrics.density).toInt() }
    }
    private fun restoreFocus() {
        val target = restoreToken ?: return
        if (!active || launching || binding.root.isInTouchMode || binding.sourceSearchItems.hasPendingAdapterUpdates()) return
        val index = rows.indexOfFirst { it.token == target }
        if (index < 0) {
            if (runs.values.all { it.done }) { restoreToken = null; binding.sourceSearchQuery.requestFocus() }
            return
        }
        val view = binding.sourceSearchItems.findViewHolderForAdapterPosition(index)?.itemView
        if (view != null && view.isLaidOut && !view.isLayoutRequested) { if (view.requestFocus()) restoreToken = null }
        else binding.sourceSearchItems.scrollToPosition(index)
    }
    private fun available(row: Row): Boolean = if (row.catalogue)
        current(generation) && row.run.source in enabled() && SystemClock.elapsedRealtime() >= row.run.retryAt &&
            row.item in coordinator.freshness(row.run.source, row.run.window, listOf(row.item)).items
    else current(generation) && runs[row.run.source.key] === row.run &&
        row.run.source in enabled() && SystemClock.elapsedRealtime() >= row.run.retryAt && row.item in coordinator.freshness(row.run.source, row.run.window, listOf(row.item)).items
    /**
     * Explicit catalogue search. It asks each enabled provider for title matches from its own catalogue —
     * content the Home screen never loaded — and verifies candidates before anything is shown, so the V3
     * rule holds: a row appears only while it is currently verified playable. Nothing here runs per keystroke.
     */
    private fun searchCatalogue() {
        val query = binding.sourceSearchQuery.text.toString().trim()
        if (query.length < CATALOGUE_MIN_QUERY) return
        catalogueQuery = query
        cataloguePages.clear(); catalogueHasMore.clear(); catalogueMore = false
        catalogueRows = emptyList(); catalogueBusy = true; catalogueSearched = false
        catalogueErrors = 0; cataloguePartial = false; catalogueTried = 0; catalogueTruncated = false
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(binding.sourceSearchQuery.windowToken, 0)
        val sources = enabled()
        render()
        collectCatalogue(sources)
    }
    /** Pages the catalogue forward when at least one provider reported more results. */
    private fun loadMoreCatalogue() {
        if (catalogueBusy || !catalogueMore) return
        val next = enabled().filter { catalogueHasMore[it.key] == true }
        if (next.isEmpty()) { catalogueMore = false; render(); return }
        catalogueBusy = true
        render()
        collectCatalogue(next)
    }
    private fun collectCatalogue(sources: List<HomeSource>) {
        val version = generation
        catalogueJob?.cancel()
        catalogueJob = lifecycleScope.launch {
            val collected = catalogueRows.toMutableList()
            try {
                for (source in sources) {
                    if (!current(version)) return@launch
                    val page = (cataloguePages[source.key] ?: 0) + 1
                    val result = try {
                        catalogueCandidates(source, catalogueQuery, page)
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { catalogueErrors++; null }
                    if (result == null) { catalogueHasMore[source.key] = false; continue }
                    cataloguePages[source.key] = page
                    catalogueHasMore[source.key] = result.second
                    val candidates = result.first
                    if (candidates.isEmpty()) continue
                    catalogueTried += candidates.size
                    if (candidates.size >= MAX_CATALOGUE_CANDIDATES) catalogueTruncated = true
                    val run = Run(source).apply { window = candidates; retryAt = runs[source.key]?.retryAt ?: 0 }
                    val tokens = PlayabilityKey.keys(source, candidates).map { token(source, it) }
                    val measurement = coordinator.measurement(candidates.size)
                    coordinator.verifyProgressively(source, candidates, measurement = measurement,
                        deadlineMillis = HomeSources.VERIFY_DEADLINE_MILLIS, probeStartIndex = 0,
                        onRateLimited = { false }) { item ->
                        val index = candidates.indexOf(item)
                        if (index >= 0 && current(version)) {
                            collected += Row(run, item, tokens[index], catalogue = true)
                            catalogueRows = collected.toList()
                            render()
                        }
                    }
                    val summary = measurement.summary()
                    if (summary != null && summary.end != VerificationMeasurement.End.COMPLETED) cataloguePartial = true
                }
            } finally {
                catalogueBusy = false; catalogueSearched = true
                catalogueMore = catalogueHasMore.values.any { it }
                if (current(version)) render()
            }
        }
    }
    /**
     * Provider-wide title search for one page. Archive and Tilvids answer with a real catalogue query and
     * report whether more pages exist; for M3U/HLS the playlist file *is* the catalogue, so their own loaded
     * list is filtered locally and there is never a second page.
     */
    protected open suspend fun catalogueCandidates(
        source: HomeSource, query: String, page: Int
    ): Pair<List<HomeSourceItem>, Boolean> {
        val result = when (source.provider) {
            HomeProvider.ARCHIVE -> ArchiveRepository().search(page.coerceIn(1, ArchiveSource.MAX_PAGES), query)
                .let { HomeSources.archiveItems(it.entries) to it.hasMore }
            HomeProvider.TILVIDS -> TilvidsRepository().search(query, (page - 1).coerceIn(0, 4))
                .let { HomeSources.tilvidsItems(it.items) to it.hasMore }
            else -> (if (page == 1) loadSource(source).filter { matchesTitle(it.title, query) } else emptyList()) to false
        }
        return result.first.take(MAX_CATALOGUE_CANDIDATES) to result.second
    }    private fun play(row: Row) {
        if (busy || !available(row)) { render(); return }
        selected = row.token; restoreToken = row.token
        if (row.run.source.provider == HomeProvider.ARCHIVE) {
            val id = row.item.identity.legacyArchiveAlias?.let(ContentId::fromLegacyArchiveAlias)?.archiveIdentifier ?: return
            open(ArchiveDetailsActivity.intent(this, id)); return
        }
        if (row.run.source.provider != HomeProvider.TILVIDS) {
            ArchivePlayerActivity.sourceStreamIntent(this, row.run.source, row.item)?.let(::open); return
        }
        val ticket = ++actionId
        val version = generation
        busy = true; cards.setBusy(true)
        action = lifecycleScope.launch {
            try {
                val uuid = row.item.identity.takeIf { it.provider == ContentProvider.TILVIDS }?.providerLocalId ?: return@launch
                val url = resolveTilvids(uuid)
                currentCoroutineContext().ensureActive()
                if (current(version) && available(row)) ArchivePlayerActivity.sourceStreamIntent(this@SourceSearchActivity,
                    row.run.source, row.item, url)?.let(::open)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { if (current(version)) row.run.error = true }
            finally { if (ticket == actionId) { busy = false; if (current(version)) render() } }
        }
    }
    private fun open(intent: Intent) {
        launching = true; active = false; generation++; request?.cancel(); expiry?.cancel(); actionId++; action?.cancel()
        cards.setImagesEnabled(false); startActivity(intent)
    }
    override fun onUserInteraction() { restoreToken = null; super.onUserInteraction() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("query", binding.sourceSearchQuery.text.toString().take(ArchiveRepository.MAX_TITLE_QUERY_LENGTH))
        outState.putInt("cursor", binding.sourceSearchQuery.selectionStart)
        outState.putString("selected", selected)
        outState.putString("filter", filter)
        outState.putBoolean("resultFocus", binding.sourceSearchItems.hasFocus() || launching)
        super.onSaveInstanceState(outState)
    }
    override fun onStop() {
        if (binding.sourceSearchItems.hasFocus()) restoreToken = selected
        active = false; generation++; request?.cancel(); expiry?.cancel(); catalogueJob?.cancel(); actionId++; action?.cancel()
        cards.setImagesEnabled(false); coordinator.flushEvidence()
        super.onStop()
    }
    companion object {
        private const val ALL_SOURCES_TAG = "all-sources"
        private const val CATALOGUE_MIN_QUERY = 2
        private const val MAX_CATALOGUE_CANDIDATES = 12
        fun intent(context: Context) = Intent(context, SourceSearchActivity::class.java)
        internal fun matchesTitle(title: String, query: String): Boolean {
            val locale = Locale("tr", "TR")
            val needle = ArchiveRepository.normalizeTitleQuery(query).lowercase(locale)
            val normalized = title.map { if (it.isWhitespace() || it.isISOControl()) ' ' else it }.joinToString("").trim().replace(Regex(" +"), " ").lowercase(locale)
            return normalized.contains(needle)
        }
        private fun token(source: HomeSource, key: String) = digest(source.key + "\n" + source.revision + "\n" + key)
        /** Hashed so a saved-state filter never carries a raw source address. */
        private fun sourceToken(source: HomeSource) = digest(source.key)
        private fun digest(value: String) = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
