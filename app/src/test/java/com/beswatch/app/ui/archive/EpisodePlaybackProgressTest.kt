package com.beswatch.app.ui.archive

import android.os.Looper
import com.beswatch.app.data.library.EpisodeProgressSink
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class EpisodePlaybackProgressTest {
    private val subject = PlaybackSubject.SeriesEpisode(42, 0, 1)

    @Before fun reset() {
        PlaybackSessionStore.clear()
        PlaybackResolverRegistry.clear()
        Fixture.sink = RecordingSink()
    }

    private fun session(): String {
        val candidate = PlaybackCandidate(
            candidateId = "episode-candidate",
            sourceKey = "fixture",
            tmdbKey = subject.libraryKey,
            pageUrl = "https://fixture.test/show",
            capability = PlaybackCapability.DIRECT_HLS,
            resolverId = "fixture-resolver",
            authorization = PlaybackAuthorization.GRANTED,
            allowedHosts = setOf("fixture.test"),
            subject = subject,
        )
        return PlaybackSessionStore.create(
            listOf(candidate),
            "fixture-resolver",
            subject.libraryKey,
            "Dizi S0E1",
            subject = subject,
            startPositionMillis = 5_000,
        )
    }

    @Test fun progressIsNotWrittenBeforeRealConfirmation() {
        val id = session()
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), id, "Dizi S0E1"),
        ).setup()
        val activity = controller.get()
        ReflectionHelpers.callInstanceMethod<Unit>(
            activity,
            "saveResolvedEpisodeProgress",
            ReflectionHelpers.ClassParameter.from(Long::class.javaPrimitiveType, 9_000L),
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, Fixture.sink.saves.size)
        controller.pause().stop().destroy()
    }

    @Test fun confirmedEpisodeWritesExactSubjectAndPositionThroughTheBoundary() {
        val id = session()
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), id, "Dizi S0E1"),
        ).setup()
        val activity = controller.get()
        assertEquals(subject, ReflectionHelpers.getField<PlaybackSubject?>(activity, "resolvedSubject"))
        assertEquals(5_000L, ReflectionHelpers.getField<Long>(activity, "resumePosition"))
        ReflectionHelpers.setField(activity, "resolvedConfirmed", true)
        ReflectionHelpers.callInstanceMethod<Unit>(
            activity,
            "saveResolvedEpisodeProgress",
            ReflectionHelpers.ClassParameter.from(Long::class.javaPrimitiveType, 9_000L),
        )
        val saved = runBlocking {
            withTimeout(2_000) { Fixture.sink.saved.await() }
        }
        assertEquals(42, saved.seriesId)
        assertEquals(0, saved.seasonNumber)
        assertEquals(1, saved.episodeNumber)
        assertEquals(9_000L, saved.position)
        assertEquals("Dizi S0E1", saved.title)
        assertFalse(saved.posterUrl != null)
        assertTrue(Fixture.sink.saves.size == 1)
        controller.pause().stop().destroy()
    }

    @Test fun pauseOrLifecycleRememberUsesConfirmedPlayerPosition() {
        val id = session()
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), id, "Dizi S0E1"),
        ).setup()
        val activity = controller.get()
        ReflectionHelpers.setField(activity, "resolvedConfirmed", true)
        val player = androidx.media3.exoplayer.ExoPlayer.Builder(activity).build()
        player.seekTo(7_000L)
        ReflectionHelpers.setField(activity, "player", player)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "rememberPosition")
        val saved = runBlocking { withTimeout(2_000) { Fixture.sink.saved.await() } }
        assertEquals(7_000L, saved.position)
        assertEquals(0, saved.seasonNumber)
        assertEquals(1, saved.episodeNumber)
        controller.pause().stop().destroy()
    }

    @Test fun movieSessionNeverTouchesEpisodeProgressBoundary() {
        val movie = PlaybackSubject.Movie(42)
        val candidate = PlaybackCandidate(
            candidateId = "movie-candidate",
            sourceKey = "fixture",
            tmdbKey = movie.libraryKey,
            pageUrl = "https://fixture.test/movie",
            resolverId = "fixture-resolver",
            authorization = PlaybackAuthorization.GRANTED,
            allowedHosts = setOf("fixture.test"),
            subject = movie,
        )
        val id = PlaybackSessionStore.create(
            listOf(candidate), "fixture-resolver", movie.libraryKey, "Film",
            subject = movie,
        )
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), id, "Film"),
        ).setup()
        val activity = controller.get()
        ReflectionHelpers.setField(activity, "resolvedConfirmed", true)
        ReflectionHelpers.callInstanceMethod<Unit>(
            activity,
            "saveResolvedEpisodeProgress",
            ReflectionHelpers.ClassParameter.from(Long::class.javaPrimitiveType, 9_000L),
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, Fixture.sink.saves.size)
        controller.pause().stop().destroy()
    }

    class Fixture : ArchivePlayerActivity() {
        override fun createEpisodeProgressSink(): EpisodeProgressSink = sink

        companion object {
            lateinit var sink: RecordingSink
        }
    }

    class RecordingSink : EpisodeProgressSink {
        data class Saved(
            val seriesId: Int,
            val seasonNumber: Int,
            val episodeNumber: Int,
            val position: Long,
            val title: String?,
            val posterUrl: String?,
        )

        val saves = mutableListOf<Saved>()
        val saved = CompletableDeferred<Saved>()

        override suspend fun loadEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Long = 0

        override suspend fun saveEpisodeProgress(
            seriesId: Int,
            seasonNumber: Int,
            episodeNumber: Int,
            position: Long,
            title: String?,
            posterUrl: String?,
        ): Result<Unit> {
            val value = Saved(seriesId, seasonNumber, episodeNumber, position, title, posterUrl)
            saves += value
            saved.complete(value)
            return Result.success(Unit)
        }
    }
}
