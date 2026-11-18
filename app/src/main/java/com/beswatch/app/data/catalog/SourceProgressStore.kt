package com.beswatch.app.data.catalog

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class SourceProgress(val ref: SourceResumeRef, val title: String, val position: Long, val duration: Long,
    val hidden: Boolean = false) {
    val fraction: Float get() = (position.toDouble() / duration).toFloat()
}

/** Separate from Archive history and URL history. Operations are queued before leaving a player. */
internal class SourceProgressStore(private val preferences: SharedPreferences) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    suspend fun load(ref: SourceResumeRef): Long = read().firstOrNull { it.ref == ref }?.position ?: 0L

    suspend fun continuing(): List<SourceProgress> = read().filterNot { it.hidden }.take(10)

    fun save(ref: SourceResumeRef, title: String, position: Long, duration: Long) = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        mutex.withLock { withContext(Dispatchers.IO) {
            try {
                if (duration <= 0) return@withContext
                val previous = decode()
                val remaining = previous.filterNot { it.ref == ref }
                val next = if (position in 1 until duration) {
                    listOf(SourceProgress(ref, displayTitle(title), position, duration)) + remaining
                } else remaining
                if (previous != next) preferences.edit().putString(DOCUMENT, encode(next)).apply()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Optional progress must not interrupt playback. */ }
        } }
    }

    fun hide(ref: SourceResumeRef) = scope.async(start = CoroutineStart.UNDISPATCHED) {
        mutex.withLock { withContext(Dispatchers.IO) {
            try {
                val previous = preferences.getString(DOCUMENT, null)
                val next = decode().map { if (it.ref == ref) it.copy(hidden = true) else it }
                if (!preferences.edit().putString(DOCUMENT, encode(next)).commit()) {
                    preferences.edit().putString(DOCUMENT, previous).commit()
                    error("Hidden items could not be saved")
                }
                Result.success(Unit)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { Result.failure<Unit>(failure) }
        } }
    }

    private suspend fun read(): List<SourceProgress> = mutex.withLock {
        try { decode() } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { emptyList() }
    }

    private fun decode(): List<SourceProgress> {
        val raw = preferences.getString(DOCUMENT, null) ?: return emptyList()
        check(raw.length <= MAX_LENGTH)
        val entries = JSONArray(raw)
        check(entries.length() <= MAX_ROWS)
        return (0 until entries.length()).mapNotNull { index ->
            val row = entries.optJSONObject(index) ?: return@mapNotNull null
            val ref = SourceResumeRef.from(row.optString("provider"), row.optString("source"), row.optString("id"))
                ?: return@mapNotNull null
            val position = row.optLong("position")
            val duration = row.optLong("duration")
            if (position !in 1 until duration) return@mapNotNull null
            SourceProgress(ref, displayTitle(row.optString("title")), position, duration, row.optBoolean("hidden"))
        }.distinctBy(SourceProgress::ref)
    }

    private fun encode(rows: List<SourceProgress>): String = JSONArray().apply {
        rows.take(MAX_ROWS).forEach { row ->
            put(JSONObject().put("provider", row.ref.provider.name).put("source", row.ref.sourceDigest)
                .put("id", row.ref.itemId).put("title", row.title).put("position", row.position)
                .put("duration", row.duration).put("hidden", row.hidden))
        }
    }.toString()

    private fun displayTitle(title: String): String = title.replace(urlInTitle, "").filterNot(Char::isISOControl)
        .trim().take(240).ifBlank { "Video" }

    companion object {
        internal const val DOCUMENT = "progress"
        private const val MAX_ROWS = 50
        private const val MAX_LENGTH = 128 * 1024
        private val urlInTitle = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
        @Volatile private var instance: SourceProgressStore? = null

        fun get(context: Context): SourceProgressStore = instance ?: synchronized(this) {
            instance ?: SourceProgressStore(context.applicationContext.getSharedPreferences("source_continue", Context.MODE_PRIVATE))
                .also { instance = it }
        }
    }
}
