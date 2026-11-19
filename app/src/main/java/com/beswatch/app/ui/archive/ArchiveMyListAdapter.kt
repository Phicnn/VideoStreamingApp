package com.beswatch.app.ui.archive

import android.view.LayoutInflater
import android.view.ViewGroup
import android.graphics.Bitmap
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.databinding.ItemArchiveMyListBinding
import com.beswatch.app.ui.HomePosterCard
import kotlinx.coroutines.CoroutineScope

internal class ArchiveMyListAdapter(
    private val items: List<ArchiveEntry>,
    scope: CoroutineScope,
    loadThumbnail: suspend (String) -> Bitmap?,
    private val onFocused: (ArchiveEntry) -> Unit,
    private val horizontal: Boolean = false,
    private val homePoster: HomePosterCard? = null,
    private val validThumbnailKey: (String) -> Boolean = ArchiveSource::validIdentifier,
    private val onOpen: (ArchiveEntry) -> Unit
) : RecyclerView.Adapter<ArchiveMyListAdapter.Holder>() {
    class Holder(val binding: ItemArchiveMyListBinding) : RecyclerView.ViewHolder(binding.root)
    private val images = ArchiveCardImages<Holder>(scope, loadThumbnail, validThumbnailKey,
        R.drawable.my_list_poster_placeholder) { it.binding.myListImage }
    private var busy = false

    fun setImagesEnabled(enabled: Boolean) = images.setEnabled(enabled)

    fun setBusy(value: Boolean) {
        if (busy == value) return
        busy = value
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemArchiveMyListBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    ).also { holder ->
        if (horizontal) {
            val density = parent.resources.displayMetrics.density
            holder.itemView.layoutParams = RecyclerView.LayoutParams((96 * density).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = (8 * density).toInt() }
            holder.itemView.minimumHeight = (180 * density).toInt()
            holder.binding.myListImage.layoutParams.height = (120 * density).toInt()
            holder.binding.myListTitle.textSize = 14f
            holder.binding.myListTitle.includeFontPadding = false
            androidx.core.widget.TextViewCompat.setLineHeight(holder.binding.myListTitle,
                android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 18f, parent.resources.displayMetrics).toInt())
        }
        homePoster?.bind(holder.binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        images.bind(holder, item.identifier)
        holder.binding.myListTitle.text = item.title
        holder.itemView.contentDescription = item.title
        holder.itemView.isEnabled = !busy
        holder.itemView.setOnFocusChangeListener { _, focused -> if (focused) onFocused(item) }
        holder.itemView.setOnClickListener { if (!busy) onOpen(item) }
        holder.itemView.tag = item.identifier
    }

    override fun onViewAttachedToWindow(holder: Holder) = images.attach(holder)
    override fun onViewDetachedFromWindow(holder: Holder) = images.detach(holder)
    override fun onViewRecycled(holder: Holder) = images.recycle(holder)
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) = images.clear()

    override fun getItemCount() = items.size
}
