package com.beswatch.app.data.library

/** Production movie progress bridge over the existing Room v1 table. */
class TmdbMovieProgressSink(
    private val store: TmdbLibraryStore,
) : MovieProgressSink {
    override suspend fun loadMovieProgress(movieId: Int): Long = store.loadMovieProgress(movieId)

    override suspend fun saveMovieProgress(
        movieId: Int,
        position: Long,
        title: String?,
        posterUrl: String?,
    ): Result<Unit> = store.saveMovieProgress(movieId, position, title, posterUrl)
}
