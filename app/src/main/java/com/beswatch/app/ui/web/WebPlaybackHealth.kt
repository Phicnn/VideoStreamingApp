package com.beswatch.app.ui.web

/** QA-05 playback health of the provider WebView; independent from the provider's own controls. */
internal enum class WebPlaybackHealthState { OK, BUFFERING, STALLED, ERROR }

/**
 * Pure health state machine fed by the existing 2 s media probes.
 *
 * - a non-zero `errorCode` always wins (ERROR);
 * - paused playback is never reported as buffering/stalled (OK) and resets stall confirmation;
 * - playing with `readyState < 3` is BUFFERING;
 * - playing with `readyState >= 3` and no time progress for [STALL_PROBES] consecutive probes is
 *   STALLED (about six seconds at the 2 s probe cadence);
 * - any observed progress clears the buffering/stall state.
 *
 * [reset] starts a fresh page load or a retry attempt.
 */
internal class WebPlaybackHealth(private val stallProbes: Int = STALL_PROBES) {
    var state: WebPlaybackHealthState = WebPlaybackHealthState.BUFFERING
        private set

    private var lastTimeMs: Long? = null
    private var nonAdvancingProbes = 0

    fun reset(initial: WebPlaybackHealthState = WebPlaybackHealthState.BUFFERING) {
        state = initial
        lastTimeMs = null
        nonAdvancingProbes = 0
    }

    fun update(paused: Boolean, readyState: Int, timeMs: Long, errorCode: Int): WebPlaybackHealthState {
        if (errorCode != 0) {
            state = WebPlaybackHealthState.ERROR
            nonAdvancingProbes = 0
            lastTimeMs = timeMs
            return state
        }
        if (paused) {
            state = WebPlaybackHealthState.OK
            nonAdvancingProbes = 0
            lastTimeMs = timeMs
            return state
        }
        val previous = lastTimeMs
        lastTimeMs = timeMs
        if (previous != null && timeMs <= previous) {
            // Non-advancing probes count regardless of readyState: a network cut typically leaves
            // readyState at 2, and BUFFERING must not hide that stall forever.
            nonAdvancingProbes++
            state = when {
                nonAdvancingProbes >= stallProbes -> WebPlaybackHealthState.STALLED
                readyState < READY_FUTURE_DATA -> WebPlaybackHealthState.BUFFERING
                else -> WebPlaybackHealthState.OK
            }
        } else {
            nonAdvancingProbes = 0
            state = if (readyState < READY_FUTURE_DATA) {
                WebPlaybackHealthState.BUFFERING
            } else {
                WebPlaybackHealthState.OK
            }
        }
        return state
    }

    companion object {
        /** Three 2 s probes without progress is the approved stall confirmation window. */
        const val STALL_PROBES = 3
        private const val READY_FUTURE_DATA = 3
    }
}
