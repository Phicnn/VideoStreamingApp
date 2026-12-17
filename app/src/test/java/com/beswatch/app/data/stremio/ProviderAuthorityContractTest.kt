package com.beswatch.app.data.stremio

import android.content.Context
import com.beswatch.app.data.playback.AnimePlaybackPayload
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.playback.ScopedHostRole
import com.beswatch.app.data.playback.ScopedCredentialGrant
import com.beswatch.app.data.playback.ScopedRequestRole
import com.beswatch.app.ui.stremio.AnimeEpisodeSelectionController
import com.beswatch.app.ui.stremio.AnimeSourceBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.security.MessageDigest

/** Synthetic caller attestations only; no real provider ownership, endpoint, or activation. */
@RunWith(RobolectricTestRunner::class)
class ProviderAuthorityContractTest {
    private val catalog = StremioCatalogDefinition(
        id = "catalog", type = TYPE, name = "Fixture",
        extras = listOf(StremioCatalogExtra("search", isRequired = true)),
    )
    private val addon = StremioAddon(
        url = NAMESPACE, id = ADDON_ID, name = "Fixture", version = "1",
        types = listOf(TYPE), resources = listOf("catalog", "meta", "stream"),
        idPrefixes = listOf("provider:"),
    )
    private val manifest = StremioManifest(
        id = addon.id, name = addon.name, version = addon.version,
        types = addon.types, resources = addon.resources, idPrefixes = addon.idPrefixes,
        resourceScopes = addon.resources.map {
            StremioResource(it, listOf(TYPE), listOf("provider:"))
        },
        catalogs = listOf(catalog),
    )
    private val source = AuthoritySource(
        addon, manifest, catalog, mapOf("search" to "fixture"), "fixture-instance", "fixture-profile", 1,
    )
    private val profile = AuthorizedProviderProfile(
        "fixture-profile", "fixture-provider", NAMESPACE, ADDON_ID, "fixture-rights", "fixture-owner-actor",
        setOf(MEDIA_HOST), setOf(REDIRECT_HOST), setOf(SEGMENT_HOST), setOf(KEY_HOST),
    )
    private val identity = AnimeEpisodeIdentity(NAMESPACE, TYPE, META_ID, VIDEO_ID)
    private val video = StremioMetaVideo(VIDEO_ID, "Fixture", 1, 1, null, null)

    @Before fun reset() {
        PlaybackHostRegistry.clear()
        PlaybackSessionStore.clear()
        preferences().edit().clear().commit()
    }

    @After fun cleanup() = reset()

    @Test fun absentOrMalformedCallerProofCannotAcquireScopeOrLegacyGrant() {
        assertEquals(OwnerPermission.OwnerRequired, resolve(source, identity, null))
        val valid = evidence(source, identity)
        listOf(
            valid.copy(opaqueIssuer = " "), valid.copy(proofReference = ""),
            valid.copy(ownerInput = "different-owner"), valid.copy(authorityOwner = emptySet()),
            valid.copy(authorityOwner = setOf(valid.authorityOwner.single().copy(rawVideoId = "wrong"))),
        ).forEach { assertEquals(OwnerPermission.Rejected, resolve(source, identity, it)) }
        assertNull(PlaybackHostRegistry.authorizedHosts(AnimePlaybackResolver.ID, setOf(MEDIA_HOST)))
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun exactIdentitySourceAndConfigurationAreMandatory() {
        val valid = evidence(source, identity)
        listOf(
            source to identity.copy(rawMetaId = "provider:other"),
            source to identity.copy(rawVideoId = "provider:other:episode"),
            source to identity.copy(providerNamespace = "https://other.fixture.test"),
            source.copy(addon = addon.copy(enabled = false)) to identity,
            source.copy(addon = addon.copy(version = "2")) to identity,
            source.copy(configurationValues = mapOf("search" to "changed")) to identity,
            source.copy(catalog = catalog.copy(id = "other")) to identity,
        ).forEach { (current, selected) ->
            assertEquals(OwnerPermission.Rejected, resolve(current, selected, valid))
        }
        assertEquals(OwnerPermission.Rejected,
            resolve(source, identity, valid.copy(configurationDigest = "stale")))
        assertEquals(OwnerPermission.Rejected,
            resolve(source, identity, valid.copy(sourceRevision = "stale")))
        assertEquals(OwnerPermission.Rejected,
            resolve(source, identity, valid.copy(expiresAtMillis = NOW)))
    }

    @Test fun acceptedLeaseSeparatesDiscoveryMediaRedirectSegmentAndKeyHosts() = runBlocking {
        val accepted = accepted()
        val authorization = accepted.owner.authorization
        assertEquals(identity, accepted.lease.identity)
        assertEquals(NAMESPACE, accepted.context.discoveryOrigin)
        assertEquals(accepted.lease.id, authorization.authorityLeaseId)
        assertEquals(accepted.lease.ownerNonce, authorization.authorityLeaseNonce)
        assertNotNull(PlaybackHostRegistry.scopedLease(
            accepted.lease.id, accepted.lease.ownerNonce, NOW,
        ))
        // No legacy global Anime grant is needed or created.
        assertNull(PlaybackHostRegistry.authorizedHosts(
            AnimePlaybackResolver.ID, authorization.allHosts(),
        ))
        assertEquals(setOf(REDIRECT_HOST), scopedHosts(
            accepted, setOf(REDIRECT_HOST), ScopedHostRole.REDIRECT,
        ))
        assertNull(scopedHosts(accepted, setOf(REDIRECT_HOST), ScopedHostRole.MEDIA))
        assertNull(scopedHosts(accepted, setOf(PROVIDER_HOST), ScopedHostRole.MEDIA))
        assertEquals(setOf(SEGMENT_HOST), scopedHosts(
            accepted, setOf(SEGMENT_HOST), ScopedHostRole.SEGMENT,
        ))
        assertEquals(setOf(KEY_HOST), scopedHosts(accepted, setOf(KEY_HOST), ScopedHostRole.KEY))

        val selected = factory().select(identity, accepted.owner, scopedDiscovery(accepted, MEDIA_URL), NOW)
        assertTrue(selected is AnimeCandidateDecision.Single)
        assertTrue(factory().select(
            identity, accepted.owner, scopedDiscovery(accepted, DISCOVERY_AS_MEDIA), NOW,
        ) is AnimeCandidateDecision.Unavailable)
        assertTrue(factory().select(
            identity, accepted.owner, scopedDiscovery(accepted, REDIRECT_AS_MEDIA), NOW,
        ) is AnimeCandidateDecision.Unavailable)
    }

    @Test fun nonceExpiryRevocationAndRolesAreRevalidatedForSessionAndResolver() = runBlocking {
        val accepted = accepted()
        val candidate = selectedCandidate(accepted)
        assertTrue(PlaybackSessionValidator.candidateScopeValid(candidate, identity, NOW))
        assertFalse(PlaybackSessionValidator.candidateScopeValid(
            candidate.copy(authorityLeaseNonce = "wrong"), identity, NOW,
        ))
        assertFalse(PlaybackSessionValidator.candidateScopeValid(
            candidate.copy(playerPageUrl = REDIRECT_AS_MEDIA), identity, NOW,
        ))
        assertFalse(PlaybackSessionValidator.candidateScopeValid(
            candidate.copy(authorityConfigurationDigest = null), identity, NOW,
        ))
        val id = PlaybackSessionStore.create(
            listOf(candidate), AnimePlaybackResolver.ID, "", "Fixture", NOW,
            kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(identity),
        )
        assertNotNull(PlaybackSessionStore.get(id, NOW + 1))
        assertEquals(MEDIA_URL, AnimePlaybackResolver().resolveAt(candidate, NOW + 1).uri)
        assertFalse(PlaybackHostRegistry.revokeScope(accepted.lease.id, "wrong", NOW + 1))
        assertTrue(PlaybackHostRegistry.revokeScope(
            accepted.lease.id, accepted.lease.ownerNonce, NOW + 2,
        ))
        assertNull(PlaybackSessionStore.get(id, NOW + 3))
        assertTrue(runCatching { AnimePlaybackResolver().resolveAt(candidate, NOW + 3) }.isFailure)

        val expiring = accepted(expiresAtMillis = NOW + 1_000)
        assertFalse(PlaybackSessionValidator.candidateScopeValid(
            selectedCandidate(expiring), identity, NOW + 1_000,
        ))
    }

    @Test fun namespaceInvalidationAndBoundedRetentionPreserveUnrelatedLegacyGrants() {
        assertTrue(PlaybackHostRegistry.register("unrelated-fixture", setOf(LEGACY_HOST)))
        val first = accepted()
        assertEquals(0, PlaybackHostRegistry.invalidateByNamespace("https://other.fixture.test"))
        assertEquals(1, PlaybackHostRegistry.invalidateByNamespace(NAMESPACE))
        assertNull(PlaybackHostRegistry.scopedLease(first.lease.id, first.lease.ownerNonce, NOW))
        assertEquals(setOf(LEGACY_HOST), PlaybackHostRegistry.authorizedHosts(
            "unrelated-fixture", setOf(LEGACY_HOST),
        ))

        val leases = (1..9).map { accepted().lease }
        // Expired/revoked entries are cleaned and at most eight live scoped leases are retained.
        assertNull(PlaybackHostRegistry.scopedLease(
            leases.first().id, leases.first().ownerNonce, NOW,
        ))
        assertNotNull(PlaybackHostRegistry.scopedLease(
            leases.last().id, leases.last().ownerNonce, NOW,
        ))
        assertEquals(setOf(LEGACY_HOST), PlaybackHostRegistry.authorizedHosts(
            "unrelated-fixture", setOf(LEGACY_HOST),
        ))
    }

    @Test fun rejectingPolicyReturnsOwnerRequiredBeforeLegacyFallbackOrDiscovery() = runBlocking {
        var discoveries = 0
        var legacyCalls = 0
        val controller = AnimeEpisodeSelectionController(
            ownerProvider = { legacyCalls++; accepted().owner },
            ioDispatcher = Dispatchers.Unconfined,
            discover = { _, _ -> discoveries++; discovery(MEDIA_URL) },
        )
        controller.setOwnerAuthorityPolicy { _, _ -> OwnerPermission.Rejected }
        val result = controller.selectEpisode(binding(), video)
        assertEquals(
            AnimeCandidateFailure.OWNER_REQUIRED,
            (result?.decision as AnimeCandidateDecision.Unavailable).reason,
        )
        assertEquals(0, legacyCalls)
        assertEquals(0, discoveries)
    }

    @Test fun explicitTrustedCallerReachesDiscoveryAndTypedSessionWithoutRediscovery() = runBlocking {
        val testNow = System.currentTimeMillis()
        var discoveries = 0
        val expectedIdentity = identity.copy(seasonNumber = 1, episodeNumber = 1)
        val selected = requireNotNull(StremioIdentityMapper.animeEpisode(binding().meta, video, NAMESPACE))
        assertEquals(expectedIdentity, selected)
        // The controller's bare-discovery API cannot carry scoped provenance. Exercise the
        // actual trusted composition instead of smuggling authority through its metadata seam.
        val accepted = accepted(testNow + 30_000, selected, testNow)
        assertEquals(0, discoveries)
        val found = scopedDiscovery(accepted, MEDIA_URL, testNow) { discoveries++ }
        val decision = factory().select(selected, accepted.owner, found, testNow)
        assertTrue(decision is AnimeCandidateDecision.Single)
        val candidate = (decision as AnimeCandidateDecision.Single).candidate
        assertTrue(PlaybackSessionValidator.candidateScopeValid(candidate, selected, testNow))
        assertEquals(selected, PlaybackHostRegistry.scopedLease(
            requireNotNull(candidate.authorityLeaseId),
            requireNotNull(candidate.authorityLeaseNonce),
            testNow,
        )?.identity)
        assertEquals(1, discoveries)
        val id = PlaybackSessionStore.create(
            listOf(candidate), AnimePlaybackResolver.ID, "", "Fixture", testNow,
            kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(selected),
        )
        val stored = PlaybackSessionStore.get(id, testNow + 1)
        assertNotNull(stored)
        assertEquals(PlaybackSessionKind.ANIME, stored?.kind)
        assertEquals(AnimePlaybackPayload(selected), stored?.anime)
        assertEquals(listOf(candidate), stored?.candidates)
        assertEquals(MEDIA_URL, AnimePlaybackResolver().resolveAt(candidate, testNow + 1).uri)
        assertEquals(1, discoveries)
    }

    @Test fun legacyTrustedControllerCannotPromoteUnscopedDiscoveryToPlayerCandidate() = runBlocking {
        val testNow = System.currentTimeMillis()
        var discoveries = 0
        val streams = AnimeStreamDiscovery {
            discoveries++
            listOf(StremioStream(MEDIA_URL, "video/mp4", emptyMap()))
        }
        assertTrue(PlaybackHostRegistry.register(AnimePlaybackResolver.ID, setOf(MEDIA_HOST)))
        val controller = AnimeEpisodeSelectionController(
            ioDispatcher = Dispatchers.Unconfined,
            discover = { binding, selected ->
                streams.discover(binding.addon, binding.manifest, selected, binding.catalog, binding.values)
            },
            candidates = { selected, owner, found -> factory().select(selected, owner, found, testNow) },
        )
        controller.setOwnerAuthorityPolicy(AuthorityResolver(
            { _, selected -> evidence(source, selected, testNow + 30_000) }, { testNow },
        ))
        val selection = requireNotNull(controller.selectEpisode(binding(), video))
        assertEquals(identity.copy(seasonNumber = 1, episodeNumber = 1), selection.identity)
        assertEquals(
            AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED), selection.decision,
        )
        assertEquals(0, discoveries)
    }
    @Test fun transientScopedCredentialValueIsNeverPersistedWithProviderRecords() = runBlocking {
        val preferences = preferences()
        val store = StremioAddonStore(preferences)
        assertTrue(store.addOrReplace(addon))
        val base = accepted()
        val syntheticSecret = "synthetic-e3-transient-credential"
        val owner = base.owner.copy(authorization = base.owner.authorization.copy(
            headers = mapOf("Provider-Credential" to syntheticSecret),
            credentialGrants = setOf(ScopedCredentialGrant(
                "Provider-Credential", "https://$MEDIA_HOST", ScopedRequestRole.MEDIA,
            )),
        ))
        val permission = base.copy(owner = owner)
        val snapshot = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
        val authority = requireNotNull(ScopedDiscoveryAuthority.create(
            permission, snapshot, profile, { source }, { NOW },
        ))
        val found = requireNotNull(AnimeStreamDiscovery {
            listOf(StremioStream(MEDIA_URL, "video/mp4", emptyMap()))
        }.discoverScoped(authority, addon, manifest, identity, catalog, source.configurationValues))
        val decision = factory().select(identity, owner, found, NOW)
        val candidate = (decision as AnimeCandidateDecision.Single).candidate
        assertTrue(candidate.headers["Provider-Credential"] == syntheticSecret)
        assertFalse(preferences.all.values.joinToString().contains(syntheticSecret))
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun storeNotifiesOnlyAfterSuccessfulActualMutationWithoutPersistingLeaseData() {
        val accepted = accepted()
        val store = StremioAddonStore(preferences())
        val notifications = mutableListOf<Set<String>>()
        store.onOwnerScopeInvalidated { namespaces ->
            notifications += namespaces
            namespaces.forEach(PlaybackHostRegistry::invalidateByNamespace)
        }
        assertTrue(store.addOrReplace(addon))
        assertEquals(listOf(setOf(NAMESPACE)), notifications)
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, NOW))
        assertTrue(store.addOrReplace(addon))
        assertTrue(store.remove("https://absent.fixture.test"))
        assertEquals(1, notifications.size)
        assertTrue(store.setEnabled(NAMESPACE, false))
        assertEquals(2, notifications.size)
        assertTrue(store.setEnabled(NAMESPACE, false))
        assertEquals(2, notifications.size)
        assertTrue(store.remove(NAMESPACE))
        assertTrue(store.remove(NAMESPACE))
        assertEquals(3, notifications.size)
        val stored = preferences().getString("addons_json", null).orEmpty()
        assertFalse(stored.contains(accepted.lease.id))
        assertFalse(stored.contains(accepted.lease.ownerNonce))
        store.onOwnerScopeInvalidated(null)
    }

    private fun accepted(
        expiresAtMillis: Long = NOW + 30_000,
        selected: AnimeEpisodeIdentity = identity,
        nowMillis: Long = NOW,
    ): OwnerPermission.Accepted {
        val snapshot = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
        val canonicalEvidence = evidence(source, selected, expiresAtMillis).copy(
            sourceRevision = snapshot.sourceRevision,
            configurationDigest = snapshot.configurationDigest,
            canonicalSnapshot = snapshot,
            issuedAtMillis = nowMillis,
            revocationGeneration = snapshot.revocationGeneration,
        )
        return AuthorityResolver({ _, _ -> canonicalEvidence }, { nowMillis })
            .resolve(source, selected) as OwnerPermission.Accepted
    }

    private fun resolve(
        source: AuthoritySource,
        identity: AnimeEpisodeIdentity,
        evidence: OwnerAuthorityEvidence?,
    ): OwnerPermission = AuthorityResolver({ _, _ -> evidence }, { NOW }).resolve(source, identity)

    /** Expected fixture fingerprints are computed independently from production private helpers. */
    private fun evidence(
        source: AuthoritySource,
        identity: AnimeEpisodeIdentity,
        expiresAtMillis: Long = NOW + 30_000,
    ): OwnerAuthorityEvidence {
        val revision = sourceRevision(source)
        return OwnerAuthorityEvidence(
            opaqueIssuer = "fixture-owner-actor", proofReference = "opaque-fixture-reference",
            ownerInput = source.addon.id, sourceRevision = revision,
            configurationDigest = configurationDigest(source, revision),
            authorityOwner = setOf(AuthorityOwnerPath(
                identity.providerNamespace, identity.rawType, identity.rawMetaId, identity.rawVideoId,
                source.addon.id, source.catalog.id, source.catalog.type, source.addon.id,
            )),
            discoveryOrigin = source.addon.url,
            mediaHosts = setOf(MEDIA_HOST), redirectHosts = setOf(REDIRECT_HOST),
            segmentHosts = setOf(SEGMENT_HOST), keyHosts = setOf(KEY_HOST),
            expiresAtMillis = expiresAtMillis,
        )
    }

    private fun sourceRevision(source: AuthoritySource) = digest(buildList {
        with(source.addon) {
            fields(url, id, version, enabled.toString())
            types.forEach { add(it.length.toString()); add(it) }
            resources.forEach { add(it.length.toString()); add(it) }
            idPrefixes.forEach { add(it.length.toString()); add(it) }
        }
    })

    private fun configurationDigest(source: AuthoritySource, revision: String) = digest(buildList {
        fields(revision, source.manifest.id, source.manifest.version)
        source.manifest.resourceScopes.forEach {
            field(it.name)
            it.types.orEmpty().forEach { item -> add(item.length.toString()); add(item) }
            it.idPrefixes.orEmpty().forEach { item -> add(item.length.toString()); add(item) }
        }
        fields(source.catalog.id, source.catalog.type)
        source.catalog.extras.forEach { field(it.name, isRequired = it.isRequired) }
        source.configurationValues.toSortedMap().forEach { (key, value) -> fields(key, value) }
    })

    private fun MutableList<String>.fields(vararg values: String) = values.forEach { value ->
        add(value.length.toString())
        add(value)
    }
    private fun MutableList<String>.field(value: String, isRequired: Boolean? = null) {
        add(value.length.toString())
        add(value)
        if (isRequired != null) {
            val required = isRequired.toString()
            add(required.length.toString())
            add(required)
        }
    }
    private fun digest(fields: List<String>) = MessageDigest.getInstance("SHA-256")
        .digest(fields.joinToString("|").toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private suspend fun selectedCandidate(owner: OwnerPermission.Accepted) = (factory().select(
        identity, owner.owner, scopedDiscovery(owner, MEDIA_URL), NOW,
    ) as AnimeCandidateDecision.Single).candidate

    private suspend fun scopedDiscovery(
        owner: OwnerPermission.Accepted,
        url: String,
        nowMillis: Long = NOW,
        onLookup: () -> Unit = {},
    ): ScopedAnimeDiscovery {
        val snapshot = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
        val authority = requireNotNull(ScopedDiscoveryAuthority.create(
            owner, snapshot, profile, { source }, { nowMillis },
        ))
        return requireNotNull(AnimeStreamDiscovery {
            onLookup()
            listOf(StremioStream(url, "video/mp4", emptyMap()))
        }.discoverScoped(
            authority, addon, manifest, owner.lease.identity, catalog, source.configurationValues,
        ))
    }

    private fun scopedHosts(
        owner: OwnerPermission.Accepted,
        hosts: Set<String>,
        role: ScopedHostRole,
    ) = with(owner.lease) {
        PlaybackHostRegistry.authorizedScopedHosts(
            AnimePlaybackResolver.ID, id, identity, sourceRevision,
            requireNotNull(configurationDigest), ownerNonce, hosts, role, NOW,
        )
    }

    private fun factory() = AnimePlaybackCandidateFactory { listOf("93.184.216.34") }

    private fun discovery(url: String) = StremioDiscovery(
        sources = listOf(StremioSource(
            addonId = ADDON_ID, addonName = "Fixture", addonUrl = NAMESPACE, url = url,
            title = null, description = null, quality = null, mimeType = "video/mp4",
            headers = emptyMap(), host = java.net.URI(url).host,
        )),
        failures = emptyList(), eligibleAddons = 1,
    )

    private fun binding() = AnimeSourceBinding(
        addon, NAMESPACE, manifest, catalog, source.configurationValues,
        StremioMeta(META_ID, TYPE, "Fixture", videos = listOf(video)),
    )

    private fun preferences() = RuntimeEnvironment.getApplication()
        .getSharedPreferences("provider_authority_contract_test", Context.MODE_PRIVATE)

    private companion object {
        const val NAMESPACE = "https://provider.fixture.test"
        const val ADDON_ID = "provider.fixture"
        const val TYPE = "anime"
        const val META_ID = "provider:metadata"
        const val VIDEO_ID = "provider:episode"
        const val PROVIDER_HOST = "provider.fixture.test"
        const val MEDIA_HOST = "media.fixture.test"
        const val REDIRECT_HOST = "redirect.fixture.test"
        const val SEGMENT_HOST = "segments.fixture.test"
        const val KEY_HOST = "keys.fixture.test"
        const val LEGACY_HOST = "legacy.fixture.test"
        const val MEDIA_URL = "https://media.fixture.test/episode.mp4"
        const val DISCOVERY_AS_MEDIA = "https://provider.fixture.test/episode.mp4"
        const val REDIRECT_AS_MEDIA = "https://redirect.fixture.test/episode.mp4"
        const val NOW = 1_000_000L
    }
}
