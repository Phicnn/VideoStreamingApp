package com.yourname.app.data.archive

import android.content.Context
import android.content.SharedPreferences
import com.yourname.app.database.AppDatabase
import com.yourname.app.database.HistoryDao
import com.yourname.app.database.WatchHistoryEntity
import com.yourname.app.data.catalog.ContentId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shared ordering also makes a newly opened player wait for the previous player's final save. */
class ArchiveProgressStore internal constructor(private val hiddenPreferences: SharedPreferences? = null, private val dao: () -> HistoryDao) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private var hiddenCache: Set<String>? = null
    private fun hiddenIds(): Set<String> = hiddenCache ?: hiddenPreferences?.getStringSet("hidden", emptySet())?.toSet().orEmpty().also { hiddenCache = it }
    private fun writeHidden(ids: Set<String>) {
        check(hiddenPreferences?.edit()?.putStringSet("hidden", ids)?.commit() != false) { "Hidden items could not be saved" }
        hiddenCache = ids
    }
    fun hide(identifier: String) = scope.async(start = CoroutineStart.UNDISPATCHED) {
        mutex.withLock { withContext(Dispatchers.IO) {
            try {
                require(ArchiveSource.validIdentifier(identifier))
                writeHidden(hiddenIds() + identifier)
                Result.success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure<Unit>(failure)
            }
        } }
    }

    // Favorite operations deliberately propagate storage failures to their user-visible Retry flows.
    /** Read-only compatibility bridge. Only the validated feature_films namespace can access legacy rows. */
    suspend fun isFavorite(contentId: ContentId?): Boolean = contentId?.archiveIdentifier?.let { isFavorite(it) } ?: false

    suspend fun isFavorite(identifier: String): Boolean {
        require(ArchiveSource.validIdentifier(identifier))
        return mutex.withLock { withContext(Dispatchers.IO) { dao().getById(key(identifier))?.isFavorite ?: false } }
    }

    suspend fun favorites(): List<ArchiveEntry> = mutex.withLock {
        withContext(Dispatchers.IO) {
            dao().getArchiveFavorites().mapNotNull { row ->
                val identifier = row.id.removePrefix("archive:")
                if (!row.id.startsWith("archive:") || !row.isFavorite || !ArchiveSource.validIdentifier(identifier)) null
                else ArchiveEntry(identifier, row.title.ifBlank { identifier }, null)
            }
        }
    }

    fun setFavorite(identifier: String, favorite: Boolean, title: String? = null) = scope.async(start = CoroutineStart.UNDISPATCHED) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    require(ArchiveSource.validIdentifier(identifier))
                    val history = dao()
                    val previous = history.getById(key(identifier))
                    if (previous != null || favorite) {
                        val displayTitle = title?.takeIf { it.isNotBlank() } ?: previous?.title ?: identifier
                        history.insertOrUpdate(previous?.copy(isFavorite = favorite, title = displayTitle) ?:
                            WatchHistoryEntity(key(identifier), displayTitle, "", 0, 0, 0, favorite))
                    }
                    Result.success(Unit)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Result.failure<Unit>(failure)
                }
            }
        }
    }

    suspend fun load(contentId: ContentId?): Long = contentId?.archiveIdentifier?.let { load(it) } ?: 0L

    suspend fun load(identifier: String): Long {
        if (!ArchiveSource.validIdentifier(identifier)) return 0
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    validPosition(dao().getById(key(identifier))?.currentPosition ?: 0)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    0L // Persistence is optional; a database failure must not prevent playback.
                }
            }
        }
    }

    suspend fun continuing(): List<ArchiveEntry> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val hidden = hiddenIds()
            val limit = (CONTINUE_LIMIT.toLong() + hidden.size).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            dao().getArchiveProgress(limit).mapNotNull { row ->
                val identifier = row.id.removePrefix("archive:")
                if (!row.id.startsWith("archive:") || row.currentPosition <= 0 || !ArchiveSource.validIdentifier(identifier) || identifier in hidden) null
                else ArchiveEntry(identifier, row.title.ifBlank { identifier }, null)
            }.take(CONTINUE_LIMIT)
        }
    }

    /** Watched fraction (0..1) for the continue row; stored next to the hidden set, no schema change. */
    fun rememberFraction(identifier: String, position: Long, duration: Long) {
        val prefs = hiddenPreferences ?: return
        if (duration <= 0L) { prefs.edit().remove(fractionKey(identifier)).apply(); return }
        val value = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        prefs.edit().putFloat(fractionKey(identifier), value).apply()
    }

    fun fractionOf(identifier: String): Float =
        hiddenPreferences?.getFloat(fractionKey(identifier), 0f) ?: 0f

    private fun fractionKey(identifier: String) = "fraction_$identifier"
    fun save(identifier: String, position: Long, title: String? = null) = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        if (!ArchiveSource.validIdentifier(identifier)) return@launch
        mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val history = dao()
                    val previous = history.getById(key(identifier))
                    val displayTitle = title?.takeIf { it.isNotBlank() } ?: previous?.title ?: identifier
                    history.insertOrUpdate(previous?.copy(currentPosition = validPosition(position), title = displayTitle) ?:
                        WatchHistoryEntity(key(identifier), displayTitle, "", validPosition(position), 0, 0, false))
                    if (identifier in hiddenIds()) writeHidden(hiddenIds() - identifier)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the in-memory position and allow playback/Retry to continue.
                }
            }
        }
    }

    companion object {
        internal const val CONTINUE_LIMIT = 10
        @Volatile private var instance: ArchiveProgressStore? = null

        fun get(context: Context): ArchiveProgressStore = instance ?: synchronized(this) {
            val application = context.applicationContext
            instance ?: ArchiveProgressStore(application.getSharedPreferences("archive_continue_hidden", Context.MODE_PRIVATE)) { AppDatabase.getDatabase(application).historyDao() }
                .also { instance = it }
        }

        internal fun key(identifier: String) = "archive:$identifier"

        internal fun validPosition(position: Long, duration: Long = -1): Long =
            if (position < 0 || (duration > 0 && position >= duration)) 0 else position
    }
}
