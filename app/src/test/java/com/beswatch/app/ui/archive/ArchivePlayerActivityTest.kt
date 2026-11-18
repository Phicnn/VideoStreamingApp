package com.beswatch.app.ui.archive

import android.os.Bundle
import android.os.Looper
import android.view.InputEvent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import com.beswatch.app.R
import com.beswatch.app.data.archive.PlaybackDescriptor
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.player.ExternalSubtitle
import com.beswatch.app.player.ExternalSubtitles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ArchivePlayerActivityTest {
    @Test fun resolvedIntentCarriesOnlyTheOpaqueSessionId() {
        val candidate = com.beswatch.app.data.playback.PlaybackCandidate(
            candidateId = "candidate",
            sourceKey = "fixture",
            tmdbKey = "tmdb:movie:42",
            pageUrl = "https://fixture.test/movie",
            resolverId = "fixture",
            authorization = com.beswatch.app.data.playback.PlaybackAuthorization.GRANTED,
            allowedHosts = setOf("fixture.test"),
        )
        val session = com.beswatch.app.data.playback.PlaybackSessionStore.create(
            listOf(candidate), "fixture", "tmdb:movie:42", "Film",
        )
        val intent = ArchivePlayerActivity.resolvedIntent(RuntimeEnvironment.getApplication(), session, "Film")
        assertTrue(intent.hasExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION))
        assertFalse(intent.hasExtra(ArchivePlayerActivity.EXTRA_STREAM))
        assertFalse(intent.extras?.keySet()?.any { it.contains("http", true) } == true)
        com.beswatch.app.data.playback.PlaybackSessionStore.remove(session)
    }

    @Test fun sourceResumeWaitsForRealFiniteSeekableVodTimeline() {
        val controller = player()
        val activity = controller.get()
        val vod = SinglePeriodTimeline(100_000_000L, true, false, false, null,
            MediaItem.fromUri("https://fixture.invalid/movie.mp4"))
        var timeline: Timeline = Timeline.EMPTY
        var live = false
        var dynamic = false
        var seekable = true
        var duration = 100_000L
        val seeks = mutableListOf<Long>()
        val fixture = java.lang.reflect.Proxy.newProxyInstance(Player::class.java.classLoader,
            arrayOf(Player::class.java)) { _, method, arguments ->
            when (method.name) {
                "getCurrentTimeline" -> timeline
                "getCurrentMediaItemIndex" -> 0
                "getDuration" -> duration
                "isCurrentMediaItemLive" -> live
                "isCurrentMediaItemDynamic" -> dynamic
                "isCurrentMediaItemSeekable" -> seekable
                "seekTo" -> { seeks += arguments!![0] as Long; null }
                else -> throw AssertionError("Unexpected player call: ${method.name}")
            }
        } as Player
        ReflectionHelpers.setField(activity, "sourceSeekPending", true)
        ReflectionHelpers.setField(activity, "resumePosition", 45000L)
        fun tryRestore() = ReflectionHelpers.callInstanceMethod<Unit>(activity, "restoreSourcePosition",
            ClassParameter.from(Player::class.java, fixture))
        tryRestore()
        timeline = vod
        live = true; tryRestore(); live = false
        dynamic = true; tryRestore(); dynamic = false
        seekable = false; tryRestore(); seekable = true
        duration = C.TIME_UNSET; tryRestore(); duration = 100_000L
        assertTrue(seeks.isEmpty())
        tryRestore(); tryRestore()
        assertEquals(listOf(45000L), seeks)
        controller.pause().stop().destroy()
    }

    @Test fun resumeSubtitleMatchRequiresDatedSourceAndCachesOnlyVerifiedMovie() = runBlocking {
        val state = ArchiveSubtitleState()
        val source = PlaybackDescriptor("https://fixture.test/movie.mp4", "video/mp4", "The Film", "1931-03-06")
        val match = TmdbMovie(42, "Bir Film", "The Film", "1931", null, null, 0,
            emptyList(), emptyList(), emptyList(), null, null)
        assertTrue(source.canMatchSubtitleMovie())
        assertNull(state.resolvedMovieId(source))
        assertNull(state.resolveMovieId(source.copy(sourceDate = null)) { _, _ -> error("Undated lookup attempted") })
        assertNull(state.resolveMovieId(source) { _, _ -> null })
        assertNull(state.resolveMovieId(source) { _, _ -> match.copy(year = "1932") })
        assertNull(state.resolveMovieId(source) { _, _ -> match.copy(originalTitle = "Another Film") })
        assertNull(state.resolvedMovieId(source))
        assertEquals(42, state.resolveMovieId(source) { title, date ->
            assertEquals("The Film", title)
            assertEquals("1931-03-06", date)
            match
        })
        assertEquals(42, state.resolveMovieId(source.copy()) { _, _ -> error("Cached movie should be reused") })
        val revised = source.copy(sourceDate = "1932")
        assertNull(state.resolvedMovieId(revised))
        assertEquals(43, state.resolveMovieId(revised) { _, _ -> match.copy(id = 43, year = "1932") })
    }

    @Test fun attachingExternalSubtitleKeepsMediaAndPausedPositionAndRemapsNativeOverrides() {
        val controller = player()
        val activity = controller.get()
        val audio = TrackGroup("audio", Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AAC).build())
        val video = TrackGroup("video", Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build())
        val audioOverride = TrackSelectionOverride(audio, 0)
        val videoOverride = TrackSelectionOverride(video, 0)
        var parameters = TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT.buildUpon().addOverride(audioOverride)
            .addOverride(videoOverride).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        val original = MediaItem.fromUri("https://fixture.test/movie.mp4")
        var media = original
        var position = 0L
        var playWhenReady: Boolean? = null
        var prepares = 0
        val fixture = java.lang.reflect.Proxy.newProxyInstance(Player::class.java.classLoader,
            arrayOf(Player::class.java)) { _, method, arguments ->
            when (method.name) {
                "getCurrentMediaItem" -> media
                "getCurrentPosition" -> 45000L
                "getPlayWhenReady" -> false
                "getTrackSelectionParameters" -> parameters
                "setMediaItem" -> { media = arguments!![0] as MediaItem; position = arguments[1] as Long; null }
                "setTrackSelectionParameters" -> { parameters = arguments!![0] as TrackSelectionParameters; null }
                "setPlayWhenReady" -> { playWhenReady = arguments!![0] as Boolean; null }
                "prepare" -> { prepares++; null }
                else -> throw AssertionError("Unexpected player call: ${method.name}")
            }
        } as Player
        val subtitle = ExternalSubtitle("12345678-aaaa-bbbb-cccc-123456789012", MimeTypes.APPLICATION_SUBRIP, "Film")
        ReflectionHelpers.setField(activity, "positionReady", true)
        assertTrue(ReflectionHelpers.callInstanceMethod<Boolean>(activity, "applyExternalSubtitle",
            ClassParameter.from(Player::class.java, fixture), ClassParameter.from(ExternalSubtitle::class.java, subtitle),
            ClassParameter.from(ByteArray::class.java, "fixture".toByteArray())))
        assertEquals(original.localConfiguration!!.uri, media.localConfiguration!!.uri)
        val configuration = media.localConfiguration!!.subtitleConfigurations.single()
        assertEquals(subtitle.id, configuration.id)
        assertEquals("tr", configuration.language)
        assertEquals("Harici · Türkçe", configuration.label)
        assertEquals(45000L, position)
        assertEquals(false, playWhenReady)
        assertEquals(1, prepares)
        assertFalse(C.TRACK_TYPE_TEXT in parameters.disabledTrackTypes)
        assertEquals(setOf("0:audio", "0:video"), parameters.overrides.keys.map { it.id }.toSet())
        val external = TrackGroup("1:${subtitle.id}", Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_SUBRIP).build())
        val restored = remapArchiveSubtitleParameters(parameters.buildUpon()
            .addOverride(TrackSelectionOverride(external, 0)).build(), enteringMerge = false)
        assertEquals(setOf(audioOverride, videoOverride), restored.overrides.values.toSet())
        controller.pause().stop().destroy()
    }

    @Test fun externalResponseOnlyAcceptsOpaqueIdsTurkishAndSupportedFormats() {
        val data = """[
            {"id":"12345678-aaaa-bbbb-cccc-123456789012","language":"tr","format":"srt","release":"Film"},
            {"id":"12345678-aaaa-bbbb-cccc-123456789012","language":"tr","format":"srt"},
            {"id":"https://fixture.test/signed","language":"tr","format":"srt"},
            {"id":"22345678-aaaa-bbbb-cccc-123456789012","language":"en","format":"vtt"},
            {"id":"32345678-aaaa-bbbb-cccc-123456789012","language":"tr","format":"ass"}
        ]"""
        assertEquals(listOf(ExternalSubtitle("12345678-aaaa-bbbb-cccc-123456789012",
            MimeTypes.APPLICATION_SUBRIP, "Film")), ExternalSubtitles.parse(data))
        val direct = ArchivePlayerActivity.streamIntent(RuntimeEnvironment.getApplication(), "https://fixture.test/movie.mp4", "Film")!!
        assertFalse(ArchivePlayerActivity.isSubtitleArchiveLaunch(direct, enabled = true))
        assertNull(ArchivePlayerActivity.validatedSubtitleMovieId(direct, enabled = true))
    }

    @Test fun bottomControlsBelongToNativeBarAndUseRemoteFocusOnTv() {
        assertNativeBottomControls()
    }

    @Test @Config(qualifiers = "w320dp-h640dp-port-mdpi")
    fun bottomControlsUseNativeOverflowWithoutCoveringTimeOnNarrowScreen() {
        assertNativeBottomControls(forceOverflow = true)
    }

    private fun assertNativeBottomControls(forceOverflow: Boolean = false) {
        val controller = player(); val activity = controller.get()
        val surface = activity.findViewById<PlayerView>(R.id.archivePlayerView)
        if (forceOverflow) {
            // Reserve a long timestamp/large-text footprint, then let a real width change trigger
            // Media3's own overflow layout rather than moving any native controls in the test.
            val time = surface.findViewById<View>(androidx.media3.ui.R.id.exo_time)
            time.layoutParams = time.layoutParams.apply { width = 220 }
            val native = surface.findViewById<View>(androidx.media3.ui.R.id.exo_controller)
            native.layoutParams = native.layoutParams.apply { width = 319 }
        }
        surface.showController(); layout(activity)
        val resize = activity.findViewById<ImageButton>(R.id.archiveResize)
        val tracks = activity.findViewById<ImageButton>(R.id.archiveTracks)
        val bottom = surface.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_bottom_bar)
        val chrome = activity.findViewById<ViewGroup>(R.id.archivePlayerChrome)
        fun contains(parent: ViewGroup, child: View): Boolean =
            child.parent == parent || (child.parent as? ViewGroup)?.let { contains(parent, it) } == true
        assertTrue(contains(bottom, resize)); assertTrue(contains(bottom, tracks))
        assertFalse(contains(chrome, resize)); assertFalse(contains(chrome, tracks))
        val extra = surface.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_extra_controls)
        if (forceOverflow) assertTrue(contains(extra, resize) && contains(extra, tracks))
        if (contains(extra, resize) || contains(extra, tracks)) {
            val overflow = surface.findViewById<View>(androidx.media3.ui.R.id.exo_overflow_show)
            assertTrue(overflow.isShown); overflow.performClick()
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300)); layout(activity)
        }
        for (control in listOf(resize, tracks)) {
            assertTrue(control.isShown)
            val controlRect = android.graphics.Rect(); val bottomRect = android.graphics.Rect()
            control.getGlobalVisibleRect(controlRect); bottom.getGlobalVisibleRect(bottomRect)
            assertTrue(controlRect.width() >= 48 && controlRect.height() >= 48)
            assertTrue(bottomRect.contains(controlRect))
            val time = surface.findViewById<View>(androidx.media3.ui.R.id.exo_time)
            if (time.isShown && time.alpha > 0f) {
                val timeRect = android.graphics.Rect(); time.getGlobalVisibleRect(timeRect)
                assertFalse(android.graphics.Rect.intersects(timeRect, controlRect))
            }
        }
        assertEquals(activity.getString(R.string.player_track_options), tracks.contentDescription)
        tracks.isEnabled = true // Focus-only fixture; does not fabricate player tracks.
        resize.requestFocus(); key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(tracks.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_LEFT); assertTrue(resize.hasFocus())
        surface.hideController()
        assertFalse(resize.isShown); assertFalse(tracks.isShown)
        surface.showController(); layout(activity)
        assertTrue(resize.isShown)
        controller.pause().stop().destroy()
    }

    @Test fun trackPopupSuspendsControllerTimeoutAcrossStagesAndRestoresItOnClose() {
        val controller = player(); val activity = controller.get()
        val surface = activity.findViewById<PlayerView>(R.id.archivePlayerView)
        val controls = ReflectionHelpers.getField<com.beswatch.app.player.PlayerTrackControls>(activity, "trackControls")
        val format = androidx.media3.common.Format.Builder().setSampleMimeType("video/avc").setHeight(720).build()
        val tracks = androidx.media3.common.Tracks(listOf(androidx.media3.common.Tracks.Group(
            androidx.media3.common.TrackGroup(format), false, intArrayOf(androidx.media3.common.C.FORMAT_HANDLED), booleanArrayOf(true))))
        val fake = java.lang.reflect.Proxy.newProxyInstance(androidx.media3.common.Player::class.java.classLoader,
            arrayOf(androidx.media3.common.Player::class.java)) { _, method, _ ->
            when (method.name) {
                "isCommandAvailable" -> true
                "getCurrentTracks" -> tracks
                "getTrackSelectionParameters" -> androidx.media3.common.TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT
                "addListener", "removeListener" -> null
                else -> throw AssertionError("Unexpected player call: " + method.name)
            }
        } as androidx.media3.common.Player
        controls.attach(fake)
        surface.showController(); layout(activity)
        surface.controllerShowTimeoutMs = 3200
        activity.findViewById<View>(R.id.archiveTracks).performClick()
        val popup = ReflectionHelpers.getField<android.widget.PopupWindow>(controls, "popup")
        assertTrue(popup.isShowing)
        assertEquals(0, surface.controllerShowTimeoutMs)
        assertTrue(surface.isControllerFullyVisible)
        val rows = (popup.contentView as android.widget.ScrollView).getChildAt(0) as android.widget.LinearLayout
        rows.getChildAt(0).performClick()
        assertTrue(popup.isShowing); assertEquals(0, surface.controllerShowTimeoutMs)
        popup.dismiss() // Native Back returns to categories without resetting the timeout.
        assertTrue(popup.isShowing); assertEquals(0, surface.controllerShowTimeoutMs)
        popup.dismiss(); shadowOf(Looper.getMainLooper()).idle()
        assertFalse(popup.isShowing)
        assertEquals(3200, surface.controllerShowTimeoutMs)
        controller.pause().stop().destroy()
    }

    @Test fun sessionTrackChoicesSurviveBackgroundPlayerReleaseWithoutPersistingPreferences() {
        val intent = ArchivePlayerActivity.streamIntent(RuntimeEnvironment.getApplication(), "https://cdn.invalid/movie.mp4", "Movie")!!
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).setup()
        val activity = controller.get()
        val first = ReflectionHelpers.getField<ExoPlayer>(activity, "player")
        first.trackSelectionParameters = first.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
        controller.pause().stop()
        assertNull(activity.findViewById<PlayerView>(R.id.archivePlayerView).player)
        controller.restart().start().resume()
        val second = ReflectionHelpers.getField<ExoPlayer>(activity, "player")
        assertNotSame(first, second)
        assertTrue(androidx.media3.common.C.TRACK_TYPE_TEXT in second.trackSelectionParameters.disabledTrackTypes)
        assertStoreUnused(activity)
        controller.pause().stop().destroy()
    }

    @Test fun directStreamFactoryValidatesUrlsAndRejectsAmbiguousArchiveExtras() {
        val context = RuntimeEnvironment.getApplication()
        for (url in listOf("https://cdn.invalid/movie.mp4?sig=one", "http://cdn.invalid/live.m3u8")) {
            val target = ArchivePlayerActivity.streamIntent(context, url, "Video")!!
            assertEquals(ArchivePlayerActivity::class.java.name, target.component?.className)
            assertEquals(url, ArchivePlayerActivity.validatedStream(target))
            assertFalse(target.hasExtra(EXTRA_ARCHIVE_IDENTIFIER))
            assertFalse(target.hasExtra(ArchivePlayerActivity.EXTRA_START_OVER))
            target.putExtra(EXTRA_ARCHIVE_IDENTIFIER, "film")
            assertNull(ArchivePlayerActivity.validatedStream(target))
        }
        for (url in listOf("", "file:///video", "javascript:alert(1)", "https://user:secret@cdn.invalid/video", "https://cdn.invalid:0/video", "https://cdn.invalid:99999/video"))
            assertNull(ArchivePlayerActivity.streamIntent(context, url, "Video"))
        val target = ArchivePlayerActivity.streamIntent(context, "https://cdn.invalid/video", "Video")!!
            .putExtra(ArchivePlayerActivity.EXTRA_START_OVER, false)
        assertNull(ArchivePlayerActivity.validatedStream(target))
    }

    @Test fun playerSurfaceOwnsInitialFocusSoTheFirstOkDoesNotLeaveThePlayer() {
        val intent = ArchivePlayerActivity.streamIntent(
            RuntimeEnvironment.getApplication(), "https://cdn.invalid/video.mp4", "Stream title")!!
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).setup().visible()
        val activity = controller.get()
        assertFalse(ReflectionHelpers.getField<Boolean>(activity, "failed"))
        assertTrue(activity.findViewById<View>(R.id.archivePlayerView).hasFocus())
        assertFalse(activity.findViewById<View>(R.id.archiveBack).hasFocus())
        controller.pause().stop().destroy()
    }
    @Test fun trackSelectionSurvivesActivityRecreationThroughSavedState() {
        val intent = ArchivePlayerActivity.streamIntent(
            RuntimeEnvironment.getApplication(), "https://cdn.invalid/video.mp4", "Stream title")!!
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).setup().visible()
        val activity = controller.get()
        val params = androidx.media3.common.TrackSelectionParameters.Builder(activity)
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true)
            .build()
        // The real user choice lives on the player; the field is the session fallback. Cover both.
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle()
        ReflectionHelpers.getField<androidx.media3.exoplayer.ExoPlayer?>(activity, "player")
            ?.let { it.trackSelectionParameters = params }
        ReflectionHelpers.setField(activity, "sessionTrackParameters", params)
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        assertTrue("saved state must carry the track choice",
            state.containsKey("com.beswatch.app.player.TRACK_SELECTION"))
        val recreated = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent)
            .create(state).start().resume().visible()
        val restored = ReflectionHelpers.getField<androidx.media3.common.TrackSelectionParameters?>(
            recreated.get(), "sessionTrackParameters")
        assertNotNull("recreated activity must restore the track parameters", restored)
        assertTrue(restored!!.disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_TEXT))
        recreated.pause().stop().destroy()
    }
    @Test fun dpadOpensTheControlRowAndUpReturnsToTheSurface() {
        val intent = ArchivePlayerActivity.streamIntent(
            RuntimeEnvironment.getApplication(), "https://cdn.invalid/video.mp4", "Stream title")!!
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).setup().visible()
        val activity = controller.get()
        val surface = activity.findViewById<View>(R.id.archivePlayerView)
        val playPause = surface.findViewById<View>(androidx.media3.ui.R.id.exo_play_pause)
        assertNotNull("the controller must expose a primary control", playPause)
        surface.requestFocus()
        assertTrue("Down must open the control row",
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)))
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("the primary control must take focus", playPause!!.hasFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP))
        assertTrue("Up must return to the surface", surface.hasFocus())
        controller.pause().stop().destroy()
    }
    @Test fun invalidDirectStreamCannotFallBackToArchiveIdentifier() {
        val intent = ArchivePlayerActivity.intent(RuntimeEnvironment.getApplication(), "film")
            .putExtra(ArchivePlayerActivity.EXTRA_STREAM, "file:///video")
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).setup()
        val activity = controller.get()
        assertTrue(ReflectionHelpers.getField<Boolean>(activity, "failed"))
        assertNull(ReflectionHelpers.getField<ExoPlayer?>(activity, "player"))
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveRetry).visibility)
        assertStoreUnused(activity)
        controller.pause().stop().destroy()
        assertStoreUnused(activity)
    }

    @Test fun directStreamRetryCreatesSamePlayerWithoutArchiveLookupAndReleasesOnStop() {
        val intent = ArchivePlayerActivity.streamIntent(RuntimeEnvironment.getApplication(), "https://cdn.invalid/video.m3u8?sig=private", "Stream title")!!
        val state = Bundle().apply { putBoolean("failed", true); putLong("position", 18_000); putBoolean("playWhenReady", false) }
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create(state).start().resume()
        val activity = controller.get()
        activity.findViewById<View>(R.id.archiveRetry).performClick()
        val instance = ReflectionHelpers.getField<ExoPlayer>(activity, "player")
        assertSame(instance, activity.findViewById<PlayerView>(R.id.archivePlayerView).player)
        assertEquals("https://cdn.invalid/video.m3u8?sig=private", instance.currentMediaItem!!.localConfiguration!!.uri.toString())
        assertEquals("Stream title", instance.currentMediaItem!!.mediaMetadata.title)
        assertEquals(18_000L, instance.currentPosition)
        assertFalse(instance.playWhenReady)
        assertStoreUnused(activity)
        controller.pause().stop()
        assertNull(ReflectionHelpers.getField<ExoPlayer?>(activity, "player"))
        assertNull(activity.findViewById<PlayerView>(R.id.archivePlayerView).player)
        assertStoreUnused(activity)
        controller.destroy()
    }

    @Test fun directPositionsStayInBundleWithoutArchivePersistenceIncludingCompletionReset() {
        for (ended in listOf(false, true)) {
            val intent = ArchivePlayerActivity.streamIntent(RuntimeEnvironment.getApplication(), "https://cdn.invalid/movie.mp4?private=one", "Movie")!!
            val state = Bundle().apply { putBoolean("failed", true); putLong("position", 3_000) }
            val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create(state).start().resume()
            val activity = controller.get()
            val instance = ExoPlayer.Builder(activity).build()
            instance.seekTo(12_000)
            ReflectionHelpers.setField(activity, "player", instance)
            ReflectionHelpers.setField(activity, "positionReady", true)
            ReflectionHelpers.setField(activity, "playbackEnded", ended)
            // Both STATE_ENDED reset branches use this same guarded write entry.
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "saveProgress", ClassParameter.from(Long::class.javaPrimitiveType, 0L))
            val saved = Bundle()
            controller.pause().saveInstanceState(saved).stop().destroy()
            assertEquals(if (ended) 0L else 12_000L, saved.getLong("position"))
            assertFalse(saved.keySet().any { it.contains("stream", true) || it.contains("url", true) })
            assertStoreUnused(activity)
            val recreated = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create(saved).start().resume()
            assertEquals(saved.getLong("position"), ReflectionHelpers.getField<Long>(recreated.get(), "resumePosition"))
            assertStoreUnused(recreated.get())
            recreated.pause().stop().destroy()
        }
    }

    @Test fun directFailureKeepsSharedResizeFocusAndBackControlsAcrossRecreation() {
        val intent = ArchivePlayerActivity.streamIntent(RuntimeEnvironment.getApplication(), "https://cdn.invalid/movie.mp4", "Movie")!!
        val state = Bundle().apply { putBoolean("failed", true); putLong("position", 42_000) }
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create(state).start().resume().visible()
        val activity = controller.get(); layout(activity)
        val resize = activity.findViewById<ImageButton>(R.id.archiveResize)
        val surface = activity.findViewById<PlayerView>(R.id.archivePlayerView)
        surface.showController(); layout(activity)
        resize.requestFocus(); key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, activity.findViewById<PlayerView>(R.id.archivePlayerView).resizeMode)
        assertTrue(activity.findViewById<View>(R.id.archiveRetry).isShown)
        val saved = Bundle()
        controller.pause().saveInstanceState(saved).stop().destroy()
        val recreated = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create(saved).start().resume().visible()
        layout(recreated.get())
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, recreated.get().findViewById<PlayerView>(R.id.archivePlayerView).resizeMode)
        assertEquals(42_000L, ReflectionHelpers.getField<Long>(recreated.get(), "resumePosition"))
        recreated.get().findViewById<View>(R.id.archiveBack).performClick()
        assertTrue(recreated.get().isFinishing)
        assertStoreUnused(recreated.get())
        recreated.pause().stop().destroy()
    }

    private fun assertStoreUnused(activity: ArchivePlayerActivity) {
        val store = ReflectionHelpers.getField<Lazy<*>>(activity, "progressStore" + 36.toChar() + "delegate")
        assertFalse("Direct streams must never initialize Archive persistence", store.isInitialized())
    }

    @Test fun freshStartOverKeepsPendingZeroThroughFailureAndRecreation() {
        val intent = ArchivePlayerActivity.intent(RuntimeEnvironment.getApplication(), "invalid:id", true)
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create().start().resume()
        assertTrue(ReflectionHelpers.getField<Boolean>(controller.get(), "progressLoaded"))
        assertEquals(0L, ReflectionHelpers.getField<Long>(controller.get(), "resumePosition"))
        assertTrue(ReflectionHelpers.getField<Boolean>(controller.get(), "failed"))
        val saved = Bundle()
        controller.pause().saveInstanceState(saved).stop().destroy()
        assertTrue(saved.containsKey("position"))
        assertEquals(0L, saved.getLong("position"))
        val recreated = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create(saved).start().resume()
        assertTrue(ReflectionHelpers.getField<Boolean>(recreated.get(), "progressLoaded"))
        assertEquals(0L, ReflectionHelpers.getField<Long>(recreated.get(), "resumePosition"))
        recreated.pause().stop().destroy()
    }

    @Test fun startOverExtraCannotResetRestoredProgressOnRetryOrBackgroundReturn() {
        val intent = ArchivePlayerActivity.intent(RuntimeEnvironment.getApplication(), "invalid:id", true)
        val state = Bundle().apply { putBoolean("failed", true); putLong("position", 18_000) }
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java, intent).create(state).start().resume()
        val activity = controller.get()
        assertEquals(18_000L, ReflectionHelpers.getField<Long>(activity, "resumePosition"))
        activity.findViewById<Button>(R.id.archiveRetry).performClick()
        assertEquals(18_000L, ReflectionHelpers.getField<Long>(activity, "resumePosition"))
        controller.pause().stop().start().resume()
        assertEquals(18_000L, ReflectionHelpers.getField<Long>(activity, "resumePosition"))
        controller.pause().stop().destroy()
    }

    @Test fun readyPauseCapturesSeekButCompletedPauseKeepsRestartPosition() {
        for (ended in listOf(false, true)) {
            val state = Bundle().apply { putBoolean("failed", true); putLong("position", 3_000) }
            val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java).create(state).start().resume()
            val activity = controller.get()
            val instance = ExoPlayer.Builder(activity).build()
            instance.seekTo(12_000)
            ReflectionHelpers.setField(activity, "player", instance)
            ReflectionHelpers.setField(activity, "positionReady", true)
            ReflectionHelpers.setField(activity, "playbackEnded", ended)
            val saved = Bundle()
            controller.pause().saveInstanceState(saved).stop().destroy()
            assertEquals(if (ended) 0L else 12_000L, saved.getLong("position"))
        }
    }

    @Test fun preReadyPlayerCannotOverwriteRestoredPositionDuringPauseOrRetry() {
        val state = Bundle().apply { putBoolean("failed", true); putLong("position", 42_000) }
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java).create(state).start().resume()
        val activity = controller.get()
        val instance = ExoPlayer.Builder(activity).build()
        ReflectionHelpers.setField(activity, "player", instance)
        val saved = Bundle()
        controller.pause().saveInstanceState(saved).stop()
        assertEquals(42_000L, saved.getLong("position"))
        assertEquals(42_000L, ReflectionHelpers.getField<Long>(activity, "resumePosition"))
        controller.destroy()
    }

    @Test fun interruptedInitialLoadDoesNotSavePlaceholderZeroAsRestoredProgress() {
        val state = Bundle().apply { putBoolean("failed", true) }
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java).create(state).start().resume()
        val saved = Bundle()
        controller.pause().saveInstanceState(saved).stop().destroy()
        assertFalse(saved.containsKey("position"))
    }

    @Test fun negativeBundlePositionRestartsAtZero() {
        val state = Bundle().apply { putBoolean("failed", true); putLong("position", -1) }
        val controller = Robolectric.buildActivity(ArchivePlayerActivity::class.java).create(state).start().resume()
        assertEquals(0L, ReflectionHelpers.getField<Long>(controller.get(), "resumePosition"))
        controller.pause().stop().destroy()
    }

    @Test fun fitZoomToggleAndLabelsSurviveRecreationAndReturnToFit() {
        val player = player()
        val activity = player.get()
        val surface = activity.findViewById<PlayerView>(R.id.archivePlayerView)
        val resize = activity.findViewById<ImageButton>(R.id.archiveResize)
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, surface.resizeMode)
        assertEquals(activity.getString(R.string.archive_fill_screen_description), resize.contentDescription)
        surface.showController(); layout(activity)
        resize.requestFocus()
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, surface.resizeMode)
        assertEquals(activity.getString(R.string.archive_keep_aspect), resize.contentDescription.toString())
        assertFalse(textViews(root(activity)).any { it.text.toString() == activity.getString(R.string.archive_fill_screen_notice) && it.isShown })
        val state = Bundle()
        player.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(ArchivePlayerActivity::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        val restoredSurface = recreated.get().findViewById<PlayerView>(R.id.archivePlayerView)
        val restoredResize = recreated.get().findViewById<ImageButton>(R.id.archiveResize)
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, restoredSurface.resizeMode)
        assertEquals(recreated.get().getString(R.string.archive_keep_aspect), restoredResize.contentDescription.toString())
        restoredResize.performClick()
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, restoredSurface.resizeMode)
        assertEquals(recreated.get().getString(R.string.archive_fill_screen_description), restoredResize.contentDescription.toString())
        recreated.pause().stop().destroy()
    }

    @Test fun surfaceFillsRootWhileInsetsApplyOnlyToOverlayAndController() {
        val player = player()
        val activity = player.get()
        val root = root(activity)
        val surface = activity.findViewById<PlayerView>(R.id.archivePlayerView)
        fun assertFullSurface() {
            assertTrue(root.width > 0 && root.height > 0)
            assertEquals(0, surface.left)
            assertEquals(0, surface.top)
            assertEquals(root.width, surface.width)
            assertEquals(root.height, surface.height)
        }
        assertFullSurface()
        val safe = Insets.of(9, 13, 17, 19)
        ViewCompat.dispatchApplyWindowInsets(root, WindowInsetsCompat.Builder()
            .setInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(), safe).build())
        layout(activity)
        val overlays = activity.findViewById<View>(R.id.archivePlayerOverlays)
        val gutter = activity.resources.getDimensionPixelSize(R.dimen.catalog_gutter)
        assertEquals(listOf(9 + gutter, 13 + gutter, 17 + gutter, 19 + gutter),
            listOf(overlays.paddingLeft, overlays.paddingTop, overlays.paddingRight, overlays.paddingBottom))
        val controller = surface.findViewById<View>(androidx.media3.ui.R.id.exo_controller)
        assertEquals(listOf(9, 13, 17, 19), listOf(controller.paddingLeft, controller.paddingTop, controller.paddingRight, controller.paddingBottom))
        surface.hideController()
        assertFullSurface()
        player.pause().stop().destroy()
    }

    @Test fun hiddenMediaControllerKeepsErrorActionsReachableByDpadAndBackExits() {
        val player = player()
        val activity = player.get()
        val surface = activity.findViewById<PlayerView>(R.id.archivePlayerView)
        val back = activity.findViewById<Button>(R.id.archiveBack)
        val resize = activity.findViewById<ImageButton>(R.id.archiveResize)
        val retry = activity.findViewById<Button>(R.id.archiveRetry)
        surface.showController()
        surface.hideController()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archivePlayerChrome).visibility)
        assertTrue(retry.isShown)
        back.requestFocus()
        assertFalse(resize.isShown)
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(retry.hasFocus())
        // No identifier is supplied: Retry fails local validation before any repository/network work.
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(activity.getString(R.string.archive_error_unavailable), activity.findViewById<TextView>(R.id.archivePlayerStatus).text.toString())
        assertEquals(View.GONE, retry.visibility)
        assertTrue(surface.hasFocus())
        assertTrue(surface.isShown)
        assertFalse(retry.hasFocus())
        key(activity, KeyEvent.KEYCODE_BACK)
        assertTrue(activity.isFinishing)
        player.pause().stop().destroy()
    }

    private fun player(): ActivityController<ArchivePlayerActivity> {
        // A restored failure prevents onStart from resolving media; these are UI fixtures, not decoding tests.
        val state = Bundle().apply { putBoolean("failed", true) }
        return Robolectric.buildActivity(ArchivePlayerActivity::class.java).create(state).start().resume().visible().also { layout(it.get()) }
    }

    private fun root(activity: ArchivePlayerActivity) = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun layout(activity: ArchivePlayerActivity) {
        val decor = activity.window.decorView
        val root = ReflectionHelpers.callInstanceMethod<Any>(decor, "getViewRootImpl")
        Shadow.extract<ShadowViewRootImpl>(root).callWindowFocusChanged(true)
        val config = activity.resources.configuration
        repeat(2) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun key(activity: ArchivePlayerActivity, code: Int) {
        val root = ReflectionHelpers.callInstanceMethod<Any>(activity.window.decorView, "getViewRootImpl")
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            ReflectionHelpers.callInstanceMethod<Unit>(root, "dispatchInputEvent", ClassParameter.from(InputEvent::class.java, KeyEvent(action, code)))
        }
        shadowOf(Looper.getMainLooper()).idle()
    }
}
