package com.beswatch.app.ui

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.catalog.ContentCategory
import com.beswatch.app.data.catalog.DetectedSourceKind
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.RegisteredSource
import com.beswatch.app.data.catalog.SourceAnalyzer
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.TechnicalSourceDetector
import com.beswatch.app.data.catalog.WebSourcePolicy
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.discovery.SiteDiscoveryAdapters
import com.beswatch.app.data.discovery.WebDiscoveryAdapter
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.discovery.WebHealth
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.GenericAnalysisPermission
import com.beswatch.app.data.web.GenericAnalysisPermissions
import com.beswatch.app.data.web.GenericAnalysisReport
import com.beswatch.app.data.web.GenericAnalysisService
import com.beswatch.app.data.web.GenericAnalysisStatus
import com.beswatch.app.data.web.SiteDiscoveryCapability
import com.beswatch.app.data.web.SiteSource
import com.beswatch.app.data.web.SiteSourceFactory
import com.beswatch.app.data.web.SiteSourceStore
import com.beswatch.app.data.web.SourceHealthStore
import com.beswatch.app.data.web.WebProviders
import com.beswatch.app.databinding.ActivityUnifiedSourcesBinding
import com.beswatch.app.databinding.DialogSourceDetailsBinding
import com.beswatch.app.databinding.DialogSourceMenuBinding
import com.beswatch.app.databinding.DialogUnifiedSourceEditBinding
import com.beswatch.app.databinding.ItemSourceRegistryBinding
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import com.beswatch.app.ui.catalog.applyTmdbBrowseFilterStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI
import java.util.Date

/** One presentation for the existing WEB and catalogue registries. */
open class UnifiedSourcesActivity : AppCompatActivity() {
    private enum class Filter(val title: Int) {
        ALL(R.string.unified_copy_all), MOVIE(R.string.unified_copy_movies),
        SERIES(R.string.unified_copy_series), VIDEO(R.string.unified_copy_videos),
        ENABLED(R.string.unified_copy_enabled), DISABLED(R.string.unified_copy_disabled),
    }

    private data class Row(
        val source: HomeSource,
        val name: String,
        val enabled: Boolean,
        val categories: Set<ContentCategory>,
        val discovery: String,
        val playback: String,
        val legacy: RegisteredSource? = null,
        val site: SiteSource? = null,
    ) {
        val key: String get() = source.key
        val supportsContent: Boolean get() = legacy != null && source.provider != HomeProvider.WEB
        val supportsAnalysis: Boolean get() = source.provider == HomeProvider.M3U ||
            source.provider == HomeProvider.ARCHIVE || source.provider == HomeProvider.TILVIDS
    }

    private data class FocusTarget(val key: String, val action: Int, val index: Int)
    private data class EditorState(
        val panel: DialogUnifiedSourceEditBinding,
        val categories: Set<ContentCategory>,
        val rowKey: String?,
        val origin: FocusTarget?,
    )
    private lateinit var binding: ActivityUnifiedSourcesBinding
    private lateinit var adapter: RowsAdapter
    private val legacyStore by lazy { SourceRegistryStore(this) }
    private val siteStore by lazy { SiteSourceStore(this) }
    private val filmStore by lazy { FilmSourceStore(this) }
    private val healthStore by lazy { SourceHealthStore(this) }
    private var filter = Filter.ALL
    private var dialog: Dialog? = null
    private var check: Job? = null
    private var editorJob: Job? = null
    private var genericJob: Job? = null
    private val genericReports = mutableMapOf<String, GenericAnalysisReport>()
    private var editorState: EditorState? = null
    private var focusEpoch = 0

    protected open suspend fun detectSource(url: String): DetectedSourceKind =
        withContext(Dispatchers.IO) { TechnicalSourceDetector.detect(url) }

    protected open suspend fun analyzeSource(source: HomeSource): Int =
        withContext(Dispatchers.IO) { SourceAnalyzer().analyze(source) }

    protected open suspend fun checkSite(adapter: WebDiscoveryAdapter, source: WebDiscoverySource): WebHealth =
        withContext(Dispatchers.IO) { adapter.health(source) }

    /** DEBUG-only controlled `example.com` permission; release resolves to Disabled (no fetch). */
    protected open fun genericAnalysisPermission(): GenericAnalysisPermission =
        GenericAnalysisPermissions.active()

    protected open fun createGenericAnalysisService(): GenericAnalysisService =
        GenericAnalysisService(genericAnalysisPermission())

    protected open suspend fun analyzeGenericSite(site: SiteSource): GenericAnalysisReport =
        createGenericAnalysisService().analyze(site)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUnifiedSourcesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        filter = savedInstanceState?.getString(KEY_FILTER)?.let { name -> Filter.entries.firstOrNull { it.name == name } }
            ?: Filter.ALL
        adapter = RowsAdapter()
        binding.unifiedList.layoutManager = LinearLayoutManager(this)
        binding.unifiedList.adapter = adapter
        binding.unifiedBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.unifiedStremio.setOnClickListener {
            startActivity(android.content.Intent(this, com.beswatch.app.ui.stremio.StremioAddonsActivity::class.java))
        }
        binding.unifiedAdd.setOnClickListener { openEditor(null, null) }
        Filter.entries.forEach { kind ->
            binding.unifiedFilters.addView(chip(kind.title).apply {
                setOnClickListener {
                    if (filter != kind) {
                        filter = kind
                        render()
                        binding.unifiedList.scrollToPosition(0)
                    }
                }
            })
        }
        binding.unifiedFilterBar.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) arrangeFilterBar(right - left)
        }
        render()
        if (!binding.root.isInTouchMode) {
            binding.unifiedFilters.getChildAt(filter.ordinal).requestFocus()
        }
        val draft = savedInstanceState?.getBundle(KEY_EDITOR)
        if (draft != null) {
            val rowKey = draft.getString("rowKey")
            val row = adapter.rows.firstOrNull { it.key == rowKey }
            val origin = draft.getString("originKey")?.let {
                FocusTarget(it, draft.getInt("originAction"), draft.getInt("originIndex"))
            }
            if (rowKey == null || row != null) openEditor(row, origin, draft = draft)
        } else if (savedInstanceState == null) {
            intent.getStringExtra(EXTRA_URL)?.takeIf { it.isNotBlank() }?.let { openEditor(null, null, it) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_FILTER, filter.name)
        editorState?.let { editor ->
            outState.putBundle(KEY_EDITOR, Bundle().apply {
                putString("rowKey", editor.rowKey)
                putString("name", editor.panel.unifiedEditName.text.toString())
                putString("url", editor.panel.unifiedEditUrl.text.toString())
                putStringArrayList("categories", ArrayList(editor.categories.map { it.name }))
                editor.origin?.let {
                    putString("originKey", it.key)
                    putInt("originAction", it.action)
                    putInt("originIndex", it.index)
                }
            })
        }
        super.onSaveInstanceState(outState)
    }

    private fun arrangeFilterBar(width: Int) {
        val bar = binding.unifiedFilterBar
        val narrow = width in 1 until dp(520)
        val orientation = if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (bar.orientation == orientation) return
        bar.orientation = orientation
        binding.unifiedFiltersScroll.layoutParams =
            (binding.unifiedFiltersScroll.layoutParams as LinearLayout.LayoutParams).apply {
                this.width = if (narrow) ViewGroup.LayoutParams.MATCH_PARENT else 0
                weight = if (narrow) 0f else 1f
            }
        binding.unifiedCount.layoutParams = (binding.unifiedCount.layoutParams as LinearLayout.LayoutParams).apply {
            marginStart = if (narrow) 0 else dp(8)
            topMargin = if (narrow) dp(4) else 0
            gravity = if (narrow) Gravity.END else Gravity.CENTER_VERTICAL
        }
    }

    private fun render() {
        val confirmed = filmStore.read().filter {
            it.filmMatchVerified && (it.playbackTechnicallyConfirmed || it.playbackUserConfirmed)
        }.groupingBy { it.providerId }.eachCount()
        val siteSources = siteStore.read()
        val sites = siteSources.map { site ->
            val providerCount = confirmed[site.providerId] ?: 0
            val genericLabel = if (genericAnalysisPermission().isPermitted(site)) {
                genericStatusLabel(genericReports[site.sourceId]?.status)
            } else {
                discovery(site.discoveryCapability != SiteDiscoveryCapability.UNSUPPORTED)
            }
            Row(
                HomeSource(site.sourceId, site.baseUrl, HomeProvider.WEB),
                name(site.siteName, addressHost(site.baseUrl)), site.enabled, site.contentCategories,
                genericLabel,
                if (providerCount > 0) getString(R.string.unified_copy_playback_content_verified, providerCount)
                else getString(R.string.unified_copy_playback_not_verified),
                site = site,
            )
        }
        val legacySources = runCatching { legacyStore.read() }.getOrElse {
            status(R.string.registry_read_error)
            emptyList()
        }
        val legacy = LegacyWebSourceDeduplicator.withoutSiteDuplicates(siteSources, legacySources).map { registered ->
            val source = registered.source
            val catalogue = when {
                source.provider == HomeProvider.WEB -> discovery(registered.web?.canAutoSearch == true)
                SourceCardText.kind(registered) != null -> getString(R.string.unified_copy_analysis_failed)
                registered.count != null -> getString(R.string.unified_copy_analyzed)
                else -> getString(R.string.unified_copy_unanalyzed)
            }
            Row(source, name(registered.displayName, SourceCardText.title(this, source)),
                registered.enabled, registered.categories, catalogue,
                getString(R.string.unified_copy_playback_not_verified), legacy = registered)
        }

        val all = sites + legacy
        val shown = all.filter(::matches)
        adapter.submit(shown)
        binding.unifiedEmpty.isVisible = shown.isEmpty()
        binding.unifiedCount.text = getString(R.string.unified_copy_count, shown.size, all.size)
        Filter.entries.forEachIndexed { index, kind ->
            binding.unifiedFilters.getChildAt(index).isSelected = filter == kind
        }
    }

    private fun matches(row: Row): Boolean = when (filter) {
        Filter.ALL -> true
        Filter.MOVIE -> ContentCategory.MOVIE in row.categories
        Filter.SERIES -> ContentCategory.TV_SERIES in row.categories
        Filter.VIDEO -> ContentCategory.VIDEO in row.categories
        Filter.ENABLED -> row.enabled
        Filter.DISABLED -> !row.enabled
    }

    private fun genericStatusLabel(status: GenericAnalysisStatus?): String =
        getString(genericStatusLabelRes(status))

    private fun genericStatusLabelRes(status: GenericAnalysisStatus?): Int = when (status) {
        null, GenericAnalysisStatus.SAVED, GenericAnalysisStatus.PENDING_ANALYSIS ->
            R.string.unified_copy_generic_pending
        GenericAnalysisStatus.CATALOG_FOUND -> R.string.unified_copy_generic_catalog
        GenericAnalysisStatus.CONTENT_CANDIDATE -> R.string.unified_copy_generic_content
        GenericAnalysisStatus.MEDIA_CANDIDATE, GenericAnalysisStatus.PLAYBACK_UNVERIFIED ->
            R.string.unified_copy_generic_media
        GenericAnalysisStatus.AMBIGUOUS -> R.string.unified_copy_generic_ambiguous
        GenericAnalysisStatus.UNSUPPORTED -> R.string.unified_copy_generic_unsupported
        GenericAnalysisStatus.UNREACHABLE -> R.string.unified_copy_generic_unreachable
        GenericAnalysisStatus.PERMISSION_DENIED -> R.string.unified_copy_generic_permission_denied
        GenericAnalysisStatus.PARSE_ERROR -> R.string.unified_copy_generic_parse_error
    }

    private inner class RowsAdapter : RecyclerView.Adapter<RowsAdapter.Holder>() {
        var rows = emptyList<Row>()
            private set

        fun submit(next: List<Row>) {
            if (rows == next) return
            rows = next
            notifyDataSetChanged()
        }

        inner class Holder(val card: ItemSourceRegistryBinding) : RecyclerView.ViewHolder(card.root) {
            init {
                card.root.isFocusable = true
                card.root.setOnFocusChangeListener { _, focused -> card.root.isSelected = focused }
                val config = resources.configuration
                val shortTv = (config.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION &&
                    config.screenHeightDp <= 600
                val vertical = dp(if (shortTv) 6 else 8)
                card.root.minimumHeight = dp(if (shortTv) 60 else 64)
                card.root.setPaddingRelative(card.root.paddingStart, vertical, card.root.paddingEnd, vertical)
                if (shortTv) {
                    card.sourceTitle.textSize = 16f
                    card.sourceHost.textSize = 12f
                    card.sourceStatus.textSize = 12f
                    listOf(card.sourceTitle, card.sourceHost, card.sourceStatus).forEach { it.includeFontPadding = false }
                }
                card.sourceStatus.layoutParams = (card.sourceStatus.layoutParams as LinearLayout.LayoutParams).apply {
                    topMargin = dp(2)
                }
                card.sourceStatus.ellipsize = TextUtils.TruncateAt.END
                card.sourceError.isVisible = false
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemSourceRegistryBinding.inflate(layoutInflater, parent, false))

        override fun getItemCount(): Int = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            val card = holder.card
            val contentCount = row.legacy?.count?.let { getString(R.string.unified_copy_count_content, it) }
            val summary = listOfNotNull(state(row), categories(row.categories), contentCount, row.discovery, row.playback).joinToString(" · ")
            card.root.tag = row.key
            card.root.isSelected = card.root.hasFocus()
            card.root.contentDescription = "${row.name} · $summary"
            card.sourceBadge.text = SourceCardText.badge(this@UnifiedSourcesActivity, row.source)
            card.sourceBadge.setBackgroundResource(SourceCardText.badgeBackground(row.source))
            card.sourceBadge.setTextColor(getColor(SourceCardText.badgeColor(row.source)))
            card.sourceTitle.text = row.name
            card.sourceHost.text = addressHost(row.source.url)
            card.sourceStatus.text = summary
            card.sourceOpen.isVisible = row.supportsContent
            card.sourceMore.contentDescription = getString(R.string.source_management_more_actions, row.name)
            card.root.setOnClickListener { openDetails(row, holder.target(R.id.sourceCard)) }
            card.sourceMore.setOnClickListener { openMenu(row, card.sourceMore, holder.target(R.id.sourceMore)) }
            card.sourceOpen.setOnClickListener { openContent(row) }
        }

        private fun Holder.target(action: Int) =
            FocusTarget(card.root.tag as String, action, bindingAdapterPosition.coerceAtLeast(0))
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || dialog != null) return super.dispatchKeyEvent(event)
        if (event.keyCode !in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) return super.dispatchKeyEvent(event)
        focusEpoch++
        val list = binding.unifiedList
        val item = list.findFocus()?.let(list::findContainingItemView)
        if (item != null) {
            val focus = list.findFocus()
            val position = list.getChildAdapterPosition(item)
            if (position !in adapter.rows.indices) return super.dispatchKeyEvent(event)
            val actions = listOfNotNull(item, item.findViewById<View>(R.id.sourceOpen).takeIf { it.isShown },
                item.findViewById<View>(R.id.sourceMore))
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val step = if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                    actions.getOrNull(actions.indexOf(focus) + step)?.requestFocus()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    val step = if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                    val target = adapter.rows.getOrNull(position + step)
                    if (target != null) {
                        restoreFocus(FocusTarget(target.key, focus?.id ?: R.id.sourceCard, position + step))
                    } else if (step < 0) binding.unifiedFilters.getChildAt(filter.ordinal).requestFocus()
                    return true
                }
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && binding.unifiedFilters.hasFocus()) {
            val position = (list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition().coerceAtLeast(0)
            adapter.rows.getOrNull(position)?.let {
                restoreFocus(FocusTarget(it.key, R.id.sourceCard, position))
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun restoreFocus(target: FocusTarget?) {
        if (binding.root.isInTouchMode || dialog != null || isFinishing || isDestroyed) return
        if (target == null) {
            binding.unifiedAdd.requestFocus()
            return
        }
        val index = adapter.rows.indexOfFirst { it.key == target.key }.takeIf { it >= 0 }
            ?: target.index.coerceAtMost(adapter.rows.lastIndex)
        if (index < 0) {
            binding.unifiedFilters.getChildAt(filter.ordinal).requestFocus()
            return
        }
        val list = binding.unifiedList
        val epoch = focusEpoch
        fun attempt() {
            if (epoch != focusEpoch || dialog != null || isFinishing || isDestroyed) return
            val item = list.findViewHolderForAdapterPosition(index)?.itemView ?: return
            val action = item.findViewById<View>(target.action)?.takeIf { it.isShown } ?: item
            action.requestFocus()
        }
        if (!list.hasPendingAdapterUpdates() && list.findViewHolderForAdapterPosition(index) != null) attempt()
        else {
            list.scrollToPosition(index)
            list.doOnNextLayout { attempt() }
        }
    }

    private fun openMenu(row: Row, anchor: View, origin: FocusTarget) {
        val panel = DialogSourceMenuBinding.inflate(layoutInflater)
        panel.sourceMenuTitle.text = getString(R.string.unified_copy_menu)
        panel.sourceMenuToggle.setText(if (row.enabled) R.string.unified_copy_disable else R.string.unified_copy_enable)
        panel.sourceMenuRemove.setText(R.string.unified_copy_remove)
        panel.sourceMenuRemove.setTextColor(getColor(R.color.source_management_badge_m3u_text))
        val adapter = webAdapter(row)
        val genericSite = row.site?.takeIf { genericAnalysisPermission().isPermitted(it) }
        panel.sourceMenuReanalyze.isVisible = row.supportsAnalysis || adapter != null || genericSite != null
        if (genericSite != null) {
            panel.sourceMenuReanalyze.setText(R.string.unified_copy_analyze_generic)
        } else if (adapter != null) {
            panel.sourceMenuReanalyze.setText(R.string.unified_copy_check)
        }
        val edit = Button(this).apply {
            setText(R.string.unified_copy_edit)
            setTextColor(getColor(R.color.source_management_text_primary))
            setBackgroundResource(R.drawable.source_menu_row_background)
            setPaddingRelative(dp(14), 0, dp(14), 0)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            isAllCaps = false
            minimumHeight = resources.getDimensionPixelSize(R.dimen.source_menu_row_height)
            textSize = 15f
        }
        panel.root.addView(edit, panel.root.indexOfChild(panel.sourceMenuToggle), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = resources.getDimensionPixelSize(R.dimen.source_menu_gap)
        })
        val wrapper = ScrollView(this).apply { addView(panel.root) }
        val menu = newDialog(wrapper)
        panel.sourceMenuReanalyze.setOnClickListener {
            menu.dismiss()
            when {
                genericSite != null -> analyzeGeneric(row, genericSite, origin)
                adapter != null -> checkConnection(row, adapter)
                else -> analyze(row, origin)
            }
        }
        panel.sourceMenuDetails.setOnClickListener {
            closeForNext(menu)
            openDetails(row, origin.copy(action = R.id.sourceCard))
        }
        edit.setOnClickListener {
            closeForNext(menu)
            openEditor(row, origin)
        }
        panel.sourceMenuToggle.setOnClickListener {
            closeForNext(menu)
            val result = row.site?.let { siteStore.setEnabled(it.sourceId, !row.enabled) }
                ?: legacyStore.setEnabled(row.key, !row.enabled)
            status(if (result.isSuccess) R.string.registry_saved else R.string.registry_write_error)
            render()
            restoreFocus(origin)
        }
        panel.sourceMenuRemove.setOnClickListener {
            closeForNext(menu)
            confirmRemove(row, origin)
        }
        showDialog(menu, origin, panel.sourceMenuReanalyze.takeIf { it.visibility == View.VISIBLE } ?: panel.sourceMenuDetails) {
            val maxWidth = resources.getDimensionPixelSize(R.dimen.source_menu_width)
            val width = minOf(maxWidth, (viewportWidth() - dp(24)).coerceAtLeast(1))
            val heightLimit = (binding.root.height.takeIf { it > 0 }
                ?: dp(resources.configuration.screenHeightDp)).minus(dp(24)).coerceAtLeast(1)
            wrapper.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightLimit, View.MeasureSpec.AT_MOST))
            val height = wrapper.measuredHeight.coerceIn(1, heightLimit)
            val rootY = IntArray(2).also(binding.root::getLocationOnScreen)[1]
            val anchorY = IntArray(2).also(anchor::getLocationOnScreen)[1] - rootY
            val top = (if (anchorY + anchor.height + height <= binding.root.height) anchorY + anchor.height
                else anchorY - height).coerceIn(dp(8), (binding.root.height - height - dp(8)).coerceAtLeast(dp(8)))
            window?.setGravity(Gravity.TOP or Gravity.END)
            window?.let { menuWindow ->
                menuWindow.attributes = menuWindow.attributes.apply {
                    x = dp(16)
                    y = top
                }
            }
            window?.setLayout(width, height)
        }
    }

    private fun openDetails(row: Row, origin: FocusTarget) {
        val panel = DialogSourceDetailsBinding.inflate(layoutInflater)
        panel.sourceDetailsTitle.text = row.name
        panel.sourceDetailsDescription.text = categories(row.categories)
        panel.sourceDetailsState.text = state(row)
        panel.sourceDetailsState.setBackgroundResource(if (row.enabled) R.drawable.source_badge_tilvids else R.drawable.source_badge_disabled)
        panel.sourceDetailsState.setTextColor(getColor(if (row.enabled) R.color.source_management_enabled else R.color.source_management_text_tertiary))
        panel.sourceDetailsTypeValue.text = SourceCardText.title(this, row.source)
        val scheme = runCatching { URI(row.source.url).scheme }.getOrNull()
        panel.sourceDetailsAddressValue.text =
            scheme?.let { "$it://" }.orEmpty() + SourceCardText.detailsAddress(row.source)
        panel.sourceDetailsCountValue.text = row.legacy?.let { SourceCardText.countValue(this, it) } ?: "—"
        panel.sourceDetailsAnalysisValue.text = row.discovery
        panel.sourceDetailsPlaybackValue.text = row.playback
        val error = row.legacy?.let { SourceCardText.error(this, it) }
        panel.sourceDetailsErrorRow.isVisible = error != null
        panel.sourceDetailsErrorValue.text = error
        val lastCheck = if (row.source.provider == HomeProvider.WEB) healthStore.forSource(row.key) else null
        panel.sourceDetailsLastCheckRow.isVisible = lastCheck != null
        if (lastCheck != null) {
            val time = DateFormat.getTimeFormat(this).format(Date(lastCheck.checkedAt))
            panel.sourceDetailsLastCheckValue.text = getString(
                R.string.source_management_last_check_value,
                time,
                getString(healthLabel(lastCheck.health)),
            )
        }
        panel.sourceDetailsNote.setText(R.string.unified_copy_playback_note)
        panel.sourceDetailsOpen.isVisible = row.supportsContent
        val genericSite = row.site?.takeIf { genericAnalysisPermission().isPermitted(it) }
        panel.sourceDetailsRefresh.isVisible = row.supportsAnalysis || genericSite != null
        val details = newDialog(panel.root)
        panel.sourceDetailsClose.setOnClickListener { details.dismiss() }
        panel.sourceDetailsOpen.setOnClickListener { details.dismiss(); openContent(row) }
        panel.sourceDetailsRefresh.setOnClickListener {
            details.dismiss()
            if (genericSite != null) analyzeGeneric(row, genericSite, origin) else analyze(row, origin)
        }
        showDialog(details, origin, panel.sourceDetailsClose) {
            val width = viewportWidth()
            val narrow = width < dp(520)
            window?.setGravity(if (narrow) Gravity.FILL else Gravity.END)
            window?.setLayout(if (narrow) -1 else minOf(width - dp(24),
                resources.getDimensionPixelSize(R.dimen.source_details_width)), -1)
        }
    }

    private fun contentIntent(row: Row): Intent? = when (row.source.provider) {
        HomeProvider.ARCHIVE -> ArchiveCatalogActivity.intent(this)
        HomeProvider.M3U, HomeProvider.HLS, HomeProvider.TILVIDS -> SourceResultsActivity.intent(this, row.source.url)
        HomeProvider.WEB -> null
    }

    private fun openContent(row: Row) {
        contentIntent(row)?.let(::startActivity)
    }

    private fun webAdapter(row: Row): WebDiscoveryAdapter? {
        if (row.source.provider != HomeProvider.WEB || !WebSourcePolicy.automaticHostAllowed(row.source.url)) return null
        val host = addressHost(row.source.url)
        val provider = row.site?.let { WebProviders.byId(it.providerId) }
            ?: WebProviders.all.firstOrNull { profile -> profile.pageHosts.any { it.equals(host, true) } }
        return SiteDiscoveryAdapters.all.firstOrNull { it.id == provider?.discoveryAdapterId }
    }

    private fun checkConnection(row: Row, adapter: WebDiscoveryAdapter) {
        if (check?.isActive == true) return
        val target = WebDiscoverySource(row.key, row.name, row.source.url, WebSourceSupport(adapterId = adapter.id))
        if (adapter.allowedHosts(target).none { it.equals(addressHost(row.source.url), ignoreCase = true) }) return
        status(R.string.unified_copy_check_running)
        check = lifecycleScope.launch {
            val result = try {
                checkSite(adapter, target)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                WebHealth.UNREACHABLE
            }
            healthStore.record(row.key, result)
            status(when (result) {
                WebHealth.REACHABLE -> R.string.unified_copy_check_reachable
                WebHealth.BLOCKED -> R.string.unified_copy_check_blocked
                WebHealth.UNREACHABLE -> R.string.unified_copy_check_unreachable
            })
        }
    }

    private fun analyze(row: Row, origin: FocusTarget) {
        if (!row.supportsAnalysis || check?.isActive == true) return
        status(R.string.registry_analyzing)
        check = lifecycleScope.launch {
            val result = try {
                legacyStore.analyzed(row.key, row.source.revision, analyzeSource(row.source))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                legacyStore.analyzed(row.key, row.source.revision, null, (failure as? ArchiveFailure)?.kind?.name ?: "NETWORK")
                Result.failure(failure)
            }
            val previous = focusedTarget()
            status(if (result.isSuccess) R.string.registry_saved else R.string.registry_analysis_error)
            render()
            if (previous != null) restoreFocus(previous)
            else if (binding.root.findFocus() == null) restoreFocus(origin)
        }
    }

    /**
     * User-initiated generic analysis for an explicitly permitted profile-less WEB source. The
     * result is in-memory status only: it never creates a FilmSource and never marks playback
     * verified.
     */
    private fun analyzeGeneric(row: Row, site: SiteSource, origin: FocusTarget) {
        if (check?.isActive == true || genericJob?.isActive == true) return
        status(R.string.registry_analyzing)
        genericJob = lifecycleScope.launch {
            val previous = focusedTarget()
            val report = try {
                analyzeGenericSite(site)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                GenericAnalysisReport(
                    status = GenericAnalysisStatus.UNREACHABLE,
                    siteSourceId = site.sourceId,
                    siteName = site.siteName,
                    reason = "Analiz tamamlanamadı.",
                )
            }
            if (isFinishing || isDestroyed) return@launch
            genericReports[site.sourceId] = report
            val completed = report.status in setOf(
                GenericAnalysisStatus.CONTENT_CANDIDATE,
                GenericAnalysisStatus.MEDIA_CANDIDATE,
                GenericAnalysisStatus.CATALOG_FOUND,
            )
            status(
                if (completed) {
                    getString(R.string.unified_copy_generic_analysis_done)
                } else {
                    getString(
                        R.string.unified_copy_generic_analysis_failed,
                        getString(genericStatusLabelRes(report.status)),
                    )
                },
            )
            render()
            restoreFocus(previous ?: origin)
        }
    }

    private fun focusedTarget(): FocusTarget? {
        val list = binding.unifiedList
        val focus = list.findFocus() ?: return null
        val card = list.findContainingItemView(focus) ?: return null
        val key = card.tag as? String ?: return null
        return FocusTarget(key, focus.id, list.getChildAdapterPosition(card).coerceAtLeast(0))
    }

    private fun confirmRemove(row: Row, origin: FocusTarget) {
        val confirmation = AlertDialog.Builder(this)
            .setTitle(R.string.unified_copy_remove)
            .setMessage(getString(R.string.unified_copy_remove_message, row.name))
            .setNegativeButton(R.string.unified_copy_cancel, null)
            .setPositiveButton(R.string.unified_copy_remove, null)
            .create()
        showDialog(confirmation, origin, null) {
            confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus()
            confirmation.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                setTextColor(getColor(R.color.source_management_badge_m3u_text))
                setOnClickListener {
                    val result = row.site?.let { siteStore.delete(it.sourceId) } ?: legacyStore.remove(row.key)
                    if (result.isSuccess) {
                        closeForNext(confirmation)
                        status(R.string.registry_saved)
                        render()
                        restoreFocus(origin)
                    } else confirmation.setMessage(getString(R.string.registry_write_error))
                }
            }
        }
    }

    private fun openEditor(existing: Row?, origin: FocusTarget?, initialUrl: String? = null, draft: Bundle? = null) {
        if (dialog != null || isFinishing || isDestroyed) return
        val panel = DialogUnifiedSourceEditBinding.inflate(layoutInflater)
        panel.unifiedEditTitle.setText(if (existing == null) R.string.unified_copy_add_title else R.string.unified_copy_edit_title)
        panel.unifiedEditConfirm.setText(if (existing == null) R.string.unified_copy_add_confirm else R.string.unified_copy_save)
        panel.unifiedEditName.setText(draft?.getString("name") ?: existing?.name.orEmpty())
        panel.unifiedEditUrl.setText(draft?.getString("url") ?: existing?.source?.url ?: initialUrl.orEmpty())
        panel.unifiedEditUrl.isEnabled = existing?.legacy == null
        val storedCategories = draft?.getStringArrayList("categories")
        val chosen = (if (storedCategories == null) existing?.categories.orEmpty()
            else ContentCategory.entries.filter { it.name in storedCategories }).toMutableSet()
        ContentCategory.entries.forEach { category ->
            panel.unifiedEditCategories.addView(chip(categoryLabel(category)).apply {
                isSelected = category in chosen
                setOnClickListener {
                    if (!chosen.add(category)) chosen.remove(category)
                    isSelected = category in chosen
                }
            })
        }
        val editor = newDialog(panel.root)
        editor.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        editorState = EditorState(panel, chosen, existing?.key, origin)
        panel.unifiedEditCancel.setOnClickListener { editor.dismiss() }
        panel.unifiedEditClose.setOnClickListener { editor.dismiss() }
        panel.unifiedEditUrl.setOnEditorActionListener { _, action, _ ->
            if (action != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false
            hideEditorKeyboard(panel)
            true
        }
        panel.unifiedEditConfirm.setOnClickListener {
            hideEditorKeyboard(panel)
            panel.unifiedEditStatus.isVisible = true
            val name = panel.unifiedEditName.text.toString().trim()
            val rawUrl = WebSourcePolicy.normalizeUserUrl(panel.unifiedEditUrl.text.toString())
            val categorySnapshot = chosen.toSet()
            val validation = when {
                name.isEmpty() || name.length > 120 -> R.string.unified_copy_name_required
                existing?.legacy == null && WebSourcePolicy.validHttpsUrl(rawUrl) == null -> R.string.unified_copy_url_required
                categorySnapshot.isEmpty() -> R.string.unified_copy_categories_required
                else -> null
            }
            if (validation != null) {
                panel.unifiedEditStatus.setText(validation)
                return@setOnClickListener
            }
            if (existing?.legacy != null) {
                val result = legacyStore.setPresentation(existing.key, name, categorySnapshot)
                if (result.isSuccess) completeEdit(editor, origin) else panel.unifiedEditStatus.setText(R.string.registry_write_error)
                return@setOnClickListener
            }
            panel.unifiedEditStatus.setText(R.string.unified_copy_detecting)
            panel.unifiedEditProgress.isVisible = true
            panel.unifiedEditConfirm.isEnabled = false
            editorJob = lifecycleScope.launch {
                val kind = try {
                    detectSource(rawUrl)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    DetectedSourceKind.UNKNOWN
                }
                if (!editor.isShowing || dialog !== editor) return@launch
                val error = saveDetected(existing?.site, kind, rawUrl, name, categorySnapshot)
                if (error == null) completeEdit(editor, origin)
                else {
                    panel.unifiedEditStatus.setText(error)
                    panel.unifiedEditProgress.isVisible = false
                    panel.unifiedEditConfirm.isEnabled = true
                }
            }
        }
        showDialog(editor, origin, panel.unifiedEditName, onClose = {
            editorState = null
            editorJob?.cancel()
            editorJob = null
        }) {
            window?.setGravity(Gravity.CENTER)
            val width = minOf((viewportWidth() - dp(24)).coerceAtLeast(1),
                resources.getDimensionPixelSize(R.dimen.source_dialog_width))
            if (width >= dp(360)) {
                listOf(panel.unifiedEditCancel, panel.unifiedEditConfirm).forEach { button ->
                    button.layoutParams = (button.layoutParams as LinearLayout.LayoutParams).apply {
                        this.width = ViewGroup.LayoutParams.WRAP_CONTENT
                        weight = 0f
                    }
                }
            }
            window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun hideEditorKeyboard(panel: DialogUnifiedSourceEditBinding) {
        getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(panel.root.windowToken, 0)
    }

    private fun saveDetected(existing: SiteSource?, kind: DetectedSourceKind, url: String, name: String,
        categories: Set<ContentCategory>): Int? {
        if (existing != null && kind != DetectedSourceKind.WEB) return R.string.unified_copy_type_change
        val saved = when (kind) {
            DetectedSourceKind.WEB -> SiteSourceFactory.fromUrl(url).mapCatching { parsed ->
                val same = existing?.takeIf { it.sourceId == parsed.sourceId } ?: parsed
                siteStore.upsert(same.copy(siteName = name, contentCategories = categories,
                    enabled = existing?.enabled ?: same.enabled), replacingId = existing?.sourceId).getOrThrow()
            }
            DetectedSourceKind.M3U, DetectedSourceKind.HLS, DetectedSourceKind.ARCHIVE -> {
                val source = HomeSources.fromUrl(url)?.takeIf { it.provider != HomeProvider.WEB }
                    ?: return R.string.unified_copy_unknown
                legacyStore.confirmUnanalyzed(source, name, categories)
            }
            DetectedSourceKind.UNKNOWN -> return R.string.unified_copy_unknown
        }
        return if (saved.isSuccess) null else R.string.registry_write_error
    }

    private fun completeEdit(editor: Dialog, origin: FocusTarget?) {
        closeForNext(editor)
        editorState = null
        editorJob = null
        status(R.string.registry_saved)
        render()
        restoreFocus(origin)
    }

    private fun newDialog(content: View): Dialog = Dialog(this).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(content)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window?.setDimAmount(0.54f)
        setCanceledOnTouchOutside(true)
    }

    private fun showDialog(window: Dialog, origin: FocusTarget?, initial: View?,
        onClose: () -> Unit = {}, configure: Dialog.() -> Unit) {
        if (dialog != null || isFinishing || isDestroyed) return
        dialog = window
        window.setOnDismissListener {
            if (dialog === window) dialog = null
            onClose()
            restoreFocus(origin)
        }
        window.show()
        window.configure()
        if (!binding.root.isInTouchMode) initial?.requestFocus()
    }

    private fun closeForNext(window: Dialog) {
        window.setOnDismissListener(null)
        dialog = null
        window.dismiss()
    }

    override fun onDestroy() {
        dialog?.setOnDismissListener(null)
        dialog?.dismiss()
        super.onDestroy()
    }

    private fun chip(label: Int): Button = Button(this).apply {
        setText(label)
        applyTmdbBrowseFilterStyle()
        layoutParams = LinearLayout.LayoutParams(-2, resources.getDimensionPixelSize(R.dimen.tmdb_browse_filter_height)).apply {
            marginEnd = resources.getDimensionPixelSize(R.dimen.tmdb_browse_filter_gap)
        }
    }

    private fun status(textRes: Int) = binding.unifiedStatus.setText(textRes)

    private fun status(text: CharSequence) = binding.unifiedStatus.setText(text)

    private fun state(row: Row) = getString(if (row.enabled) R.string.unified_copy_enabled else R.string.unified_copy_disabled)

    private fun healthLabel(health: WebHealth): Int = when (health) {
        WebHealth.REACHABLE -> R.string.source_management_health_reachable
        WebHealth.BLOCKED -> R.string.source_management_health_blocked
        WebHealth.UNREACHABLE -> R.string.source_management_health_unreachable
    }

    private fun discovery(supported: Boolean) =
        getString(if (supported) R.string.unified_copy_discovery else R.string.unified_copy_no_discovery)

    private fun categories(values: Set<ContentCategory>): String =
        ContentCategory.entries.filter { it in values }.joinToString(" · ") { getString(categoryLabel(it)) }
            .ifBlank { getString(R.string.unified_copy_missing_category) }

    private fun categoryLabel(category: ContentCategory): Int = when (category) {
        ContentCategory.MOVIE -> R.string.unified_copy_movie
        ContentCategory.TV_SERIES -> R.string.unified_copy_series_category
        ContentCategory.VIDEO -> R.string.unified_copy_video
    }

    private fun addressHost(url: String) = runCatching { URI(url).host }.getOrNull() ?: "—"

    private fun name(raw: String?, fallback: String) =
        raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) } ?: fallback

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun viewportWidth(): Int = binding.root.width.takeIf { it > 0 }
        ?: dp(resources.configuration.screenWidthDp).takeIf { it > 0 }
        ?: resources.displayMetrics.widthPixels

    companion object {
        private const val KEY_FILTER = "unified.sources.filter"
        private const val KEY_EDITOR = "unified.sources.editor"
        const val EXTRA_URL = "source.registry.url"
        fun intent(context: Context, prefillUrl: String? = null): Intent =
            Intent(context, UnifiedSourcesActivity::class.java).putExtra(EXTRA_URL, prefillUrl)
    }
}
