package com.beswatch.app.data.library

import android.content.Context
import android.content.SharedPreferences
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
    private val hiddenPreferences: SharedPreferences? = null,
    private val mutex: Mutex = Mutex(),
) {
    constructor(context: Context) : this(
        { AppDatabase.getDatabase(context.applicationContext).historyDao() },
        context.applicationContext.getSharedPreferences(HIDDEN_DOCUMENT, Context.MODE_PRIVATE),
    )

    // Read on every query (all callers hold the mutex): hide/save through another store instance
    // for the same preference document must be visible immediately, without a per-instance cache.
    private fun hiddenIds(): Set<String> =
        hiddenPreferences?.getStringSet(HIDDEN_KEY, emptySet())?.toSet().orEmpty()

    private fun writeHidden(ids: Set<String>) {
        check(hiddenPreferences?.edit()?.putStringSet(HIDDEN_KEY, ids)?.commit() != false) {
            "Hidden TMDb continue items could not be saved"
        }
    }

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
                    if (id in hiddenIds()) writeHidden(hiddenIds() - id)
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
                    if (row.currentPosition < 0) 0L else row.currentPosition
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
                    val hidden = hiddenIds()
                    dao().getAllHistory().asSequence().mapNotNull { row ->
                        val parsed = TmdbLibraryKey.parse(row.id) as? TmdbLibraryKey.Parsed.Movie
                            ?: return@mapNotNull null
                        if (row.currentPosition <= 0 || row.id in hidden) return@mapNotNull null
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
                    if (id in hiddenIds()) writeHidden(hiddenIds() - id)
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

    suspend fun continuingEpisodes(limit: Int, excludeHidden: Boolean = false): List<TmdbEpisodeProgress> {
        if (limit <= 0) return emptyList()
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val hidden = if (excludeHidden) hiddenIds() else emptySet()
                    dao().getAllHistory().asSequence().mapNotNull { row ->
                        val key = TmdbLibraryKey.parse(row.id) as? TmdbLibraryKey.Parsed.Episode
                            ?: return@mapNotNull null
                        if (row.isFavorite || row.currentPosition <= 0 || row.currentPosition < 0 ||
                            row.seasonIndex != key.seasonNumber || row.episodeIndex != key.episodeNumber ||
                            row.id in hidden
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

    /** Hides only the canonical continue key; the stored position is never touched. */
    suspend fun hideMovie(movieId: Int): Result<Unit> {
        if (movieId <= 0) return Result.failure(IllegalArgumentException("Invalid TMDb movie id"))
        return hide(TmdbLibraryKey.movie(movieId))
    }

    /** Hides only the canonical continue key; the stored position is never touched. */
    suspend fun hideEpisode(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Result<Unit> {
        if (seriesId <= 0 || seasonNumber < 0 || episodeNumber < 0) {
            return Result.failure(IllegalArgumentException("Invalid TMDb episode progress"))
        }
        return hide(TmdbLibraryKey.episode(seriesId, seasonNumber, episodeNumber))
    }

    private suspend fun hide(key: String): Result<Unit> = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                writeHidden(hiddenIds() + key)
                Result.success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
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
        private const val HIDDEN_DOCUMENT = "tmdb_continue_hidden"
        private const val HIDDEN_KEY = "hidden"
    }
}
