package com.yourname.app.data.catalog

import android.content.Context
import android.content.SharedPreferences
import com.yourname.app.data.archive.SavedArchiveSourceStore
import org.json.JSONArray
import org.json.JSONObject

/** Separate from browsing history. One atomic document includes the legacy migration tombstone. */
data class RegisteredSource(val source: HomeSource, val enabled: Boolean, val count: Int?, val status: String)

class SourceRegistryStore internal constructor(private val preferences: SharedPreferences, private val legacyArchive: () -> Boolean) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("source_registry", Context.MODE_PRIVATE),
        { SavedArchiveSourceStore(context).getSavedUrl() != null })
    fun read(): List<RegisteredSource> = synchronized(lock) {
        val raw = preferences.all[DOCUMENT]
        if (raw == null) {
            val initial = if (legacyArchive()) listOf(RegisteredSource(requireNotNull(HomeSources.fromUrl(com.yourname.app.data.archive.ArchiveSource.CANONICAL_URL)).copy(revision = 1), true, null, "LEGACY")) else emptyList()
            write(initial, null, 1)
            initial
        } else decode(raw)
    }
    fun enabledSources() = read().filter { it.enabled }.map { it.source }
    fun confirm(source: HomeSource, count: Int): Result<Unit> = change { rows, revision ->
        require(count in 0..2000)
        val normalized = requireNotNull(HomeSources.fromUrl(source.url))
        require(normalized.key == source.key)
        check(rows.none { it.source.key == source.key }) { "Source already exists" }
        check(rows.size < HomeSources.MAX_SOURCES) { "Source limit reached" }
        rows + RegisteredSource(normalized.copy(revision = revision), true, count, if (count == 0) "EMPTY" else "READY")
    }
    fun setEnabled(key: String, enabled: Boolean): Result<Unit> = change { rows, revision ->
        check(rows.any { it.source.key == key })
        rows.map { if (it.source.key == key) it.copy(enabled = enabled, source = it.source.copy(revision = revision)) else it }
    }
    fun remove(key: String): Result<Unit> = change { rows, _ ->
        check(rows.any { it.source.key == key })
        rows.filterNot { it.source.key == key }
    }
    fun analyzed(key: String, revision: Long, count: Int?, error: String? = null): Result<Unit> = change { rows, nextRevision ->
        require(count == null || count in 0..2000)
        require(error == null || error in ERRORS)
        check(rows.any { it.source.key == key && it.source.revision == revision }) { "Source changed" }
        rows.map { if (it.source.key == key) it.copy(source = it.source.copy(revision = nextRevision),
            count = count ?: it.count, status = error ?: if (count == 0) "EMPTY" else "READY") else it }
    }
    private fun next(value: Long): Long { check(value < Long.MAX_VALUE); return value + 1 }
    private fun change(transform: (List<RegisteredSource>, Long) -> List<RegisteredSource>): Result<Unit> = runCatching {
        synchronized(lock) {
            val rows = read()
            val previous = preferences.all[DOCUMENT] as String
            val revision = next(JSONObject(previous).getLong("generation"))
            write(transform(rows, revision), previous, revision)
        }
    }
    private fun decode(raw: Any): List<RegisteredSource> {
        check(raw is String && raw.length <= MAX_DOCUMENT) { "Unreadable registry" }
        val json = JSONObject(raw)
        check(json.get("version") == 1 && json.get("legacyArchiveImported") == true) { "Unsupported registry" }
        val generation = json.get("generation") as? Number ?: error("Invalid generation")
        check(generation.toLong() >= 1 && generation.toDouble() == generation.toLong().toDouble())
        val entries = json.getJSONArray("entries")
        check(entries.length() <= HomeSources.MAX_SOURCES)
        val rows = (0 until entries.length()).map { index ->
            val item = entries.getJSONObject(index)
            val url = item.getString("url")
            val source = requireNotNull(HomeSources.fromUrl(url))
            check(item.get("enabled") is Boolean)
            val revision = item.get("revision") as? Number ?: error("Invalid revision")
            check(revision.toLong() in 0..generation.toLong() && revision.toDouble() == revision.toLong().toDouble())
            val count = if (item.isNull("count")) null else {
                val number = item.get("count") as? Number ?: error("Invalid count")
                check(number.toInt() in 0..2000 && number.toDouble() == number.toInt().toDouble()); number.toInt()
            }
            val status = item.getString("status")
            check(status in STATUSES)
            RegisteredSource(source.copy(revision = revision.toLong()), item.getBoolean("enabled"), count, status)
        }
        check(rows.distinctBy { it.source.key }.size == rows.size)
        return rows
    }
    private fun write(rows: List<RegisteredSource>, previous: String?, generation: Long) {
        val entries = JSONArray()
        rows.forEach { row -> entries.put(JSONObject().put("url", row.source.url).put("enabled", row.enabled)
            .put("revision", row.source.revision).put("count", row.count ?: JSONObject.NULL).put("status", row.status)) }
        val json = JSONObject().put("version", 1).put("legacyArchiveImported", true).put("generation", generation).put("entries", entries).toString()
        check(json.length <= MAX_DOCUMENT)
        if (!preferences.edit().putString(DOCUMENT, json).commit()) {
            // commit() can publish to the preference memory map even when its disk write fails.
            val rollback = preferences.edit()
            if (previous == null) rollback.remove(DOCUMENT) else rollback.putString(DOCUMENT, previous)
            rollback.commit()
            error("Registry write failed")
        }
    }
    companion object {
        internal const val DOCUMENT = "document"
        private const val MAX_DOCUMENT = 256 * 1024
        private val lock = Any()
        val ERRORS = setOf("NETWORK", "TIMEOUT", "PARSE", "ACCESS", "UNAVAILABLE", "RATE_LIMIT")
        private val STATUSES = ERRORS + setOf("LEGACY", "READY", "EMPTY")
    }
}

