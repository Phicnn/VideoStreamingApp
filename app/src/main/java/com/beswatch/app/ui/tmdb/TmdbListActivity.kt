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
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogRepository
import com.beswatch.app.databinding.ActivityTmdbListBinding
import com.beswatch.app.ui.M3uCatalogAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Shared paginated list for the Popular and Trending "show all" actions. */
open class TmdbListActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTmdbListBinding
    private val repository by lazy { createRepository() }
    private val imageLoader by lazy { ArchiveThumbnailLoader() }
    private var items: List<TmdbCatalogMovie> = emptyList()
    private var page = 0
    private var hasMore = false
    private var loading = false
    private var error: TmdbCatalogException? = null
    private var request: Job? = null
    private var generation = 0

    private val mode: String get() = intent.getStringExtra(EXTRA_MODE) ?: MODE_POPULAR

    protected open fun createRepository(): TmdbCatalogRepository = TmdbCatalogRepository()
    protected open suspend fun loadPage(page: Int): TmdbCatalogPage =
        if (mode == MODE_TRENDING) repository.trending(page) else repository.popular(page)
    protected open suspend fun loadThumbnail(url: String): Bitmap? =
        if (url.startsWith("https://image.tmdb.org/t/p/")) imageLoader.loadUrl(url, sameOriginOnly = true) else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTmdbListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.tmdbListTitle.setText(
            if (mode == MODE_TRENDING) R.string.catalog_nav_discover else R.string.tmdb_popular_title
        )
        binding.tmdbListGrid.layoutManager = GridLayoutManager(
            this,
            if (resources.configuration.screenWidthDp >= 600) 6 else resources.getInteger(R.integer.catalog_columns),
        )
        binding.tmdbListBack.setOnClickListener { finish() }
        binding.tmdbListRetry.setOnClickListener { load(1) }
        binding.tmdbListMore.setOnClickListener {
            if (!loading && hasMore) load(page + 1, append = true)
        }
        binding.tmdbListBack.requestFocus()
        load(1)
    }

    private fun load(page: Int, append: Boolean = false) {
        request?.cancel()
        val current = ++generation
        this.page = if (append) this.page else page
        loading = true
        error = null
        binding.tmdbListProgress.isVisible = true
        binding.tmdbListRetry.isVisible = false
        binding.tmdbListMore.isVisible = false
        binding.tmdbListStatus.isVisible = true
        binding.tmdbListStatus.setText(if (append) R.string.tmdb_search_loading_more else R.string.tmdb_search_loading)
        if (!append) {
            items = emptyList()
            binding.tmdbListGrid.adapter = null
        }
        request = lifecycleScope.launch {
            try {
                val result = loadPage(page)
                if (current != generation) return@launch
                items = if (append) (items + result.items).distinctBy { it.id } else result.items
                this@TmdbListActivity.page = result.page
                hasMore = result.hasMore
                render()
                binding.tmdbListStatus.isVisible = items.isEmpty()
                if (items.isEmpty()) binding.tmdbListStatus.setText(R.string.tmdb_search_empty)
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
            items.map { M3uCatalogItem(it.title, "", it.posterUrl) },
            lifecycleScope,
            { url -> loadThumbnail(url) },
            { _ -> },
            { index -> items.getOrNull(index)?.let { startActivity(TmdbMovieDetailsActivity.intent(this, it.id)) } },
            posterGrid = true,
        )
        (binding.tmdbListGrid.adapter as? M3uCatalogAdapter)?.setImagesEnabled(true)
    }

    private fun showError(failure: TmdbCatalogException) {
        error = failure
        binding.tmdbListStatus.text = searchError(failure)
        binding.tmdbListStatus.isVisible = true
        binding.tmdbListRetry.isVisible = true
        binding.tmdbListMore.isVisible = false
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

    override fun onDestroy() {
        request?.cancel()
        super.onDestroy()
    }

    companion object {
        const val MODE_POPULAR = "popular"
        const val MODE_TRENDING = "trending"
        private const val EXTRA_MODE = "tmdb.list.mode"

        fun intent(context: Context, mode: String): Intent =
            Intent(context, TmdbListActivity::class.java).putExtra(EXTRA_MODE, mode)
    }
}
