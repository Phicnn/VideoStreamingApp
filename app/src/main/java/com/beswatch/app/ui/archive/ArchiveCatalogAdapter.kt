package com.beswatch.app.ui.archive

import android.view.LayoutInflater
import android.view.ViewGroup
import android.graphics.Bitmap
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.databinding.ItemArchiveCatalogBinding
import kotlinx.coroutines.CoroutineScope

internal class ArchiveCatalogAdapter(
    private val entries: List<ArchiveEntry>,
    scope: CoroutineScope,
    loadThumbnail: suspend (String) -> Bitmap?,
    private val onFocused: (ArchiveEntry) -> Unit,
    private val onSelected: (ArchiveEntry) -> Unit
) : RecyclerView.Adapter<ArchiveCatalogAdapter.Holder>() {
    class Holder(val binding: ItemArchiveCatalogBinding) : RecyclerView.ViewHolder(binding.root)
    private val images = ArchiveCardImages<Holder>(scope, loadThumbnail) { it.binding.archiveCardImage }

    fun setImagesEnabled(enabled: Boolean) = images.setEnabled(enabled)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemArchiveCatalogBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        images.bind(holder, entry.identifier)
        holder.binding.archiveCardTitle.text = entry.title
        holder.binding.archiveCardDate.text = entry.date ?: holder.itemView.context.getString(R.string.archive_date_unknown)
        holder.itemView.tag = entry.identifier
        holder.itemView.contentDescription = holder.itemView.context.getString(R.string.archive_card_description,
            entry.title, holder.binding.archiveCardDate.text)
        holder.itemView.setOnFocusChangeListener { _, focused -> if (focused) onFocused(entry) }
        holder.itemView.setOnClickListener { onSelected(entry) }
    }

    override fun onViewAttachedToWindow(holder: Holder) = images.attach(holder)
    override fun onViewDetachedFromWindow(holder: Holder) = images.detach(holder)
    override fun onViewRecycled(holder: Holder) = images.recycle(holder)
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) = images.clear()

    override fun getItemCount() = entries.size
}
