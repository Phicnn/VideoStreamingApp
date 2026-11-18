package com.beswatch.app.data.playback

import com.beswatch.app.data.library.TmdbLibraryKey

/**
 * Typed playback identity. A movie and a series episode may share a numeric TMDb id, so the
 * variant is part of the identity and must never be inferred from a title or an opaque URL.
 *
 * The library key is the canonical Room v1 key; no second persistence identity is introduced.
 */
sealed interface PlaybackSubject {
    data class Movie(val tmdbId: Int) : PlaybackSubject {
        init { require(tmdbId > 0) { "Invalid TMDb movie id" } }
    }

    data class SeriesEpisode(
        val seriesId: Int,
        val seasonNumber: Int,
        val episodeNumber: Int,
    ) : PlaybackSubject {
        init {
            require(seriesId > 0) { "Invalid TMDb series id" }
            require(seasonNumber >= 0) { "Invalid TMDb season number" }
            require(episodeNumber >= 0) { "Invalid TMDb episode number" }
        }
    }

    val libraryKey: String
        get() = when (this) {
            is Movie -> TmdbLibraryKey.movie(tmdbId)
            is SeriesEpisode -> TmdbLibraryKey.episode(seriesId, seasonNumber, episodeNumber)
        }
}
