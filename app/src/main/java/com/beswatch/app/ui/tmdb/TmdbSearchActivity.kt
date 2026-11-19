package com.beswatch.app.ui.tmdb

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.Parcelable
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.catalog.ContentKind
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogRepository
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import com.beswatch.app.data.tmdb.TmdbTvRepository
import com.beswatch.app.databinding.ActivityTmdbSearchBinding
import com.beswatch.app.ui.M3uCatalogAdapter
import com.beswatch.app.ui.catalog.TmdbBrowseItem
import com.beswatch.app.ui.catalog.applyTmdbBrowseFilterStyle
import com.beswatch.app.ui.catalog.setTmdbPosterOffsets
import com.beswatch.app.ui.catalog.tmdbPosterColumns
import com.beswatch.app.ui.catalog.tmdbPosterGapDp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** TMDb's movie and series searches retain separate paging in one typed results grid. */
open class TmdbSearchActivity : AppCompatActivity() {
    private enum class Scope { ALL, MOVIES, SERIES }

    private class SearchResults(val kind: ContentKind) {
        var rows = emptyList<TmdbBrowseItem>()
        var page = 0
        var hasMore = false
        var loading = false
        var error: String? = null
        var failedPage = 1
        var request: Job? = null
        var generation = 0

        fun reset() {
            generation++
            request?.cancel()
            request = null
            rows = emptyList()
            page = 0
            hasMore = false
            loading = false
            error = null
            failedPage = 1
        }
    }

    private data class SearchPage(val rows: List<TmdbBrowseItem>, val page: Int, val hasMore: Boolean)

    private lateinit var binding: ActivityTmdbSearchBinding
    private lateinit var layout: GridLayoutManager
    private lateinit var cards: M3uCatalogAdapter
    private val repository by lazy { createRepository() }
    private val tvRepository by lazy { createTvRepository() }
    private val imageLoader by lazy { ArchiveThumbnailLoader() }
    private val movies = SearchResults(ContentKind.MOVIE)
    private val series = SearchResults(ContentKind.SERIES)
    private var displayed = emptyList<TmdbBrowseItem>()
    private var debounce: Job? = null
    private var activeQuery = ""
    private var scope = Scope.ALL
    private var savedLayout: Parcelable? = null
    private var detailKey: String? = null
    private val resizeResults = Runnable { updateColumns() }

    private val television: Boolean get() =
        (resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

    protected open val debounceMillis: Long get() = 350L
    protected open fun createRepository(): TmdbCatalogRepository = TmdbCatalogRepository()
    protected open fun createTvRepository(): TmdbTvRepository = TmdbTvRepository()
    protected open suspend fun search(query: String, page: Int): TmdbCatalogPage = repository.search(query, page)
    protected open suspend fun searchSeries(query: String, page: Int): TmdbSeriesPage = tvRepository.search(query, page)
    protected open suspend fun loadThumbnail(url: String): Bitmap? =
        if (url.startsWith("https://image.tmdb.org/t/p/")) imageLoader.loadUrl(url, sameOriginOnly = true) else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTmdbSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configureResultsGrid()

        scope = savedInstanceState?.getString(KEY_SCOPE)?.let { value ->
            Scope.entries.firstOrNull { it.name == value }
        } ?: Scope.ALL
        savedLayout = savedInstanceState?.let { BundleCompat.getParcelable(it, KEY_LAYOUT, Parcelable::class.java) }
        val query = binding.tmdbSearchQuery
        val restoredQuery = savedInstanceState?.getString(KEY_QUERY).orEmpty()
        query.setText(restoredQuery)
        query.setSelection(restoredQuery.length)
        query.doAfterTextChanged { schedule(it?.toString().orEmpty()) }
        query.setOnEditorActionListener { _, action, _ ->
            if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            hideKeyboard()
            if (debounce != null) {
                debounce?.cancel()
                debounce = null
                loadMissingResults()
            }
            true
        }

        binding.tmdbSearchBack.setOnClickListener { finish() }
        binding.tmdbSearchClear.setOnClickListener {
            query.requestFocus()
            query.setText("")
        }
        val filters = listOf(binding.tmdbSearchScopeAll, binding.tmdbSearchScopeMovies, binding.tmdbSearchScopeSeries)
        filters.zip(Scope.entries).forEach { (button, next) ->
            button.applyTmdbBrowseFilterStyle()
            button.setOnClickListener { selectScope(next) }
        }
        binding.tmdbSearchRetry.setOnClickListener { loadPage(movies, movies.failedPage) }
        binding.tmdbSearchSeriesRetry.setOnClickListener { loadPage(series, series.failedPage) }
        binding.tmdbSearchMore.setOnClickListener { if (movies.hasMore) loadPage(movies, movies.page + 1) }
        binding.tmdbSearchSeriesMore.setOnClickListener { if (series.hasMore) loadPage(series, series.page + 1) }

        schedule(restoredQuery, restoring = true)
        renderResults()
        query.requestFocus()
    }

    private fun configureResultsGrid() {
        val results = binding.tmdbSearchResults
        layout = GridLayoutManager(this, 1)
        results.layoutManager = layout
        cards = M3uCatalogAdapter(
            emptyList(), lifecycleScope, { url -> loadThumbnail(url) },
            { _ -> }, ::openDetails, posterGrid = true, compactPosterCaption = true,
        )
        results.adapter = cards
        cards.setImagesEnabled(true)
        results.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                val density = resources.displayMetrics.density
                setTmdbPosterOffsets(outRect, view, layout.spanCount,
                    (tmdbPosterGapDp(television) * density).toInt(), (16 * density).toInt(),
                    parent.layoutDirection == View.LAYOUT_DIRECTION_RTL)
            }
        })
        results.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) {
                results.removeCallbacks(resizeResults)
                results.post(resizeResults)
            }
        }
    }

    private fun updateColumns() {
        val results = binding.tmdbSearchResults
        if (results.width <= 0) return
        val width = results.width - results.paddingStart - results.paddingEnd
        val spans = tmdbPosterColumns(width, resources.displayMetrics.density, television)
        if (spans == layout.spanCount) return
        val focused = results.findFocus()?.let(results::findContainingItemView)
        val anchor = focused ?: layout.findViewByPosition(layout.findFirstVisibleItemPosition())
        val position = anchor?.let(results::getChildAdapterPosition) ?: RecyclerView.NO_POSITION
        val offset = anchor?.let { layout.getDecoratedTop(it) - results.paddingTop } ?: 0
        layout.spanCount = spans
        results.invalidateItemDecorations()
        if (position != RecyclerView.NO_POSITION) layout.scrollToPositionWithOffset(position, offset)
    }

    private fun schedule(raw: String, restoring: Boolean = false) {
        binding.tmdbSearchClear.isVisible = raw.isNotEmpty()
        val query = raw.trim()
        if (query == activeQuery) return
        activeQuery = query
        debounce?.cancel()
        debounce = null
        movies.reset()
        series.reset()
        if (!restoring) savedLayout = null
        if (query.length >= MIN_QUERY) {
            debounce = lifecycleScope.launch(start = CoroutineStart.LAZY) {
                if (!restoring) delay(debounceMillis)
                debounce = null
                loadMissingResults()
            }
            debounce?.start()
        }
        renderResults()
    }

    private fun selectScope(next: Scope) {
        if (scope == next) return
        scope = next
        hideKeyboard()
        if (debounce == null) loadMissingResults()
        else renderResults()
    }

    private fun loadMissingResults() {
        if (activeQuery.length >= MIN_QUERY) {
            if (scope != Scope.SERIES && movies.page == 0 && movies.error == null) loadPage(movies, 1)
            if (scope != Scope.MOVIES && series.page == 0 && series.error == null) loadPage(series, 1)
        }
        renderResults()
    }

    private fun loadPage(results: SearchResults, requestedPage: Int) {
        val query = activeQuery
        if (query.length < MIN_QUERY || results.loading) return
        val generation = ++results.generation
        results.loading = true
        results.error = null
        renderResults()
        results.request = lifecycleScope.launch {
            try {
                val found = if (results.kind == ContentKind.MOVIE) {
                    val page = search(query, requestedPage)
                    SearchPage(page.items.map { TmdbBrowseItem(it.id, ContentKind.MOVIE, it.title, it.posterUrl) },
                        page.page, page.hasMore)
                } else {
                    val page = searchSeries(query, requestedPage)
                    SearchPage(page.items.map { TmdbBrowseItem(it.id, ContentKind.SERIES, it.name, it.posterUrl) },
                        page.page, page.hasMore)
                }
                if (generation != results.generation) return@launch
                results.rows = if (requestedPage == 1) found.rows else (results.rows + found.rows).distinctBy { it.key }
                results.page = found.page
                results.hasMore = found.hasMore
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (generation == results.generation) {
                    results.failedPage = requestedPage
                    results.error = if (failure is TmdbCatalogException) searchError(failure)
                        else getString(R.string.tmdb_search_error)
                }
            } finally {
                if (generation == results.generation) {
                    results.loading = false
                    renderResults()
                }
            }
        }
    }

    private fun renderResults() {
        val showMovies = scope != Scope.SERIES
        val showSeries = scope != Scope.MOVIES
        binding.tmdbSearchScopeAll.isSelected = scope == Scope.ALL
        binding.tmdbSearchScopeMovies.isSelected = scope == Scope.MOVIES
        binding.tmdbSearchScopeSeries.isSelected = scope == Scope.SERIES
        val busy = debounce != null || (showMovies && movies.loading) || (showSeries && series.loading)
        val movieError = movies.error.takeIf { showMovies }
        val seriesError = series.error.takeIf { showSeries }
        val next = when (scope) {
            Scope.MOVIES -> movies.rows
            Scope.SERIES -> series.rows
            Scope.ALL -> buildList {
                repeat(maxOf(movies.rows.size, series.rows.size)) { index ->
                    movies.rows.getOrNull(index)?.let(::add)
                    series.rows.getOrNull(index)?.let(::add)
                }
            }
        }
        // Hold the scroll/selection when the other type completes or a page changes the merged indices.
        if (next != displayed) submitResults(next)
        binding.tmdbSearchResults.isVisible = next.isNotEmpty()
        binding.tmdbSearchPrompt.isVisible = activeQuery.isEmpty()
        binding.tmdbSearchProgress.isVisible = busy
        binding.tmdbSearchStatus.text = movieError ?: when {
            activeQuery.length in 1 until MIN_QUERY -> getString(R.string.tmdb_search_minimum)
            activeQuery.length >= MIN_QUERY && next.isEmpty() && !busy && seriesError == null ->
                getString(R.string.tmdb_search_no_results)
            else -> ""
        }
        binding.tmdbSearchStatus.isVisible = binding.tmdbSearchStatus.text.isNotEmpty()
        binding.tmdbSearchSeriesStatus.text = seriesError.orEmpty()
        binding.tmdbSearchSeriesStatus.isVisible = seriesError != null
        binding.tmdbSearchRetry.isVisible = movieError != null
        binding.tmdbSearchSeriesRetry.isVisible = seriesError != null
        binding.tmdbSearchMore.isVisible = showMovies && movies.hasMore && !movies.loading && movieError == null
        binding.tmdbSearchSeriesMore.isVisible = showSeries && series.hasMore && !series.loading && seriesError == null
        binding.tmdbSearchMore.setText(if (scope == Scope.ALL) R.string.tmdb_search_more_movies else R.string.tmdb_search_more)
        binding.tmdbSearchSeriesMore.setText(if (scope == Scope.ALL) R.string.tmdb_search_more_series else R.string.tmdb_search_more)
        if (!busy && next.isNotEmpty()) {
            savedLayout?.let(layout::onRestoreInstanceState)
            savedLayout = null
        }
    }

    private fun submitResults(next: List<TmdbBrowseItem>) {
        val results = binding.tmdbSearchResults
        val focused = results.findFocus()?.let(results::findContainingItemView)
        val anchor = focused ?: layout.findViewByPosition(layout.findFirstVisibleItemPosition())
        val oldIndex = anchor?.let(results::getChildAdapterPosition) ?: RecyclerView.NO_POSITION
        val oldKey = displayed.getOrNull(oldIndex)?.key
        val offset = anchor?.let { layout.getDecoratedTop(it) - results.paddingTop } ?: 0
        displayed = next
        cards.submit(next.map { M3uCatalogItem(it.title, "", it.posterUrl) })
        val index = next.indexOfFirst { it.key == oldKey }
        if (index >= 0) {
            layout.scrollToPositionWithOffset(index, offset)
            if (focused != null) results.doOnNextLayout {
                if (displayed === next && results.hasFocus()) layout.findViewByPosition(index)?.requestFocus()
            }
        } else if (next.isNotEmpty()) {
            layout.scrollToPosition(0)
        }
    }

    private fun openDetails(index: Int) {
        if (detailKey != null || binding.tmdbSearchResults.hasPendingAdapterUpdates()) return
        val item = displayed.getOrNull(index) ?: return
        hideKeyboard()
        detailKey = item.key
        val details = if (item.kind == ContentKind.MOVIE) TmdbMovieDetailsActivity.intent(this, item.id)
            else TmdbSeriesDetailsActivity.intent(this, item.id)
        startActivity(details)
    }

    override fun onResume() {
        super.onResume()
        val key = detailKey ?: return
        detailKey = null
        val results = binding.tmdbSearchResults
        if (results.isInTouchMode) return
        val position = displayed.indexOfFirst { it.key == key }
        if (position < 0) return
        val view = layout.findViewByPosition(position)
        if (view != null) view.requestFocus()
        else {
            layout.scrollToPosition(position)
            results.doOnNextLayout { layout.findViewByPosition(position)?.requestFocus() }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (television && event.action == KeyEvent.ACTION_DOWN &&
            ViewCompat.getRootWindowInsets(binding.root)?.isVisible(WindowInsetsCompat.Type.ime()) != true
        ) {
            val query = binding.tmdbSearchQuery
            val clear = binding.tmdbSearchClear
            val selected = when (scope) {
                Scope.ALL -> binding.tmdbSearchScopeAll
                Scope.MOVIES -> binding.tmdbSearchScopeMovies
                Scope.SERIES -> binding.tmdbSearchScopeSeries
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && query.hasFocus() && clear.isShown &&
                query.selectionStart == query.length() && query.selectionEnd == query.length() && clear.requestFocus()
            ) return true
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if ((query.hasFocus() || clear.hasFocus()) && selected.requestFocus()) return true
                if (binding.tmdbSearchScopes.hasFocus()) {
                    val position = layout.findFirstCompletelyVisibleItemPosition().takeIf { it >= 0 }
                        ?: layout.findFirstVisibleItemPosition()
                    val target = layout.findViewByPosition(position)
                        ?: listOf(binding.tmdbSearchRetry, binding.tmdbSearchSeriesRetry).firstOrNull { it.isShown }
                    if (target?.requestFocus() == true) return true
                }
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP && binding.tmdbSearchResults.hasFocus()) {
                val list = binding.tmdbSearchResults
                val position = list.findFocus()?.let(list::findContainingItemView)?.let(list::getChildAdapterPosition)
                    ?: RecyclerView.NO_POSITION
                if (position in 0 until layout.spanCount && selected.requestFocus()) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(binding.tmdbSearchQuery.windowToken, 0)
    }

    private fun searchError(failure: TmdbCatalogException): String = getString(when (failure) {
        TmdbCatalogException.Network -> R.string.tmdb_details_network_error
        TmdbCatalogException.Timeout -> R.string.tmdb_details_timeout
        TmdbCatalogException.NotFound -> R.string.tmdb_search_no_results
        else -> R.string.tmdb_search_error
    })

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_QUERY, binding.tmdbSearchQuery.text.toString())
        outState.putString(KEY_SCOPE, scope.name)
        outState.putParcelable(KEY_LAYOUT, layout.onSaveInstanceState())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        debounce?.cancel()
        movies.reset()
        series.reset()
        binding.tmdbSearchResults.removeCallbacks(resizeResults)
        super.onDestroy()
    }

    companion object {
        const val MIN_QUERY = 2
        private const val KEY_QUERY = "tmdb.search.query"
        private const val KEY_SCOPE = "tmdb.search.scope"
        private const val KEY_LAYOUT = "tmdb.search.layout"

        fun intent(context: Context): Intent = Intent(context, TmdbSearchActivity::class.java)
    }
}
