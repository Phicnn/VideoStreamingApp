package com.beswatch.app.ui.web

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * QA-05: deterministic transitions of the pure playback-health state machine. Probes arrive every
 * two seconds, so three non-advancing probes are about six seconds of silence.
 */
class WebPlaybackHealthTest {
    @Test fun initialLoadStartsBufferingUntilTheFirstMeasurableProbe() {
        val health = WebPlaybackHealth()
        assertEquals(WebPlaybackHealthState.BUFFERING, health.state)
    }

    @Test fun playingBelowReadyThreeIsBufferingAndReadyProgressReturnsOk() {
        val health = WebPlaybackHealth()
        assertEquals(
            WebPlaybackHealthState.BUFFERING,
            health.update(paused = false, readyState = 2, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 3_000, errorCode = 0),
        )
    }

    @Test fun exactlyThreeNonAdvancingProbesAreRequiredForStall() {
        val health = WebPlaybackHealth()
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
    }

    @Test fun pausedNeverBuffersOrStallsAndResetsStallConfirmation() {
        val health = WebPlaybackHealth()
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )

        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = true, readyState = 0, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = true, readyState = 4, timeMs = 1_000, errorCode = 0),
        )

        // Hysteresis: confirming a stall again needs the full three probes from the paused baseline.
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
    }

    @Test fun progressClearsAStallAndResetsTheConfirmationCounter() {
        val health = WebPlaybackHealth()
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )

        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 2_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 2_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 2_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 4, timeMs = 2_000, errorCode = 0),
        )
    }

    @Test fun errorCodeTakesPrecedenceOverPausedReadyStateAndProgress() {
        val health = WebPlaybackHealth()
        assertEquals(
            WebPlaybackHealthState.ERROR,
            health.update(paused = true, readyState = 0, timeMs = 0, errorCode = 2),
        )
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 3_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.ERROR,
            health.update(paused = false, readyState = 4, timeMs = 3_000, errorCode = 4),
        )
    }

    @Test fun resetForRetryStartsBufferingAndForgetsStallHistory() {
        val health = WebPlaybackHealth()
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)

        health.reset()
        assertEquals(WebPlaybackHealthState.BUFFERING, health.state)
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 500, errorCode = 0),
        )

        health.reset(WebPlaybackHealthState.ERROR)
        assertEquals(WebPlaybackHealthState.ERROR, health.state)
    }

    @Test fun readyStateTwoNetworkLossStallsAfterTheSameWindowInsteadOfBufferingForever() {
        val health = WebPlaybackHealth()
        assertEquals(
            WebPlaybackHealthState.OK,
            health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0),
        )
        // Single buffering probe: still BUFFERING, retry does not appear yet.
        assertEquals(
            WebPlaybackHealthState.BUFFERING,
            health.update(paused = false, readyState = 2, timeMs = 1_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.BUFFERING,
            health.update(paused = false, readyState = 2, timeMs = 1_000, errorCode = 0),
        )
        // Third consecutive non-advancing probe must stall even while readyState stays below 3.
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 2, timeMs = 1_000, errorCode = 0),
        )
    }

    @Test fun readyStateTwoProgressResetsTheStallWindowBeforeBuffering() {
        val health = WebPlaybackHealth()
        health.update(paused = false, readyState = 4, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 2, timeMs = 1_000, errorCode = 0)
        health.update(paused = false, readyState = 2, timeMs = 1_000, errorCode = 0)
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 2, timeMs = 1_000, errorCode = 0),
        )

        assertEquals(
            WebPlaybackHealthState.BUFFERING,
            health.update(paused = false, readyState = 2, timeMs = 3_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.BUFFERING,
            health.update(paused = false, readyState = 2, timeMs = 3_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.BUFFERING,
            health.update(paused = false, readyState = 2, timeMs = 3_000, errorCode = 0),
        )
        assertEquals(
            WebPlaybackHealthState.STALLED,
            health.update(paused = false, readyState = 2, timeMs = 3_000, errorCode = 0),
        )
    }

    @Test fun stallThresholdMatchesTheTwoSecondProbeCadence() {
        assertEquals(3, WebPlaybackHealth.STALL_PROBES)
    }
}
