package com.beswatch.app.ui

import android.content.ComponentName
import android.view.View
import com.beswatch.app.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UrlPlayerIntentTest {
    @Test fun playerIsNotExported() {
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, VideoPlayerActivity::class.java), 0,
        )
        assertFalse("External apps must not be able to inject playback URLs", info.exported)
    }

    @Test fun streamIntentOnlyAcceptsValidatedHttpUrls() {
        val context = RuntimeEnvironment.getApplication()
        for (url in listOf("file:///video", "javascript:video", "https://user:secret@cdn.invalid/video")) assertNull(VideoPlayerActivity.streamIntent(context, url))
        val intent = VideoPlayerActivity.streamIntent(context, "https://cdn.invalid/video.m3u8?q=1#x")!!
        assertEquals(VideoPlayerActivity::class.java.name, intent.component?.className)
        assertEquals("https://cdn.invalid/video.m3u8?q=1#x", intent.getStringExtra(intent.extras!!.keySet().single()))
    }
    @Test fun existingPlayerKeepsEpisodeControlsAndVisibleBackFinishes() {
        val controller = Robolectric.buildActivity(VideoPlayerActivity::class.java).setup()
        val activity = controller.get()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnNextEpisode).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnPrevEpisode).visibility)
        val tracks = activity.findViewById<android.widget.Button>(R.id.videoTracks)
        assertEquals(activity.getString(R.string.player_track_options), tracks.text.toString())
        assertTrue(tracks.minimumHeight >= 48)
        assertFalse("No fabricated track choices before media reports tracks", tracks.isEnabled)
        activity.findViewById<View>(R.id.videoBack).performClick()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
