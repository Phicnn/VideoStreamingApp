package com.beswatch.app.data.web

import android.content.Context
import android.content.SharedPreferences
import com.beswatch.app.data.discovery.WebHealth
import org.json.JSONArray
import org.json.JSONObject

/** The last connection result that was actually measured for one source key. */
data class SourceHealthCheck(val health: WebHealth, val checkedAt: Long)

/**
 * Source-keyed memory of real connection checks shown on the details panel. It is evidence of a
 * measurement only: it never grants playback, confirmation or discovery permission, and an
 * unreadable document hides rows instead of inventing a timestamp.
 */
class SourceHealthStore internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("source_health", Context.MODE_PRIVATE),
    )

    /** Display read; malformed or unsupported data reads as empty so the UI shows no check. */
    fun read(): Map<String, SourceHealthCheck> = synchronized(lock) {
        val raw = try {
            rawDocument()
        } catch (_: Exception) {
            return emptyMap()
        } ?: return emptyMap()
        runCatching { decode(raw, strict = false) }.getOrDefault(emptyMap())
    }

    fun forSource(key: String): SourceHealthCheck? = read()[key]

    /**
     * Persists one measured result. Writes are fail-closed: if the stored document is malformed,
     * too large or of an unknown version, the call fails and the original bytes stay untouched.
     */
    fun record(
        key: String,
        health: WebHealth,
        checkedAt: Long = System.currentTimeMillis(),
    ): Result<Unit> = runCatching {
        require(key.isNotBlank())
        require(checkedAt > 0)
        synchronized(lock) {
            val checks = readForWrite().toMutableMap()
            if (!checks.containsKey(key) && checks.size >= MAX_ENTRIES) {
                checks.minByOrNull { it.value.checkedAt }?.let { checks.remove(it.key) }
            }
            checks[key] = SourceHealthCheck(health, checkedAt)
            write(checks)
        }
    }

    /** Writes need a fail-closed read: an unreadable document must not become an empty rewrite. */
    private fun readForWrite(): Map<String, SourceHealthCheck> = synchronized(lock) {
        val raw = rawDocument() ?: return emptyMap()
        decode(raw, strict = true)
    }

    private fun rawDocument(): String? {
        val values = preferences.all
        if (!values.containsKey(DOCUMENT)) return null
        return values[DOCUMENT] as? String ?: error("Unreadable source health document")
    }

    /** strict=true is the fail-closed write path; strict=false preserves the display behavior. */
    private fun decode(raw: String, strict: Boolean): Map<String, SourceHealthCheck> {
        if (raw.length > MAX_DOCUMENT) throw IllegalArgumentException("Source health document is too large")
        val json = JSONObject(raw)
        if (json.optInt("version") != VERSION) throw IllegalArgumentException("Unsupported source health version")
        val entries = json.optJSONArray("entries")
            ?: throw IllegalArgumentException("Source health entries are missing")
        if (entries.length() > MAX_ENTRIES) throw IllegalArgumentException("Source health limit exceeded")
        val decoded = LinkedHashMap<String, SourceHealthCheck>()
        for (index in 0 until entries.length()) {
            val item = entries.optJSONObject(index)
            if (item == null) {
                if (strict) throw IllegalArgumentException("Malformed source health entry")
                continue
            }
            val key = item.optString("key").trim()
            val health = WebHealth.entries.firstOrNull { it.name == item.optString("health") }
            val checkedAt = if (item.isNull("checkedAt")) 0L else item.optLong("checkedAt")
            if (key.isEmpty() || health == null || checkedAt <= 0) {
                if (strict) throw IllegalArgumentException("Invalid source health entry")
                continue
            }
            decoded[key] = SourceHealthCheck(health, checkedAt)
        }
        return decoded
    }

    private fun write(checks: Map<String, SourceHealthCheck>) {
        val entries = JSONArray()
        checks.forEach { (key, check) ->
            entries.put(
                JSONObject()
                    .put("key", key)
                    .put("health", check.health.name)
                    .put("checkedAt", check.checkedAt),
            )
        }
        val document = JSONObject().put("version", VERSION).put("entries", entries).toString()
        check(document.length <= MAX_DOCUMENT)
        check(preferences.edit().putString(DOCUMENT, document).commit()) { "Source health write failed" }
    }

    companion object {
        internal const val DOCUMENT = "document"
        internal const val MAX_ENTRIES = 64
        private const val VERSION = 1
        private const val MAX_DOCUMENT = 64 * 1024
        private val lock = Any()
    }
}
