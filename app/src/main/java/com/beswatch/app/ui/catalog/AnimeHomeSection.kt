package com.beswatch.app.ui.catalog

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.core.view.doOnNextLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.stremio.StremioCatalogItem
import com.beswatch.app.databinding.ActivityCatalogHomeBinding
import com.beswatch.app.databinding.CatalogHomeContentBinding
import com.beswatch.app.ui.M3uCatalogAdapter
import com.beswatch.app.ui.stremio.AnimeCatalogController
import com.beswatch.app.ui.stremio.AnimeDetailsActivity

/** The ordinary content host uses the SAME controller as the technical catalog screen.
 * Only styling/card presentation differs; provider opaque identities never borrow TMDb keys.
 */
internal class AnimeHomeSection(
    private val activity: CatalogHomeActivity,
    private val binding: ActivityCatalogHomeBinding,
    private val content: CatalogHomeContentBinding,
    private val grid: GridLayoutManager,
    private val genres: CatalogGenreControls,
    val controller: AnimeCatalogController,
    private val active: () -> Boolean,
    private val ending: () -> Boolean,
    private val viewState: () -> CatalogSectionState,
    private val onLayoutReady: () -> Unit,
    private val onGenreIndex: (Int?) -> Unit,
    private val beforeDetails: () -> Unit,
) {
    private var renderGeneration = 0
    private var pendingGridPosition: Int? = null
    private var pendingGridItem: StremioCatalogItem? = null
    private var visibleItems: List<StremioCatalogItem> = emptyList()
    private val previewItems: List<StremioCatalogItem> get() = controller.preview
    private var boundScope: Triple<String?, String?, String?>? = null
    private var boundFilter: Pair<String?, String?>? = null
    private var gridAdapter: M3uCatalogAdapter? = null

    init {
        content.catalogAnimeHeader.visibility = View.GONE
        content.catalogAnimeRail.visibility = View.GONE
        content.catalogAnimeRail.descendantFocusability = android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS
        content.catalogAnimeRail.isFocusable = false
        content.catalogGrid.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {
                requestPendingCardFocus(view)
                if (active()) controller.entries.getOrNull(content.catalogGrid.getChildAdapterPosition(view))
                    ?.let { controller.prioritizeVisible(listOf(it)) }
            }
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        content.catalogGrid.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            requestPendingCardFocus(grid.findViewByPosition(pendingGridPosition ?: return@addOnLayoutChangeListener))
        }
        content.catalogAnimeRail.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { view.post { restorePreviewFocus() } }
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
    }

    fun onChanged() {
        if (ending()) return
        if (active()) render()
        renderPreview()
        val pending = pendingGridPosition ?: return
        // A DOWN gesture while another page is already loading keeps that opaque target. Once the
        // current page finishes, fetch the next REAL page if needed; do not invent an off-budget item.
        if (active() && !ending() && pending >= controller.entries.size && controller.nextPageAvailable) {
            controller.loadNextPage()
        }
    }

    fun onResume() {
        controller.refreshBaseIfChanged()
        if (active()) render()
        renderPreview()
    }

    fun save(out: Bundle) = controller.save(out)

    fun loadNextPage() {
        controller.loadNextPage()
    }

    /** Actual RecyclerView child navigation for the ordinary grid; no provider/import/identity changes. */
    fun moveGridDown(): Boolean {
        if (!active() || ending()) return false
        val focused = content.catalogGrid.findFocus() ?: return false
        val current = content.catalogGrid.findContainingItemView(focused)
        if (current == null) return false
        val position = content.catalogGrid.getChildAdapterPosition(current)
        val target = position + grid.spanCount
        pendingGridPosition = target
        if (position < 0) {
            invalidateGridNavigation()
            return false
        }
        if (target !in controller.entries.indices) {
            if (!controller.nextPageAvailable && !controller.loading) {
                invalidateGridNavigation()
                return false
            }
            pendingGridPosition = target
            pendingGridItem = null
            if (!controller.loading) controller.loadNextPage()
        } else {
            pendingGridItem = controller.entries[target]
        }
        grid.scrollToPositionWithOffset(target, content.catalogGrid.paddingTop)
        content.catalogGrid.doOnNextLayout { requestPendingCardFocus(grid.findViewByPosition(target)) }
        return true
    }

    /** Another input wins over a queued old scroll-and-focus completion. */
    fun invalidateGridNavigation() {
        pendingGridPosition = null
        pendingGridItem = null
    }

    private fun requestPendingCardFocus(view: View?) {
        val position = pendingGridPosition ?: return
        val actual = controller.entries.getOrNull(position) ?: return
        // A representative change keeps the same logical group; reconcile instead of dropping it.
        val expected = pendingGridItem?.let { controller.representativeFor(it.id) ?: it } ?: actual
        if (!active() || ending() || boundScope != forAnimeReferenceTag() ||
            boundFilter != (controller.appliedGenre to controller.appliedSearch) ||
            actual.id != expected.id || actual.type != expected.type || view == null ||
            content.catalogGrid.getChildAdapterPosition(view) != position) return
        // Attachment/layout is only a trigger. Resolve the newly appended item, then verify the real
        // child is visible, attached and still the same scoped opaque identity on the following pass.
        pendingGridItem = expected
        view.post {
            val current = controller.entries.getOrNull(position)
            if (!active() || ending() || pendingGridPosition != position ||
                boundScope != forAnimeReferenceTag() ||
                boundFilter != (controller.appliedGenre to controller.appliedSearch) ||
                current?.id != expected.id || current.type != expected.type ||
                pendingGridItem?.id != expected.id || pendingGridItem?.type != expected.type ||
                content.catalogGrid.getChildAdapterPosition(view) != position ||
                !view.isAttachedToWindow || !view.isShown) return@post
            if (view.requestFocus()) invalidateGridNavigation()
        }
    }

    fun selectGenre(id: Int?) {
        val raw = if (id == null) null else controller.supportedGenres().getOrNull(id - 1)
        if (id != null && raw == null) return
        controller.selectGenre(raw)
    }

    /** Shared grid/chrome: there is no Activity-level technical manifest selector here. */
    fun render() {
        if (!active() || ending()) return
        val snapshot = controller.entries.toList()
        val generation = ++renderGeneration
        val genreValues = controller.supportedGenres()
        val selectedGenre = controller.genreIndex(controller.appliedGenre)
        onGenreIndex(selectedGenre)
        if (!activity.isTelevisionForAnime()) grid.spanCount = activity.resources.getInteger(R.integer.catalog_columns)
        else grid.spanCount = 6
        val hadFocus = genres.focusKey()!= null || binding.catalogRail?.hasFocus() == true ||
            content.catalogGrid.findFocus()?.let(content.catalogGrid::findContainingItemView)?.hasFocus() == true
        content.catalogBrand.visibility = View.VISIBLE
        content.catalogNotice.visibility = View.GONE
        content.catalogSectionFilters.visibility = View.GONE
        content.catalogHeading.apply {
            text = activity.getString(R.string.catalog_nav_anime)
            textSize = if (activity.isTelevisionForAnime()) 28f else 20f
            layoutParams = (layoutParams as android.widget.LinearLayout.LayoutParams).apply {
                topMargin = 0
                bottomMargin = activity.resources.getDimensionPixelSize(R.dimen.tmdb_browse_heading_gap)
            }
        }
        content.catalogGenreHeader.visibility = View.GONE
        content.catalogContentsHeader.visibility = View.GONE
        activity.renderDiscoverChrome(false)
        genres.render(
            listOf(CatalogGenreControls.Choice(null, activity.getString(R.string.catalog_tmdb_genre_all))) +
                genreValues.mapIndexed { index, value -> CatalogGenreControls.Choice(index + 1, value) },
            selectedGenre, visible = true, compact = true, horizontal = true,
        )
        content.catalogSourceShelves.visibility = View.GONE
        content.catalogHomeScroll.visibility = View.GONE
        content.catalogDiscover.visibility = View.VISIBLE
        content.catalogMyList.visibility = View.GONE
        binding.catalogNavMyList.isSelected = false
        binding.catalogNavDiscover.isSelected = false
        content.catalogFilterAll.isSelected = false
        content.catalogNavMovies.isSelected = false
        content.catalogNavSeries.isSelected = false
        content.catalogEmpty.apply {
            isVisible = !controller.loading && snapshot.isEmpty()
            text = when {
                controller.failed -> activity.getString(R.string.anime_error)
                controller.baseUrl == null || controller.noCompatibleCatalog || !controller.hasProvider ->
                    activity.getString(R.string.anime_provider_required)
                controller.searchRequired && controller.appliedSearch.isBlank() ->
                    activity.getString(R.string.anime_search_required)
                else -> activity.getString(R.string.anime_empty)
            }
        }
        content.catalogLoading.isVisible = controller.loading && snapshot.isEmpty()
        content.catalogSectionRetry.isVisible = controller.failed && !controller.loading
        content.catalogMore.isEnabled = controller.nextPageAvailable
        content.catalogMore.isVisible = controller.nextPageAvailable && snapshot.isNotEmpty()
        content.catalogMoreLoading.isVisible = controller.loading && snapshot.isNotEmpty()
        content.catalogGrid.isVisible = snapshot.isNotEmpty()

        // Use the existing Film/Series card dimensions/image placeholders. The empty second argument
        // is the pre-established non-playback-card behaviour, never a made-up source URL.
        val scope = forAnimeReferenceTag()
        val filter = controller.appliedGenre to controller.appliedSearch
        val gridTag = Triple(scope, listOf(filter.first, filter.second), snapshot)
        // Home and other sections install the same adapter class with their own callbacks. Reuse
        // only this section's installed instance; submitting Anime rows cannot replace its listeners.
        val newAdapter = gridAdapter == null || content.catalogGrid.adapter !== gridAdapter ||
            boundScope != scope || boundFilter != filter
        if (newAdapter) invalidateGridNavigation()
        val adapter = if (newAdapter) M3uCatalogAdapter(
            snapshot.map { cardOf(it) },
            activity.lifecycleScope_forAnime(),
            { url -> activity.loadAnimeCatalogThumbnail(url) },
            { index -> focusCard(index) },
            { index -> openCard(index) },
            posterGrid = true, compactPosterCaption = false,
            focusedItem = { adapter, index, item, generation -> focusCard(adapter, index, item, generation) },
            selectedItem = { adapter, index, item, generation -> openCard(adapter, index, item, generation) },
        ).also {
            gridAdapter = it
            content.catalogGrid.adapter = it
        } else {
            requireNotNull(gridAdapter)
        }
        // M3u's established submit API keeps current holders/focus for pure appends.
        // Provider/catalog/filter swaps still take the normal rebind path inside that API.
        adapter.submit(snapshot.map { cardOf(it) })
        boundScope = scope
        boundFilter = filter
        content.catalogGrid.tag = gridTag
        adapter.setImagesEnabled(!ending() && snapshot.isNotEmpty())
        visibleItems = snapshot
        pendingGridPosition?.let { target ->
            if (target in controller.entries.indices && active() && !ending()) {
                content.catalogGrid.post {
                    if (pendingGridPosition == target) {
                        grid.scrollToPositionWithOffset(target, content.catalogGrid.paddingTop)
                        requestPendingCardFocus(grid.findViewByPosition(target))
                    }
                }
            }
        }
        if (snapshot.isNotEmpty()) {
            val expected = expectedCard(snapshot)
            val expectedIndex = snapshot.indexOf(expected)
            val firstVisible = grid.findFirstVisibleItemPosition()
            val top = grid.findViewByPosition(firstVisible)?.top
            val sectionState = viewState()
            if (firstVisible != RecyclerView.NO_POSITION && top != null) {
                grid.scrollToPositionWithOffset(firstVisible, top - content.catalogGrid.paddingTop)
            } else if (sectionState.widthDp == activity.resources.configuration.screenWidthDp &&
                sectionState.columns == grid.spanCount && sectionState.layoutState != null) {
                grid.onRestoreInstanceState(sectionState.layoutState)
            } else {
                grid.scrollToPosition(expectedIndex)
            }
            binding.root.doOnNextLayout {
                if (!active() || ending() || generation != renderGeneration) return@doOnNextLayout
                val current = controller.entries.getOrNull(expectedIndex) ?: return@doOnNextLayout
                onLayoutReady()
                val child = grid.findViewByPosition(expectedIndex)
                if (!hadFocus && child != null && current == expected && controller.selectedKey == currentSectionKey()) {
                    child.post {
                        if (active() && generation == renderGeneration && controller.selectedEntry == expected &&
                            child.isShown && child.isAttachedToWindow) child.requestFocus()
                    }
                }
            }
        }
        binding.root.requestLayout()
    }

    /** Index-only callbacks must resolve the record the grid currently displays, never a captured
     * snapshot. A position whose bound record changed is rejected instead of opening a wrong detail.
     */
    private fun currentCard(index: Int): StremioCatalogItem? {
        if (!active() || ending() || boundScope != forAnimeReferenceTag() ||
            boundFilter != (controller.appliedGenre to controller.appliedSearch)) return null
        val bound = visibleItems.getOrNull(index) ?: return null
        val current = controller.entries.getOrNull(index) ?: return null
        return current.takeIf { it.id == bound.id && it.type == bound.type }
    }

    /** Preserve the exact raw type/id for binding proofs; provider scope is checked separately. */
    private fun cardOf(item: StremioCatalogItem) =
        M3uCatalogItem(item.name, "", item.poster, bindingId = "${item.type}:${item.id}")

    /**
     * Identity-carrying callbacks must prove the binding still describes the card at [index]: the
     * binding must belong to the installed adapter, its generation must be current, the item captured
     * at bind time must still be the item the current render submitted, and the bound record's raw
     * id+type must still be the current entry. Anything else is an obsolete binding and is rejected
     * instead of opening a replacement record.
     */
    private fun currentCard(
        adapter: M3uCatalogAdapter,
        index: Int,
        boundItem: M3uCatalogItem,
        generation: Int,
    ): StremioCatalogItem? {
        if (adapter !== content.catalogGrid.adapter) return null
        if (generation != adapter.currentBindGeneration) return null
        val bound = visibleItems.getOrNull(index) ?: return null
        if (boundItem != cardOf(bound)) return null
        return currentCard(index)
    }

    /** Legacy index-only focus path, kept as the fallback when no identity callback is supplied. */
    private fun focusCard(index: Int) {
        currentCard(index)?.let { item ->
            activity.setAnimeKey(controller.keyFor(item.id, item.type))
            if (controller.selectedId != item.id) controller.selectItem(item)
        }
    }

    /** Legacy index-only click path, kept as the fallback when no identity callback is supplied. */
    private fun openCard(index: Int) {
        currentCard(index)?.let { item -> openDetails(item) }
    }

    private fun focusCard(adapter: M3uCatalogAdapter, index: Int, boundItem: M3uCatalogItem, generation: Int) {
        currentCard(adapter, index, boundItem, generation)?.let { item ->
            activity.setAnimeKey(controller.keyFor(item.id, item.type))
            if (controller.selectedId != item.id) controller.selectItem(item)
        }
    }

    private fun openCard(adapter: M3uCatalogAdapter, index: Int, boundItem: M3uCatalogItem, generation: Int) {
        currentCard(adapter, index, boundItem, generation)?.let { item -> openDetails(item) }
    }

    /** The stored key may name a member that is no longer the representative after regrouping, so
     * the current logical group (member id set) reconciles the obsolete presentation identity.
     */
    private fun expectedCard(snapshot: List<StremioCatalogItem>): StremioCatalogItem {
        val key = currentSectionKey()
        snapshot.firstOrNull { controller.keyFor(it.id, it.type) == key }?.let { return it }
        val members = controller.selectedMemberIds
        if (members.isNotEmpty()) {
            snapshot.firstOrNull { it.id in members }?.let { reconciled ->
                activity.setAnimeKey(controller.keyFor(reconciled.id, reconciled.type))
                return reconciled
            }
        }
        return snapshot.first()
    }

    private fun currentSectionKey(): String? = activity.animeSelectedKey()

    private fun forAnimeReferenceTag(): Triple<String?, String?, String?> =
        Triple(controller.baseUrl, controller.catalog?.id, controller.catalog?.type)

    private fun openDetails(item: StremioCatalogItem) {
        if (ending() || !active()) return
        beforeDetails()
        controller.selectItem(item)
        activity.setAnimeKey(controller.keyFor(item.id, item.type))
        openSelectedDetails(item)
    }

    private fun openSelectedDetails(item: StremioCatalogItem) {
        if (controller.catalog == null) return
        activity.startActivity(controller.detailsIntent(activity, item))
    }

    private fun renderPreview() {
        if (ending()) return
        val rows = previewItems
        val rail = content.catalogAnimeRail
        content.catalogAnimeHeader.isVisible = rows.isNotEmpty()
        content.catalogAnimeAll.isEnabled = rows.isNotEmpty()
        rail.isVisible = rows.isNotEmpty()
        if (rail.tag != rows) {
            rail.layoutManager = object: androidx.recyclerview.widget.LinearLayoutManager(activity, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false) {}
            rail.adapter = M3uCatalogAdapter(
                rows.map { M3uCatalogItem(it.name, "", it.poster) },
                activity.lifecycleScope_forAnime(),
                { url -> activity.loadAnimeCatalogThumbnail(url) },
                { index ->
                    if (active()) return@M3uCatalogAdapter
                    rows.getOrNull(index)?.let { item -> activity.setAnimeKey(controller.keyFor(item.id, item.type)) }
                },
                { index ->
                    if (!active()) rows.getOrNull(index)?.let { item -> openPreview(item) }
                }, homePoster = activity.animeHomePosterCard(),
            )
            rail.tag = rows
        }
        (rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(rows.isNotEmpty() && activity.activeSectionName() == CatalogSection.HOME)
    }

    private fun restorePreviewFocus() {
        if (!active()) activity.restoreAnimeHomeFocus()
    }

    private fun openPreview(item: StremioCatalogItem) {
        if (ending() || active()) return
        controller.selectItem(item)
        activity.setAnimeKey(controller.keyFor(item.id, item.type))
        beforeDetails()
        openSelectedDetails(item)
    }
}
