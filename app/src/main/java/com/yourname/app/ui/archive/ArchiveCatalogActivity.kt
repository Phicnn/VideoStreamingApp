package com.yourname.app.ui.archive

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Parcelable
import android.os.SystemClock
import android.text.InputFilter
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.view.doOnNextLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.ArchiveRepository
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.databinding.ActivityArchiveCatalogBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ArchiveCatalogActivity : AppCompatActivity() {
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchiveCatalogBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setAccessibilityHeading(binding.archiveTitle, true)
        binding.archiveBack.setOnClickListener { finish() }
        binding.archiveMore.setOnClickListener { loadNextPage() }
        binding.archiveRetry.setOnClickListener { loadNextPage() }
        binding.archiveSearch.filters = arrayOf(InputFilter.LengthFilter(ArchiveRepository.MAX_TITLE_QUERY_LENGTH))
        binding.archiveSearchSubmit.setOnClickListener { submitSearch() }
        binding.archiveSearch.setOnEditorActionListener { _, actionId, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER || event?.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_NULL && enter) {
                if (event == null || event.action == KeyEvent.ACTION_UP && !event.isCanceled) submitSearch()
                true
            } else false
        }
        binding.archiveSearchClear.setOnClickListener {
            binding.archiveSearch.setText("")
            submitSearch()
        }
        restore(savedInstanceState)
        grid = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        binding.archiveGrid.layoutManager = grid
        binding.archiveGrid.isSaveEnabled = false
        adapter = ArchiveCatalogAdapter(entries, { selectedId = it.identifier }) { entry ->
            selectedId = entry.identifier
            startActivity(ArchiveDetailsActivity.intent(this, entry.identifier))
        }
        binding.archiveGrid.adapter = adapter
        if (page == 0 && lastFailure == null) loadNextPage() else showState()
        if (savedInstanceState != null || page > 0 || lastFailure != null) restoreGrid()
    }

    private fun submitSearch() {
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(binding.archiveSearch.windowToken, 0)
        val query = ArchiveRepository.normalizeTitleQuery(binding.archiveSearch.text.toString())
        if (query == appliedQuery) return
        ++requestGeneration
        request?.cancel()
        request = null
        loading = false
        appliedQuery = query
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
        request = lifecycleScope.launch {
            try {
                val result = repository.search(nextPage, query)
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
        binding.archiveQuery.text = if (appliedQuery.isEmpty()) getString(R.string.archive_search_all)
            else getString(R.string.archive_search_query, appliedQuery)
        binding.archiveProgress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.archiveRetry.visibility = if (lastFailure != null) View.VISIBLE else View.GONE
        binding.archiveMore.visibility = if (page > 0 && hasMore && !loading && lastFailure == null) View.VISIBLE else View.GONE
        binding.archiveStatus.text = when {
            loading -> getString(R.string.archive_loading)
            lastFailure != null -> archiveError(lastFailure!!)
            entries.isEmpty() -> getString(R.string.archive_empty)
            page >= ArchiveSource.MAX_PAGES -> resources.getQuantityString(R.plurals.archive_limit, entries.size, entries.size)
            else -> resources.getQuantityString(R.plurals.archive_count, entries.size, entries.size)
        }
        binding.archiveGrid.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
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
            "submit" -> binding.archiveSearchSubmit
            "clear" -> binding.archiveSearchClear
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
        binding.archiveSearchSubmit.hasFocus() -> "submit"
        binding.archiveSearchClear.hasFocus() -> "clear"
        else -> null
    }

    private fun restore(state: Bundle?) {
        if (state == null) return
        appliedQuery = ArchiveRepository.normalizeTitleQuery(state.getString("appliedQuery").orEmpty())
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
        outState.putString("appliedQuery", appliedQuery)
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
