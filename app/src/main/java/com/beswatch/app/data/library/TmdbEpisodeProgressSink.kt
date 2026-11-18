package com.beswatch.app.data.library

/** Production bridge from the player to the existing Room v1 episode-progress methods. */
class TmdbEpisodeProgressSink(
    private val store: TmdbLibraryStore,
) : EpisodeProgressSink {
    override suspend fun loadEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Long =
        store.loadEpisodeProgress(seriesId, seasonNumber, episodeNumber)

    override suspend fun saveEpisodeProgress(
        seriesId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
        position: Long,
        title: String?,
        posterUrl: String?,
    ): Result<Unit> = store.saveEpisodeProgress(seriesId, seasonNumber, episodeNumber, position, title, posterUrl)
}
