package com.beswatch.app.ui.tmdb

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Parcelable
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogRepository
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import com.beswatch.app.data.tmdb.TmdbTvRepository
import com.beswatch.app.databinding.ActivityTmdbSearchBinding
import com.beswatch.app.ui.M3uCatalogAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * TMDb search with independent movie and series paging. The default scope is Movies so existing
 * film-search behaviour and tests remain intact. The source catalogue search is separate.
 */
open class TmdbSearchActivity : AppCompatActivity() {
    private enum class Scope { MOVIES, SERIES, ALL;
        val includesMovies: Boolean get() = this != SERIES
        val includesSeries: Boolean get() = this != MOVIES
    }

    private lateinit var binding: ActivityTmdbSearchBinding
    private val repository by lazy { createRepository() }
    private val tvRepository by lazy { createTvRepository() }
    private val imageLoader by lazy { ArchiveThumbnailLoader() }
    private lateinit var cards: M3uCatalogAdapter
    private lateinit var seriesCards: M3uCatalogAdapter
    private var rows: List<TmdbCatalogMovie> = emptyList()
    private var seriesRows: List<TmdbCatalogSeries> = emptyList()
    private var debounce: Job? = null
    private var request: Job? = null
    private var seriesRequest: Job? = null
    private var generation = 0
    private var seriesGeneration = 0
    private var activeQuery = ""
    private var page = 0
    private var seriesPage = 0
    private var hasMore = false
    private var seriesHasMore = false
    private var loading = false
    private var seriesLoading = false
    private var savedLayout: Parcelable? = null
    private var savedSeriesLayout: Parcelable? = null
    private var suppressTextChanges = false
    private var scope = Scope.MOVIES

    protected open val debounceMillis: Long get() = 350L
    protected open fun createRepository(): TmdbCatalogRepository = TmdbCatalogRepository()
    protected open fun createTvRepository(): TmdbTvRepository = TmdbTvRepository()
    protected open suspend fun search(query: String, page: Int): TmdbCatalogPage =
        repository.search(query, page)
    protected open suspend fun searchSeries(query: String, page: Int): TmdbSeriesPage =
        tvRepository.search(query, page)
    protected open suspend fun loadThumbnail(url: String): Bitmap? =
        if (url.startsWith("https://image.tmdb.org/t/p/")) imageLoader.loadUrl(url, sameOriginOnly = true) else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTmdbSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val columns = if (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_TYPE_MASK ==
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
        ) 6 else resources.getInteger(R.integer.catalog_columns)
        binding.tmdbSearchResults.layoutManager = GridLayoutManager(this, columns)
        binding.tmdbSearchSeriesResults.layoutManager = GridLayoutManager(this, columns)
        cards = M3uCatalogAdapter(
            emptyList(), lifecycleScope, { url -> loadThumbnail(url) },
            { _ -> },
            { index ->
                if (!binding.tmdbSearchResults.hasPendingAdapterUpdates()) {
                    rows.getOrNull(index)?.let { startActivity(TmdbMovieDetailsActivity.intent(this, it.id)) }
                }
            },
            posterGrid = true,
        )
        seriesCards = M3uCatalogAdapter(
            emptyList(), lifecycleScope, { url -> loadThumbnail(url) },
            { _ -> },
            { index ->
                if (!binding.tmdbSearchSeriesResults.hasPendingAdapterUpdates()) {
                    seriesRows.getOrNull(index)?.let { startActivity(TmdbSeriesDetailsActivity.intent(this, it.id)) }
                }
            },
            posterGrid = true,
        )
        binding.tmdbSearchResults.adapter = cards
        binding.tmdbSearchSeriesResults.adapter = seriesCards
        cards.setImagesEnabled(true)
        seriesCards.setImagesEnabled(true)

        scope = savedInstanceState?.getString(KEY_SCOPE)?.let { value ->
            Scope.entries.firstOrNull { it.name == value }
        } ?: Scope.MOVIES
        binding.tmdbSearchBack.setOnClickListener { finish() }
        binding.tmdbSearchClear.setOnClickListener {
            binding.tmdbSearchQuery.setText("")
            binding.tmdbSearchQuery.requestFocus()
        }
        binding.tmdbSearchScopeMovies.setOnClickListener { selectScope(Scope.MOVIES) }
        binding.tmdbSearchScopeSeries.setOnClickListener { selectScope(Scope.SERIES) }
        binding.tmdbSearchScopeAll.setOnClickListener { selectScope(Scope.ALL) }
        binding.tmdbSearchRetry.setOnClickListener { retryCurrent() }
        binding.tmdbSearchSeriesRetry.setOnClickListener { retrySeries() }
        binding.tmdbSearchMore.setOnClickListener {
            if (!loading && hasMore) beginSearch(activeQuery, page + 1, append = true)
        }
        binding.tmdbSearchSeriesMore.setOnClickListener {
            if (!seriesLoading && seriesHasMore) beginSeriesSearch(activeQuery, seriesPage + 1, append = true)
        }
        binding.tmdbSearchQuery.doAfterTextChanged { editable ->
            if (!suppressTextChanges) schedule(editable?.toString().orEmpty().trim())
        }
        val restoredQuery = savedInstanceState?.getString(KEY_QUERY).orEmpty()
        savedLayout = savedInstanceState?.let { BundleCompat.getParcelable(it, KEY_LAYOUT, Parcelable::class.java) }
        savedSeriesLayout = savedInstanceState?.let {
            BundleCompat.getParcelable(it, KEY_SERIES_LAYOUT, Parcelable::class.java)
        }
        updateScope()
        if (restoredQuery.isNotBlank()) {
            suppressTextChanges = true
            binding.tmdbSearchQuery.setText(restoredQuery)
            binding.tmdbSearchQuery.setSelection(restoredQuery.length)
            suppressTextChanges = false
            activeQuery = restoredQuery.trim()
            if (activeQuery.length >= MIN_QUERY) {
                binding.tmdbSearchQuery.post {
                    if (scope.includesMovies) beginSearch(activeQuery, 1)
                    if (scope.includesSeries) beginSeriesSearch(activeQuery, 1)
                }
            } else {
                showMinimum()
            }
        } else {
            showMinimum()
        }
        binding.tmdbSearchQuery.requestFocus()
    }

    private fun selectScope(next: Scope) {
        if (scope == next) return
        scope = next
        updateScope()
        val query = activeQuery.ifBlank { binding.tmdbSearchQuery.text.toString().trim() }
        if (query.length < MIN_QUERY) {
            showMinimum()
            return
        }
        if (scope.includesMovies && rows.isEmpty() && !loading) beginSearch(query, 1)
        if (scope.includesSeries && seriesRows.isEmpty() && !seriesLoading) beginSeriesSearch(query, 1)
    }

    private fun updateScope() {
        binding.tmdbSearchScopeMovies.isSelected = scope == Scope.MOVIES
        binding.tmdbSearchScopeSeries.isSelected = scope == Scope.SERIES
        binding.tmdbSearchScopeAll.isSelected = scope == Scope.ALL
        binding.tmdbSearchMoviesHeader.isVisible = scope == Scope.ALL
        binding.tmdbSearchSeriesHeader.isVisible = scope == Scope.ALL
        binding.tmdbSearchResults.isVisible = scope.includesMovies && rows.isNotEmpty()
        binding.tmdbSearchSeriesResults.isVisible = scope.includesSeries && seriesRows.isNotEmpty()
        binding.tmdbSearchMore.isVisible = scope.includesMovies && hasMore && rows.isNotEmpty() && !loading
        binding.tmdbSearchSeriesMore.isVisible =
            scope.includesSeries && seriesHasMore && seriesRows.isNotEmpty() && !seriesLoading
        if (!scope.includesMovies) binding.tmdbSearchStatus.isVisible = false
        if (!scope.includesSeries) {
            binding.tmdbSearchSeriesStatus.isVisible = false
            binding.tmdbSearchSeriesRetry.isVisible = false
        }
        binding.tmdbSearchProgress.isVisible = loading || seriesLoading
    }

    private fun schedule(query: String) {
        debounce?.cancel()
        request?.cancel()
        seriesRequest?.cancel()
        loading = false
        seriesLoading = false
        activeQuery = query
        if (query.length < MIN_QUERY) {
            rows = emptyList()
            seriesRows = emptyList()
            page = 0
            seriesPage = 0
            hasMore = false
            seriesHasMore = false
            cards.submit(emptyList())
            seriesCards.submit(emptyList())
            binding.tmdbSearchProgress.isVisible = false
            binding.tmdbSearchRetry.isVisible = false
            binding.tmdbSearchSeriesRetry.isVisible = false
            binding.tmdbSearchMore.isVisible = false
            binding.tmdbSearchSeriesMore.isVisible = false
            showMinimum()
            return
        }
        binding.tmdbSearchStatus.setText(R.string.tmdb_search_loading)
        binding.tmdbSearchSeriesStatus.setText(R.string.tmdb_series_search_loading)
        binding.tmdbSearchProgress.isVisible = true
        debounce = lifecycleScope.launch {
            delay(debounceMillis)
            if (scope.includesMovies) beginSearch(query, 1)
            if (scope.includesSeries) beginSeriesSearch(query, 1)
        }
    }

    private fun showMinimum() {
        if (scope.includesMovies) {
            binding.tmdbSearchStatus.setText(R.string.tmdb_search_minimum)
            binding.tmdbSearchStatus.isVisible = true
        } else {
            binding.tmdbSearchStatus.isVisible = false
        }
        if (scope.includesSeries) {
            binding.tmdbSearchSeriesStatus.setText(R.string.tmdb_search_minimum)
            binding.tmdbSearchSeriesStatus.isVisible = true
        } else {
            binding.tmdbSearchSeriesStatus.isVisible = false
        }
        binding.tmdbSearchProgress.isVisible = false
        binding.tmdbSearchRetry.isVisible = false
        binding.tmdbSearchSeriesRetry.isVisible = false
        binding.tmdbSearchMore.isVisible = false
        binding.tmdbSearchSeriesMore.isVisible = false
    }

    private fun retryCurrent() {
        val query = activeQuery.ifBlank { binding.tmdbSearchQuery.text.toString().trim() }
        if (query.length < MIN_QUERY) return
        if (scope.includesMovies) beginSearch(query, 1)
        if (scope.includesSeries) beginSeriesSearch(query, 1)
    }

    private fun retrySeries() {
        val query = activeQuery.ifBlank { binding.tmdbSearchQuery.text.toString().trim() }
        if (query.length >= MIN_QUERY) beginSeriesSearch(query, 1)
    }

    private fun beginSearch(query: String, requestedPage: Int, append: Boolean = false) {
        val normalized = query.trim()
        if (normalized.length < MIN_QUERY) return
        debounce?.cancel()
        request?.cancel()
        val current = ++generation
        activeQuery = normalized
        loading = true
        binding.tmdbSearchRetry.isVisible = false
        binding.tmdbSearchProgress.isVisible = true
        binding.tmdbSearchStatus.isVisible = true
        binding.tmdbSearchStatus.setText(if (append) R.string.tmdb_search_loading_more else R.string.tmdb_search_loading)
        binding.tmdbSearchMore.isVisible = false
        if (!append) {
            rows = emptyList()
            cards.submit(emptyList())
        }
        updateScope()
        request = lifecycleScope.launch {
            try {
                val result = search(normalized, requestedPage)
                if (current != generation || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                rows = if (append) (rows + result.items).distinctBy { it.id } else result.items
                page = result.page
                hasMore = result.hasMore
                binding.tmdbSearchProgress.isVisible = seriesLoading
                loading = false
                cards.submit(rows.map { M3uCatalogItem(it.title, "", it.posterUrl) })
                if (!append) restoreLayout()
                binding.tmdbSearchMore.isVisible = scope.includesMovies && hasMore && rows.isNotEmpty()
                binding.tmdbSearchStatus.isVisible = scope.includesMovies &&
                    (rows.isEmpty() || hasMore)
                if (rows.isEmpty()) {
                    binding.tmdbSearchStatus.setText(R.string.tmdb_search_empty)
                } else if (hasMore) {
                    binding.tmdbSearchStatus.setText(R.string.tmdb_search_more)
                }
                updateScope()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == generation) showError(searchError(failure))
            } catch (_: Exception) {
                if (current == generation) showError(getString(R.string.tmdb_search_error))
            }
        }
    }

    private fun beginSeriesSearch(query: String, requestedPage: Int, append: Boolean = false) {
        val normalized = query.trim()
        if (normalized.length < MIN_QUERY) return
        debounce?.cancel()
        seriesRequest?.cancel()
        val current = ++seriesGeneration
        activeQuery = normalized
        seriesLoading = true
        binding.tmdbSearchSeriesRetry.isVisible = false
        binding.tmdbSearchProgress.isVisible = true
        binding.tmdbSearchSeriesStatus.isVisible = scope.includesSeries
        binding.tmdbSearchSeriesStatus.setText(
            if (append) R.string.tmdb_series_search_loading_more else R.string.tmdb_series_search_loading
        )
        binding.tmdbSearchSeriesMore.isVisible = false
        if (!append) {
            seriesRows = emptyList()
            seriesCards.submit(emptyList())
        }
        updateScope()
        seriesRequest = lifecycleScope.launch {
            try {
                val result = searchSeries(normalized, requestedPage)
                if (current != seriesGeneration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                seriesRows = if (append) {
                    (seriesRows + result.items).distinctBy { it.id }
                } else {
                    result.items
                }
                seriesPage = result.page
                seriesHasMore = result.hasMore
                seriesLoading = false
                seriesCards.submit(seriesRows.map { M3uCatalogItem(it.name, "", it.posterUrl) })
                if (!append) restoreSeriesLayout()
                binding.tmdbSearchSeriesStatus.isVisible = scope.includesSeries
                binding.tmdbSearchSeriesStatus.setText(
                    when {
                        seriesRows.isEmpty() -> getString(R.string.tmdb_series_search_empty)
                        seriesHasMore -> getString(R.string.tmdb_search_more)
                        else -> ""
                    }
                )
                binding.tmdbSearchSeriesMore.isVisible =
                    scope.includesSeries && seriesHasMore && seriesRows.isNotEmpty()
                updateScope()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == seriesGeneration) showSeriesError(searchError(failure))
            } catch (_: Exception) {
                if (current == seriesGeneration) showSeriesError(getString(R.string.tmdb_series_search_error))
            }
        }
    }

    private fun showError(message: String) {
        loading = false
        binding.tmdbSearchProgress.isVisible = seriesLoading
        binding.tmdbSearchStatus.text = message
        binding.tmdbSearchStatus.isVisible = scope.includesMovies
        binding.tmdbSearchRetry.isVisible = scope.includesMovies
        binding.tmdbSearchMore.isVisible = false
        updateScope()
    }

    private fun showSeriesError(message: String) {
        seriesLoading = false
        binding.tmdbSearchProgress.isVisible = loading
        binding.tmdbSearchSeriesStatus.text = message
        binding.tmdbSearchSeriesStatus.isVisible = scope.includesSeries
        binding.tmdbSearchSeriesRetry.isVisible = scope.includesSeries
        binding.tmdbSearchSeriesMore.isVisible = false
        updateScope()
    }

    private fun restoreLayout() {
        val state = savedLayout ?: return
        binding.tmdbSearchResults.layoutManager?.onRestoreInstanceState(state)
        savedLayout = null
    }

    private fun restoreSeriesLayout() {
        val state = savedSeriesLayout ?: return
        binding.tmdbSearchSeriesResults.layoutManager?.onRestoreInstanceState(state)
        savedSeriesLayout = null
    }

    private fun searchError(failure: TmdbCatalogException): String = when (failure) {
        TmdbCatalogException.NotConfigured -> getString(R.string.tmdb_details_not_configured)
        TmdbCatalogException.Network -> getString(R.string.tmdb_details_network_error)
        TmdbCatalogException.Timeout -> getString(R.string.tmdb_details_timeout)
        TmdbCatalogException.Authentication -> getString(R.string.tmdb_details_auth_error)
        TmdbCatalogException.NotFound -> getString(R.string.tmdb_search_empty)
        is TmdbCatalogException.RateLimited -> getString(R.string.tmdb_details_rate_limited)
        is TmdbCatalogException.Http -> getString(R.string.tmdb_details_http_error)
        TmdbCatalogException.InvalidResponse -> getString(R.string.tmdb_details_invalid_response)
        TmdbCatalogException.InvalidRequest -> getString(R.string.tmdb_details_invalid_request)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_QUERY, binding.tmdbSearchQuery.text.toString())
        outState.putString(KEY_SCOPE, scope.name)
        outState.putParcelable(KEY_LAYOUT, binding.tmdbSearchResults.layoutManager?.onSaveInstanceState())
        outState.putParcelable(KEY_SERIES_LAYOUT, binding.tmdbSearchSeriesResults.layoutManager?.onSaveInstanceState())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        debounce?.cancel()
        request?.cancel()
        seriesRequest?.cancel()
        super.onDestroy()
    }

    companion object {
        const val MIN_QUERY = 2
        private const val KEY_QUERY = "tmdb.search.query"
        private const val KEY_SCOPE = "tmdb.search.scope"
        private const val KEY_LAYOUT = "tmdb.search.layout"
        private const val KEY_SERIES_LAYOUT = "tmdb.search.series.layout"

        fun intent(context: Context): Intent = Intent(context, TmdbSearchActivity::class.java)
    }
}
