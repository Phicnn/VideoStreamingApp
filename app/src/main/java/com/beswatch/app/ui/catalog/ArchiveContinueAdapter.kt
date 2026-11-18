package com.beswatch.app.ui.catalog

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.graphics.Bitmap
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.catalog.SourceProgress
import com.beswatch.app.databinding.ItemArchiveContinueBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal data class ContinueCard(
    val identifier: String,
    val title: String,
    val date: String? = null,
    val source: SourceProgress? = null,
    val tmdbMovieId: Int? = null,
    val tmdbSeriesId: Int? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val posterUrl: String? = null,
    val verifiedPositionMs: Long? = null,
)

internal class ArchiveContinueAdapter(
    private val items: List<ContinueCard>,
    private val scope: CoroutineScope,
    private val loadThumbnail: suspend (String) -> Bitmap?,
    private val onFocused: (ContinueCard) -> Unit,
    private val onRemove: (ContinueCard) -> Unit = {},
    private val onRemoveFocused: (ContinueCard) -> Unit = {},
    private val fractionOf: (ContinueCard) -> Float = { 0f },
    private val onSelected: (ContinueCard) -> Unit,
) : RecyclerView.Adapter<ArchiveContinueAdapter.Holder>() {
    class Holder(val binding: ItemArchiveContinueBinding) : RecyclerView.ViewHolder(binding.root) {
        var identifier: String? = null
        var imageJob: Job? = null
    }
    private val attached = mutableSetOf<Holder>()
    private var imagesEnabled = false
    private var busy = false
    fun setBusy(value: Boolean) {
        busy = value
        attached.forEach { it.itemView.isEnabled = !value; it.binding.continueRemove.isEnabled = !value }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemArchiveContinueBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    ).also { holder ->
        val density = parent.resources.displayMetrics.density
        val available = if (parent.width > 0) parent.width / density else parent.resources.configuration.screenWidthDp - 96f
        holder.itemView.layoutParams = RecyclerView.LayoutParams(
            (((available - 16) / 3).coerceIn(200f, 432f) * density).toInt(), ViewGroup.LayoutParams.MATCH_PARENT,
        ).apply { marginEnd = (8 * density).toInt() }
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.imageJob?.cancel()
        holder.identifier = item.identifier
        holder.binding.continueThumbnail.setImageResource(R.drawable.catalog_movie_art)
        holder.binding.continueTitle.text = item.title
        val fraction = fractionOf(item).coerceIn(0f, 1f)
        holder.binding.continueProgress.visibility = if (fraction > 0f) View.VISIBLE else View.GONE
        holder.binding.continueProgress.progress = (fraction * 1000).toInt()
        holder.itemView.contentDescription = item.title
        holder.itemView.tag = item.identifier
        holder.itemView.isEnabled = !busy
        holder.binding.continueRemove.isEnabled = !busy
        holder.binding.continueRemove.tag = item.identifier + ":remove"
        holder.binding.continueRemove.contentDescription = holder.itemView.context.getString(R.string.archive_continue_hide, item.title)
        holder.binding.continueRemove.setOnFocusChangeListener { _, focused -> if (focused) onRemoveFocused(item) }
        holder.binding.continueRemove.setOnClickListener { if (!busy) onRemove(item) }
        holder.itemView.setOnFocusChangeListener { _, focused -> if (focused) onFocused(item) }
        holder.itemView.setOnClickListener { if (!busy) onSelected(item) }
        if (holder in attached) loadImage(holder)
    }

    fun setImagesEnabled(enabled: Boolean) {
        if (imagesEnabled == enabled) return
        imagesEnabled = enabled
        attached.forEach { holder ->
            holder.imageJob?.cancel()
            if (enabled) loadImage(holder)
        }
    }

    private fun loadImage(holder: Holder) {
        if (!imagesEnabled) return
        val identifier = holder.identifier ?: return
        holder.imageJob?.cancel()
        holder.imageJob = scope.launch {
            val bitmap = loadThumbnail(identifier)
            if (isActive && imagesEnabled && holder in attached && holder.identifier == identifier && bitmap != null) {
                holder.binding.continueThumbnail.setImageBitmap(bitmap)
            }
        }
    }

    override fun onViewAttachedToWindow(holder: Holder) {
        attached.add(holder)
        loadImage(holder)
    }

    override fun onViewDetachedFromWindow(holder: Holder) {
        attached.remove(holder)
        holder.imageJob?.cancel()
    }

    override fun onViewRecycled(holder: Holder) {
        attached.remove(holder)
        holder.imageJob?.cancel()
        holder.identifier = null
        holder.binding.continueThumbnail.setImageResource(R.drawable.catalog_movie_art)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        setImagesEnabled(false)
        attached.clear()
    }

    override fun getItemCount() = items.size
}
