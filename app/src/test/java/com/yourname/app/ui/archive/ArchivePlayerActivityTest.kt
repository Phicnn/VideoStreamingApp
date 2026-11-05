package com.yourname.app.ui.archive

import android.os.Bundle
import android.os.Looper
import android.view.InputEvent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.exoplayer.ExoPlayer
import com.yourname.app.R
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
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "saveArchivePosition", ClassParameter.from(Long::class.javaPrimitiveType, 0L))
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
        val resize = activity.findViewById<Button>(R.id.archiveResize)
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
        val resize = activity.findViewById<Button>(R.id.archiveResize)
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, surface.resizeMode)
        assertEquals(activity.getString(R.string.archive_fill_screen), resize.text.toString())
        assertEquals(activity.getString(R.string.archive_fill_screen_description), resize.contentDescription)
        resize.requestFocus()
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, surface.resizeMode)
        assertEquals(activity.getString(R.string.archive_keep_aspect), resize.text.toString())
        assertEquals(resize.text.toString(), resize.contentDescription)
        assertTrue(textViews(root(activity)).any { it.text.toString() == activity.getString(R.string.archive_fill_screen_notice) && it.isShown })
        val state = Bundle()
        player.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(ArchivePlayerActivity::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        val restoredSurface = recreated.get().findViewById<PlayerView>(R.id.archivePlayerView)
        val restoredResize = recreated.get().findViewById<Button>(R.id.archiveResize)
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, restoredSurface.resizeMode)
        assertEquals(recreated.get().getString(R.string.archive_keep_aspect), restoredResize.text.toString())
        restoredResize.performClick()
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, restoredSurface.resizeMode)
        assertEquals(recreated.get().getString(R.string.archive_fill_screen), restoredResize.text.toString())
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
        val resize = activity.findViewById<Button>(R.id.archiveResize)
        val retry = activity.findViewById<Button>(R.id.archiveRetry)
        surface.showController()
        surface.hideController()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archivePlayerChrome).visibility)
        assertTrue(retry.isShown)
        back.requestFocus()
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(resize.hasFocus())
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
