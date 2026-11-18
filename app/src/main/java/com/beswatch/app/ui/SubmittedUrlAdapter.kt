package com.beswatch.app.ui

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.doOnNextLayout
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R

internal class SubmittedUrlAdapter(private val items: List<String>, private val load: (String) -> Unit,
    private val delete: (String) -> Unit) : RecyclerView.Adapter<SubmittedUrlAdapter.Holder>() {
    class Holder(val row: SubmittedUrlRow) : RecyclerView.ViewHolder(row)
    private var opened: Holder? = null
    private var recycler: RecyclerView? = null
    private var navigation = 0

    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Holder(SubmittedUrlRow(parent.context).apply {
        layoutParams = RecyclerView.LayoutParams(-1, -2).apply { bottomMargin = (8 * resources.displayMetrics.density).toInt() }
    })

    override fun onBindViewHolder(holder: Holder, position: Int) {
        if (opened === holder) opened = null
        val row = holder.row
        row.reset()
        val url = items[position]
        row.tag = url; row.title.text = url; row.title.contentDescription = url
        row.load.contentDescription = row.context.getString(R.string.url_load) + ": " + url
        row.delete.contentDescription = row.context.getString(R.string.url_delete) + ": " + url
        row.beginSwipe = { if (opened !== holder) closeActions() }
        row.reveal = { show ->
            if (show) {
                if (opened !== holder) opened?.row?.setOpen(false)
                opened = holder
            } else if (opened === holder) opened = null
            row.setOpen(show)
        }
        row.title.setOnClickListener { closeActions(); load(url) }
        row.load.setOnClickListener { if (row.actionsVisible) { closeActions(); load(url) } }
        row.delete.setOnClickListener { if (row.actionsVisible) delete(url) }
        ViewCompat.replaceAccessibilityAction(row.title, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
            row.context.getString(R.string.url_load)) { _, _ -> closeActions(); load(url); true }
        ViewCompat.removeAccessibilityAction(row.title, R.id.urlHistoryDeleteAccessibility)
        ViewCompat.replaceAccessibilityAction(row.title,
            AccessibilityNodeInfoCompat.AccessibilityActionCompat(R.id.urlHistoryDeleteAccessibility, row.context.getString(R.string.url_delete)),
            row.context.getString(R.string.url_delete)) { _, _ -> delete(url); true }
        for (target in listOf(row.title, row.load, row.delete, row.more)) {
            target.setOnKeyListener { view, key, event ->
                if (event.action == KeyEvent.ACTION_DOWN && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN)) {
                    moveVertically(holder, view.id, if (key == KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1)
                } else false
            }
        }
        // Installing click listeners makes views clickable again; apply the closed state last.
        row.setOpen(false)
    }

    private fun moveVertically(holder: Holder, actionId: Int, direction: Int): Boolean {
        val list = recycler ?: return false
        val position = holder.bindingAdapterPosition
        val next = position + direction
        if (position == RecyclerView.NO_POSITION || next !in items.indices) return false
        val token = ++navigation
        fun focus() {
            if (token == navigation && list.adapter === this) {
                val target = list.findViewHolderForAdapterPosition(next)?.itemView?.findViewById<View>(actionId)
                if (target?.isFocusable == true) target.requestFocus()
                else list.findViewHolderForAdapterPosition(next)?.itemView?.findViewById<View>(R.id.urlHistoryTitle)?.requestFocus()
            }
        }
        if (list.findViewHolderForAdapterPosition(next) != null) focus() else {
            list.scrollToPosition(next)
            list.doOnNextLayout { focus() }
            list.requestLayout()
        }
        return true
    }

    fun closeActions(): Boolean {
        val holder = opened
        opened = null
        val list = recycler
        if (list != null) {
            for (index in 0 until list.childCount) (list.getChildAt(index) as? SubmittedUrlRow)?.reset()
        } else holder?.row?.reset()
        return holder != null
    }
    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) { recycler = recyclerView }
    override fun onViewDetachedFromWindow(holder: Holder) { if (opened === holder) opened = null; holder.row.reset() }
    override fun onViewRecycled(holder: Holder) { if (opened === holder) opened = null; holder.row.reset() }
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) { closeActions(); navigation++; recycler = null }
    override fun getItemCount() = items.size
}
