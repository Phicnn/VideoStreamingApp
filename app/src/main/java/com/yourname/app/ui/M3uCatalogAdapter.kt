package com.yourname.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.M3uCatalogItem
import com.yourname.app.databinding.ItemArchiveMyListBinding

internal class M3uCatalogAdapter(private val items: List<M3uCatalogItem>, private val focused: (Int) -> Unit,
    private val selected: (Int) -> Unit) : RecyclerView.Adapter<M3uCatalogAdapter.Holder>() {
    class Holder(val binding: ItemArchiveMyListBinding) : RecyclerView.ViewHolder(binding.root)
    private var busy = false
    private val attached = mutableSetOf<Holder>()
    fun setBusy(value: Boolean) { busy = value; attached.forEach { it.itemView.isEnabled = !value } }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(ItemArchiveMyListBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.binding.myListImage.setImageResource(R.drawable.catalog_movie_art)
        holder.binding.myListTitle.text = item.title
        holder.itemView.contentDescription = item.title
        holder.itemView.tag = position
        holder.itemView.isEnabled = !busy
        holder.itemView.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) focused(position) }
        holder.itemView.setOnClickListener { if (!busy) selected(position) }
    }
    override fun onViewAttachedToWindow(holder: Holder) { attached.add(holder) }
    override fun onViewDetachedFromWindow(holder: Holder) { attached.remove(holder) }
    override fun onViewRecycled(holder: Holder) { attached.remove(holder) }
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) { attached.clear() }
    override fun getItemCount() = items.size
}
