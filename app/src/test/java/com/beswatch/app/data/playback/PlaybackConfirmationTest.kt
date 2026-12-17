package com.beswatch.app.data.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackConfirmationTest {
    private val ready = 3

    @Test fun firstFrameAloneIsNotConfirmedUntilPositionMoves() {
        val confirmation = PlaybackConfirmation(stuckTimeoutMillis = 3_000)
        confirmation.start(0)
        confirmation.onFirstFrame(1_000, 100)
        assertEquals(PlaybackState.FIRST_FRAME, confirmation.state)
        confirmation.onSample(1_499, true, ready, 1_000)
        assertEquals(PlaybackState.FIRST_FRAME, confirmation.state)
        confirmation.onSample(1_500, true, ready, 1_200)
        assertEquals(PlaybackState.PLAYBACK_CONFIRMED, confirmation.state)
        assertTrue(confirmation.isConfirmed)
    }

    @Test fun firstFrameWithoutProgressFailsAfterThreeSecondsOfPlaying() {
        val confirmation = PlaybackConfirmation(stuckTimeoutMillis = 3_000)
        confirmation.start(0)
        confirmation.onFirstFrame(0, 100)
        confirmation.onSample(100, true, ready, 1_000)
        confirmation.onSample(200, true, ready, 2_000)
        assertEquals(PlaybackState.FIRST_FRAME, confirmation.state)
        confirmation.onSample(300, true, ready, 4_100)
        assertEquals(PlaybackState.PLAYBACK_FAILED, confirmation.state)
        assertEquals(PlaybackFailureKind.NO_POSITION_PROGRESS, confirmation.failure)
    }

    @Test fun bufferingAndUserPauseDoNotCreateABrokenSourceVerdict() {
        val confirmation = PlaybackConfirmation(stuckTimeoutMillis = 3_000)
        confirmation.start(0)
        confirmation.onFirstFrame(0, 100)
        confirmation.onSample(0, false, 2, 1_000)
        confirmation.onSample(0, false, 2, 10_000)
        assertEquals(PlaybackState.FIRST_FRAME, confirmation.state)
        confirmation.onSample(1_000, true, ready, 10_100)
        assertEquals(PlaybackState.PLAYBACK_CONFIRMED, confirmation.state)
    }

    @Test fun noFirstFrameWhileReadyAndPlayingEventuallyFails() {
        val confirmation = PlaybackConfirmation(firstFrameTimeoutMillis = 8_000)
        confirmation.start(0)
        confirmation.onSample(10_000, true, ready, 1_000)
        assertEquals(PlaybackState.STARTING, confirmation.state)
        assertFalse(confirmation.isConfirmed) // READY plus advancing position is still not a frame.
        confirmation.onSample(11_000, true, ready, 9_000)
        assertEquals(PlaybackState.PLAYBACK_FAILED, confirmation.state)
        assertEquals(PlaybackFailureKind.NO_FIRST_FRAME, confirmation.failure)
    }

    @Test fun errorAndDrmAreTerminal() {
        val error = PlaybackConfirmation()
        error.start(0)
        error.onError(PlaybackFailureKind.NETWORK)
        assertEquals(PlaybackState.PLAYBACK_FAILED, error.state)

        val drm = PlaybackConfirmation()
        drm.start(0)
        drm.onDrmRequired()
        assertEquals(PlaybackState.DRM_REQUIRED, drm.state)
        assertFalse(drm.isConfirmed)
        assertTrue(drm.failure == PlaybackFailureKind.FORMAT)
    }
}
