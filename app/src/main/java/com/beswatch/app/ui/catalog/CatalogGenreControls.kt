package com.beswatch.app.ui.catalog

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.lifecycle.Lifecycle
import androidx.core.view.doOnNextLayout
import com.beswatch.app.R

/** Actual loaded genres, with stable focus keys shared by the compact row and its modal drawer. */
internal class CatalogGenreControls(
    private val activity: CatalogHomeActivity,
    private val scroll: HorizontalScrollView,
    private val chips: LinearLayout,
    private val overflow: Button,
    private val selected: (Int?) -> Unit,
    private val down: () -> Boolean,
) {
    data class Choice(val id: Int?, val label: String) {
        val key: String get() = PREFIX + (id?.toString() ?: "all")
    }

    private var choices = emptyList<Choice>()
    private var selectedId: Int? = null
    private var dialog: Dialog? = null
    private var dialogOptions: LinearLayout? = null
    private var restoreOnDismiss = true
    private var pendingDialogFocus: String? = null
    private var pinnedOverflow = false
    private var compact = false
    private var horizontal = false
    private var renderedHorizontal = false
    private val television: Boolean get() = activity.resources.configuration.uiMode and
        android.content.res.Configuration.UI_MODE_TYPE_MASK == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
    private val rowHeightPx: Int get() = when {
        horizontal -> activity.resources.getDimensionPixelSize(R.dimen.tmdb_browse_filter_height)
        pinnedOverflow && television && activity.resources.configuration.screenHeightDp <= 600 -> dp(28)
        else -> dp(48)
    }
    val isOpen: Boolean get() = dialog?.isShowing == true
    val dialogFocus: String? get() = dialog?.currentFocus?.tag as? String

    init {
        overflow.tag = MORE
        styleOverflow(overflow)
        overflow.setPadding(overflow.paddingLeft, 0, overflow.paddingRight, 0)
        overflow.setOnClickListener { show() }
        overflow.setOnKeyListener { _, code, event ->
            if (event.action == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_DOWN) down() else false
        }
        scroll.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (pinnedOverflow && right - left != oldRight - oldLeft) renderRow()
        }
    }

    fun render(
        available: List<Choice>,
        selection: Int?,
        visible: Boolean,
        compact: Boolean,
        pinned: Boolean = false,
        horizontal: Boolean = false,
    ) {
        val resetScroll = horizontal && choices != available && selection == null
        choices = available
        selectedId = selection
        this.compact = compact
        this.horizontal = horizontal
        pinnedOverflow = pinned
        scroll.visibility = if (visible) View.VISIBLE else View.GONE
        overflow.visibility = if (visible && pinned) View.VISIBLE else View.GONE
        overflow.layoutParams = overflow.layoutParams.apply { height = rowHeightPx }
        if (!visible) return
        if (renderedHorizontal != horizontal) {
            chips.removeAllViews()
            renderedHorizontal = horizontal
        }
        renderRow()
        if (resetScroll) scroll.scrollTo(0, 0)
        dialogOptions?.let { updateButtons(it, available, drawer = true) }
        pendingDialogFocus?.let { key ->
            dialog?.window?.decorView?.findViewWithTag<View>(key)?.let {
                if (it.isLaidOut && it.requestFocus()) pendingDialogFocus = null
            }
        }
    }

    private fun renderRow() {
        if (horizontal) {
            updateButtons(chips, choices, drawer = false)
            return
        }
        val oldFocus = focusKey()
        val genres = choices.filter { it.id != null && it.id != -1 }
        val quick = genres.take(if (compact) 4 else 8).toMutableList()
        genres.firstOrNull { it.id == selectedId }?.let { active ->
            if (active !in quick) {
                if (quick.isNotEmpty()) quick.removeAt(quick.lastIndex)
                quick += active
            }
        }
        val row = if (pinnedOverflow) fittedChoices(oldFocus)
            else choices.filter { it.id == null } + quick + choices.filter { it.id == -1 }
        updateButtons(chips, row, drawer = false)
        if (pinnedOverflow && oldFocus != null && oldFocus != MORE && row.none { it.key == oldFocus }) focus(MORE)
    }

    private fun fittedChoices(focused: String?): List<Choice> {
        val paint = android.graphics.Paint().apply { textSize = 14 * activity.resources.displayMetrics.scaledDensity }
        fun width(choice: Choice) = paint.measureText(choice.label).toInt() + dp(46)
        val budget = scroll.width.takeIf { it > 0 } ?: dp(90)
        val result = mutableListOf<Choice>()
        var used = 0
        // Keep the catalogue order; only the active chip gets space reserved so a late selection stays
        // visible without jumping to the front of the row.
        val active = choices.firstOrNull { it.id != null && it.id == selectedId }
        var reserved = active?.let { width(it) } ?: 0
        for (choice in choices) {
            if (result.size >= 6 && choice !== active) continue
            val width = width(choice)
            val reserve = if (active != null && result.none { it == active }) reserved else 0
            if (choice !== active && used + width + reserve > budget) continue
            result += choice
            used += width
            if (choice === active) reserved = 0
        }
        active?.let { if (it !in result) result += it }
        choices.firstOrNull { it.key == focused }?.let { if (it !in result && used + width(it) <= budget) result += it }
        return result
    }

    fun focusKey(): String? = if (overflow.hasFocus()) MORE else chips.findFocus()?.tag as? String
    fun focus(key: String): Boolean = if (key == MORE && pinnedOverflow) overflow.requestFocus()
        else chips.findViewWithTag<View>(key)?.requestFocus() == true

    fun moveHorizontal(right: Boolean): Boolean {
        if (!horizontal) return false
        val focused = chips.findFocus() ?: return false
        val next = chips.indexOfChild(focused) + if (right) 1 else -1
        if (next < 0) return false
        if (next >= chips.childCount) return true
        return chips.getChildAt(next).requestFocus()
    }

    private fun updateButtons(container: LinearLayout, values: List<Choice>, drawer: Boolean) {
        val oldFocus = container.findFocus()?.tag as? String
        val desired = values.map { it.key } + if (drawer || pinnedOverflow || horizontal) emptyList() else listOf(MORE)
        // Reuse each view: asynchronous metadata updates must not replace the focused control.
        for (index in container.childCount - 1 downTo 0) {
            if (container.getChildAt(index).tag !in desired) container.removeViewAt(index)
        }
        desired.forEachIndexed { index, key ->
            val choice = values.firstOrNull { it.key == key }
            val button = container.findViewWithTag<Button>(key) ?: Button(activity).apply {
                id = View.generateViewId()
                tag = key
                isAllCaps = false
                textSize = 16f
                minWidth = 0
                minimumWidth = 0
                minHeight = dp(48)
                minimumHeight = dp(48)
                setPadding(dp(18), 0, dp(18), 0)
                setTextColor(Color.WHITE)
                setBackgroundResource(if (drawer) R.drawable.catalog_genre_option else R.drawable.catalog_genre_pill)
                if (key == MORE) styleOverflow(this)
                gravity = if (drawer) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
                if (!drawer && horizontal) applyTmdbBrowseFilterStyle()
                setOnClickListener {
                    if (key == MORE) show() else {
                        selected(choice?.id)
                        if (drawer) dismiss(restoreFocus = true)
                    }
                }
                setOnKeyListener { _, code, event ->
                    if (!drawer && event.action == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_DOWN) {
                        down()
                    } else false
                }
            }
            if (container.indexOfChild(button) != index) {
                container.removeView(button)
                container.addView(button, index, LinearLayout.LayoutParams(
                    if (drawer) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
                    if (drawer) dp(48) else rowHeightPx,
                ).apply { if (!drawer) marginEnd = dp(10) else bottomMargin = dp(4) })
            }
            button.isSelected = choice != null && choice.id == selectedId
            button.layoutParams = (button.layoutParams as LinearLayout.LayoutParams).apply {
                height = if (drawer) dp(48) else rowHeightPx
                if (!drawer) marginEnd = if (horizontal) {
                    activity.resources.getDimensionPixelSize(R.dimen.tmdb_browse_filter_gap)
                } else dp(10)
            }
            if (drawer || !horizontal) {
                button.textSize = when {
                    drawer -> 16f
                    pinnedOverflow && activity.resources.configuration.screenHeightDp <= 600 -> 13f
                    pinnedOverflow -> 14f
                    else -> 16f
                }
            }
            button.text = if (choice == null) activity.getString(R.string.catalog_genres_open)
                else choice.label + if (drawer && button.isSelected) "  ✓" else ""
            button.contentDescription = choice?.label ?: activity.getString(R.string.catalog_genres)
        }
        oldFocus?.let { container.findViewWithTag<View>(it)?.requestFocus() }
    }

    fun show(focusToken: String? = null) {
        if (isOpen || !scroll.isShown || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        restoreOnDismiss = true
        val options = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(20))
            setBackgroundColor(Color.parseColor("#F21A1D27"))
            addView(Button(context).apply {
                tag = PREFIX + "close"
                text = "‹  " + activity.getString(R.string.catalog_genres)
                textSize = 22f
                isAllCaps = false
                contentDescription = activity.getString(R.string.catalog_genres_close)
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.catalog_genre_option)
                setOnClickListener { dismiss(restoreFocus = true) }
            }, LinearLayout.LayoutParams(-1, dp(56)).apply { bottomMargin = dp(20) })
            addView(ScrollView(context).apply { addView(options) }, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val opened = Dialog(activity).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(panel)
            setCanceledOnTouchOutside(true)
            setOnDismissListener {
                dialog = null
                dialogOptions = null
                pendingDialogFocus = null
                if (restoreOnDismiss && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) focus(MORE)
            }
        }
        dialog = opened
        dialogOptions = options
        updateButtons(options, choices, drawer = true)
        opened.show()
        opened.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.32f)
            setGravity(Gravity.END)
            setLayout(minOf(dp(320), (activity.resources.displayMetrics.widthPixels * 0.9f).toInt()), -1)
        }
        val wanted = focusToken ?: choices.firstOrNull { it.id == selectedId }?.key
        pendingDialogFocus = wanted
        panel.doOnNextLayout {
            if (dialog === opened && isOpen && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                pendingDialogFocus?.let { key ->
                    if (panel.findViewWithTag<View>(key)?.requestFocus() == true) pendingDialogFocus = null
                }
            }
        }
        panel.requestLayout()
    }

    fun dismiss(restoreFocus: Boolean) {
        restoreOnDismiss = restoreFocus
        dialog?.dismiss()
    }

    private fun styleOverflow(button: Button) {
        button.setBackgroundResource(R.drawable.catalog_genre_overflow)
        button.backgroundTintList = null
        (button as? androidx.core.view.TintableBackgroundView)?.setSupportBackgroundTintList(null)
        button.setTextColor(activity.getColorStateList(R.color.catalog_genre_overflow_text))
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    companion object {
        const val PREFIX = "genre:"
        const val MORE = "genre:more"
    }
}

internal fun Button.applyTmdbBrowseFilterStyle() {
    setTextAppearance(R.style.TmdbBrowseFilterText)
    isAllCaps = false
    maxLines = 1
    gravity = Gravity.CENTER
    letterSpacing = 0f
    minWidth = 0
    minimumWidth = 0
    minHeight = 0
    minimumHeight = 0
    stateListAnimator = null
    backgroundTintList = null
    (this as? androidx.core.view.TintableBackgroundView)?.setSupportBackgroundTintList(null)
    setBackgroundResource(R.drawable.catalog_discover_segment)
    val padding = resources.getDimensionPixelSize(R.dimen.tmdb_browse_filter_padding)
    setPaddingRelative(padding, 0, padding, 0)
}
