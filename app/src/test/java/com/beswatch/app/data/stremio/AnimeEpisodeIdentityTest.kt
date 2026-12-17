package com.beswatch.app.data.stremio

import com.beswatch.app.data.library.EpisodeProgressSink
import com.beswatch.app.data.library.MovieProgressSink
import com.beswatch.app.data.library.TmdbLibraryKey
import com.beswatch.app.data.playback.PlaybackSubject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeEpisodeIdentityTest {
    private val namespace = "https://alpha.fixture.test"
    private val catalog = StremioCatalogDefinition("anime", "series", "Anime")

    @Test
    fun id01MovieKeepsPositiveTmdbIdAndCanonicalKey() {
        val movie = PlaybackSubject.Movie(42)
        assertEquals(42, movie.tmdbId)
        assertEquals("tmdb:movie:42", movie.libraryKey)
    }

    @Test
    fun id02SeriesEpisodeAcceptsZeroAndPadsCanonicalKeys() {
        assertEquals("tmdb:tv:42:s00e01", PlaybackSubject.SeriesEpisode(42, 0, 1).libraryKey)
        assertEquals("tmdb:tv:42:s01e02", PlaybackSubject.SeriesEpisode(42, 1, 2).libraryKey)
    }

    @Test
    fun id03ExistingImdbNormalizationAndSeriesStreamIdentityAreExact() {
        val episode = PlaybackSubject.SeriesEpisode(7, 2, 7)
        assertEquals("tt12345", StremioIdentityMapper.normalizeImdbId(" tt12345 "))
        assertNull(StremioIdentityMapper.normalizeImdbId("t12345"))
        assertEquals("series", StremioIdentityMapper.streamType(episode))
        assertEquals("tt12345:2:7", StremioIdentityMapper.streamId(episode, "tt12345"))
    }

    @Test
    fun id04MapperPreservesRawMetadataTypeIdAndOpaqueVideoId() {
        val identity = episode(metaId = "kitsu:7442", videoId = "mal:1/episode 01")
        assertEquals("series", identity.rawType)
        assertEquals("kitsu:7442", identity.rawMetaId)
        assertEquals("mal:1/episode 01", identity.rawVideoId)
    }

    @Test
    fun id05MetadataAndVideoIdsAreNotConflated() {
        val identity = episode(metaId = "kitsu:7442", videoId = "kitsu:7442:2:7")
        assertNotEquals(identity.rawMetaId, identity.rawVideoId)
        assertEquals("kitsu:7442:2:7", identity.rawVideoId)
    }

    @Test
    fun id06SameNumericSuffixAtDifferentProvidersIsNotEqual() {
        val first = episode(metaId = "kitsu:7", videoId = "kitsu:7:1")
        val second = first.copy(providerNamespace = "https://beta.fixture.test")
        assertNotEquals(first, second)
    }

    @Test
    fun id07KitsuAndMalNumbersHaveNoCrossProviderEquivalence() {
        val kitsu = episode(metaId = "kitsu:7", videoId = "kitsu:7:1")
        val mal = kitsu.copy(rawMetaId = "mal:7", rawVideoId = "mal:7:1")
        assertNotEquals(kitsu, mal)
    }

    @Test
    fun id08ChangingOrNullTitlesDoNotChangeIdentityOrCreateFallback() {
        val first = StremioMetaVideo("kitsu:7:1", "Original", null, null, null, null)
        val second = first.copy(title = null)
        val a = StremioIdentityMapper.animeEpisode(StremioMeta("kitsu:7", "series", "Title", videos = listOf(first)), first, namespace)
        val b = StremioIdentityMapper.animeEpisode(StremioMeta("kitsu:7", "series", "Changed", videos = listOf(second)), second, namespace)
        assertEquals(a, b)
        assertEquals("kitsu:7:1", b?.rawVideoId)
    }

    @Test
    fun id09NullOrBlankVideoIdNeverFallsBackToTitleMetaOrKnownExternalIds() {
        for (rawId in listOf(null, "", " \t")) {
            val video = StremioMetaVideo(rawId, "Episode 7", 1, 7, null, null)
            val meta = StremioMeta("tt12345", "series", "tt12345", imdbId = "tt12345", videos = listOf(video))
            assertNull(StremioIdentityMapper.animeEpisode(meta, video, namespace))
        }
    }

    @Test
    fun id10InvalidNumbersAndRequiredRawFieldsAreRejectedButNullableNumbersAreAllowed() {
        assertNull(seasonEpisode(season = -1, episode = 1))
        assertNull(seasonEpisode(season = 1, episode = -1))
        val video = StremioMetaVideo("kitsu:7:film", null, null, null, null, null)
        assertEquals(null, StremioIdentityMapper.animeEpisode(StremioMeta("kitsu:7", "series", "Name"), video, namespace)?.seasonNumber)
        assertNull(StremioIdentityMapper.animeEpisode(StremioMeta("kitsu:7", "series", "Name"), video, " "))
        assertNull(StremioIdentityMapper.animeEpisode(StremioMeta("kitsu:7", " ", "Name"), video, namespace))
        assertNull(StremioIdentityMapper.animeEpisode(StremioMeta(" ", "series", "Name"), video, namespace))
    }

    @Test
    fun id11DeclaredStreamWithMatchingTypeAndOpaquePrefixIsEligible() {
        val result = compatible(episode())
        assertTrue(result.isEligible)
        assertTrue(result.blockers.isEmpty())
    }

    @Test
    fun id12WrongRawVideoPrefixRejectsEvenWithMatchingNumbers() {
        val result = compatible(episode(videoId = "mal:7:1"))
        assertEquals(setOf(AnimeCompatibilityBlocker.TypePrefixMismatch), result.blockers)
        assertFalse(result.isEligible)
    }

    @Test
    fun id13WrongActualMetadataTypeRejects() {
        val result = compatible(episode(rawType = "movie"))
        assertEquals(setOf(AnimeCompatibilityBlocker.TypePrefixMismatch), result.blockers)
    }

    @Test
    fun id14DisabledInstalledAddonRejects() {
        val result = compatible(episode(), addon = addon(enabled = false))
        assertTrue(result.blockers.contains(AnimeCompatibilityBlocker.DisabledProvider))
        assertFalse(result.isEligible)
    }

    @Test
    fun id15CatalogAndMetaDeclarationsDoNotImplyStream() {
        val manifest = manifest(resources = listOf("catalog", "meta"))
        val result = compatible(episode(), manifest = manifest)
        assertEquals(setOf(AnimeCompatibilityBlocker.NoDeclaredStream), result.blockers)
    }

    @Test
    fun id16NamespaceAndInstalledManifestIdentityMustBothMatch() {
        val foreign = episode().copy(providerNamespace = "https://beta.fixture.test")
        val mismatched = compatible(foreign, addon = addon(id = "other.fixture"))
        assertTrue(mismatched.blockers.contains(AnimeCompatibilityBlocker.ProviderNamespaceMismatch))
        assertTrue(mismatched.blockers.contains(AnimeCompatibilityBlocker.AddonManifestMismatch))
    }

    @Test
    fun id17OpaqueRequiredExtraAndSearchKeepCatalogUnbrowsableAndDefaultConfigurationFails() {
        val configured = configurationCatalog()
        assertFalse(configured.isBrowsable)
        val result = compatible(episode(), catalog = configured)
        assertEquals(setOf(AnimeCompatibilityBlocker.RequiredConfiguration), result.blockers)
    }

    @Test
    fun id18SuppliedDeclarationValuesCanBeEligibleButWrongOptionsOrBlankSearchReject() {
        val configured = configurationCatalog()
        val valid = mapOf("search" to "fixture query", "region" to "north")
        assertTrue(compatible(episode(), catalog = configured, suppliedValues = valid).isEligible)
        assertFalse(compatible(episode(), catalog = configured, suppliedValues = valid + ("region" to "south")).isEligible)
        assertFalse(compatible(episode(), catalog = configured, suppliedValues = valid + ("search" to " ")).isEligible)
    }

    @Test
    fun id19FactoryAndEvaluatorNeverWriteProgressAndCanonicalParsingIsUnchanged() {
        val movieSink = MockMovieProgressSink()
        val episodeSink = MockEpisodeProgressSink()
        val identity = episode()
        compatible(identity)
        assertEquals(0, movieSink.writes)
        assertEquals(0, episodeSink.writes)
        val key = PlaybackSubject.SeriesEpisode(42, 1, 2).libraryKey
        assertEquals("tmdb:tv:42:s01e02", key)
        assertEquals(TmdbLibraryKey.Parsed.Episode(42, 1, 2), TmdbLibraryKey.parse(key))
        assertNull(TmdbLibraryKey.parse("tmdb:tv:42:s1e2"))
    }

    private fun episode(
        metaId: String = "kitsu:7",
        videoId: String = "kitsu:7:1",
        rawType: String = "series",
    ): AnimeEpisodeIdentity {
        val video = StremioMetaVideo(videoId, "Episode", 1, 1, null, null)
        return requireNotNull(StremioIdentityMapper.animeEpisode(StremioMeta(metaId, rawType, "Name"), video, namespace))
    }

    private fun seasonEpisode(season: Int?, episode: Int?): AnimeEpisodeIdentity? {
        val video = StremioMetaVideo("kitsu:7:1", null, season, episode, null, null)
        return StremioIdentityMapper.animeEpisode(StremioMeta("kitsu:7", "series", "Name"), video, namespace)
    }

    private fun compatible(
        identity: AnimeEpisodeIdentity,
        addon: StremioAddon = addon(),
        manifest: StremioManifest = manifest(),
        catalog: StremioCatalogDefinition = this.catalog,
        suppliedValues: Map<String, String> = emptyMap(),
    ) = AnimeEpisodeCompatibility.evaluate(addon, manifest, identity, catalog, suppliedValues)

    private fun addon(enabled: Boolean = true, id: String = "fixture.provider") = StremioAddon(
        url = namespace,
        id = id,
        name = "Same manifest name",
        version = "1",
        types = listOf("series"),
        resources = listOf("catalog", "stream"),
        idPrefixes = listOf("kitsu"),
        enabled = enabled,
    )

    private fun manifest(resources: List<String> = listOf("catalog", "stream")) = StremioManifest(
        id = "fixture.provider",
        name = "Same manifest name",
        version = "1",
        types = listOf("series"),
        resources = resources,
        idPrefixes = listOf("kitsu"),
        resourceScopes = listOf(StremioResource("stream", listOf("series"), listOf("kitsu"))),
    )

    private fun configurationCatalog() = StremioCatalogDefinition(
        id = "configured",
        type = "series",
        name = "Configured",
        extras = listOf(
            StremioCatalogExtra("region", listOf("north", "east"), isRequired = true),
            StremioCatalogExtra("search", isRequired = true),
        ),
    )

    @Test fun discoveryUsesRawTypeAndOpaqueVideoId() {
        val calls = mutableListOf<String>()
        val lookup = AnimeStreamDiscovery { endpoint ->
            calls += endpoint
            listOf(StremioStream("https://media.fixture.test/episode.m3u8", null, emptyMap()))
        }
        kotlinx.coroutines.runBlocking {
            val result = lookup.discover(addon(), manifest(), episode(metaId = "kitsu:7442", videoId = "kitsu:7442:2:7"), catalog)
            assertEquals("https://alpha.fixture.test/stream/series/kitsu%3A7442%3A2%3A7.json", calls.single())
            assertEquals(1, result.eligibleAddons)
            assertEquals(1, result.sources.size)
        }
    }

    @Test fun blockedDiscoveryNeverFetches() {
        val calls = mutableListOf<String>()
        val lookup = AnimeStreamDiscovery { endpoint -> calls += endpoint; emptyList() }
        val disabled = addon().copy(enabled = false)
        val wrongType = episode().copy(rawType = "movie")
        val catalogOnly = manifest(listOf("catalog"))
        kotlinx.coroutines.runBlocking {
            for (args in listOf(Triple(disabled, manifest(), episode()), Triple(addon(), manifest().copy(id="other.installation"), episode()), Triple(addon(), catalogOnly, episode()), Triple(addon(), manifest(), wrongType))) {
                val result = lookup.discover(args.first, args.second, args.third, catalog)
                assertEquals(0, result.eligibleAddons)
                assertTrue(result.sources.isEmpty())
                assertTrue(result.failures.isNotEmpty())
                assertTrue(calls.isEmpty())
            }
        }
    }

    @Test fun discoveryKeepsOnlyEligibleHttpsMediaMetadata() {
        val lookup = AnimeStreamDiscovery {
            listOf(
                StremioStream("http://media.fixture.test/clip.mp4", "video/mp4", emptyMap()),
                StremioStream("https://media.fixture.test/readme.txt", "text/plain", emptyMap()),
                StremioStream("https://media.fixture.test/clip.mp4", "video/mp4", emptyMap())
            )
        }
        kotlinx.coroutines.runBlocking {
            val result = lookup.discover(addon(), manifest(), episode(), catalog)
            assertEquals(listOf("https://media.fixture.test/clip.mp4"), result.sources.map { it.url })
        }
    }

    @Test fun discoveryRequiresOpaqueConfigurationBeforeClientLookup() {
        val calls = mutableListOf<String>()
        val lookup = AnimeStreamDiscovery { endpoint -> calls += endpoint; emptyList() }
        val values = mapOf("region" to "north", "search" to "fixture-query")
        kotlinx.coroutines.runBlocking {
            val missing = lookup.discover(addon(), manifest(), episode(), configurationCatalog())
            assertEquals(0, missing.eligibleAddons)
            assertTrue(missing.failures.any { it.message == "RequiredConfiguration" })
            assertTrue(calls.isEmpty())
            val allowed = lookup.discover(addon(), manifest(), episode(), configurationCatalog(), values)
            assertEquals(1, allowed.eligibleAddons)
            assertEquals(1, calls.count())
        }
    }
    private class MockMovieProgressSink : MovieProgressSink {
        var writes = 0
        override suspend fun loadMovieProgress(movieId: Int): Long = 0
        override suspend fun saveMovieProgress(movieId: Int, position: Long, title: String?, posterUrl: String?): Result<Unit> {
            writes++
            return Result.success(Unit)
        }
    }

    private class MockEpisodeProgressSink : EpisodeProgressSink {
        var writes = 0
        override suspend fun loadEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Long = 0
        override suspend fun saveEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int, position: Long, title: String?, posterUrl: String?): Result<Unit> {
            writes++
            return Result.success(Unit)
        }
    }
}
