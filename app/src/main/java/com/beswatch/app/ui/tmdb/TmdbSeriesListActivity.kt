package com.beswatch.app.ui.tmdb

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import com.beswatch.app.data.tmdb.TmdbTvRepository
import com.beswatch.app.databinding.ActivityTmdbListBinding
import com.beswatch.app.ui.M3uCatalogAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * TMDb TV catalogue. It intentionally uses a separate activity from the source catalogue so
 * `CatalogSection.SERIES` and the Kaynaklar source path remain unchanged.
 */
open class TmdbSeriesListActivity : AppCompatActivity() {
    enum class Mode(val key: String, val title: Int) {
        POPULAR("popular", R.string.tmdb_series_popular),
        TRENDING("trending", R.string.tmdb_series_trending),
        DISCOVER("discover", R.string.tmdb_series_discover),
    }

    private lateinit var binding: ActivityTmdbListBinding
    private val repository by lazy { createRepository() }
    private val imageLoader by lazy { ArchiveThumbnailLoader() }
    private var items: List<TmdbCatalogSeries> = emptyList()
    private var page = 0
    private var hasMore = false
    private var loading = false
    private var request: Job? = null
    private var generation = 0
    private var mode = Mode.POPULAR

    protected open fun createRepository(): TmdbTvRepository = TmdbTvRepository()
    protected fun currentMode(): Mode = mode
    protected open suspend fun loadPage(page: Int): TmdbSeriesPage = when (mode) {
        Mode.POPULAR -> repository.popular(page)
        Mode.TRENDING -> repository.trending(page)
        Mode.DISCOVER -> repository.discover(page)
    }
    protected open suspend fun loadThumbnail(url: String): Bitmap? =
        if (url.startsWith("https://image.tmdb.org/t/p/")) {
            imageLoader.loadUrl(url, sameOriginOnly = true)
        } else {
            null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTmdbListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        mode = Mode.entries.firstOrNull { it.key == intent.getStringExtra(EXTRA_MODE) } ?: Mode.POPULAR
        binding.tmdbListTitle.setText(R.string.tmdb_series_title)
        binding.tmdbListModesScroll.isVisible = true
        binding.tmdbListModes.isVisible = true
        binding.tmdbListGrid.layoutManager = GridLayoutManager(
            this,
            if (resources.configuration.screenWidthDp >= 600) 6 else resources.getInteger(R.integer.catalog_columns),
        )
        binding.tmdbListBack.setOnClickListener { finish() }
        binding.tmdbListRetry.setOnClickListener { load(1) }
        binding.tmdbListMore.setOnClickListener { if (!loading && hasMore) load(page + 1, append = true) }
        binding.tmdbListPopular.setOnClickListener { selectMode(Mode.POPULAR) }
        binding.tmdbListTrending.setOnClickListener { selectMode(Mode.TRENDING) }
        binding.tmdbListDiscover.setOnClickListener { selectMode(Mode.DISCOVER) }
        updateModeButtons()
        binding.tmdbListBack.requestFocus()
        load(1)
    }

    private fun selectMode(next: Mode) {
        if (next == mode) return
        mode = next
        updateModeButtons()
        load(1)
    }

    private fun updateModeButtons() {
        binding.tmdbListPopular.isSelected = mode == Mode.POPULAR
        binding.tmdbListTrending.isSelected = mode == Mode.TRENDING
        binding.tmdbListDiscover.isSelected = mode == Mode.DISCOVER
    }

    private fun load(page: Int, append: Boolean = false) {
        request?.cancel()
        val current = ++generation
        this.page = if (append) this.page else page
        loading = true
        binding.tmdbListProgress.isVisible = true
        binding.tmdbListRetry.isVisible = false
        binding.tmdbListMore.isVisible = false
        binding.tmdbListStatus.isVisible = true
        binding.tmdbListStatus.setText(
            if (append) R.string.tmdb_series_search_loading_more else R.string.tmdb_series_loading
        )
        if (!append) {
            items = emptyList()
            binding.tmdbListGrid.adapter = null
        }
        request = lifecycleScope.launch {
            try {
                val result = loadPage(page)
                if (current != generation) return@launch
                items = if (append) (items + result.items).distinctBy { it.id } else result.items
                this@TmdbSeriesListActivity.page = result.page
                hasMore = result.hasMore
                render()
                binding.tmdbListStatus.isVisible = items.isEmpty()
                if (items.isEmpty()) binding.tmdbListStatus.setText(R.string.tmdb_series_empty)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == generation) showError(failure)
            } catch (_: Exception) {
                if (current == generation) showError(TmdbCatalogException.InvalidResponse)
            } finally {
                if (current == generation) {
                    loading = false
                    binding.tmdbListProgress.isVisible = false
                    binding.tmdbListMore.isVisible = hasMore && items.isNotEmpty()
                    binding.tmdbListGrid.isVisible = items.isNotEmpty()
                }
            }
        }
    }

    private fun render() {
        binding.tmdbListGrid.adapter = M3uCatalogAdapter(
            items.map { M3uCatalogItem(it.name, "", it.posterUrl) },
            lifecycleScope,
            { url -> loadThumbnail(url) },
            { _ -> },
            { index ->
                items.getOrNull(index)?.let {
                    startActivity(TmdbSeriesDetailsActivity.intent(this, it.id))
                }
            },
            posterGrid = true,
        )
        (binding.tmdbListGrid.adapter as? M3uCatalogAdapter)?.setImagesEnabled(true)
    }

    private fun showError(failure: TmdbCatalogException) {
        binding.tmdbListProgress.isVisible = false
        binding.tmdbListStatus.text = when (failure) {
            TmdbCatalogException.NotConfigured -> getString(R.string.tmdb_details_not_configured)
            TmdbCatalogException.Network -> getString(R.string.tmdb_details_network_error)
            TmdbCatalogException.Timeout -> getString(R.string.tmdb_details_timeout)
            TmdbCatalogException.Authentication -> getString(R.string.tmdb_details_auth_error)
            TmdbCatalogException.NotFound -> getString(R.string.tmdb_series_empty)
            is TmdbCatalogException.RateLimited -> getString(R.string.tmdb_details_rate_limited)
            is TmdbCatalogException.Http -> getString(R.string.tmdb_details_http_error)
            TmdbCatalogException.InvalidResponse -> getString(R.string.tmdb_details_invalid_response)
            TmdbCatalogException.InvalidRequest -> getString(R.string.tmdb_details_invalid_request)
        }
        binding.tmdbListStatus.isVisible = true
        binding.tmdbListRetry.isVisible = true
        binding.tmdbListMore.isVisible = false
        binding.tmdbListGrid.isVisible = false
    }

    override fun onDestroy() {
        request?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_MODE = "tmdb.series.mode"

        fun intent(context: Context, mode: Mode = Mode.POPULAR): Intent =
            Intent(context, TmdbSeriesListActivity::class.java).putExtra(EXTRA_MODE, mode.key)
    }
}
