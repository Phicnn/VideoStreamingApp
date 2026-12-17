package com.beswatch.app.data.playback

import android.os.Looper
import android.view.View
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.beswatch.app.R
import com.beswatch.app.data.library.EpisodeProgressSink
import com.beswatch.app.data.library.MovieProgressSink
import com.beswatch.app.player.PolicyDataSourceFactory
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.util.ReflectionHelpers
import java.io.Closeable
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Actual reference -> existing Activity -> Media3 factory/lifecycle, with response IO mocked.
 * An unrendered native player is not first-frame or position-progression device evidence. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ReferencePlayerIntegrationTest {
    @After fun cleanup() {
        PlaybackSessionStore.clear()
        PlaybackResolverRegistry.clear()
        PlaybackHostRegistry.clear()
    }

    @Test fun referenceReachesNativePlayerWithActualScopedPolicyDataSourceAndRevokes() =
        playerFixture { reference, activity, id ->
            val factory = requireNotNull(activity.selectedFactory)
            assertEquals("PolicyDataSource", factory.createDataSource().javaClass.simpleName)
            val playback = requireNotNull(activity.selectedPlayback)
            assertEquals(ReferencePlaybackComposition.MEDIA_URL, playback.uri)
            assertNotNull(playback.transportPolicy)
            assertEquals(setOf("samplelib.com"), playback.allowedHosts)
            assertTrue(activity.findViewById<PlayerView>(R.id.archivePlayerView).player is ExoPlayer)
            assertFalse(ReflectionHelpers.getField<PlaybackConfirmation>(activity, "resolvedConfirmation").isConfirmed)
            reference.close()
            reference.close()
            assertStopped(activity, id)
        }

    @Test fun referenceExpiryInvokesExistingPlayerLifecycleWithoutFrameOrFurtherRead() =
        playerFixture { _, activity, id ->
            ShadowSystemClock.advanceBy(Duration.ofMillis(60_000))
            activity.timers.toList().forEach { it() }
            assertStopped(activity, id)
        }

    private fun assertStopped(activity: ObservedPlayer, id: String) {
        assertNull(ReflectionHelpers.getField<Any?>(activity, "player"))
        assertNull(activity.findViewById<PlayerView>(R.id.archivePlayerView).player)
        assertEquals(View.INVISIBLE, activity.findViewById<View>(R.id.archivePlayerView).visibility)
        assertNull(PlaybackSessionStore.get(id))
        assertNull(ReflectionHelpers.getField<Any?>(activity, "scopedLifecycle"))
        assertTrue(ReflectionHelpers.getField<Boolean>(activity, "failed"))
        for (field in listOf("progressStore", "sourceProgress", "episodeProgressSink", "movieProgressSink")) {
            assertFalse("$field must remain uninitialized",
                ReflectionHelpers.getField<Lazy<*>>(activity, field + "\$delegate").isInitialized())
        }
    }

    private fun playerFixture(action: (ReferencePlaybackComposition, ObservedPlayer, String) -> Unit) {
        val f = ReferencePlaybackFixture()
        val reference = requireNotNull(f.install())
        val id = runBlocking { requireNotNull(reference.prepareSession()) }
        val controller = Robolectric.buildActivity(ObservedPlayer::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), id, "Internal reference")).create()
        val activity = controller.get()
        activity.fixture = f
        // The REAL verifier and Activity admission run; only scoped response IO is replaced.
        val verifier = ResolvedStreamVerifier(resolve = { f.addresses },
            openConnection = { error("No legacy networking") })
        ReflectionHelpers.getField<BoundedPlaybackTransport>(verifier, "transport").scopedConnections = f.opener
        ReflectionHelpers.setField(activity, "resolvedVerifier", verifier)
        try {
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "startResolvedPlayback")
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (activity.factorySelected.count > 0 && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                activity.factorySelected.await(10, TimeUnit.MILLISECONDS)
            }
            assertEquals("Existing Activity never selected its Media3 data source", 0L, activity.factorySelected.count)
            assertNotNull(ReflectionHelpers.getField<Any?>(activity, "player"))
            action(reference, activity, id)
            assertEquals(0, f.legacyCalls)
            assertNull(PlaybackCandidateProviders.production())
            assertNull(PlaybackHostRegistry.authorizedHosts("stremio-anime", setOf("samplelib.com")))
        } finally {
            reference.close()
            activity.releaseResponse.countDown()
            controller.destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    class ObservedPlayer : ArchivePlayerActivity() {
        internal lateinit var fixture: ReferencePlaybackFixture
        val factorySelected = CountDownLatch(1)
        val releaseResponse = CountDownLatch(1)
        var selectedFactory: PolicyDataSourceFactory? = null
        var selectedPlayback: ResolvedPlayback? = null
        val timers = mutableListOf<() -> Unit>()

        override fun createEpisodeProgressSink(): EpisodeProgressSink? = error("Reference must not access Room")
        override fun createMovieProgressSink(): MovieProgressSink? = error("Reference must not access Room")

        override fun createResolvedDataSourceFactory(playback: ResolvedPlayback): PolicyDataSourceFactory {
            // Keep the EXACT factory chosen by production, including its scoped policy.
            return super.createResolvedDataSourceFactory(playback).also {
                selectedFactory = it
                selectedPlayback = playback
                // Hold synthetic response so a malformed fixture body cannot race lifecycle checks.
                fixture.responding = { check(releaseResponse.await(5, TimeUnit.SECONDS)) }
                fixture.onDisconnect = { releaseResponse.countDown() }
                it.scopedConnections = fixture.opener
                factorySelected.countDown()
            }
        }

        override fun watchScopedAuthority(
            policy: ScopedTransportPolicy, onInvalidated: () -> Unit,
        ): ScopedSessionLifecycle = policy.watch({ _, callback ->
            timers += callback
            Closeable {}
        }, onInvalidated)
    }
}
