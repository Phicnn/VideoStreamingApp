package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.BoundedPlaybackTransport
import com.beswatch.app.data.playback.PlaybackUrlPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

data class StremioManifest(
    val id: String,
    val name: String,
    val version: String,
    val types: List<String>,
    val resources: List<String>,
    val idPrefixes: List<String>,
    val resourceScopes: List<StremioResource> = emptyList(),
    val catalogs: List<StremioCatalogDefinition> = emptyList(),
    val manifestTypes: List<String> = types,
    val manifestIdPrefixes: List<String> = idPrefixes,
) {
    val hasStream: Boolean get() = resources.contains("stream")
    val hasSubtitles: Boolean get() = resources.contains("subtitles")
    val hasCatalog: Boolean get() = resources.contains("catalog")
    val hasMeta: Boolean get() = resources.contains("meta")
    val hasAnime: Boolean get() = types.contains("anime")

    /** Object resources remain scoped; string resources inherit the manifest-wide declarations. */
    fun permits(resource: String, type: String, id: String? = null): Boolean {
        if (!resources.contains(resource)) return false
        val scopes = resourceScopes.filter { it.name == resource }
        if (scopes.isEmpty()) return false
        return scopes.any { scope ->
            val supportedTypes = scope.types ?: manifestTypes
            val supportedPrefixes = scope.idPrefixes ?: manifestIdPrefixes
            supportedTypes.contains(type) &&
                (id == null || supportedPrefixes.isEmpty() || supportedPrefixes.any { id.startsWith(it) })
        }
    }

    val animeCatalogs: List<StremioCatalogDefinition>
        get() = catalogs.filter { it.isBrowsable && permits("catalog", it.type) }
}

data class StremioStream(
    val url: String,
    val mimeType: String?,
    val headers: Map<String, String>,
    val addonId: String = "",
    val addonName: String = "",
    val title: String? = null,
    val description: String? = null,
    val quality: String? = null,
)

data class StremioSubtitle(
    val url: String,
    val language: String?,
    val label: String?,
    val format: String?,
)

/** Minimal Stremio protocol client; direct HTTPS media/subtitles only. */
class StremioClient(
    connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private var resolve: (String) -> List<String> = { host ->
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
    }
    private var transport = BoundedPlaybackTransport(resolve, connectionFactory)
    private var scope: com.beswatch.app.data.playback.ScopedTransportPolicy? = null

    /** Explicit scoped entry: a missing/invalid scope can never select the legacy constructor. */
    internal constructor(scope: com.beswatch.app.data.playback.ScopedTransportPolicy) : this() {
        this.scope = scope
    }

    constructor(
        resolve: (String) -> List<String>,
        connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    ) : this(connectionFactory) {
        this.resolve = resolve
        transport = BoundedPlaybackTransport(resolve, connectionFactory)
    }
    suspend fun fetchManifest(baseUrl: String): StremioManifest = withTimeout(API_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            val base = StremioAddonStore.normalizeBaseUrl(baseUrl)
                ?: throw StremioException("Gecersiz add-on adresi")
            // The total deadline covers both the network and JSON parsing; socket disconnect is
            // still owned by getJson. No stream/subtitle timeout constant was changed.
            parseManifest(getJson(StremioAddonStore.manifestUrl(base), MANIFEST_READ_TIMEOUT_MS), base)
        }
    }

    suspend fun fetchCatalog(
        baseUrl: String,
        manifest: StremioManifest,
        catalog: StremioCatalogDefinition,
        search: String = "",
        skip: Int = 0,
        extras: Map<String, String> = emptyMap(),
    ): StremioCatalogPage = withTimeout(API_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            val base = checkedBase(baseUrl)
            if (!manifest.animeCatalogs.any { it.id == catalog.id && it.type == catalog.type }) {
                throw StremioException("Katalog kaynak kapsaminda degil")
            }
            val endpoint = catalogEndpoint(base, catalog, search, skip, extras)
            StremioCatalogParser.page(getJson(endpoint, API_READ_TIMEOUT_MS), skip)
        }
    }

    suspend fun fetchMeta(
        baseUrl: String,
        manifest: StremioManifest,
        type: String,
        id: String,
    ): StremioMeta = withTimeout(API_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            if (!manifest.permits("meta", type, id)) throw StremioException("Meta kaynak kapsaminda degil")
            val endpoint = metaEndpoint(baseUrl, type, id)
            StremioCatalogParser.meta(getJson(endpoint, API_READ_TIMEOUT_MS), type, id)
        }
    }

    /**
     * One bounded meta request, not a second resolver. StremioMeta intentionally has no animeType;
     * use the existing catalog projection of the SAME response to retain that provider format.
     */
    internal suspend fun fetchSeriesMember(
        baseUrl: String, manifest: StremioManifest, type: String, id: String,
    ): StremioCatalogItem = withTimeout(KitsuRelationClient.REQUEST_TIMEOUT_MS) {
        require(type in setOf("anime", "series") && KitsuRelationClient.isKitsuId(id))
        withContext(Dispatchers.IO) {
            if (!manifest.permits("meta", type, id)) throw StremioException("Meta kaynak kapsaminda degil")
            val json = getJson(metaEndpoint(baseUrl, type, id), API_READ_TIMEOUT_MS)
            val raw = json.optJSONObject("meta") ?: throw StremioException("Meta yaniti yok")
            // No whitespace normalization, namespace substitution or alternate-type fallback.
            if (raw.opt("id") != id || raw.opt("type") != type) {
                throw StremioException("Meta kimligi eslesmiyor")
            }
            StremioCatalogParser.meta(json, type, id)
            val member = StremioCatalogParser.page(
                JSONObject().put("metas", JSONArray().put(raw)), 0,
            ).items.single()
            if (!AnimeSeriesGrouping.isSerialized(member.animeType)) {
                throw StremioException("Seri bicimi dogrulanamadi")
            }
            member
        }
    }

    internal fun metaEndpoint(baseUrl: String, type: String, id: String): String =
        checkedBase(baseUrl) + "/meta/" + pathSegment(type) + "/" + pathSegment(id) + ".json"

    /** Public metadata only. Reuses the bounded, cancellable JSON transport, never a media grant. */
    internal suspend fun fetchKitsuRelations(id: String): JSONObject = withTimeout(4_000L) {
        require(KitsuRelationClient.isKitsuId(id))
        withContext(Dispatchers.IO) {
            // Kitsu is a JSON:API endpoint: it rejects the Stremio Accept value with HTTP 406.
            getJson(
                "https://kitsu.io/api/edge/anime/${id.removePrefix("kitsu:")}/media-relationships?include=destination",
                2_000,
                JSON_API_ACCEPT,
            )
        }
    }

    internal fun catalogEndpoint(
        baseUrl: String,
        catalog: StremioCatalogDefinition,
        search: String,
        skip: Int,
        extras: Map<String, String> = emptyMap(),
    ): String {
        val base = checkedBase(baseUrl)
        require(skip >= 0) { "skip negatif olamaz" }
        if (skip > 0) require(catalog.extra("skip") != null) { "skip desteklenmiyor" }
        val query = search.trim()
        require(query.length <= MAX_SEARCH_LENGTH) { "Arama cok uzun" }
        if (query.isNotEmpty()) require(catalog.extra("search") != null) { "search desteklenmiyor" }
        val segments = mutableListOf<String>()
        if (query.isNotEmpty()) segments += "search=" + formValue(query)
        val requestedExtras = extras.filterValues { it.isNotBlank() }.toSortedMap()
        for ((name, value) in requestedExtras) {
            val definition = catalog.extra(name)
            require(name != "search" && name != "skip" && definition != null) { "Extra desteklenmiyor" }
            val trimmed = value.trim()
            require(trimmed.length <= MAX_EXTRA_VALUE_LENGTH) { "Extra cok uzun" }
            if (definition.options.isNotEmpty()) require(trimmed in definition.options) { "Extra secenegi gecersiz" }
            segments += formValue(name) + "=" + formValue(trimmed)
        }
        // Protocol extras form one & joined path segment: search=…&genre=…&skip=…
        if (skip > 0) segments += "skip=$skip"
        return base + "/catalog/" + pathSegment(catalog.type) + "/" + pathSegment(catalog.id) +
            (if (segments.isEmpty()) "" else "/" + segments.joinToString("&")) + ".json"
    }

    private fun pathSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun formValue(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun checkedBase(baseUrl: String): String =
        StremioAddonStore.normalizeBaseUrl(baseUrl) ?: throw StremioException("Gecersiz add-on adresi")

    suspend fun fetchStreams(streamEndpoint: String): List<StremioStream> = withContext(Dispatchers.IO) {
        val target = URI(streamEndpoint)
        require(target.scheme.equals("https", ignoreCase = true))
        val array = getJson(streamEndpoint).optJSONArray("streams") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val rawUrl = item.optString("url").takeIf { it.isNotBlank() } ?: continue
                val uri = runCatching { URI(rawUrl) }.getOrNull() ?: continue
                if (!uri.scheme.equals("https", ignoreCase = true)) continue
                val path = uri.path.orEmpty().lowercase()
                if (!path.endsWith(".mp4") && !path.endsWith(".m3u8")) continue
                val title = item.optString("name").takeIf { it.isNotBlank() }
                    ?: item.optString("title").takeIf { it.isNotBlank() }
                add(
                    StremioStream(
                        url = rawUrl,
                        mimeType = item.optString("mimeType").takeIf { it.isNotBlank() }
                            ?: if (path.endsWith(".m3u8")) "application/x-mpegURL" else "video/mp4",
                        headers = parseHeaders(item),
                        title = title,
                        description = item.optString("description").takeIf { it.isNotBlank() },
                        quality = quality(title),
                    ),
                )
            }
        }
    }

    suspend fun fetchSubtitles(subtitleEndpoint: String): List<StremioSubtitle> = withContext(Dispatchers.IO) {
        val target = URI(subtitleEndpoint)
        require(target.scheme.equals("https", ignoreCase = true))
        val json = getJson(subtitleEndpoint)
        parseSubtitles(json)
    }

    internal fun parseSubtitles(json: JSONObject): List<StremioSubtitle> =
        json.optJSONArray("subtitles")?.let { array ->
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val url = item.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val uri = runCatching { URI(url) }.getOrNull() ?: continue
                    if (!uri.scheme.equals("https", ignoreCase = true)) continue
                    add(
                        StremioSubtitle(
                            url = url,
                            language = item.optString("lang").takeIf { it.isNotBlank() },
                            label = item.optString("name").takeIf { it.isNotBlank() },
                            format = item.optString("format").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }.orEmpty()
            // Apply the cap only after all Turkish results are kept at the top,
            // otherwise an early-English response can hide Turkish beyond index 50.
            .sortedBy { if (isTurkishSubtitle(it.language, it.label)) 0 else 1 }
            .take(MAX_SUBTITLES)

    private fun JSONArray?.strings(): List<String> {
        if (this == null) return emptyList()
        return buildList { for (i in 0 until length()) optString(i).takeIf { it.isNotBlank() }?.let(::add) }
    }

    private fun resourceNames(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val names = linkedSetOf<String>()
        for (i in 0 until array.length()) {
            when (val value = array.opt(i)) {
                is String -> value.takeIf { it.isNotBlank() }?.let(names::add)
                is JSONObject -> value.optString("name").takeIf { it.isNotBlank() }?.let(names::add)
            }
        }
        return names.toList()
    }

    private fun resourceObjects(array: JSONArray?): List<JSONObject> {
        if (array == null) return emptyList()
        return buildList { for (i in 0 until array.length()) array.optJSONObject(i)?.let(::add) }
    }

    internal fun parseManifest(json: JSONObject, base: String): StremioManifest {
        val id = json.optString("id").takeIf { it.isNotBlank() }
            ?: throw StremioException("Manifest kimligi yok")
        val name = json.optString("name").takeIf { it.isNotBlank() }
            ?: throw StremioException("Manifest adi yok")
        val version = json.optString("version").ifBlank { "?" }
        val resourcesArray = json.optJSONArray("resources")
        val resources = resourceNames(resourcesArray)
        val objects = resourceObjects(resourcesArray)
        val manifestTypes = json.optJSONArray("types").strings()
        val manifestIdPrefixes = json.optJSONArray("idPrefixes").strings()
        val types = (manifestTypes + objects.flatMap { it.optJSONArray("types").strings() }).distinct()
        val idPrefixes = (manifestIdPrefixes + objects.flatMap { it.optJSONArray("idPrefixes").strings() }).distinct()
        val resourceScopes = buildList<StremioResource> {
            if (resourcesArray != null) {
                for (index in 0 until resourcesArray.length()) {
                    when (val value = resourcesArray.opt(index)) {
                        is String -> value.takeIf { it.isNotBlank() }?.let { add(StremioResource(it)) }
                        is JSONObject -> value.optString("name").takeIf { it.isNotBlank() }?.let { name ->
                            add(StremioResource(
                                name = name,
                                types = if (value.has("types")) value.optJSONArray("types").strings() else null,
                                idPrefixes = if (value.has("idPrefixes")) value.optJSONArray("idPrefixes").strings() else null,
                            ))
                        }
                    }
                }
            }
        }
        val catalogs = buildList<StremioCatalogDefinition> {
            val array = json.optJSONArray("catalogs") ?: return@buildList
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let { StremioCatalogParser.catalog(it) }?.let(::add)
            }
        }
        val known = setOf("stream", "catalog", "meta", "subtitles")
        if (resources.none { known.contains(it) }) {
            throw StremioException("Add-on bilinen kaynak sunmuyor")
        }
        if (types.isNotEmpty() && types.none { it == "movie" || it == "series" || it == "anime" }) {
            throw StremioException("Add-on film/dizi desteklemiyor")
        }
        if (!resources.contains("stream") && !resources.contains("subtitles") &&
            !resources.contains("catalog") && !resources.contains("meta")
        ) {
            throw StremioException("Desteklenmeyen kaynak")
        }
        // Kitsu/AniList and similar legitimate non-IMDb catalogs are valid add-ons.
        // IMDb-prefix eligibility is enforced per stream/subtitle request, not by
        // rejecting the entire manifest during registration.
        StremioAddonStore.normalizeBaseUrl(base) ?: throw StremioException("Gecersiz adres")
        return StremioManifest(
            id = id,
            name = name,
            version = version,
            types = types,
            resources = resources,
            idPrefixes = idPrefixes,
            resourceScopes = resourceScopes,
            catalogs = catalogs,
            manifestTypes = manifestTypes,
            manifestIdPrefixes = manifestIdPrefixes,
        )
    }

    private suspend fun getJson(
        url: String,
        readTimeoutMs: Int = READ_TIMEOUT_MS,
        accept: String = JSON_ACCEPT,
    ): JSONObject {
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull()
            ?: throw StremioSecurityException("Gecersiz add-on adresi")
        val result = transport.fetch(
            policy = PlaybackUrlPolicy(setOf(host), resolve),
            initialUrl = url,
            headers = emptyMap(),
            accept = accept,
            connectTimeoutMillis = CONNECT_TIMEOUT_MS,
            readTimeoutMillis = readTimeoutMs,
            maxBodyBytes = MAX_RESPONSE_BYTES,
            scope = scope,
        )
        val fetched = result.fetched ?: when (result.failure) {
            BoundedPlaybackTransport.Failure.SECURITY -> throw StremioSecurityException("Add-on ag guvenligi reddedildi")
            BoundedPlaybackTransport.Failure.HTTP -> throw StremioProviderException("Add-on HTTP ${result.httpStatus}")
            else -> throw StremioException("Add-on yaniti kabul edilmedi")
        }
        if (!jsonContentType(fetched.contentType)) throw StremioException("Add-on JSON dondurmedi")
        return JSONObject(fetched.body.orEmpty())
    }

    private fun jsonContentType(value: String): Boolean {
        val mime = value.substringBefore(';').trim().lowercase()
        // An absent type only permits bounded JSON parsing; it grants no source or playback privilege.
        return mime.isEmpty() || mime == "application/json" ||
            mime.startsWith("application/") && mime.endsWith("+json")
    }

    private fun isTurkishSubtitle(language: String?, label: String?): Boolean {
        val lang = language?.lowercase().orEmpty()
        if (lang in setOf("tr", "tur", "turkish", "tr-tr")) return true
        val text = label?.lowercase().orEmpty()
        return text.contains("turk") || text.contains("türk")
    }

    private fun quality(text: String?): String? {
        val match = QUALITY.find(text.orEmpty()) ?: return null
        return match.value.lowercase()
    }

    private fun parseHeaders(stream: JSONObject): Map<String, String> {
        val request = stream.optJSONObject("behaviorHints")
            ?.optJSONObject("proxyHeaders")
            ?.optJSONObject("request")
            ?: return emptyMap()
        val result = linkedMapOf<String, String>()
        for (key in request.keys()) {
            if (result.size >= MAX_HEADERS) break
            val value = request.optString(key)
            if (key.isBlank() || value.isBlank()) continue
            if (key.length > 100 || value.length > 500) continue
            if (key.contains('\n') || key.contains('\r') || value.contains('\n') || value.contains('\r')) continue
            result[key] = value
        }
        return result
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MANIFEST_READ_TIMEOUT_MS = 15_000
        private const val API_TIMEOUT_MS = 15_000L
        private const val API_READ_TIMEOUT_MS = 7_000 // 8 s connect + 7 s read stays within the API bound.
        private const val MAX_SEARCH_LENGTH = 100
        private const val MAX_EXTRA_VALUE_LENGTH = 100
        private const val MAX_RESPONSE_BYTES = 1_048_576L
        private const val MAX_HEADERS = 10
        private const val MAX_SUBTITLES = 50
        // Stremio add-on JSON. Unchanged default for every catalog/meta/manifest/stream/subtitle call.
        private const val JSON_ACCEPT = "application/json, application/*+json"
        // Kitsu JSON:API rejects any Accept carrying media type parameters (HTTP 406).
        private const val JSON_API_ACCEPT = "application/vnd.api+json"
        private val QUALITY = Regex("(?i)\\b(2160p|1440p|1080p|720p|576p|480p|360p|4k|8k)\\b")
    }
}

class StremioException(message: String) : Exception(message)
class StremioSecurityException(message: String) : Exception(message)
class StremioProviderException(message: String) : Exception(message)
