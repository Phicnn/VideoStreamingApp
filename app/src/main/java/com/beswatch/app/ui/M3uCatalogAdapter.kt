package com.beswatch.app.ui

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import com.beswatch.app.ui.archive.ArchiveCardImages
import com.beswatch.app.data.archive.SubmittedUrlHistoryStore
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.databinding.ItemArchiveMyListBinding

internal class M3uCatalogAdapter(items: List<M3uCatalogItem>, scope: CoroutineScope, loadThumbnail: suspend (String) -> Bitmap?, private val focused: (Int) -> Unit,
    private val selected: (Int) -> Unit, private val horizontal: Boolean = false,
    /** Optional compact sizing for grid use (search results): card width and artwork height in dp. */
    private val itemWidthDp: Int? = null, private val imageHeightDp: Int? = null,
    private val homePoster: HomePosterCard? = null,
    /** Opt-in for the movie/series poster grid; other shared-card callers retain their sizing. */
    private val posterGrid: Boolean = false,
    private val compactPosterCaption: Boolean = false,
    /**
     * Optional identity-carrying focus/click path. When supplied it replaces the index-only
     * [focused]/[selected] callbacks for this adapter only: the caller receives this adapter, the
     * adapter position, the item captured when the holder was bound and the bind generation that
     * produced that binding. A bare position therefore never authorizes navigation, and a binding
     * from a replaced adapter is distinguishable from one of the installed adapter.
     */
    private val focusedItem: ((M3uCatalogAdapter, Int, M3uCatalogItem, Int) -> Unit)? = null,
    private val selectedItem: ((M3uCatalogAdapter, Int, M3uCatalogItem, Int) -> Unit)? = null) : RecyclerView.Adapter<M3uCatalogAdapter.Holder>() {
    class Holder(val binding: ItemArchiveMyListBinding) : RecyclerView.ViewHolder(binding.root)
    private var items = items
    /**
     * Incremented whenever [submit] rebinds every holder. A binding created before that point can no
     * longer describe the card at its position, so the generation it captured is obsolete. A pure
     * append keeps the generation: the holders it leaves untouched still show the same cards.
     */
    private var bindGeneration = 0
    /** Generation the next bindings capture; identity callbacks must match it to be valid. */
    val currentBindGeneration: Int get() = bindGeneration
    private val images = ArchiveCardImages<Holder>(scope, loadThumbnail,
        { SubmittedUrlHistoryStore.validUrl(it) != null }) { it.binding.myListImage }
    /**
     * Replaces the cards in place. A pure append requires an equal prefix, including any raw binding
     * identity supplied by the caller. It only notifies the inserted range, so the holders a
     * progressive shelf already shows (and their focus) survive the update; any other change falls
     * back to a full refresh. The refresh is intentionally a reset rather than per-item changes: a
     * progressive reveal may reorder the ≤10 cards, and rebinding a focused holder to another card
     * would move focus to a different item.
     */
    @SuppressLint("NotifyDataSetChanged")
    fun submit(newItems: List<M3uCatalogItem>) {
        val previous = items
        items = newItems
        if (newItems.size >= previous.size && newItems.subList(0, previous.size) == previous) {
            if (newItems.size > previous.size) notifyItemRangeInserted(previous.size, newItems.size - previous.size)
        } else {
            // Every holder is rebound below, so bindings created before this point are obsolete.
            bindGeneration++
            notifyDataSetChanged()
        }
    }
    fun setImagesEnabled(enabled: Boolean) = images.setEnabled(enabled)
    private var busy = false
    private val attached = mutableSetOf<Holder>()
    fun setBusy(value: Boolean) { busy = value; attached.forEach { it.itemView.isEnabled = !value } }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(ItemArchiveMyListBinding.inflate(LayoutInflater.from(parent.context), parent, false)).also { holder ->
        val density = parent.resources.displayMetrics.density
        if (horizontal) {
            // Readable from a couch: wider card, shorter artwork, larger title than the old 112/144/14dp.
            holder.itemView.layoutParams = RecyclerView.LayoutParams((140 * density).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = (10 * density).toInt() }
            holder.binding.myListImage.layoutParams.height = (128 * density).toInt()
            holder.binding.myListTitle.textSize = 16f
        }
        itemWidthDp?.let { width ->
            holder.itemView.layoutParams = RecyclerView.LayoutParams((width * density).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        imageHeightDp?.let { height ->
            holder.binding.myListImage.layoutParams.height = (height * density).toInt()
            holder.binding.myListTitle.textSize = 14f
        }
        homePoster?.bind(holder.binding)
        if (posterGrid) {
            holder.itemView.apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setPadding(4.dp(density), 4.dp(density), 4.dp(density), 4.dp(density))
                setBackgroundResource(com.beswatch.app.R.drawable.home_card_background)
            }
            holder.binding.myListTitle.apply {
                textSize = 14f
                gravity = android.view.Gravity.START
                maxLines = 2
                minLines = 2
                includeFontPadding = false
                if (compactPosterCaption) {
                    val lineHeight = android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_SP, 18f, resources.displayMetrics
                    ).toInt()
                    androidx.core.widget.TextViewCompat.setLineHeight(this, lineHeight)
                    layoutParams.height = 2 * lineHeight
                }
            }
            // Native measurement uses the actual span width, including expanded TV rail layouts.
            holder.binding.myListImage.portrait = true
        }
    }
    private fun Int.dp(density: Float) = (this * density).toInt()
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val boundGeneration = bindGeneration
        images.bind(holder, item.posterUrl)
        holder.binding.myListTitle.text = item.title
        holder.itemView.contentDescription = item.title
        holder.itemView.tag = position
        holder.itemView.isEnabled = !busy
        holder.itemView.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                val identity = focusedItem
                if (identity != null) identity(this, position, item, boundGeneration) else focused(position)
            }
        }
        holder.itemView.setOnClickListener {
            if (busy) return@setOnClickListener
            val identity = selectedItem
            if (identity != null) identity(this, position, item, boundGeneration) else selected(position)
        }
    }
    override fun onViewAttachedToWindow(holder: Holder) { attached.add(holder); images.attach(holder) }
    override fun onViewDetachedFromWindow(holder: Holder) { attached.remove(holder); images.detach(holder) }
    override fun onViewRecycled(holder: Holder) { attached.remove(holder); images.recycle(holder) }
    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) { attached.clear(); images.clear() }
    override fun getItemCount() = items.size
}
