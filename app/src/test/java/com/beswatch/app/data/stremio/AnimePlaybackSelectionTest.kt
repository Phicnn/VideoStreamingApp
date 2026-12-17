package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.AnimePlaybackPayload
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSessionValidation
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.playback.ScopedCredentialGrant
import com.beswatch.app.data.playback.ScopedRequestRole
import com.beswatch.app.data.playback.ScopedTransportPolicy
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnimePlaybackSelectionTest {
    private val identity = AnimeEpisodeIdentity(
        "https://provider.fixture.test", "series", "meta:1", "video: 1/+",
    )
    private val media = "https://media.fixture.test/episode.mp4"

    @Before fun setUp() {
        PlaybackSessionStore.clear()
        PlaybackResolverRegistry.clear()
        PlaybackHostRegistry.clear()
    }

    @After fun tearDown() = setUp()

    @Test fun metadataWithoutOwnerOrExternalGrantCannotBecomeCandidate() {
        val discovery = discovery(media)
        assertEquals(
            AnimeCandidateFailure.OWNER_REQUIRED,
            (factory().select(identity, null, discovery) as AnimeCandidateDecision.Unavailable).reason,
        )
        val owner = owner()
        assertEquals(
            AnimeCandidateFailure.OWNER_REQUIRED,
            (factory().select(identity, owner, discovery) as AnimeCandidateDecision.Unavailable).reason,
        )
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun legacyGrantWithoutScopedProvenanceCannotDiscoverOrProduceCandidates() = runBlocking {
        val owner = owner()
        assertTrue(PlaybackHostRegistry.register(AnimePlaybackResolver.ID, owner.authorization.allHosts()))
        var discoveries = 0
        val unscoped = AnimeStreamDiscovery {
            discoveries++
            listOf(StremioStream(media, "video/mp4", emptyMap()))
        }.discover(addon, manifest, identity, catalog)
        assertEquals(0, discoveries)
        assertEquals(0, unscoped.eligibleAddons)
        assertTrue(unscoped.sources.isEmpty())
        assertEquals(listOf("OwnerRequired"), unscoped.failures.map { it.message })
        // Neither an unauthorized lookup nor caller-supplied URLs can yield a player candidate.
        listOf(unscoped, discovery(media)).forEach { found ->
            assertEquals(
                AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED),
                factory().select(identity, owner, found),
            )
        }
        assertEquals(0, discoveries)
    }

    @Test fun onlyScopedProvenanceProducesOneOrThreeTypedCandidates() = runBlocking {
        val fixture = ScopedFixture()
        assertNull(PlaybackHostRegistry.authorizedHosts(
            AnimePlaybackResolver.ID, fixture.owner.authorization.allHosts(),
        ))
        val one = fixture.select(listOf(source(media)))
        val candidate = (one as AnimeCandidateDecision.Single).candidate
        assertEquals(identity, candidate.anime?.identity)
        assertEquals(PlaybackSessionKind.ANIME, candidate.kind)
        assertEquals(PlaybackAuthorization.GRANTED, candidate.authorization)

        val three = fixture.select((1..4).map { source("https://media.fixture.test/episode-$it.mp4") })
        assertEquals(3, (three as AnimeCandidateDecision.Multiple).candidates.size)
        assertEquals(2, fixture.discoveries)
    }

    @Test fun providerMetadataCannotIntroduceOrOverrideCredentialsButCanAugmentProtocol() = runBlocking {
        val origin = "https://media.fixture.test"
        val names = setOf("X-Fixture-Owner", "X-Fixture-Provider", "X-Fixture-Shared")
        val fixture = ScopedFixture(
            headers = mapOf(
                "X-Fixture-Owner" to "owner-placeholder",
                "X-Fixture-Shared" to "owner-placeholder",
            ),
            grants = names.map {
                ScopedCredentialGrant(it, origin, ScopedRequestRole.MEDIA)
            }.toSet(),
        )
        val source = source(media).copy(headers = mapOf(
            "X-Fixture-Provider" to "provider-placeholder",
            "x-fixture-shared" to "provider-placeholder",
            "X-Fixture-Invalid" to "line1\r\nline2",
            "User-Agent" to "provider-protocol",
        ))
        val candidate = (fixture.select(listOf(source)) as AnimeCandidateDecision.Single).candidate

        assertEquals("owner-placeholder", candidate.headers["X-Fixture-Owner"])
        assertNull(candidate.headers["X-Fixture-Provider"])
        assertEquals("owner-placeholder", candidate.headers["X-Fixture-Shared"])
        assertNull(candidate.headers["X-Fixture-Invalid"])
        assertEquals("provider-protocol", candidate.headers["User-Agent"])
        // Same clock domain as the lease; forCandidate must not fall back to the wall clock here.
        val scope = requireNotNull(ScopedTransportPolicy.forCandidate(candidate, media) { fixture.now })
        assertEquals("owner-placeholder", scope.headers(candidate.headers, media, ScopedRequestRole.MEDIA)
            .entries.firstOrNull { it.key.equals("X-Fixture-Owner", true) }?.value)
        assertNull(scope.headers(candidate.headers, origin, ScopedRequestRole.REDIRECT)
            .entries.firstOrNull { it.key.equals("X-Fixture-Owner", true) })
    }

    @Test fun namespaceAndResolvedHostMismatchFailClosed() = runBlocking {
        val fixture = ScopedFixture()
        val found = fixture.discover(listOf(source(media)))
        assertTrue(factory().select(identity, fixture.owner, found, fixture.now) is AnimeCandidateDecision.Single)
        val foreign = fixture.owner.copy(authorization = fixture.owner.authorization.copy(
            providerNamespace = "https://other.fixture.test",
        ))
        assertTrue(factory().select(identity, foreign, found, fixture.now) is AnimeCandidateDecision.Unavailable)
        assertTrue(fixture.select(listOf(source("https://other.fixture.test/video.mp4")))
            is AnimeCandidateDecision.Unavailable)
    }

    @Test fun revocationDuringDnsPreventsCandidatePublicationAndPlayerLaunch() = runBlocking {
        assertRejectedDuringDns { fixture ->
            assertTrue(PlaybackHostRegistry.revokeScope(
                requireNotNull(fixture.owner.authorization.authorityLeaseId),
                requireNotNull(fixture.owner.authorization.authorityLeaseNonce),
                fixture.now,
            ))
        }
    }

    @Test fun expiryAtDeadlineDuringDnsPreventsCandidatePublicationAndPlayerLaunch() = runBlocking {
        assertRejectedDuringDns { it.now += 60_000 }
    }

    @Test fun namespaceInvalidationDuringDnsPreventsCandidatePublicationAndPlayerLaunch() = runBlocking {
        assertRejectedDuringDns {
            assertEquals(1, PlaybackHostRegistry.invalidateByNamespace(identity.providerNamespace))
        }
    }

    @Test fun configurationChangeDuringDnsPreventsCandidatePublicationAndPlayerLaunch() = runBlocking {
        assertRejectedDuringDns { fixture ->
            fixture.currentSource = fixture.source.copy(configurationValues = mapOf("region" to "changed"))
        }
    }

    @Test fun revisionChangeDuringDnsPreventsCandidatePublicationAndPlayerLaunch() = runBlocking {
        assertRejectedDuringDns { fixture ->
            fixture.currentSource = fixture.source.copy(configurationGeneration = 2)
        }
    }

    @Test fun sourceMutationDuringDnsPreventsCandidatePublicationAndPlayerLaunch() = runBlocking {
        assertRejectedDuringDns { fixture ->
            fixture.currentSource = fixture.source.copy(addon = addon.copy(enabled = false))
        }
    }

    @Test fun sourceRemovalDuringDnsPreventsCandidatePublicationAndPlayerLaunch() = runBlocking {
        assertRejectedDuringDns { it.currentSource = null }
    }

    @Test fun revocationDuringLaterSourceDnsCannotPublishEarlierCandidate() = runBlocking {
        assertRejectedDuringDns(sourceCount = 2, invalidateAt = 2) { fixture ->
            assertTrue(PlaybackHostRegistry.revokeScope(
                requireNotNull(fixture.owner.authorization.authorityLeaseId),
                requireNotNull(fixture.owner.authorization.authorityLeaseNonce),
                fixture.now,
            ))
        }
    }

    @Test fun unchangedAuthorityAfterDnsStillPublishesExpectedCandidateWithoutGlobalGrant() = runBlocking {
        val fixture = ScopedFixture()
        val found = fixture.discover(listOf(source(media)))
        val initialNow = fixture.now
        var resolutions = 0
        val decision = AnimePlaybackCandidateFactory { host ->
            assertEquals("media.fixture.test", host)
            assertTrue(found.valid(fixture.owner, identity))
            resolutions++
            fixture.now += 1
            listOf("93.184.216.34")
        }.select(identity, fixture.owner, found, initialNow)

        assertEquals(1, resolutions)
        val candidate = (decision as AnimeCandidateDecision.Single).candidate
        assertEquals(media, candidate.playerPageUrl)
        assertEquals("stremio:provider", candidate.sourceKey)
        assertEquals(identity, candidate.anime?.identity)
        assertEquals(PlaybackSessionKind.ANIME, candidate.kind)
        assertEquals(PlaybackAuthorization.GRANTED, candidate.authorization)
        assertEquals(fixture.owner.authorization.authorityLeaseId, candidate.authorityLeaseId)
        assertEquals(fixture.owner.authorization.authorityLeaseNonce, candidate.authorityLeaseNonce)
        assertEquals(fixture.owner.authorization.authoritySourceRevision, candidate.authoritySourceRevision)
        assertEquals(fixture.owner.authorization.authorityConfigurationDigest, candidate.authorityConfigurationDigest)
        assertNull(PlaybackHostRegistry.authorizedHosts(
            AnimePlaybackResolver.ID, fixture.owner.authorization.allHosts(),
        ))
        assertNull(PlaybackCandidateProviders.production())
    }

    private suspend fun assertRejectedDuringDns(
        sourceCount: Int = 1,
        invalidateAt: Int = 1,
        invalidate: (ScopedFixture) -> Unit,
    ) {
        val fixture = ScopedFixture()
        val found = fixture.discover((1..sourceCount).map {
            source("https://media.fixture.test/episode-$it.mp4")
        })
        val initialNow = fixture.now
        var resolutions = 0
        assertTrue(found.valid(fixture.owner, identity))
        val decision = AnimePlaybackCandidateFactory {
            assertTrue(found.valid(fixture.owner, identity))
            resolutions++
            if (resolutions == invalidateAt) invalidate(fixture)
            listOf("93.184.216.34")
        }.select(identity, fixture.owner, found, initialNow)

        assertEquals(invalidateAt, resolutions)
        assertFalse(found.valid(fixture.owner, identity))
        assertEquals(AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED), decision)
        assertNull(PlaybackHostRegistry.authorizedHosts(
            AnimePlaybackResolver.ID, fixture.owner.authorization.allHosts(),
        ))
        val application = RuntimeEnvironment.getApplication()
        assertNull(shadowOf(application).nextStartedActivity)
        assertFalse(StremioPlaybackSupport.launchAnime(application, decision, "Episode"))
        assertNull(shadowOf(application).nextStartedActivity)
        assertNull(PlaybackHostRegistry.authorizedHosts(
            AnimePlaybackResolver.ID, fixture.owner.authorization.allHosts(),
        ))
        assertNull(PlaybackCandidateProviders.production())
        assertEquals(1, fixture.discoveries)
    }

    @Test fun resolverDoesNoSecondLookupAndRequiresEveryTypedAssociation() = runBlocking {
        val now = System.currentTimeMillis()
        val fixture = ScopedFixture(now = now)
        val candidate = (fixture.select(listOf(source(media))) as AnimeCandidateDecision.Single).candidate
        assertEquals(1, fixture.discoveries)
        val resolved = AnimePlaybackResolver().resolve(candidate)
        assertEquals(media, resolved.uri)
        assertTrue(resolved.subtitles.isEmpty())
        assertEquals(1, fixture.discoveries)

        val sessionId = PlaybackSessionStore.create(
            candidates = listOf(candidate), resolverId = AnimePlaybackResolver.ID,
            tmdbKey = "", title = "Episode", nowMillis = now,
            kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(identity),
        )
        assertEquals(PlaybackSessionValidation.VALID,
            PlaybackSessionValidator.validate(requireNotNull(PlaybackSessionStore.get(sessionId, now + 1)), now + 1))
        assertEquals(sessionId, PlaybackSessionStore.get(sessionId, now + 2)?.id)
        assertNull(PlaybackSessionStore.get(sessionId, now + 60_000))

        val mismatched = candidate.copy(anime = AnimePlaybackPayload(identity.copy(rawVideoId = "other")))
        val bad = runCatching {
            PlaybackSessionStore.create(
                listOf(mismatched), AnimePlaybackResolver.ID, "", "Episode", nowMillis = now,
                kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(identity),
            )
        }
        assertTrue(bad.isFailure)
        assertEquals(1, fixture.discoveries)
    }

    private val catalog = StremioCatalogDefinition("fixture-catalog", identity.rawType, "Fixture")
    private val addon = StremioAddon(
        url = identity.providerNamespace, id = "provider", name = "Provider", version = "1",
        types = listOf(identity.rawType), resources = listOf("catalog", "meta", "stream"),
        idPrefixes = emptyList(),
    )
    private val manifest = StremioManifest(
        id = addon.id, name = addon.name, version = addon.version, types = addon.types,
        resources = addon.resources, idPrefixes = addon.idPrefixes,
        resourceScopes = addon.resources.map { StremioResource(it, addon.types, addon.idPrefixes) },
        catalogs = listOf(catalog),
    )

    private inner class ScopedFixture(
        headers: Map<String, String> = emptyMap(),
        grants: Set<ScopedCredentialGrant> = emptySet(),
        var now: Long = System.currentTimeMillis(),
    ) {
        val source = AuthoritySource(addon, manifest, catalog, emptyMap(), "fixture-instance", "fixture-profile", 1)
        var currentSource: AuthoritySource? = source
        private val profile = AuthorizedProviderProfile(
            "fixture-profile", "fixture-provider", identity.providerNamespace, addon.id,
            "fixture-rights", "fixture-issuer", setOf("media.fixture.test"),
        )
        private val snapshot = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
        private val evidence = OwnerAuthorityEvidence(
            opaqueIssuer = profile.issuerId, proofReference = "fixture-proof", ownerInput = addon.id,
            sourceRevision = snapshot.sourceRevision, configurationDigest = snapshot.configurationDigest,
            authorityOwner = setOf(AuthorityOwnerPath(
                identity.providerNamespace, identity.rawType, identity.rawMetaId, identity.rawVideoId,
                addon.id, catalog.id, catalog.type, addon.id,
            )),
            discoveryOrigin = identity.providerNamespace, mediaHosts = profile.mediaHosts,
            expiresAtMillis = now + 60_000, canonicalSnapshot = snapshot,
            issuedAtMillis = now, revocationGeneration = snapshot.revocationGeneration,
        )
        private val accepted = (AuthorityResolver({ _, _ -> evidence }, { now })
            .resolve(source, identity) as OwnerPermission.Accepted).let {
            // Trusted owner baseline is attached before issuing provenance, never after discovery.
            it.copy(owner = it.owner.copy(authorization = it.owner.authorization.copy(
                headers = headers, credentialGrants = grants,
            )))
        }
        val owner = accepted.owner
        private val authority = requireNotNull(ScopedDiscoveryAuthority.create(
            accepted, snapshot, profile, { currentSource }, { now },
        ))
        var discoveries = 0
            private set

        suspend fun discover(sources: List<StremioSource>): ScopedAnimeDiscovery =
            requireNotNull(AnimeStreamDiscovery {
                discoveries++
                sources.map { StremioStream(it.url, it.mimeType, it.headers) }
            }.discoverScoped(authority, addon, manifest, identity, catalog))

        suspend fun select(sources: List<StremioSource>): AnimeCandidateDecision =
            factory().select(identity, owner, discover(sources), now)
    }

    private fun owner() = AnimePlaybackOwner(AnimeOwnerAuthorization(
        providerNamespace = identity.providerNamespace,
        mediaHosts = setOf("media.fixture.test"),
    ))

    private fun factory() = AnimePlaybackCandidateFactory { listOf("93.184.216.34") }

    private fun discovery(url: String) = StremioDiscovery(listOf(source(url)), emptyList(), 1)

    private fun source(url: String) = StremioSource(
        addonId = "provider", addonName = "Provider", addonUrl = identity.providerNamespace,
        url = url, title = "Episode", description = null, quality = null,
        mimeType = "video/mp4", headers = emptyMap(), host = url.substringAfter("://").substringBefore('/'),
    )

}
