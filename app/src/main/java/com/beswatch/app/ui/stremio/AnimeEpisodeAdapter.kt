package com.beswatch.app.ui.stremio

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.stremio.StremioMetaVideo
import com.beswatch.app.databinding.ItemAnimeEpisodeBinding
import com.beswatch.app.data.archive.EpisodeArtworkPolicy
import com.beswatch.app.ui.archive.ArchiveCardImages
import kotlinx.coroutines.CoroutineScope

/** Binds the immutable response objects; position/title are never used as stream identity. */
internal class AnimeEpisodeAdapter(
    scope: CoroutineScope? = null,
    loadArtwork: suspend (EpisodeArtworkPolicy.Request) -> android.graphics.Bitmap? = { null },
) : RecyclerView.Adapter<AnimeEpisodeAdapter.Holder>() {
    class Holder(val binding: ItemAnimeEpisodeBinding) : RecyclerView.ViewHolder(binding.root)

    private var videos: List<StremioMetaVideo> = emptyList()
    private var generation = 0
    private var artwork: EpisodeArtworkPolicy? = null
    private val requests = mutableMapOf<String, EpisodeArtworkPolicy.Request>()
    private val holders = mutableSetOf<Holder>()
    private val images = scope?.let {
        ArchiveCardImages<Holder>(it, { key ->
            val request = requests[key]
            if (request?.admitted() != true) null
            else loadArtwork(request)?.takeIf { requests[key] === request && request.admitted() }
        }, { requests[it]?.admitted() == true }) { it.binding.animeEpisodeStill }
    }
    var memberFocusId: Int = View.NO_ID
    var headerFocusId: Int = View.NO_ID

    fun submit(videos: List<StremioMetaVideo>, artwork: EpisodeArtworkPolicy? = null) {
        generation++
        holders.forEach { images?.bind(it, null) }
        requests.clear()
        this.artwork = artwork
        this.videos = videos.toList()
        notifyDataSetChanged()
    }

    fun clear() = submit(emptyList())

    fun videos(): List<StremioMetaVideo> = videos

    fun setImagesEnabled(enabled: Boolean) {
        images?.setEnabled(false)
        holders.forEach { images?.bind(it, null) }
        if (enabled) {
            holders.forEach { bindImage(it) }
            images?.setEnabled(true)
        }
    }

    private fun bindImage(holder: Holder) {
        val video = videos.getOrNull(holder.bindingAdapterPosition)
        val request = video?.let { artwork?.request(it) }
        request?.let { requests[it.cacheKey] = it }
        images?.bind(holder, request?.cacheKey)
    }

    override fun getItemCount() = videos.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemAnimeEpisodeBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    ).apply { itemView.id = View.generateViewId() }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val video = videos[position]
        val current = generation
        val marker = episodeMarker(video)
        holder.binding.animeEpisodeMeta.text = listOfNotNull(marker, video.runtime?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
        holder.binding.animeEpisodeMeta.visibility =
            if (holder.binding.animeEpisodeMeta.text.isBlank()) View.GONE else View.VISIBLE
        holder.binding.animeEpisodeText.text = video.title?.takeIf { it.isNotBlank() }
            ?: marker ?: holder.itemView.context.getString(R.string.anime_episode_unknown)
        holder.binding.animeEpisodeStill.setImageResource(R.drawable.catalog_movie_art)
        holders.add(holder)
        val artworkRequest = artwork?.request(video)
        artworkRequest?.let { requests[it.cacheKey] = it }
        images?.bind(holder, artworkRequest?.cacheKey)
        holder.itemView.contentDescription = episodeText(video)
        holder.itemView.nextFocusLeftId = memberFocusId
        holder.itemView.nextFocusUpId = if (position == 0) headerFocusId else View.NO_ID
        fun isCurrent(): Boolean {
            val boundPosition = holder.bindingAdapterPosition
            return current == generation && boundPosition != RecyclerView.NO_POSITION &&
                videos.getOrNull(boundPosition) === video
        }
        // Capturing the original object makes a recycled holder safe from position-based identity.
        holder.itemView.setOnClickListener { if (isCurrent()) listener?.invoke(video) }
        holder.itemView.setOnFocusChangeListener { _, focused ->
            if (focused && isCurrent()) focusListener?.invoke(video)
        }
        holder.itemView.tag = video.id
    }

    override fun onViewRecycled(holder: Holder) {
        images?.recycle(holder)
        holders.remove(holder)
        holder.itemView.setOnClickListener(null)
        holder.itemView.onFocusChangeListener = null
        holder.itemView.tag = null
        super.onViewRecycled(holder)
    }

    override fun onViewAttachedToWindow(holder: Holder) {
        bindImage(holder)
        images?.attach(holder)
        super.onViewAttachedToWindow(holder)
    }

    override fun onViewDetachedFromWindow(holder: Holder) {
        images?.detach(holder)
        images?.bind(holder, null)
        super.onViewDetachedFromWindow(holder)
    }

    private var listener: ((StremioMetaVideo) -> Unit)? = null
    private var focusListener: ((StremioMetaVideo) -> Unit)? = null
    fun onEpisodeClick(listener: (StremioMetaVideo) -> Unit) { this.listener = listener }
    fun onEpisodeFocus(listener: (StremioMetaVideo) -> Unit) { this.focusListener = listener }
}

internal fun episodeText(video: StremioMetaVideo): String = buildList {
    val heading = listOfNotNull(episodeMarker(video), video.title?.takeIf { it.isNotBlank() }).joinToString(" · ")
    if (heading.isNotEmpty()) add(heading)
    video.runtime?.takeIf { it.isNotBlank() }?.let(::add)
}.joinToString("\n")

private fun episodeMarker(video: StremioMetaVideo): String? = when {
    video.season != null && video.episode != null -> "S${video.season}E${video.episode}"
    video.season != null -> "Sezon ${video.season}"
    video.episode != null -> "Bölüm ${video.episode}"
    else -> null
}
