package com.beswatch.app.data.web

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

/**
 * A SITE_SOURCE is the user-entered base address. It is not a film URL and never implies that
 * automatic search or playback works; capabilities come from a reviewed provider profile or are
 * explicitly UNSUPPORTED for an unknown host.
 */
object SiteSourceFactory {
    fun fromUrl(raw: String, now: Long = System.currentTimeMillis()): Result<SiteSource> = runCatching {
        val text = raw.trim().removeSuffix("/")
        require(text.length in 1..8192)
        val uri = requireNotNull(URI(text))
        require(uri.scheme.equals("https", true))
        require(!uri.host.isNullOrBlank())
        require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null)
        require(uri.port == -1 || uri.port == 443)
        val host = uri.host.lowercase(Locale.ROOT).removePrefix("www.")
        val profile = WebProviders.all.firstOrNull { profile ->
            host in profile.pageHosts.map { it.lowercase(Locale.ROOT).removePrefix("www.") }
        }
        if (profile != null) {
            val canonicalHost = when (profile) {
                WebProviders.FULLHD -> "www.fullhdfilmizlesene.now"
                WebProviders.FILMDOZU -> "filmdozu.com"
                WebProviders.DIZIYOU -> "www.diziyou.one"
                else -> profile.pageHosts.first()
            }
            SiteSource(
                sourceId = "site-${profile.id}",
                providerId = profile.id,
                siteName = profile.name,
                baseUrl = "https://$canonicalHost",
                enabled = true,
                discoveryCapability = profile.discoveryCapability,
                playerCapabilities = profile.playbackStrategies,
                allowedHosts = profile.pageHosts,
                lastCheckedAt = now,
                contentCategories = if (profile == WebProviders.DIZIYOU) {
                    setOf(com.beswatch.app.data.catalog.ContentCategory.TV_SERIES)
                } else {
                    setOf(com.beswatch.app.data.catalog.ContentCategory.MOVIE)
                },
            )
        } else {
            SiteSource(
                sourceId = "site-$host",
                providerId = "custom:$host",
                siteName = uri.host,
                baseUrl = "https://${uri.host}",
                enabled = true,
                discoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
                playerCapabilities = setOf(PlaybackStrategy.UNSUPPORTED),
                allowedHosts = setOf(uri.host.lowercase(Locale.ROOT)),
                lastCheckedAt = now,
                contentCategories = emptySet(),
            )
        }
    }
}

class SiteSourceStore internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("site_source_registry", Context.MODE_PRIVATE),
    )

    fun read(): List<SiteSource> = synchronized(lock) {
        val raw = preferences.all[DOCUMENT] as? String ?: return emptyList()
        runCatching { decode(raw) }.getOrDefault(emptyList())
    }

    fun upsert(source: SiteSource, replacingId: String? = null): Result<Unit> = runCatching {
        require(source.sourceId.isNotBlank() && source.providerId.isNotBlank())
        require(source.baseUrl.startsWith("https://"))
        require(source.allowedHosts.isNotEmpty())
        synchronized(lock) {
            val rows = read()
            if (replacingId != null) require(rows.any { it.sourceId == replacingId }) { "Site missing" }
            val remaining = rows.filterNot { it.sourceId == source.sourceId || it.sourceId == replacingId }
            require(remaining.size < MAX_SITES) { "Site limit reached" }
            write(remaining + source)
        }
    }

    fun delete(sourceId: String): Result<Unit> = runCatching {
        synchronized(lock) {
            val rows = read()
            require(rows.any { it.sourceId == sourceId })
            write(rows.filterNot { it.sourceId == sourceId })
        }
    }

    fun setEnabled(sourceId: String, enabled: Boolean): Result<Unit> = runCatching {
        synchronized(lock) {
            val rows = read()
            require(rows.any { it.sourceId == sourceId })
            write(rows.map { if (it.sourceId == sourceId) it.copy(enabled = enabled) else it })
        }
    }

    fun setCategories(sourceId: String, categories: Set<com.beswatch.app.data.catalog.ContentCategory>): Result<Unit> = runCatching {
        synchronized(lock) {
            val rows = read()
            require(rows.any { it.sourceId == sourceId })
            write(rows.map { if (it.sourceId == sourceId) it.copy(contentCategories = categories) else it })
        }
    }

    fun enabled(): List<SiteSource> = read().filter { it.enabled }

    private fun decode(raw: String): List<SiteSource> {
        if (raw.length > MAX_DOCUMENT) return emptyList()
        val json = JSONObject(raw)
        if (json.optInt("version") != VERSION) return emptyList()
        val entries = json.optJSONArray("entries") ?: return emptyList()
        if (entries.length() > MAX_SITES) return emptyList()
        return (0 until entries.length()).mapNotNull { index ->
            val item = entries.optJSONObject(index) ?: return@mapNotNull null
            val providerId = item.optString("providerId")
            val sourceId = item.optString("sourceId")
            val baseUrl = item.optString("baseUrl")
            if (sourceId.isBlank() || providerId.isBlank() || !baseUrl.startsWith("https://")) return@mapNotNull null
            val strategies = item.optJSONArray("playerCapabilities")
                ?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        PlaybackStrategy.entries.firstOrNull { it.name == array.optString(index) }
                    }.toSet()
                }
                ?: emptySet()
            SiteSource(
                sourceId = sourceId,
                providerId = providerId,
                siteName = if (item.isNull("siteName")) baseUrl else {
                    item.optString("siteName").trim().takeIf {
                        it.isNotEmpty() && !it.equals("null", true)
                    } ?: baseUrl
                },
                baseUrl = baseUrl,
                enabled = item.optBoolean("enabled", true),
                discoveryCapability = SiteDiscoveryCapability.entries
                    .firstOrNull { it.name == item.optString("discoveryCapability") }
                    ?: SiteDiscoveryCapability.UNSUPPORTED,
                playerCapabilities = strategies.ifEmpty { setOf(PlaybackStrategy.UNSUPPORTED) },
                allowedHosts = item.optJSONArray("allowedHosts")
                    ?.let { array -> (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }.toSet() }
                    ?: emptySet(),
                lastCheckedAt = if (item.isNull("lastCheckedAt")) null else item.optLong("lastCheckedAt").takeIf { it > 0 },
                contentCategories = item.optJSONArray("contentCategories")?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        com.beswatch.app.data.catalog.ContentCategory.entries.firstOrNull { it.name == array.optString(index) }
                    }.toSet()
                }?.takeIf { it.isNotEmpty() }
                    ?: if (WebProviders.byId(providerId) != null) {
                        setOf(com.beswatch.app.data.catalog.ContentCategory.MOVIE)
                    } else {
                        emptySet()
                    },
            )
        }.filter { it.allowedHosts.isNotEmpty() }.distinctBy { it.sourceId }
    }

    private fun write(rows: List<SiteSource>) {
        val entries = JSONArray()
        rows.forEach { site ->
            entries.put(
                JSONObject()
                    .put("sourceId", site.sourceId)
                    .put("providerId", site.providerId)
                    .put("siteName", site.siteName)
                    .put("baseUrl", site.baseUrl)
                    .put("enabled", site.enabled)
                    .put("discoveryCapability", site.discoveryCapability.name)
                    .put("playerCapabilities", JSONArray(site.playerCapabilities.map { it.name }))
                    .put("allowedHosts", JSONArray(site.allowedHosts.toList()))
                    .put("lastCheckedAt", site.lastCheckedAt ?: JSONObject.NULL)
                    .put("contentCategories", JSONArray(site.contentCategories.map { it.name })),
            )
        }
        val document = JSONObject().put("version", VERSION).put("entries", entries).toString()
        check(document.length <= MAX_DOCUMENT)
        check(preferences.edit().putString(DOCUMENT, document).commit()) { "Site source write failed" }
    }

    companion object {
        internal const val DOCUMENT = "document"
        private const val VERSION = 1
        private const val MAX_SITES = 10
        private const val MAX_DOCUMENT = 128 * 1024
        private val lock = Any()
    }
}

