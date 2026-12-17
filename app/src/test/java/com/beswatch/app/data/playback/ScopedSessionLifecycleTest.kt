package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.Closeable

/** Controlled contract scheduling, not a decoder, real socket, or real-time latency measurement. */
class ScopedSessionLifecycleTest {
    private var wall = 10_000L
    private var elapsed = 100L
    private val tasks = mutableListOf<Task>()
    private val watches = mutableListOf<ScopedSessionLifecycle>()
    private data class Task(val at: Long, val callback: () -> Unit, var cancelled: Boolean = false)
    private val scheduler: (Long, () -> Unit) -> Closeable = { delay, action ->
        val task = Task(elapsed + delay, action).also(tasks::add)
        Closeable { task.cancelled = true }
    }

    @Before fun setup() = PlaybackHostRegistry.clear()
    @After fun cleanup() { watches.forEach { it.close() }; PlaybackSessionStore.clear(); PlaybackHostRegistry.clear() }

    private fun lease(id: String = "a", namespace: String = "https://provider.fixture.test") =
        ScopedAuthorityLease(id, "nonce-$id", AnimeEpisodeIdentity(namespace, "anime", "meta", "video-$id"),
            "revision", "digest", namespace, setOf("media.fixture.test"), expiresAtMillis = wall + 1000)

    private fun register(lease: ScopedAuthorityLease) {
        assertTrue(PlaybackHostRegistry.registerScope(lease, wall) { elapsed })
    }
    private fun watch(lease: ScopedAuthorityLease, stop: () -> Unit): ScopedSessionLifecycle {
        val state = requireNotNull(PlaybackHostRegistry.scopeState(lease.id, lease.ownerNonce, wall))
        return ScopedSessionLifecycle(state, { wall }, stop, scheduler).also(watches::add)
    }
    private fun revoke(lease: ScopedAuthorityLease) =
        PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce, wall)
    private fun dispatch() {
        tasks.toList().filter { !it.cancelled && it.at <= elapsed }.forEach {
            it.cancelled = true
            it.callback()
        }
    }

    @Test fun validScopedSessionStaysActive() {
        val lease = lease(); register(lease)
        var stops = 0
        val watch = watch(lease) { stops++ }
        elapsed += 999; dispatch()
        assertTrue(watch.live()); assertEquals(0, stops)
        assertEquals(1, tasks.count { !it.cancelled })
    }

    @Test fun explicitRevocationSynchronouslySignalsStopAndCancelsTimer() {
        val lease = lease(); register(lease)
        var stops = 0
        val watch = watch(lease) { stops++ }
        assertTrue(revoke(lease))
        assertFalse(watch.live()); assertEquals(1, stops)
        assertTrue(tasks.all { it.cancelled })
    }

    @Test fun expiryStopsAtExclusiveDeadline() {
        val lease = lease(); register(lease)
        var stops = 0
        val watch = watch(lease) { stops++ }
        elapsed += 1000; dispatch()
        assertFalse(watch.live()); assertEquals(1, stops)
    }

    @Test fun expiryWithoutAnyReadsOrValidityQueriesStillSignalsStop() {
        val lease = lease(); register(lease)
        var stops = 0
        watch(lease) { stops++ }
        elapsed += 1000; dispatch()
        assertEquals(1, stops)
    }

    @Test fun wallClockRollbackCannotExtendMonotonicAuthority() {
        val lease = lease(); register(lease)
        var stops = 0
        watch(lease) { stops++ }
        wall -= 50_000; elapsed += 1000; dispatch()
        assertEquals(1, stops)
        assertNull(PlaybackHostRegistry.scopedLease(lease.id, lease.ownerNonce, wall))
    }

    @Test fun wallExpiryCannotBeUndoneByClockRollback() {
        val lease = lease(); register(lease)
        var stops = 0
        val watch = watch(lease) { stops++ }
        wall += 1000
        assertFalse(watch.live())
        wall -= 1000
        assertFalse(watch.live()); assertEquals(1, stops)
    }

    @Test fun earlySchedulerDeliveryRearmsWithoutExtendingDeadline() {
        val lease = lease(); register(lease)
        var stops = 0
        watch(lease) { stops++ }
        val first = tasks.single()
        elapsed += 500; first.cancelled = true; first.callback()
        assertEquals(1100L, tasks.last().at)
        elapsed += 500; dispatch()
        assertEquals(1, stops)
    }

    @Test fun namespaceInvalidationOnlyStopsMatchingProvider() {
        val a = lease(); val b = lease("b", "https://other.fixture.test")
        register(a); register(b)
        var aStops = 0; var bStops = 0
        watch(a) { aStops++ }; val other = watch(b) { bStops++ }
        assertEquals(1, PlaybackHostRegistry.invalidateByNamespace(a.discoveryOrigin))
        assertEquals(1, aStops); assertEquals(0, bStops); assertTrue(other.live())
    }

    @Test fun revocationDoesNotStopOtherMediaIdentityUnderSameProvider() {
        val a = lease(); val b = lease("b")
        register(a); register(b)
        var aStops = 0; var bStops = 0
        watch(a) { aStops++ }; watch(b) { bStops++ }
        revoke(a)
        assertEquals(1, aStops); assertEquals(0, bStops)
    }

    @Test fun registryEvictionActivelyStopsOnlyEvictedLease() {
        val first = lease(); register(first)
        var stops = 0; var lastStops = 0
        watch(first) { stops++ }
        (1..7).forEach { register(lease("$it")) }
        val last = lease("8"); register(last); val active = watch(last) { lastStops++ }
        assertEquals(1, stops); assertEquals(0, lastStops); assertTrue(active.live())
        assertFalse(PlaybackHostRegistry.registerScope(first, wall) { elapsed })
    }

    @Test fun duplicateInvalidationIsIdempotent() {
        val lease = lease(); register(lease)
        var stops = 0
        watch(lease) { stops++ }
        revoke(lease); revoke(lease)
        PlaybackHostRegistry.invalidateByNamespace(lease.discoveryOrigin)
        elapsed += 1000; tasks.forEach { it.callback() }
        assertEquals(1, stops)
    }

    @Test fun tsg14EvictionCallbackCannotReplayOrExtendEvictedKey() {
        val first = lease(); register(first)
        val state = requireNotNull(PlaybackHostRegistry.scopeState(first.id, first.ownerNonce, wall))
        var stops = 0
        var replayed = false
        watch(first) {
            stops++
            replayed = PlaybackHostRegistry.registerScope(
                first.copy(expiresAtMillis = wall + 5000), wall,
            ) { elapsed }
        }
        (1..8).forEach { register(lease("$it")) }
        assertFalse(replayed)
        assertEquals(1, stops)
        assertFalse(state.live(wall))
        assertNull(PlaybackHostRegistry.scopedLease(first.id, first.ownerNonce, wall))
        assertFalse(PlaybackHostRegistry.registerScope(first, wall) { elapsed })
        // A genuinely fresh authority key is not a revival of the evicted incarnation.
        register(first.copy(id = "fresh-id", ownerNonce = "fresh-nonce"))
        assertFalse(state.live(wall))
        assertEquals(1, stops)
    }

    @Test fun tsg19ReplayCapacityFailsClosedWithoutDroppingHistoryOrActiveGrants() {
        val first = lease("capacity-0")
        register(first)
        (1 until 4096).forEach { register(lease("capacity-$it")) }
        val last = lease("capacity-4095")
        assertNotNull(PlaybackHostRegistry.scopedLease(last.id, last.ownerNonce, wall))
        assertNull(PlaybackHostRegistry.scopedLease(first.id, first.ownerNonce, wall))
        assertFalse(PlaybackHostRegistry.registerScope(first, wall) { elapsed })
        assertFalse(PlaybackHostRegistry.registerScope(lease("overflow"), wall) { elapsed })
        assertNotNull(PlaybackHostRegistry.scopedLease(last.id, last.ownerNonce, wall))
        assertTrue(revoke(last))
        assertFalse(PlaybackHostRegistry.registerScope(last, wall) { elapsed })
        assertFalse(PlaybackHostRegistry.registerScope(lease("still-full"), wall) { elapsed })
    }

    @Test fun releaseBeforeInvalidationSuppressesStopAndDisposesTimer() {
        val lease = lease(); register(lease)
        var stops = 0
        val watch = watch(lease) { stops++ }
        watch.close(); revoke(lease); tasks.forEach { it.callback() }
        assertEquals(0, stops); assertTrue(tasks.all { it.cancelled })
    }

    @Test fun invalidationBeforeReleaseNeverDuplicatesCleanup() {
        val lease = lease(); register(lease)
        var stops = 0
        val watch = watch(lease) { stops++ }
        revoke(lease); watch.close(); watch.close()
        assertEquals(1, stops)
    }

    @Test fun staleScheduledCallbacksCannotStopReplacementSession() {
        val a = lease(); register(a)
        var oldStops = 0; var newStops = 0
        val old = watch(a) { oldStops++ }
        val stale = tasks.single().callback
        old.close(); revoke(a)
        val b = lease("replacement"); register(b)
        val replacement = watch(b) { newStops++ }
        stale()
        assertEquals(0, oldStops); assertEquals(0, newStops); assertTrue(replacement.live())
    }

    @Test fun invalidationBetweenAdmissionAndObserverRegistrationStillStops() {
        val lease = lease(); register(lease)
        val state = requireNotNull(PlaybackHostRegistry.scopeState(lease.id, lease.ownerNonce, wall))
        revoke(lease)
        var stops = 0
        val watch = ScopedSessionLifecycle(state, { wall }, { stops++ }, scheduler).also(watches::add)
        assertFalse(watch.live()); assertEquals(1, stops); assertTrue(tasks.isEmpty())
    }

    @Test fun revokeBeforeRegistrationTombstonesTheLease() {
        val lease = lease()
        assertFalse(revoke(lease))
        assertFalse(PlaybackHostRegistry.registerScope(lease, wall) { elapsed })
    }

    @Test fun namespaceInvalidationBeforeRegistrationRejectsDelayedLease() {
        val stale = lease()
        PlaybackHostRegistry.invalidateByNamespace(stale.discoveryOrigin)
        assertFalse(PlaybackHostRegistry.registerScope(stale, wall) { elapsed })
        register(lease("fresh"))
    }

    @Test fun revokedLeaseCannotBeRegisteredAgainEvenWithLaterExpiry() {
        val lease = lease(); register(lease); revoke(lease)
        assertFalse(PlaybackHostRegistry.registerScope(lease.copy(expiresAtMillis = wall + 5000), wall) { elapsed })
    }

    @Test fun multipleObserversAndSimultaneousCausesEachCleanupOnce() {
        val lease = lease(); register(lease)
        var a = 0; var b = 0
        watch(lease) { a++ }; watch(lease) { b++ }
        revoke(lease)
        wall += 1000; elapsed += 1000; dispatch()
        PlaybackHostRegistry.invalidateByNamespace(lease.discoveryOrigin)
        assertEquals(1, a); assertEquals(1, b)
    }

    @Test fun failingConsumerDoesNotPreventOtherConsumersStopping() {
        val lease = lease(); register(lease)
        watch(lease) { error("Fixture consumer") }
        var stops = 0; watch(lease) { stops++ }
        revoke(lease); assertEquals(1, stops)
    }

    @Test fun scopedInvalidationPreservesLegacyFilmSeriesAndZeroGlobalAnimeGrants() {
        assertTrue(PlaybackHostRegistry.register("film", setOf("film.fixture.test")))
        assertTrue(PlaybackHostRegistry.register("series", setOf("series.fixture.test")))
        val lease = lease(); register(lease); watch(lease) {}
        revoke(lease)
        assertNotNull(PlaybackHostRegistry.authorizedHosts("film", setOf("film.fixture.test")))
        assertNotNull(PlaybackHostRegistry.authorizedHosts("series", setOf("series.fixture.test")))
        assertNull(PlaybackHostRegistry.authorizedHosts("stremio-anime", lease.allHosts()))
        assertNull(PlaybackCandidateProviders.production())
    }

    @Test fun revokedCandidateCannotBePublishedAsNewSessionHandoff() {
        val lease = lease(); register(lease)
        val candidate = PlaybackCandidate(
            "candidate", "fixture", "", "https://media.fixture.test/video.mp4",
            playerPageUrl = "https://media.fixture.test/video.mp4", capability = PlaybackCapability.DIRECT_MP4,
            resolverId = PlaybackSessionValidator.ANIME_RESOLVER_ID, authorization = PlaybackAuthorization.GRANTED,
            allowedHosts = lease.mediaHosts, kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(lease.identity),
            authorityLeaseId = lease.id, authorityLeaseNonce = lease.ownerNonce,
            authoritySourceRevision = lease.sourceRevision, authorityConfigurationDigest = lease.configurationDigest,
        )
        revoke(lease)
        try {
            PlaybackSessionStore.create(listOf(candidate), PlaybackSessionValidator.ANIME_RESOLVER_ID, "", "Fixture",
                wall, kind = PlaybackSessionKind.ANIME, anime = candidate.anime)
            fail("Revoked session handoff must be rejected")
        } catch (_: IllegalArgumentException) {}
        assertNull(PlaybackHostRegistry.authorizedHosts("stremio-anime", lease.mediaHosts))
    }

    @Test fun callbacksExecuteOutsideRegistryAndStateLocks() {
        val lease = lease(); register(lease)
        var reentered = false
        watch(lease) {
            val completed = java.util.concurrent.CountDownLatch(1)
            val thread = Thread {
                PlaybackHostRegistry.scopedLease(lease.id, lease.ownerNonce, wall)
                completed.countDown()
            }
            thread.start()
            reentered = completed.await(5, java.util.concurrent.TimeUnit.SECONDS)
            thread.join(5000)
        }
        revoke(lease)
        assertTrue("Consumer callback must not retain registry/state locks", reentered)
    }
}
