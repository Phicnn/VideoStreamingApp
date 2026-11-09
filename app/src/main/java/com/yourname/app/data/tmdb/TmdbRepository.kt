package com.yourname.app.data.tmdb

import com.yourname.app.BuildConfig
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/** Conservative movie-only enrichment. An uncertain match is absent, never a guessed association. */
class TmdbRepository internal constructor(private val client: TmdbClient) {
    constructor() : this(TmdbClient(BuildConfig.TMDB_READ_ACCESS_TOKEN, BuildConfig.TMDB_API_KEY))
    val configured: Boolean get() = client.configured

    suspend fun movie(sourceTitle: String, sourceDate: String?): TmdbMovie? {
        val year = TmdbMatch.year(sourceDate) ?: return null
        val title = TmdbMatch.title(sourceTitle)
        if (!client.configured || title.isBlank() || sourceTitle.length > 240) return null
        return try {
            val search = client.get("search/movie", mapOf("query" to sourceTitle, "year" to year,
                "language" to "tr-TR", "include_adult" to "false", "page" to "1"))
            val results = search.getJSONArray("results")
            // A later page could contain another exact match; don't silently choose the first page.
            if (search.optInt("total_pages", -1) != 1 || search.optInt("total_results", -1) != results.length() || results.length() > 20) return null
            fun matches(json: JSONObject) = !json.optBoolean("adult", false) && TmdbMatch.year(json.optString("release_date")) == year &&
                (TmdbMatch.title(json.optString("title")) == title || TmdbMatch.title(json.optString("original_title")) == title)
            val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }.filter(::matches)
            val match = candidates.singleOrNull() ?: return null
            val id = positiveInt(match, "id") ?: return null
            val details = client.get("movie/$id", mapOf("language" to "tr-TR", "append_to_response" to "credits"))
            if (positiveInt(details, "id") != id || !matches(details)) return null
            val votes = positiveInt(details, "vote_count") ?: 0
            val rating = (details.opt("vote_average") as? Number)?.toDouble()?.takeIf { votes > 0 && it.isFinite() && it in 0.0..10.0 }
            val credits = details.optJSONObject("credits")
            TmdbMovie(id, details.text("title", 240).orEmpty(), details.text("original_title", 240).orEmpty(), year,
                details.text("overview", 6000), rating, votes, names(details.optJSONArray("genres"), 12),
                names(credits?.optJSONArray("cast"), 5), names(credits?.optJSONArray("crew"), 3, "Director"),
                TmdbMatch.image(details.text("poster_path", 200)), TmdbMatch.image(details.text("backdrop_path", 200)),
                genreIds(details.optJSONArray("genres")))
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }

    /** Dated lookup reduced to the fields the card pipeline needs. */
    suspend fun lookup(sourceTitle: String, sourceDate: String?): TmdbLookup? =
        movie(sourceTitle, sourceDate)?.let { TmdbLookup(it.posterUrl, it.genreIds) }
    /** Poster-only convenience used by callers that do not need the genre ids. */
    suspend fun posterByTitle(sourceTitle: String): String? = lookupByTitle(sourceTitle)?.posterUrl

    /** Title-only fallback for rows that lost their year: only an unambiguous exact match qualifies. */
    suspend fun lookupByTitle(sourceTitle: String): TmdbLookup? {
        val title = TmdbMatch.title(sourceTitle)
        if (!client.configured || title.isBlank() || sourceTitle.length > 240) return null
        return try {
            val search = client.get("search/movie", mapOf("query" to sourceTitle,
                "language" to "tr-TR", "include_adult" to "false", "page" to "1"))
            val results = search.getJSONArray("results")
            if (search.optInt("total_pages", -1) != 1 || results.length() > 20) return null
            fun matches(json: JSONObject) = !json.optBoolean("adult", false) &&
                (TmdbMatch.title(json.optString("title")) == title || TmdbMatch.title(json.optString("original_title")) == title)
            val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }.filter(::matches)
            val match = candidates.singleOrNull() ?: return null
            TmdbLookup(TmdbMatch.image(match.optString("poster_path")),
                genreIdsFromSearch(match.optJSONArray("genre_ids")))
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }

    private fun genreIds(array: JSONArray?): List<Int> = (0 until (array?.length() ?: 0)).asSequence()
        .mapNotNull { array?.optJSONObject(it)?.opt("id") as? Number }
        .map { it.toInt() }.filter { it > 0 }.distinct().take(6).toList()

    private fun genreIdsFromSearch(array: JSONArray?): List<Int> = (0 until (array?.length() ?: 0)).asSequence()
        .mapNotNull { array?.opt(it) as? Number }
        .map { it.toInt() }.filter { it > 0 }.distinct().take(6).toList()

    private fun JSONObject.text(field: String, limit: Int): String? = (opt(field) as? String)?.trim()
        ?.takeIf { it.isNotEmpty() }?.take(limit)

    private fun names(array: JSONArray?, max: Int, job: String? = null): List<String> =
        (0 until (array?.length() ?: 0)).asSequence().mapNotNull { index ->
            array?.optJSONObject(index)?.takeIf { job == null || it.optString("job") == job }?.text("name", 100)
        }.distinct().take(max).toList()

    private fun positiveInt(json: JSONObject, field: String): Int? = (json.opt(field) as? Number)?.let {
        val value = it.toDouble()
        if (value.isFinite() && value in 1.0..Int.MAX_VALUE.toDouble() && value == it.toLong().toDouble()) it.toInt() else null
    }
}