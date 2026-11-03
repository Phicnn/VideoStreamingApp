package com.yourname.app.ui.catalog

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.catalog.CatalogItem
import com.yourname.app.data.catalog.CatalogType
import com.yourname.app.databinding.ItemCatalogBinding

internal class CatalogAdapter(
    private val items: List<CatalogItem>,
    private val onFocused: (CatalogItem) -> Unit,
    private val horizontal: Boolean = false,
    private val onSelected: (CatalogItem) -> Unit
) : RecyclerView.Adapter<CatalogAdapter.CardHolder>() {
    class CardHolder(val binding: ItemCatalogBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = CardHolder(
        ItemCatalogBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    ).also { holder ->
        if (horizontal) {
            val density = parent.resources.displayMetrics.density
            holder.itemView.layoutParams = RecyclerView.LayoutParams((160 * density).toInt(), (164 * density).toInt()).apply { marginEnd = (8 * density).toInt() }
            holder.binding.catalogTitle.textSize = 14f
            holder.binding.catalogTitle.minLines = 1
            holder.binding.catalogMetadata.textSize = 12f
        }
    }

    override fun onBindViewHolder(holder: CardHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        holder.binding.catalogTitle.text = item.title
        holder.binding.catalogMetadata.text = context.getString(
            R.string.catalog_card_metadata, context.getString(item.type.labelResource()), item.year
        )
        holder.binding.catalogArtwork.setImageResource(item.type.artworkResource())
        holder.itemView.tag = item.id
        holder.itemView.contentDescription = context.getString(
            R.string.catalog_card_description, item.title, holder.binding.catalogMetadata.text
        )
        holder.itemView.setOnFocusChangeListener { _, focused -> if (focused) onFocused(item) }
        holder.itemView.setOnClickListener { onSelected(item) }
    }

    override fun getItemCount() = items.size
}

internal fun CatalogType.labelResource() = when (this) {
    CatalogType.MOVIE -> R.string.catalog_movie
    CatalogType.SERIES -> R.string.catalog_series
}

internal fun CatalogType.artworkResource() = when (this) {
    CatalogType.MOVIE -> R.drawable.catalog_movie_art
    CatalogType.SERIES -> R.drawable.catalog_series_art
}
