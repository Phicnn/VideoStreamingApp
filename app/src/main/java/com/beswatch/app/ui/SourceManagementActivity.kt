package com.beswatch.app.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.RegisteredSource
import com.beswatch.app.data.catalog.SourceAnalyzer
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.databinding.ActivitySourceManagementBinding
import com.beswatch.app.databinding.DialogSourceAddBinding
import com.beswatch.app.databinding.DialogSourceDetailsBinding
import com.beswatch.app.databinding.DialogSourceMenuBinding
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Kaynaklar: the source registry list, its overflow menu and the add/details modals.
 *
 * All registry/analysis behaviour of the previous full-screen form is preserved; only the
 * presentation changed (cards + dialogs). Playback is never reported as verified.
 */
open class SourceManagementActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySourceManagementBinding
    private val registry by lazy { createRegistry() }
    private var request: Job? = null
    private var generation = 0
    private var candidate: Candidate? = null
    private var readable = false
    private var running = false
    private var removeDialog: AlertDialog? = null
    private var addDialog: Dialog? = null
    private var addBinding: DialogSourceAddBinding? = null
    private var menuDialog: Dialog? = null
    private var menuRow: RegisteredSource? = null
    private var detailsDialog: Dialog? = null
    private var detailsRow: RegisteredSource? = null
    private var adapter: SourceRegistryAdapter? = null
    private var filter = SourceFilter.ALL
    private var expectedType = ExpectedSourceType.AUTO
    private var draft = ""
    private var visibleRows: List<RegisteredSource> = emptyList()
    private var pendingFocus: FocusTarget? = null
    private var pendingFocusEpoch = -1
    private var focusEpoch = 0
    private var focusBeforeDialog: View? = null
    private var restoreMenuFocus = true
    private var pendingInitialFocus = false
    private var stopping = false
    // Recreated (rotation/process) UI state: scroll, focus, and the dialog that was open.
    private var pendingRecreationRestore = false
    private var restoreDialog: String? = null
    private var restoreDialogKey: String? = null
    private var restoreScroll = 0
    private var restoreFocusKey: String? = null
    private var restoreFocusAction = 0
    private var removeRowKey: String? = null
    private var recreationCaptured = false
    private val retryAt = mutableMapOf<String, Long>()

    private data class FocusTarget(val key: String, val action: Int, val index: Int)

    private data class Candidate(val source: HomeSource, val count: Int?, val web: WebSourceSupport?)

    private enum class SourceFilter {
        ALL, ENABLED, DISABLED;

        fun accepts(row: RegisteredSource) = when (this) {
            ALL -> true
            ENABLED -> row.enabled
            DISABLED -> !row.enabled
        }
    }

    /** Expected-type hint only: the actual provider still comes from [HomeSources.fromUrl]. */
    private enum class ExpectedSourceType {
        AUTO, M3U, HLS, ARCHIVE;

        fun matches(source: HomeSource) = when (this) {
            AUTO -> true
            M3U -> source.provider == HomeProvider.M3U
            HLS -> source.provider == HomeProvider.HLS
            ARCHIVE -> source.provider == HomeProvider.ARCHIVE
        }
    }

    protected open fun createRegistry() = SourceRegistryStore(this)
    protected open suspend fun analyze(source: HomeSource) = SourceAnalyzer().analyze(source)
    protected open suspend fun health(source: HomeSource) = SourceAnalyzer().health(source)
    protected open fun openCatalogue(source: HomeSource): Intent? = when (source.provider) {
        HomeProvider.ARCHIVE -> ArchiveCatalogActivity.intent(this)
        // M3U/HLS/Tilvids reuse the existing source-results catalogue screen.
        HomeProvider.TILVIDS, HomeProvider.M3U, HomeProvider.HLS -> SourceResultsActivity.intent(this, source.url)
        HomeProvider.WEB -> null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySourceManagementBinding.inflate(layoutInflater)
        setContentView(binding.root)
        draft = savedInstanceState?.getString("draft") ?: intent.getStringExtra(EXTRA_URL).orEmpty()
        filter = SourceFilter.values().getOrNull(savedInstanceState?.getInt("filter") ?: 0) ?: SourceFilter.ALL
        expectedType = ExpectedSourceType.values().getOrNull(savedInstanceState?.getInt("expectedType") ?: 0) ?: ExpectedSourceType.AUTO
        savedInstanceState?.getBundle("cooldowns")?.let { saved -> saved.keySet().forEach { retryAt[it] = saved.getLong(it) } }
        restoreScroll = savedInstanceState?.getInt("restoreScroll", 0) ?: 0
        restoreDialog = savedInstanceState?.getString("restoreDialog")
        restoreDialogKey = savedInstanceState?.getString("restoreDialogKey")
        restoreFocusKey = savedInstanceState?.getString("restoreFocusKey")
        restoreFocusAction = savedInstanceState?.getInt("restoreFocusAction", 0) ?: 0
        pendingRecreationRestore = savedInstanceState != null &&
            (restoreDialog != null || restoreScroll > 0 || restoreFocusKey != null)
        adapter = SourceRegistryAdapter(::openContent, ::showMenu)
        binding.sourceRegistryList.layoutManager = LinearLayoutManager(this)
        binding.sourceRegistryList.adapter = adapter
        binding.sourceRegistryBack.setOnClickListener { finish() }
        binding.sourceRegistryAdd.setOnClickListener { openAddDialog() }
        binding.sourceRegistrySearch?.setOnClickListener {
            startActivity(com.beswatch.app.ui.catalog.SourceSearchActivity.intent(this))
        }
        binding.sourceRegistryRetry.setOnClickListener { renderRegistry() }
        binding.sourceFilterAll.setOnClickListener { selectFilter(SourceFilter.ALL) }
        binding.sourceFilterEnabled.setOnClickListener { selectFilter(SourceFilter.ENABLED) }
        binding.sourceFilterDisabled.setOnClickListener { selectFilter(SourceFilter.DISABLED) }
        pendingInitialFocus = savedInstanceState == null
        // Remote-first: put the D-pad on the first card (or the add action) once laid out.
        if (savedInstanceState == null) binding.root.post { if (!binding.root.isInTouchMode) focusInitial() }
    }

    override fun onResume() {
        super.onResume()
        stopping = false
        recreationCaptured = false
        renderRegistry()
    }

    private fun current(value: Int) = value == generation && !isFinishing && !isDestroyed &&
        lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun selectFilter(next: SourceFilter) {
        if (filter == next) return
        filter = next
        renderRegistry()
    }

    // ---------------------------------------------------------------- list

    private fun updateFilterCounts(rows: List<RegisteredSource>) {
        binding.sourceFilterAll.text = getString(R.string.source_management_filter_all, rows.size)
        binding.sourceFilterEnabled.text = getString(R.string.source_management_filter_enabled, rows.count { it.enabled })
        binding.sourceFilterDisabled.text = getString(R.string.source_management_filter_disabled, rows.count { !it.enabled })
        binding.sourceFilterAll.isSelected = filter == SourceFilter.ALL
        binding.sourceFilterEnabled.isSelected = filter == SourceFilter.ENABLED
        binding.sourceFilterDisabled.isSelected = filter == SourceFilter.DISABLED
    }

    private fun renderRegistry(restore: FocusTarget? = null) {
        val previous = focusedTarget()
        // A queued card restore only survives while the user has not interacted since it was queued.
        val pending = pendingFocus?.takeIf { pendingFocusEpoch == focusEpoch }
        pendingFocus = null
        pendingFocusEpoch = -1
        val target = restore ?: pending ?: previous
        val rows = try {
            registry.read()
        } catch (_: Exception) {
            readable = false
            cancelAnalysis()
            visibleRows = emptyList()
            adapter?.submit(emptyList())
            binding.sourceRegistryEmpty.isVisible = false
            binding.sourceRegistryAdd.isEnabled = false
            binding.sourceRegistryRetry.isVisible = true
            binding.sourceRegistryStatus.setText(R.string.registry_read_error)
            updateFilterCounts(emptyList())
            return
        }
        readable = true
        binding.sourceRegistryAdd.isEnabled = true
        binding.sourceRegistryRetry.isVisible = false
        updateFilterCounts(rows)
        visibleRows = rows.filter { filter.accepts(it) }
        adapter?.submit(visibleRows)
        binding.sourceRegistryEmpty.isVisible = visibleRows.isEmpty()
        if (target != null) focusCard(target)
        else if (pendingInitialFocus) {
            pendingInitialFocus = false
            focusInitial()
        }
        if (pendingRecreationRestore) applyRecreationRestore()
    }

    /** Restores scroll, card focus and the dialog that was open before a rotation/recreation. */
    private fun applyRecreationRestore() {
        pendingRecreationRestore = false
        if (stopping || isFinishing || isDestroyed) return
        val scroll = restoreScroll
        val key = restoreFocusKey
        val action = restoreFocusAction.takeIf { it != 0 } ?: R.id.sourceMore
        val dialog = restoreDialog
        val dialogKey = restoreDialogKey
        restoreScroll = 0
        restoreFocusKey = null
        restoreFocusAction = 0
        restoreDialog = null
        restoreDialogKey = null
        (binding.sourceRegistryList.layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(scroll.coerceAtLeast(0), 0)
        if (dialog == null) {
            val focusIndex = key?.let { wanted -> visibleRows.indexOfFirst { it.source.key == wanted } } ?: -1
            if (key != null && focusIndex >= 0) {
                focusCard(FocusTarget(key, action, focusIndex))
                // The list may lay out after the first post; make the exact action the final owner.
                binding.sourceRegistryList.post {
                    if (stopping || isFinishing || isDestroyed) return@post
                    val holder = binding.sourceRegistryList.findViewHolderForAdapterPosition(focusIndex)
                    holder?.itemView?.findViewById<View>(action)?.requestFocus()
                }
            }
            return
        }
        binding.root.post {
            if (stopping || isFinishing || isDestroyed) return@post
            if (dialog == "add") {
                openAddDialog(keepExpectedType = true)
                return@post
            }
            val row = visibleRows.firstOrNull { it.source.key == dialogKey } ?: return@post
            when (dialog) {
                "menu" -> showMenu(row, binding.sourceRegistryAdd)
                "details" -> openDetails(row)
                "remove" -> confirmRemoval(row)
            }
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val vertical = event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN ||
            event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP
        if (!vertical) return super.dispatchKeyEvent(event)
        // Vertical D-pad movement is owned here: the default focus search cannot reach the cards reliably.
        if (event.action == android.view.KeyEvent.ACTION_DOWN) return true
        if (event.action != android.view.KeyEvent.ACTION_UP) return super.dispatchKeyEvent(event)
        val delta = if (event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1
        val focused = binding.root.findFocus()
        val filters = setOf(
            binding.sourceFilterAll,
            binding.sourceFilterEnabled,
            binding.sourceFilterDisabled,
        )
        val header = setOfNotNull(
            binding.sourceRegistryBack,
            binding.sourceRegistrySearch,
            binding.sourceRegistryAdd,
            binding.sourceFilterAll,
            binding.sourceFilterEnabled,
            binding.sourceFilterDisabled,
        )
        if (delta < 0 && focused in filters) {
            binding.sourceRegistrySearch?.requestFocus()
            return true
        }
        if (delta > 0 && focused in header) {
            focusFirstCard()
            return true
        }
        if (!binding.root.isInTouchMode && moveBetweenCards(delta)) return true
        if (binding.root.isInTouchMode) {
            // The first D-pad press only leaves touch mode; park focus on the first card afterwards.
            binding.root.postDelayed({
                if (!binding.root.isInTouchMode && !stopping && focusedTarget() == null) focusFirstCard()
            }, 220)
        }
        return focused in header
    }

    /** Focuses the first card action without depending on the focus epoch or touch mode. */
    private fun focusFirstCard() {
        if (visibleRows.isEmpty()) {
            binding.sourceRegistryAdd.requestFocus()
            return
        }
        binding.sourceRegistryList.scrollToPosition(0)
        binding.sourceRegistryList.post {
            val holder = binding.sourceRegistryList.findViewHolderForAdapterPosition(0)
            val target = holder?.itemView?.findViewById<View>(R.id.sourceOpen)
            if (target != null && target.isAttachedToWindow) target.requestFocus()
            else binding.sourceRegistryAdd.requestFocus()
        }
    }

    private fun moveBetweenCards(delta: Int): Boolean {
        val target = focusedTarget() ?: return false
        val index = visibleRows.indexOfFirst { it.source.key == target.key }.takeIf { it >= 0 } ?: return false
        val next = index + delta
        if (next in visibleRows.indices) {
            focusCard(FocusTarget(visibleRows[next].source.key, target.action, next))
            return true
        }
        if (delta < 0) {
            binding.sourceFilterAll.requestFocus()
            return true
        }
        return true
    }

    private fun focusedTarget(): FocusTarget? {
        if (binding.root.isInTouchMode) return null
        val focused = binding.root.findFocus() ?: return null
        val item = binding.sourceRegistryList.findContainingItemView(focused) ?: return null
        val key = item.tag as? String ?: return null
        return FocusTarget(key, focused.id, binding.sourceRegistryList.getChildAdapterPosition(item))
    }

    private fun rememberFocus(target: FocusTarget) {
        pendingFocus = target
        pendingFocusEpoch = focusEpoch
    }

    private fun focusInitial() {
        if (binding.root.isInTouchMode) return
        val first = visibleRows.firstOrNull()
        if (first != null) focusCard(FocusTarget(first.source.key, R.id.sourceOpen, 0))
        else binding.sourceRegistryAdd.requestFocus()
    }

    /** Scrolls the target card into view and focuses the requested action. */
    private fun focusCard(target: FocusTarget) {
        if (binding.root.isInTouchMode || stopping || addDialog != null || menuDialog != null || detailsDialog != null) return
        val rows = visibleRows
        if (rows.isEmpty()) {
            binding.sourceRegistryAdd.requestFocus()
            return
        }
        val index = rows.indexOfFirst { it.source.key == target.key }.takeIf { it >= 0 }
            ?: target.index.coerceIn(0, rows.lastIndex)
        val epoch = focusEpoch
        binding.sourceRegistryList.scrollToPosition(index)
        binding.sourceRegistryList.requestLayout()
        val attempt = {
            val holder = binding.sourceRegistryList.findViewHolderForAdapterPosition(index)
            val view = holder?.itemView?.findViewById<View>(target.action) ?: holder?.itemView
            if (view != null && view.isAttachedToWindow) view.requestFocus() else false
        }
        binding.sourceRegistryList.post {
            if (focusEpoch != epoch || stopping || isFinishing || isDestroyed) return@post
            if (!attempt()) binding.sourceRegistryList.post { if (focusEpoch == epoch && !stopping) attempt() }
        }
    }

    private fun restoreActivityFocus() {
        val target = focusBeforeDialog
        focusBeforeDialog = null
        if (stopping) return
        binding.root.post {
            if (stopping || isFinishing || isDestroyed) return@post
            val view = if (target != null && target.isAttachedToWindow && target.visibility == View.VISIBLE) {
                target
            } else {
                binding.sourceRegistryAdd
            }
            if (binding.root.isInTouchMode) view.requestFocusFromTouch() else view.requestFocus()
        }
    }

    // ---------------------------------------------------------------- analysis

    private fun cancelAnalysis() {
        generation++
        request?.cancel()
        request = null
        candidate = null
        running = false
        addBinding?.let {
            it.sourceAddConfirm.isVisible = false
            it.sourceAddProgress.isVisible = false
            it.sourceAddAnalyze.isEnabled = readable
        }
        binding.sourceRegistryProgress.isVisible = false
        binding.sourceRegistryAdd.isEnabled = readable
    }

    private fun analyzeDraft() {
        val add = addBinding ?: return
        if (running || !readable) return
        val source = HomeSources.fromUrl(add.sourceAddUrl.text.toString())
        if (source == null) {
            add.sourceAddStatus.setText(R.string.registry_unsupported)
            return
        }
        if (!expectedType.matches(source)) {
            add.sourceAddStatus.setText(R.string.source_management_add_type_mismatch)
            return
        }
        val rows = try {
            registry.read()
        } catch (_: Exception) {
            add.sourceAddStatus.setText(R.string.registry_read_error)
            renderRegistry()
            return
        }
        if (rows.size >= HomeSources.MAX_SOURCES || rows.any { it.source.key == source.key }) {
            add.sourceAddStatus.setText(R.string.registry_duplicate_limit)
            return
        }
        if (source.provider == HomeProvider.WEB) {
            // No adapter exists in Stage 2: save without any HTTP request and without a catalogue count.
            cancelAnalysis()
            candidate = Candidate(source, null, WebSourceSupport.adapterless())
            add.sourceAddProgress.isVisible = false
            add.sourceAddAnalyze.isEnabled = readable
            add.sourceAddConfirm.isVisible = true
            add.sourceAddStatus.setText(R.string.source_management_add_web_ready)
            return
        }
        startAnalysis(source, null)
    }

    private fun startAnalysis(source: HomeSource, existing: RegisteredSource?) {
        if (running || !current(generation)) return
        if (source.provider == HomeProvider.WEB) {
            // WEB has no catalogue analysis; adapterless re-analysis must not create an HTTP request.
            binding.sourceRegistryStatus.setText(R.string.source_management_web_no_analysis)
            renderRegistry()
            return
        }
        if (SystemClock.elapsedRealtime() < (retryAt[source.key] ?: 0)) {
            val target = if (existing == null) addBinding?.sourceAddStatus else binding.sourceRegistryStatus
            target?.setText(R.string.source_rate_limit)
            return
        }
        cancelAnalysis()
        running = true
        candidate = null
        addBinding?.let {
            it.sourceAddAnalyze.isEnabled = false
            it.sourceAddProgress.isVisible = existing == null
        }
        binding.sourceRegistryProgress.isVisible = existing != null
        val analyzing = getString(R.string.registry_analyzing) + " · " + source.label
        if (existing == null) addBinding?.sourceAddStatus?.text = analyzing
        else binding.sourceRegistryStatus.text = analyzing
        val version = generation
        request = lifecycleScope.launch {
            try {
                val count = analyze(source)
                if (!current(version)) return@launch
                require(count in 0..2000)
                running = false
                binding.sourceRegistryProgress.isVisible = false
                addBinding?.sourceAddAnalyze?.isEnabled = readable
                if (existing == null) {
                    candidate = Candidate(source, count, null)
                    addBinding?.let {
                        it.sourceAddProgress.isVisible = false
                        it.sourceAddConfirm.isVisible = true
                        it.sourceAddStatus.text = getString(R.string.registry_result, source.label, count)
                    }
                } else {
                    val result = registry.analyzed(source.key, source.revision, count)
                    binding.sourceRegistryStatus.setText(if (result.isSuccess) R.string.registry_saved else R.string.registry_write_error)
                    renderRegistry()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (!current(version)) return@launch
                running = false
                binding.sourceRegistryProgress.isVisible = false
                addBinding?.let {
                    it.sourceAddProgress.isVisible = false
                    it.sourceAddAnalyze.isEnabled = readable
                }
                val archiveFailure = failure as? ArchiveFailure
                val kind = archiveFailure?.kind
                if (kind == ArchiveErrorKind.RATE_LIMIT) {
                    retryAt[source.key] = SystemClock.elapsedRealtime() + ((archiveFailure?.retryAfterSeconds ?: 30) * 1000)
                }
                val recorded = existing?.let { registry.analyzed(source.key, source.revision, null, kind?.name ?: "NETWORK") }
                val message = if (recorded?.isFailure == true) getString(R.string.registry_write_error)
                    else getString(R.string.registry_analysis_error) + "\n" + SourceHealthText.reason(this@SourceManagementActivity, kind)
                if (existing == null) addBinding?.sourceAddStatus?.text = message
                else binding.sourceRegistryStatus.text = message
                if (existing != null) renderRegistry()
            }
        }
    }

    private fun confirmDraft() {
        val found = candidate ?: return
        if (!current(generation) || running) return
        val add = addBinding ?: return
        val saved = when {
            found.web != null -> registry.confirmWeb(found.source, found.web)
            found.count != null -> registry.confirm(found.source, found.count)
            else -> Result.failure<Unit>(IllegalStateException("Missing source analysis result"))
        }
        if (saved.isSuccess) {
            cancelAnalysis()
            dismissAddDialog()
            binding.sourceRegistryStatus.setText(R.string.registry_saved)
            renderRegistry()
        } else {
            add.sourceAddStatus.setText(R.string.registry_write_error)
        }
    }

    // ---------------------------------------------------------------- add dialog

    private fun openAddDialog(keepExpectedType: Boolean = false) {
        if (addDialog != null || running) return
        if (!readable) {
            binding.sourceRegistryStatus.setText(R.string.registry_read_error)
            return
        }
        focusBeforeDialog = binding.root.findFocus() ?: binding.sourceRegistryAdd
        if (!keepExpectedType) expectedType = ExpectedSourceType.AUTO
        val add = DialogSourceAddBinding.inflate(layoutInflater)
        addBinding = add
        add.sourceAddUrl.setText(draft)
        add.sourceAddUrl.setSelection(add.sourceAddUrl.length())
        add.sourceAddUrl.doAfterTextChanged { editable ->
            draft = editable?.toString().orEmpty()
            cancelAnalysis()
            add.sourceAddStatus.text = ""
        }
        renderTypeChips(add)
        add.sourceAddTypeAuto.setOnClickListener { selectExpectedType(ExpectedSourceType.AUTO) }
        add.sourceAddTypeM3u.setOnClickListener { selectExpectedType(ExpectedSourceType.M3U) }
        add.sourceAddTypeHls.setOnClickListener { selectExpectedType(ExpectedSourceType.HLS) }
        add.sourceAddTypeArchive.setOnClickListener { selectExpectedType(ExpectedSourceType.ARCHIVE) }
        add.sourceAddClose.setOnClickListener { dismissAddDialog() }
        add.sourceAddCancel.setOnClickListener { dismissAddDialog() }
        add.sourceAddAnalyze.setOnClickListener { analyzeDraft() }
        add.sourceAddConfirm.setOnClickListener { confirmDraft() }
        val dialog = Dialog(this)
        dialog.setContentView(add.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setDimAmount(0.72f)
        dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener {
            sizeAddWindow()
            add.sourceAddAnalyze.post {
                if (draft.isBlank()) add.sourceAddUrl.requestFocus() else add.sourceAddAnalyze.requestFocus()
            }
        }
        dialog.setOnDismissListener {
            addDialog = null
            addBinding = null
            cancelAnalysis()
            restoreActivityFocus()
        }
        addDialog = dialog
        dialog.show()
    }

    private fun renderTypeChips(add: DialogSourceAddBinding) {
        val chips = listOf(
            Triple(ExpectedSourceType.AUTO, add.sourceAddTypeAuto, R.string.source_management_add_auto),
            Triple(ExpectedSourceType.M3U, add.sourceAddTypeM3u, R.string.source_management_add_m3u),
            Triple(ExpectedSourceType.HLS, add.sourceAddTypeHls, R.string.source_management_add_hls),
            Triple(ExpectedSourceType.ARCHIVE, add.sourceAddTypeArchive, R.string.source_management_add_archive)
        )
        chips.forEach { (type, button, label) ->
            button.isSelected = type == expectedType
            button.text = if (type == expectedType) getString(R.string.source_management_add_selected, getString(label))
                else getString(label)
        }
    }

    private fun selectExpectedType(type: ExpectedSourceType) {
        if (expectedType == type) return
        expectedType = type
        addBinding?.let { renderTypeChips(it) }
        cancelAnalysis()
        addBinding?.sourceAddStatus?.text = ""
    }

    private fun sizeAddWindow() {
        val add = addBinding ?: return
        val metrics = resources.displayMetrics
        val maxWidth = (metrics.widthPixels * 0.92f).roundToInt()
        val maxHeight = (metrics.heightPixels * 0.94f).roundToInt()
        val width = resources.getDimensionPixelSize(R.dimen.source_dialog_width).coerceAtMost(maxWidth).coerceAtLeast(1)
        add.root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST)
        )
        addDialog?.window?.setLayout(width, add.root.measuredHeight.coerceAtMost(maxHeight))
    }

    private fun dismissAddDialog() {
        addDialog?.dismiss()
    }

    // ---------------------------------------------------------------- overflow menu

    private fun showMenu(row: RegisteredSource, anchor: View) {
        if (menuDialog != null) return
        menuRow = row
        focusBeforeDialog = anchor
        restoreMenuFocus = true
        val menu = DialogSourceMenuBinding.inflate(layoutInflater)
        menu.sourceMenuTitle.text = SourceCardText.menuTitle(this, row.source)
        menu.sourceMenuToggle.setText(if (row.enabled) R.string.source_management_menu_disable else R.string.source_management_menu_enable)
        menu.sourceMenuReanalyze.setOnClickListener {
            dismissMenu(restore = false)
            rememberFocus(FocusTarget(row.source.key, R.id.sourceMore, 0))
            startAnalysis(row.source, row)
        }
        menu.sourceMenuDetails.setOnClickListener {
            dismissMenu(restore = false)
            openDetails(row)
        }
        menu.sourceMenuToggle.setOnClickListener {
            dismissMenu(restore = false)
            toggle(row)
        }
        menu.sourceMenuRemove.setOnClickListener {
            dismissMenu(restore = false)
            confirmRemoval(row)
        }
        val dialog = Dialog(this)
        dialog.setContentView(menu.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setDimAmount(0.45f)
        dialog.window?.setGravity(Gravity.END or Gravity.CENTER_VERTICAL)
        dialog.setOnShowListener {
            val metrics = resources.displayMetrics
            val width = resources.getDimensionPixelSize(R.dimen.source_menu_width)
                .coerceAtMost((metrics.widthPixels * 0.9f).roundToInt()).coerceAtLeast(1)
            dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            menu.sourceMenuReanalyze.requestFocus()
        }
        dialog.setOnDismissListener {
            menuDialog = null
            val source = menuRow
            menuRow = null
            if (restoreMenuFocus && !stopping && source != null) {
                focusCard(FocusTarget(source.source.key, R.id.sourceMore, 0))
            }
            restoreMenuFocus = true
        }
        menuDialog = dialog
        dialog.show()
    }

    private fun dismissMenu(restore: Boolean) {
        restoreMenuFocus = restore
        menuDialog?.dismiss()
    }

    private fun toggle(row: RegisteredSource) {
        if (registry.setEnabled(row.source.key, !row.enabled).isFailure) {
            binding.sourceRegistryStatus.setText(R.string.registry_write_error)
        }
        renderRegistry(FocusTarget(row.source.key, R.id.sourceMore, 0))
    }

    // ---------------------------------------------------------------- details panel

    private fun openDetails(row: RegisteredSource) {
        if (detailsDialog != null) return
        detailsRow = row
        val details = DialogSourceDetailsBinding.inflate(layoutInflater)
        details.sourceDetailsTitle.text = SourceCardText.title(this, row.source)
        details.sourceDetailsDescription.setText(SourceCardText.descriptionRes(row.source))
        details.sourceDetailsState.text = SourceCardText.state(this, row)
        details.sourceDetailsState.setBackgroundResource(
            if (row.enabled) R.drawable.source_badge_tilvids else R.drawable.source_badge_disabled
        )
        details.sourceDetailsState.setTextColor(getColor(
            if (row.enabled) R.color.source_management_enabled else R.color.source_management_text_tertiary
        ))
        details.sourceDetailsTypeValue.text = SourceCardText.title(this, row.source)
        details.sourceDetailsAddressValue.text = SourceCardText.detailsAddress(row.source)
        details.sourceDetailsCountValue.text = SourceCardText.countValue(this, row)
        details.sourceDetailsAnalysisValue.text = SourceCardText.analysisValue(this, row)
        details.sourceDetailsPlaybackValue.setText(R.string.source_management_playback_unverified)
        val kind = SourceCardText.kind(row)
        details.sourceDetailsErrorRow.isVisible = kind != null
        if (kind != null) {
            details.sourceDetailsErrorValue.text = getString(
                R.string.source_management_details_error_value, SourceHealthText.reason(this, kind), kind.name
            )
        }
        details.sourceDetailsClose.setOnClickListener { dismissDetails() }
        details.sourceDetailsOpen.setOnClickListener {
            dismissDetails()
            openContent(row)
        }
        details.sourceDetailsRefresh.setOnClickListener {
            dismissDetails()
            rememberFocus(FocusTarget(row.source.key, R.id.sourceMore, 0))
            startAnalysis(row.source, row)
        }
        val dialog = Dialog(this)
        dialog.setContentView(details.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setDimAmount(0.72f)
        dialog.window?.setGravity(Gravity.END)
        dialog.setOnShowListener {
            val metrics = resources.displayMetrics
            val width = resources.getDimensionPixelSize(R.dimen.source_details_width)
                .coerceAtMost((metrics.widthPixels * 0.95f).roundToInt()).coerceAtLeast(1)
            dialog.window?.setLayout(width, ViewGroup.LayoutParams.MATCH_PARENT)
            details.sourceDetailsClose.requestFocus()
        }
        dialog.setOnDismissListener {
            detailsDialog = null
            val source = detailsRow
            detailsRow = null
            if (!stopping && source != null) focusCard(FocusTarget(source.source.key, R.id.sourceMore, 0))
        }
        detailsDialog = dialog
        dialog.show()
    }

    private fun dismissDetails() {
        detailsDialog?.dismiss()
    }

    private fun openContent(row: RegisteredSource) {
        openCatalogue(row.source)?.let(::startActivity)
    }

    // ---------------------------------------------------------------- removal

    private fun confirmRemoval(row: RegisteredSource) {
        if (removeDialog != null || !current(generation)) return
        val index = visibleRows.indexOfFirst { it.source.key == row.source.key }.coerceAtLeast(0)
        var handled = false
        val dialog = AlertDialog.Builder(this).setTitle(R.string.registry_remove)
            .setMessage(getString(R.string.registry_remove_message, row.source.label))
            .setNegativeButton(R.string.registry_cancel, null)
            .setPositiveButton(R.string.registry_remove, null).create()
        removeDialog = dialog
        removeRowKey = row.source.key
        dialog.setOnDismissListener {
            removeDialog = null
            removeRowKey = null
            if (!handled && !stopping) focusCard(FocusTarget(row.source.key, R.id.sourceMore, index))
        }
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (!current(generation)) return@setOnClickListener
            if (registry.remove(row.source.key).isSuccess) {
                handled = true
                dialog.dismiss()
                renderRegistry(FocusTarget(row.source.key, R.id.sourceMore, index))
            } else {
                dialog.setMessage(getString(R.string.registry_write_error))
            }
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onUserInteraction() {
        focusEpoch++
        super.onUserInteraction()
    }

    private fun captureRecreationState() {
        if (recreationCaptured) return
        recreationCaptured = true
        restoreScroll = (binding.sourceRegistryList.layoutManager as? LinearLayoutManager)
            ?.findFirstVisibleItemPosition()?.coerceAtLeast(0) ?: 0
        focusedTarget()?.let {
            restoreFocusKey = it.key
            restoreFocusAction = it.action
        }
        when {
            addDialog != null -> restoreDialog = "add"
            menuDialog != null -> {
                restoreDialog = "menu"
                restoreDialogKey = menuRow?.source?.key
            }
            detailsDialog != null -> {
                restoreDialog = "details"
                restoreDialogKey = detailsRow?.source?.key
            }
            removeDialog != null -> {
                restoreDialog = "remove"
                restoreDialogKey = removeRowKey
            }
        }
    }

    override fun onPause() {
        // Capture before onStop dismisses the dialogs; onSaveInstanceState may run afterwards.
        captureRecreationState()
        super.onPause()
    }

    override fun onStop() {
        stopping = true
        val interrupted = running || candidate != null
        cancelAnalysis()
        if (interrupted) binding.sourceRegistryStatus.setText(R.string.registry_interrupted)
        addDialog?.dismiss()
        menuDialog?.dismiss()
        detailsDialog?.dismiss()
        removeDialog?.dismiss()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        addBinding?.sourceAddUrl?.text?.toString()?.let { draft = it }
        captureRecreationState()
        outState.putString("draft", draft)
        outState.putInt("filter", filter.ordinal)
        outState.putInt("expectedType", expectedType.ordinal)
        outState.putBundle("cooldowns", Bundle().apply { retryAt.forEach { (key, time) -> putLong(key, time) } })
        outState.putInt("restoreScroll", restoreScroll)
        restoreFocusKey?.let { outState.putString("restoreFocusKey", it) }
        outState.putInt("restoreFocusAction", restoreFocusAction)
        restoreDialog?.let { outState.putString("restoreDialog", it) }
        restoreDialogKey?.let { outState.putString("restoreDialogKey", it) }
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val EXTRA_URL = "source.registry.url"
        fun intent(context: Context, url: String? = null) = Intent(context, SourceManagementActivity::class.java).apply {
            if (url != null) putExtra(EXTRA_URL, url)
        }
    }
}
