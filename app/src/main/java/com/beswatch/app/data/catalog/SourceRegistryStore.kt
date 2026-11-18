package com.beswatch.app.data.catalog

import android.content.Context
import android.content.SharedPreferences
import com.beswatch.app.data.archive.SavedArchiveSourceStore
import org.json.JSONArray
import org.json.JSONObject

/** Separate from browsing history. One atomic document includes the legacy migration tombstone. */
data class RegisteredSource(
    val source: HomeSource,
    val enabled: Boolean,
    val count: Int?,
    val status: String,
    /** Present only for WEB sources; old records decode with null and keep working. */
    val web: WebSourceSupport? = null,
    val displayName: String? = null,
    val categories: Set<ContentCategory> = emptySet(),
)

class SourceRegistryStore internal constructor(private val preferences: SharedPreferences, private val legacyArchive: () -> Boolean) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("source_registry", Context.MODE_PRIVATE),
        { SavedArchiveSourceStore(context).getSavedUrl() != null })
    fun read(): List<RegisteredSource> = synchronized(lock) {
        val raw = preferences.all[DOCUMENT]
        if (raw == null) {
            val initial = if (legacyArchive()) listOf(RegisteredSource(requireNotNull(HomeSources.fromUrl(com.beswatch.app.data.archive.ArchiveSource.CANONICAL_URL)).copy(revision = 1), true, null, "LEGACY")) else emptyList()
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
    /** Saves a WEB URL without inventing a catalogue count or claiming playback support. */
    fun confirmWeb(source: HomeSource, support: WebSourceSupport = WebSourceSupport.adapterless()): Result<Unit> = change { rows, revision ->
        require(source.provider == HomeProvider.WEB)
        val normalized = requireNotNull(HomeSources.fromUrl(source.url))
        require(normalized.provider == HomeProvider.WEB && normalized.key == source.key)
        check(rows.none { it.source.key == source.key }) { "Source already exists" }
        check(rows.size < HomeSources.MAX_SOURCES) { "Source limit reached" }
        rows + RegisteredSource(normalized.copy(revision = revision), true, null, "WEB", support)
    }
    /** Records the optional bounded health result for a WEB source; never turns it into playback proof. */
    fun webHealth(key: String, revision: Long, support: WebSourceSupport): Result<Unit> = change { rows, nextRevision ->
        check(rows.any { it.source.key == key && it.source.revision == revision }) { "Source changed" }
        rows.map {
            if (it.source.key == key) it.copy(
                source = it.source.copy(revision = nextRevision),
                web = support,
                status = when (support.reachability) {
                    WebReachability.BLOCKED -> "ACCESS"
                    WebReachability.UNREACHABLE -> "UNAVAILABLE"
                    else -> "WEB"
                },
            ) else it
        }
    }
    /** Saves a non-WEB source without claiming a catalogue count; analysis can run later. */
    fun confirmUnanalyzed(
        source: HomeSource,
        displayName: String?,
        categories: Set<ContentCategory>,
    ): Result<Unit> = change { rows, revision ->
        require(source.provider != HomeProvider.WEB)
        val normalized = requireNotNull(HomeSources.fromUrl(source.url))
        require(normalized.key == source.key)
        check(rows.none { it.source.key == source.key }) { "Source already exists" }
        check(rows.size < HomeSources.MAX_SOURCES) { "Source limit reached" }
        rows + RegisteredSource(
            normalized.copy(revision = revision),
            true,
            null,
            "UNANALYZED",
            displayName = displayName?.trim()?.takeIf { it.isNotEmpty() && it.length <= 120 },
            categories = categories,
        )
    }

    fun setEnabled(key: String, enabled: Boolean): Result<Unit> = change { rows, revision ->
        check(rows.any { it.source.key == key })
        rows.map { if (it.source.key == key) it.copy(enabled = enabled, source = it.source.copy(revision = revision)) else it }
    }
    fun setPresentation(
        key: String,
        displayName: String?,
        categories: Set<ContentCategory>,
    ): Result<Unit> = change { rows, revision ->
        check(rows.any { it.source.key == key })
        val safeName = displayName?.trim()?.takeIf { it.isNotEmpty() && it.length <= 120 }
        rows.map {
            if (it.source.key == key) it.copy(
                displayName = safeName,
                categories = categories,
                source = it.source.copy(revision = revision),
            ) else it
        }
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
            val web = item.optJSONObject("web")?.let(::decodeWeb)
            if (source.provider == HomeProvider.WEB) {
                check(count == null)
            } else {
                check(web == null)
            }
            RegisteredSource(
                source.copy(revision = revision.toLong()),
                item.getBoolean("enabled"),
                count,
                status,
                if (source.provider == HomeProvider.WEB) web ?: WebSourceSupport.adapterless() else null,
                displayName = if (item.isNull("displayName")) null else {
                    item.optString("displayName").trim().takeIf {
                        it.isNotEmpty() && it.length <= 120 && !it.equals("null", true)
                    }
                },
                categories = item.optJSONArray("categories")?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        ContentCategory.entries.firstOrNull { it.name == array.optString(index) }
                    }.toSet()
                } ?: emptySet(),
            )
        }
        check(rows.distinctBy { it.source.key }.size == rows.size)
        return rows
    }
    private fun write(rows: List<RegisteredSource>, previous: String?, generation: Long) {
        val entries = JSONArray()
        rows.forEach { row ->
            val item = JSONObject().put("url", row.source.url).put("enabled", row.enabled)
                .put("revision", row.source.revision).put("count", row.count ?: JSONObject.NULL).put("status", row.status)
            row.web?.let { item.put("web", encodeWeb(it)) }
            item.put("displayName", row.displayName ?: JSONObject.NULL)
            item.put("categories", JSONArray(row.categories.map { it.name }))
            entries.put(item)
        }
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

    private fun encodeWeb(support: WebSourceSupport) = JSONObject()
        .put("adapterId", support.adapterId ?: JSONObject.NULL)
        .put("reachability", support.reachability.name)
        .put("autoSearch", support.autoSearch.name)
        .put("permission", support.permission.name)
        .put("playback", support.playback.name)
        .put("checkedAt", support.checkedAtMillis ?: JSONObject.NULL)

    private fun decodeWeb(json: JSONObject) = WebSourceSupport(
        adapterId = if (json.isNull("adapterId")) null else json.optString("adapterId").take(200).ifBlank { null },
        reachability = enumValue(json.optString("reachability"), WebReachability.UNKNOWN),
        autoSearch = enumValue(json.optString("autoSearch"), WebAutoSearch.UNSUPPORTED),
        permission = enumValue(json.optString("permission"), WebPermission.UNKNOWN),
        playback = enumValue(json.optString("playback"), WebPlaybackCapability.UNVERIFIED),
        checkedAtMillis = if (json.isNull("checkedAt") || !json.has("checkedAt")) null else json.optLong("checkedAt").takeIf { it > 0 },
    )

    private inline fun <reified T : Enum<T>> enumValue(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
    companion object {
        internal const val DOCUMENT = "document"
        private const val MAX_DOCUMENT = 256 * 1024
        private val lock = Any()
        val ERRORS = setOf("NETWORK", "TIMEOUT", "PARSE", "ACCESS", "UNAVAILABLE", "RATE_LIMIT")
        private val STATUSES = ERRORS + setOf("LEGACY", "READY", "EMPTY", "WEB", "UNANALYZED")
    }
}

