package com.beswatch.app.data.tmdb

import com.beswatch.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * TMDb TV catalogue reads. It deliberately has its own cache and does not touch the film-only
 * [TmdbCatalogRepository], so existing film caching and parser behaviour remain unchanged.
 *
 * All metadata is display metadata; it is never source or playback evidence.
 */
class TmdbTvRepository internal constructor(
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
    private val flights = HashMap<String, Deferred<Any>>()

    // A caller that cancels its await must not cancel a shared in-flight request for other
    // callers. The shared load therefore runs independently and only publishes validated data.
    private val flightScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun popular(page: Int = 1): TmdbSeriesPage = page(
        path = "tv/popular",
        parameters = linkedMapOf("language" to LANGUAGE, "page" to validPage(page).toString()),
        requestedPage = page,
        cacheKey = "tv:popular:$page",
        ttlMillis = POPULAR_TTL,
    )

    suspend fun trending(page: Int = 1): TmdbSeriesPage = page(
        path = "trending/tv/week",
        parameters = linkedMapOf("language" to LANGUAGE, "page" to validPage(page).toString()),
        requestedPage = page,
        cacheKey = "tv:trending:$page",
        ttlMillis = TRENDING_TTL,
    )

    suspend fun discover(page: Int = 1, genreId: Int? = null): TmdbSeriesPage {
        validPage(page)
        if (genreId != null && genreId <= 0) throw TmdbCatalogException.InvalidRequest
        val parameters = linkedMapOf(
            "language" to LANGUAGE,
            "sort_by" to "popularity.desc",
            "include_adult" to "false",
            "page" to page.toString(),
        )
        genreId?.let { parameters["with_genres"] = it.toString() }
        return page(
            path = "discover/tv",
            parameters = parameters,
            requestedPage = page,
            cacheKey = "tv:discover:${genreId ?: "all"}:$page",
            ttlMillis = DISCOVER_TTL,
        )
    }

    suspend fun search(query: String, page: Int = 1): TmdbSeriesPage {
        val normalized = query.trim()
        if (normalized.length !in 1..MAX_QUERY || normalized.any { it.isISOControl() }) {
            throw TmdbCatalogException.InvalidRequest
        }
        validPage(page)
        return page(
            path = "search/tv",
            parameters = linkedMapOf(
                "query" to normalized,
                "language" to LANGUAGE,
                "include_adult" to "false",
                "page" to page.toString(),
            ),
            requestedPage = page,
            cacheKey = "tv:search:${normalized.lowercase(Locale.ROOT)}:$page",
            ttlMillis = SEARCH_TTL,
        )
    }

    suspend fun series(id: Int): TmdbSeries {
        if (id <= 0) throw TmdbCatalogException.InvalidRequest
        ensureConfigured()
        return cached("tv:series:$id", DETAIL_TTL) {
            val json = request(
                "tv/$id",
                linkedMapOf(
                    "language" to LANGUAGE,
                    // `aggregate_credits` can exceed the 1 MB response bound on long-running
                    // series (for example thousands of cast entries). The bounded `credits`
                    // payload carries the current cast and remains safely below the limit.
                    "append_to_response" to "external_ids,credits",
                ),
            )
            parse { parseSeries(json, id) }
        }
    }

    suspend fun season(seriesId: Int, seasonNumber: Int): TmdbSeason {
        if (seriesId <= 0 || seasonNumber < 0) throw TmdbCatalogException.InvalidRequest
        ensureConfigured()
        return cached("tv:season:$seriesId:$seasonNumber", SEASON_TTL) {
            val json = request(
                "tv/$seriesId/season/$seasonNumber",
                linkedMapOf("language" to LANGUAGE, "append_to_response" to "credits"),
            )
            parse { parseSeason(json, seriesId, seasonNumber) }
        }
    }

    suspend fun episode(seriesId: Int, seasonNumber: Int, episodeNumber: Int): TmdbEpisode {
        if (seriesId <= 0 || seasonNumber < 0 || episodeNumber < 0) {
            throw TmdbCatalogException.InvalidRequest
        }
        ensureConfigured()
        return cached("tv:episode:$seriesId:$seasonNumber:$episodeNumber", EPISODE_TTL) {
            val json = request(
                "tv/$seriesId/season/$seasonNumber/episode/$episodeNumber",
                linkedMapOf(
                    "language" to LANGUAGE,
                    "append_to_response" to "credits,external_ids",
                ),
            )
            parse { parseEpisode(json, seriesId, seasonNumber, episodeNumber) }
        }
    }

    private suspend fun page(
        path: String,
        parameters: Map<String, String>,
        requestedPage: Int,
        cacheKey: String,
        ttlMillis: Long,
    ): TmdbSeriesPage {
        ensureConfigured()
        validPage(requestedPage)
        return cached(cacheKey, ttlMillis) {
            val json = request(path, parameters)
            parse { parseSeriesPage(json, requestedPage) }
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

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> cached(key: String, ttlMillis: Long, load: suspend () -> T): T {
        cachedValue(key)?.let { return it as T }

        val flight: Deferred<Any> = synchronized(flightLock) {
            val existing = flights[key]
            if (existing != null) {
                existing
            } else {
                val created = flightScope.async(start = CoroutineStart.LAZY) {
                    val value = load() as Any
                    synchronized(cacheLock) {
                        cache[key] = CacheEntry(value, nowMillis() + ttlMillis)
                    }
                    value
                }
                flights[key] = created
                created.invokeOnCompletion {
                    synchronized(flightLock) {
                        if (flights[key] === created) flights.remove(key)
                    }
                }
                created.start()
                created
            }
        }
        return flight.await() as T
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
        if (page !in 1..TmdbSeriesPage.MAX_PAGE) throw TmdbCatalogException.InvalidRequest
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

    private fun parseSeriesPage(json: JSONObject, requestedPage: Int): TmdbSeriesPage {
        val results = json.optJSONArray("results") ?: throw TmdbCatalogException.InvalidResponse
        if (results.length() > MAX_RESULTS) throw TmdbCatalogException.InvalidResponse
        val items = (0 until results.length()).mapNotNull { index ->
            results.optJSONObject(index)?.let(::catalogSeries)
        }.distinctBy { it.id }
        val totalPages = json.optInt("total_pages", 1).coerceIn(1, TmdbSeriesPage.MAX_PAGE)
        val totalResults = json.optInt("total_results", items.size).coerceAtLeast(0)
        val page = json.optInt("page", requestedPage).takeIf { it in 1..TmdbSeriesPage.MAX_PAGE }
            ?: requestedPage
        return TmdbSeriesPage(page, totalPages, totalResults, items)
    }

    private fun catalogSeries(json: JSONObject): TmdbCatalogSeries? {
        if (json.optBoolean("adult", false)) return null
        val id = positiveInt(json, "id") ?: return null
        val name = text(json, "name", MAX_TITLE) ?: return null
        val votes = nonNegativeInt(json, "vote_count") ?: 0
        val rating = (json.opt("vote_average") as? Number)?.toDouble()
            ?.takeIf { votes > 0 && it.isFinite() && it in 0.0..10.0 }
        return TmdbCatalogSeries(
            id = id,
            name = name,
            originalName = text(json, "original_name", MAX_TITLE) ?: name,
            firstAirYear = TmdbMatch.year(text(json, "first_air_date", 32)),
            overview = text(json, "overview", MAX_OVERVIEW),
            posterUrl = TmdbMatch.image(text(json, "poster_path", 200), 500),
            backdropUrl = TmdbMatch.image(text(json, "backdrop_path", 200), 780),
            rating = rating,
            voteCount = votes,
            genreIds = genreIdsFromSearch(json.optJSONArray("genre_ids")),
        )
    }

    private fun parseSeries(json: JSONObject, requestedId: Int): TmdbSeries {
        if (json.optBoolean("adult", false)) throw TmdbCatalogException.InvalidResponse
        val id = positiveInt(json, "id") ?: throw TmdbCatalogException.InvalidResponse
        if (id != requestedId) throw TmdbCatalogException.InvalidResponse
        val name = text(json, "name", MAX_TITLE) ?: throw TmdbCatalogException.InvalidResponse
        val votes = nonNegativeInt(json, "vote_count") ?: 0
        val rating = (json.opt("vote_average") as? Number)?.toDouble()
            ?.takeIf { votes > 0 && it.isFinite() && it in 0.0..10.0 }
        val credits = json.optJSONObject("credits") ?: json.optJSONObject("aggregate_credits")
        return TmdbSeries(
            id = id,
            name = name,
            originalName = text(json, "original_name", MAX_TITLE) ?: name,
            firstAirDate = text(json, "first_air_date", MAX_DATE),
            lastAirDate = text(json, "last_air_date", MAX_DATE),
            status = text(json, "status", MAX_STATUS),
            numberOfSeasons = nonNegativeInt(json, "number_of_seasons"),
            numberOfEpisodes = nonNegativeInt(json, "number_of_episodes"),
            overview = text(json, "overview", MAX_OVERVIEW),
            rating = rating,
            voteCount = votes,
            genres = names(json.optJSONArray("genres"), MAX_GENRES),
            genreIds = genreIds(json.optJSONArray("genres")),
            cast = names(credits?.optJSONArray("cast"), MAX_CAST),
            creators = names(json.optJSONArray("created_by"), MAX_CREATORS),
            posterUrl = TmdbMatch.image(text(json, "poster_path", 200), 500),
            backdropUrl = TmdbMatch.image(text(json, "backdrop_path", 200), 780),
            externalIds = externalIds(json.optJSONObject("external_ids")),
            seasons = seasonSummaries(json.optJSONArray("seasons")),
        )
    }

    private fun seasonSummaries(array: JSONArray?): List<TmdbSeasonSummary> {
        if (array == null) return emptyList()
        if (array.length() > MAX_SEASONS) throw TmdbCatalogException.InvalidResponse
        return (0 until array.length()).asSequence().mapNotNull { index ->
            val json = array.optJSONObject(index) ?: return@mapNotNull null
            val number = nonNegativeInt(json, "season_number") ?: return@mapNotNull null
            TmdbSeasonSummary(
                seasonNumber = number,
                name = text(json, "name", MAX_TITLE),
                overview = text(json, "overview", MAX_OVERVIEW),
                airDate = text(json, "air_date", MAX_DATE),
                posterUrl = TmdbMatch.image(text(json, "poster_path", 200), 500),
                episodeCount = nonNegativeInt(json, "episode_count"),
            )
        }.distinctBy { it.seasonNumber }.toList()
    }

    private fun parseSeason(json: JSONObject, seriesId: Int, requestedSeason: Int): TmdbSeason {
        val responseSeason = nonNegativeInt(json, "season_number")
            ?: throw TmdbCatalogException.InvalidResponse
        if (responseSeason != requestedSeason) throw TmdbCatalogException.InvalidResponse
        val credits = json.optJSONObject("credits")
        val rawEpisodes = json.optJSONArray("episodes")
        val episodes = mutableListOf<TmdbEpisode>()
        if (rawEpisodes != null) {
            for (index in 0 until rawEpisodes.length()) {
                val episodeJson = rawEpisodes.optJSONObject(index) ?: continue
                val episode = runCatching { parseEpisode(episodeJson, seriesId, requestedSeason, null) }
                    .getOrNull() ?: continue
                episodes += episode
            }
            if (rawEpisodes.length() > 0 && episodes.isEmpty()) {
                throw TmdbCatalogException.InvalidResponse
            }
        }
        return TmdbSeason(
            seriesId = seriesId,
            seasonNumber = requestedSeason,
            name = text(json, "name", MAX_TITLE),
            overview = text(json, "overview", MAX_OVERVIEW),
            airDate = text(json, "air_date", MAX_DATE),
            posterUrl = TmdbMatch.image(text(json, "poster_path", 200), 500),
            cast = names(credits?.optJSONArray("cast"), MAX_CAST),
            episodes = episodes.distinctBy { it.episodeNumber }.sortedBy { it.episodeNumber },
        )
    }

    private fun parseEpisode(
        json: JSONObject,
        seriesId: Int,
        parentSeason: Int,
        expectedEpisode: Int?,
    ): TmdbEpisode {
        val responseSeason = nonNegativeInt(json, "season_number")
        if (responseSeason != null && responseSeason != parentSeason) {
            throw TmdbCatalogException.InvalidResponse
        }
        val episodeNumber = nonNegativeInt(json, "episode_number")
            ?: throw TmdbCatalogException.InvalidResponse
        if (expectedEpisode != null && episodeNumber != expectedEpisode) {
            throw TmdbCatalogException.InvalidResponse
        }
        val showId = positiveInt(json, "show_id")
        if (showId != null && showId != seriesId) throw TmdbCatalogException.InvalidResponse
        val votes = nonNegativeInt(json, "vote_count") ?: 0
        val rating = (json.opt("vote_average") as? Number)?.toDouble()
            ?.takeIf { votes > 0 && it.isFinite() && it in 0.0..10.0 }
        val credits = json.optJSONObject("credits")
        return TmdbEpisode(
            seriesId = seriesId,
            seasonNumber = parentSeason,
            episodeNumber = episodeNumber,
            name = text(json, "name", MAX_TITLE),
            overview = text(json, "overview", MAX_OVERVIEW),
            airDate = text(json, "air_date", MAX_DATE),
            runtimeMinutes = validRuntimeMinutes(json),
            stillUrl = TmdbMatch.image(text(json, "still_path", 200), 500),
            rating = rating,
            voteCount = votes,
            guestStars = names(
                json.optJSONArray("guest_stars") ?: credits?.optJSONArray("guest_stars"),
                MAX_CAST,
            ),
            directors = names(credits?.optJSONArray("crew"), MAX_CREW, "Director"),
            writers = names(credits?.optJSONArray("crew"), MAX_CREW, "Writer"),
            externalIds = externalIds(json.optJSONObject("external_ids")),
        )
    }

    private fun externalIds(json: JSONObject?): TmdbExternalIds {
        if (json == null) return TmdbExternalIds()
        val imdb = text(json, "imdb_id", 12)?.takeIf { Regex("tt[0-9]{7,10}").matches(it) }
        return TmdbExternalIds(imdbId = imdb, tvdbId = positiveInt(json, "tvdb_id"))
    }

    /** TMDb runtime is optional; missing, zero, fractional and implausible values are hidden. */
    private fun validRuntimeMinutes(json: JSONObject): Int? {
        val value = (json.opt("runtime") as? Number)?.toDouble() ?: return null
        if (!value.isFinite() || value < 1.0 || value > MAX_RUNTIME_MINUTES || value != value.toInt().toDouble()) {
            return null
        }
        return value.toInt()
    }

    private fun negativeInt(json: JSONObject, field: String): Int? = (json.opt(field) as? Number)?.let {
        val value = it.toDouble()
        if (value.isFinite() && value >= 0.0 && value <= Int.MAX_VALUE.toDouble() &&
            value == it.toLong().toDouble()) it.toInt() else null
    }

    private fun nonNegativeInt(json: JSONObject, field: String): Int? = negativeInt(json, field)

    private fun positiveInt(json: JSONObject, field: String): Int? = negativeInt(json, field)?.takeIf { it > 0 }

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
                ?.let { text(it, "name", MAX_NAME) }
        }.distinct().take(max).toList()

    private fun genreIds(array: JSONArray?): List<Int> = (0 until (array?.length() ?: 0)).asSequence()
        .mapNotNull { array?.optJSONObject(it)?.opt("id") as? Number }
        .map { it.toInt() }.filter { it > 0 }.distinct().take(MAX_GENRES).toList()

    private fun genreIdsFromSearch(array: JSONArray?): List<Int> = (0 until (array?.length() ?: 0)).asSequence()
        .mapNotNull { array?.opt(it) as? Number }
        .map { it.toInt() }.filter { it > 0 }.distinct().take(MAX_GENRES).toList()

    private companion object {
        const val LANGUAGE = "tr-TR"
        const val MAX_QUERY = 240
        const val MAX_TITLE = 240
        const val MAX_NAME = 100
        const val MAX_OVERVIEW = 6000
        const val MAX_DATE = 32
        const val MAX_STATUS = 80
        const val MAX_RESULTS = 20
        const val MAX_GENRES = 12
        const val MAX_CAST = 10
        const val MAX_CREATORS = 3
        const val MAX_CREW = 3
        const val MAX_SEASONS = 200
        const val MAX_CACHE_ENTRIES = 64
        const val MAX_RUNTIME_MINUTES = 1_440
        const val TRENDING_TTL = 5 * 60_000L
        const val POPULAR_TTL = 5 * 60_000L
        const val DISCOVER_TTL = 10 * 60_000L
        const val SEARCH_TTL = 3 * 60_000L
        const val DETAIL_TTL = 15 * 60_000L
        const val SEASON_TTL = 30 * 60_000L
        const val EPISODE_TTL = 30 * 60_000L
    }
}
