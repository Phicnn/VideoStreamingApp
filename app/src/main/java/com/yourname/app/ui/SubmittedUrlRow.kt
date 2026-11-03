package com.yourname.app.ui

import android.content.Context
import android.content.res.Configuration
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.yourname.app.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** A bounded reveal gesture; swiping never invokes an action. */
internal class SubmittedUrlRow(context: Context) : FrameLayout(context) {
    val title = TextView(context)
    val load = icon(R.id.urlHistoryLoad, R.drawable.url_history_load)
    val delete = icon(R.id.urlHistoryDelete, R.drawable.url_history_delete)
    val more = icon(R.id.urlHistoryMore, R.drawable.url_history_more)
    private val rail = LinearLayout(context)
    private val front = LinearLayout(context)
    private val permanent = alwaysShowActions(context)
    private val railWidth = dp(104)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f
    private var startOffset = 0f
    private var dragging = false
    private var vertical = false
    private var offset = 0f
    private var open = false
    var reveal: (Boolean) -> Unit = {}
    var beginSwipe: () -> Unit = {}
    val actionsVisible get() = permanent || open

    init {
        minimumHeight = dp(64)
        clipChildren = true
        rail.gravity = android.view.Gravity.CENTER_VERTICAL
        rail.addView(load, LinearLayout.LayoutParams(dp(48), dp(48)))
        rail.addView(delete, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(4) })
        addView(rail, LayoutParams(railWidth, dp(64), android.view.Gravity.END))
        front.gravity = android.view.Gravity.CENTER_VERTICAL
        front.setBackgroundResource(R.drawable.catalog_card_background)
        front.setPadding(dp(12), dp(4), dp(4), dp(4))
        title.id = R.id.urlHistoryTitle
        title.maxLines = 2
        title.ellipsize = TextUtils.TruncateAt.END
        title.textSize = 14f
        title.setTextColor(android.graphics.Color.WHITE)
        title.isFocusable = true
        title.isClickable = true
        title.setPadding(dp(4), dp(8), dp(4), dp(8))
        title.minimumHeight = dp(48)
        title.setBackgroundResource(R.drawable.url_history_title_background)
        front.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        front.addView(more, LinearLayout.LayoutParams(dp(48), dp(48)))
        more.visibility = if (permanent) View.GONE else View.VISIBLE
        addView(front, LayoutParams(-1, dp(64)).apply { if (permanent) marginEnd = railWidth })
        title.nextFocusRightId = if (permanent) load.id else more.id
        more.nextFocusLeftId = title.id
        more.nextFocusRightId = load.id
        load.nextFocusLeftId = if (permanent) title.id else more.id
        load.nextFocusRightId = delete.id
        delete.nextFocusLeftId = load.id
        more.setOnClickListener { reveal(!open) }
        render()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun icon(id: Int, drawable: Int) = ImageButton(context).apply {
        this.id = id
        setImageResource(drawable)
        scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setBackgroundResource(R.drawable.catalog_card_background)
        backgroundTintList = null
        minimumWidth = dp(48); minimumHeight = dp(48)
        isFocusable = true
    }

    fun setOpen(value: Boolean) {
        if (!value && (load.hasFocus() || delete.hasFocus()) && !permanent) more.requestFocus()
        open = value && !permanent
        dragging = false
        offset = if (open) -railWidth.toFloat() else 0f
        render()
    }

    fun reset() {
        parent?.requestDisallowInterceptTouchEvent(false)
        vertical = false
        setOpen(false)
    }

    private fun render() {
        front.translationX = if (permanent) 0f else offset
        rail.visibility = if (permanent || offset < 0) View.VISIBLE else View.INVISIBLE
        rail.importantForAccessibility = if (actionsVisible) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        listOf(load, delete).forEach { it.isFocusable = actionsVisible; it.isClickable = actionsVisible; it.isEnabled = actionsVisible }
        more.contentDescription = context.getString(if (open) R.string.url_history_actions_hide else R.string.url_history_actions_show) + ": " + title.text
        ViewCompat.setStateDescription(more, context.getString(if (open) R.string.url_history_actions_open else R.string.url_history_actions_closed))
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (permanent) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x; startY = event.y; startOffset = offset
                dragging = false; vertical = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount != 1 || vertical) return false
                val dx = event.x - startX; val dy = event.y - startY
                if (abs(dy) > slop && abs(dy) >= abs(dx)) vertical = true
                if (!vertical && abs(dx) > slop && abs(dx) > abs(dy) * 1.5f) {
                    beginSwipe()
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> dragging = false
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (permanent || !dragging) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount != 1) { setOpen(open); parent?.requestDisallowInterceptTouchEvent(false); return true }
                offset = (startOffset + event.x - startX).coerceIn(-railWidth.toFloat(), 0f)
                render()
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - startX
                val target = if (abs(dx) > maxOf(slop * 2, dp(24))) dx < 0 else open
                parent?.requestDisallowInterceptTouchEvent(false)
                reveal(target)
            }
            MotionEvent.ACTION_CANCEL -> { parent?.requestDisallowInterceptTouchEvent(false); setOpen(open) }
        }
        return true
    }

    companion object {
        fun alwaysShowActions(context: Context): Boolean {
            val config = context.resources.configuration
            return config.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION ||
                config.touchscreen == Configuration.TOUCHSCREEN_NOTOUCH
        }
    }
}
