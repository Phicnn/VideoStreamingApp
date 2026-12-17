package com.beswatch.app.data.stremio

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Before
import org.junit.After
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackCandidateProviders

class AnimeStreamDiscoveryTest {
    private val namespace = "https://alpha.fixture.test"
    private val catalog = StremioCatalogDefinition("anime", "series", "Anime")
    private val now = 10_000L

    @Before fun setup() = PlaybackHostRegistry.clear()
    @After fun cleanup() = PlaybackHostRegistry.clear()

    @Test
    fun directSuccessUsesRawSeriesTypeAndExactOpaqueVideoIdEndpoint() {
        val calls = mutableListOf<String>()
        val discovery = AnimeStreamDiscovery { endpoint ->
            calls += endpoint
            listOf(
                StremioStream(
                    url = "https://alpha.fixture.test/episode-7.m3u8",
                    mimeType = "application/x-mpegURL",
                    headers = emptyMap(),
                ),
            )
        }

        val result = runBlocking {
            authorized(discovery, addon(), manifest(), episode(), catalog)
        }

        assertEquals(
            listOf("https://alpha.fixture.test/stream/series/kitsu%3A7442%3A2%3A7.json"),
            calls,
        )
        assertEquals(1, result.eligibleAddons)
        assertEquals(1, result.sources.size)
        assertEquals("https://alpha.fixture.test/episode-7.m3u8", result.sources.single().url)
        assertEquals("application/x-mpegURL", result.sources.single().mimeType)
        assertEquals("fixture.provider", result.sources.single().addonId)
        assertTrue(result.failures.isEmpty())
    }

    @Test
    fun opaqueSeriesVideoIdWithSpaceUsesRfcPathSegmentEncoding() {
        val calls = mutableListOf<String>()
        val discovery = AnimeStreamDiscovery { endpoint ->
            calls += endpoint
            emptyList()
        }
        val video = StremioMetaVideo("mal:1/episode 01", "Episode 01", 1, 1, null, null)
        val meta = StremioMeta("mal:1", "series", "Fixture series", videos = listOf(video))
        val identity = requireNotNull(StremioIdentityMapper.animeEpisode(meta, video, namespace))
        val fixtureAddon = addon().copy(idPrefixes = listOf("mal:"))
        val fixtureManifest = manifest(
            id = fixtureAddon.id,
            resourceScopes = listOf(
                StremioResource("stream", types = listOf("series"), idPrefixes = listOf("mal:")),
                metaScope().copy(idPrefixes = listOf("mal:")),
            ),
        ).copy(idPrefixes = listOf("mal:"))

        val result = runBlocking {
            authorized(discovery, fixtureAddon, fixtureManifest, identity, catalog)
        }

        assertEquals(
            listOf("https://alpha.fixture.test/stream/series/mal%3A1%2Fepisode%2001.json"),
            calls,
        )
        assertEquals(1, result.eligibleAddons)
        assertTrue(result.failures.isEmpty())
    }

    @Test
    fun literalPlusAndPercentUseRfcPathSegmentEncoding() {
        val calls = mutableListOf<String>()
        val discovery = AnimeStreamDiscovery { endpoint ->
            calls += endpoint
            emptyList()
        }
        val video = StremioMetaVideo("mal:42/episode +%/x", "Episode fixture", 1, 1, null, null)
        val meta = StremioMeta("mal:42", "series", "Fixture series", videos = listOf(video))
        val identity = requireNotNull(StremioIdentityMapper.animeEpisode(meta, video, namespace))
        val fixtureAddon = addon().copy(idPrefixes = listOf("mal:"))
        val fixtureManifest = manifest(
            id = fixtureAddon.id,
            resourceScopes = listOf(
                StremioResource("stream", types = listOf("series"), idPrefixes = listOf("mal:")),
                metaScope().copy(idPrefixes = listOf("mal:")),
            ),
        ).copy(idPrefixes = listOf("mal:"))

        val result = runBlocking {
            authorized(discovery, fixtureAddon, fixtureManifest, identity, catalog)
        }

        assertEquals(
            listOf("https://alpha.fixture.test/stream/series/mal%3A42%2Fepisode%20%2B%25%2Fx.json"),
            calls,
        )
        assertEquals(1, result.eligibleAddons)
        assertTrue(result.failures.isEmpty())
    }

    @Test
    fun declarationBlockersNeverInvokeStreamLookup() {
        var calls = 0
        val discovery = AnimeStreamDiscovery {
            calls++
            emptyList()
        }
        val blockedCases = listOf(
            BlockedCase(
                name = "disabled add-on",
                addon = addon(enabled = false),
                manifest = manifest(),
                identity = episode(),
                expectedBlocker = "DisabledProvider",
            ),
            BlockedCase(
                name = "manifest identity mismatch",
                addon = addon(),
                manifest = manifest(id = "other.provider"),
                identity = episode(),
                expectedBlocker = "AddonManifestMismatch",
            ),
            BlockedCase(
                name = "raw type mismatch",
                addon = addon(),
                manifest = manifest(),
                identity = episode(rawType = "movie"),
                expectedBlocker = "TypePrefixMismatch",
            ),
            BlockedCase(
                name = "opaque prefix mismatch",
                addon = addon(),
                manifest = manifest(),
                identity = episode(videoId = "mal:7442:2:7"),
                expectedBlocker = "TypePrefixMismatch",
            ),
            BlockedCase(
                name = "catalog and meta without stream",
                addon = addon(),
                manifest = manifest(
                    resources = listOf("catalog", "meta"),
                    resourceScopes = listOf(metaScope()),
                ),
                identity = episode(),
                expectedBlocker = "NoDeclaredStream",
            ),
        )

        runBlocking {
            for (case in blockedCases) {
                val result = discovery.discover(case.addon, case.manifest, case.identity, catalog)
                assertEquals(case.name, 0, result.eligibleAddons)
                assertTrue(case.name, result.sources.isEmpty())
                assertEquals(case.name, listOf(case.expectedBlocker), result.failures.map { it.message })
                assertEquals(case.name, 0, calls)
            }
        }
    }

    @Test
    fun requiredDeclarationValuesGateLookupWithoutChangingCatalogBrowsing() {
        val calls = mutableListOf<String>()
        val discovery = AnimeStreamDiscovery { endpoint ->
            calls += endpoint
            emptyList()
        }
        val configured = StremioCatalogDefinition(
            id = "configured",
            type = "series",
            name = "Configured",
            extras = listOf(
                StremioCatalogExtra("region", listOf("north", "east"), isRequired = true),
                StremioCatalogExtra("search", isRequired = true),
            ),
        )
        val validValues = mapOf("region" to "north", "search" to "fixture query")
        assertFalse(configured.isBrowsable)

        runBlocking {
            val missing = discovery.discover(addon(), manifest(), episode(), configured)
            assertEquals(0, missing.eligibleAddons)
            assertEquals(listOf("RequiredConfiguration"), missing.failures.map { it.message })
            assertTrue(calls.isEmpty())

            val allowed = authorized(discovery, addon(), manifest(), episode(), configured, validValues)
            assertEquals(1, allowed.eligibleAddons)
            assertTrue(allowed.failures.isEmpty())
            assertEquals(
                listOf("https://alpha.fixture.test/stream/series/kitsu%3A7442%3A2%3A7.json"),
                calls,
            )

            val rejectedValues = listOf(
                validValues + ("region" to "south"),
                validValues + ("search" to " "),
            )
            for (values in rejectedValues) {
                val rejected = discovery.discover(addon(), manifest(), episode(), configured, values)
                assertEquals(0, rejected.eligibleAddons)
                assertEquals(listOf("RequiredConfiguration"), rejected.failures.map { it.message })
                assertTrue(rejected.sources.isEmpty())
                assertEquals(1, calls.size)
            }
        }
    }

    @Test
    fun onlyHttpsMp4OrHlsMetadataSurvivesFiltering() {
        val acceptedUrl = "https://alpha.fixture.test/clip.mp4"
        val discovery = AnimeStreamDiscovery {
            listOf(
                StremioStream("http://alpha.fixture.test/clip.mp4", "video/mp4", emptyMap()),
                StremioStream("https://alpha.fixture.test/readme.txt", "text/plain", emptyMap()),
                StremioStream(acceptedUrl, "video/mp4", emptyMap()),
            )
        }

        val result = runBlocking {
            authorized(discovery, addon(), manifest(), episode(), catalog)
        }

        assertEquals(1, result.eligibleAddons)
        assertEquals(listOf(acceptedUrl), result.sources.map { it.url })
        assertEquals("video/mp4", result.sources.single().mimeType)
        assertTrue(result.failures.isEmpty())
    }

    private fun fixture(
        addon: StremioAddon = addon(),
        manifest: StremioManifest = manifest().copy(catalogs = listOf(this.catalog)),
        identity: AnimeEpisodeIdentity = episode(),
        catalog: StremioCatalogDefinition = this.catalog,
        values: Map<String, String> = emptyMap(),
    ): Fixture {
        val source = AuthoritySource(addon, manifest, catalog, values, "instance", "profile", 1)
        val profile = AuthorizedProviderProfile(
            "profile", "provider", namespace, addon.id, "rights", "issuer",
            setOf("alpha.fixture.test"),
        )
        val snapshot = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
        val evidence = OwnerAuthorityEvidence(
            "issuer", "proof", addon.id, snapshot.sourceRevision, snapshot.configurationDigest,
            setOf(AuthorityOwnerPath(namespace, identity.rawType, identity.rawMetaId, identity.rawVideoId,
                addon.id, catalog.id, catalog.type, addon.id)),
            namespace, profile.mediaHosts, expiresAtMillis = now + 30_000,
            canonicalSnapshot = snapshot, issuedAtMillis = now, revocationGeneration = snapshot.revocationGeneration,
        )
        val accepted = AuthorityResolver(OwnerAuthorityEvidenceProvider { _, _ -> evidence }) { now }
            .resolve(source, identity) as OwnerPermission.Accepted
        return Fixture(source, snapshot, profile, accepted)
    }

    private inner class Fixture(
        var source: AuthoritySource,
        val snapshot: CanonicalProviderSnapshot,
        val profile: AuthorizedProviderProfile,
        val accepted: OwnerPermission.Accepted,
    ) {
        var clock = now
        val authority = requireNotNull(ScopedDiscoveryAuthority.create(accepted, snapshot, profile, { source }, { clock }))
    }

    private suspend fun authorized(
        discovery: AnimeStreamDiscovery, addon: StremioAddon, manifest: StremioManifest,
        identity: AnimeEpisodeIdentity, catalog: StremioCatalogDefinition,
        values: Map<String, String> = emptyMap(),
    ): StremioDiscovery {
        val declared = manifest.copy(catalogs = listOf(catalog))
        val fixture = fixture(addon, declared, identity, catalog, values)
        return requireNotNull(discovery.discoverScoped(
            fixture.authority, addon, declared, identity, catalog, values,
        )).discovery
    }

    @Test fun installedConfigurationAndCredentialsAloneNeverAuthorizeDiscovery() = runBlocking {
        var calls = 0
        val result = AnimeStreamDiscovery { calls++; emptyList() }
            .discover(addon(), manifest(), episode(), catalog, mapOf("token" to "fixture-secret"))
        assertEquals(0, calls)
        assertEquals(0, result.eligibleAddons)
        assertTrue(result.sources.isEmpty())
        assertEquals(listOf("OwnerRequired"), result.failures.map { it.message })
        assertEquals(null, PlaybackCandidateProviders.production())
    }

    @Test fun validLeaseBoundDiscoveryProducesCandidateWithoutGlobalGrant() = runBlocking {
        val f = fixture()
        val discovery = AnimeStreamDiscovery { listOf(StremioStream(
            "$namespace/clip.mp4", "video/mp4", emptyMap(),
        )) }
        val result = requireNotNull(discovery.discoverScoped(
            f.authority, f.source.addon, f.source.manifest, episode(), catalog,
        ))
        assertTrue(AnimePlaybackCandidateFactory { listOf("93.184.216.34") }
            .select(episode(), f.accepted.owner, result, now) is AnimeCandidateDecision.Single)
        assertEquals(null, PlaybackHostRegistry.authorizedHosts("stremio-anime", setOf("alpha.fixture.test")))
    }

    @Test fun unauthorizedOriginAndProviderIdentityNeverCallDiscovery() = runBlocking {
        val f = fixture()
        var calls = 0
        val discovery = AnimeStreamDiscovery { calls++; emptyList() }
        for (foreign in listOf(
            f.source.addon.copy(url = "https://foreign.fixture.test"),
            f.source.addon.copy(id = "foreign"),
        )) {
            assertEquals(null, discovery.discoverScoped(f.authority, foreign, f.source.manifest, episode(), catalog))
        }
        assertEquals(0, calls)
    }

    @Test fun mediaIdentityMismatchNeverCallsDiscovery() = runBlocking {
        val f = fixture()
        var calls = 0
        val discovery = AnimeStreamDiscovery { calls++; emptyList() }
        for (identity in listOf(episode(videoId = "kitsu:other"), episode().copy(rawMetaId = "kitsu:other"))) {
            assertEquals(null, discovery.discoverScoped(f.authority, f.source.addon, f.source.manifest, identity, catalog))
        }
        assertEquals(0, calls)
    }

    @Test fun staleConfigurationAndSourceRevisionNeverCallDiscovery() = runBlocking {
        val f = fixture()
        val original = f.source
        var calls = 0
        val discovery = AnimeStreamDiscovery { calls++; emptyList() }
        for (changed in listOf(
            original.copy(configurationValues = mapOf("token" to "changed")),
            original.copy(configurationGeneration = 2),
            original.copy(addon = original.addon.copy(version = "2")),
        )) {
            f.source = changed
            assertEquals(null, discovery.discoverScoped(f.authority, original.addon, original.manifest, episode(), catalog))
        }
        assertEquals(0, calls)
    }

    @Test fun expiredRevokedAndForgedLeaseNeverCallDiscovery() = runBlocking {
        var calls = 0
        val discovery = AnimeStreamDiscovery { calls++; emptyList() }
        val f = fixture()
        f.clock = f.accepted.lease.expiresAtMillis
        assertEquals(null, discovery.discoverScoped(f.authority, f.source.addon, f.source.manifest, episode(), catalog))
        f.clock = now
        PlaybackHostRegistry.revokeScope(f.accepted.lease.id, f.accepted.lease.ownerNonce, now)
        assertEquals(null, discovery.discoverScoped(f.authority, f.source.addon, f.source.manifest, episode(), catalog))
        assertEquals(null, ScopedDiscoveryAuthority.create(
            f.accepted.copy(lease = f.accepted.lease.copy(id = "forged")), f.snapshot, f.profile, { f.source }, { now },
        ))
        assertEquals(0, calls)
    }

    @Test fun revokeDuringDiscoveryDropsResultAndCannotLaunch() = runBlocking {
        val f = fixture()
        val discovery = AnimeStreamDiscovery {
            PlaybackHostRegistry.revokeScope(f.accepted.lease.id, f.accepted.lease.ownerNonce, now)
            listOf(StremioStream("$namespace/clip.mp4", "video/mp4", emptyMap()))
        }
        assertEquals(null, discovery.discoverScoped(f.authority, f.source.addon, f.source.manifest, episode(), catalog))
    }

    @Test fun bareReturnedUrlCannotReplaceDiscoveryProvenanceOrUseLegacyGrant() {
        val f = fixture()
        PlaybackHostRegistry.register("stremio-anime", setOf("alpha.fixture.test"))
        val bare = StremioDiscovery(emptyList(), emptyList(), 1)
        val factory = AnimePlaybackCandidateFactory { listOf("93.184.216.34") }
        assertEquals(AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED),
            factory.select(episode(), f.accepted.owner, bare, now))
    }

    @Test fun staleDiscoveryResultCannotCreateCandidateAfterConfigurationChanges() = runBlocking {
        val f = fixture()
        val result = requireNotNull(AnimeStreamDiscovery { listOf(StremioStream(
            "$namespace/clip.mp4", "video/mp4", emptyMap(),
        )) }.discoverScoped(f.authority, f.source.addon, f.source.manifest, episode(), catalog))
        f.source = f.source.copy(configurationGeneration = 2)
        assertEquals(AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED),
            AnimePlaybackCandidateFactory { listOf("93.184.216.34") }
                .select(episode(), f.accepted.owner, result, now))
    }

    @Test fun forgedCanonicalProviderIdentityAndRevisionAreRejected() {
        val f = fixture()
        for (forged in listOf(
            f.snapshot.copy(providerId = "forged-provider"),
            f.snapshot.copy(rightsRevision = "forged-rights"),
            f.snapshot.copy(sourceRevision = "forged-revision"),
            f.snapshot.copy(configurationDigest = "forged-configuration"),
        )) {
            assertEquals(null, ScopedDiscoveryAuthority.create(
                f.accepted, forged, f.profile, { f.source }, { now },
            ))
        }
    }

    private fun episode(
        rawType: String = "series",
        videoId: String = "kitsu:7442:2:7",
    ): AnimeEpisodeIdentity {
        val video = StremioMetaVideo(videoId, "Episode 7", 2, 7, null, null)
        val meta = StremioMeta("kitsu:7442", rawType, "Fixture series", videos = listOf(video))
        return requireNotNull(StremioIdentityMapper.animeEpisode(meta, video, namespace))
    }

    private fun addon(enabled: Boolean = true) = StremioAddon(
        url = namespace,
        id = "fixture.provider",
        name = "Fixture provider",
        version = "1",
        types = listOf("series", "anime"),
        resources = listOf("stream", "catalog", "meta"),
        idPrefixes = listOf("kitsu"),
        enabled = enabled,
    )

    private fun manifest(
        id: String = "fixture.provider",
        resources: List<String> = listOf("stream", "catalog", "meta"),
        resourceScopes: List<StremioResource> = listOf(
            StremioResource("stream", types = listOf("series"), idPrefixes = listOf("kitsu")),
            metaScope(),
        ),
    ) = StremioManifest(
        id = id,
        name = "Fixture provider",
        version = "1",
        types = listOf("series", "anime"),
        resources = resources,
        idPrefixes = listOf("kitsu"),
        resourceScopes = resourceScopes,
    )

    private fun metaScope() = StremioResource(
        "meta",
        types = listOf("series"),
        idPrefixes = listOf("kitsu"),
    )

    private data class BlockedCase(
        val name: String,
        val addon: StremioAddon,
        val manifest: StremioManifest,
        val identity: AnimeEpisodeIdentity,
        val expectedBlocker: String,
    )
}
