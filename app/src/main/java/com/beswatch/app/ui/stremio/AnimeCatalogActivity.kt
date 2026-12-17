package com.beswatch.app.ui.stremio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.text.InputFilter
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.stremio.StremioAddonStore
import com.beswatch.app.data.stremio.StremioCatalogDefinition
import com.beswatch.app.data.stremio.StremioCatalogItem
import com.beswatch.app.data.stremio.StremioClient
import com.beswatch.app.databinding.ActivityAnimeCatalogBinding
import com.beswatch.app.databinding.ItemArchiveCatalogBinding
import com.beswatch.app.ui.archive.ArchiveCardImages
import kotlinx.coroutines.CoroutineScope

/** Technical provider control remains here, but category browsing in the main shell uses the same
 * controller. The visible poster grid has the original selected-id restoration safeguard.
 */
open class AnimeCatalogActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAnimeCatalogBinding
    private lateinit var grid: GridLayoutManager
    private lateinit var adapter: AnimeCatalogAdapter
    private lateinit var controller: AnimeCatalogController
    private val thumbnailLoader by lazy { ArchiveThumbnailLoader() }
    private var imagesActive = false
    private var configuring = false
    private var displayedCatalogId: String? = null
    private var displayedGenre: String? = null
    private var displayedItemCount = 0
    private var displayedItems: List<StremioCatalogItem> = emptyList()

    protected open fun createClient(): StremioClient = StremioClient()
    protected open fun enabledAnimeBases(): List<String> = StremioAddonStore(this).read()
        .filter { it.enabled && it.hasCatalog && it.hasAnime }.map { it.url }

    /** The same factory used by the main shell can be overridden by existing isolated fixtures. */
    protected open fun newCatalogController(savedInstanceState: Bundle?, compactCategory: Boolean = false) =
        AnimeCatalogController(lifecycleScope, { createClient() }, intent.getStringExtra(EXTRA_BASE),
            ::enabledAnimeBases, savedInstanceState, compactCategory, ::renderControllerState)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAnimeCatalogBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.animeBack.setOnClickListener { finish() }
        binding.animeRetry.setOnClickListener { controller.retry() }
        binding.animeMore.setOnClickListener { controller.loadNextPage() }
        binding.animeSearch.filters = arrayOf(InputFilter.LengthFilter(MAX_SEARCH_LENGTH))
        binding.animeSearchSubmit.setOnClickListener { submitFilters() }
        binding.animeSearch.setOnEditorActionListener { _, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH || enter) {
                submitFilters(); true
            } else false
        }
        grid = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        binding.animeGrid.layoutManager = grid
        controller = newCatalogController(savedInstanceState)
        adapter = AnimeCatalogAdapter(controller.entries, lifecycleScope, { loadThumbnail(it) },
            { entry -> entry.id }, { entry -> controller.selectItem(entry) }) { entry ->
            controller.selectItem(entry)
            startActivity(detailsIntent(entry))
        }
        binding.animeGrid.adapter = adapter
        binding.animeGrid.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = controller.requestPendingFocus(view, isFinishing || isDestroyed)
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        controller.start()
    }

    private fun detailsIntent(entry: StremioCatalogItem): Intent {
        return controller.detailsIntent(this, entry)
    }

    protected open suspend fun loadThumbnail(url: String): Bitmap? =
        if (url.startsWith("https://")) thumbnailLoader.loadUrl(url, sameOriginOnly = false) else null

    /** Synchronize the existing technical controls without issuing repeated manifest/catalog requests. */
    private fun renderControllerState() {
        if (!::binding.isInitialized || !::controller.isInitialized) return
        if (controller.manifest != null) {
            binding.animeTitle.text = getString(R.string.anime_catalog_title) + " · " + controller.manifest!!.name
            if (displayedCatalogId != controller.catalog?.id) {
                configureTypes()
            }
        }
        val genres = controller.catalog?.extra("genre")?.options.orEmpty()
        val currentGenreDefinition = controller.catalog?.extra("genre")
        val choices = if (currentGenreDefinition == null) emptyList() else listOf<String?>(null) + genres
        if (binding.animeGenre.adapter == null || displayedGenre != genres.joinToString("\u0000")) {
            configuring = true
            binding.animeGenre.adapter = ArrayAdapter(this, R.layout.archive_sort_row,
                listOf(getString(R.string.anime_genre_all)) + genres)
            binding.animeGenre.setSelection(listOrNullIndex(genres, controller.appliedGenre))
            configuring = false
            displayedGenre = genres.joinToString("\u0000")
        }
        if (currentGenreDefinition == null) displayedGenre = null
        binding.animeGenreGroup.visibility = if (genres.isEmpty()) View.GONE else View.VISIBLE
        binding.animeSearch.isEnabled = controller.hasSearch
        binding.animeSearchSubmit.isEnabled = controller.hasSearch || genres.isNotEmpty()
        binding.animeSearch.hint = getString(if (controller.hasSearch) R.string.anime_search_hint else R.string.anime_search_unsupported)
        if (!controller.hasSearch && binding.animeSearch.text.isNotEmpty()) binding.animeSearch.setText("")
        if (binding.animeSearch.text.isEmpty() && controller.appliedSearch.isNotEmpty()) {
            binding.animeSearch.setText(controller.appliedSearch)
        }
        if (currentGenreDefinition != null) {
            binding.animeGenre.setSelection(listOrNullIndex(genres, controller.appliedGenre))
        }
        showState()
        if (::adapter.isInitialized && controller.entries.isNotEmpty()) restoreSelection()
    }

    private fun listOrNullIndex(options: List<String>, selected: String?): Int {
        val index = options.indexOf(selected)
        return if (index >= 0) index + 1 else 0
    }

    private fun configureTypes() {
        val types = controller.catalogs.map { it.type }.distinct()
        configuredType(types)
        displayedCatalogId = controller.catalog?.id
    }

    private fun configuredType(types: List<String>) {
        configuring = true
        val selectedType = controller.catalog?.type ?: types.firstOrNull()
        binding.animeType.onItemSelectedListener = null
        binding.animeType.adapter = rows(types)
        binding.animeType.setSelection(types.indexOf(selectedType).coerceAtLeast(0))
        binding.animeType.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position != binding.animeType.selectedItemPosition) return
                controller.selectType(types.getOrNull(position))
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        configureCatalogs(selectedType)
        configuring = false
    }

    private fun configureCatalogs(type: String?) {
        val choices = controller.visibleCatalogs
        binding.animeCatalog.onItemSelectedListener = null
        binding.animeCatalog.adapter = rows(choices.map { it.name })
        val index = choices.indexOfFirst { it == controller.catalog }.coerceAtLeast(0)
        if (choices.isNotEmpty()) binding.animeCatalog.setSelection(index)
        binding.animeCatalog.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position != binding.animeCatalog.selectedItemPosition) return
                controller.selectCatalog(choices.getOrNull(position))
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        displayedCatalogId = controller.catalog?.id
    }

    private fun submitFilters() {
        val current = controller.catalog ?: return
        val genre = binding.animeGenre.selectedItemPosition.takeIf { it > 0 }?.let {
            current.extra("genre")?.options?.getOrNull(it - 1)
        }
        controller.submit(binding.animeSearch.text.toString(), genre)
    }

    private fun showState() {
        binding.animeProgress.visibility = if (controller.loading) View.VISIBLE else View.GONE
        binding.animeRetry.visibility = if (controller.failed) View.VISIBLE else View.GONE
        binding.animeMore.visibility = if (controller.nextPageAvailable && controller.entries.isNotEmpty()) View.VISIBLE else View.GONE
        binding.animeGrid.visibility = if (controller.entries.isEmpty()) View.GONE else View.VISIBLE
        binding.animeStatus.text = when {
            controller.loading -> getString(R.string.anime_loading)
            controller.failed -> getString(R.string.anime_error)
            controller.searchRequired && controller.appliedSearch.isEmpty() && controller.entries.isEmpty() ->
                getString(R.string.anime_search_required)
            controller.noCompatibleCatalog -> getString(R.string.anime_no_provider)
            controller.entries.isEmpty() && !controller.hasNext -> getString(R.string.anime_empty)
            !controller.hasNext -> getString(R.string.anime_exhausted, controller.entries.size)
            else -> getString(R.string.anime_count, controller.entries.size)
        }
        if (::adapter.isInitialized) {
            val nextCount = controller.entries.size
            if (controller.entries.take(displayedItems.size) == displayedItems && nextCount > displayedItemCount) {
                adapter.notifyItemRangeInserted(displayedItemCount, nextCount - displayedItemCount)
            } else if (displayedItems != controller.entries) {
                adapter.notifyDataSetChanged()
            }
            displayedItemCount = nextCount
            displayedItems = controller.entries.toList()
            adapter.setImagesEnabled(imagesActive && !controller.loading && controller.entries.isNotEmpty())
        }
    }

    private fun restoreSelection() {
        val item = controller.selectedEntry ?: return
        val position = controller.entries.indexOf(item)
        binding.animeGrid.post {
            if (controller.selectedEntry == item && controller.entries.getOrNull(position) == item) {
                // An already attached card must not move the viewport on a selection/rebind.
                if (grid.findViewByPosition(position) == null) grid.scrollToPosition(position)
                grid.findViewByPosition(position)?.let {
                    controller.requestPendingFocus(it, isFinishing || isDestroyed)
                }
            }
        }
    }

    private fun <T> rows(values: List<T>) = ArrayAdapter(this, R.layout.archive_sort_row, values).apply {
        setDropDownViewResource(R.layout.archive_sort_row)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
            controller.entries.isNotEmpty() && grid.findLastVisibleItemPosition() >= controller.entries.size - grid.spanCount * 2) {
            controller.loadNextPage()
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        super.onStart()
        imagesActive = true
        if (::adapter.isInitialized) adapter.setImagesEnabled(!controller.loading && controller.entries.isNotEmpty())
    }

    override fun onStop() {
        imagesActive = false
        if (::adapter.isInitialized) adapter.setImagesEnabled(false)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        controller.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (::controller.isInitialized) controller.stop()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_BASE = "animeBase"
        const val MAX_SEARCH_LENGTH = AnimeCatalogController.MAX_SEARCH_LENGTH
        fun intent(context: Context, baseUrl: String) = Intent(context, AnimeCatalogActivity::class.java)
            .putExtra(EXTRA_BASE, baseUrl)
    }
}

internal fun nextSkipAfterResults(
    page: com.beswatch.app.data.stremio.StremioCatalogPage,
    addedCount: Int,
    canPage: Boolean,
): Int? = if (!canPage || addedCount == 0) null else page.nextSkip

private class AnimeCatalogAdapter(
    private val entries: List<StremioCatalogItem>,
    scope: CoroutineScope,
    loadThumbnail: suspend (String) -> Bitmap?,
    private val keyFor: (StremioCatalogItem) -> String,
    private val onFocused: (StremioCatalogItem) -> Unit,
    private val onSelected: (StremioCatalogItem) -> Unit,
) : RecyclerView.Adapter<AnimeCatalogAdapter.Holder>() {
    class Holder(val binding: ItemArchiveCatalogBinding) : RecyclerView.ViewHolder(binding.root)
    private val images = ArchiveCardImages<Holder>(scope, loadThumbnail, { it.startsWith("https://") }) { it.binding.archiveCardImage }
    fun setImagesEnabled(enabled: Boolean) = images.setEnabled(enabled)
    override fun getItemCount() = entries.size
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemArchiveCatalogBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        images.bind(holder, entry.poster)
        holder.binding.archiveCardTitle.text = entry.name
        holder.binding.archiveCardDate.text = entry.releaseInfo ?: holder.itemView.context.getString(R.string.anime_release_unknown)
        holder.itemView.contentDescription = holder.itemView.context.getString(
            R.string.anime_card_description, entry.name, holder.binding.archiveCardDate.text)
        holder.itemView.setOnFocusChangeListener { _, focused -> if (focused) onFocused(entry) }
        holder.itemView.setOnClickListener { onSelected(entry) }
        holder.itemView.tag = keyFor(entry)
    }
    override fun onViewAttachedToWindow(holder: Holder) = images.attach(holder)
    override fun onViewDetachedFromWindow(holder: Holder) = images.detach(holder)
    override fun onViewRecycled(holder: Holder) = images.recycle(holder)
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) = images.clear()
}
