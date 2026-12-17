package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackSubject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Targeted Kimi-run live integration check using the three user-approved manifests.
 * This is not mocked, not an independent DeepSeek QA run and never starts video playback.
 */
@RunWith(RobolectricTestRunner::class)
class StremioSubtitleSupportIntegrationTest {
    private val urls = mapOf(
        "OpenSubtitles v3" to "https://opensubtitles-v3.strem.io/manifest.json",
        "Anime Kitsu" to "https://anime-kitsu.strem.fun/manifest.json",
        "Anime Catalogs" to "https://1fe84bc728af-stremio-anime-catalogs.baby-beamup.club/manifest.json",
    )

    @Test
    fun approvedManifestsRealTmdbSubtitlesAndReload() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val client = StremioClient()
        val store = StremioAddonStore(context)
        registerApprovedManifests(store, client)
        val stored = StremioAddonStore(context).read()
        assertEquals(urls.keys, stored.map { it.name }.toSet())
        assertEquals(2, stored.count { it.hasAnime })
        assertEquals(2, stored.count { it.hasSubtitles })
        assertEquals(0, stored.count { it.hasStream })
        assertTrue(stored.any { it.idPrefixes.contains("kitsu:") })
        assertTrue(stored.any { it.idPrefixes.contains("anilist") })

        checkMovie(client, context)
        checkEpisode(client, context)
    }

    @Test
    fun resolverActuallyConnectsTheIndependentSubtitleProviderToTracks() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val client = StremioClient()
        val resolver = StremioPlaybackResolver(context, client)
        registerApprovedManifests(StremioAddonStore(context), client, onlyOpenSubtitles = true)
        listOf(
            PlaybackSubject.Movie(693134) to "tt15239678",
            PlaybackSubject.SeriesEpisode(1396, 1, 1) to "tt0903747",
        ).forEach { (subject, imdbId) ->
            val endpoint = StremioAddonStore.subtitleEndpoint(
                "https://opensubtitles-v3.strem.io",
                StremioIdentityMapper.streamType(subject),
                StremioIdentityMapper.streamId(subject, imdbId)!!,
            )
            val candidate = PlaybackCandidate(
                candidateId = "resolver-subtitles-only-${subject.libraryKey}",
                sourceKey = "org.stremio.opensubtitlesv3",
                tmdbKey = subject.libraryKey,
                pageUrl = endpoint,
                resolverId = StremioPlaybackResolver.ID,
                subtitleEndpoint = endpoint,
                subject = subject,
            )
            val expected = StremioSubtitlesSupport.query(context, subject, imdbId, client)
                .flatMap { it.subtitles }.map { it.url }
            val resolved = resolver.subtitleTracksFor(candidate)
            println("RESOLVER subject=$subject endpoint=$endpoint expected=${expected.size} actual=${resolved.size} actualTurkish=${resolved.count { isTurkish(it.language) }}")
            assertEquals(expected, resolved.map { it.url })
            assertTrue(resolved.isNotEmpty())
            assertTrue(resolved.all { it.mimeType == "application/x-subrip" })
            assertTrue(isTurkish(resolved.first().language))
        }
    }

    private suspend fun registerApprovedManifests(
        store: StremioAddonStore,
        client: StremioClient,
        onlyOpenSubtitles: Boolean = false,
    ) {
        val manifests = if (onlyOpenSubtitles) {
            urls.filter { it.key == "OpenSubtitles v3" }
        } else {
            urls
        }
        manifests.forEach { (label, url) ->
            println("KIMI-LIVE manifest begin name=$label")
            val manifest = client.fetchManifest(url)
            println("KIMI-LIVE manifest ok id=${manifest.id} types=${manifest.types} resources=${manifest.resources} prefixes=${manifest.idPrefixes}")
            assertTrue(store.addOrReplace(
                StremioAddon(
                    url = StremioAddonStore.normalizeBaseUrl(url)!!,
                    id = manifest.id,
                    name = manifest.name,
                    version = manifest.version,
                    types = manifest.types,
                    resources = manifest.resources,
                    idPrefixes = manifest.idPrefixes,
                ),
            ))
        }
    }

    @Test
    fun turkishSortPrecedesCapAndLateTurkishIsNotDropped() {
        val rows = JSONArray()
        repeat(55) { index ->
            rows.put(JSONObject().put("url", "https://cdn.invalid/subtitle-$index.srt").put("lang", "en"))
        }
        rows.put(JSONObject().put("url", "https://cdn.invalid/subtitle-turk.srt").put("lang", "tur"))
        rows.put(JSONObject().put("url", "https://cdn.invalid/subtitle-turkish-label.srt").put("lang", "en").put("name", "Türkçe"))
        val captions = StremioClient().parseSubtitles(JSONObject().put("subtitles", rows))
        assertEquals(50, captions.size)
        assertEquals("tur", captions.first().language)
        assertTrue(captions.any { it.label == "Türkçe" })
    }

    private suspend fun checkMovie(client: StremioClient, context: android.content.Context) {
        println("KIMI-LIVE subtitles movie begin")
        val result = StremioSubtitlesSupport.query(
            context, PlaybackSubject.Movie(693134), "tt15239678", client,
        )
        println("KIMI-LIVE subtitles movie result total=${result.sumOf { it.subtitles.size }} turkish=${result.sumOf { it.subtitles.count { s -> isTurkish(s.language) } }} failures=${result.count { it.failed }}")
        assertTrue("Only OpenSubtitles may query at Tt", result.size == 1)
        assertEquals("org.stremio.opensubtitlesv3", result.single().addonId)
        assertSubtitlePriority(result.single())
    }

    private suspend fun checkEpisode(client: StremioClient, context: android.content.Context) {
        println("KIMI-LIVE subtitles episode begin")
        val result = StremioSubtitlesSupport.query(
            context, PlaybackSubject.SeriesEpisode(1396, 1, 1), "tt0903747", client,
        )
        println("KIMI-LIVE subtitles episode result total=${result.sumOf { it.subtitles.size }} turkish=${result.sumOf { it.subtitles.count { s -> isTurkish(s.language) } }} failures=${result.count { it.failed }}")
        assertTrue("Only a series subtitle provider may be used", result.size == 1)
        assertSubtitlePriority(result.single())
    }

    private fun assertSubtitlePriority(result: StremioSubtitleProviderResult) {
        assertFalse(result.failed)
        assertTrue(result.subtitles.isNotEmpty())
        assertTrue(result.subtitles.any { isTurkish(it.language) })
        val firstOther = result.subtitles.indexOfFirst { !isTurkish(it.language) }
        if (firstOther >= 0) {
            assertEquals(result.subtitles.count { isTurkish(it.language) }, firstOther)
        }
        assertTrue(result.subtitles.all { it.url.startsWith("https://") })
    }

    private fun isTurkish(language: String?) =
        language?.lowercase() in setOf("tr", "tur", "turkish", "tr-tr")
}
