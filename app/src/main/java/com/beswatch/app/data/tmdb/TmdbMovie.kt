package com.beswatch.app.data.tmdb

import java.text.Normalizer
import java.util.Locale

/** Optional display metadata only; never an app content identity or playback descriptor. */
data class TmdbMovie(
    val id: Int,
    val title: String,
    val originalTitle: String,
    val year: String,
    val overview: String?,
    val rating: Double?,
    val voteCount: Int,
    val genres: List<String>,
    val cast: List<String>,
    val directors: List<String>,
    val posterUrl: String?,
    val backdropUrl: String?,
    val genreIds: List<Int> = emptyList(),
    val runtimeMinutes: Int? = null,
    val imdbId: String? = null,
) {
    fun matches(sourceTitle: String, sourceDate: String?): Boolean =
        TmdbMatch.year(sourceDate) == year && TmdbMatch.title(sourceTitle).let {
            it.isNotEmpty() && (it == TmdbMatch.title(title) || it == TmdbMatch.title(originalTitle))
        }
}

internal object TmdbMatch {
    fun title(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{Nd}]+"), " ").trim()

    fun year(value: String?): String? = value?.trim()?.takeIf {
        Regex("[0-9]{4}(?:-[0-9]{2}(?:-[0-9]{2})?)?").matches(it)
    }?.take(4)

    fun image(path: String?, width: Int = 500): String? = path?.takeIf {
        width in setOf(500, 780) && Regex("/[A-Za-z0-9_-]{1,180}\\.(jpg|png|webp)").matches(it)
    }?.let { "https://image.tmdb.org/t/p/w$width$it" }
}
