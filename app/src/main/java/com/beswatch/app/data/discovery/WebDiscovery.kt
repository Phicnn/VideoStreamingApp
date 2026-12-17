package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourcePolicy
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.playback.PlaybackSubject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/** A registered WEB source, kept separate from its capability claims. */
data class WebDiscoverySource(
    val key: String,
    val label: String,
    val url: String,
    val support: WebSourceSupport,
)

enum class DiscoveryMediaType { MOVIE, SERIES_EPISODE }

data class DiscoveryRequest(
    val title: String,
    val originalTitle: String?,
    val year: String?,
    val imdbId: String? = null,
    /** Typed subject; null keeps the legacy movie request constructor compatible. */
    val subject: PlaybackSubject? = null,
    val episodeTitle: String? = null,
    val airDate: String? = null,
) {
    val mediaType: DiscoveryMediaType
        get() = if (subject is PlaybackSubject.SeriesEpisode) {
            DiscoveryMediaType.SERIES_EPISODE
        } else {
            DiscoveryMediaType.MOVIE
        }

    val episode: PlaybackSubject.SeriesEpisode?
        get() = subject as? PlaybackSubject.SeriesEpisode

    companion object {
        /** Movie request with an explicit typed identity for new callers. */
        fun movie(
            tmdbId: Int,
            title: String,
            originalTitle: String?,
            year: String?,
            imdbId: String? = null,
        ): DiscoveryRequest = DiscoveryRequest(
            title = title,
            originalTitle = originalTitle,
            year = year,
            imdbId = imdbId,
            subject = PlaybackSubject.Movie(tmdbId),
        )

        /**
         * Episode request. `title`/`originalTitle` are the series titles; season and episode are
         * carried only by the typed subject so they cannot be re-indexed accidentally.
         */
        fun episode(
            subject: PlaybackSubject.SeriesEpisode,
            seriesTitle: String,
            seriesOriginalTitle: String?,
            firstAirYear: String?,
            episodeTitle: String?,
            airDate: String?,
            imdbId: String? = null,
        ): DiscoveryRequest = DiscoveryRequest(
            title = seriesTitle,
            originalTitle = seriesOriginalTitle,
            year = firstAirYear,
            imdbId = imdbId,
            subject = subject,
            episodeTitle = episodeTitle,
            airDate = airDate,
        )
    }
}

/** A page-level hit. Finding a movie/episode page is never playback verification. */
data class DiscoveryHit(
    val title: String,
    val originalTitle: String? = null,
    val year: String? = null,
    val imdbId: String? = null,
    val requestedUrl: String,
    val finalUrl: String = requestedUrl,
    val mediaType: DiscoveryMediaType = DiscoveryMediaType.MOVIE,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
)

enum class WebHealth { REACHABLE, BLOCKED, UNREACHABLE }

enum class WebDiscoveryStatus {
    FOUND,
    NOT_FOUND,
    UNSUPPORTED,
    PERMISSION_DENIED,
    ERROR,
    TIMEOUT,
}

data class WebDiscoveryResult(
    val sourceKey: String,
    val sourceLabel: String,
    val status: WebDiscoveryStatus,
    val pageUrl: String? = null,
    val message: String? = null,
)

/**
 * Site-specific search adapter. Production contains no authorized adapter yet; callers must not
 * register one without an approved, documented permission/allowlist.
 */
interface WebDiscoveryAdapter {
    val id: String
    fun allowedHosts(source: WebDiscoverySource): Set<String>
    suspend fun health(source: WebDiscoverySource): WebHealth
    suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit?
}

/**
 * Runs at most four source searches, serializes same-host work, and applies one 15-second deadline.
 * It never fetches a page itself; the adapter owns its bounded, allowlisted request.
 */
class WebDiscoveryCoordinator(
    private val adapters: List<WebDiscoveryAdapter> = emptyList(),
    private val maxConcurrency: Int = 4,
    private val deadlineMillis: Long = 15_000,
    private val healthTimeoutMillis: Long = 2_000,
    private val onResult: (WebDiscoveryResult) -> Unit = {},
    private val hostResolver: suspend (String) -> List<String> = { host ->
        withContext(Dispatchers.IO) { InetAddress.getAllByName(host).mapNotNull { it.hostAddress } }
    },
) {
    private val adapterById = adapters.associateBy { it.id }

    /** True when an adapter with [id] is registered; used to fail fast on mismatched wiring. */
    internal fun hasAdapter(id: String): Boolean = adapterById.containsKey(id)

    suspend fun discover(
        sources: List<WebDiscoverySource>,
        request: DiscoveryRequest,
    ): List<WebDiscoveryResult> {
        require(maxConcurrency in 1..8)
        require(deadlineMillis > 0)
        val bounded = sources.take(MAX_SOURCES)
        val results = ConcurrentHashMap<String, WebDiscoveryResult>()
        val eligible = mutableListOf<WebDiscoverySource>()

        for (source in bounded) {
            val early = precheck(source)
            if (early != null) {
                results[source.key] = early
                onResult(early)
            } else {
                eligible += source
            }
        }
        if (eligible.isEmpty()) return bounded.mapNotNull { results[it.key] }

        val semaphore = Semaphore(maxConcurrency)
        val hostLocks = mutableMapOf<String, Mutex>()
        val lock = Mutex()
        coroutineScope {
            val jobs = eligible.map { source ->
                async {
                    semaphore.withPermit {
                        val host = hostOf(source.url) ?: ""
                        val hostLock = lock.withLock { hostLocks.getOrPut(host) { Mutex() } }
                        val result = hostLock.withLock { evaluate(source, request) }
                        results[source.key] = result
                        onResult(result)
                        result
                    }
                }
            }
            val completed = withTimeoutOrNull(deadlineMillis) { jobs.awaitAll() }
            if (completed == null) {
                jobs.filter { !it.isCompleted }.forEach { it.cancel() }
                for (source in eligible) {
                    if (!results.containsKey(source.key)) {
                        val result = WebDiscoveryResult(
                            source.key,
                            source.label,
                            WebDiscoveryStatus.TIMEOUT,
                            message = "Keşif 15 saniyelik süre sınırını aştı.",
                        )
                        results[source.key] = result
                        onResult(result)
                    }
                }
            }
            // Do not let a slow adapter hold the caller after the global deadline.
            jobs.filter { it.isActive }.forEach { it.cancel() }
        }
        return bounded.mapNotNull { results[it.key] }
    }

    private fun precheck(source: WebDiscoverySource): WebDiscoveryResult? {
        val adapter = source.support.adapterId?.let(adapterById::get)
            ?: return result(source, WebDiscoveryStatus.UNSUPPORTED, "Bu kaynak için otomatik arama adaptörü yok.")
        if (source.support.permission != WebPermission.GRANTED) {
            return result(source, WebDiscoveryStatus.PERMISSION_DENIED, "Bu kaynakta otomatik arama izni yok.")
        }
        if (source.support.autoSearch != WebAutoSearch.SUPPORTED) {
            return result(source, WebDiscoveryStatus.UNSUPPORTED, "Bu kaynakta otomatik arama desteklenmiyor.")
        }
        if (!urlShapeAllowed(source.url, adapter.allowedHosts(source))) {
            return result(source, WebDiscoveryStatus.ERROR, "Kaynak adresi güvenli allowlist dışında.")
        }
        if (source.support.reachability == WebReachability.BLOCKED ||
            source.support.reachability == WebReachability.UNREACHABLE
        ) {
            return result(source, WebDiscoveryStatus.ERROR, "Kaynak erişilebilir değil.")
        }
        return null
    }

    private suspend fun evaluate(
        source: WebDiscoverySource,
        request: DiscoveryRequest,
    ): WebDiscoveryResult {
        val adapter = source.support.adapterId?.let(adapterById::get)
            ?: return result(source, WebDiscoveryStatus.UNSUPPORTED)
        return try {
            if (!safeRequestUrl(source.url, adapter.allowedHosts(source))) {
                return result(source, WebDiscoveryStatus.ERROR, "Kaynak adresi güvenli allowlist dışında.")
            }
            if (source.support.reachability == WebReachability.UNKNOWN) {
                val health = try {
                    withTimeout(healthTimeoutMillis) { adapter.health(source) }
                } catch (timeout: TimeoutCancellationException) {
                    return result(source, WebDiscoveryStatus.ERROR, "Kaynak sağlık kontrolü zaman aşımına uğradı.")
                }
                if (health != WebHealth.REACHABLE) {
                    return result(source, WebDiscoveryStatus.ERROR, "Kaynak sağlık kontrolü başarısız.")
                }
            }
            val hit = adapter.search(source, request)
                ?: return result(
                    source,
                    WebDiscoveryStatus.NOT_FOUND,
                    if (request.episode != null) "Dizi bölümü bulunamadı." else "Film sayfası bulunamadı.",
                )
            if (!safeRequestUrl(hit.requestedUrl, adapter.allowedHosts(source)) ||
                !safeRequestUrl(hit.finalUrl, adapter.allowedHosts(source))
            ) {
                return result(source, WebDiscoveryStatus.ERROR, "Kaynak yanıtı güvenli URL politikasını geçmedi.")
            }
            if (!matches(request, hit)) {
                return result(
                    source,
                    WebDiscoveryStatus.NOT_FOUND,
                    if (request.episode != null) {
                        "Sezon/bölüm kimliği doğrulanamadı."
                    } else {
                        "Film başlığı/yılı doğrulanamadı."
                    },
                )
            }
            result(
                source,
                WebDiscoveryStatus.FOUND,
                if (request.episode != null) {
                    "Dizi bölümü sayfası bulundu; oynatma doğrulanmadı."
                } else {
                    "Film sayfası bulundu; oynatma doğrulanmadı."
                },
                pageUrl = hit.finalUrl,
            )
        } catch (timeout: TimeoutCancellationException) {
            result(source, WebDiscoveryStatus.ERROR, "Kaynak keşfi zaman aşımına uğradı.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            result(source, WebDiscoveryStatus.ERROR, "Kaynak keşfi tamamlanamadı.")
        }
    }

    private fun urlShapeAllowed(raw: String, allowedHosts: Set<String>): Boolean {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true) || !uri.rawUserInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase()?.removeSurrounding("[", "]") ?: return false
        if (host !in allowedHosts.map { it.lowercase() }) return false
        return WebSourcePolicy.automaticHostAllowed(raw)
    }

    private suspend fun safeRequestUrl(raw: String, allowedHosts: Set<String>): Boolean {
        if (!urlShapeAllowed(raw, allowedHosts)) return false
        val host = runCatching { URI(raw.trim()).host?.lowercase()?.removeSurrounding("[", "]") }.getOrNull()
            ?: return false
        val addresses = try {
            hostResolver(host)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        }
        return addresses.isNotEmpty() && addresses.none(::unsafeAddress)
    }

    private fun unsafeAddress(raw: String): Boolean {
        val host = raw.substringBefore('%').trim().removeSurrounding("[", "]")
        if (host == "::1" || host == "0.0.0.0") return true
        if (host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")) return true
        val parts = host.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return false
        return parts[0] == 10 || parts[0] == 127 || parts[0] == 169 && parts[1] == 254 ||
            parts[0] == 192 && parts[1] == 168 ||
            parts[0] == 172 && parts[1] in 16..31 ||
            parts[0] == 0
    }

    private fun matches(request: DiscoveryRequest, hit: DiscoveryHit): Boolean {
        val episode = request.episode
        if (episode != null) {
            // A title match alone is never enough for an episode. The adapter must explicitly
            // provide the same media type and exact TMDb season/episode numbers; season 0 is valid.
            if (hit.mediaType != DiscoveryMediaType.SERIES_EPISODE) return false
            if (hit.seasonNumber != episode.seasonNumber || hit.episodeNumber != episode.episodeNumber) {
                return false
            }
        } else if (hit.mediaType == DiscoveryMediaType.SERIES_EPISODE) {
            return false
        }
        val requestedTitles = listOfNotNull(request.title, request.originalTitle)
            .map(::normalize)
            .filter { it.isNotEmpty() }
        val hitTitles = listOfNotNull(hit.title, hit.originalTitle)
            .map(::normalize)
            .filter { it.isNotEmpty() }
        if (requestedTitles.isEmpty() || hitTitles.none { it in requestedTitles }) return false
        if (episode == null && !request.year.isNullOrBlank()) {
            if (hit.year.isNullOrBlank() || hit.year.take(4) != request.year.take(4)) return false
        }
        if (!request.imdbId.isNullOrBlank() && !hit.imdbId.isNullOrBlank() &&
            !request.imdbId.equals(hit.imdbId, ignoreCase = true)
        ) return false
        return true
    }

    private fun normalize(value: String?): String = value.orEmpty().trim().lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    private fun result(
        source: WebDiscoverySource,
        status: WebDiscoveryStatus,
        message: String? = null,
        pageUrl: String? = null,
    ) = WebDiscoveryResult(source.key, source.label, status, pageUrl, message)

    private fun hostOf(raw: String): String? = runCatching { URI(raw).host?.lowercase() }.getOrNull()

    companion object {
        const val MAX_SOURCES = 10
    }
}
