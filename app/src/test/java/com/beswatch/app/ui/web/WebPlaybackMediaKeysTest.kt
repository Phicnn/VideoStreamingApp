package com.beswatch.app.ui.web

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * QA-06: manual remote media keys map onto the existing WebView video bridge. The mapper is pure;
 * the dispatch tests prove one execution per press and no replay on key-up/repeat.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class WebPlaybackMediaKeysTest {
    private val mediaScripts = mapOf(
        KeyEvent.KEYCODE_MEDIA_PLAY to
            "(function(){var v=document.querySelector('video');if(v){v.play();}})()",
        KeyEvent.KEYCODE_MEDIA_PAUSE to
            "(function(){var v=document.querySelector('video');if(v){v.pause();}})()",
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to
            "(function(){var v=document.querySelector('video');if(v){if(v.paused){v.play();}else{v.pause();}}})()",
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to
            "(function(){var v=document.querySelector('video');if(v){v.currentTime=v.currentTime+10;}})()",
        KeyEvent.KEYCODE_MEDIA_REWIND to
            "(function(){var v=document.querySelector('video');if(v){v.currentTime=Math.max(0,v.currentTime-10);}})()",
    )

    @Test fun eachMediaKeyMapsToTheExistingVideoBridgeCommand() {
        val expected = mapOf(
            KeyEvent.KEYCODE_MEDIA_PLAY to WebPlayerCommand.PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE to WebPlayerCommand.PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to WebPlayerCommand.TOGGLE,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to WebPlayerCommand.SEEK_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND to WebPlayerCommand.SEEK_BACKWARD,
        )
        assertEquals(expected.keys, mediaScripts.keys)
        for ((keyCode, command) in expected) {
            assertTrue(WebPlaybackKeyMapper.isMediaKey(keyCode))
            assertEquals(command, WebPlaybackKeyMapper.commandFor(keyCode, KeyEvent.ACTION_DOWN, 0))
            assertEquals(mediaScripts.getValue(keyCode), command.script)
        }
    }

    @Test fun keyUpHeldRepeatsAndNonMediaKeysNeverMapToACommand() {
        for (keyCode in mediaScripts.keys) {
            assertNull(WebPlaybackKeyMapper.commandFor(keyCode, KeyEvent.ACTION_UP, 0))
            assertNull(WebPlaybackKeyMapper.commandFor(keyCode, KeyEvent.ACTION_DOWN, 1))
            assertNull(WebPlaybackKeyMapper.commandFor(keyCode, KeyEvent.ACTION_UP, 2))
        }
        listOf(
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BACK,
        ).forEach { keyCode ->
            assertFalse(WebPlaybackKeyMapper.isMediaKey(keyCode))
            assertNull(WebPlaybackKeyMapper.commandFor(keyCode, KeyEvent.ACTION_DOWN, 0))
        }
    }

    @Test fun dispatchRunsOneCommandPerPressAndConsumesUpAndRepeats() {
        val controller = Robolectric.buildActivity(RecordingActivity::class.java).setup()
        val activity = controller.get()
        for ((keyCode, script) in mediaScripts) {
            assertTrue(dispatch(activity, KeyEvent.ACTION_DOWN, keyCode, 0))
            assertEquals(listOf(script), activity.commands)
            assertTrue(dispatch(activity, KeyEvent.ACTION_UP, keyCode, 0))
            assertTrue(dispatch(activity, KeyEvent.ACTION_DOWN, keyCode, 1))
            assertEquals("$keyCode must not replay", 1, activity.commands.size)
            activity.commands.clear()
        }
        controller.pause().stop().destroy()
    }

    @Test fun dpadAndBackKeepTheirExistingPaths() {
        val controller = Robolectric.buildActivity(RecordingActivity::class.java).setup()
        val activity = controller.get()
        dispatch(activity, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0)
        dispatch(activity, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, 0)
        assertTrue(activity.commands.isEmpty())
        assertTrue(dispatch(activity, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0))
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    private fun dispatch(activity: RecordingActivity, action: Int, keyCode: Int, repeatCount: Int): Boolean =
        activity.dispatchKeyEvent(KeyEvent(0L, 0L, action, keyCode, repeatCount))

    class RecordingActivity : WebPlaybackActivity() {
        val commands = mutableListOf<String>()

        override fun executePlayerCommand(command: WebPlayerCommand) {
            commands += command.script
        }
    }
}
