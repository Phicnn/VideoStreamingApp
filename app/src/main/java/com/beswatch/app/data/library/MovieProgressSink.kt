package com.beswatch.app.data.library

/** Progress boundary for a TMDb movie. Debug/test harnesses may supply an isolated sink. */
interface MovieProgressSink {
    suspend fun loadMovieProgress(movieId: Int): Long

    suspend fun saveMovieProgress(
        movieId: Int,
        position: Long,
        title: String? = null,
        posterUrl: String? = null,
    ): Result<Unit>
}
