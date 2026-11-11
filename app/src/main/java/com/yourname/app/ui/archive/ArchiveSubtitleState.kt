package com.yourname.app.ui.archive

import androidx.lifecycle.ViewModel
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import com.yourname.app.data.archive.PlaybackDescriptor
import com.yourname.app.data.tmdb.TmdbMatch
import com.yourname.app.data.tmdb.TmdbMovie
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Keeps the downloaded track and successful film match across configuration changes. */
internal class ArchiveSubtitleState : ViewModel() {
    var configuration: MediaItem.SubtitleConfiguration? = null
    var pendingTrackId: String? = null
    /** Release name of the selected external subtitle; cleared with the configuration. */
    var externalLabel: String? = null
    private var matchedSource: Pair<PlaybackDescriptor, Int>? = null

    fun resolvedMovieId(source: PlaybackDescriptor): Int? = matchedSource?.takeIf { it.first == source }?.second

    suspend fun resolveMovieId(source: PlaybackDescriptor, lookup: suspend (String, String?) -> TmdbMovie?): Int? {
        resolvedMovieId(source)?.let { return it }
        if (!source.canMatchSubtitleMovie()) return null
        val match = lookup(source.title, source.sourceDate) ?: return null
        currentCoroutineContext().ensureActive()
        return match.id.takeIf { it > 0 && match.matches(source.title, source.sourceDate) }
            ?.also { matchedSource = source to it }
    }
}

internal fun PlaybackDescriptor.canMatchSubtitleMovie() =
    title.length <= 240 && TmdbMatch.year(sourceDate) != null && TmdbMatch.title(title).isNotBlank()

/** Media3's merging source prefixes track group IDs with their source index. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun remapArchiveSubtitleParameters(parameters: TrackSelectionParameters, enteringMerge: Boolean): TrackSelectionParameters {
    val builder = parameters.buildUpon()
    for (override in parameters.overrides.values) {
        val group = override.mediaTrackGroup
        if (enteringMerge && group.type == C.TRACK_TYPE_TEXT) continue
        builder.clearOverride(group)
        val newId = if (enteringMerge) "0:${group.id}" else group.id.takeIf { it.startsWith("0:") }?.substring(2)
        if (newId != null) builder.addOverride(TrackSelectionOverride(group.copyWithId(newId), override.trackIndices))
    }
    return builder.build()
}
