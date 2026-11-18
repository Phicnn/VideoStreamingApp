package com.beswatch.app.data.library

/**
 * Progress boundary used by the player. Production uses [TmdbLibraryStore]; debug/test
 * harnesses can provide an isolated sink so controlled clips never write to the user DB.
 */
interface EpisodeProgressSink {
    suspend fun loadEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Long

    suspend fun saveEpisodeProgress(
        seriesId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
        position: Long,
        title: String? = null,
        posterUrl: String? = null,
    ): Result<Unit>
}
