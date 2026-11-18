package com.beswatch.app.data.library

/**
 * Canonical collision-safe keys for the additive TMDb rows in the existing `watch_history` table.
 *
 * Film and TV numeric IDs may overlap, so the media prefix is mandatory. Episode keys carry the
 * real TMDb season and episode numbers and are independent from a series favorite key.
 */
object TmdbLibraryKey {
    private const val MOVIE_PREFIX = "tmdb:movie:"
    private const val SERIES_PREFIX = "tmdb:tv:"

    sealed interface Parsed {
        data class Movie(val id: Int) : Parsed
        data class Series(val id: Int) : Parsed
        data class Episode(val seriesId: Int, val seasonNumber: Int, val episodeNumber: Int) : Parsed
    }

    fun movie(id: Int): String {
        require(id > 0) { "Invalid TMDb movie id" }
        return MOVIE_PREFIX + id
    }

    fun series(id: Int): String {
        require(id > 0) { "Invalid TMDb series id" }
        return SERIES_PREFIX + id
    }

    fun episode(seriesId: Int, seasonNumber: Int, episodeNumber: Int): String {
        require(seriesId > 0) { "Invalid TMDb series id" }
        require(seasonNumber >= 0) { "Invalid TMDb season number" }
        require(episodeNumber >= 0) { "Invalid TMDb episode number" }
        return SERIES_PREFIX + seriesId + ":s" + seasonNumber.pad() + "e" + episodeNumber.pad()
    }

    /**
     * Parses only the exact canonical form produced by [movie], [series] and [episode]. Leading
     * zero variants such as `s1e2` or `s001e002` are rejected instead of creating duplicate rows.
     */
    fun parse(value: String): Parsed? {
        MOVIE.matchEntire(value)?.let { match ->
            val id = match.groupValues[1].toIntOrNull() ?: return null
            return if (id > 0) Parsed.Movie(id) else null
        }
        SERIES.matchEntire(value)?.let { match ->
            val id = match.groupValues[1].toIntOrNull() ?: return null
            return if (id > 0) Parsed.Series(id) else null
        }
        EPISODE.matchEntire(value)?.let { match ->
            val seriesId = match.groupValues[1].toIntOrNull() ?: return null
            val season = match.groupValues[2].toIntOrNull() ?: return null
            val episode = match.groupValues[3].toIntOrNull() ?: return null
            if (seriesId <= 0 || season < 0 || episode < 0) return null
            if (episode(seriesId, season, episode) != value) return null
            return Parsed.Episode(seriesId, season, episode)
        }
        return null
    }

    fun movieId(value: String): Int? = (parse(value) as? Parsed.Movie)?.id

    fun seriesId(value: String): Int? = (parse(value) as? Parsed.Series)?.id

    fun episodeParts(value: String): Triple<Int, Int, Int>? =
        (parse(value) as? Parsed.Episode)?.let { Triple(it.seriesId, it.seasonNumber, it.episodeNumber) }

    private fun Int.pad(): String = toString().padStart(2, '0')

    // A maximum of ten decimal digits keeps the numeric conversion bounded before toIntOrNull
    // performs the actual overflow check. Two digits is the minimum canonical episode form.
    private val MOVIE = Regex("^tmdb:movie:([1-9][0-9]{0,9})$")
    private val SERIES = Regex("^tmdb:tv:([1-9][0-9]{0,9})$")
    private val EPISODE = Regex("^tmdb:tv:([1-9][0-9]{0,9}):s([0-9]{2,10})e([0-9]{2,10})$")
}
