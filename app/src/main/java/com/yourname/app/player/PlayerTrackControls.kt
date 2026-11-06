package com.yourname.app.player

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
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionView
import com.yourname.app.R

/** Session-only choices in a focusable player-anchored popup; no playback or preference writes. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class PlayerTrackControls(private val button: View, private val menuVisibility: (Boolean) -> Unit = {},
    private val restoreControls: () -> Unit) {
    private var player: Player? = null
    private var popup: TrackPopup? = null
    private var rows: LinearLayout? = null
    private var stage: Int? = null
    private var epoch = 0
    private val listener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) { refresh() }
        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) { refresh() }
    }

    init { button.isEnabled = false; button.setOnClickListener { showOptions() } }

    fun attach(value: Player?) {
        epoch++
        dismiss()
        player?.removeListener(listener)
        player = value
        value?.addListener(listener)
        refresh()
    }

    fun dismiss() { epoch++; popup?.close() }

    private fun refresh() {
        epoch++
        dismiss()
        button.isEnabled = player?.let { availableTypes(it).isNotEmpty() } == true
    }

    internal fun availableTypes(instance: Player): List<Int> {
        if (!instance.isCommandAvailable(Player.COMMAND_GET_TRACKS) ||
            !instance.isCommandAvailable(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS)) return emptyList()
        return listOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT).filter { type ->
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
        stage = null
        rows?.removeAllViews()
        availableTypes(instance).forEach { type ->
            rows?.addView(row(title(type)).apply { setOnClickListener { showTracks(instance, type) } })
        }
        updatePopup()
    }

    private fun showTracks(instance: Player, type: Int) {
        if (player !== instance || type !in availableTypes(instance) || popup == null) return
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
        val selection = TrackSelectionView(button.context).apply {
            setShowDisableOption(type == C.TRACK_TYPE_TEXT)
            init(groups, type in parameters.disabledTrackTypes, parameters.overrides, null) selectionChanged@ { disabled, overrides ->
                if (popup !== window || !applySelection(instance, tracks, version, type, disabled, overrides)) return@selectionChanged
                window.close()
                // A synchronous onTracksChanged may already have closed the old window.
                if (player === instance) restoreFocus(version)
            }
        }
        styleRows(selection)
        rows?.addView(selection)
        updatePopup()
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
        val selection = if (stage != null) content.getChildAt(1) as? ViewGroup else null
        val firstTrack = selection?.let { group -> (0 until group.childCount).map(group::getChildAt)
            .firstOrNull { it.visibility == View.VISIBLE && it.isEnabled && it.isFocusable } }
        (firstTrack ?: content.getChildAt(0))?.requestFocus()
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
            if (isShowing && stage != null) showCategories() else super.dismiss()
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
