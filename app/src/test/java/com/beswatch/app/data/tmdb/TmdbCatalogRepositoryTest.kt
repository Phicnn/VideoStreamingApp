package com.beswatch.app.data.tmdb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TmdbCatalogRepositoryTest {
    private class CatalogConnection(
        url: URL,
        private val body: String,
        private val status: Int = 200,
        private val retryAfter: String? = null,
    ) : HttpURLConnection(url) {
        override fun setRequestProperty(key: String?, value: String?) = Unit
        override fun getResponseCode() = status
        override fun getContentLengthLong() = body.toByteArray().size.toLong()
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
        override fun getHeaderField(name: String?): String? = if (name == "Retry-After") retryAfter else null
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
    }

    private fun pageJson(
        id: Int = 42,
        title: String = "Film",
        page: Int = 1,
        totalPages: Int = 2,
        poster: String = "/poster.jpg",
        adult: Boolean = false,
    ) = """
        {"page":$page,"total_pages":$totalPages,"total_results":40,"results":[
          {"id":$id,"title":"$title","original_title":"Original $title","release_date":"2024-05-01",
           "overview":"Türkçe açıklama","poster_path":"$poster","backdrop_path":"/backdrop.jpg",
           "vote_average":7.4,"vote_count":12,"genre_ids":[18,28],"adult":$adult}
        ]}
    """.trimIndent()

    private fun detailJson(
        id: Int = 42,
        adult: Boolean = false,
        runtimeField: String = "\"runtime\":135,",
        imdbField: String = "\"imdb_id\":\"tt1234567\",",
    ) = """
        {"id":$id,"title":"Film","original_title":"Original Film","release_date":"2024-05-01",
         "overview":"Türkçe açıklama","poster_path":"/poster.jpg","backdrop_path":"/backdrop.jpg",
         "vote_average":7.4,"vote_count":12,"adult":$adult,
         $runtimeField $imdbField
         "genres":[{"id":18,"name":"Dram"},{"id":28,"name":"Aksiyon"}],
         "credits":{"cast":[{"name":"Oyuncu"}],"crew":[{"job":"Director","name":"Yönetmen"}]}}
    """.trimIndent()

    private fun repository(
        now: () -> Long = { 0L },
        token: String = "fixture-token",
        key: String = "fixture-key",
        open: (URL) -> HttpURLConnection,
    ) = TmdbCatalogRepository(TmdbClient(token, key, open), now)

    @Test fun popularTrendingDiscoverSearchAndDetailUseBoundedCatalogueRequests() = runBlocking {
        val urls = mutableListOf<URL>()
        val repo = repository {
            urls += it
            CatalogConnection(it, if (it.path.endsWith("/movie/42")) detailJson() else pageJson())
        }

        val popular = repo.popular()
        assertEquals(42, popular.items.single().id)
        assertEquals("2024", popular.items.single().year)
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", popular.items.single().posterUrl)
        assertTrue(popular.hasMore)

        repo.trending()
        repo.discover(genreId = 18)
        repo.search("  Film  ")
        val detail = repo.movie(42)

        assertEquals("Film", detail.title)
        assertEquals("2024", detail.year)
        assertEquals(listOf("Dram", "Aksiyon"), detail.genres)
        assertEquals(listOf("Oyuncu"), detail.cast)
        assertEquals(listOf("Yönetmen"), detail.directors)
        assertEquals("https://image.tmdb.org/t/p/w780/backdrop.jpg", detail.backdropUrl)
        assertEquals(135, detail.runtimeMinutes)
        assertEquals("tt1234567", detail.imdbId)

        assertEquals(5, urls.size)
        assertTrue(urls[0].path.endsWith("/movie/popular"))
        assertTrue(urls[0].query.contains("region=TR"))
        assertTrue(urls[1].path.endsWith("/trending/movie/week"))
        assertTrue(urls[2].path.endsWith("/discover/movie"))
        assertTrue(urls[2].query.contains("with_genres=18"))
        assertTrue(urls[3].path.endsWith("/search/movie"))
        assertTrue(urls[3].query.contains("query=Film"))
        assertTrue(urls[4].path.endsWith("/movie/42"))
        assertTrue(urls[4].query.contains("append_to_response=credits"))
    }

    @Test fun detailRuntimeIsAcceptedOnlyForPositiveWholePlausibleMinutes() = runBlocking {
        fun runtimeOf(field: String): Int? = runBlocking {
            val repo = repository { CatalogConnection(it, detailJson(runtimeField = field)) }
            repo.movie(42).runtimeMinutes
        }
        assertEquals(135, runtimeOf("\"runtime\":135,"))
        assertNull(runtimeOf(""))
        assertNull(runtimeOf("\"runtime\":0,"))
        assertNull(runtimeOf("\"runtime\":-12,"))
        assertNull(runtimeOf("\"runtime\":90.5,"))
        assertNull(runtimeOf("\"runtime\":2000,"))
        assertNull(runtimeOf("\"runtime\":\"135\","))
    }

    @Test fun cacheReturnsFreshPagesAndExpiresAtItsTtl() = runBlocking {
        var now = 0L
        val opens = AtomicInteger()
        val repo = repository(now = { now }) {
            opens.incrementAndGet()
            CatalogConnection(it, pageJson())
        }
        repo.popular()
        repo.popular()
        assertEquals(1, opens.get())
        now = 5 * 60_000L + 1
        repo.popular()
        assertEquals(2, opens.get())
    }

    @Test fun sameKeySingleFlightOpensOnlyOneConnection() = runBlocking {
        val opened = CountDownLatch(1)
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val repo = repository {
            CatalogConnection(it, pageJson()).let { connection ->
                calls.incrementAndGet()
                object : HttpURLConnection(it) {
                    override fun setRequestProperty(key: String?, value: String?) = Unit
                    override fun getResponseCode() = 200
                    override fun getContentLengthLong() = connection.contentLengthLong
                    override fun getInputStream(): InputStream {
                        opened.countDown()
                        release.await(2, TimeUnit.SECONDS)
                        return connection.inputStream
                    }
                    override fun connect() = Unit
                    override fun disconnect() = Unit
                    override fun usingProxy() = false
                }
            }
        }
        val first = async(Dispatchers.Default) { repo.popular() }
        assertTrue(opened.await(2, TimeUnit.SECONDS))
        val second = async(Dispatchers.Default) { repo.popular() }
        delay(100)
        assertEquals(1, calls.get())
        release.countDown()
        assertEquals(42, first.await().items.single().id)
        assertEquals(42, second.await().items.single().id)
        assertEquals(1, calls.get())
    }

    @Test fun rateLimitAndHttpFailuresAreSanitizedAndNeverRetried() = runBlocking {
        val opens = AtomicInteger()
        val limited = repository {
            opens.incrementAndGet()
            CatalogConnection(it, "{}", status = 429, retryAfter = "2")
        }
        val rate = runCatching { limited.popular() }.exceptionOrNull()
        assertTrue(rate is TmdbCatalogException.RateLimited)
        assertEquals(2L, (rate as TmdbCatalogException.RateLimited).retryAfterSeconds)
        assertFalse(rate.message.orEmpty().contains("fixture"))
        assertNull(rate.cause)
        assertEquals(1, opens.get())

        for ((status, expected) in listOf(
            401 to TmdbCatalogException.Authentication::class,
            403 to TmdbCatalogException.Authentication::class,
            404 to TmdbCatalogException.NotFound::class,
        )) {
            val repo = repository { CatalogConnection(it, "{}", status = status) }
            val failure = runCatching { repo.popular() }.exceptionOrNull()
            assertTrue("$status -> $failure", expected.isInstance(failure))
        }
        val server = repository { CatalogConnection(it, "{}", status = 503) }
        assertTrue(runCatching { server.popular() }.exceptionOrNull() is TmdbCatalogException.Http)
    }

    @Test fun unconfiguredAndInvalidRequestsNeverOpenConnections() = runBlocking {
        val opens = AtomicInteger()
        val repo = repository(token = "", key = "") {
            opens.incrementAndGet()
            CatalogConnection(it, pageJson())
        }
        assertTrue(runCatching { repo.popular() }.exceptionOrNull() is TmdbCatalogException.NotConfigured)
        assertEquals(0, opens.get())
        assertTrue(runCatching { repo.search("x", 501) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { repo.discover(genreId = 0) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { repo.movie(0) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertEquals(0, opens.get())
    }

    @Test fun malformedAdultAndUnsafeResultsFailClosed() = runBlocking {
        val adultOnly = repository { CatalogConnection(it, pageJson(adult = true)) }
        assertTrue(adultOnly.popular().items.isEmpty())

        val unsafe = repository {
            CatalogConnection(it, pageJson(poster = "https://evil.test/poster.jpg"))
        }
        assertNull(unsafe.popular().items.single().posterUrl)

        val malformed = repository { CatalogConnection(it, """{"page":1,"results":["not an object"]}""") }
        assertTrue(runCatching { malformed.popular() }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)

        val badDetail = repository { CatalogConnection(it, detailJson(id = 99)) }
        assertTrue(runCatching { badDetail.movie(42) }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)
    }

    @Test fun pageBoundsAndEmptyPagesAreBounded() = runBlocking {
        val repo = repository { CatalogConnection(it, pageJson(page = 1, totalPages = 600)) }
        val page = repo.popular()
        assertEquals(500, page.totalPages)
        assertTrue(page.hasMore)

        val last = repository { CatalogConnection(it, pageJson(page = 500, totalPages = 600)) }
        assertFalse(last.popular(500).hasMore)
        assertTrue(runCatching { last.popular(501) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
    }
}
