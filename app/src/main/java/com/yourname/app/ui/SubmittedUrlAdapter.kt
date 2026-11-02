package com.yourname.app.ui

import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R

internal class SubmittedUrlAdapter(private val items: List<String>, private val load: (String) -> Unit, private val delete: (String) -> Unit) : RecyclerView.Adapter<SubmittedUrlAdapter.Holder>() {
    class Holder(val row: LinearLayout, val title: TextView, val load: Button, val delete: Button) : RecyclerView.ViewHolder(row)
    override fun onCreateViewHolder(parent: ViewGroup, type: Int): Holder {
        val context = parent.context
        val row = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; layoutParams = RecyclerView.LayoutParams(-1, -2) }
        val title = TextView(context).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setTextColor(android.graphics.Color.WHITE) }
        row.addView(title, LinearLayout.LayoutParams(-1, -2))
        val actions = LinearLayout(context)
        val height = (48 * context.resources.displayMetrics.density).toInt()
        val load = Button(context).apply { id = R.id.urlHistoryLoad; setText(R.string.url_load); minHeight = height }
        val delete = Button(context).apply { id = R.id.urlHistoryDelete; setText(R.string.url_delete); minHeight = height }
        actions.addView(load, LinearLayout.LayoutParams(0, -2, 1f)); actions.addView(delete, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(actions)
        return Holder(row, title, load, delete)
    }
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val url = items[position]; holder.title.text = url; holder.itemView.tag = url
        holder.load.contentDescription = holder.load.context.getString(R.string.url_load) + ": " + url
        holder.delete.contentDescription = holder.delete.context.getString(R.string.url_delete) + ": " + url
        holder.load.setOnClickListener { load(url) }; holder.delete.setOnClickListener { delete(url) }
    }
    override fun getItemCount() = items.size
}
