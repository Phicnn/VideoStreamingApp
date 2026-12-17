package com.beswatch.app.data.playback

import androidx.media3.datasource.DataSpec
import android.content.Context
import com.beswatch.app.data.stremio.*
import com.beswatch.app.player.PolicyDataSourceFactory
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 001F: real contracts with deterministic response fixtures; never decoded-media evidence. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ReferencePlaybackCompositionTest {
    private val handles = mutableListOf<ReferencePlaybackComposition>()
    private fun installed(f: ReferencePlaybackFixture = ReferencePlaybackFixture()) =
        requireNotNull(f.install()).also { handles += it }

    @After fun cleanup() {
        handles.forEach { it.close() }
        PlaybackSessionStore.clear()
        PlaybackResolverRegistry.clear()
        PlaybackHostRegistry.clear()
    }

    @Test fun explicitProgrammaticEntryNeverInstallsSourceConsentOrDatabaseState() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("stremio_addons", Context.MODE_PRIVATE)
        val before = preferences.all.toMap()
        val databases = context.databaseList().toSet()
        fun privateFiles() = context.noBackupFilesDir.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(context.noBackupFilesDir).path to it.readBytes().toList() }
        val files = privateFiles()
        val reference = requireNotNull(ReferencePlaybackComposition.installForInternalValidation())
            .also { handles += it }
        assertEquals(ReferencePlaybackComposition.IDENTITY, reference.permission.lease.identity)
        assertNotNull(PlaybackHostRegistry.scopedLease(reference.permission.lease.id,
            reference.permission.lease.ownerNonce))
        reference.close()
        assertNull(PlaybackHostRegistry.scopedLease(reference.permission.lease.id,
            reference.permission.lease.ownerNonce))
        assertEquals(before, preferences.all)
        assertEquals(databases, context.databaseList().toSet())
        assertEquals(files, privateFiles())
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun referenceAuthorizationDiscoveryCandidateAndTypedSessionUseRealContracts() = runBlocking {
        val f = ReferencePlaybackFixture()
        val reference = installed(f)
        val permission = reference.permission
        assertEquals(ReferencePlaybackComposition.IDENTITY, permission.lease.identity)
        assertEquals(reference.snapshot.sourceRevision, permission.lease.sourceRevision)
        assertEquals(reference.snapshot.configurationDigest, permission.lease.configurationDigest)
        assertEquals(ReferencePlaybackComposition.NAMESPACE, permission.context.providerNamespace)
        assertEquals(setOf("samplelib.com"), permission.lease.mediaHosts)
        assertTrue(permission.lease.redirectHosts.isEmpty())
        assertTrue(permission.lease.segmentHosts.isEmpty())
        assertTrue(permission.lease.keyHosts.isEmpty())
        val id = requireNotNull(reference.prepareSession())
        val session = requireNotNull(PlaybackSessionStore.get(id, f.now))
        val candidate = session.candidates.single()
        assertEquals(PlaybackSessionKind.ANIME, session.kind)
        assertEquals(ReferencePlaybackComposition.IDENTITY, session.anime?.identity)
        assertEquals(session.anime, candidate.anime)
        assertNull(session.subject)
        assertEquals("", session.tmdbKey)
        assertEquals(0L, session.startPositionMillis)
        assertNull(candidate.anime?.identity?.seasonNumber)
        assertNull(candidate.anime?.identity?.episodeNumber)
        assertEquals("ref-6d58c7b1-9e42-4a03-b826-71ac5d209f60", candidate.anime?.identity?.rawVideoId)
        assertEquals(permission.lease.id, candidate.authorityLeaseId)
        assertEquals(permission.lease.ownerNonce, candidate.authorityLeaseNonce)
        assertEquals(reference.snapshot.sourceRevision, candidate.authoritySourceRevision)
        assertEquals(reference.snapshot.configurationDigest, candidate.authorityConfigurationDigest)
        assertEquals(ReferencePlaybackComposition.MEDIA_URL, candidate.playerPageUrl)
        assertEquals(listOf(ScopedRequestRole.MEDIA), f.roles)
        assertEquals("bytes=0-0", f.requests.single().sent["Range"])
        assertEquals(0, f.requests.single().streams)
        assertTrue(f.requests.single().disconnected)
        assertEquals(0, f.legacyCalls)
        assertEquals(candidate.allowedHosts, ScopedPlayerAdmission.authorizedHosts(
            candidate, session.resolverId, candidate.allowedHosts, f.now,
        ))
        assertEquals(ReferencePlaybackComposition.MEDIA_URL,
            AnimePlaybackResolver().resolveAt(candidate, f.now).uri)
        assertNull(reference.prepareSession())
        assertEquals(1, f.requests.size)
        assertNull(PlaybackCandidateProviders.production())
        assertNull(PlaybackHostRegistry.authorizedHosts(session.resolverId, candidate.allowedHosts))
    }

    @Test fun missingOrInvalidConsentCannotCreateAuthorityOrReachMedia() {
        val f = ReferencePlaybackFixture()
        val alterations: List<(ProviderConsentRecord) -> ProviderConsentRecord?> = listOf(
            { null }, { it.copy(scope = "foreign") }, { it.copy(profileId = "foreign") },
            { it.copy(sourceInstanceId = "foreign") }, { it.copy(policyRevision = "old") },
            { it.copy(configurationGeneration = 2) }, { it.copy(rightsReference = "other") },
            { it.copy(expiresAtMillis = f.now) }, { it.copy(revokedAtMillis = f.now) },
        )
        alterations.forEach { assertNull(f.install(consent = it)) }
        assertTrue(f.requests.isEmpty())
        assertNull(PlaybackHostRegistry.authorizedHosts(AnimePlaybackResolver.ID, setOf("samplelib.com")))
    }

    @Test fun missingOrInvalidEntitlementCannotBeReplacedByMetadata() {
        val f = ReferencePlaybackFixture()
        val alterations: List<(TrustedProviderEntitlement) -> TrustedProviderEntitlement?> = listOf(
            { null }, { it.copy(issuerId = "samplelib-pretend-issuer") },
            { it.copy(rightsReference = "unreviewed") }, { it.copy(expiresAtMillis = f.now) },
            { it.copy(issuedAtMillis = f.now + 1) },
            { it.copy(identity = it.identity.copy(rawMetaId = "commercial-anime")) },
            { it.copy(identity = it.identity.copy(rawVideoId = "title-derived")) },
            { it.copy(snapshot = it.snapshot.copy(configurationGeneration = 2)) },
            { it.copy(snapshot = it.snapshot.copy(configurationDigest = "stale")) },
        )
        alterations.forEach { assertNull(f.install(entitlement = it)) }
        assertTrue(f.requests.isEmpty())
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun revisionDriftBeforeDiscoveryAndDuringResponseFailsClosed() = runBlocking {
        val f = ReferencePlaybackFixture()
        var changed = false
        val reference = requireNotNull(f.install(source = {
            if (changed) it.copy(configurationGeneration = 2) else it
        })).also { handles += it }
        changed = true
        assertNull(reference.prepareSession())
        assertTrue(f.requests.isEmpty())
        val g = ReferencePlaybackFixture()
        var changedDuring = false
        val other = requireNotNull(g.install(source = {
            if (changedDuring) it.copy(configurationValues = mapOf("new" to "value")) else it
        })).also { handles += it }
        g.responding = { changedDuring = true }
        assertNull(other.prepareSession())
        assertEquals(1, g.requests.size)
        assertTrue(g.requests.single().disconnected)
    }

    @Test fun discoveryCannotFollowRedirectEvenToSameHostOrWidenDestinationAuthority() = runBlocking {
        for (target in listOf(
            "https://samplelib.com/mp4/other.mp4", "https://foreign.test/video.mp4",
            "http://samplelib.com/video.mp4", "https://samplelib.com:8443/video.mp4",
            "https://127.0.0.1/video.mp4",
        )) {
            val f = ReferencePlaybackFixture().apply { status = 302; location = target }
            assertNull(installed(f).prepareSession())
            assertEquals(1, f.requests.size)
            assertTrue(f.requests.all { it.disconnected })
            assertEquals(0, f.legacyCalls)
        }
    }

    @Test fun unsafeDnsInvalidMimeAndHttpFailuresDoNotPublishSession() = runBlocking {
        for (addresses in listOf(emptyList(), listOf("127.0.0.1"), listOf("82.25.115.72", "10.0.0.1"))) {
            val f = ReferencePlaybackFixture().apply { this.addresses = addresses }
            assertNull(installed(f).prepareSession())
            assertTrue(f.requests.isEmpty())
        }
        for ((status, mime) in listOf(200 to "text/html", 206 to "application/json", 403 to "video/mp4")) {
            val f = ReferencePlaybackFixture().apply { this.status = status; this.mime = mime }
            assertNull(installed(f).prepareSession())
            assertTrue(f.requests.single().disconnected)
        }
    }

    @Test fun actualPolicyDataSourceUsesScopedEngineAndRejectsWrongIdentityOriginAndRole() = runBlocking {
        val f = ReferencePlaybackFixture()
        val reference = installed(f)
        val session = requireNotNull(PlaybackSessionStore.get(requireNotNull(reference.prepareSession()), f.now))
        val candidate = session.candidates.single()
        val scope = requireNotNull(ScopedTransportPolicy.forCandidate(candidate,
            ReferencePlaybackComposition.MEDIA_URL) { f.now })
        assertEquals(ScopedRequestRole.MEDIA, scope.playerRole(ReferencePlaybackComposition.MEDIA_URL))
        assertFalse(scope.allows(ReferencePlaybackComposition.MEDIA_URL, ScopedRequestRole.DISCOVERY))
        assertFalse(scope.allows(ReferencePlaybackComposition.MEDIA_URL, ScopedRequestRole.KEY))
        assertFalse(scope.allows("https://samplelib.com:8443/video.mp4", ScopedRequestRole.MEDIA))
        assertFalse(scope.allows("https://foreign.test/video.mp4", ScopedRequestRole.MEDIA))
        assertNull(ScopedPlayerAdmission.authorizedHosts(candidate.copy(anime = AnimePlaybackPayload(
            ReferencePlaybackComposition.IDENTITY.copy(rawVideoId = "foreign"),
        )), session.resolverId, candidate.allowedHosts, f.now))
        assertNull(ScopedPlayerAdmission.authorizedHosts(candidate.copy(authoritySourceRevision = "stale"),
            session.resolverId, candidate.allowedHosts, f.now))
        val factory = PolicyDataSourceFactory(candidate.allowedHosts, candidate.headers, { f.addresses }, scope)
            .also { it.scopedConnections = f.opener }
        val dataSource = factory.createDataSource()
        assertEquals("PolicyDataSource", dataSource.javaClass.simpleName)
        assertEquals(8L, dataSource.open(DataSpec.Builder().setUri(ReferencePlaybackComposition.MEDIA_URL).build()))
        assertEquals(8, dataSource.read(ByteArray(8), 0, 8))
        reference.close()
        assertTrue(f.requests.last().disconnected)
        assertTrue(runCatching { dataSource.read(ByteArray(1), 0, 1) }.isFailure)
        dataSource.close()
        dataSource.close()
        assertEquals(0, f.legacyCalls)
        assertNull(PlaybackSessionStore.get(session.id, f.now))
    }

    @Test fun revokedAndExpiredReferencesCannotBePreparedOrReissued() = runBlocking {
        val f = ReferencePlaybackFixture()
        val reference = installed(f)
        reference.close()
        reference.close()
        assertNull(reference.prepareSession())
        assertTrue(f.requests.isEmpty())
        val expired = installed(f)
        f.now += 60_000
        f.elapsed += 60_000
        assertNull(expired.prepareSession())
        assertNull(PlaybackHostRegistry.scopedLease(expired.permission.lease.id,
            expired.permission.lease.ownerNonce, f.now))
        assertTrue(f.requests.isEmpty())
    }

    @Test fun referenceRevocationCancelsInFlightBoundedDiscoveryWithoutPublishingSession() = runBlocking {
        val f = ReferencePlaybackFixture()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        f.responding = { entered.countDown(); check(release.await(5, TimeUnit.SECONDS)) }
        f.onDisconnect = { release.countDown() }
        val reference = installed(f)
        val pending = async(Dispatchers.Default) { runCatching { reference.prepareSession() } }
        try {
            assertTrue("Reference did not enter bounded discovery", entered.await(5, TimeUnit.SECONDS))
            reference.close()
            val result = withTimeout(5_000) { pending.await() }
            assertTrue(result.isFailure || result.getOrNull() == null)
            assertTrue(f.requests.single().disconnected)
            assertEquals(0L, release.count)
            assertEquals(0, f.legacyCalls)
            assertNull(PlaybackHostRegistry.scopedLease(reference.permission.lease.id,
                reference.permission.lease.ownerNonce, f.now))
            assertNull(reference.prepareSession())
        } finally {
            reference.close()
            release.countDown()
        }
    }
}
