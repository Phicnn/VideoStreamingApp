package com.yourname.app.ui.catalog

import android.content.Intent
import android.os.Bundle
import android.os.Parcelable
import android.view.View
import android.widget.Button
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.yourname.app.R
import com.yourname.app.data.archive.SavedArchiveSourceStore
import com.yourname.app.data.catalog.CatalogRepository
import com.yourname.app.data.catalog.CatalogItem
import com.yourname.app.data.catalog.LocalDemoCatalogRepository
import com.yourname.app.databinding.ActivityCatalogHomeBinding
import com.yourname.app.databinding.CatalogHomeContentBinding
import com.yourname.app.ui.MainActivity
import com.yourname.app.ui.archive.ArchiveCatalogActivity

open class CatalogHomeActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCatalogHomeBinding
    private lateinit var content: CatalogHomeContentBinding
    private lateinit var grid: GridLayoutManager
    private lateinit var catalogue: List<CatalogItem>
    private lateinit var navigation: Map<CatalogSection, Button>
    private lateinit var categoryBack: OnBackPressedCallback
    private lateinit var sourceStore: SavedArchiveSourceStore
    private val sectionStates = CatalogSection.values().associateWith { CatalogSectionState() }
    private var activeSection = CatalogSection.HOME
    private var renderGeneration = 0
    private var layoutReady = false
    private var archiveLaunchInProgress = false

    protected open fun createRepository(): CatalogRepository = LocalDemoCatalogRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCatalogHomeBinding.inflate(layoutInflater)
        content = binding.catalogContent
        setContentView(binding.root)
        sourceStore = SavedArchiveSourceStore(this)
        refreshArchiveAction()
        ViewCompat.setAccessibilityHeading(content.catalogBrand, true)
        ViewCompat.setAccessibilityHeading(content.catalogHeading, true)
        catalogue = createRepository().getItems()
        restoreSections(savedInstanceState)
        navigation = mapOf(
            CatalogSection.HOME to binding.catalogNavHome,
            CatalogSection.MOVIES to binding.catalogNavMovies,
            CatalogSection.SERIES to binding.catalogNavSeries
        )
        navigation.forEach { (section, button) ->
            button.setOnClickListener { navigateTo(section, button.hasFocus()) }
        }
        content.catalogLegacy.setOnClickListener {
            captureSectionState()
            sectionStates.getValue(activeSection).focusTarget = LEGACY_FOCUS
            startActivity(Intent(this, MainActivity::class.java))
        }
        content.catalogArchive.setOnClickListener {
            if (!archiveLaunchInProgress) {
                captureSectionState()
                sectionStates.getValue(activeSection).focusTarget = SOURCE_FOCUS
                archiveLaunchInProgress = true
                content.catalogArchive.isEnabled = false
                sourceStore.save()
                startActivity(ArchiveCatalogActivity.intent(this))
            }
        }
        grid = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        content.catalogGrid.layoutManager = grid
        // Each section owns its layout and selection instead of sharing RecyclerView hierarchy state.
        content.catalogGrid.isSaveEnabled = false
        categoryBack = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() { navigateTo(CatalogSection.HOME) }
        }
        onBackPressedDispatcher.addCallback(this, categoryBack)
        renderSection()
    }

    override fun onResume() {
        super.onResume()
        val returningFromArchive = archiveLaunchInProgress
        archiveLaunchInProgress = false
        content.catalogArchive.isEnabled = true
        refreshArchiveAction()
        if (returningFromArchive && !content.catalogArchive.isInTouchMode) content.catalogArchive.requestFocus()
    }

    private fun refreshArchiveAction() {
        val saved = sourceStore.getSavedUrl() != null
        val label = getString(if (saved) R.string.catalog_archive_open else R.string.catalog_archive_add)
        val description = getString(if (saved) R.string.catalog_archive_open_description else R.string.catalog_archive_add_description)
        if (content.catalogArchive.text.toString() != label) content.catalogArchive.text = label
        if (content.catalogArchive.contentDescription?.toString() != description) content.catalogArchive.contentDescription = description
    }

    private fun navigateTo(section: CatalogSection, keepNavigationFocus: Boolean = false) {
        // Focusing navigation, or activating the current destination, must not reset its grid.
        if (section == activeSection) return
        captureSectionState()
        activeSection = section
        if (keepNavigationFocus) sectionStates.getValue(section).focusTarget = NAV_FOCUS + section.key
        renderSection()
    }

    private fun renderSection() {
        val section = activeSection
        val generation = ++renderGeneration
        layoutReady = false
        val state = sectionStates.getValue(section)
        val items = section.itemsFrom(catalogue)
        val selectedPosition = items.indexOfFirst { it.id == state.selectedId }.takeIf { it >= 0 } ?: 0
        state.selectedId = items.getOrNull(selectedPosition)?.id
        navigation.forEach { (destination, button) -> button.isSelected = destination == section }
        content.catalogHeading.setText(section.titleResource())
        content.catalogEmpty.setText(section.emptyResource())
        categoryBack.isEnabled = section != CatalogSection.HOME
        content.catalogGrid.adapter = CatalogAdapter(items, { item ->
            if (activeSection == section && renderGeneration == generation) state.selectedId = item.id
        }) { item ->
            if (activeSection == section && renderGeneration == generation) {
                state.selectedId = item.id
                captureSectionState()
                state.focusTarget = GRID_FOCUS
                startActivity(CatalogDetailsActivity.intent(this, item.id))
            }
        }
        content.catalogEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        content.catalogGrid.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        if (state.widthDp == resources.configuration.screenWidthDp && state.columns == grid.spanCount && state.layoutState != null) {
            grid.onRestoreInstanceState(state.layoutState)
        } else if (items.isNotEmpty()) {
            grid.scrollToPositionWithOffset(selectedPosition, 0)
        }
        val focusTarget = state.focusTarget
        if (items.isEmpty() || focusTarget != GRID_FOCUS) {
            restoreFocus(focusTarget, selectedPosition, items.isEmpty())
        }
        // Run after child layout and framework hierarchy restoration; obsolete renders cannot steal focus.
        binding.root.doOnNextLayout {
            if (renderGeneration == generation && activeSection == section) {
                layoutReady = true
                // A header/card activation after scheduling owns the latest logical focus target.
                restoreFocus(state.focusTarget, selectedPosition, items.isEmpty())
            }
        }
        binding.root.requestLayout()
    }

    private fun restoreFocus(target: String, selectedPosition: Int, empty: Boolean) {
        when {
            target.startsWith(NAV_FOCUS) -> navigation[CatalogSection.fromKey(target.removePrefix(NAV_FOCUS))]?.requestFocus()
            target == SOURCE_FOCUS -> if (!content.catalogArchive.isInTouchMode) content.catalogArchive.requestFocus()
            target == LEGACY_FOCUS || empty -> content.catalogLegacy.requestFocus()
            else -> grid.findViewByPosition(selectedPosition)?.requestFocus()
        }
    }

    private fun captureSectionState() {
        val state = sectionStates.getValue(activeSection)
        // A rapid destination change can happen before the previous adapter has laid out.
        if (layoutReady) {
            state.layoutState = grid.onSaveInstanceState()
            state.widthDp = resources.configuration.screenWidthDp
            state.columns = grid.spanCount
        }
        val focusedNavigation = navigation.entries.firstOrNull { it.value.hasFocus() }?.key
        state.focusTarget = when {
            archiveLaunchInProgress -> SOURCE_FOCUS
            focusedNavigation != null -> NAV_FOCUS + focusedNavigation.key
            content.catalogArchive.hasFocus() -> SOURCE_FOCUS
            content.catalogLegacy.hasFocus() -> LEGACY_FOCUS
            content.catalogGrid.hasFocus() -> GRID_FOCUS
            else -> state.focusTarget
        }
    }

    private fun restoreSections(savedInstanceState: Bundle?) {
        activeSection = CatalogSection.fromKey(savedInstanceState?.getString(ACTIVE_SECTION))
        val savedSections = savedInstanceState?.getBundle(SECTIONS) ?: return
        sectionStates.forEach { (section, state) ->
            savedSections.getBundle(section.key)?.let { saved ->
                state.selectedId = saved.getString(SELECTED_ID)
                state.layoutState = BundleCompat.getParcelable(saved, GRID_STATE, Parcelable::class.java)
                state.widthDp = saved.getInt(WIDTH)
                state.columns = saved.getInt(COLUMNS)
                state.focusTarget = saved.getString(FOCUS_TARGET) ?: GRID_FOCUS
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        captureSectionState()
        outState.putString(ACTIVE_SECTION, activeSection.key)
        outState.putBundle(SECTIONS, Bundle().apply {
            sectionStates.forEach { (section, state) ->
                putBundle(section.key, Bundle().apply {
                    putString(SELECTED_ID, state.selectedId)
                    putParcelable(GRID_STATE, state.layoutState)
                    putInt(WIDTH, state.widthDp)
                    putInt(COLUMNS, state.columns)
                    putString(FOCUS_TARGET, state.focusTarget)
                })
            }
        })
        super.onSaveInstanceState(outState)
    }

    private fun CatalogSection.titleResource() = when (this) {
        CatalogSection.HOME -> R.string.catalog_nav_home
        CatalogSection.MOVIES -> R.string.catalog_nav_movies
        CatalogSection.SERIES -> R.string.catalog_nav_series
    }

    private fun CatalogSection.emptyResource() = when (this) {
        CatalogSection.HOME -> R.string.catalog_empty
        CatalogSection.MOVIES -> R.string.catalog_empty_movies
        CatalogSection.SERIES -> R.string.catalog_empty_series
    }

    private companion object {
        const val ACTIVE_SECTION = "catalog.activeSection"
        const val SECTIONS = "catalog.sections"
        const val SELECTED_ID = "catalog.selectedId"
        const val GRID_STATE = "catalog.gridState"
        const val WIDTH = "catalog.width"
        const val COLUMNS = "catalog.columns"
        const val FOCUS_TARGET = "catalog.focusTarget"
        const val GRID_FOCUS = "grid"
        const val LEGACY_FOCUS = "legacy"
        const val SOURCE_FOCUS = "source"
        const val NAV_FOCUS = "nav:"
    }
}
