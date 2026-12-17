package com.beswatch.app.data.stremio

import com.beswatch.app.ui.stremio.animeCatalogUri
import com.beswatch.app.ui.stremio.nextSkipAfterResults
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch

/** STREMIO-004 protocol checks; no streams, playback, Archive fixtures, or network mocking. */
@RunWith(RobolectricTestRunner::class)
class StremioAnimeCatalogTest {
    @Test fun optionalVideoThumbnailUsesActualFieldAndSameRawVideoWithoutLosingEpisodes() {
        val raw = JSONObject("""{"meta":{"id":"kitsu:87","type":"series","name":"Provider",
            "videos":[
              {"id":"kitsu:87:1","title":"First","thumbnail":"https://new-cdn.fixture.test/one?sig=a%2Bb"},
              {"id":"kitsu:87:2","title":"Second"},
              {"id":"kitsu:87:3","thumbnail":{"url":"https://cdn.fixture.test/wrong"}},
              {"id":"kitsu:87:4","thumbnail":"http://cdn.fixture.test/wrong"},
              {"id":" kitsu:87:5 ","thumbnail":"https://cdn.fixture.test/wrong"}
            ]}}""")
        val meta = StremioCatalogParser.meta(raw, "series", "kitsu:87")
        assertEquals(5, meta.videos.size)
        assertEquals("kitsu:87:1", meta.videos[0].id)
        assertEquals("https://new-cdn.fixture.test/one?sig=a%2Bb", meta.videos[0].thumbnail)
        assertTrue(meta.videos.drop(1).all { it.thumbnail == null })
        assertEquals("First", meta.videos[0].title)
        assertNull(StremioMetaVideo("legacy", null, null, null, null, null).thumbnail)
        raw.getJSONObject("meta").put("id", " kitsu:87 ")
        assertTrue(StremioCatalogParser.meta(raw, "series", "kitsu:87").videos.all { it.thumbnail == null })
    }

    private val client = StremioClient()
    private val base = "https://anime-kitsu.strem.fun"

    @Test
    fun realKitsuManifestRetainsCatalogsExtrasAndDistinctPrefixes() {
        val manifest = client.parseManifest(JSONObject(REAL_KITSU_MANIFEST), base)

        assertEquals(listOf("kitsu", "mal", "anilist", "anidb"), manifest.idPrefixes)
        assertEquals(listOf("anime", "movie", "series"), manifest.manifestTypes)
        assertEquals(6, manifest.catalogs.size)
        assertEquals(5, manifest.animeCatalogs.size) // last-videos requires an opaque lastVideosIds value.
        val list = manifest.catalogs.first { it.id == "kitsu-anime-list" }
        assertTrue(list.extra("search")!!.isRequired)
        assertTrue(list.extra("skip") != null)
        assertEquals("Space", manifest.catalogs.first { it.id == "kitsu-anime-airing" }.extra("genre")!!.options[5])
        assertTrue(manifest.permits("meta", "series", "kitsu:7442"))
        assertTrue(manifest.permits("meta", "series", "mal:7442"))
        assertFalse(manifest.permits("meta", "series", "tt2560140"))
    }

    @Test
    fun stringExtraSupportedIsAcceptedWithoutInventingOtherFilters() {
        val catalog = StremioCatalogParser.catalog(JSONObject()
            .put("id", "searchable")
            .put("type", "anime")
            .put("name", "Search")
            .put("extraSupported", JSONArray(listOf("search", "skip"))))!!
        assertTrue(catalog.extra("search") != null)
        assertTrue(catalog.extra("skip") != null)
        assertTrue(catalog.extra("genre") == null)
    }

    @Test
    fun objectResourcesDoNotLeakTypesOrPrefixesAcrossScopes() {
        val json = JSONObject().apply {
            put("id", "scope.test")
            put("name", "Scope")
            put("version", "1")
            put("types", JSONArray(listOf("movie")))
            put("idPrefixes", JSONArray(listOf("tt")))
            put("resources", JSONArray()
                .put(JSONObject().put("name", "catalog").put("types", JSONArray(listOf("anime"))).put("idPrefixes", JSONArray(listOf("kitsu"))))
                .put(JSONObject().put("name", "meta").put("types", JSONArray(listOf("series"))).put("idPrefixes", JSONArray(listOf("mal"))))
                .put(JSONObject().put("name", "subtitles").put("types", JSONArray(listOf("movie"))).put("idPrefixes", JSONArray(listOf("tt")))))
            put("catalogs", JSONArray().put(JSONObject().put("id", "animes").put("type", "anime").put("name", "Anime")))
        }
        val manifest = client.parseManifest(json, base)

        assertTrue(manifest.permits("catalog", "anime"))
        assertFalse(manifest.permits("catalog", "movie"))
        assertFalse(manifest.permits("catalog", "series"))
        assertTrue(manifest.permits("meta", "series", "mal:1"))
        assertFalse(manifest.permits("meta", "series", "kitsu:1"))
        assertFalse(manifest.permits("meta", "movie", "tt1"))
        assertTrue(manifest.permits("subtitles", "movie", "tt1"))
        assertFalse(manifest.permits("subtitles", "movie", "mal:1"))
    }

    @Test
    fun requestUsesOnlyDeclaredExtrasAndPreservesUtf8() {
        val list = client.parseManifest(JSONObject(REAL_KITSU_MANIFEST), base).catalogs.first { it.id == "kitsu-anime-list" }
        assertEquals(
            "$base/catalog/anime/kitsu-anime-list/search=titan%20%C3%BC&skip=50.json",
            client.catalogEndpoint(base, list, "  titan ü  ", 50),
        )
        val airing = client.parseManifest(JSONObject(REAL_KITSU_MANIFEST), base).catalogs.first { it.id == "kitsu-anime-airing" }
        assertEquals(
            "$base/catalog/anime/kitsu-anime-airing/genre=Sci-Fi&skip=50.json",
            client.catalogEndpoint(base, airing, "", 50, mapOf("genre" to "Sci-Fi")),
        )
        expectFailure { client.catalogEndpoint(base, airing, "titan", 0) }
        expectFailure { client.catalogEndpoint(base, airing, "", 50, mapOf("genre" to "Not declared")) }
        expectFailure { client.catalogEndpoint(base, airing, "", 0, mapOf("lastVideosIds" to "1")) }
        expectFailure { client.catalogEndpoint(base, list, "x".repeat(101), 0) }
        expectFailure { client.catalogEndpoint(base, list, "", -1) }
    }

    @Test
    fun trendingDoesNotInventPagingWhenSkipIsUndeclared() {
        val trending = client.parseManifest(JSONObject(REAL_KITSU_MANIFEST), base).catalogs.first()
        assertEquals("$base/catalog/anime/kitsu-anime-trending.json", client.catalogEndpoint(base, trending, "", 0))
        expectFailure { client.catalogEndpoint(base, trending, "", 2) }
    }

    @Test
    fun pageDedupesOpaqueIdsUsesResponseCountAndRejectsHttpArtwork() {
        val page = StremioCatalogParser.page(JSONObject().put("metas", JSONArray()
            .put(metaPreview("kitsu:7442", "series", "https://media.kitsu.app/poster.jpg"))
            .put(metaPreview("kitsu:7442", "series", "http://media.kitsu.app/poster.jpg"))
            .put(metaPreview("mal:1", "anime", null)
                .put("poster", JSONObject.NULL))), 50)

        assertEquals(3, page.responseCount)
        assertEquals(listOf("kitsu:7442", "mal:1"), page.items.map { it.id })
        assertEquals(listOf("series", "anime"), page.items.map { it.type })
        assertEquals("https://media.kitsu.app/poster.jpg", page.items[0].poster)
        assertNull(page.items[1].poster)
        assertEquals(53, page.nextSkip)
        assertTrue(page.hasMore)
    }

    @Test
    fun emptyPageIsExhaustedButShortResponseDoesNotAssumeProviderPageSize() {
        val empty = StremioCatalogParser.page(JSONObject().put("metas", JSONArray()), 50)
        assertEquals(0, empty.responseCount)
        assertNull(empty.nextSkip)
        assertFalse(empty.hasMore)
        assertTrue(empty.items.isEmpty())

        val short = StremioCatalogParser.page(JSONObject().put("metas", JSONArray().put(metaPreview("kitsu:1", "series", null))), 0)
        assertEquals(1, short.nextSkip)
        assertTrue(short.hasMore)
    }

    @Test
    fun paginationStopsWhenProviderRepeatsWithoutNewItems() {
        val page = StremioCatalogPage(items = emptyList(), requestedSkip = 50, responseCount = 50)
        assertNull(nextSkipAfterResults(page, addedCount = 0, canPage = true))
        assertEquals(100, nextSkipAfterResults(page, addedCount = 1, canPage = true))
        assertNull(nextSkipAfterResults(page, addedCount = 1, canPage = false))
    }

    @Test
    fun metaKeepsActualFieldsOptionalEpisodesAndDisplayOnlyImdbIdentity() {
        val meta = StremioCatalogParser.meta(JSONObject(REAL_META_RESPONSE), "series", "kitsu:7442")

        assertEquals("kitsu:7442", meta.id)
        assertEquals("tt2560140", meta.imdbId)
        assertNotSameIdentity(meta)
        assertEquals("8.4", meta.imdbRating)
        assertEquals("24 min", meta.runtime)
        assertEquals("2013", meta.releaseInfo)
        assertEquals(2, meta.videos.size)
        assertEquals(1, meta.videos[0].season)
        assertEquals(1, meta.videos[0].episode)
        assertNull(meta.videos[1].season)
        assertNull(meta.videos[1].episode)
        assertEquals("That Day", meta.videos[1].title)
        expectFailure { StremioCatalogParser.meta(JSONObject(REAL_META_RESPONSE), "movie", "kitsu:7442") }
        expectFailure { StremioCatalogParser.meta(JSONObject(REAL_META_RESPONSE), "series", "mal:7442") }
        expectFailure { StremioCatalogParser.meta(JSONObject(), "series", "kitsu:7442") }
    }

    @Test
    fun metaEndpointEncodesOpaqueColonAndSlashSourceIds() {
        assertEquals(
            "$base/meta/series/kitsu%3A7442.json",
            client.metaEndpoint(base, "series", "kitsu:7442"),
        )
        assertEquals(
            "$base/meta/series/mal%3A1%2Fepisode%201.json",
            client.metaEndpoint(base, "series", "mal:1/episode 1"),
        )
    }

    @Test
    fun liveApprovedKitsuManifestCatalogAndExactMeta() = runBlocking {
        val actualManifest = client.fetchManifest(base)
        val catalog = actualManifest.catalogs.first { it.id == "kitsu-anime-trending" }
        val page = client.fetchCatalog(base, actualManifest, catalog, "", 0)
        assertTrue(page.items.isNotEmpty())
        val first = page.items.first()
        val actualMeta = client.fetchMeta(base, actualManifest, first.type, first.id)
        assertEquals(first.id, actualMeta.id)
        assertEquals(first.type, actualMeta.type)
        assertTrue(actualMeta.name.isNotBlank())
        assertTrue(actualMeta.id.startsWith("kitsu:"))
        assertTrue(actualMeta.imdbId?.startsWith("tt") != false)
        val airing = actualManifest.catalogs.first { it.id == "kitsu-anime-airing" }
        val genrePage = client.fetchCatalog(base, actualManifest, airing, "", 6, mapOf("genre" to "Action"))
        assertTrue(genrePage.responseCount > 0)
        println("STREMIO-004 LIVE catalog=${catalog.id} count=${page.responseCount} id=${actualMeta.id} type=${actualMeta.type} title=${actualMeta.name} episodes=${actualMeta.videos.size} rating=${actualMeta.imdbRating}")
        println("STREMIO-004 LIVE filtered skip=${genrePage.requestedSkip} response=${genrePage.responseCount} next=${genrePage.nextSkip}")
    }

    @Test
    fun httpsOnlyParsingAlsoDropsInvalidBackground() {
        val value = JSONObject(REAL_META_RESPONSE)
        value.getJSONObject("meta").put("poster", "http://media.kitsu.app/poster.jpg").put("background", "not a url")
        val meta = StremioCatalogParser.meta(value, "series", "kitsu:7442")
        assertNull(meta.poster)
        assertNull(meta.background)
    }

    @Test
    fun configurationRequiredProviderWithNoCatalogsProducesNoEndpoints() {
        val manifest = client.parseManifest(JSONObject().apply {
            put("id", "anime.catalogs")
            put("name", "Anime Catalogs")
            put("version", "1")
            put("resources", JSONArray(listOf("catalog", "meta")))
            put("types", JSONArray(listOf("anime")))
            put("catalogs", JSONArray())
            put("configurationRequired", true)
        }, base)
        assertTrue(manifest.catalogs.isEmpty())
        assertTrue(manifest.animeCatalogs.isEmpty())
    }

    @Test
    fun manifestReadAndApiTimeoutSettingsAreBounded() {
        val manifestTimeout = StremioClient::class.java.getDeclaredField("MANIFEST_READ_TIMEOUT_MS").apply { isAccessible = true }.getInt(null)
        val apiTimeout = StremioClient::class.java.getDeclaredField("API_TIMEOUT_MS").apply { isAccessible = true }.getLong(null)
        assertTrue(manifestTimeout in 1..15_000)
        assertTrue(apiTimeout in 1..15_000)
    }

    @Test
    fun manifestTotalDeadlineCancelsBlockedResponse() = runBlocking {
        val enteredResponseCode = CountDownLatch(1)
        val disconnected = CountDownLatch(1)
        val connection = object : HttpURLConnection(URL("https://unit.invalid/manifest.json")) {
            override fun connect() = Unit
            override fun usingProxy(): Boolean = false
            override fun disconnect() = disconnected.countDown()
            override fun getResponseCode(): Int {
                // Deliberately ignores the configured read timeout. Only job cancellation
                // and disconnect should release this response, just like a blocked read.
                enteredResponseCode.countDown()
                disconnected.await()
                return HTTP_OK
            }
            override fun getInputStream() =
                ByteArrayInputStream("""{"id":"unit","name":"Unit","version":"1","resources":["catalog"],"types":["anime"]}""".toByteArray())
        }
        val started = System.currentTimeMillis()
        val failure = runCatching {
            runBlocking {
                withTimeout(18_000L) {
                    StremioClient(resolve = { listOf("93.184.216.34") }) { connection }.fetchManifest("https://unit.invalid")
                }
            }
        }.exceptionOrNull()

        assertTrue("Response must have been blocked inside responseCode", enteredResponseCode.await(0, java.util.concurrent.TimeUnit.SECONDS))
        assertTrue("Expected manifest total deadline, got $failure", failure is kotlinx.coroutines.TimeoutCancellationException)
        assertTrue("Manifest did not use its total deadline", System.currentTimeMillis() - started < 18_000L)
        assertTrue("Deadline should disconnect the blocked connection", disconnected.await(1, java.util.concurrent.TimeUnit.SECONDS))
    }

    @Test
    fun typedDetailsUriRoundTripsBaseTypeAndOpaqueSourceId() {
        val uri = animeCatalogUri(base + "/provider", "series", "kitsu:7442/episode 1")
        assertEquals("beswatch", uri.scheme)
        assertEquals("anime-catalog", uri.host)
        assertEquals(listOf(base + "/provider", "series", "kitsu:7442/episode 1"), uri.pathSegments)
    }

    @Test
    fun cancellationDisconnectsBlockedNetworkConnection() = runBlocking {
        val awaitingDisconnect = CountDownLatch(1)
        val connection = object : HttpURLConnection(URL("https://unit.invalid/manifest.json")) {
            var disconnects = 0
            override fun connect() = Unit
            override fun usingProxy(): Boolean = false
            override fun disconnect() {
                disconnects++
                awaitingDisconnect.countDown()
            }
            override fun getResponseCode(): Int {
                // Never a media response; only blocked socket cancellation exercises here.
                awaitingDisconnect.await()
                return HTTP_OK
            }
            override fun getInputStream() =
                ByteArrayInputStream("""{"id":"unit","name":"Unit","version":"1","resources":[],"types":[]}""".toByteArray())
        }
        val pending = launch(Dispatchers.IO) {
            StremioClient(resolve = { listOf("93.184.216.34") }) { connection }.fetchManifest("https://unit.invalid")
        }
        delay(50)
        pending.cancelAndJoin()
        assertTrue(connection.disconnects > 0)
    }

    private fun assertNotSameIdentity(meta: StremioMeta) {
        assertTrue(meta.id != meta.imdbId)
        assertTrue(meta.id.startsWith("kitsu:"))
        assertTrue(meta.imdbId!!.startsWith("tt"))
    }

    private fun metaPreview(id: String, type: String, poster: String?) = JSONObject().apply {
        put("id", id)
        put("type", type)
        put("name", "Attack on Titan")
        put("releaseInfo", "2013")
        if (poster != null) put("poster", poster)
    }

    private fun expectFailure(block: () -> Unit) {
        val failure = runCatching(block).exceptionOrNull()
        assertTrue("Expected request failure", failure is IllegalArgumentException || failure is StremioException)
    }

    private companion object {
        // Fields and declarations observed from the approved live Anime Kitsu manifest.
        val REAL_KITSU_MANIFEST = """
            {"id":"community.anime.kitsu","version":"0.0.10","name":"Anime Kitsu",
            "resources":["catalog","meta","subtitles"],"types":["anime","movie","series"],
            "idPrefixes":["kitsu","mal","anilist","anidb"],"catalogs":[
            {"id":"kitsu-anime-trending","name":"Kitsu Trending","type":"anime"},
            {"id":"kitsu-anime-airing","name":"Kitsu Top Airing","type":"anime","extra":[{"name":"genre","options":["Action","Adventure","Comedy","Drama","Sci-Fi","Space"]},{"name":"skip"}]},
            {"id":"kitsu-anime-popular","name":"Kitsu Most Popular","type":"anime","extra":[{"name":"genre","options":["Action"]},{"name":"skip"}]},
            {"id":"kitsu-anime-rating","name":"Kitsu Highest Rated","type":"anime","extra":[{"name":"genre","options":["Action"]},{"name":"skip"}]},
            {"id":"kitsu-anime-list","name":"Kitsu","type":"anime","extra":[{"name":"search","isRequired":true},{"name":"skip"}]},
            {"id":"kitsu-anime-last-videos","name":"Last videos","type":"series","extra":[{"name":"lastVideosIds","isRequired":true}]}]}
        """.trimIndent()

        // Actual observed Kitsu ID/type/artwork/rating; HTTP mutations are security-only test inputs.
        val REAL_META_RESPONSE = """
            {"meta":{"id":"kitsu:7442","type":"series","name":"Attack on Titan",
            "description":"Centuries ago, mankind was slaughtered to near extinction by monstrous humanoid creatures called titans.","genres":["Mystery","Action"],
            "poster":"https://media.kitsu.app/anime/poster_images/7442/medium.jpg",
            "background":"https://assets.fanart.tv/fanart/attack-on-titan.jpg",
            "releaseInfo":"2013","imdbRating":"8.4","runtime":"24 min","imdb_id":"tt2560140",
            "videos":[{"id":"kitsu:7442:1","title":"To You Two Thousand Years Later","season":1,"episode":1,"overview":"Overview","runtime":"24 min"},
            {"id":"kitsu:7442:2","title":"That Day","season":null}]}}
        """.trimIndent()
    }
}
