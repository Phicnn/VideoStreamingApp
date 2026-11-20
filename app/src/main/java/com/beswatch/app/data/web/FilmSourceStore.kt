package com.beswatch.app.data.web

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import org.json.JSONArray
import org.json.JSONObject

/**
 * A film-scoped source. [id] is deliberately independent of title/URL: the same film/provider pair
 * is unique, while a page URL can be edited without creating a second identity.
 */
data class FilmSource(
    val tmdbId: Int,
    val title: String,
    val year: String,
    val providerId: String,
    val providerName: String,
    val pageUrl: String,
    val filmMatchVerified: Boolean,
    val playbackUserConfirmed: Boolean,
    val playbackTechnicallyConfirmed: Boolean,
    val lastVerifiedAt: Long?,
    val origin: FilmSourceOrigin = FilmSourceOrigin.MANUAL,
    val discoveryMethod: String? = null,
) {
    val id: String get() = "$tmdbId:$providerId"
}

enum class FilmSourceOrigin { MANUAL, DISCOVERED }

/**
 * Small atomic SharedPreferences registry. This is intentionally not added to Room: the existing
 * home-source registry is a separate document, so no migration is required for film-scoped rows.
 */
class FilmSourceStore internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("film_source_registry", Context.MODE_PRIVATE),
    )

    fun read(): List<FilmSource> = synchronized(lock) {
        val raw = runCatching { rawDocument() }.getOrNull() ?: return emptyList()
        runCatching { decode(raw, strict = false) }.getOrDefault(emptyList())
    }

    /**
     * Writes need a fail-closed read: an unreadable document must not become an empty list that is
     * then persisted over the original bytes.
     */
    private fun readForWrite(): List<FilmSource> = synchronized(lock) {
        val raw = rawDocument() ?: return emptyList()
        decode(raw, strict = true)
    }

    private fun rawDocument(): String? {
        val values = preferences.all
        if (!values.containsKey(DOCUMENT)) return null
        return values[DOCUMENT] as? String ?: error("Unreadable film source registry")
    }

    fun forMovie(tmdbId: Int): List<FilmSource> = read().filter { it.tmdbId == tmdbId }
        .sortedWith(compareBy({ it.providerName }, { it.id }))

    fun findById(id: String?): FilmSource? = read().firstOrNull { it.id == id }

    fun upsert(source: FilmSource): Result<Unit> = runCatching {
        val profile = requireNotNull(WebProviders.byId(source.providerId)) { "Unknown provider" }
        require(source.tmdbId > 0)
        require(source.title.isNotBlank() && source.year.matches(Regex("[0-9]{4}")))
        val canonical = requireNotNull(profile.sanitizePageUrl(source.pageUrl)) { "Invalid page URL" }
        require(!source.playbackTechnicallyConfirmed || source.filmMatchVerified) {
            "Technical playback requires film match"
        }
        require(!source.playbackUserConfirmed || source.filmMatchVerified) {
            "User playback confirmation requires film match"
        }
        synchronized(lock) {
            val rows = readForWrite().filterNot { it.id == source.id }
            require(rows.size < MAX_SOURCES)
            write(
                rows + source.copy(
                    providerName = profile.name,
                    pageUrl = canonical,
                ),
            )
        }
    }

    /**
     * Adds/updates an automatically discovered row. A manual row for the same film/provider is
     * never overwritten; discovered rows preserve confirmation only when the URL did not change.
     */
    fun upsertDiscovered(source: FilmSource): Result<Boolean> = runCatching {
        val profile = requireNotNull(WebProviders.byId(source.providerId)) { "Unknown provider" }
        val canonical = requireNotNull(profile.sanitizePageUrl(source.pageUrl)) { "Invalid page URL" }
        synchronized(lock) {
            val rows = readForWrite()
            val existing = rows.firstOrNull { it.id == source.id }
            if (existing?.origin == FilmSourceOrigin.MANUAL) return@synchronized false
            val sameUrl = existing?.pageUrl == canonical
            val stored = source.copy(
                providerName = profile.name,
                pageUrl = canonical,
                origin = FilmSourceOrigin.DISCOVERED,
                playbackUserConfirmed = sameUrl && existing?.filmMatchVerified == true &&
                    existing?.playbackUserConfirmed == true,
                playbackTechnicallyConfirmed = sameUrl && existing?.filmMatchVerified == true &&
                    existing?.playbackTechnicallyConfirmed == true,
            )
            val next = rows.filterNot { it.id == stored.id } + stored
            require(next.size <= MAX_SOURCES)
            write(next)
            true
        }
    }

    fun delete(id: String): Result<Unit> = runCatching {        synchronized(lock) {
            val rows = readForWrite()
            require(rows.any { it.id == id })
            write(rows.filterNot { it.id == id })
        }
    }

    fun markPlaybackUserConfirmed(id: String, verifiedAt: Long): Result<Unit> = runCatching {        synchronized(lock) {
            val rows = readForWrite()
            val current = requireNotNull(rows.firstOrNull { it.id == id }) { "Source missing" }
            require(current.filmMatchVerified) { "Film match not verified" }
            write(
                rows.map {
                    if (it.id == id) it.copy(playbackUserConfirmed = true, lastVerifiedAt = verifiedAt)
                    else it
                },
            )
        }
    }

    /** Imports only the already reviewed legacy entries; this is a debug migration, not a network claim. */
    fun seedLegacy(resources: Resources, now: Long): Result<Unit> = runCatching {
        val existing = readForWrite()
        val additions = WebPageCatalog.fromResources(resources).mapNotNull { page ->
            val profile = WebProviders.FULLHD
            if (profile.sanitizePageUrl(page.pageUrl) == null) return@mapNotNull null
            FilmSource(
                tmdbId = page.tmdbId,
                title = page.title,
                year = page.year,
                providerId = profile.id,
                providerName = profile.name,
                pageUrl = page.pageUrl,
                filmMatchVerified = true,
                playbackUserConfirmed = true,
                playbackTechnicallyConfirmed = false,
                lastVerifiedAt = now,
            )
        }.filterNot { candidate -> existing.any { it.id == candidate.id } }
        if (additions.isEmpty()) return@runCatching
        synchronized(lock) {
            val rows = readForWrite()
            val merged = rows + additions.filterNot { candidate -> rows.any { it.id == candidate.id } }
            require(merged.size <= MAX_SOURCES)
            write(merged)
        }
    }

    /** strict=true is the fail-closed write path; strict=false preserves the existing display behavior. */
    private fun decode(raw: String, strict: Boolean): List<FilmSource> {
        if (raw.length > MAX_DOCUMENT) {
            throw IllegalArgumentException("Film source registry is too large")
        }
        val json = JSONObject(raw)
        val version = json.optInt("version", 1)
        if (version !in 1..VERSION) {
            throw IllegalArgumentException("Unsupported film source version")
        }
        val entries = json.optJSONArray("entries")
            ?: throw IllegalArgumentException("Film source entries are missing")
        if (entries.length() > MAX_SOURCES) {
            throw IllegalArgumentException("Film source limit exceeded")
        }
        val decoded = (0 until entries.length()).mapNotNull { index ->
            val item = entries.optJSONObject(index)
            if (item == null) {
                if (strict) throw IllegalArgumentException("Malformed film source entry")
                return@mapNotNull null
            }
            val profile = WebProviders.byId(item.optString("providerId"))
            if (profile == null) {
                if (strict) throw IllegalArgumentException("Unknown film source provider")
                return@mapNotNull null
            }
            val url = profile.sanitizePageUrl(item.optString("pageUrl"))
            if (url == null) {
                if (strict) throw IllegalArgumentException("Invalid film source URL")
                return@mapNotNull null
            }
            val id = item.optInt("tmdbId", 0)
            val title = item.optString("title").trim()
            val year = item.optString("year").trim()
            if (id <= 0 || title.isEmpty() || !year.matches(Regex("[0-9]{4}"))) {
                if (strict) throw IllegalArgumentException("Invalid film source identity")
                return@mapNotNull null
            }
            val filmMatch = item.optBoolean("filmMatchVerified", false)
            val userConfirmed = when {
                version >= 2 -> item.optBoolean("playbackUserConfirmed", false)
                else -> item.optBoolean("playbackVerified", false)
            } && filmMatch
            val technicallyConfirmed = version >= 2 &&
                item.optBoolean("playbackTechnicallyConfirmed", false) && filmMatch
            FilmSource(
                tmdbId = id,
                title = title,
                year = year,
                providerId = profile.id,
                providerName = profile.name,
                pageUrl = url,
                filmMatchVerified = filmMatch,
                playbackUserConfirmed = userConfirmed,
                playbackTechnicallyConfirmed = technicallyConfirmed,
                lastVerifiedAt = if (item.isNull("lastVerifiedAt")) null else item.optLong("lastVerifiedAt").takeIf { it > 0 },
                origin = if (version >= 3) {
                    FilmSourceOrigin.entries.firstOrNull { it.name == item.optString("origin") } ?: FilmSourceOrigin.MANUAL
                } else {
                    FilmSourceOrigin.MANUAL
                },
                discoveryMethod = if (version >= 3 && !item.isNull("discoveryMethod")) {
                    item.optString("discoveryMethod").takeIf { it.isNotBlank() }
                } else {
                    null
                },
            )
        }
        if (strict) {
            require(decoded.size == decoded.distinctBy { it.id }.size) {
                "Duplicate film source identities"
            }
        }
        return decoded.distinctBy { it.id }
    }

    private fun write(rows: List<FilmSource>) {
        val entries = JSONArray()
        rows.forEach { source ->
            entries.put(
                JSONObject()
                    .put("tmdbId", source.tmdbId)
                    .put("title", source.title)
                    .put("year", source.year)
                    .put("providerId", source.providerId)
                    .put("pageUrl", source.pageUrl)
                    .put("filmMatchVerified", source.filmMatchVerified)
                    .put("playbackUserConfirmed", source.playbackUserConfirmed)
                    .put("playbackTechnicallyConfirmed", source.playbackTechnicallyConfirmed)
                    .put("lastVerifiedAt", source.lastVerifiedAt ?: JSONObject.NULL)
                    .put("origin", source.origin.name)
                    .put("discoveryMethod", source.discoveryMethod ?: JSONObject.NULL),
            )
        }
        val document = JSONObject()
            .put("version", VERSION)
            .put("entries", entries)
            .toString()
        check(document.length <= MAX_DOCUMENT)
        check(preferences.edit().putString(DOCUMENT, document).commit()) { "Film source write failed" }
    }

    companion object {
        internal const val DOCUMENT = "document"
        private const val VERSION = 3
        private const val MAX_SOURCES = 200
        private const val MAX_DOCUMENT = 256 * 1024
        private val lock = Any()
    }
}
