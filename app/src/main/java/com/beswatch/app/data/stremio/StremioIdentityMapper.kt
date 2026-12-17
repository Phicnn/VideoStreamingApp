package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.PlaybackSubject

/** Maps TMDb's IMDb id to Stremio protocol ids; no title fallback. */
object StremioIdentityMapper {
    private val IMDB = Regex("^tt\\d{5,}$")

    fun normalizeImdbId(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        return if (IMDB.matches(value)) value else null
    }

    fun streamId(subject: PlaybackSubject, imdbId: String?): String? {
        val tt = normalizeImdbId(imdbId) ?: return null
        return when (subject) {
            is PlaybackSubject.Movie -> tt
            is PlaybackSubject.SeriesEpisode -> "$tt:${subject.seasonNumber}:${subject.episodeNumber}"
        }
    }

    fun streamType(subject: PlaybackSubject): String = when (subject) {
        is PlaybackSubject.Movie -> "movie"
        is PlaybackSubject.SeriesEpisode -> "series"
    }

    /** Uses only actual metadata and the trusted normalized namespace of the installed add-on. */
    fun animeEpisode(
        meta: StremioMeta,
        video: StremioMetaVideo,
        providerNamespace: String,
    ): AnimeEpisodeIdentity? {
        if (providerNamespace.isBlank() || meta.type.isBlank() || meta.id.isBlank()) return null
        if (video.id.isNullOrBlank()) return null
        if (video.season?.let { it < 0 } == true || video.episode?.let { it < 0 } == true) return null
        return AnimeEpisodeIdentity(
            providerNamespace = providerNamespace,
            rawType = meta.type,
            rawMetaId = meta.id,
            rawVideoId = video.id,
            seasonNumber = video.season,
            episodeNumber = video.episode,
        )
    }
}
