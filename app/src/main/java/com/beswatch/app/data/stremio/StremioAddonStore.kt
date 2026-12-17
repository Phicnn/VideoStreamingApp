package com.beswatch.app.data.stremio

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** A user-installed Stremio add-on manifest subset. No secrets are stored or logged. */
data class StremioAddon(
    val url: String,
    val id: String,
    val name: String,
    val version: String,
    val types: List<String>,
    val resources: List<String>,
    val idPrefixes: List<String>,
    val enabled: Boolean = true,
) {
    val host: String get() = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
    val hasStream: Boolean get() = resources.contains("stream")
    val hasSubtitles: Boolean get() = resources.contains("subtitles")
    val hasCatalog: Boolean get() = resources.contains("catalog")
    val hasMeta: Boolean get() = resources.contains("meta")
    val hasAnime: Boolean get() = types.contains("anime")
}

/** SharedPreferences JSON store; URLs are never logged. */
class StremioAddonStore internal constructor(private val preferences: SharedPreferences) {
    private var scopeInvalidationListener: ((Set<String>) -> Unit)? = null

    /** Process-local listener; no listener, proof, lease, or grant is persisted. */
    fun onOwnerScopeInvalidated(listener: ((Set<String>) -> Unit)?) {
        scopeInvalidationListener = listener
    }

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE),
    )

    fun read(): List<StremioAddon> = synchronized(lock) {
        val raw = runCatching { rawDocument() }.getOrNull() ?: return emptyList()
        runCatching { decode(raw, strict = false) }.getOrDefault(emptyList())
    }

    /** Writes reject malformed stored data instead of replacing it with an empty registry. */
    private fun readForWrite(): List<StremioAddon> {
        val raw = rawDocument() ?: return emptyList()
        return decode(raw, strict = true)
    }

    private fun rawDocument(): String? {
        val values = preferences.all
        if (!values.containsKey(KEY)) return null
        return values[KEY] as? String ?: error("Unreadable stremio addon registry")
    }

    private fun notifyOwnerScopes(namespaces: Set<String>) {
        if (namespaces.isEmpty()) return
        ProviderAuthorizationInvalidation.invalidate(namespaces)
        runCatching { scopeInvalidationListener?.invoke(namespaces) }
    }

    fun addOrReplace(addon: StremioAddon): Boolean = synchronized(lock) {
        val normalized = normalizeBaseUrl(addon.url) ?: return false
        val items = runCatching { readForWrite() }.getOrElse { return false }.toMutableList()
        val replacement = addon.copy(url = normalized)
        val index = items.indexOfFirst { it.url == normalized }
        val old = items.getOrNull(index)
        if (index >= 0) items[index] = replacement else items.add(replacement)
        val written = write(items)
        if (written && old != replacement) notifyOwnerScopes(setOfNotNull(old?.url, normalized))
        written
    }

    fun setEnabled(url: String, enabled: Boolean): Boolean = synchronized(lock) {
        val normalized = normalizeBaseUrl(url) ?: return false
        val items = runCatching { readForWrite() }.getOrElse { return false }.toMutableList()
        val index = items.indexOfFirst { it.url == normalized }
        if (index < 0) return false
        val previous = items[index]
        items[index] = previous.copy(enabled = enabled)
        val written = write(items)
        if (written && previous.enabled != enabled) notifyOwnerScopes(setOf(normalized))
        written
    }

    fun remove(url: String): Boolean = synchronized(lock) {
        val normalized = normalizeBaseUrl(url) ?: return false
        val items = runCatching { readForWrite() }.getOrElse { return false }
        val changed = items.any { it.url == normalized }
        val written = write(items.filterNot { it.url == normalized })
        if (written && changed) notifyOwnerScopes(setOf(normalized))
        written
    }

    /** strict=true rejects every malformed entry; strict=false preserves tolerant display reads. */
    private fun decode(raw: String, strict: Boolean): List<StremioAddon> {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_DOCUMENT) {
            throw IllegalArgumentException("Stremio addon registry is too large")
        }
        val array = JSONArray(raw)
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i)
                if (item == null) {
                    if (strict) throw IllegalArgumentException("Malformed stremio addon entry")
                    continue
                }
                val rawUrl = item.optString("url")
                val url = normalizeBaseUrl(rawUrl)
                if (rawUrl.isBlank() || url == null) {
                    if (strict) throw IllegalArgumentException("Invalid stremio addon URL")
                    continue
                }
                add(
                    StremioAddon(
                        url = url,
                        id = item.optString("id"),
                        name = item.optString("name"),
                        version = item.optString("version"),
                        types = item.optJSONArray("types").toStringList(),
                        resources = item.optJSONArray("resources").toStringList(),
                        idPrefixes = item.optJSONArray("idPrefixes").toStringList(),
                        enabled = item.optBoolean("enabled", true),
                    ),
                )
            }
        }
    }

    private fun write(items: List<StremioAddon>): Boolean = runCatching {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject()
                    .put("url", item.url)
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("version", item.version)
                    .put("types", JSONArray(item.types))
                    .put("resources", JSONArray(item.resources))
                    .put("idPrefixes", JSONArray(item.idPrefixes))
                    .put("enabled", item.enabled),
            )
        }
        val document = array.toString()
        check(document.toByteArray(Charsets.UTF_8).size <= MAX_DOCUMENT)
        check(preferences.edit().putString(KEY, document).commit())
        true
    }.getOrDefault(false)

    companion object {
        private const val PREFS = "stremio_addons"
        private const val KEY = "addons_json"
        private const val MAX_DOCUMENT = 256 * 1024
        private val lock = ProviderAuthorizationInvalidation.lock
        private val MANIFEST_SUFFIX = "/manifest.json"

        /** `stremio://` -> `https://`; HTTPS only, no userinfo, port must be absent/443. */
        fun normalizeBaseUrl(raw: String): String? = runCatching {
            var text = raw.trim()
            if (text.startsWith("stremio://", ignoreCase = true)) {
                text = "https://" + text.substring("stremio://".length)
            }
            require(text.isNotEmpty())
            val uri = URI(text)
            require(uri.scheme.equals("https", ignoreCase = true))
            require(!uri.host.isNullOrBlank())
            require(uri.rawUserInfo == null)
            require(uri.port == -1 || uri.port == 443)
            require(uri.query == null && uri.fragment == null)
            var path = uri.path.orEmpty()
            if (path.endsWith(MANIFEST_SUFFIX)) path = path.removeSuffix(MANIFEST_SUFFIX)
            path = path.trimEnd('/')
            buildString {
                append("https://")
                append(uri.host.lowercase())
                if (uri.port == 443) append(":443")
                append(path)
            }
        }.getOrNull()

        fun manifestUrl(base: String): String = base.trimEnd('/') + MANIFEST_SUFFIX

        fun streamEndpoint(base: String, type: String, id: String): String =
            base.trimEnd('/') + "/stream/" + java.net.URLEncoder.encode(type, "UTF-8").replace("+", "%20") +
                "/" + java.net.URLEncoder.encode(id, "UTF-8").replace("+", "%20") + ".json"

        fun subtitleEndpoint(base: String, type: String, id: String): String =
            base.trimEnd('/') + "/subtitles/" + java.net.URLEncoder.encode(type, "UTF-8") +
                "/" + java.net.URLEncoder.encode(id, "UTF-8") + ".json"

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            return buildList { for (i in 0 until length()) optString(i).takeIf { it.isNotBlank() }?.let(::add) }
        }
    }
}
