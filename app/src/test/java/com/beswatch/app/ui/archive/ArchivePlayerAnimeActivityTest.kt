package com.beswatch.app.ui.archive

import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.media3.exoplayer.ExoPlayer
import com.beswatch.app.R
import com.beswatch.app.data.library.EpisodeProgressSink
import com.beswatch.app.data.library.MovieProgressSink
import com.beswatch.app.data.playback.AnimePlaybackPayload
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackResolver
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSession
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.data.playback.ResolvedStreamVerifier
import com.beswatch.app.data.playback.ScopedAuthorityLease
import com.beswatch.app.data.playback.ScopedTransportPolicy
import com.beswatch.app.data.playback.ScopedSessionLifecycle
import com.beswatch.app.data.stremio.AnimeCandidateDecision
import com.beswatch.app.data.stremio.AnimeCandidateFailure
import com.beswatch.app.data.stremio.AnimeEpisodeCompatibility
import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import com.beswatch.app.data.stremio.AnimePlaybackResolver
import com.beswatch.app.data.stremio.StremioAddon
import com.beswatch.app.data.stremio.StremioCatalogDefinition
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.StremioMeta
import com.beswatch.app.data.stremio.StremioMetaVideo
import com.beswatch.app.data.stremio.StremioPlaybackSupport
import com.beswatch.app.data.stremio.StremioResource
import com.beswatch.app.ui.DirectWebPlayerActivity
import com.beswatch.app.ui.MainActivity
import com.beswatch.app.ui.VideoPlayerActivity
import com.beswatch.app.ui.stremio.AnimeEpisodeSelectionController
import com.beswatch.app.ui.stremio.AnimeSourceBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.io.Closeable

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ArchivePlayerAnimeActivityTest {
    @After fun tearDown() {
        PlaybackSessionStore.clear()
        PlaybackResolverRegistry.clear()
        PlaybackHostRegistry.clear()
    }

    @Test fun missingExpiredMixedAndMalformedAnimeSessionsNeverFallBackToLegacy() {
        val resolves = mutableListOf<String>()
        PlaybackResolverRegistry.register(object : PlaybackResolver {
            override val id = PlaybackSessionValidator.ANIME_RESOLVER_ID
            override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback {
                resolves += candidate.candidateId
                error("invalid Anime session reached resolver")
            }
        })
        val valid = session()
        inject("expired", valid.copy(createdAtMillis = 0, expiresAtMillis = 1))
        inject("mixed", valid.copy(subject = PlaybackSubject.Movie(42)))
        inject("malformed", valid.copy(candidates = listOf(valid.candidates.single().copy(
            kind = PlaybackSessionKind.LEGACY,
        ))))
        val outside = "https://media.fixture.test/legacy.mp4"

        for (id in listOf("missing", "expired", "mixed", "malformed")) {
            val intent = ArchivePlayerActivity.resolvedIntent(
                RuntimeEnvironment.getApplication(), id, "Anime",
            ).putExtra(ArchivePlayerActivity.EXTRA_STREAM, outside)
            val controller = Robolectric.buildActivity(IsolatedPlayer::class.java, intent).setup()
            val activity = controller.get()
            assertTrue(activity.findViewById<View>(R.id.archiveRetry).visibility == View.VISIBLE)
            assertTrue(ReflectionHelpers.getField<Boolean>(activity, "failed"))
            assertNull(activity.findViewById<androidx.media3.ui.PlayerView>(R.id.archivePlayerView).player)
            assertTrue(ArchivePlayerActivity.validatedStream(intent) != null) // would exist only in legacy mode
            controller.pause().stop().destroy()
        }
        assertTrue(resolves.isEmpty())
    }

    @Test fun validAnimeNeverRestoresOrPersistsProgressAndNeverInstallsSeriesNavigation() {
        val id = sessionIdWithResume()
        val intent = ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), id, "Anime")
        val saved = Bundle().apply { putLong("position", 42_000L) }
        val controller = Robolectric.buildActivity(IsolatedPlayer::class.java, intent)
            .create(saved).start().resume()
        val activity = controller.get()
        // No resolver is registered: validation/review gates finish before any stream or player API.
        assertNull(activity.findViewById<androidx.media3.ui.PlayerView>(R.id.archivePlayerView).player)
        assertNotNull(PlaybackSessionStore.get(id))
        assertEquals(0, activity.episodeCreations + activity.movieCreations)
        assertEquals(0L, ReflectionHelpers.getField<Long>(activity, "resumePosition"))
        assertTrue(ReflectionHelpers.getField<Boolean>(activity, "resolvedResumeLoaded"))
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "installEpisodeNavigationIfNeeded")
        assertNull(activity.findViewById<ViewGroup>(R.id.archivePlayerOverlays)
            .findViewWithTag<View>("episode-nav"))

        val player = ExoPlayer.Builder(activity).build()
        player.seekTo(42_000)
        ReflectionHelpers.setField(activity, "player", player)
        ReflectionHelpers.setField(activity, "resolvedConfirmed", true)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "saveResolvedProgress",
            ClassParameter.from(Long::class.javaPrimitiveType, 23_000L))
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "startResolvedProgressUpdates")
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "saveProgress",
            ClassParameter.from(Long::class.javaPrimitiveType, 23_000L))
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "restoreSourcePosition",
            ClassParameter.from(androidx.media3.common.Player::class.java, player))
        assertNull(ReflectionHelpers.getField<Any?>(activity, "resolvedProgressJob"))
        player.release()

        val state = Bundle()
        controller.pause().saveInstanceState(state)
        assertFalse(state.containsKey("position"))
        assertEquals(0L, ReflectionHelpers.getField<Long>(activity, "resumePosition"))
        assertEquals(0, activity.episodeCreations + activity.movieCreations)
        assertEquals(0, activity.loads + activity.saves)
        assertFalse(ReflectionHelpers.getField<Lazy<*>>(activity, "progressStore" + 36.toChar() + "delegate").isInitialized())
        assertFalse(ReflectionHelpers.getField<Lazy<*>>(activity, "sourceProgress" + 36.toChar() + "delegate").isInitialized())
        controller.stop().destroy()
        assertEquals(0, activity.episodeCreations + activity.movieCreations)
        assertEquals(0, activity.loads + activity.saves)
    }

    @Test fun scopedOnlyAnimeReachesRealVerifierBoundaryWithoutCreatingGlobalGrant() {
        val scoped = scopedSession()
        val hosts = scoped.candidates.single().allowedHosts
        assertNull(PlaybackHostRegistry.authorizedHosts(scoped.resolverId, hosts))
        attempt(scoped, reachesVerifier = true)
        assertNull(PlaybackHostRegistry.authorizedHosts(scoped.resolverId, hosts))
    }

    @Test fun unscopedAnimeIsRejectedAtPlayerEvenWithLegacyGlobalAuthorization() {
        val unscoped = session()
        assertTrue(PlaybackHostRegistry.register(
            unscoped.resolverId, unscoped.candidates.single().allowedHosts,
        ))
        // The real legacy-compatible Anime resolver succeeds; the player must still reject it.
        attempt(unscoped, reachesVerifier = false)
    }

    @Test fun invalidationAfterResolutionBeforePlayerAcceptanceRejectsStaleScope() {
        val scoped = scopedSession()
        // Deliberately provide a legacy grant too, proving rejection cannot fall back to it.
        assertTrue(PlaybackHostRegistry.register(
            scoped.resolverId, scoped.candidates.single().allowedHosts,
        ))
        attempt(scoped, reachesVerifier = false, afterResolve = {
            assertEquals(1, PlaybackHostRegistry.invalidateByNamespace(
                requireNotNull(scoped.anime).identity.providerNamespace,
            ))
        })
    }

    @Test fun repeatedUnscopedSessionsCannotBypassPlayerAdmission() {
        val unscoped = session()
        assertTrue(PlaybackHostRegistry.register(
            unscoped.resolverId, unscoped.candidates.single().allowedHosts,
        ))
        repeat(2) { attempt(unscoped.copy(id = "duplicate-$it"), reachesVerifier = false) }
    }

    @Test fun legacyFilmStillReachesVerifierThroughGlobalGrantOnly() =
        legacyAttempt(PlaybackSubject.Movie(42))

    @Test fun legacySeriesStillReachesVerifierThroughGlobalGrantOnly() =
        legacyAttempt(PlaybackSubject.SeriesEpisode(42, 1, 2))

    /** Idle ExoPlayer stands in for buffered media: this proves Activity cleanup, not real decode. */
    @Test fun explicitRevokeReleasesActivePlayerAfterConfirmation() = activeFixture { activity, _, scoped ->
        ReflectionHelpers.setField(activity, "resolvedFinished", true)
        ReflectionHelpers.setField(activity, "resolvedConfirmed", true)
        PlaybackHostRegistry.revokeScope("lease", "nonce")
        assertStopped(activity, scoped.id)
    }

    @Test fun revocationWhilePausedDoesNotWaitForNetworkOrPositionProgress() =
        activeFixture { activity, player, scoped ->
            player.pause()
            PlaybackHostRegistry.revokeScope("lease", "nonce")
            assertStopped(activity, scoped.id)
        }

    @Test fun revocationWithBufferedPresentationContractHidesRetainedSurface() =
        activeFixture { activity, _, scoped ->
            ReflectionHelpers.setField(activity, "resolvedConfirmed", true)
            PlaybackHostRegistry.invalidateByNamespace(requireNotNull(scoped.anime).identity.providerNamespace)
            assertStopped(activity, scoped.id)
            assertEquals(View.INVISIBLE, activity.findViewById<View>(R.id.archivePlayerView).visibility)
        }

    @Test fun scheduledExpiryStopsIdlePlayerWithoutNewNetworkActivityOrWallClockAdvance() {
        val scoped = scopedSession(expiresAt = System.currentTimeMillis() + 1000)
        activeFixture(scoped) { activity, _, selected ->
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1000))
            activity.timers.toList().filter { !it.closed }.forEach { it.callback() }
            assertStopped(activity, selected.id)
        }
    }

    @Test fun validScopedPlayerSurvivesUnrelatedRevocation() = activeFixture { activity, player, _ ->
        PlaybackHostRegistry.revokeScope("unrelated-lease", "unrelated-nonce")
        PlaybackHostRegistry.invalidateByNamespace("https://other.fixture.test")
        assertTrue(ReflectionHelpers.getField<Any?>(activity, "player") === player)
        assertFalse(ReflectionHelpers.getField<Boolean>(activity, "failed"))
    }

    @Test fun scheduledExpiryAlsoStopsPausedPlayer() {
        activeFixture(scopedSession(expiresAt = System.currentTimeMillis() + 1000)) { activity, player, scoped ->
            player.pause()
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1000))
            activity.timers.toList().filter { !it.closed }.forEach { it.callback() }
            assertStopped(activity, scoped.id)
        }
    }

    @Test fun stoppedActivityCannotResumeExpiredAuthorityAndHasNoLiveTimer() {
        val controller = activeController(scopedSession(expiresAt = System.currentTimeMillis() + 1000))
        val activity = controller.get()
        try {
            controller.start().resume().pause().stop()
            assertNull(ReflectionHelpers.getField<Any?>(activity, "player"))
            assertTrue(activity.timers.all { it.closed })
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1000))
            controller.start().resume()
            assertTrue(ReflectionHelpers.getField<Boolean>(activity, "failed"))
            assertNull(ReflectionHelpers.getField<Any?>(activity, "player"))
        } finally { controller.pause().stop().destroy() }
    }

    @Test fun activityDestructionDisposesWatchersTimersAndRejectsLateExpiryCallbacks() {
        val scoped = scopedSession()
        val controller = activeController(scoped)
        val activity = controller.get()
        assertEquals(1, activity.timers.count { !it.closed })
        controller.destroy()
        assertTrue(activity.timers.all { it.closed })
        assertNull(ReflectionHelpers.getField<Any?>(activity, "scopedLifecycle"))
        val result = shadowOf(activity).resultCode
        activity.timers.forEach { it.callback() }
        PlaybackHostRegistry.revokeScope("lease", "nonce")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(result, shadowOf(activity).resultCode)
        assertNull(ReflectionHelpers.getField<Any?>(activity, "player"))
    }

    @Test fun queuedOldInvalidationCannotStopReplacementSession() {
        val controller = activeController(scopedSession())
        val activity = controller.get()
        try {
            Thread { PlaybackHostRegistry.revokeScope("lease", "nonce") }.apply { start(); join() }
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "stopPlayback")
            val replacement = scopedSession(leaseId = "new-lease").copy(id = "replacement")
            inject(replacement.id, replacement)
            activity.intent = ArchivePlayerActivity.resolvedIntent(activity, replacement.id, "Replacement")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "startResolvedPlayback")
            val player = ExoPlayer.Builder(activity).build()
            ReflectionHelpers.setField(activity, "player", player)
            activity.findViewById<androidx.media3.ui.PlayerView>(R.id.archivePlayerView).player = player
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(ReflectionHelpers.getField<Boolean>(activity, "failed"))
            assertTrue(ReflectionHelpers.getField<Any?>(activity, "player") === player)
            assertNotNull(PlaybackSessionStore.get(replacement.id))
        } finally { controller.destroy() }
    }

    @Test fun cancelledNonCooperativeResolverCannotPublishOrLaunchAfterDestroy() {
        val scoped = scopedSession()
        val gate = CompletableDeferred<Unit>()
        inject(scoped.id, scoped)
        PlaybackResolverRegistry.register(object : PlaybackResolver {
            override val id = scoped.resolverId
            override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback {
                withContext(NonCancellable) { gate.await() }
                return ResolvedPlayback(requireNotNull(candidate.playerPageUrl), "video/mp4",
                    candidateId = candidate.candidateId, allowedHosts = candidate.allowedHosts)
            }
        })
        val controller = Robolectric.buildActivity(ManualLifecyclePlayer::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), scoped.id, "Fixture")).create()
        val activity = controller.get()
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "startResolvedPlayback")
        val work = ReflectionHelpers.getField<Job>(activity, "resolvedAttemptJob")
        controller.destroy()
        gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(work.isCancelled)
        assertNull(ReflectionHelpers.getField<Any?>(activity, "player"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertNull(PlaybackSessionStore.get(scoped.id))
    }

    @Test fun revokeDuringVerificationCancelsAttemptAndPreventsPlayerInitialization() {
        val scoped = scopedSession()
        inject(scoped.id, scoped)
        PlaybackResolverRegistry.register(AnimePlaybackResolver())
        val controller = Robolectric.buildActivity(ManualLifecyclePlayer::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), scoped.id, "Fixture")).create()
        val activity = controller.get()
        val revoked = CountDownLatch(1)
        var connections = 0
        ReflectionHelpers.setField(activity, "resolvedVerifier", ResolvedStreamVerifier(resolve = {
            PlaybackHostRegistry.revokeScope("lease", "nonce")
            revoked.countDown()
            listOf("93.184.216.34")
        }, openConnection = { connections++; error("No socket permitted") }))
        try {
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "startResolvedPlayback")
            assertTrue(revoked.await(5, TimeUnit.SECONDS))
            shadowOf(Looper.getMainLooper()).idle()
            assertStopped(activity, scoped.id)
            assertEquals(0, connections)
            assertNull(shadowOf(activity).nextStartedActivity)
        } finally { controller.destroy() }
    }

    private fun activeController(scoped: PlaybackSession): ActivityController<ManualLifecyclePlayer> {
        inject(scoped.id, scoped)
        PlaybackResolverRegistry.register(object : PlaybackResolver {
            override val id = scoped.resolverId
            override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback = awaitCancellation()
        })
        val controller = Robolectric.buildActivity(ManualLifecyclePlayer::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), scoped.id, "Fixture")).create()
        ReflectionHelpers.callInstanceMethod<Unit>(controller.get(), "startResolvedPlayback")
        val player = ExoPlayer.Builder(controller.get()).build()
        assertTrue(player.applicationLooper === Looper.getMainLooper())
        ReflectionHelpers.setField(controller.get(), "player", player)
        controller.get().findViewById<androidx.media3.ui.PlayerView>(R.id.archivePlayerView).player = player
        return controller
    }

    private fun activeFixture(
        scoped: PlaybackSession = scopedSession(),
        action: (ManualLifecyclePlayer, ExoPlayer, PlaybackSession) -> Unit,
    ) {
        val controller = activeController(scoped)
        try {
            val activity = controller.get()
            action(activity, ReflectionHelpers.getField(activity, "player"), scoped)
        } finally { controller.destroy() }
    }

    private fun assertStopped(activity: ArchivePlayerActivity, id: String) {
        assertNull(ReflectionHelpers.getField<Any?>(activity, "player"))
        assertNull(activity.findViewById<androidx.media3.ui.PlayerView>(R.id.archivePlayerView).player)
        assertTrue(ReflectionHelpers.getField<Boolean>(activity, "failed"))
        assertNull(PlaybackSessionStore.get(id))
        assertNull(ReflectionHelpers.getField<Any?>(activity, "scopedLifecycle"))
        assertEquals(activity.getString(R.string.archive_error_unavailable),
            activity.findViewById<android.widget.TextView>(R.id.archivePlayerStatus).text.toString())
    }

    class ManualLifecyclePlayer : ArchivePlayerActivity() {
        data class Timer(val callback: () -> Unit, var closed: Boolean = false)
        val timers = mutableListOf<Timer>()
        override fun createEpisodeProgressSink(): EpisodeProgressSink? = null
        override fun createMovieProgressSink(): MovieProgressSink? = null
        override fun watchScopedAuthority(
            policy: ScopedTransportPolicy, onInvalidated: () -> Unit,
        ): ScopedSessionLifecycle = policy.watch({ _, callback ->
            val timer = Timer(callback).also(timers::add)
            Closeable { timer.closed = true }
        }, onInvalidated)
    }

    @Test fun webAndDirectSubmissionKeepTheirExistingSeparateRoutes() {
        for ((url, destination) in listOf(
            "https://media.fixture.test/page" to DirectWebPlayerActivity::class.java.name,
            "https://media.fixture.test/video.mp4" to VideoPlayerActivity::class.java.name,
            "https://media.fixture.test/video.m3u8" to VideoPlayerActivity::class.java.name,
        )) {
            val controller = Robolectric.buildActivity(MainActivity::class.java).create()
            try {
                val activity = controller.get()
                activity.findViewById<android.widget.EditText>(R.id.etUrlInput).setText(url)
                activity.findViewById<View>(R.id.btnStartStreaming).performClick()
                val launched = shadowOf(activity).nextStartedActivity
                assertNotNull(launched)
                assertEquals(destination, launched.component?.className)
                assertFalse(launched.hasExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION))
                assertNull(shadowOf(activity).nextStartedActivity)
            } finally {
                controller.destroy()
            }
        }
    }

    @Test fun productionOwnerRequiredFlowHasZeroDiscoverySessionsAndPlayerLaunches() = runBlocking {
        val identity = requireNotNull(session().anime).identity
        val video = StremioMetaVideo(identity.rawVideoId, "Fixture", 1, 1, null, null)
        val catalog = StremioCatalogDefinition("catalog", "anime", "Fixture")
        val addon = StremioAddon(
            url = identity.providerNamespace, id = "fixture", name = "Fixture",
            version = "1", idPrefixes = listOf("provider:"),
            types = listOf("anime"), resources = listOf("catalog", "meta", "stream"),
        )
        val manifest = StremioManifest(
            id = addon.id, name = addon.name, version = addon.version,
            types = addon.types, resources = addon.resources, idPrefixes = addon.idPrefixes,
            resourceScopes = addon.resources.map { StremioResource(it) }, catalogs = listOf(catalog),
        )
        val binding = AnimeSourceBinding(
            addon, addon.url, manifest, catalog, emptyMap(),
            StremioMeta(identity.rawMetaId, "anime", "Fixture", videos = listOf(video)),
        )
        assertTrue(AnimeEpisodeCompatibility.evaluate(addon, manifest, identity, catalog).isEligible)
        var discoveries = 0
        var candidateCalls = 0
        val selection = AnimeEpisodeSelectionController(
            // Keep the actual production default ownerProvider and unset policy.
            ioDispatcher = Dispatchers.Unconfined,
            discover = { _, _ -> discoveries++; error("Unauthorized discovery") },
            candidates = { _, _, _ -> candidateCalls++; error("Unauthorized candidate") },
        )
        val decision = requireNotNull(selection.selectEpisode(binding, video)).decision
        assertEquals(AnimeCandidateFailure.OWNER_REQUIRED,
            (decision as AnimeCandidateDecision.Unavailable).reason)
        assertEquals(0, discoveries)
        assertEquals(0, candidateCalls)
        assertNull(PlaybackCandidateProviders.production())
        val context = RuntimeEnvironment.getApplication()
        assertFalse(StremioPlaybackSupport.launchAnime(context, decision, "Fixture"))
        assertNull(shadowOf(context).nextStartedActivity)
        assertTrue(ReflectionHelpers.getField<Map<String, PlaybackSession>>(
            PlaybackSessionStore, "sessions",
        ).isEmpty())
        assertNull(PlaybackHostRegistry.authorizedHosts(
            PlaybackSessionValidator.ANIME_RESOLVER_ID, setOf("media.fixture.test"),
        ))
    }

    /**
     * Exercise the actual Activity acceptance block and real verifier, with a DNS fixture that
     * records verifier entry then rejects. No socket, Media3 launch or rendered-media claim.
     */
    private fun attempt(
        selected: PlaybackSession,
        reachesVerifier: Boolean,
        afterResolve: () -> Unit = {},
    ) {
        inject(selected.id, selected)
        var resolutions = 0
        PlaybackResolverRegistry.register(object : PlaybackResolver {
            override val id = selected.resolverId
            override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback {
                resolutions++
                val result = if (selected.kind == PlaybackSessionKind.ANIME) {
                    AnimePlaybackResolver().resolve(candidate)
                } else {
                    ResolvedPlayback(
                        requireNotNull(candidate.playerPageUrl), "video/mp4",
                        candidateId = candidate.candidateId, allowedHosts = candidate.allowedHosts,
                    )
                }
                afterResolve()
                return result
            }
        })
        val intent = ArchivePlayerActivity.resolvedIntent(
            RuntimeEnvironment.getApplication(), selected.id, "Fixture",
        )
        val controller = Robolectric.buildActivity(IsolatedPlayer::class.java, intent).create()
        try {
            val activity = controller.get()
            val verifierCalls = AtomicInteger()
            val enteredVerifier = CountDownLatch(1)
            ReflectionHelpers.setField(activity, "resolvedVerifier", ResolvedStreamVerifier(
                resolve = {
                    verifierCalls.incrementAndGet()
                    enteredVerifier.countDown()
                    emptyList()
                },
                openConnection = { error("No network is permitted in this fixture") },
            ))
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "startResolvedPlayback")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, resolutions)
            if (reachesVerifier) {
                assertTrue("Scoped candidate did not reach verifier",
                    enteredVerifier.await(5, TimeUnit.SECONDS))
                assertEquals(1, verifierCalls.get())
            } else {
                assertTrue("Rejection must finish, not merely remain pending",
                    ReflectionHelpers.getField<Job?>(activity, "resolvedAttemptJob")?.isCompleted != false)
                assertTrue(ReflectionHelpers.getField<Boolean>(activity, "resolvedFinished"))
                assertEquals(0, verifierCalls.get())
                assertTrue(ReflectionHelpers.getField<Boolean>(activity, "failed"))
            }
            assertNull(activity.findViewById<androidx.media3.ui.PlayerView>(R.id.archivePlayerView).player)
            assertNull(shadowOf(activity).nextStartedActivity)
        } finally {
            controller.destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun scopedSession(expiresAt: Long = Long.MAX_VALUE, leaseId: String = "lease"): PlaybackSession {
        val original = session()
        val identity = requireNotNull(original.anime).identity
        val lease = ScopedAuthorityLease(
            id = leaseId, ownerNonce = "nonce", identity = identity,
            sourceRevision = "revision", configurationDigest = "digest",
            discoveryOrigin = identity.providerNamespace,
            mediaHosts = original.candidates.single().allowedHosts, expiresAtMillis = expiresAt,
        )
        assertTrue(PlaybackHostRegistry.registerScope(lease))
        return original.copy(candidates = listOf(original.candidates.single().copy(
            authorityLeaseId = lease.id, authorityLeaseNonce = lease.ownerNonce,
            authoritySourceRevision = lease.sourceRevision,
            authorityConfigurationDigest = lease.configurationDigest,
        )))
    }

    private fun legacyAttempt(subject: PlaybackSubject) {
        val original = session()
        val legacy = original.copy(
            kind = PlaybackSessionKind.LEGACY, anime = null, resolverId = "legacy",
            tmdbKey = subject.libraryKey, subject = subject,
            candidates = listOf(original.candidates.single().copy(
                kind = PlaybackSessionKind.LEGACY, anime = null, resolverId = "legacy",
                tmdbKey = subject.libraryKey, subject = subject,
            )),
        )
        assertTrue(PlaybackHostRegistry.register("legacy", legacy.candidates.single().allowedHosts))
        attempt(legacy, reachesVerifier = true)
    }

    private fun session(): PlaybackSession {
        val identity = AnimeEpisodeIdentity(
            "https://provider.fixture.test", "anime", "provider:1", "provider:1:1", 1, 1,
        )
        return PlaybackSession(
            id = "fixture", candidates = listOf(PlaybackCandidate(
                candidateId = "candidate", sourceKey = "stremio:provider.fixture", tmdbKey = "",
                pageUrl = "https://media.fixture.test/episode.mp4",
                playerPageUrl = "https://media.fixture.test/episode.mp4",
                playerKind = "direct", capability = PlaybackCapability.DIRECT_MP4,
                resolverId = PlaybackSessionValidator.ANIME_RESOLVER_ID,
                authorization = PlaybackAuthorization.GRANTED,
                allowedHosts = setOf("media.fixture.test"),
                kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(identity),
            )),
            resolverId = PlaybackSessionValidator.ANIME_RESOLVER_ID,
            tmdbKey = "", title = "Anime", createdAtMillis = 1,
            expiresAtMillis = Long.MAX_VALUE, kind = PlaybackSessionKind.ANIME,
            anime = AnimePlaybackPayload(identity),
        )
    }

    private fun sessionIdWithResume(): String {
        val session = session()
        return PlaybackSessionStore.create(
            session.candidates, session.resolverId, "", "Anime",
            startPositionMillis = 42_000L, kind = PlaybackSessionKind.ANIME, anime = session.anime,
        )
    }

    private fun inject(id: String, session: PlaybackSession) {
        ReflectionHelpers.getField<MutableMap<String, PlaybackSession>>(
            PlaybackSessionStore, "sessions",
        )[id] = session
    }

    class IsolatedPlayer : ArchivePlayerActivity() {
        var episodeCreations = 0
        var movieCreations = 0
        var loads = 0
        var saves = 0
        override fun createEpisodeProgressSink(): EpisodeProgressSink {
            episodeCreations++
            return object : EpisodeProgressSink {
                override suspend fun loadEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Long {
                    loads++
                    return 42_000L
                }
                override suspend fun saveEpisodeProgress(
                    seriesId: Int, seasonNumber: Int, episodeNumber: Int,
                    position: Long, title: String?, posterUrl: String?,
                ): Result<Unit> {
                    saves++
                    return Result.success(Unit)
                }
            }
        }
        override fun createMovieProgressSink(): MovieProgressSink {
            movieCreations++
            return object : MovieProgressSink {
                override suspend fun loadMovieProgress(movieId: Int): Long {
                    loads++
                    return 42_000L
                }
                override suspend fun saveMovieProgress(
                    movieId: Int, position: Long, title: String?, posterUrl: String?,
                ): Result<Unit> {
                    saves++
                    return Result.success(Unit)
                }
            }
        }
    }
}
