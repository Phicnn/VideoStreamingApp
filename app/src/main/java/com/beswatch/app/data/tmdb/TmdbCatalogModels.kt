package com.beswatch.app.data.tmdb

/** A TMDb list card. It is display metadata and must not be used as a source/playback identity. */
data class TmdbCatalogMovie(
    val id: Int,
    val title: String,
    val originalTitle: String,
    val year: String?,
    val overview: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double?,
    val voteCount: Int,
    val genreIds: List<Int>,
)

/** One validated TMDb result page. TMDb pages beyond the configured bound are never requested. */
data class TmdbCatalogPage(
    val page: Int,
    val totalPages: Int,
    val totalResults: Int,
    val items: List<TmdbCatalogMovie>,
) {
    val hasMore: Boolean get() = items.isNotEmpty() && page < totalPages && page < MAX_PAGE

    companion object {
        internal const val MAX_PAGE = 500
    }
}

/**
 * Public catalog failures intentionally omit URL, credentials, response bodies and causes.
 * UI layers can map these kinds to safe Turkish status text.
 */
sealed class TmdbCatalogException(message: String) : Exception(message) {
    object NotConfigured : TmdbCatalogException("TMDb is not configured")
    object Network : TmdbCatalogException("TMDb network failure")
    object Timeout : TmdbCatalogException("TMDb timeout")
    object Authentication : TmdbCatalogException("TMDb authentication failed")
    object NotFound : TmdbCatalogException("TMDb title not found")
    object InvalidResponse : TmdbCatalogException("Invalid TMDb response")
    object InvalidRequest : TmdbCatalogException("Invalid TMDb request")
    class Http(val status: Int) : TmdbCatalogException("TMDb HTTP failure")
    class RateLimited(val retryAfterSeconds: Long?) : TmdbCatalogException("TMDb rate limited")
}
