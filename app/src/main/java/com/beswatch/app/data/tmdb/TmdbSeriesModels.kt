package com.beswatch.app.data.tmdb

/**
 * A TMDb TV list card. Display metadata only; never a source or playback identity.
 *
 * `firstAirYear` is the series first-air year and must not be confused with an episode air
 * date. Missing optional metadata is represented as null.
 */
data class TmdbCatalogSeries(
    val id: Int,
    val name: String,
    val originalName: String,
    val firstAirYear: String?,
    val overview: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double?,
    val voteCount: Int,
    val genreIds: List<Int>,
)

/** One validated TMDb TV result page; pages beyond the shared bound are never requested. */
data class TmdbSeriesPage(
    val page: Int,
    val totalPages: Int,
    val totalResults: Int,
    val items: List<TmdbCatalogSeries>,
) {
    val hasMore: Boolean get() = items.isNotEmpty() && page < totalPages && page < MAX_PAGE

    companion object {
        internal const val MAX_PAGE = 500
    }
}

/**
 * A TMDb series detail. Seasons are summaries; episode lists are loaded lazily per season.
 * Season 0 (specials) is a valid season number and is never filtered out.
 */
data class TmdbSeries(
    val id: Int,
    val name: String,
    val originalName: String,
    val firstAirDate: String?,
    val lastAirDate: String?,
    val status: String?,
    val numberOfSeasons: Int?,
    val numberOfEpisodes: Int?,
    val overview: String?,
    val rating: Double?,
    val voteCount: Int,
    val genres: List<String>,
    val genreIds: List<Int>,
    val cast: List<String>,
    val creators: List<String>,
    val posterUrl: String?,
    val backdropUrl: String?,
    val externalIds: TmdbExternalIds,
    val seasons: List<TmdbSeasonSummary>,
)

/** A season row embedded in a series detail; episodes are not embedded here. */
data class TmdbSeasonSummary(
    val seasonNumber: Int,
    val name: String?,
    val overview: String?,
    val airDate: String?,
    val posterUrl: String?,
    val episodeCount: Int?,
)

/** A season detail with its TMDb episode list. Duplicate episode numbers are removed. */
data class TmdbSeason(
    val seriesId: Int,
    val seasonNumber: Int,
    val name: String?,
    val overview: String?,
    val airDate: String?,
    val posterUrl: String?,
    val cast: List<String>,
    val episodes: List<TmdbEpisode>,
)

/**
 * One TMDb episode. `seasonNumber` and `episodeNumber` are the exact TMDb values; they are never
 * converted to zero-based indexes. Missing overview/date/runtime/still/name remains null.
 */
data class TmdbEpisode(
    val seriesId: Int,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val name: String?,
    val overview: String?,
    val airDate: String?,
    val runtimeMinutes: Int?,
    val stillUrl: String?,
    val rating: Double?,
    val voteCount: Int,
    val guestStars: List<String>,
    val directors: List<String>,
    val writers: List<String>,
    val externalIds: TmdbExternalIds,
)

/** Optional TMDb external IDs; an absent or invalid ID is null rather than an empty identifier. */
data class TmdbExternalIds(
    val imdbId: String? = null,
    val tvdbId: Int? = null,
)
