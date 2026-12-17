package com.beswatch.app.data.stremio

import android.content.Context
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.ui.stremio.AnimeEpisodeSelectionController
import com.beswatch.app.ui.stremio.AnimeSourceBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import com.beswatch.app.data.catalog.AndroidAtomicRenameShadow
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidAtomicRenameShadow::class])
class ProviderAuthorizationRepositoryTest {
    private lateinit var f: AuthorizationFixture

    @Before fun setup() {
        PlaybackHostRegistry.clear()
        f = AuthorizationFixture()
    }

    @Test fun missingConsentYieldsNoEvidence() {
        f.trust()
        assertNull(f.evidence())
    }

    @Test fun consentIsNotEntitlement() {
        f.consent()
        assertNull(f.evidence())
        assertEquals(OwnerPermission.OwnerRequired, f.resolve())
    }

    @Test fun missingOrUntrustedIssuerEvidenceIsRejected() {
        f.consent()
        f.trust()
        f.entitlement = f.entitlement!!.copy(issuerId = "manifest-claimed-issuer")
        assertNull(f.evidence())
        f.entitlement = null
        assertNull(f.evidence())
    }

    @Test fun publicProductionRepositoryCannotPromoteConsentOrManifestClaims() {
        f.consent()
        f.trust()
        val production = ProviderAuthorizationRepository(RuntimeEnvironment.getApplication())
        assertNull(production.evidenceFor(f.source, f.identity))
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun exactProviderNamespaceProfileInstanceAndAddonAreMandatory() {
        f.authorize()
        listOf(
            f.source.copy(profileId = "foreign"),
            f.source.copy(sourceInstanceId = "foreign-instance"),
            f.source.copy(addon = f.addon.copy(url = "https://foreign.fixture.test")),
            f.source.copy(addon = f.addon.copy(id = "foreign")),
        ).forEach { assertNull(f.repository.evidenceFor(it, f.identity)) }
        assertNull(f.repository.evidenceFor(f.source, f.identity.copy(providerNamespace = "https://foreign.fixture.test")))
        assertNotNull(f.evidence())
    }

    @Test fun configurationGenerationAndValueChangesInvalidateAcceptedLease() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        val changed = f.source.copy(configurationGeneration = 2)
        assertNull(f.repository.evidenceFor(changed, f.identity))
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
        assertNull(f.evidence()) // Change-and-revert does not revive the old proof.
        assertFalse(f.repository.isCurrent(f.source, f.identity, f.savedEvidence!!))
    }

    @Test fun configurationValuesAreBoundEvenWhenGenerationIsUnchanged() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertNull(f.repository.evidenceFor(f.source.copy(configurationValues = mapOf("search" to "changed")), f.identity))
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
    }

    @Test fun manifestIdOrVersionMismatchFailsClosed() {
        f.authorize()
        listOf(f.manifest.copy(id = "substituted"), f.manifest.copy(version = "2")).forEach {
            assertNull(f.repository.evidenceFor(f.source.copy(manifest = it), f.identity))
        }
    }

    @Test fun disableFromAnotherStoreRevokesAndReenableDoesNotResurrect() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertTrue(StremioAddonStore(f.preferences).setEnabled(f.addon.url, false))
        assertNull(f.evidence())
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
        assertTrue(StremioAddonStore(f.preferences).setEnabled(f.addon.url, true))
        assertNull(f.evidence())
    }

    @Test fun removalRevokesAcrossRepositoryAndStoreInstances() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertTrue(StremioAddonStore(f.preferences).remove(f.addon.url))
        assertNull(f.evidence())
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
        assertTrue(f.addons.addOrReplace(f.addon))
        assertNull(f.evidence())
    }

    @Test fun replacementRevokesOldProofIncludingReplacementAndRevert() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertTrue(StremioAddonStore(f.preferences).addOrReplace(f.addon.copy(version = "2")))
        assertNull(f.evidence())
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
        assertTrue(f.addons.addOrReplace(f.addon))
        assertNull(f.evidence())
    }

    @Test fun consentRevokeIsPersistentAndProcessWide() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertTrue(ProviderAuthorizationStore(f.file).revoke(f.instance, f.profile.profileId, f.now + 1))
        assertNull(f.evidence())
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
        assertFalse(f.repository.isCurrent(f.source, f.identity, f.savedEvidence!!))
        assertNull(ProviderAuthorizationStore(f.file).activeConsent(f.instance, f.profile.profileId, f.now + 2))
    }

    @Test fun unrelatedProviderMutationPreservesEvidenceAndScopedLease() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        val other = f.addon.copy(url = "https://unrelated.fixture.test", id = "unrelated")
        assertTrue(StremioAddonStore(f.preferences).addOrReplace(other))
        assertTrue(StremioAddonStore(f.preferences).setEnabled(other.url, false))
        assertTrue(StremioAddonStore(f.preferences).remove(other.url))
        assertNotNull(f.evidence())
        assertNotNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
    }

    @Test fun failedAndNoOpMutationsPreserveEvidence() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertFalse(f.addons.addOrReplace(f.addon.copy(url = "http://invalid.fixture.test")))
        assertFalse(f.addons.setEnabled("https://absent.fixture.test", false))
        assertTrue(f.addons.addOrReplace(f.addon))
        assertTrue(f.addons.setEnabled(f.addon.url, true))
        assertTrue(f.addons.remove("https://absent.fixture.test"))
        assertNotNull(f.evidence())
        assertNotNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
    }

    @Test fun corruptPersistenceStopsPreviouslyAcceptedEvidence() {
        f.authorize()
        f.file.writeText("""{"version":1,"records":[{}]}""")
        assertNull(f.evidence())
        assertFalse(f.repository.isCurrent(f.source, f.identity, f.savedEvidence!!))
    }

    @Test fun restartKeepsOnlyConsentNeverTransientEntitlement() {
        f.authorize()
        assertTrue(f.resolve() is OwnerPermission.Accepted)
        // Fresh composition has an empty trusted cache, as after process death.
        val restarted = ProviderAuthorizationRepository(
            f.addons, ProviderAuthorizationStore(f.file), listOf(f.profile),
            TrustedProviderEvidenceSource { _, _ -> null }, { f.now }, { f.elapsed },
        )
        PlaybackHostRegistry.clear()
        assertNotNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now))
        assertNull(restarted.evidenceFor(f.source, f.identity))
        assertEquals(OwnerPermission.OwnerRequired, AuthorityResolver(restarted) { f.now }.resolve(f.source, f.identity))
        val stored = f.file.readText()
        listOf("lease", "nonce", "stream", "https:", "credential", "search").forEach {
            assertFalse(stored.contains(it))
        }
    }

    @Test fun expiredFutureOverlongAndStaleEvidenceIsRejected() {
        f.authorize()
        val original = f.entitlement!!
        listOf(
            original.copy(expiresAtMillis = f.now),
            original.copy(issuedAtMillis = f.now + 1),
            original.copy(expiresAtMillis = f.now + 60_001),
            original.copy(issuedAtMillis = f.now - 60_000),
        ).forEach { f.entitlement = it; assertNull(f.evidence()) }
        f.entitlement = original
        f.now += 30_000
        assertNull(f.evidence())
    }

    @Test fun withdrawnTrustedEvidenceAndWrongMediaCannotBeReplayed() {
        f.authorize()
        f.entitlement = f.entitlement!!.copy(identity = f.identity.copy(rawVideoId = "provider:other"))
        assertNull(f.evidence())
        assertFalse(f.repository.isCurrent(f.source, f.identity, f.savedEvidence!!))
        f.entitlement = null
        assertNull(f.evidence())
    }

    @Test fun forgedCanonicalProviderIdentityCannotBeTrustedByRepository() {
        f.authorize()
        val original = f.entitlement!!
        listOf(
            original.snapshot.copy(providerId = "manifest-claimed-provider"),
            original.snapshot.copy(sourceInstanceId = "other-instance"),
            original.snapshot.copy(rightsRevision = "unreviewed-rights"),
        ).forEach {
            f.entitlement = original.copy(snapshot = it)
            assertNull(f.evidence())
        }
    }

    @Test fun revisionMismatchInAnotherRepositoryInvalidatesProcessWide() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        val another = ProviderAuthorizationRepository(
            f.addons, f.consents, listOf(f.profile), TrustedProviderEvidenceSource { _, _ -> f.entitlement },
            { f.now }, { f.elapsed },
        )
        assertNull(another.evidenceFor(f.source.copy(configurationGeneration = 2), f.identity))
        assertNull(f.evidence())
        assertNull(PlaybackHostRegistry.scopedLease(accepted.lease.id, accepted.lease.ownerNonce, f.now))
    }

    @Test fun mutationWhileReadingTrustedCacheCannotReturnStaleEvidenceOrMintLease() {
        f.authorize()
        val racing = ProviderAuthorizationRepository(
            f.addons, f.consents, listOf(f.profile), TrustedProviderEvidenceSource { _, _ ->
                check(StremioAddonStore(f.preferences).setEnabled(f.addon.url, false))
                f.entitlement
            }, { f.now }, { f.elapsed },
        )
        assertNull(racing.evidenceFor(f.source, f.identity))
        assertFalse(AuthorityResolver(racing) { f.now }.resolve(f.source, f.identity) is OwnerPermission.Accepted)
    }

    @Test fun consentRevokeWhileReadingTrustedCacheCannotReturnStaleEvidence() {
        f.authorize()
        val racing = ProviderAuthorizationRepository(
            f.addons, f.consents, listOf(f.profile), TrustedProviderEvidenceSource { _, _ ->
                check(ProviderAuthorizationStore(f.file).revoke(f.instance, f.profile.profileId, f.now))
                f.entitlement
            }, { f.now }, { f.elapsed },
        )
        assertNull(racing.evidenceFor(f.source, f.identity))
        assertNull(f.evidence())
    }

    @Test fun monotonicDeadlinePreventsWallClockRollbackRenewal() {
        f.authorize()
        f.elapsed += 30_000
        f.now += 1 // Wall clock did not advance with elapsed time.
        assertNull(f.evidence())
    }

    @Test fun acceptedAuthorityHasOnlyExactReviewedScopedHosts() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertEquals(setOf("media.fixture.test"), accepted.lease.mediaHosts)
        assertEquals(setOf("redirect.fixture.test"), accepted.lease.redirectHosts)
        assertNull(PlaybackHostRegistry.authorizedHosts(AnimePlaybackResolver.ID, setOf("media.fixture.test")))
        assertFalse(accepted.lease.allHosts().contains("other.fixture.test"))
        assertTrue(runCatching {
            (accepted.lease.mediaHosts as MutableSet<String>).add("other.fixture.test")
        }.isFailure)
        assertTrue(runCatching {
            (accepted.context.configurationValues as MutableMap<String, String>)["search"] = "changed"
        }.isFailure)
    }

    @Test fun profileRejectsWildcardAndUrlHostGrants() {
        listOf("*", "*.fixture.test", "https://media.fixture.test", "media.fixture.test/path").forEach {
            assertTrue(runCatching { f.profile(setOf(it)) }.isFailure)
        }
    }

    @Test fun missingAuthorityNeverDiscoversOrCreatesLaunchableSelection() = runBlocking {
        var discoveries = 0
        val controller = AnimeEpisodeSelectionController(
            ioDispatcher = Dispatchers.Unconfined,
            discover = { _, _ -> discoveries++; error("Unauthorized discovery") },
        )
        val video = StremioMetaVideo(f.identity.rawVideoId, "Fixture", null, null, null, null)
        val binding = AnimeSourceBinding(
            f.addon, f.addon.url, f.manifest, f.catalog, f.source.configurationValues,
            StremioMeta(f.identity.rawMetaId, "anime", "Fixture", videos = listOf(video)),
        )
        f.consent() // Still no entitlement.
        controller.setOwnerAuthorityPolicy(AuthorityResolver(f.repository) { f.now })
        assertEquals(AnimeCandidateFailure.OWNER_REQUIRED,
            (controller.selectEpisode(binding, video)?.decision as AnimeCandidateDecision.Unavailable).reason)
        val default = AnimeEpisodeSelectionController(
            ioDispatcher = Dispatchers.Unconfined,
            discover = { _, _ -> discoveries++; error("Default unauthorized discovery") },
        )
        assertEquals(AnimeCandidateFailure.OWNER_REQUIRED,
            (default.selectEpisode(binding, video)?.decision as AnimeCandidateDecision.Unavailable).reason)
        assertEquals(0, discoveries)
        assertNull(PlaybackCandidateProviders.production())
    }
}

/** Shared synthetic fixtures only: no real provider, rights, sockets or production activation. */
internal class AuthorizationFixture {
    val context: Context = RuntimeEnvironment.getApplication()
    val instance = "fixture-instance-${sequence.incrementAndGet()}"
    val preferences = context.getSharedPreferences(instance, Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    val addons = StremioAddonStore(preferences)
    val file = File(context.noBackupFilesDir, "$instance.json")
    val consents = ProviderAuthorizationStore(file)
    val catalog = StremioCatalogDefinition("catalog", "anime", "Fixture", listOf(StremioCatalogExtra("search")))
    val addon = StremioAddon(
        "https://authorization.fixture.test", "fixture.addon", "Fixture", "1",
        listOf("anime"), listOf("catalog", "meta", "stream"), listOf("provider:"),
    )
    val manifest = StremioManifest(
        addon.id, addon.name, addon.version, addon.types, addon.resources, addon.idPrefixes,
        addon.resources.map { StremioResource(it) }, listOf(catalog),
    )
    val profile = profile()
    val source = AuthoritySource(addon, manifest, catalog, mapOf("search" to "fixture"), instance, profile.profileId, 1)
    val identity = AnimeEpisodeIdentity(addon.url, "anime", "provider:meta", "provider:episode")
    var now = 1_000_000L
    var elapsed = 5_000L
    var entitlement: TrustedProviderEntitlement? = null
    var savedEvidence: OwnerAuthorityEvidence? = null
    val repository = ProviderAuthorizationRepository(
        addons, consents, listOf(profile), TrustedProviderEvidenceSource { _, _ -> entitlement }, { now }, { elapsed },
    )

    init {
        file.delete()
        check(addons.addOrReplace(addon))
    }

    fun profile(hosts: Set<String> = setOf("media.fixture.test")) = AuthorizedProviderProfile(
        "fixture-profile", "fixture-provider", addon.url, addon.id, "rights-v1", "reviewed-issuer",
        hosts, setOf("redirect.fixture.test"),
    )

    fun snapshot() = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
    fun record() = ProviderConsentRecord(
        instance, profile.profileId, snapshot().scopeFor(identity), profile.rightsRevision, 1,
        now - 10, now + 120_000, "reviewed-rights-reference",
    )
    fun consent() { check(consents.saveConsent(record())) }
    fun trust() {
        entitlement = TrustedProviderEntitlement(
            snapshot(), identity, profile.issuerId, "reviewed-rights-reference", now, now + 30_000,
        )
    }
    fun authorize() {
        consent()
        trust()
        savedEvidence = requireNotNull(evidence())
    }
    fun evidence() = repository.evidenceFor(source, identity)
    fun resolve() = AuthorityResolver(repository) { now }.resolve(source, identity)

    private companion object { val sequence = AtomicInteger() }
}
