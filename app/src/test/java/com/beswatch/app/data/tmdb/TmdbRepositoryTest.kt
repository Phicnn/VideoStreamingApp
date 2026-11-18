package com.beswatch.app.data.tmdb

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TmdbRepositoryTest {
    private fun fixture(name: String) = javaClass.getResourceAsStream("/tmdb/$name.json")!!.bufferedReader().use { it.readText() }
    private fun repository(search: String = fixture("search"), movie: String = fixture("movie"),
        token: String = "fixture-token", key: String = "fixture-key"): Pair<TmdbRepository, MutableList<TmdbConnection>> {
        val requests = mutableListOf<TmdbConnection>()
        return TmdbRepository(TmdbClient(token, key, { url ->
            TmdbConnection(url, if (url.path.endsWith("/search/movie")) search else movie).also { requests += it }
        })) to requests
    }

    @Test fun exactNormalizedTitleYearUsesBearerAndRealTurkishMovieFields() = runBlocking {
        val (repository, requests) = repository()
        val movie = repository.movie(" THE—FILM ", "1931-01-01")!!
        assertEquals(42, movie.id); assertEquals("Bir Film", movie.title)
        assertEquals("Türkçe açıklama.", movie.overview)
        assertEquals(7.3, movie.rating!!, 0.0); assertEquals(123, movie.voteCount)
        assertEquals(listOf("Dram"), movie.genres)
        assertEquals(listOf("First Actor", "Second Actor"), movie.cast)
        assertEquals(listOf("Real Director"), movie.directors)
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", movie.posterUrl)
        assertEquals(2, requests.size)
        assertTrue(requests[0].url.query.contains("include_adult=false"))
        assertTrue(requests[0].url.query.contains("year=1931"))
        assertTrue(requests.all { it.url.query.contains("language=tr-TR") && !it.url.query.contains("api_key") })
        assertTrue(requests[1].url.query.contains("append_to_response=credits"))
        assertTrue(requests.all { it.headers["Authorization"] == "Bearer fixture-token" && !it.instanceFollowRedirects && it.disconnected })
    }

    @Test fun emptyCredentialsMissingYearAndInvalidTitleDoNotOpenConnections() = runBlocking {
        val (disabled, requests) = repository(token = "", key = "")
        assertNull(disabled.movie("The Film", "1931")); assertTrue(requests.isEmpty())
        val (enabled, configuredRequests) = repository()
        for (date in listOf(null, "", "unknown", "1931 extra")) assertNull(enabled.movie("The Film", date))
        assertNull(enabled.movie("", "1931"))
        assertTrue(configuredRequests.isEmpty())
    }

    @Test fun apiKeyAlternativeIsEncodedWithoutAuthorizationHeader() = runBlocking {
        val (repository, requests) = repository(token = "", key = "fixture key&value")
        assertNotNull(repository.movie("The Film", "1931"))
        assertTrue(requests.all { it.url.query.contains("api_key=fixture+key%26value") && "Authorization" !in it.headers })
    }

    @Test fun ambiguousWrongYearAdultAndPaginatedResultsFailClosed() = runBlocking {
        val base = JSONObject(fixture("search"))
        val variants = listOf(
            JSONObject(base.toString()).apply { getJSONArray("results").put(JSONObject(getJSONArray("results").getJSONObject(0).toString()).put("id", 43)); put("total_results", 2) },
            JSONObject(base.toString()).apply { getJSONArray("results").getJSONObject(0).put("release_date", "1932-01-01") },
            JSONObject(base.toString()).apply { getJSONArray("results").getJSONObject(0).put("adult", true) },
            JSONObject(base.toString()).put("total_pages", 2),
            JSONObject(base.toString()).apply { getJSONArray("results").getJSONObject(0).put("original_title", "A different title") },
            JSONObject(base.toString()).apply { getJSONArray("results").getJSONObject(0).put("id", 42.5) }
        )
        for (search in variants) {
            val (repository, requests) = repository(search.toString())
            assertNull(repository.movie("The Film", "1931"))
            assertEquals(1, requests.size)
        }
    }

    @Test fun detailsMustReconfirmIdTitleYearAndNoRatingWithoutVotesOrUnsafeImages() = runBlocking {
        for (changed in listOf(
            JSONObject(fixture("movie")).put("id", 99),
            JSONObject(fixture("movie")).put("original_title", "Another Film"),
            JSONObject(fixture("movie")).put("release_date", "1940-01-01")
        )) assertNull(repository(movie = changed.toString()).first.movie("The Film", "1931"))
        val data = JSONObject(fixture("movie")).put("vote_count", 0).put("poster_path", "https://evil.test/image.jpg")
            .put("backdrop_path", "/../private.jpg").put("overview", "")
        data.remove("credits")
        val movie = repository(movie = data.toString()).first.movie("The Film", "1931")!!
        assertNull(movie.rating); assertNull(movie.overview); assertNull(movie.posterUrl); assertNull(movie.backdropUrl)
        assertTrue(movie.cast.isEmpty() && movie.directors.isEmpty())
    }
}

internal open class TmdbConnection(url: URL, private val body: String = "{}", private val status: Int = 200) : HttpURLConnection(url) {
    val headers = mutableMapOf<String, String>()
    @Volatile var disconnected = false
    override fun setRequestProperty(key: String, value: String) { headers[key] = value }
    override fun getResponseCode() = status
    override fun getContentLengthLong() = body.toByteArray().size.toLong()
    override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
    override fun connect() {}
    override fun disconnect() { disconnected = true }
    override fun usingProxy() = false
}
