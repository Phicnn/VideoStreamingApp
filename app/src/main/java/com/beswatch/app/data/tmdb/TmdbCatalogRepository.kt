package com.beswatch.app.data.tmdb

import com.beswatch.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * TMDb catalogue reads used by the V4 home/detail/search surfaces.
 *
 * The older [TmdbRepository] remains the conservative title/year enrichment path. This repository
 * accepts only catalogue endpoints, validates every response and never treats metadata as playback
 * evidence. Requests are bounded, same-key work is coalesced, and successful responses are cached
 * in memory only.
 */
class TmdbCatalogRepository internal constructor(
    private val client: TmdbClient,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    maxCacheEntries: Int = MAX_CACHE_ENTRIES,
) {
    constructor() : this(TmdbClient(BuildConfig.TMDB_READ_ACCESS_TOKEN, BuildConfig.TMDB_API_KEY))

    val configured: Boolean get() = client.configured

    private class CacheEntry(val value: Any, val expiresAtMillis: Long)

    private val cache = object : LinkedHashMap<String, CacheEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > maxCacheEntries
    }
    private val cacheLock = Any()
    private val flightLock = Any()
    private val flights = HashMap<String, CompletableDeferred<*>>()

    suspend fun popular(page: Int = 1): TmdbCatalogPage = page(
        path = "movie/popular",
        parameters = linkedMapOf("language" to LANGUAGE, "region" to REGION, "page" to validPage(page).toString()),
        requestedPage = page,
        cacheKey = "popular:$page",
        ttlMillis = POPULAR_TTL,
    )

    suspend fun trending(page: Int = 1): TmdbCatalogPage = page(
        path = "trending/movie/week",
        parameters = linkedMapOf("language" to LANGUAGE, "page" to validPage(page).toString()),
        requestedPage = page,
        cacheKey = "trending:$page",
        ttlMillis = TRENDING_TTL,
    )

    suspend fun discover(page: Int = 1, genreId: Int? = null): TmdbCatalogPage {
        validPage(page)
        if (genreId != null && genreId <= 0) throw TmdbCatalogException.InvalidRequest
        val parameters = linkedMapOf(
            "language" to LANGUAGE,
            "region" to REGION,
            "sort_by" to "popularity.desc",
            "include_adult" to "false",
            "page" to page.toString(),
        )
        genreId?.let { parameters["with_genres"] = it.toString() }
        return page(
            path = "discover/movie",
            parameters = parameters,
            requestedPage = page,
            cacheKey = "discover:${genreId ?: "all"}:$page",
            ttlMillis = DISCOVER_TTL,
        )
    }

    suspend fun search(query: String, page: Int = 1): TmdbCatalogPage {
        val normalized = query.trim()
        if (normalized.length !in 1..MAX_QUERY || normalized.any { it.isISOControl() }) {
            throw TmdbCatalogException.InvalidRequest
        }
        validPage(page)
        return page(
            path = "search/movie",
            parameters = linkedMapOf(
                "query" to normalized,
                "language" to LANGUAGE,
                "include_adult" to "false",
                "page" to page.toString(),
            ),
            requestedPage = page,
            cacheKey = "search:${normalized.lowercase(Locale.ROOT)}:$page",
            ttlMillis = SEARCH_TTL,
        )
    }

    /** Direct TMDb id detail. Unlike the legacy enrichment path, no title/date matching is attempted. */
    suspend fun movie(id: Int): TmdbMovie {
        if (id <= 0) throw TmdbCatalogException.InvalidRequest
        ensureConfigured()
        return cached("detail:$id", DETAIL_TTL) {
            val json = request(
                "movie/$id",
                linkedMapOf("language" to LANGUAGE, "append_to_response" to "credits"),
            )
            parse { parseMovie(json, id) }
        }
    }

    private suspend fun page(
        path: String,
        parameters: Map<String, String>,
        requestedPage: Int,
        cacheKey: String,
        ttlMillis: Long,
    ): TmdbCatalogPage {
        ensureConfigured()
        validPage(requestedPage)
        return cached(cacheKey, ttlMillis) {
            val json = request(path, parameters)
            parse { parsePage(json, requestedPage) }
        }
    }

    private suspend fun request(path: String, parameters: Map<String, String>): JSONObject =
        try {
            client.get(path, parameters)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: TmdbRequestFailure) {
            throw mapFailure(failure)
        }

    private suspend fun <T> cached(key: String, ttlMillis: Long, load: suspend () -> T): T {
        cachedValue(key)?.let { @Suppress("UNCHECKED_CAST") return it as T }

        val pending = CompletableDeferred<T>()
        val existing = synchronized(flightLock) {
            val running = flights[key]
            if (running == null) {
                flights[key] = pending
                null
            } else {
                running
            }
        }
        if (existing != null) {
            @Suppress("UNCHECKED_CAST")
            return (existing as Deferred<T>).await()
        }

        try {
            val value = load()
            synchronized(cacheLock) {
                cache[key] = CacheEntry(value as Any, nowMillis() + ttlMillis)
            }
            pending.complete(value)
            return value
        } catch (failure: Throwable) {
            pending.completeExceptionally(failure)
            throw failure
        } finally {
            synchronized(flightLock) {
                if (flights[key] === pending) flights.remove(key)
            }
        }
    }

    private fun cachedValue(key: String): Any? = synchronized(cacheLock) {
        val entry = cache[key] ?: return null
        if (entry.expiresAtMillis <= nowMillis()) {
            cache.remove(key)
            null
        } else {
            entry.value
        }
    }

    private fun ensureConfigured() {
        if (!client.configured) throw TmdbCatalogException.NotConfigured
    }

    private fun validPage(page: Int): Int {
        if (page !in 1..TmdbCatalogPage.MAX_PAGE) throw TmdbCatalogException.InvalidRequest
        return page
    }

    private fun mapFailure(failure: TmdbRequestFailure): TmdbCatalogException = when (failure.kind) {
        TmdbFailure.NETWORK -> TmdbCatalogException.Network
        TmdbFailure.TIMEOUT -> TmdbCatalogException.Timeout
        TmdbFailure.RATE_LIMIT -> TmdbCatalogException.RateLimited(failure.retryAfterSeconds)
        TmdbFailure.INVALID_RESPONSE -> TmdbCatalogException.InvalidResponse
        TmdbFailure.HTTP -> when (failure.status) {
            401, 403 -> TmdbCatalogException.Authentication
            404 -> TmdbCatalogException.NotFound
            else -> TmdbCatalogException.Http(failure.status ?: 0)
        }
    }

    private fun parsePage(json: JSONObject, requestedPage: Int): TmdbCatalogPage {
        val results = json.optJSONArray("results") ?: throw TmdbCatalogException.InvalidResponse
        if (results.length() > MAX_RESULTS) throw TmdbCatalogException.InvalidResponse
        val objects = (0 until results.length()).map { index ->
            results.optJSONObject(index) ?: throw TmdbCatalogException.InvalidResponse
        }
        val items = objects.mapNotNull(::catalogMovie).distinctBy { it.id }
        val totalPages = json.optInt("total_pages", 1).coerceIn(1, TmdbCatalogPage.MAX_PAGE)
        val totalResults = json.optInt("total_results", items.size).coerceAtLeast(0)
        val page = json.optInt("page", requestedPage).takeIf { it in 1..TmdbCatalogPage.MAX_PAGE }
            ?: requestedPage
        return TmdbCatalogPage(page, totalPages, totalResults, items)
    }

    private fun catalogMovie(json: JSONObject): TmdbCatalogMovie? {
        if (json.optBoolean("adult", false)) return null
        val id = positiveInt(json, "id") ?: return null
        val title = text(json, "title", MAX_TITLE) ?: return null
        val year = TmdbMatch.year(text(json, "release_date", 10))
        val votes = positiveInt(json, "vote_count") ?: 0
        val rating = (json.opt("vote_average") as? Number)?.toDouble()
            ?.takeIf { votes > 0 && it.isFinite() && it in 0.0..10.0 }
        return TmdbCatalogMovie(
            id = id,
            title = title,
            originalTitle = text(json, "original_title", MAX_TITLE) ?: title,
            year = year,
            overview = text(json, "overview", MAX_OVERVIEW),
            posterUrl = TmdbMatch.image(text(json, "poster_path", 200), 500),
            backdropUrl = TmdbMatch.image(text(json, "backdrop_path", 200), 780),
            rating = rating,
            voteCount = votes,
            genreIds = genreIdsFromSearch(json.optJSONArray("genre_ids")),
        )
    }

    private fun parseMovie(json: JSONObject, requestedId: Int): TmdbMovie {
        if (json.optBoolean("adult", false)) throw TmdbCatalogException.InvalidResponse
        val id = positiveInt(json, "id") ?: throw TmdbCatalogException.InvalidResponse
        if (id != requestedId) throw TmdbCatalogException.InvalidResponse
        val title = text(json, "title", MAX_TITLE) ?: throw TmdbCatalogException.InvalidResponse
        val votes = positiveInt(json, "vote_count") ?: 0
        val rating = (json.opt("vote_average") as? Number)?.toDouble()
            ?.takeIf { votes > 0 && it.isFinite() && it in 0.0..10.0 }
        val credits = json.optJSONObject("credits")
        return TmdbMovie(
            id = id,
            title = title,
            originalTitle = text(json, "original_title", MAX_TITLE) ?: title,
            year = TmdbMatch.year(text(json, "release_date", 10)).orEmpty(),
            overview = text(json, "overview", MAX_OVERVIEW),
            rating = rating,
            voteCount = votes,
            genres = names(json.optJSONArray("genres"), MAX_GENRES),
            cast = names(credits?.optJSONArray("cast"), MAX_CAST),
            directors = names(credits?.optJSONArray("crew"), MAX_DIRECTORS, "Director"),
            posterUrl = TmdbMatch.image(text(json, "poster_path", 200), 500),
            backdropUrl = TmdbMatch.image(text(json, "backdrop_path", 200), 780),
            genreIds = genreIds(json.optJSONArray("genres")),
            runtimeMinutes = validRuntimeMinutes(json),
            imdbId = text(json, "imdb_id", 12)?.takeIf { Regex("tt[0-9]{7,10}").matches(it) },
        )
    }

    /** TMDb runtime is optional; missing, zero, fractional, and implausible values are hidden. */
    private fun validRuntimeMinutes(json: JSONObject): Int? {
        val value = (json.opt("runtime") as? Number)?.toDouble() ?: return null
        if (!value.isFinite() || value < 1.0 || value > MAX_RUNTIME_MINUTES || value != value.toInt().toDouble()) {
            return null
        }
        return value.toInt()
    }

    private fun <T> parse(block: () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: TmdbCatalogException) {
        throw failure
    } catch (_: Exception) {
        throw TmdbCatalogException.InvalidResponse
    }

    private fun text(json: JSONObject, field: String, limit: Int): String? =
        (json.opt(field) as? String)?.trim()?.takeIf { it.isNotEmpty() }?.take(limit)

    private fun names(array: JSONArray?, max: Int, job: String? = null): List<String> =
        (0 until (array?.length() ?: 0)).asSequence().mapNotNull { index ->
            array?.optJSONObject(index)
                ?.takeIf { job == null || it.optString("job") == job }
                ?.let { text(it, "name", 100) }
        }.distinct().take(max).toList()

    private fun genreIds(array: JSONArray?): List<Int> = (0 until (array?.length() ?: 0)).asSequence()
        .mapNotNull { array?.optJSONObject(it)?.opt("id") as? Number }
        .map { it.toInt() }.filter { it > 0 }.distinct().take(MAX_GENRES).toList()

    private fun genreIdsFromSearch(array: JSONArray?): List<Int> = (0 until (array?.length() ?: 0)).asSequence()
        .mapNotNull { array?.opt(it) as? Number }
        .map { it.toInt() }.filter { it > 0 }.distinct().take(MAX_GENRES).toList()

    private fun positiveInt(json: JSONObject, field: String): Int? = (json.opt(field) as? Number)?.let {
        val value = it.toDouble()
        if (value.isFinite() && value in 1.0..Int.MAX_VALUE.toDouble() &&
            value == it.toLong().toDouble()) it.toInt() else null
    }

    private companion object {
        const val LANGUAGE = "tr-TR"
        const val REGION = "TR"
        const val MAX_QUERY = 240
        const val MAX_TITLE = 240
        const val MAX_OVERVIEW = 6000
        const val MAX_RESULTS = 20
        const val MAX_GENRES = 12
        const val MAX_CAST = 5
        const val MAX_DIRECTORS = 3
        const val MAX_CACHE_ENTRIES = 64
    const val MAX_RUNTIME_MINUTES = 1_440
        const val TRENDING_TTL = 5 * 60_000L
        const val POPULAR_TTL = 5 * 60_000L
        const val DISCOVER_TTL = 10 * 60_000L
        const val SEARCH_TTL = 3 * 60_000L
        const val DETAIL_TTL = 15 * 60_000L
    }
}
