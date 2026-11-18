package com.beswatch.app.data.library

/**
 * Home shows one series continue card per series. A recorded last-opened episode wins; otherwise
 * the highest season/episode with verified progress is used as a deterministic fallback.
 */
object SeriesContinuePicker {
    fun latestPerSeries(
        episodes: List<TmdbEpisodeProgress>,
        last: (Int) -> EpisodeRef?,
    ): List<TmdbEpisodeProgress> = episodes
        .groupBy { it.seriesId }
        .values
        .mapNotNull { rows ->
            val recorded = last(rows.first().seriesId)
            rows.firstOrNull {
                it.seasonNumber == recorded?.seasonNumber &&
                    it.episodeNumber == recorded?.episodeNumber
            } ?: rows.maxWithOrNull(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        }
}
