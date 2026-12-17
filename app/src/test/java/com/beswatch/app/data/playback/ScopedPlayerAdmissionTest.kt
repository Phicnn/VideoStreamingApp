package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import com.beswatch.app.data.stremio.AnimePlaybackResolver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Synthetic process-local authority only; no network, production activation or real-media claim. */
class ScopedPlayerAdmissionTest {
    private val identity = AnimeEpisodeIdentity(
        "https://provider.fixture.test", "anime", "provider:meta", "provider:video",
    )
    private val hosts = setOf("media.fixture.test", "redirect.fixture.test")
    private val lease = ScopedAuthorityLease(
        id = "lease", ownerNonce = "nonce", identity = identity, sourceRevision = "revision",
        configurationDigest = "digest", discoveryOrigin = identity.providerNamespace,
        mediaHosts = setOf("media.fixture.test"), redirectHosts = setOf("redirect.fixture.test"),
        expiresAtMillis = NOW + 30_000,
    )

    @Before fun setup() {
        PlaybackHostRegistry.clear()
        PlaybackSessionStore.clear()
        assertTrue(PlaybackHostRegistry.registerScope(lease, NOW))
    }

    @After fun cleanup() {
        PlaybackHostRegistry.clear()
        PlaybackSessionStore.clear()
    }

    @Test fun validScopedCandidateReturnsExactlyRequestedHosts() {
        assertEquals(hosts, admit())
        assertEquals(setOf("media.fixture.test"), admit(requested = setOf("media.fixture.test")))
    }

    @Test fun validCandidateNeedsZeroGlobalAnimeGrants() {
        assertNull(PlaybackHostRegistry.authorizedHosts(ANIME, hosts))
        assertEquals(hosts, admit())
        assertNull(PlaybackHostRegistry.authorizedHosts(ANIME, hosts))
    }

    @Test fun missingLeaseIsRejected() {
        assertNull(admit(candidate().copy(authorityLeaseId = null)))
    }

    @Test fun forgedLeaseIsRejected() {
        assertNull(admit(candidate().copy(authorityLeaseId = "forged")))
    }

    @Test fun expiryBoundaryIsExclusive() {
        assertEquals(hosts, admit(now = lease.expiresAtMillis - 1))
        assertNull(admit(now = lease.expiresAtMillis))
        assertNull(admit(now = lease.expiresAtMillis + 1))
    }

    @Test fun revokedLeaseIsRejected() {
        assertTrue(PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce, NOW))
        assertNull(admit())
    }

    @Test fun providerNamespaceMismatchIsRejected() {
        assertNull(admit(candidate().copy(anime = AnimePlaybackPayload(
            identity.copy(providerNamespace = "https://foreign.fixture.test"),
        ))))
    }

    @Test fun sourceRevisionMismatchIsRejected() {
        assertNull(admit(candidate().copy(authoritySourceRevision = "other")))
    }

    @Test fun configurationDigestMismatchIsRejected() {
        assertNull(admit(candidate().copy(authorityConfigurationDigest = "other")))
    }

    @Test fun crossProviderLeaseReuseIsRejectedEvenWithMatchingOtherReferences() {
        val foreign = lease.copy(
            id = "foreign-lease", ownerNonce = "foreign-nonce",
            identity = identity.copy(providerNamespace = "https://foreign.fixture.test"),
            discoveryOrigin = "https://foreign.fixture.test",
        )
        assertTrue(PlaybackHostRegistry.registerScope(foreign, NOW))
        assertNull(admit(candidate().copy(
            authorityLeaseId = foreign.id, authorityLeaseNonce = foreign.ownerNonce,
        )))
    }

    @Test fun crossMediaLeaseReuseIsRejected() {
        listOf(
            identity.copy(rawType = "series"),
            identity.copy(rawMetaId = "provider:other-meta"),
            identity.copy(rawVideoId = "provider:other-video"),
        ).forEach { other ->
            assertNull(admit(candidate().copy(anime = AnimePlaybackPayload(other))))
        }
    }

    @Test fun unauthorizedResolvedHostRejectsEntireRequestedSet() {
        assertNull(admit(requested = hosts + "foreign.fixture.test"))
    }

    @Test fun eachMissingOrBlankScopeReferenceIsRejected() {
        val original = candidate()
        for (missing in listOf(null, "", " ")) {
            listOf(
                original.copy(authorityLeaseId = missing),
                original.copy(authorityLeaseNonce = missing),
                original.copy(authoritySourceRevision = missing),
                original.copy(authorityConfigurationDigest = missing),
            ).forEach { assertNull(admit(it)) }
        }
    }

    @Test fun allNullAnimeScopeCannotBypassEvenThoughLegacyValidatorAllowsIt() {
        val unscoped = unscoped()
        assertTrue(PlaybackSessionValidator.candidateScopeValid(unscoped, identity, NOW))
        assertNull(admit(unscoped))
    }

    @Test fun failedScopedVerificationCannotFallBackToLegacyAuthorization() {
        assertTrue(PlaybackHostRegistry.register(ANIME, hosts))
        assertEquals(hosts, PlaybackHostRegistry.authorizedHosts(ANIME, hosts))
        assertNull(admit(candidate().copy(authorityLeaseNonce = "forged")))
        assertNull(admit(unscoped()))
    }

    @Test fun scopedVerificationNeverPopulatesGlobalGrants() {
        repeat(3) { assertEquals(hosts, admit()) }
        assertNull(admit(requested = hosts + "foreign.fixture.test"))
        hosts.forEach { assertNull(PlaybackHostRegistry.authorizedHosts(ANIME, setOf(it))) }
        assertNull(PlaybackHostRegistry.authorizedHosts(ANIME, setOf("foreign.fixture.test")))
    }

    @Test fun legacyFilmContractIsUnchanged() = assertLegacyContract(PlaybackSubject.Movie(42))

    @Test fun legacySeriesContractIsUnchanged() =
        assertLegacyContract(PlaybackSubject.SeriesEpisode(42, 1, 2))

    @Test fun productionCandidateProviderRemainsUnavailable() {
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun namespaceInvalidationBeforePlayerAcceptanceRejectsPreviouslyResolvedCandidate() = runBlocking {
        val selected = candidate()
        assertNotNull(AnimePlaybackResolver().resolveAt(selected, NOW))
        assertEquals(1, PlaybackHostRegistry.invalidateByNamespace(identity.providerNamespace))
        assertNull(admit(selected))
    }

    @Test fun duplicateSessionsAndStaleCandidateSnapshotsCannotBypassRevalidation() {
        val selected = candidate()
        val ids = (1..2).map {
            PlaybackSessionStore.create(
                listOf(selected), ANIME, "", "Fixture", NOW,
                kind = PlaybackSessionKind.ANIME, anime = selected.anime,
            )
        }
        val snapshots = ids.map { requireNotNull(PlaybackSessionStore.get(it, NOW)) }
        snapshots.forEach { assertEquals(hosts, admit(it.candidates.single())) }
        assertTrue(PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce, NOW))
        ids.forEach { assertNull(PlaybackSessionStore.get(it, NOW)) }
        snapshots.forEach { assertNull(admit(it.candidates.single())) }
    }

    @Test fun wrongResolverMissingIdentityAndLegacyKindAreRejected() {
        assertNull(ScopedPlayerAdmission.authorizedHosts(candidate(), "foreign", hosts, NOW))
        assertNull(admit(candidate().copy(resolverId = "foreign")))
        assertNull(admit(candidate().copy(anime = null)))
        assertNull(admit(candidate().copy(kind = PlaybackSessionKind.LEGACY)))
    }

    @Test fun forgedNonceIsRejected() {
        assertNull(admit(candidate().copy(authorityLeaseNonce = "foreign-nonce")))
    }

    @Test fun requestedHostsAreNormalizedWithoutDroppingUnauthorizedValues() {
        assertEquals(hosts, admit(requested = setOf(" MEDIA.FIXTURE.TEST ", "REDIRECT.FIXTURE.TEST")))
        listOf("", "*", "*.fixture.test", "https://media.fixture.test", "bad host").forEach {
            assertNull(admit(requested = hosts + it))
        }
        assertNull(admit(requested = emptySet()))
    }

    @Test fun directMediaMustPassExistingCandidateScopeValidation() {
        // A redirect-only host is not a media host, even though it is in the lease's host union.
        assertNull(admit(candidate().copy(playerPageUrl = "https://redirect.fixture.test/video.mp4")))
        assertNull(admit(candidate().copy(playerPageUrl = "not a URI")))
        assertNull(admit(candidate().copy(allowedHosts = hosts + "foreign.fixture.test")))
    }

    @Test fun exceptionsFailClosed() {
        val throwingHosts = object : AbstractSet<String>() {
            override val size: Int get() = throw IllegalStateException("fixture")
            override fun iterator(): Iterator<String> = throw IllegalStateException("fixture")
        }
        assertNull(admit(requested = throwingHosts))
        assertNull(admit(candidate().copy(allowedHosts = throwingHosts)))
    }

    private fun assertLegacyContract(subject: PlaybackSubject) {
        val legacy = candidate().copy(
            kind = PlaybackSessionKind.LEGACY, anime = null, subject = subject,
            resolverId = "legacy", tmdbKey = subject.libraryKey,
            authorityLeaseId = null, authorityLeaseNonce = null,
            authoritySourceRevision = null, authorityConfigurationDigest = null,
        )
        assertNull(PlaybackHostRegistry.authorizedHosts("legacy", hosts))
        assertTrue(PlaybackHostRegistry.register("legacy", hosts))
        val id = PlaybackSessionStore.create(
            listOf(legacy), "legacy", subject.libraryKey, "Legacy", NOW, subject = subject,
        )
        assertEquals(subject, PlaybackSessionStore.get(id, NOW)?.subject)
        assertEquals(hosts, PlaybackHostRegistry.authorizedHosts("legacy", hosts))
        assertNull(PlaybackHostRegistry.authorizedHosts("legacy", hosts + "foreign.fixture.test"))
        assertNull(admit(legacy))
        assertFalse(PlaybackHostRegistry.validScope(
            lease.id, lease.ownerNonce, identity, "foreign", "digest", NOW,
        ))
    }

    private fun unscoped() = candidate().copy(
        authorityLeaseId = null, authorityLeaseNonce = null,
        authoritySourceRevision = null, authorityConfigurationDigest = null,
    )

    private fun candidate() = PlaybackCandidate(
        candidateId = "candidate", sourceKey = "fixture", tmdbKey = "",
        pageUrl = "https://media.fixture.test/episode.mp4",
        playerPageUrl = "https://media.fixture.test/episode.mp4",
        capability = PlaybackCapability.DIRECT_MP4, resolverId = ANIME,
        authorization = PlaybackAuthorization.GRANTED, allowedHosts = hosts,
        kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(identity),
        authorityLeaseId = lease.id, authorityLeaseNonce = lease.ownerNonce,
        authoritySourceRevision = lease.sourceRevision,
        authorityConfigurationDigest = lease.configurationDigest,
    )

    private fun admit(
        selected: PlaybackCandidate = candidate(),
        requested: Set<String> = hosts,
        now: Long = NOW,
    ) = ScopedPlayerAdmission.authorizedHosts(selected, ANIME, requested, now)

    private companion object {
        const val NOW = 1_000_000L
        const val ANIME = PlaybackSessionValidator.ANIME_RESOLVER_ID
    }
}
