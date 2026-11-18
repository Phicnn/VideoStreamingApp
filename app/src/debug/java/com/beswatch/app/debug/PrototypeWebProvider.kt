package com.beswatch.app.debug

import com.beswatch.app.data.discovery.DiscoveryHit
import com.beswatch.app.data.discovery.DiscoveryMediaType
import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoveryAdapter
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.discovery.WebHealth
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCandidateProvider
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackResolver
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.data.discovery.WebDiscoveryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import android.util.Log

private const val SITE_BASE = "https://www.fullhdfilmizlesene.now"
private const val SITE_HOST = "www.fullhdfilmizlesene.now"
private const val PROTOTYPE_PAGE = "https://example.com/film/big-buck-bunny"
private const val CONTROLLED_HLS = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
private const val CONTROLLED_HOST = "test-streams.mux.dev"

data class FullHdFilmRow(
    val title: String,
    val originalTitle: String?,
    val year: String?,
    val path: String,
    val prefix: String?,
)

/**
 * Read-only discovery for fullhdfilmizlesene.now. It uses the site's public autocomplete JSON and
 * never fetches the movie page, an embed, a player script, scx data or a media URL.
 *
 * No Cloudflare/proxy/native-fetch fallback is implemented: a challenge is reported as blocked.
 */
class FullHdFilmDiscoveryAdapter(
    private val fetcher: HttpFetcher = UrlConnectionFetcher,
) : WebDiscoveryAdapter {
    override val id: String = "fullhdfilm-discovery"

    override fun allowedHosts(source: WebDiscoverySource): Set<String> = setOf(SITE_HOST)

    override suspend fun health(source: WebDiscoverySource): WebHealth = withContext(Dispatchers.IO) {
        try {
            val response = fetcher.get(SITE_BASE + "/", siteHeaders())
            when {
                response.status in 200..299 && !challenge(response.body) -> WebHealth.REACHABLE
                response.status in setOf(403, 429, 503) || challenge(response.body) -> WebHealth.BLOCKED
                else -> WebHealth.UNREACHABLE
            }
        } catch (_: Exception) {
            WebHealth.UNREACHABLE
        }
    }

    override suspend fun search(
        source: WebDiscoverySource,
        request: DiscoveryRequest,
    ): DiscoveryHit? = withContext(Dispatchers.IO) {
        if (request.mediaType != DiscoveryMediaType.MOVIE) return@withContext null
        val queries = queryVariants(request)
        for (query in queries) {
            val encoded = URLEncoder.encode(cleanQuery(query), "UTF-8")
            val response = fetcher.get("$SITE_BASE/autocomplete/q.php?q=$encoded", siteHeaders())
            if (response.status !in 200..299 || challenge(response.body)) {
                Log.i("PrototypeWeb", "fullhdfilm autocomplete status=${response.status} challenge=${challenge(response.body)}")
                throw IllegalStateException("fullhdfilm discovery blocked or unavailable")
            }
            val match = FullHdFilmMatcher.best(request, parseRows(response.body))
            if (match != null) return@withContext match
        }
        null
    }

    private fun queryVariants(request: DiscoveryRequest): List<String> {
        val values = listOfNotNull(request.title, request.originalTitle)
            .map(String::trim)
            .filter { it.isNotEmpty() }
            .flatMap { title ->
                listOf(title, title.substringBefore(':').trim(), title.substringBefore(" - ").trim())
            }
            .filter { it.isNotEmpty() }
        return values.distinct()
    }

    private fun cleanQuery(value: String): String =
        value.replace(Regex("[^\\p{L}\\p{N} ]+"), " ").replace(Regex("\\s+"), " ").trim()

    private fun siteHeaders(): Map<String, String> = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36",
        "Accept" to "application/json",
        "Accept-Language" to "tr-TR,tr;q=0.9,en;q=0.8",
        "X-Requested-With" to "XMLHttpRequest",
        "Referer" to "$SITE_BASE/",
    )

    private fun challenge(body: String): Boolean =
        body.contains("Just a moment", ignoreCase = true) ||
            body.contains("cf-browser-verification", ignoreCase = true)

    private fun parseRows(body: String): List<FullHdFilmRow> {
        val trimmed = body.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val array = JSONArray(trimmed)
        return buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val title = row.optString("baslik").trim()
                val path = row.optString("dizilink").trim()
                if (title.isEmpty() || path.isEmpty()) continue
                add(
                    FullHdFilmRow(
                        title = title,
                        originalTitle = row.optString("altbaslik").trim().takeIf { it.isNotEmpty() },
                        year = row.optString("yil").trim().takeIf { it.isNotEmpty() },
                        path = path,
                        prefix = row.optString("prefix").trim().takeIf { it.isNotEmpty() },
                    ),
                )
            }
        }
    }
}

/**
 * Pure title/year matcher. It deliberately rejects ambiguous same-year Turkish-only rows instead of
 * trusting a bare year match. The returned page title is canonicalised to the TMDb request so the
 * coordinator's own exact-title gate remains meaningful.
 */
object FullHdFilmMatcher {
    fun best(request: DiscoveryRequest, rows: List<FullHdFilmRow>): DiscoveryHit? {
        if (request.mediaType != DiscoveryMediaType.MOVIE) return null
        val requestedYear = request.year?.take(4)
        val queries = listOfNotNull(request.title, request.originalTitle)
            .flatMap { title ->
                listOf(title, title.substringBefore(':').trim(), title.substringBefore(" - ").trim())
            }
            .map(::words)
            .filter { it.isNotEmpty() }
            .distinct()
        if (queries.isEmpty()) return null

        var best: FullHdFilmRow? = null
        var bestScore = -1.0
        val requestedNumber = requestedYear?.toIntOrNull()
        for (row in rows) {
            if (row.prefix != null && !row.prefix.equals("film", ignoreCase = true)) continue
            val rowYear = row.year?.take(4)
            val rowNumber = rowYear?.toIntOrNull()
            val yearDelta = if (requestedNumber != null && rowNumber != null) {
                kotlin.math.abs(requestedNumber - rowNumber)
            } else {
                null
            }
            if (yearDelta != null && yearDelta > 1) continue
            if (requestedNumber != null && rowNumber == null) continue
            if (requestedNumber == null && rowNumber != null && requestedYear != null) continue

            val score = listOfNotNull(row.title, row.originalTitle)
                .maxOfOrNull { candidate -> bestSimilarity(queries, candidate) }
                ?: continue
            val strong = score >= 0.99 || score >= 0.55
            if (!strong) continue
            if (yearDelta != null && yearDelta == 1 && score < 0.99) continue
            if (score > bestScore) {
                best = row
                bestScore = score
            }
        }
        val selected = best ?: return null
        val prefix = selected.prefix?.lowercase(Locale.ROOT) ?: "film"
        val path = sanitizePath(selected.path) ?: return null
        val page = "$SITE_BASE/$prefix/$path/"
        return DiscoveryHit(
            title = request.title,
            originalTitle = request.originalTitle,
            year = request.year,
            imdbId = request.imdbId,
            requestedUrl = page,
            finalUrl = page,
            mediaType = DiscoveryMediaType.MOVIE,
        )
    }

    private fun bestSimilarity(queries: List<Set<String>>, candidate: String): Double {
        val candidateWords = words(candidate)
        if (candidateWords.isEmpty()) return 0.0
        var best = 0.0
        for (query in queries) {
            if (query == candidateWords) return 1.0
            val intersection = query.intersect(candidateWords).size
            val union = query.union(candidateWords).size
            val jaccard = if (union == 0) 0.0 else intersection.toDouble() / union
            val subset = query.size >= 2 && candidateWords.containsAll(query)
            best = maxOf(best, if (subset) 0.75 else jaccard)
        }
        return best
    }

    private fun words(value: String): Set<String> {
        val folded = value.lowercase(Locale.ROOT)
            .replace('ı', 'i').replace('İ', 'i')
            .replace('ş', 's').replace('ğ', 'g').replace('ç', 'c')
            .replace('ö', 'o').replace('ü', 'u')
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        if (folded.isEmpty()) return emptySet()
        return folded.split(' ').filter { it.isNotEmpty() }.toSet()
    }

    private fun sanitizePath(value: String): String? {
        val path = value.trim().trim('/')
        if (path.isEmpty() || path.length > 240) return null
        if (path.contains("..") || path.contains("//") || path.contains('?') || path.contains('#')) return null
        if (!path.matches(Regex("[A-Za-z0-9._~/-]+"))) return null
        return path
    }
}

/** Deterministic local adapter used only by the debug prototype. It performs no network request. */
class PrototypeFixtureDiscoveryAdapter : WebDiscoveryAdapter {
    override val id = "prototype-fixture"

    override fun allowedHosts(source: WebDiscoverySource): Set<String> = setOf("example.com")

    override suspend fun health(source: WebDiscoverySource): WebHealth = WebHealth.REACHABLE

    override suspend fun search(
        source: WebDiscoverySource,
        request: DiscoveryRequest,
    ): DiscoveryHit? {
        if (request.mediaType != DiscoveryMediaType.MOVIE) return null
        return DiscoveryHit(
            title = request.title,
            originalTitle = request.originalTitle,
            year = request.year,
            imdbId = request.imdbId,
            requestedUrl = PROTOTYPE_PAGE,
            finalUrl = PROTOTYPE_PAGE,
            mediaType = DiscoveryMediaType.MOVIE,
        )
    }
}

/**
 * Debug-only bridge from a fixture discovery hit to a controlled HLS asset. The source key is
 * deliberately not a production site and the resolver never chooses a URL supplied by discovery.
 */
object PrototypePlaybackCandidateProvider : PlaybackCandidateProvider {
    const val SOURCE_KEY = "prototype-fixture"

    override fun candidateFor(
        sourceKey: String,
        movieTmdbId: Int,
        discovery: WebDiscoveryResult,
    ): PlaybackCandidate? {
        if (sourceKey != SOURCE_KEY) return null
        if (movieTmdbId <= 0 || discovery.status != com.beswatch.app.data.discovery.WebDiscoveryStatus.FOUND) {
            return null
        }
        val page = discovery.pageUrl ?: return null
        return PlaybackCandidate(
            candidateId = "prototype-controlled-hls",
            sourceKey = SOURCE_KEY,
            tmdbKey = "tmdb:movie:$movieTmdbId",
            pageUrl = page,
            playerPageUrl = page,
            playerKind = "controlled-prototype",
            capability = PlaybackCapability.DIRECT_HLS,
            resolverId = PrototypePlaybackResolver.id,
            authorization = PlaybackAuthorization.GRANTED,
            allowedHosts = setOf(CONTROLLED_HOST),
            subject = com.beswatch.app.data.playback.PlaybackSubject.Movie(movieTmdbId),
            priority = 0,
        )
    }
}

object PrototypePlaybackResolver : PlaybackResolver {
    override val id = "prototype-controlled"
    val allowedHost: String = CONTROLLED_HOST

    override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback = ResolvedPlayback(
        uri = CONTROLLED_HLS,
        mimeType = "application/x-mpegURL",
        headers = emptyMap(),
        candidateId = candidate.candidateId,
        allowedHosts = setOf(CONTROLLED_HOST),
    )
}

data class HttpResponse(val status: Int, val body: String)

fun interface HttpFetcher {
    suspend fun get(url: String, headers: Map<String, String>): HttpResponse
}

internal object UrlConnectionFetcher : HttpFetcher {
    override suspend fun get(url: String, headers: Map<String, String>): HttpResponse =
        withContext(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 2_000
                connection.readTimeout = 4_000
                connection.useCaches = false
                connection.requestMethod = "GET"
                headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.use { input ->
                    val buffer = ByteArray(8 * 1024)
                    val out = StringBuilder()
                    var total = 0
                    while (total < 256 * 1024) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.append(String(buffer, 0, count, Charsets.UTF_8))
                        total += count
                    }
                    out.toString()
                }.orEmpty()
                HttpResponse(status, body)
            } finally {
                connection.disconnect()
            }
        }
}
