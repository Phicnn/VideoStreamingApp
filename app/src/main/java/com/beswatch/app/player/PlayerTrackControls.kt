package com.beswatch.app.player

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CheckedTextView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionView
import com.beswatch.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class ExternalSubtitleActions(val scope: CoroutineScope,
    val search: suspend () -> List<ExternalSubtitle>?, val select: suspend (ExternalSubtitle) -> Boolean)

/** Session-only choices in a focusable player-anchored popup; no playback or preference writes. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class PlayerTrackControls(private val button: View,
    private val subtitleUi: SubtitleUiActions? = null,
    private val menuVisibility: (Boolean) -> Unit = {},
    private val restoreControls: () -> Unit) {
    private var player: Player? = null
    private var externalSubtitles: ExternalSubtitleActions? = null
    private var popup: TrackPopup? = null
    private var rows: LinearLayout? = null
    private var stage: Int? = null
    private var externalPage = false
    private var externalRequest: Job? = null
    private var suppressRefresh = false
    private var epoch = 0
    private val listener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) { refresh() }
        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) { refresh() }
    }

    init { button.isEnabled = false; button.setOnClickListener { showOptions() } }

    fun attach(value: Player?, subtitles: ExternalSubtitleActions? = null) {
        epoch++
        dismiss()
        player?.removeListener(listener)
        player = value
        externalSubtitles = subtitles
        value?.addListener(listener)
        refresh()
    }

    fun dismiss() { epoch++; popup?.close() }

    val isOpen: Boolean get() = popup != null

    private fun refresh() {
        if (suppressRefresh) return
        val instance = player
        if (instance != null && externalPage && canSearch(instance)) return
        if (popup != null) dismiss()
        button.isEnabled = instance?.let { availableTypes(it).isNotEmpty() } == true
    }

    private fun canSearch(instance: Player) = externalSubtitles != null &&
        instance.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM)

    internal fun availableTypes(instance: Player): List<Int> {
        if (!instance.isCommandAvailable(Player.COMMAND_GET_TRACKS) ||
            !instance.isCommandAvailable(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS)) return emptyList()
        return listOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT).filter { type ->
            type == C.TRACK_TYPE_TEXT && canSearch(instance) ||
                instance.currentTracks.groups.any { it.type == type && (0 until it.length).any(it::isTrackSupported) }
        }
    }

    private fun title(type: Int) = button.context.getString(when (type) {
        C.TRACK_TYPE_VIDEO -> R.string.player_track_quality
        C.TRACK_TYPE_AUDIO -> R.string.player_track_audio
        else -> R.string.player_track_subtitles
    })

    private fun host(): View {
        var current: View? = button
        while (current != null) {
            if (current is PlayerView) return current
            current = current.parent as? View
        }
        return button.rootView
    }

    private fun showOptions() {
        val instance = player ?: return
        if (popup != null || availableTypes(instance).isEmpty() || !button.isAttachedToWindow) return
        val host = host()
        val version = epoch
        val content = LinearLayout(button.context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(button.context).apply {
            isFillViewport = false
            addView(content, ViewGroup.LayoutParams(-1, -2))
        }
        rows = content
        val window = TrackPopup(scroll)
        popup = window
        val resize = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) dismiss()
        }
        host.addOnLayoutChangeListener(resize)
        window.setOnDismissListener {
            host.removeOnLayoutChangeListener(resize)
            if (popup !== window) return@setOnDismissListener
            leaveExternalPage()
            popup = null; rows = null; stage = null
            menuVisibility(false)
            if (epoch == version) restoreFocus(version)
        }
        window.setTouchInterceptor { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE || (event.action == MotionEvent.ACTION_DOWN &&
                    (event.x < 0 || event.y < 0 || event.x >= scroll.width || event.y >= scroll.height))) {
                window.close(); true
            } else false
        }
        menuVisibility(true)
        showCategories()
        val bounds = popupBounds(scroll, host)
        window.width = bounds.width(); window.height = bounds.height()
        val anchor = popupAnchor(host)
        val origin = IntArray(2); anchor.getLocationOnScreen(origin)
        window.showAsDropDown(anchor, bounds.left - origin[0], bounds.top - origin[1] - anchor.height, Gravity.LEFT)
        focusFirst()
    }

    private fun showCategories() {
        val instance = player ?: return
        leaveExternalPage()
        stage = null
        rows?.removeAllViews()
        availableTypes(instance).forEach { type ->
            rows?.addView(row(title(type)).apply { setOnClickListener { showTracks(instance, type) } })
        }
        updatePopup()
    }

    private fun showTracks(instance: Player, type: Int) {
        if (player !== instance || type !in availableTypes(instance) || popup == null) return
        if (type == C.TRACK_TYPE_TEXT) {
            showSubtitlePanel(instance)
            return
        }
        leaveExternalPage()
        val window = popup ?: return
        val version = epoch
        val tracks = instance.currentTracks
        val groups = tracks.groups.filter { it.type == type && (0 until it.length).any(it::isTrackSupported) }
        val parameters = instance.trackSelectionParameters
        stage = type
        rows?.removeAllViews()
        rows?.addView(row(button.context.getString(R.string.player_track_back, title(type))).apply {
            contentDescription = button.context.getString(R.string.archive_back) + ": " + title(type)
            setOnClickListener { showCategories() }
        })
        if (groups.isNotEmpty()) {
            val selection = TrackSelectionView(button.context).apply {
                init(groups, type in parameters.disabledTrackTypes, parameters.overrides, null) selectionChanged@ { disabled, overrides ->
                    if (popup !== window || !applySelection(instance, tracks, version, type, disabled, overrides)) return@selectionChanged
                    window.close()
                    // A synchronous onTracksChanged may already have closed the old window.
                    if (player === instance) restoreFocus(version)
                }
            }
            styleRows(selection)
            rows?.addView(selection)
        }
        updatePopup()
    }

    // ---------------------------------------------------------------- subtitle panel

    private fun showSubtitlePanel(instance: Player, status: Int? = null) {
        if (player !== instance || popup == null) return
        leaveExternalPage()
        stage = C.TRACK_TYPE_TEXT
        val tracks = instance.currentTracks
        val parameters = instance.trackSelectionParameters
        val disabled = C.TRACK_TYPE_TEXT in parameters.disabledTrackTypes
        val externalId = subtitleUi?.externalTrackId()
        val externalLabel = subtitleUi?.selectedExternalLabel()?.takeIf { it.isNotBlank() }
        val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && (0 until it.length).any(it::isTrackSupported) }
        val externalGroup = groups.firstOrNull { group -> (0 until group.length).any { group.getTrackFormat(it).id == externalId } }
        val activeOverride = parameters.overrides.values.firstOrNull { it.mediaTrackGroup.type == C.TRACK_TYPE_TEXT }
        val externalSelected = externalGroup != null &&
            activeOverride?.mediaTrackGroup?.id == externalGroup.mediaTrackGroup.id
        rows?.removeAllViews()
        rows?.addView(row(button.context.getString(R.string.player_track_back, title(C.TRACK_TYPE_TEXT))).apply {
            contentDescription = button.context.getString(R.string.archive_back) + ": " + title(C.TRACK_TYPE_TEXT)
            setOnClickListener { showCategories() }
        })
        status?.let {
            rows?.addView(TextView(button.context).apply {
                setText(it)
                setTextColor(Color.WHITE)
                setPadding(dp(16), dp(6), dp(16), dp(6))
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            })
        }
        section(R.string.player_subtitle_section_selection)
        choice(button.context.getString(R.string.player_subtitle_off), disabled) {
            subtitleUi?.clearExternalSubtitle()
            writeSubtitleSelection(instance, disabled = true, override = null)
        }
        choice(button.context.getString(R.string.player_subtitle_auto), !disabled && activeOverride == null && externalGroup == null) {
            subtitleUi?.clearExternalSubtitle()
            writeSubtitleSelection(instance, disabled = false, override = null)
        }
        if (externalGroup != null && externalLabel != null) {
            choice(externalLabel, externalSelected) {
                writeSubtitleSelection(instance, disabled = false, override = overrideFor(externalGroup, externalId))
            }
        }
        for (group in groups) {
            if (group === externalGroup) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                val format = group.getTrackFormat(index)
                val label = listOfNotNull(
                    format.label?.takeIf { it.isNotBlank() },
                    format.language?.uppercase(),
                    format.sampleMimeType?.substringAfter('/')?.uppercase(),
                ).distinct().joinToString(" · ").ifBlank { "Altyazı ${index + 1}" }
                val selected = activeOverride?.mediaTrackGroup?.id == group.mediaTrackGroup.id &&
                    index in activeOverride.trackIndices
                choice(label, selected) {
                    writeSubtitleSelection(instance, disabled = false, override = TrackSelectionOverride(group.mediaTrackGroup, index))
                }
            }
        }
        if (canSearch(instance)) {
            rows?.addView(row(button.context.getString(R.string.player_subtitle_search)).apply {
                setOnClickListener { searchExternal(instance) }
            })
        }
        section(R.string.player_subtitle_section_size)
        segment(
            listOf(
                R.string.player_subtitle_size_small to SubtitleFontSize.SMALL,
                R.string.player_subtitle_size_medium to SubtitleFontSize.MEDIUM,
                R.string.player_subtitle_size_large to SubtitleFontSize.LARGE,
            ).map { (label, value) -> button.context.getString(label) to (subtitleUi?.fontSize == value) },
        ) { index -> subtitleUi?.setFontSize(SubtitleFontSize.values()[index]); showSubtitlePanel(instance) }
        section(R.string.player_subtitle_section_background)
        segment(
            listOf(
                R.string.player_subtitle_background_black to SubtitleBackground.BLACK,
                R.string.player_subtitle_background_transparent to SubtitleBackground.TRANSPARENT,
            ).map { (label, value) -> button.context.getString(label) to (subtitleUi?.background == value) },
        ) { index -> subtitleUi?.setBackground(SubtitleBackground.values()[index]); showSubtitlePanel(instance) }
        rows?.addView(TextView(button.context).apply {
            setText(R.string.player_subtitle_saved)
            setTextColor(Color.LTGRAY)
            textSize = 12f
            setPadding(dp(16), dp(8), dp(16), dp(8))
        })
        updatePopup()
    }

    private fun overrideFor(group: Tracks.Group, trackId: String? = null): TrackSelectionOverride {
        val index = (0 until group.length).firstOrNull {
            group.isTrackSupported(it) && (trackId == null || group.getTrackFormat(it).id == trackId)
        } ?: 0
        return TrackSelectionOverride(group.mediaTrackGroup, index)
    }

    private fun writeSubtitleSelection(instance: Player, disabled: Boolean, override: TrackSelectionOverride?) {
        suppressRefresh = true
        try {
            if (override == null) subtitleUi?.clearExternalSubtitle()
            val current = instance.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)
            override?.let(current::addOverride)
            instance.trackSelectionParameters = current.build()
        } finally {
            suppressRefresh = false
        }
        showSubtitlePanel(instance)
    }

    private fun section(label: Int) {
        rows?.addView(TextView(button.context).apply {
            setText(label)
            setTextColor(Color.LTGRAY)
            textSize = 12f
            isAllCaps = true
            letterSpacing = 0.08f
            setPadding(dp(16), dp(12), dp(16), dp(4))
            isFocusable = false
        })
    }

    private fun choice(label: String, selected: Boolean, action: () -> Unit) {
        rows?.addView(TextView(button.context).apply {
            text = if (selected) "$label  ✓" else label
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            isFocusable = true
            isClickable = true
            contentDescription = if (selected) "$label, seçili" else label
            setBackgroundResource(R.drawable.player_popup_row_background)
            setTextColor(Color.WHITE)
            minHeight = dp(44)
            setOnClickListener { action() }
        })
    }

    private fun segment(labels: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
        val context = button.context
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(4), dp(16), dp(8))
        }
        labels.forEachIndexed { index, (label, selected) ->
            container.addView(TextView(context).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                isSelected = selected
                contentDescription = if (selected) "$label, seçili" else label
                setBackgroundResource(R.drawable.player_subtitle_segment)
                setTextColor(Color.WHITE)
                minHeight = dp(44)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (index > 0) marginStart = dp(8)
                }
                setOnClickListener { onPick(index) }
            })
        }
        rows?.addView(container)
    }

    private fun leaveExternalPage() {
        externalRequest?.cancel()
        externalRequest = null
        externalPage = false
    }

    private fun showExternalPage(instance: Player, results: List<ExternalSubtitle> = emptyList(),
        status: Int? = null, busy: Boolean = false) {
        val actions = externalSubtitles ?: return
        val window = popup ?: return
        if (instance !== player || !canSearch(instance)) return
        externalPage = true
        rows?.removeAllViews()
        rows?.addView(row(button.context.getString(R.string.player_track_back, title(C.TRACK_TYPE_TEXT))).apply {
            setOnClickListener { showTracks(instance, C.TRACK_TYPE_TEXT) }
        })
        status?.let {
            rows?.addView(TextView(button.context).apply {
                setText(it)
                setTextColor(Color.WHITE)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            })
        }
        if (!busy) {
            for ((index, result) in results.withIndex()) {
                val format = if (result.mimeType == MimeTypes.TEXT_VTT) "WebVTT" else "SRT"
                val label = if (result.release.isNotBlank()) "${result.release} · $format" else "$format ${index + 1}"
                rows?.addView(row(label).apply { setOnClickListener {
                    showExternalPage(instance, status = R.string.player_external_subtitle_loading, busy = true)
                    externalRequest = actions.scope.launch {
                        val applied = try { actions.select(result) } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { false }
                        if (popup === window && externalPage) {
                            // Keep the panel open so the new file name and the appearance settings
                            // remain visible; only the result list is replaced.
                            if (applied) showSubtitlePanel(instance)
                            else showExternalPage(instance, results, R.string.player_external_subtitle_error)
                        }
                    }
                } })
            }
            rows?.addView(row(button.context.getString(R.string.player_external_subtitle_retry)).apply {
                setOnClickListener { searchExternal(instance) }
            })
        }
        updatePopup()
    }

    private fun searchExternal(instance: Player) {
        val actions = externalSubtitles ?: return
        val window = popup ?: return
        showExternalPage(instance, status = R.string.player_external_subtitle_loading, busy = true)
        externalRequest = actions.scope.launch {
            try {
                val found = actions.search()
                if (popup === window && externalPage) {
                    val status = when {
                        found == null -> R.string.player_external_subtitle_identity_unavailable
                        found.isEmpty() -> R.string.player_external_subtitle_empty
                        else -> null
                    }
                    showExternalPage(instance, found.orEmpty(), status)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (popup === window && externalPage) showExternalPage(instance, status = R.string.player_external_subtitle_error)
            }
        }
    }

    private fun row(label: String) = TextView(button.context).apply {
        text = label; textSize = 16f; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(8), dp(16), dp(8))
        isFocusable = true; isClickable = true
        styleRow(this)
    }

    private fun styleRows(view: View) {
        if (view is TextView) styleRow(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) styleRows(view.getChildAt(index))
    }

    private fun styleRow(view: TextView) {
        view.minHeight = dp(48)
        view.setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(Color.LTGRAY, Color.WHITE)))
        view.setBackgroundResource(R.drawable.player_popup_row_background)
        if (view is CheckedTextView) view.checkMarkTintList = ColorStateList.valueOf(Color.WHITE)
    }

    private fun popupBounds(content: View, host: View): Rect {
        val safe = Rect()
        host.getGlobalVisibleRect(safe)
        val display = Rect(); host.getWindowVisibleDisplayFrame(display)
        if (!display.isEmpty) safe.intersect(display)
        val location = IntArray(2); host.getLocationOnScreen(location)
        ViewCompat.getRootWindowInsets(host)?.getInsetsIgnoringVisibility(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())?.let { insets ->
            safe.intersect(location[0] + insets.left, location[1] + insets.top,
                location[0] + host.width - insets.right, location[1] + host.height - insets.bottom)
        }
        val margin = dp(8)
        safe.inset(margin, margin)
        val anchor = Rect()
        if (!button.isShown || !button.getGlobalVisibleRect(anchor) || anchor.width() < button.width) {
            val bottom = host.findViewById<View>(androidx.media3.ui.R.id.exo_bottom_bar)
            if (bottom?.isShown != true || !bottom.getGlobalVisibleRect(anchor)) anchor.set(safe.right, safe.bottom, safe.right, safe.bottom)
        }
        val width = minOf(dp(320), safe.width().coerceAtLeast(1))
        val above = anchor.top - safe.top - margin
        val maxHeight = (if (above >= dp(48)) above else safe.height()).coerceAtLeast(1)
        content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST))
        val height = content.measuredHeight.coerceIn(1, maxHeight)
        val x = (anchor.right - width).coerceIn(safe.left, (safe.right - width).coerceAtLeast(safe.left))
        val y = (anchor.top - margin - height).coerceIn(safe.top, (safe.bottom - height).coerceAtLeast(safe.top))
        return Rect(x, y, x + width, y + height)
    }

    private fun popupAnchor(host: View): View {
        val visible = Rect()
        if (button.isShown && button.getGlobalVisibleRect(visible) && visible.width() == button.width) return button
        return host.findViewById<View>(androidx.media3.ui.R.id.exo_bottom_bar)?.takeIf { it.isShown } ?: host
    }

    private fun updatePopup() {
        val window = popup ?: return
        if (window.isShowing) {
            val bounds = popupBounds(window.contentView, host())
            val anchor = popupAnchor(host())
            val origin = IntArray(2); anchor.getLocationOnScreen(origin)
            window.update(anchor, bounds.left - origin[0], bounds.top - origin[1] - anchor.height, bounds.width(), bounds.height())
            (window.contentView as ScrollView).scrollTo(0, 0)
            focusFirst()
        }
    }

    private fun focusFirst() {
        if (button.isInTouchMode) return
        val content = rows ?: return
        if (externalPage) {
            val firstAction = (1 until content.childCount).map(content::getChildAt).firstOrNull { it.isFocusable }
            (firstAction ?: content.getChildAt(0))?.requestFocus()
            return
        }
        if (stage == C.TRACK_TYPE_TEXT) {
            val firstChoice = (1 until content.childCount).map(content::getChildAt)
                .firstOrNull { it.isFocusable && it !is android.widget.CheckedTextView }
            (firstChoice ?: content.getChildAt(0))?.requestFocus()
            return
        }
        val selection = if (stage != null) content.getChildAt(1) as? ViewGroup else null
        val firstTrack = selection?.let { group -> (0 until group.childCount).map(group::getChildAt)
            .firstOrNull { it.visibility == View.VISIBLE && it.isEnabled && it.isFocusable } }
        (firstTrack ?: content.getChildAt(1)?.takeIf { stage != null && it.isFocusable } ?: content.getChildAt(0))?.requestFocus()
    }

    private fun restoreFocus(version: Int) {
        button.post {
            if (epoch == version && popup == null && button.isAttachedToWindow && button.isEnabled && button.hasWindowFocus()) {
                restoreControls()
                if (!button.isInTouchMode) {
                    if (button.isShown) button.requestFocus() else host().requestFocus()
                }
            }
        }
    }

    private inner class TrackPopup(content: View) : PopupWindow(content, 1, 1, true) {
        init {
            setBackgroundDrawable(ColorDrawable(Color.argb(220, 0, 0, 0)))
            elevation = dp(8).toFloat()
            isOutsideTouchable = true
            isClippingEnabled = true
            inputMethodMode = INPUT_METHOD_NOT_NEEDED
        }
        override fun dismiss() {
            // PopupWindow's native Back handler calls dismiss; keep the first Back inside this window.
            val instance = player
            if (isShowing && externalPage && instance != null && C.TRACK_TYPE_TEXT in availableTypes(instance)) {
                showTracks(instance, C.TRACK_TYPE_TEXT)
            } else if (isShowing && stage != null) showCategories() else super.dismiss()
        }
        fun close() { super.dismiss() }
    }

    private fun dp(value: Int) = (value * button.resources.displayMetrics.density).toInt()

    internal fun applySelection(instance: Player, tracks: Tracks, version: Int, type: Int,
        disabled: Boolean, overrides: Map<TrackGroup, TrackSelectionOverride>): Boolean {
        if (player !== instance || epoch != version || instance.currentTracks != tracks || type !in availableTypes(instance)) return false
        if (disabled && type != C.TRACK_TYPE_TEXT) return false
        val supported = tracks.groups.filter { it.type == type }
        if (overrides.values.any { override ->
            supported.none { it.mediaTrackGroup == override.mediaTrackGroup &&
                override.trackIndices.all { index -> index in 0 until it.length && it.isTrackSupported(index) } }
        }) return false
        val updated = instance.trackSelectionParameters.buildUpon().clearOverridesOfType(type)
            .setTrackTypeDisabled(type, disabled)
        overrides.values.forEach { updated.addOverride(it) }
        instance.trackSelectionParameters = updated.build()
        return true
    }

}
