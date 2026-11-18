package com.beswatch.app.data.library

/** A series favorite. It deliberately has no episode number or position. */
data class TmdbSeriesFavorite(
    val seriesId: Int,
    val title: String,
    val posterUrl: String?,
)

/** Additive movie progress read; the key is `tmdb:movie:<id>`, never a URL. */
data class TmdbMovieProgress(
    val movieId: Int,
    val position: Long,
    val title: String,
    val posterUrl: String?,
)

/** Additive episode progress read; the key contains the real TMDb season and episode numbers. */
data class TmdbEpisodeProgress(
    val seriesId: Int,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val position: Long,
    val title: String,
    val posterUrl: String?,
)
