package com.beswatch.app.data.library

import android.content.Context
import com.beswatch.app.database.AppDatabase
import com.beswatch.app.database.HistoryDao
import com.beswatch.app.database.WatchHistoryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

/** A TMDb favorite read from the existing `watch_history` table; no new table or schema. */
data class TmdbFavorite(
    val movieId: Int,
    val title: String,
    val posterUrl: String?,
)

/**
 * Additive TMDb library persistence. It uses the same Room v1 table and existing DAO methods, so
 * Archive progress/favorites remain untouched and existing HistoryDao fakes do not need new methods.
 */
class TmdbLibraryStore internal constructor(
    private val dao: () -> HistoryDao,
    private val mutex: Mutex = Mutex(),
) {
    constructor(context: Context) : this({ AppDatabase.getDatabase(context.applicationContext).historyDao() })

    suspend fun isFavorite(movieId: Int): Boolean {
        if (movieId <= 0) return false
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    dao().getById(key(movieId))?.isFavorite == true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
            }
        }
    }

    suspend fun setFavorite(
        movieId: Int,
        title: String,
        posterUrl: String? = null,
        favorite: Boolean,
    ): Result<Unit> {
        if (movieId <= 0) return Result.failure(IllegalArgumentException("Invalid TMDb id"))
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val history = dao()
                    val id = key(movieId)
                    val previous = history.getById(id)
                    if (previous != null || favorite) {
                        val displayTitle = title.trim().takeIf { it.isNotEmpty() }
                            ?: previous?.title?.takeIf { it.isNotBlank() }
                            ?: "TMDb #$movieId"
                        val safePoster = safePoster(posterUrl) ?: previous?.posterUrl.orEmpty()
                        history.insertOrUpdate(
                            previous?.copy(
                                isFavorite = favorite,
                                title = displayTitle,
                                posterUrl = safePoster,
                            ) ?: WatchHistoryEntity(
                                id = id,
                                title = displayTitle,
                                posterUrl = safePoster,
                                currentPosition = 0,
                                seasonIndex = 0,
                                episodeIndex = 0,
                                isFavorite = favorite,
                            )
                        )
                    }
                    Result.success(Unit)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Result.failure(failure)
                }
            }
        }
    }

    suspend fun favorites(): List<TmdbFavorite> = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                dao().getFavorites().mapNotNull { row ->
                    val movieId = movieId(row.id) ?: return@mapNotNull null
                    if (!row.isFavorite) null
                    else TmdbFavorite(
                        movieId = movieId,
                        title = row.title.ifBlank { "TMDb #$movieId" },
                        posterUrl = safePoster(row.posterUrl),
                    )
                }.sortedWith(compareBy<TmdbFavorite> { it.title.lowercase(Locale.ROOT) }.thenBy { it.movieId })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    // ---------------------------------------------------------------- movie progress

    suspend fun saveMovieProgress(
        movieId: Int,
        position: Long,
        title: String? = null,
        posterUrl: String? = null,
    ): Result<Unit> {
        if (movieId <= 0 || position < 0) return Result.failure(IllegalArgumentException("Invalid TMDb movie progress"))
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val history = dao()
                    val id = TmdbLibraryKey.movie(movieId)
                    val previous = history.getById(id)
                    val displayTitle = title?.trim()?.takeIf { it.isNotEmpty() }
                        ?: previous?.title?.takeIf { it.isNotBlank() }
                        ?: "TMDb #$movieId"
                    val safePoster = safePoster(posterUrl) ?: previous?.posterUrl.orEmpty()
                    history.insertOrUpdate(
                        WatchHistoryEntity(
                            id = id,
                            title = displayTitle,
                            posterUrl = safePoster,
                            currentPosition = position,
                            seasonIndex = 0,
                            episodeIndex = 0,
                            isFavorite = previous?.isFavorite == true,
                        )
                    )
                    Result.success(Unit)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Result.failure(failure)
                }
            }
        }
    }

    suspend fun loadMovieProgress(movieId: Int): Long {
        if (movieId <= 0) return 0
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val row = dao().getById(TmdbLibraryKey.movie(movieId)) ?: return@withContext 0L
                    if (row.isFavorite || row.currentPosition < 0) 0L else row.currentPosition
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    0L
                }
            }
        }
    }

    suspend fun continuingMovies(limit: Int): List<TmdbMovieProgress> {
        if (limit <= 0) return emptyList()
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    dao().getAllHistory().asSequence().mapNotNull { row ->
                        val parsed = TmdbLibraryKey.parse(row.id) as? TmdbLibraryKey.Parsed.Movie
                            ?: return@mapNotNull null
                        if (row.isFavorite || row.currentPosition <= 0) return@mapNotNull null
                        TmdbMovieProgress(
                            movieId = parsed.id,
                            position = row.currentPosition,
                            title = row.title.ifBlank { "TMDb #${parsed.id}" },
                            posterUrl = safePoster(row.posterUrl),
                        )
                    }.sortedWith(compareBy<TmdbMovieProgress> { it.title.lowercase(Locale.ROOT) }.thenBy { it.movieId })
                        .take(limit)
                        .toList()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }
    }

    suspend fun clearMovieProgress(movieId: Int): Result<Unit> {
        if (movieId <= 0) return Result.failure(IllegalArgumentException("Invalid TMDb movie id"))
        return saveMovieProgress(movieId, 0)
    }

    // ---------------------------------------------------------------- TV additions

    suspend fun isSeriesFavorite(seriesId: Int): Boolean {
        if (seriesId <= 0) return false
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    dao().getById(TmdbLibraryKey.series(seriesId))?.isFavorite == true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
            }
        }
    }

    suspend fun setSeriesFavorite(
        seriesId: Int,
        title: String,
        posterUrl: String? = null,
        favorite: Boolean,
    ): Result<Unit> {
        if (seriesId <= 0) return Result.failure(IllegalArgumentException("Invalid TMDb series id"))
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val history = dao()
                    val id = TmdbLibraryKey.series(seriesId)
                    val previous = history.getById(id)
                    if (previous != null || favorite) {
                        val displayTitle = title.trim().takeIf { it.isNotEmpty() }
                            ?: previous?.title?.takeIf { it.isNotBlank() }
                            ?: "TMDb #$seriesId"
                        val safePoster = safePoster(posterUrl) ?: previous?.posterUrl.orEmpty()
                        // A series favorite is not an episode: position and episode sentinels are
                        // deliberately explicit so it can never be mistaken for watch progress.
                        history.insertOrUpdate(
                            previous?.copy(
                                isFavorite = favorite,
                                title = displayTitle,
                                posterUrl = safePoster,
                                currentPosition = 0,
                                seasonIndex = SERIES_FAVORITE_SENTINEL,
                                episodeIndex = SERIES_FAVORITE_SENTINEL,
                            ) ?: WatchHistoryEntity(
                                id = id,
                                title = displayTitle,
                                posterUrl = safePoster,
                                currentPosition = 0,
                                seasonIndex = SERIES_FAVORITE_SENTINEL,
                                episodeIndex = SERIES_FAVORITE_SENTINEL,
                                isFavorite = favorite,
                            )
                        )
                    }
                    Result.success(Unit)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Result.failure(failure)
                }
            }
        }
    }

    suspend fun seriesFavorites(): List<TmdbSeriesFavorite> = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                dao().getFavorites().mapNotNull { row ->
                    val key = TmdbLibraryKey.parse(row.id) as? TmdbLibraryKey.Parsed.Series
                        ?: return@mapNotNull null
                    if (!row.isFavorite) null
                    else TmdbSeriesFavorite(
                        seriesId = key.id,
                        title = row.title.ifBlank { "TMDb #${key.id}" },
                        posterUrl = safePoster(row.posterUrl),
                    )
                }.sortedWith(
                    compareBy<TmdbSeriesFavorite> { it.title.lowercase(Locale.ROOT) }
                        .thenBy { it.seriesId }
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    suspend fun saveEpisodeProgress(
        seriesId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
        position: Long,
        title: String? = null,
        posterUrl: String? = null,
    ): Result<Unit> {
        if (seriesId <= 0 || seasonNumber < 0 || episodeNumber < 0 || position < 0) {
            return Result.failure(IllegalArgumentException("Invalid TMDb episode progress"))
        }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val history = dao()
                    val id = TmdbLibraryKey.episode(seriesId, seasonNumber, episodeNumber)
                    val previous = history.getById(id)
                    val displayTitle = title?.trim()?.takeIf { it.isNotEmpty() }
                        ?: previous?.title?.takeIf { it.isNotBlank() }
                        ?: "TMDb S${seasonNumber}E$episodeNumber"
                    val safePoster = safePoster(posterUrl) ?: previous?.posterUrl.orEmpty()
                    history.insertOrUpdate(
                        WatchHistoryEntity(
                            id = id,
                            title = displayTitle,
                            posterUrl = safePoster,
                            currentPosition = position,
                            seasonIndex = seasonNumber,
                            episodeIndex = episodeNumber,
                            isFavorite = false,
                        )
                    )
                    Result.success(Unit)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Result.failure(failure)
                }
            }
        }
    }

    suspend fun loadEpisodeProgress(
        seriesId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
    ): Long {
        if (seriesId <= 0 || seasonNumber < 0 || episodeNumber < 0) return 0
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val key = TmdbLibraryKey.episode(seriesId, seasonNumber, episodeNumber)
                    val row = dao().getById(key) ?: return@withContext 0L
                    val parsed = TmdbLibraryKey.parse(row.id) as? TmdbLibraryKey.Parsed.Episode
                    if (parsed == null ||
                        parsed.seasonNumber != row.seasonIndex ||
                        parsed.episodeNumber != row.episodeIndex ||
                        row.isFavorite ||
                        row.currentPosition < 0
                    ) {
                        0L
                    } else {
                        row.currentPosition
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    0L
                }
            }
        }
    }

    suspend fun continuingEpisodes(limit: Int): List<TmdbEpisodeProgress> {
        if (limit <= 0) return emptyList()
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    dao().getAllHistory().asSequence().mapNotNull { row ->
                        val key = TmdbLibraryKey.parse(row.id) as? TmdbLibraryKey.Parsed.Episode
                            ?: return@mapNotNull null
                        if (row.isFavorite || row.currentPosition <= 0 || row.currentPosition < 0 ||
                            row.seasonIndex != key.seasonNumber || row.episodeIndex != key.episodeNumber
                        ) {
                            return@mapNotNull null
                        }
                        TmdbEpisodeProgress(
                            seriesId = key.seriesId,
                            seasonNumber = key.seasonNumber,
                            episodeNumber = key.episodeNumber,
                            position = row.currentPosition,
                            title = row.title.ifBlank {
                                "TMDb S${key.seasonNumber}E${key.episodeNumber}"
                            },
                            posterUrl = safePoster(row.posterUrl),
                        )
                    }.distinctBy { Triple(it.seriesId, it.seasonNumber, it.episodeNumber) }
                        .sortedWith(
                            compareBy<TmdbEpisodeProgress> { it.title.lowercase(Locale.ROOT) }
                                .thenBy { it.seriesId }
                                .thenBy { it.seasonNumber }
                                .thenBy { it.episodeNumber }
                        )
                        .take(limit)
                        .toList()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }
    }

    private fun safePoster(value: String?): String? = value?.trim()?.takeIf {
        Regex("https://image\\.tmdb\\.org/t/p/(?:w500|w780)/[A-Za-z0-9_-]{1,180}\\.(?:jpg|png|webp)")
            .matches(it)
    }

    companion object {
        fun key(movieId: Int): String = "$PREFIX$movieId"

        fun movieId(id: String): Int? {
            if (!id.startsWith(PREFIX)) return null
            val raw = id.removePrefix(PREFIX)
            if (!raw.matches(Regex("[1-9][0-9]{0,9}"))) return null
            return raw.toIntOrNull()
        }

        private const val PREFIX = "tmdb:movie:"
        private const val SERIES_FAVORITE_SENTINEL = -1
    }
}
