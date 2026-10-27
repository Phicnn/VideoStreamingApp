package com.yourname.app.ui.archive

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.databinding.ItemArchiveCatalogBinding

internal class ArchiveCatalogAdapter(
    private val entries: List<ArchiveEntry>,
    private val onFocused: (ArchiveEntry) -> Unit,
    private val onSelected: (ArchiveEntry) -> Unit
) : RecyclerView.Adapter<ArchiveCatalogAdapter.Holder>() {
    class Holder(val binding: ItemArchiveCatalogBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemArchiveCatalogBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        holder.binding.archiveCardTitle.text = entry.title
        holder.binding.archiveCardDate.text = entry.date ?: holder.itemView.context.getString(R.string.archive_date_unknown)
        holder.itemView.tag = entry.identifier
        holder.itemView.contentDescription = holder.itemView.context.getString(R.string.archive_card_description,
            entry.title, holder.binding.archiveCardDate.text)
        holder.itemView.setOnFocusChangeListener { _, focused -> if (focused) onFocused(entry) }
        holder.itemView.setOnClickListener { onSelected(entry) }
    }

    override fun getItemCount() = entries.size
}
