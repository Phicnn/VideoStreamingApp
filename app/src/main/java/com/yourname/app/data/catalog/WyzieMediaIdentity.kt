package com.yourname.app.data.catalog

/** A film ID, or a show ID qualified by an explicit season and episode. */
data class WyzieMediaIdentity private constructor(val id: String, val season: Int?, val episode: Int?) {
    companion object {
        private val tmdb = Regex("[1-9][0-9]{0,9}")
        private val imdb = Regex("tt[0-9]{7,10}")
        private val seasonNumber = Regex("(?:0|[1-9][0-9]{0,3})")
        private val episodeNumber = Regex("[1-9][0-9]{0,3}")

        internal fun validTmdb(id: String) = tmdb.matches(id) && id.toIntOrNull() != null
        internal fun validImdb(id: String) = imdb.matches(id) && id.drop(2).any { it != '0' }

        internal fun from(id: String?, season: String? = null, episode: String? = null): WyzieMediaIdentity? {
            if (id == null || !(validTmdb(id) || validImdb(id))) return null
            if (season == null && episode == null) return WyzieMediaIdentity(id, null, null)
            if (season == null || episode == null || !seasonNumber.matches(season) || !episodeNumber.matches(episode)) return null
            return WyzieMediaIdentity(id, season.toInt(), episode.toInt())
        }
    }
}
