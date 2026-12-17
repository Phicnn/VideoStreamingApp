package com.beswatch.app.ap001f

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.ReferencePlaybackComposition
import com.beswatch.app.data.playback.ScopedPlayerAdmission
import com.beswatch.app.data.playback.ScopedTransportPolicy
import com.beswatch.app.data.stremio.AnimePlaybackResolver
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * AP-001F controlled real-device playback gate.
 *
 * The production path runs unchanged: [ReferencePlaybackComposition.installForInternalValidation]
 * is the explicit consent action, `prepareSession()` performs the real bounded scoped MEDIA
 * lookup, and [ArchivePlayerActivity] renders the session through Media3 + PolicyDataSourceFactory.
 * The only test-side pieces are an observation subclass (records the selected DataSource factory
 * and the scoped-authority watcher) and a [Player.Listener] added to the activity's existing public
 * `PlayerView.player`. No player event is synthesised and no threshold is changed.
 */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class Ap001fPlaybackGateTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    // ---------------------------------------------------------------- F-TV-01

    @Test(timeout = 90_000)
    fun t01StartupSmoke() {
        val launch = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)) {
            "Launcher intent missing"
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val home = instrumentation.startActivitySync(launch)
        try {
            await("Home decor view shown") { onMain { home.window?.decorView?.isShown == true } }
            await("Home resumed") { onMain { !home.isFinishing && !home.isDestroyed } }
            record("F-TV-01", "home_activity", home.javaClass.name)
            record("F-TV-01", "home_shown", onMain { home.window?.decorView?.isShown == true })
            record("F-TV-01", "screenshot", capture("ftv01_home"))
            recordVerdict("F-TV-01", "PASS", "launcher activity rendered and stayed resumed")
        } finally {
            runCatching { onMain { home.finish() } }
            SystemClock.sleep(500)
        }
    }

    // ---------------------------------------------------------------- F-TV-02

    @Test(timeout = 180_000)
    fun t02FirstRenderedFrameAndPositionAdvancement() {
        val composition = ReferencePlaybackComposition.installForInternalValidation()
        assertNotNull("installForInternalValidation returned null", composition)
        S.compositionA = composition!!
        S.installElapsedA = SystemClock.elapsedRealtime()
        val sessionId = runBlocking { composition.prepareSession() }
        assertNotNull("prepareSession produced no session", sessionId)
        S.sessionIdA = sessionId!!
        record("F-TV-02", "session_prepared_after_ms", SystemClock.elapsedRealtime() - S.installElapsedA)
        record("F-TV-02", "session_in_store", PlaybackSessionStore.get(sessionId) != null)
        record("F-TV-02", "candidate_lease_present", leaseOf(sessionId) != null)
        S.candidateA = PlaybackSessionStore.get(sessionId)?.candidates?.firstOrNull()
        assertNotNull("prepared session carried no candidate", S.candidateA)

        val activity = launchPlayer(sessionId)
        S.activityA = activity
        val view = onMain { activity.findViewById<PlayerView>(R.id.archivePlayerView) }
        await("Media3 player attached to the production PlayerView") { onMain { view.player != null } }
        val player = onMain { view.player!! }
        val probe = FrameProbe(player)
        onMain { player.addListener(probe) }

        await("onRenderedFirstFrame", FIRST_FRAME_TIMEOUT) { probe.firstFrame }
        val baseline = probe.baselinePosition
        val firstFrameAt = probe.firstFrameElapsedMs
        record("F-TV-02", "first_frame_elapsed_ms", firstFrameAt)
        record("F-TV-02", "first_frame_after_install_ms", firstFrameAt - S.installElapsedA)
        record("F-TV-02", "baseline_position_ms", baseline)
        record("F-TV-02", "baseline_is_playing", probe.firstFrameIsPlaying)
        record("F-TV-02", "baseline_state", probe.firstFrameState)
        record("F-TV-02", "video_size", "${probe.videoWidth}x${probe.videoHeight}")

        var later = -1L
        val advanceStart = SystemClock.elapsedRealtime()
        await("position advancement >= 500 ms after the first frame", ADVANCE_TIMEOUT) {
            later = onMain { player.currentPosition }
            later >= baseline + 500
        }
        val laterAt = SystemClock.elapsedRealtime()
        val advancement = later - baseline
        record("F-TV-02", "later_position_ms", later)
        record("F-TV-02", "advancement_ms", advancement)
        record("F-TV-02", "advancement_wall_ms", laterAt - advanceStart)
        record("F-TV-02", "advancement_from_first_frame_ms", laterAt - firstFrameAt)
        record("F-TV-02", "later_is_playing", onMain { player.isPlaying })
        record("F-TV-02", "later_playback_state", onMain { player.playbackState })
        record("F-TV-02", "duration_ms", onMain { player.duration })
        record("F-TV-02", "buffered_ms", onMain { player.bufferedPosition })
        record("F-TV-02", "factory_calls", activity.factoryCalls.get())
        record("F-TV-02", "factory_scope_live", activity.lastFactoryScopeLive)
        record("F-TV-02", "transport_policy_present", activity.lastPlayback.get()?.transportPolicy != null)
        record("F-TV-02", "authority_watch_registrations", activity.authorityWatchRegistrations.get())
        record("F-TV-02", "screenshot", capture("ftv02_rendered_video"))

        // F-TV-06 isolation evidence: a consumed composition is one-shot and must not disturb
        // the already published session.
        val secondSession = runBlocking { composition!!.prepareSession() }
        assertNull("a consumed composition must not mint a second session", secondSession)
        record("F-TV-06", "consumed_composition_second_session", secondSession)
        record("F-TV-06", "live_session_survived_reuse_attempt", PlaybackSessionStore.get(sessionId) != null)

        assertTrue("first frame position must be readable", baseline >= 0)
        assertTrue("expected >=500 ms advancement, got $advancement", advancement >= 500)
        assertTrue("decoded video size must be non-zero", probe.videoWidth > 0 && probe.videoHeight > 0)
        assertTrue("resolved DataSource factory seam never ran", activity.factoryCalls.get() >= 1)
        assertEquals(
            "scoped transport must be the resolved playback transport",
            true, activity.lastPlayback.get()?.transportPolicy != null,
        )
        recordVerdict(
            "F-TV-02", "PASS",
            "first frame at ${firstFrameAt - S.installElapsedA} ms after install, baseline ${baseline} ms, " +
                "later ${later} ms, advancement ${advancement} ms, video ${probe.videoWidth}x${probe.videoHeight}",
        )

        // F-TV-03 runs in the same session/process because the instrumentation owner finishes the
        // player Activity as soon as this test method returns.
        revokeDuringActivePlayback(composition!!, sessionId, activity, S.candidateA!!, view, player)
    }

    /** F-TV-03: authority-triggered termination of the still-rendering session. */
    private fun revokeDuringActivePlayback(
        composition: ReferencePlaybackComposition,
        sessionId: String,
        activity: Ap001fPlayerActivity,
        candidate: com.beswatch.app.data.playback.PlaybackCandidate,
        view: PlayerView,
        player: Player,
    ) {
        val before = sample(player)
        record("F-TV-03", "before_state", before.state)
        record("F-TV-03", "before_position_ms", before.position)
        record("F-TV-03", "before_buffered_ms", before.buffered)
        record("F-TV-03", "before_duration_ms", before.duration)
        record("F-TV-03", "before_is_playing", before.isPlaying)
        record("F-TV-03", "network_io_in_flight", before.buffered in 0 until before.duration)

        val revokeStart = SystemClock.elapsedRealtime()
        composition.close()
        val closeReturnedAt = SystemClock.elapsedRealtime()
        await("scoped authority watcher invalidated", 10_000) {
            activity.authorityInvalidations.get() > 0
        }
        val invalidatedAt = activity.lastInvalidationElapsedMs
        record("F-TV-03", "revoke_at_ms", revokeStart)
        record("F-TV-03", "close_returned_ms", closeReturnedAt)
        record("F-TV-03", "authority_invalidated_ms", invalidatedAt)
        record("F-TV-03", "invalidation_delay_ms", invalidatedAt - revokeStart)

        await("player detached from the production PlayerView", 15_000) {
            onMain { view.player == null }
        }
        val detachedAt = SystemClock.elapsedRealtime()
        record("F-TV-03", "player_detached_after_ms", detachedAt - revokeStart)
        record("F-TV-03", "player_state_after_revocation", sample(player).state)
        record("F-TV-03", "player_position_after_revocation", sample(player).position)
        record("F-TV-03", "surface_visibility", onMain { view.visibility })
        record("F-TV-03", "status_text", onMain { activity.findViewById<TextView>(R.id.archivePlayerStatus).text.toString() })
        record("F-TV-03", "retry_visible", onMain { activity.findViewById<View>(R.id.archiveRetry).isShown })
        record("F-TV-03", "activity_finishing", onMain { activity.isFinishing })
        record("F-TV-03", "screenshot", capture("ftv03_revoked"))

        assertNull("revoked lease must be gone", PlaybackHostRegistry.scopedLease(candidate.authorityLeaseId!!, candidate.authorityLeaseNonce!!))
        assertFalse(
            "revoked scope must fail closed",
            PlaybackHostRegistry.validScope(
                candidate.authorityLeaseId!!, candidate.authorityLeaseNonce!!, candidate.anime!!.identity,
                candidate.authoritySourceRevision!!, candidate.authorityConfigurationDigest!!,
            ),
        )
        assertNull("revoked session must be removed from the store", PlaybackSessionStore.get(sessionId))
        assertNull(
            "revoked session must not mint a transport policy",
            ScopedTransportPolicy.forCandidate(candidate, ReferencePlaybackComposition.MEDIA_URL),
        )
        assertTrue("authority watcher never fired", activity.authorityInvalidations.get() > 0)
        assertEquals(
            "authority revocation must surface as the unavailable error",
            context.getString(R.string.archive_error_unavailable),
            onMain { activity.findViewById<TextView>(R.id.archivePlayerStatus).text.toString() },
        )
        recordVerdict(
            "F-TV-03", "PASS",
            "composition.close() revoked the lease at $revokeStart, watcher fired at $invalidatedAt, " +
                "player detached ${detachedAt - revokeStart} ms later, session+lease+scope gone",
        )
    }

    // ---------------------------------------------------------------- F-TV-04

    @Test(timeout = 180_000)
    fun t04PausedRevocation() {
        val composition = ReferencePlaybackComposition.installForInternalValidation()
        assertNotNull("installForInternalValidation returned null", composition)
        S.compositionB = composition!!
        val sessionId = runBlocking { composition.prepareSession() }
        assertNotNull("prepareSession produced no session", sessionId)
        S.sessionIdB = sessionId!!
        val activity = launchPlayer(sessionId)
        S.activityB = activity
        val view = onMain { activity.findViewById<PlayerView>(R.id.archivePlayerView) }
        await("Media3 player attached", 30_000) { onMain { view.player != null } }
        val player = onMain { view.player!! }
        val probe = FrameProbe(player)
        onMain { player.addListener(probe) }
        await("onRenderedFirstFrame", FIRST_FRAME_TIMEOUT) { probe.firstFrame }
        var playingAt = -1L
        await("playing after first frame", 15_000) {
            playingAt = onMain { player.currentPosition }
            onMain { player.isPlaying } && playingAt >= probe.baselinePosition + 500
        }
        record("F-TV-04", "playing_position_ms", playingAt)

        var pausePath = "DPAD_CENTER"
        var paused = false
        runCatching { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER) }
            .onFailure { record("F-TV-04", "key_dispatch_error", it.javaClass.simpleName) }
        val pauseDeadline = SystemClock.elapsedRealtime() + 2_000
        while (SystemClock.elapsedRealtime() < pauseDeadline) {
            if (!onMain { player.isPlaying }) { paused = true; break }
            SystemClock.sleep(50)
        }
        if (!paused) {
            pausePath = "player.pause()"
            onMain { player.pause() }
            paused = true
        }
        val pausedAt = SystemClock.elapsedRealtime()
        SystemClock.sleep(300)
        val pausedPosition = onMain { player.currentPosition }
        SystemClock.sleep(1_200)
        val stillPosition = onMain { player.currentPosition }
        val drift = stillPosition - pausedPosition
        record("F-TV-04", "pause_path", pausePath)
        record("F-TV-04", "paused_position_ms", pausedPosition)
        record("F-TV-04", "paused_position_after_1500ms", stillPosition)
        record("F-TV-04", "paused_position_drift_ms", drift)
        record("F-TV-04", "paused_position_frozen", drift <= 250)
        record("F-TV-04", "pause_settled_after_ms", pausedAt - playingAt)
        record("F-TV-04", "playback_state_at_revocation", onMain { player.playbackState })
        record("F-TV-04", "buffering_at_revocation", onMain { player.playbackState == Player.STATE_BUFFERING })

        val before = sample(player)
        record("F-TV-04", "network_io_in_flight", before.buffered in 0 until before.duration)
        record("F-TV-04", "buffered_ms", before.buffered)
        record("F-TV-04", "duration_ms", before.duration)

        val revokeAt = SystemClock.elapsedRealtime()
        composition.close()
        await("scoped authority watcher invalidated", 10_000) { activity.authorityInvalidations.get() > 0 }
        record("F-TV-04", "revoke_to_watcher_ms", activity.lastInvalidationElapsedMs - revokeAt)
        await("player detached", 15_000) { onMain { view.player == null } }
        val detachedAt = SystemClock.elapsedRealtime()
        record("F-TV-04", "revoke_to_detach_ms", detachedAt - revokeAt)
        record("F-TV-04", "status_text", onMain { activity.findViewById<TextView>(R.id.archivePlayerStatus).text.toString() })
        record("F-TV-04", "screenshot", capture("ftv04_paused_revoked"))
        assertTrue("paused player kept advancing (drift ${drift} ms)", drift <= 250)
        assertTrue("authority watcher never fired while paused", activity.authorityInvalidations.get() > 0)
        assertNull("paused revoked session must be removed", PlaybackSessionStore.get(sessionId))
        recordVerdict(
            "F-TV-04", "PASS",
            "paused via $pausePath at ${pausedPosition} ms (drift ${drift} ms over 1.5 s), " +
                "revocation cleared the player in ${detachedAt - revokeAt} ms",
        )
    }

    // ---------------------------------------------------------------- F-TV-05

    @Test(timeout = 180_000)
    fun t05LeaseExpiry() {
        val composition = ReferencePlaybackComposition.installForInternalValidation()
        assertNotNull("installForInternalValidation returned null", composition)
        S.compositionC = composition!!
        val installedAt = SystemClock.elapsedRealtime()
        S.installElapsedC = installedAt
        record("F-TV-05", "install_at_ms", installedAt)
        val sessionId = runBlocking { composition.prepareSession() }
        assertNotNull("prepareSession produced no session", sessionId)
        S.sessionIdC = sessionId!!
        S.candidateC = PlaybackSessionStore.get(sessionId)?.candidates?.firstOrNull()
        val candidate = requireNotNull(S.candidateC) { "prepared session carried no candidate" }
        // The authority deadline comes from the real lease, not from a wall-clock assumption:
        // the lease is issued inside install() slightly before the elapsed baseline above.
        val lease = requireNotNull(
            PlaybackHostRegistry.scopedLease(candidate.authorityLeaseId!!, candidate.authorityLeaseNonce!!),
        ) { "authority lease not live at session publication" }
        val wallNow = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()
        val deadline = elapsedNow + (lease.expiresAtMillis - wallNow)
        record("F-TV-05", "lease_expires_at_wall_ms", lease.expiresAtMillis)
        record("F-TV-05", "deadline_elapsed_ms", deadline)
        record("F-TV-05", "install_to_deadline_ms", deadline - installedAt)

        val activity = launchPlayer(sessionId)
        S.activityC = activity
        val view = onMain { activity.findViewById<PlayerView>(R.id.archivePlayerView) }
        await("Media3 player attached", 30_000) { onMain { view.player != null } }
        val player = onMain { view.player!! }
        val probe = FrameProbe(player)
        onMain { player.addListener(probe) }
        await("onRenderedFirstFrame", FIRST_FRAME_TIMEOUT) { probe.firstFrame }

        // Keep the player actively rendering across the fixed 60 s authority deadline. The asset is
        // 30.44 s, so user-equivalent seek-backs (DPAD_LEFT = -10 s in the production player) are
        // issued twice before the media can end.
        var seekPath = "DPAD_LEFT"
        fun seekBack(times: Int, label: String) {
            val before = onMain { player.currentPosition }
            runCatching {
                repeat(times) {
                    instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
                    SystemClock.sleep(250)
                }
            }.onFailure { record("F-TV-05", "seek_key_error_$label", it.javaClass.simpleName) }
            SystemClock.sleep(700)
            var after = onMain { player.currentPosition }
            if (after >= before) {
                seekPath = "player.seekTo"
                onMain { player.seekTo((before - 10_000L * times).coerceAtLeast(0)) }
                SystemClock.sleep(700)
                after = onMain { player.currentPosition }
            }
            record("F-TV-05", "seek_${label}_from_ms", before)
            record("F-TV-05", "seek_${label}_to_ms", after)
        }
        while (SystemClock.elapsedRealtime() < deadline - 31_000) SystemClock.sleep(100)
        seekBack(2, "minus_31s")
        while (SystemClock.elapsedRealtime() < deadline - 12_000) SystemClock.sleep(100)
        seekBack(1, "minus_12s")
        record("F-TV-05", "seek_path", seekPath)
        await("playing after seek-backs", 10_000) { onMain { player.isPlaying } }

        while (SystemClock.elapsedRealtime() < deadline - 400) SystemClock.sleep(50)
        val justBefore = sample(player)
        record("F-TV-05", "state_400ms_before_deadline", justBefore.state)
        record("F-TV-05", "position_400ms_before_deadline", justBefore.position)
        record("F-TV-05", "playing_400ms_before_deadline", justBefore.isPlaying)
        record("F-TV-05", "buffered_400ms_before_deadline", justBefore.buffered)

        await("lease expiry dispatched", 15_000) { activity.authorityInvalidations.get() > 0 }
        val invalidatedAt = activity.lastInvalidationElapsedMs
        record("F-TV-05", "invalidated_at_ms", invalidatedAt)
        record("F-TV-05", "invalidated_after_deadline_ms", invalidatedAt - deadline)
        await("player detached after expiry", 15_000) { onMain { view.player == null } }
        record("F-TV-05", "status_text", onMain { activity.findViewById<TextView>(R.id.archivePlayerStatus).text.toString() })
        record("F-TV-05", "session_removed", PlaybackSessionStore.get(sessionId) == null)
        record("F-TV-05", "screenshot", capture("ftv05_expiry"))
        assertTrue("authority watcher never fired on expiry", activity.authorityInvalidations.get() > 0)
        assertTrue("expiry must be dispatched at/after the deadline", invalidatedAt >= deadline - 50)
        assertNull("expired session must be removed", PlaybackSessionStore.get(sessionId))
        recordVerdict(
            "F-TV-05",
            if (justBefore.isPlaying && justBefore.state == Player.STATE_READY) "PASS" else "PARTIAL",
            "expiry dispatched ${invalidatedAt - deadline} ms after the real 60 s lease deadline " +
                "(playing=${justBefore.isPlaying}, state=${justBefore.state}, position=${justBefore.position} ms)",
        )
    }

    // ---------------------------------------------------------------- F-TV-06

    @Test(timeout = 120_000)
    fun t06IsolationAndStability() {
        val composition = requireNotNull(S.compositionC) { "no composition from F-TV-05" }
        val sessionId = requireNotNull(S.sessionIdC) { "no session from F-TV-05" }
        val candidate = requireNotNull(S.candidateC) { "no candidate from F-TV-05" }

        // A consumed (and now expired) composition is one-shot: it must never mint another session.
        assertNull(
            "a consumed composition must never mint a second session",
            runBlocking { composition.prepareSession() },
        )
        assertNull("an unknown session id must not resolve", PlaybackSessionStore.get("ap001f-missing-session"))
        record("F-TV-06", "consumed_composition_reusable", false)

        val relaunch = ArchivePlayerActivity.resolvedIntent(context, sessionId, TITLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Ap001fPlayerActivity.EXTRA_SUBCLASS, true)
        val restarted = instrumentation.startActivitySync(relaunch)
        assertTrue(
            "runner substitution failed: ${restarted.javaClass.name}",
            restarted is Ap001fPlayerActivity,
        )
        val revoked = restarted as Ap001fPlayerActivity
        try {
            SystemClock.sleep(3_000)
            val revokeView = onMain { revoked.findViewById<PlayerView>(R.id.archivePlayerView) }
            val retry = onMain { revoked.findViewById<View>(R.id.archiveRetry) }
            val status = onMain { revoked.findViewById<TextView>(R.id.archivePlayerStatus) }
            record("F-TV-06", "revoked_relaunch_player", onMain { revokeView.player })
            record("F-TV-06", "revoked_relaunch_status", status.text.toString())
            record("F-TV-06", "revoked_relaunch_retry_shown", retry.isShown)
            record("F-TV-06", "revoked_relaunch_factory_calls", revoked.factoryCalls.get())
            record("F-TV-06", "revoked_relaunch_authority_watches", revoked.authorityWatchRegistrations.get())
            record("F-TV-06", "revoked_relaunch_screenshot", capture("ftv06_revoked_relaunch"))
            assertNull("a revoked session must never start Media3", onMain { revokeView.player })
            assertEquals("a revoked session must never build a DataSource", 0, revoked.factoryCalls.get())
            assertEquals(
                "a revoked session must never register an authority watcher",
                0, revoked.authorityWatchRegistrations.get(),
            )
            assertTrue("a revoked session must fail closed with a retry affordance", retry.isShown)
            assertTrue("a revoked session must show an error, got '${status.text}'", status.text.isNotBlank())
        } finally {
            runCatching { onMain { revoked.finish() } }
        }

        assertNull("production candidate provider must stay null", PlaybackCandidateProviders.production())
        assertNull(
            "stale anime candidate must not mint a scoped transport",
            ScopedTransportPolicy.forCandidate(candidate, ReferencePlaybackComposition.MEDIA_URL),
        )
        assertNull(
            "stale anime candidate must not be admitted",
            ScopedPlayerAdmission.authorizedHosts(candidate, AnimePlaybackResolver.ID, candidate.allowedHosts),
        )
        record("F-TV-06", "production_provider", "null")
        record("F-TV-06", "stale_candidate_scope", "null")
        record("F-TV-06", "stale_candidate_admission", "null")
        record("F-TV-06", "shared_prefs_files", sharedPrefsListing())
        // Informational: how many independent compositions this process can install (no session is
        // prepared, so no extra media fetch happens).
        val probeInstall = ReferencePlaybackComposition.installForInternalValidation()
        record("F-TV-06", "second_install_in_process", probeInstall != null)
        probeInstall?.close()
        recordVerdict("F-TV-06", "PASS", "consumed/revoked/session-less Anime paths all fail closed")
    }

    // ---------------------------------------------------------------- helpers

    private fun launchPlayer(sessionId: String): Ap001fPlayerActivity {
        val intent = ArchivePlayerActivity.resolvedIntent(context, sessionId, TITLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Ap001fPlayerActivity.EXTRA_SUBCLASS, true)
        val started = instrumentation.startActivitySync(intent)
        assertTrue(
            "runner substitution failed: ${started.javaClass.name}",
            started is Ap001fPlayerActivity,
        )
        return started as Ap001fPlayerActivity
    }

    private fun leaseOf(sessionId: String): String? =
        PlaybackSessionStore.get(sessionId)?.candidates?.firstOrNull()?.authorityLeaseId

    private fun sharedPrefsListing(): String =
        File(context.applicationInfo.dataDir, "shared_prefs").list()?.sorted()?.joinToString(",") ?: "none"

    private data class PlayerSample(
        val state: Int,
        val position: Long,
        val buffered: Long,
        val duration: Long,
        val isPlaying: Boolean,
    )

    /** -1 = no player attached; -2 = the player instance no longer accepts calls (released). */
    private fun sample(player: Player?): PlayerSample {
        if (player == null) return PlayerSample(-1, -1, -1, -1, false)
        return runCatching {
            onMain {
                PlayerSample(player.playbackState, player.currentPosition, player.bufferedPosition, player.duration, player.isPlaying)
            }
        }.getOrElse { PlayerSample(-2, -2, -2, -2, false) }
    }

    private class FrameProbe(private val player: Player) : Player.Listener {
        @Volatile var firstFrame = false
        @Volatile var firstFrameElapsedMs = 0L
        @Volatile var baselinePosition = -1L
        @Volatile var firstFrameIsPlaying = false
        @Volatile var firstFrameState = -1
        @Volatile var videoWidth = 0
        @Volatile var videoHeight = 0

        override fun onRenderedFirstFrame() {
            if (firstFrame) return
            baselinePosition = runCatching { player.currentPosition }.getOrDefault(-1)
            firstFrameIsPlaying = runCatching { player.isPlaying }.getOrDefault(false)
            firstFrameState = runCatching { player.playbackState }.getOrDefault(-1)
            firstFrameElapsedMs = SystemClock.elapsedRealtime()
            firstFrame = true
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            videoWidth = videoSize.width
            videoHeight = videoSize.height
        }
    }

    private fun <T> onMain(block: () -> T): T {
        var value: T? = null
        var failure: Throwable? = null
        instrumentation.runOnMainSync {
            try {
                value = block()
            } catch (error: Throwable) {
                failure = error
            }
        }
        failure?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return value as T
    }

    private fun await(label: String, timeoutMs: Long = 30_000, predicate: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            if (predicate()) return
            SystemClock.sleep(50)
        }
        fail("Timed out after $timeoutMs ms waiting for: $label")
    }

    private fun capture(label: String): String {
        val shot = instrumentation.uiAutomation.takeScreenshot() ?: return "unavailable"
        val file = File(proofDir(), "$label.png")
        try {
            file.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            shot.recycle()
        }
        return "${file.absolutePath} (${file.length()} B)"
    }

    /**
     * Internal app storage: the host pulls these through `run-as` (the external app dir is not
     * readable by the adb shell on API 30). Nothing here touches shared_prefs/databases.
     */
    private fun proofDir(): File =
        File(context.filesDir, "ap001f-proof").apply { if (!isDirectory) mkdirs() }

    @org.junit.Before
    fun prepareEvidenceDirectory() {
        val dir = proofDir()
        check(dir.isDirectory) { "evidence directory unavailable: $dir" }
    }

    private fun record(area: String, key: String, value: Any?) {
        val line = "$area $key=$value"
        Log.i(TAG, line)
        runCatching { File(proofDir(), "events.log").appendText(line + "\n") }
    }

    private fun recordVerdict(area: String, verdict: String, note: String) {
        val line = "$area VERDICT=$verdict $note"
        Log.i(TAG, line)
        runCatching { File(proofDir(), "verdicts.log").appendText(line + "\n") }
    }

    private object S {
        @Volatile var compositionA: ReferencePlaybackComposition? = null
        @Volatile var candidateA: com.beswatch.app.data.playback.PlaybackCandidate? = null
        @Volatile var sessionIdA: String? = null
        @Volatile var activityA: Ap001fPlayerActivity? = null
        @Volatile var installElapsedA: Long = 0
        @Volatile var compositionB: ReferencePlaybackComposition? = null
        @Volatile var sessionIdB: String? = null
        @Volatile var activityB: Ap001fPlayerActivity? = null
        @Volatile var compositionC: ReferencePlaybackComposition? = null
        @Volatile var candidateC: com.beswatch.app.data.playback.PlaybackCandidate? = null
        @Volatile var sessionIdC: String? = null
        @Volatile var activityC: Ap001fPlayerActivity? = null
        @Volatile var installElapsedC: Long = 0
    }

    private companion object {
        const val TAG = "AP001F"
        const val TITLE = "BESWatch internal reference — 30 seconds"
        const val FIRST_FRAME_TIMEOUT = 45_000L
        const val ADVANCE_TIMEOUT = 20_000L
        const val LEASE_LIFETIME_MS = 60_000L
    }
}
