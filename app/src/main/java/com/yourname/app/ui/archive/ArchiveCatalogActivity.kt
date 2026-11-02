package com.yourname.app.ui.archive

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Parcelable
import android.os.SystemClock
import android.text.InputFilter
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.view.doOnNextLayout
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.ArchivePage
import com.yourname.app.data.archive.ArchiveRepository
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.data.archive.ArchiveSort
import com.yourname.app.data.archive.ArchiveThumbnailLoader
import com.yourname.app.databinding.ActivityArchiveCatalogBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

open class ArchiveCatalogActivity : AppCompatActivity() {
    private lateinit var binding: ActivityArchiveCatalogBinding
    private lateinit var grid: GridLayoutManager
    private lateinit var adapter: ArchiveCatalogAdapter
    private val repository = ArchiveRepository()
    private val entries = mutableListOf<ArchiveEntry>()
    private var page = 0
    private var hasMore = true
    private var selectedId: String? = null
    private var request: Job? = null
    private var requestGeneration = 0
    private var loading = false
    private var lastFailure: ArchiveFailure? = null
    private var retryAt = 0L
    private var restorePending = true
    private var savedGrid: Parcelable? = null
    private var savedWidth = 0
    private var focusTarget = "grid"
    private var appliedQuery = ""
    private var appliedYear: Int? = null
    private var appliedSort = ArchiveSort.POPULAR
    private val thumbnailLoader by lazy { ArchiveThumbnailLoader() }
    private var imagesActive = false
    private val television get() = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
    private var filtersExpanded = true
    private var scrollGesture = false

    protected open suspend fun loadThumbnail(identifier: String): Bitmap? = thumbnailLoader.load(identifier)
    protected open suspend fun searchPage(page: Int, title: String, year: Int?, sort: ArchiveSort): ArchivePage =
        repository.search(page, title, year, sort)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchiveCatalogBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setAccessibilityHeading(binding.archiveTitle, true)
        binding.archiveBack.setOnClickListener { finish() }
        binding.archiveMore.setOnClickListener { loadFromNavigation() }
        filtersExpanded = savedInstanceState?.getBoolean("filtersExpanded", !television) ?: !television
        binding.archiveFilterToggle.setOnClickListener { setFiltersExpanded(!filtersExpanded) }
        setFiltersExpanded(filtersExpanded)
        if (television) {
            val verticalPadding = (8 * resources.displayMetrics.density).toInt()
            binding.root.setPadding(binding.root.paddingLeft, verticalPadding, binding.root.paddingRight, verticalPadding)
            binding.archiveQuery.maxLines = 1
            binding.archiveStatus.textSize = 12f
        }
        binding.archiveRetry.setOnClickListener { loadNextPage() }
        binding.archiveSearch.filters = arrayOf(InputFilter.LengthFilter(ArchiveRepository.MAX_TITLE_QUERY_LENGTH))
        binding.archiveYear.filters = arrayOf(InputFilter.LengthFilter(32))
        binding.archiveSort.adapter = ArrayAdapter.createFromResource(this, R.array.archive_sort_options, R.layout.archive_sort_row)
            .apply { setDropDownViewResource(R.layout.archive_sort_row) }
        binding.archiveSearchSubmit.setOnClickListener { submitSearch() }
        val submitAction = TextView.OnEditorActionListener { _, actionId, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER || event?.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_NULL && enter) {
                if (event == null || event.action == KeyEvent.ACTION_UP && !event.isCanceled) submitSearch()
                true
            } else false
        }
        binding.archiveSearch.setOnEditorActionListener(submitAction)
        binding.archiveYear.setOnEditorActionListener(submitAction)
        binding.archiveSearchClear.setOnClickListener {
            binding.archiveSearch.setText("")
            binding.archiveYear.setText("")
            binding.archiveSort.setSelection(ArchiveSort.POPULAR.ordinal)
            submitSearch()
        }
        restore(savedInstanceState)
        binding.archiveSearch.doAfterTextChanged { updatePendingFilters() }
        binding.archiveYear.doAfterTextChanged { updatePendingFilters() }
        binding.archiveSort.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = updatePendingFilters()
            override fun onNothingSelected(parent: AdapterView<*>?) = updatePendingFilters()
        }
        updatePendingFilters()
        grid = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        binding.archiveGrid.layoutManager = grid
        binding.archiveGrid.isSaveEnabled = false
        adapter = ArchiveCatalogAdapter(entries, lifecycleScope, { loadThumbnail(it) }, { selectedId = it.identifier }) { entry ->
            selectedId = entry.identifier
            startActivity(ArchiveDetailsActivity.intent(this, entry.identifier))
        }
        binding.archiveGrid.adapter = adapter
        binding.archiveGrid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(view: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) scrollGesture = true
                else if (state == RecyclerView.SCROLL_STATE_IDLE) scrollGesture = false
            }
            override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0 && scrollGesture && nearEnd()) {
                    scrollGesture = false
                    loadFromNavigation()
                }
            }
        })
        if (page == 0 && lastFailure == null) loadNextPage() else showState()
        if (savedInstanceState != null || page > 0 || lastFailure != null) restoreGrid()
    }

    private fun submitSearch() {
        val year = try { ArchiveRepository.parseYearFilter(binding.archiveYear.text.toString()) }
        catch (_: IllegalArgumentException) {
            setFiltersExpanded(true)
            binding.archiveYear.error = getString(R.string.archive_year_invalid)
            binding.archiveYear.requestFocus()
            return
        }
        binding.archiveYear.error = null
        val query = ArchiveRepository.normalizeTitleQuery(binding.archiveSearch.text.toString())
        val sort = ArchiveSort.values().getOrElse(binding.archiveSort.selectedItemPosition) { ArchiveSort.POPULAR }
        if (query == appliedQuery && year == appliedYear && sort == appliedSort) {
            if (television) {
                setFiltersExpanded(false)
                binding.archiveFilterToggle.requestFocus()
            }
            return
        }
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(binding.archiveSearch.windowToken, 0)
        ++requestGeneration
        request?.cancel()
        request = null
        loading = false
        appliedQuery = query
        appliedYear = year
        appliedSort = sort
        if (television) {
            setFiltersExpanded(false)
            binding.archiveFilterToggle.requestFocus()
        }
        updatePendingFilters()
        val removed = entries.size
        entries.clear()
        adapter.notifyItemRangeRemoved(0, removed)
        grid.scrollToPositionWithOffset(0, 0)
        page = 0
        hasMore = true
        lastFailure = null
        selectedId = null
        savedGrid = null
        savedWidth = 0
        restorePending = false
        // The source cooldown belongs to all queries, including the default catalogue.
        loadNextPage()
    }

    private fun updatePendingFilters() {
        val year = runCatching { ArchiveRepository.parseYearFilter(binding.archiveYear.text.toString()) }
        val sort = ArchiveSort.values().getOrElse(binding.archiveSort.selectedItemPosition) { ArchiveSort.POPULAR }
        val changed = year.isFailure || year.getOrNull() != appliedYear || sort != appliedSort ||
            ArchiveRepository.normalizeTitleQuery(binding.archiveSearch.text.toString()) != appliedQuery
        binding.archiveFilterPending.visibility = if (changed) View.VISIBLE else View.GONE
    }

    private fun setFiltersExpanded(expanded: Boolean) {
        filtersExpanded = expanded
        binding.archiveFilterPanel.visibility = if (expanded) View.VISIBLE else View.GONE
        binding.archiveFilterToggle.isSelected = expanded
    }

    private fun nearEnd() = entries.isNotEmpty() && grid.findLastVisibleItemPosition() >= entries.size - grid.spanCount * 2

    private fun loadFromNavigation() {
        if (!loading && lastFailure == null && page < ArchiveSource.MAX_PAGES) loadNextPage()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && event.action == KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0 && binding.archiveGrid.hasFocus() && nearEnd()) loadFromNavigation()
        return super.dispatchKeyEvent(event)
    }

    private fun loadNextPage() {
        if (loading || !hasMore) return
        if (SystemClock.elapsedRealtime() < retryAt) {
            lastFailure = ArchiveFailure(ArchiveErrorKind.RATE_LIMIT)
            showState()
            return
        }
        val nextPage = page + 1
        if (nextPage > ArchiveSource.MAX_PAGES) return
        loading = true
        lastFailure = null
        showState()
        val generation = ++requestGeneration
        val query = appliedQuery
        val year = appliedYear
        val sort = appliedSort
        request = lifecycleScope.launch {
            try {
                val result = searchPage(nextPage, query, year, sort)
                if (generation != requestGeneration) return@launch
                val existing = entries.mapTo(mutableSetOf()) { it.identifier }
                val added = result.entries.filter { existing.add(it.identifier) }
                val start = entries.size
                entries.addAll(added)
                adapter.notifyItemRangeInserted(start, added.size)
                page = nextPage
                hasMore = result.hasMore
                loading = false
                showState()
                if (restorePending) {
                    focusedControl()?.let { focusTarget = it }
                    restoreGrid()
                }
            } catch (failure: ArchiveFailure) {
                if (generation != requestGeneration) return@launch
                loading = false
                lastFailure = failure
                retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 0) * 1000
                showState()
                if (restorePending) restoreGrid()
            }
        }
    }

    private fun showState() {
        val titleSummary = if (appliedQuery.isEmpty()) getString(R.string.archive_search_all)
            else getString(R.string.archive_search_query, appliedQuery)
        binding.archiveQuery.text = getString(R.string.archive_filter_summary, titleSummary,
            appliedYear?.toString() ?: getString(R.string.archive_year_all), resources.getStringArray(R.array.archive_sort_options)[appliedSort.ordinal])
        binding.archiveProgress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.archiveRetry.visibility = if (lastFailure != null) View.VISIBLE else View.GONE
        binding.archiveMore.visibility = if (page > 0 && page < ArchiveSource.MAX_PAGES && hasMore && !loading && lastFailure == null) View.VISIBLE else View.GONE
        binding.archiveStatus.text = when {
            loading -> getString(R.string.archive_loading)
            lastFailure != null -> archiveError(lastFailure!!)
            entries.isEmpty() -> getString(R.string.archive_empty)
            page >= ArchiveSource.MAX_PAGES -> resources.getQuantityString(R.plurals.archive_limit, entries.size, entries.size)
            else -> resources.getQuantityString(R.plurals.archive_count, entries.size, entries.size)
        }
        binding.archiveGrid.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
        updateImages()
    }

    private fun updateImages() {
        adapter.setImagesEnabled(imagesActive && !loading && binding.archiveGrid.visibility == View.VISIBLE)
    }

    override fun onStart() {
        super.onStart()
        imagesActive = true
        updateImages()
    }

    override fun onStop() {
        scrollGesture = false
        imagesActive = false
        updateImages()
        super.onStop()
    }

    private fun restoreGrid() {
        if (entries.isEmpty()) {
            if (!restoreControlFocus()) {
                if (loading && focusTarget == "grid") return
                binding.archiveBack.requestFocus()
            }
            restorePending = false
            return
        }
        val position = entries.indexOfFirst { it.identifier == selectedId }.coerceAtLeast(0)
        val generation = requestGeneration
        if (savedWidth == resources.configuration.screenWidthDp && savedGrid != null) grid.onRestoreInstanceState(savedGrid)
        else grid.scrollToPositionWithOffset(position, 0)
        binding.archiveGrid.doOnNextLayout {
            if (generation != requestGeneration) return@doOnNextLayout
            if (!restoreControlFocus()) grid.findViewByPosition(position)?.requestFocus()
        }
        binding.archiveGrid.requestLayout()
        restorePending = false
    }

    private fun restoreControlFocus(): Boolean {
        val target = when (focusTarget) {
            "back" -> binding.archiveBack
            "more" -> binding.archiveMore
            "retry" -> binding.archiveRetry
            "search" -> binding.archiveSearch
            "year" -> binding.archiveYear
            "sort" -> binding.archiveSort
            "submit" -> binding.archiveSearchSubmit
            "clear" -> binding.archiveSearchClear
            "filters" -> binding.archiveFilterToggle
            else -> null
        } ?: return false
        if (target.visibility != View.VISIBLE || !target.requestFocus()) return false
        return true
    }

    private fun focusedControl(): String? = when {
        binding.archiveBack.hasFocus() -> "back"
        binding.archiveMore.hasFocus() -> "more"
        binding.archiveRetry.hasFocus() -> "retry"
        binding.archiveSearch.hasFocus() -> "search"
        binding.archiveYear.hasFocus() -> "year"
        binding.archiveSort.hasFocus() -> "sort"
        binding.archiveSearchSubmit.hasFocus() -> "submit"
        binding.archiveSearchClear.hasFocus() -> "clear"
        binding.archiveFilterToggle.hasFocus() -> "filters"
        else -> null
    }

    private fun restore(state: Bundle?) {
        if (state == null) return
        appliedQuery = ArchiveRepository.normalizeTitleQuery(state.getString("appliedQuery").orEmpty())
        appliedYear = state.getInt("appliedYear", 0).takeIf { it in 1000..9999 }
        appliedSort = ArchiveSort.values().firstOrNull { it.name == state.getString("appliedSort") } ?: ArchiveSort.POPULAR
        binding.archiveYear.setText(state.getString("yearDraft") ?: appliedYear?.toString().orEmpty())
        val yearLength = binding.archiveYear.length()
        binding.archiveYear.setSelection(state.getInt("yearSelectionStart").coerceIn(0, yearLength),
            state.getInt("yearSelectionEnd").coerceIn(0, yearLength))
        val draftSort = ArchiveSort.values().firstOrNull { it.name == state.getString("sortDraft") } ?: appliedSort
        binding.archiveSort.setSelection(draftSort.ordinal)
        binding.archiveSearch.setText(state.getString("queryDraft").orEmpty())
        val queryLength = binding.archiveSearch.length()
        binding.archiveSearch.setSelection(state.getInt("querySelectionStart").coerceIn(0, queryLength),
            state.getInt("querySelectionEnd").coerceIn(0, queryLength))
        val ids = state.getStringArrayList("ids").orEmpty()
        val titles = state.getStringArrayList("titles").orEmpty()
        val dates = state.getStringArrayList("dates").orEmpty()
        if (ids.size == titles.size && ids.size == dates.size && ids.size <= ArchiveSource.PAGE_SIZE * ArchiveSource.MAX_PAGES) {
            ids.indices.filter { ArchiveSource.validIdentifier(ids[it]) }.forEach {
                entries.add(ArchiveEntry(ids[it], titles[it], dates[it].ifBlank { null }))
            }
        }
        page = state.getInt("page").coerceIn(0, ArchiveSource.MAX_PAGES)
        hasMore = state.getBoolean("hasMore", true)
        selectedId = state.getString("selected")
        savedGrid = BundleCompat.getParcelable(state, "grid", Parcelable::class.java)
        savedWidth = state.getInt("width")
        focusTarget = state.getString("focus") ?: "grid"
        retryAt = state.getLong("retryAt")
        lastFailure = ArchiveErrorKind.values().firstOrNull { it.name == state.getString("failure") }?.let { ArchiveFailure(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("filtersExpanded", filtersExpanded)
        outState.putString("appliedQuery", appliedQuery)
        outState.putInt("appliedYear", appliedYear ?: 0)
        outState.putString("appliedSort", appliedSort.name)
        outState.putString("yearDraft", binding.archiveYear.text.toString())
        outState.putInt("yearSelectionStart", binding.archiveYear.selectionStart)
        outState.putInt("yearSelectionEnd", binding.archiveYear.selectionEnd)
        outState.putString("sortDraft", ArchiveSort.values().getOrElse(binding.archiveSort.selectedItemPosition) { ArchiveSort.POPULAR }.name)
        outState.putString("queryDraft", binding.archiveSearch.text.toString())
        outState.putInt("querySelectionStart", binding.archiveSearch.selectionStart)
        outState.putInt("querySelectionEnd", binding.archiveSearch.selectionEnd)
        outState.putStringArrayList("ids", ArrayList(entries.map { it.identifier }))
        outState.putStringArrayList("titles", ArrayList(entries.map { it.title }))
        outState.putStringArrayList("dates", ArrayList(entries.map { it.date.orEmpty() }))
        outState.putInt("page", page)
        outState.putBoolean("hasMore", hasMore)
        outState.putLong("retryAt", retryAt)
        outState.putString("failure", lastFailure?.kind?.name)
        outState.putString("selected", selectedId)
        outState.putParcelable("grid", grid.onSaveInstanceState())
        outState.putInt("width", resources.configuration.screenWidthDp)
        outState.putString("focus", focusedControl() ?: "grid")
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        requestGeneration++
        request?.cancel()
        super.onDestroy()
    }

    companion object {
        fun intent(context: Context) = Intent(context, ArchiveCatalogActivity::class.java)
    }
}
