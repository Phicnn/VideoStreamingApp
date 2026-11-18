package com.beswatch.app.data.library

/** A real TMDb episode identity, never a title-only match. */
data class EpisodeRef(val seasonNumber: Int, val episodeNumber: Int)

/**
 * Deterministic next-episode navigation over the actual TMDb season/episode numbers. It never
 * invents an episode at the end of a series, crosses into a season with no episodes, or rewrites
 * the previous episode's URL.
 */
object EpisodeNavigation {
    fun next(
        currentSeason: Int,
        currentEpisode: Int,
        episodesBySeason: Map<Int, List<EpisodeRef>>,
    ): EpisodeRef? {
        if (currentSeason < 0 || currentEpisode < 0) return null
        val seasons = episodesBySeason.keys.filter { it >= 0 }.sorted()
        if (currentSeason !in episodesBySeason) {
            return episodesBySeason[seasons.firstOrNull { it > currentSeason }]
                ?.minByOrNull { it.episodeNumber }
                ?.takeIf { it.episodeNumber >= 0 }
        }
        val current = episodesBySeason.getValue(currentSeason)
            .filter { it.episodeNumber >= 0 }
            .distinctBy { it.episodeNumber }
            .sortedBy { it.episodeNumber }
        current.firstOrNull { it.episodeNumber > currentEpisode }?.let { return it }
        for (season in seasons.filter { it > currentSeason }) {
            val candidate = episodesBySeason.getValue(season)
                .filter { it.episodeNumber >= 0 }
                .distinctBy { it.episodeNumber }
                .minByOrNull { it.episodeNumber }
            if (candidate != null) return EpisodeRef(season, candidate.episodeNumber)
        }
        return null
    }

    fun previous(
        currentSeason: Int,
        currentEpisode: Int,
        episodesBySeason: Map<Int, List<EpisodeRef>>,
    ): EpisodeRef? {
        if (currentSeason < 0 || currentEpisode < 0) return null
        val seasons = episodesBySeason.keys.filter { it >= 0 }.sorted()
        if (currentSeason !in episodesBySeason) return null
        val current = episodesBySeason.getValue(currentSeason)
            .filter { it.episodeNumber >= 0 }
            .distinctBy { it.episodeNumber }
            .sortedBy { it.episodeNumber }
        current.lastOrNull { it.episodeNumber < currentEpisode }?.let { return it }
        for (season in seasons.filter { it < currentSeason }.sortedDescending()) {
            val candidate = episodesBySeason.getValue(season)
                .filter { it.episodeNumber >= 0 }
                .distinctBy { it.episodeNumber }
                .maxByOrNull { it.episodeNumber }
            if (candidate != null) return EpisodeRef(season, candidate.episodeNumber)
        }
        return null
    }
}
