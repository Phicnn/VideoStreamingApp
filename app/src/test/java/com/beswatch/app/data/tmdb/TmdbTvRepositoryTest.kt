package com.beswatch.app.data.tmdb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TmdbTvRepositoryTest {
    private class TvConnection(
        url: URL,
        private val body: String,
        private val status: Int = 200,
        private val retryAfter: String? = null,
        private val timeout: Boolean = false,
    ) : HttpURLConnection(url) {
        override fun setRequestProperty(key: String?, value: String?) = Unit
        override fun getResponseCode() = status
        override fun getContentLengthLong() = body.toByteArray().size.toLong()
        override fun getInputStream(): InputStream {
            if (timeout) throw SocketTimeoutException("fixture timeout")
            return ByteArrayInputStream(body.toByteArray())
        }
        override fun getHeaderField(name: String?): String? =
            if (name == "Retry-After") retryAfter else null
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
    }

    private fun pageJson(
        id: Int = 42,
        name: String = "Dizi",
        page: Int = 1,
        totalPages: Int = 2,
        poster: String = "/poster.jpg",
        adult: Boolean = false,
    ) = """{"page":$page,"total_pages":$totalPages,"total_results":40,"results":[
        {"id":$id,"name":"$name","original_name":"Original $name","first_air_date":"2024-05-01",
         "overview":"Dizi aÃ§Ä±klamasÄ±","poster_path":"$poster","backdrop_path":"/backdrop.jpg",
         "vote_average":7.4,"vote_count":12,"genre_ids":[18,10765],"adult":$adult}
    ]}"""

    private fun seriesJson(
        id: Int = 42,
        firstAir: String = "2024-05-01",
        seasonCount: Int = 2,
        episodeCount: Int = 12,
    ) = """{"id":$id,"name":"Dizi","original_name":"Original Dizi",
        "first_air_date":"$firstAir","last_air_date":"2024-06-01","status":"Returning Series",
        "number_of_seasons":$seasonCount,"number_of_episodes":$episodeCount,
        "overview":"Dizi aÃ§Ä±klamasÄ±","poster_path":"/poster.jpg","backdrop_path":"/backdrop.jpg",
        "vote_average":7.4,"vote_count":12,"adult":false,
        "genres":[{"id":18,"name":"Dram"},{"id":10765,"name":"Bilim Kurgu"}],
        "aggregate_credits":{"cast":[{"name":"Oyuncu Bir"},{"name":"Oyuncu Ä°ki"}]},
        "credits":{"cast":[{"name":"Oyuncu Bir"}]},
        "created_by":[{"name":"YaratÄ±cÄ±"}],
        "external_ids":{"imdb_id":"tt1234567","tvdb_id":123},
        "seasons":[
          {"season_number":0,"name":"Specials","overview":"Ã–zel","air_date":"2024-04-01","poster_path":"/s0.jpg","episode_count":2},
          {"season_number":1,"name":"Sezon 1","overview":"Bir","air_date":"2024-05-01","poster_path":"/s1.jpg","episode_count":10}
        ]}"""

    private fun episodeJson(
        number: Int = 1,
        season: Int = 0,
        showId: Int = 42,
        episodeNumberOverride: String? = null,
        seasonOverride: String? = null,
        name: String? = "Special",
    ): String {
        val numberField = episodeNumberOverride ?: number.toString()
        val seasonField = seasonOverride ?: season.toString()
        return """{"id":$number,"show_id":$showId,"season_number":$seasonField,
            "episode_number":$numberField,"name":${name?.let { JSONObject.quote(it) } ?: "null"},
            "overview":"BÃ¶lÃ¼m aÃ§Ä±klamasÄ±","air_date":"2024-05-02","runtime":42,
            "still_path":"/still.jpg","vote_average":8.1,"vote_count":5,
            "guest_stars":[{"name":"Konuk"}],
            "credits":{"guest_stars":[{"name":"Konuk"}],
              "crew":[{"job":"Director","name":"YÃ¶netmen"},{"job":"Writer","name":"Yazar"}]},
            "external_ids":{"imdb_id":"tt7654321","tvdb_id":456}}"""
    }

    private fun seasonJson(
        season: Int = 0,
        episodes: String = "[${episodeJson(1)},${episodeJson(2)}]",
        name: String = "Specials",
    ) = """{"id":900,"season_number":$season,"name":"$name","overview":"Sezon",
        "air_date":"2024-04-01","poster_path":"/season.jpg",
        "credits":{"cast":[{"name":"Sezon Oyuncusu"}]},
        "episodes":$episodes}"""

    private fun repository(
        now: () -> Long = { 0L },
        open: (URL) -> HttpURLConnection,
    ) = TmdbTvRepository(TmdbClient("fixture-token", "", open), now)

    private fun bodyFor(url: URL): String = when {
        url.path.endsWith("/tv/popular") -> pageJson()
        url.path.endsWith("/trending/tv/week") -> pageJson()
        url.path.endsWith("/discover/tv") -> pageJson()
        url.path.endsWith("/search/tv") -> pageJson()
        url.path.endsWith("/tv/42") -> seriesJson()
        url.path.endsWith("/tv/42/season/0") -> seasonJson()
        url.path.endsWith("/episode/1") -> episodeJson()
        else -> "{}"
    }

    @Test fun allSevenTvEndpointsUseExpectedSafeParameters() = runBlocking {
        val urls = mutableListOf<URL>()
        val repo = repository {
            urls += it
            TvConnection(it, bodyFor(it))
        }

        assertEquals(42, repo.popular().items.single().id)
        assertEquals(42, repo.trending().items.single().id)
        assertEquals(42, repo.discover(genreId = 10765).items.single().id)
        assertEquals(42, repo.search("  Dizi  ").items.single().id)
        val detail = repo.series(42)
        val season = repo.season(42, 0)
        val episode = repo.episode(42, 0, 1)

        assertEquals("2024", repo.popular().items.single().firstAirYear)
        assertEquals("Dizi", detail.name)
        assertEquals("2024-05-01", detail.firstAirDate)
        assertEquals(listOf(0, 1), detail.seasons.map { it.seasonNumber })
        assertEquals("tt1234567", detail.externalIds.imdbId)
        assertEquals(0, season.seasonNumber)
        assertEquals(listOf(1, 2), season.episodes.map { it.episodeNumber })
        assertEquals(1, season.episodes.first().episodeNumber)
        assertEquals(0, episode.seasonNumber)
        assertEquals(1, episode.episodeNumber)
        assertEquals("tt7654321", episode.externalIds.imdbId)

        assertEquals(7, urls.size) // four lists + detail + season + episode; later list read is cached
        assertTrue(urls[0].path.endsWith("/tv/popular"))
        assertTrue(urls[0].query.contains("language=tr-TR"))
        assertTrue(urls[0].query.contains("page=1"))
        assertTrue(urls[1].path.endsWith("/trending/tv/week"))
        assertTrue(urls[2].path.endsWith("/discover/tv"))
        assertTrue(urls[2].query.contains("with_genres=10765"))
        assertTrue(urls[2].query.contains("sort_by=popularity.desc"))
        assertTrue(urls[3].path.endsWith("/search/tv"))
        assertTrue(urls[3].query.contains("query=Dizi"))
        assertTrue(urls[4].query.contains("credits"))
        assertFalse(urls[4].query.contains("aggregate_credits"))
        assertFalse(urls[4].query.contains("images"))
        assertTrue(urls[5].query.contains("credits"))
        assertFalse(urls[5].query.contains("images"))
        assertTrue(urls[6].query.contains("external_ids"))
    }

    @Test fun missingOptionalSeriesAndEpisodeFieldsRemainNullSafe() = runBlocking {
        val series = repository {
            TvConnection(
                it,
                """{"id":42,"name":"Minimal","first_air_date":"2024-01-01"}""",
            )
        }.series(42)
        assertNull(series.overview)
        assertNull(series.posterUrl)
        assertNull(series.rating)
        assertNull(series.numberOfSeasons)
        assertTrue(series.cast.isEmpty())
        assertTrue(series.seasons.isEmpty())
        assertNull(series.externalIds.imdbId)
        assertNull(series.externalIds.tvdbId)

        val episode = repository {
            TvConnection(
                it,
                """{"season_number":0,"episode_number":1,"name":null}""",
            )
        }.episode(42, 0, 1)
        assertNull(episode.overview)
        assertNull(episode.airDate)
        assertNull(episode.runtimeMinutes)
        assertNull(episode.stillUrl)
        assertNull(episode.rating)
        assertTrue(episode.guestStars.isEmpty())
        assertTrue(episode.externalIds.imdbId == null)
    }

    @Test fun largeSeasonAndEpisodeNumbersUseTheirRealTvdbValues() = runBlocking {
        val repo = repository {
            val body = if (it.path.contains("/episode/")) {
                episodeJson(number = 100, season = 123)
            } else {
                seasonJson(season = 123, episodes = "[${episodeJson(number = 100, season = 123)}]")
            }
            TvConnection(it, body)
        }
        val season = repo.season(42, 123)
        val episode = repo.episode(42, 123, 100)
        assertEquals(123, season.seasonNumber)
        assertEquals(100, season.episodes.single().episodeNumber)
        assertEquals(123, episode.seasonNumber)
        assertEquals(100, episode.episodeNumber)
    }

    @Test fun seasonZeroAndNullableEpisodeFieldsRemainSafe() = runBlocking {
        val repo = repository {
            TvConnection(
                it,
                seasonJson(
                    episodes = """[${episodeJson(1, name = null)},${episodeJson(2, name = null)}]""",
                ),
            )
        }
        val season = repo.season(42, 0)
        assertEquals(0, season.seasonNumber)
        assertEquals(2, season.episodes.size)
        assertNull(season.episodes.first().name)
        assertEquals("2024-05-02", season.episodes.first().airDate)
        assertEquals(42, season.episodes.first().runtimeMinutes)
        assertEquals("https://image.tmdb.org/t/p/w500/still.jpg", season.episodes.first().stillUrl)
        assertEquals(listOf("YÃ¶netmen"), season.episodes.first().directors)
        assertEquals(listOf("Yazar"), season.episodes.first().writers)
        assertEquals(listOf("Konuk"), season.episodes.first().guestStars)
    }

    @Test fun brokenEpisodeIsSkippedWithoutHidingValidSiblings() = runBlocking {
        val incomplete = """{"season_number":0,"name":"Bozuk"}"""
        val wrongSeason = """{"season_number":1,"episode_number":3,"name":"YanlÄ±ÅŸ sezon"}"""
        val duplicate = episodeJson(1)
        val validTwo = episodeJson(2)
        val repo = repository {
            TvConnection(
                it,
                seasonJson(episodes = "[$incomplete,$wrongSeason,$duplicate,$validTwo]"),
            )
        }
        val season = repo.season(42, 0)
        assertEquals(listOf(1, 2), season.episodes.map { it.episodeNumber })
    }

    @Test fun allInvalidEpisodesDoNotProduceAnEmptySuccess() = runBlocking {
        val repo = repository {
            TvConnection(it, seasonJson(episodes = """[{"season_number":0},{"season_number":1}]"""))
        }
        val failure = runCatching { repo.season(42, 0) }.exceptionOrNull()
        assertTrue(failure is TmdbCatalogException.InvalidResponse)
    }

    @Test fun mismatchedIdsAndSeasonOrEpisodeNumbersAreRejected() = runBlocking {
        val wrongSeries = repository { TvConnection(it, seriesJson(id = 99)) }
        assertTrue(runCatching { wrongSeries.series(42) }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)

        val wrongSeason = repository { TvConnection(it, seasonJson(season = 1)) }
        assertTrue(runCatching { wrongSeason.season(42, 0) }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)

        val wrongEpisode = repository { TvConnection(it, episodeJson(number = 2)) }
        assertTrue(runCatching { wrongEpisode.episode(42, 0, 1) }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)

        val wrongShow = repository { TvConnection(it, episodeJson(showId = 7)) }
        assertTrue(runCatching { wrongShow.episode(42, 0, 1) }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)

        val wrongEpisodeSeason = repository { TvConnection(it, episodeJson(season = 1)) }
        assertTrue(runCatching { wrongEpisodeSeason.episode(42, 0, 1) }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)
    }

    @Test fun paginationBoundsDuplicatesAndUnsafeFieldsAreBounded() = runBlocking {
        val duplicates = """{"page":1,"total_pages":600,"total_results":1,"results":[
            {"id":42,"name":"A","first_air_date":"2024-01-01","adult":false},
            {"id":42,"name":"B","first_air_date":"2024-01-01","adult":false},
            {"id":43,"name":"Adult","adult":true}
        ]}"""
        val repo = repository { TvConnection(it, duplicates) }
        val page = repo.popular()
        assertEquals(1, page.items.size)
        assertEquals(500, page.totalPages)
        assertTrue(page.hasMore)

        val last = repository { TvConnection(it, pageJson(page = 500, totalPages = 600)) }
        assertFalse(last.popular(500).hasMore)
        assertTrue(runCatching { last.popular(501) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { last.popular(0) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { last.discover(genreId = 0) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { last.search("") }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { last.search("a\u0001b") }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
    }

    @Test fun popularCacheExpiresAtFiveMinutesAndSameKeyUsesOneRequest() = runBlocking {
        var now = 0L
        val opens = AtomicInteger()
        val repo = repository(now = { now }) {
            opens.incrementAndGet()
            TvConnection(it, pageJson())
        }
        repo.popular()
        repo.popular()
        assertEquals(1, opens.get())
        now = 5 * 60_000L + 1
        repo.popular()
        assertEquals(2, opens.get())
    }

    @Test fun seasonAndEpisodeCacheUseThirtyMinuteTtl() = runBlocking {
        var now = 0L
        val opens = AtomicInteger()
        val repo = repository(now = { now }) {
            opens.incrementAndGet()
            when {
                it.path.contains("/episode/") -> TvConnection(it, episodeJson())
                it.path.contains("/season/") -> TvConnection(it, seasonJson())
                else -> TvConnection(it, pageJson())
            }
        }
        repo.season(42, 0)
        repo.season(42, 0)
        assertEquals(1, opens.get())
        repo.episode(42, 0, 1)
        repo.episode(42, 0, 1)
        assertEquals(2, opens.get())
        now = 30 * 60_000L + 1
        repo.season(42, 0)
        repo.episode(42, 0, 1)
        assertEquals(4, opens.get())
    }

    @Test fun cancellationOfOneWaiterDoesNotCancelTheSharedRequest() = runBlocking {
        val opened = CountDownLatch(1)
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val repo = repository {
            calls.incrementAndGet()
            object : HttpURLConnection(it) {
                override fun setRequestProperty(key: String?, value: String?) = Unit
                override fun getResponseCode() = 200
                override fun getContentLengthLong() = pageJson().toByteArray().size.toLong()
                override fun getInputStream(): InputStream {
                    opened.countDown()
                    release.await(3, TimeUnit.SECONDS)
                    return ByteArrayInputStream(pageJson().toByteArray())
                }
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
            }
        }
        val first = async(Dispatchers.Default) { repo.popular() }
        assertTrue(opened.await(2, TimeUnit.SECONDS))
        val cancelledWaiter = async(Dispatchers.Default) { repo.popular() }
        delay(100)
        cancelledWaiter.cancel()
        assertEquals(1, calls.get())
        release.countDown()
        assertEquals(42, first.await().items.single().id)
        assertEquals(1, calls.get())
    }

    @Test fun sanitizedErrorsAndTimeoutAreMapped() = runBlocking {
        for ((status, type) in listOf(
            401 to TmdbCatalogException.Authentication::class,
            403 to TmdbCatalogException.Authentication::class,
            404 to TmdbCatalogException.NotFound::class,
        )) {
            val repo = repository { TvConnection(it, "{}", status = status) }
            assertTrue("$status", type.isInstance(runCatching { repo.popular() }.exceptionOrNull()))
        }
        val limited = repository { TvConnection(it, "{}", status = 429, retryAfter = "7") }
        val rate = runCatching { limited.popular() }.exceptionOrNull()
        assertTrue(rate is TmdbCatalogException.RateLimited)
        assertEquals(7L, (rate as TmdbCatalogException.RateLimited).retryAfterSeconds)

        val server = repository { TvConnection(it, "{}", status = 503) }
        assertTrue(runCatching { server.popular() }.exceptionOrNull() is TmdbCatalogException.Http)

        val timeout = repository { TvConnection(it, pageJson(), timeout = true) }
        assertTrue(runCatching { timeout.popular() }.exceptionOrNull() is TmdbCatalogException.Timeout)

        val malformed = repository { TvConnection(it, "not json") }
        assertTrue(runCatching { malformed.popular() }.exceptionOrNull() is TmdbCatalogException.InvalidResponse)
    }

    @Test fun unconfiguredAndInvalidTvRequestsDoNotOpenConnections() = runBlocking {
        val opens = AtomicInteger()
        val unconfigured = TmdbTvRepository(
            TmdbClient("", "", {
                opens.incrementAndGet()
                TvConnection(it, pageJson())
            })
        )
        assertTrue(runCatching { unconfigured.popular() }.exceptionOrNull() is TmdbCatalogException.NotConfigured)
        assertTrue(runCatching { unconfigured.series(42) }.exceptionOrNull() is TmdbCatalogException.NotConfigured)

        val repo = repository {
            opens.incrementAndGet()
            TvConnection(it, pageJson())
        }
        assertTrue(runCatching { repo.series(0) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { repo.season(42, -1) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertTrue(runCatching { repo.episode(42, 0, -1) }.exceptionOrNull() is TmdbCatalogException.InvalidRequest)
        assertEquals(0, opens.get())
    }

    @Test fun clientPathAllowlistRejectsUnsafeTvPathsButKeepsFilmPaths() = runBlocking {
        val opened = AtomicInteger()
        val client = TmdbClient("fixture-token", "", {
            opened.incrementAndGet()
            TvConnection(it, "{}")
        })
        client.get("tv/42/season/0/episode/1", emptyMap())
        client.get("movie/popular", emptyMap())
        assertEquals(2, opened.get())

        for (bad in listOf(
            "tv/0",
            "tv/42/season/-1",
            "tv/42/season/01",
            "tv/42/season/1/episode/01",
            "tv/42/season/1/episode/1/../../movie/1",
            "tv/popular/extra",
        )) {
            val failure = runCatching { client.get(bad, emptyMap()) }.exceptionOrNull()
            assertTrue("$bad must be rejected", failure is TmdbRequestFailure)
        }
        assertEquals(2, opened.get())
    }
}
