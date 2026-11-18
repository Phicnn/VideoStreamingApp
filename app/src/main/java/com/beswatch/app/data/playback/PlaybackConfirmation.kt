package com.beswatch.app.data.playback

/**
 * Confirms real playback, not just a rendered first frame. A paused/buffering player is allowed to
 * wait; only a READY/isPlaying player that fails to advance is treated as a broken source.
 */
class PlaybackConfirmation(
    private val progressThresholdMillis: Long = 500,
    private val stuckTimeoutMillis: Long = 3_000,
    private val firstFrameTimeoutMillis: Long = 8_000,
) {
    var state: PlaybackState = PlaybackState.STARTING
        private set
    var baselinePositionMillis: Long = 0
        private set
    var firstFrameAtMillis: Long? = null
        private set
    var failure: PlaybackFailureKind? = null
        private set

    private var startedAtMillis: Long? = null
    private var playingSinceMillis: Long? = null
    private var lastPositionMillis: Long = 0

    fun start(nowMillis: Long = System.currentTimeMillis()) {
        state = PlaybackState.STARTING
        startedAtMillis = nowMillis
    }

    fun onFirstFrame(positionMillis: Long, nowMillis: Long = System.currentTimeMillis()) {
        if (state != PlaybackState.STARTING && state != PlaybackState.RESOLVED &&
            state != PlaybackState.STREAM_VERIFIED
        ) return
        baselinePositionMillis = positionMillis.coerceAtLeast(0)
        lastPositionMillis = baselinePositionMillis
        firstFrameAtMillis = nowMillis
        state = PlaybackState.FIRST_FRAME
    }

    fun onSample(
        positionMillis: Long,
        isPlaying: Boolean,
        playbackState: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        if (state == PlaybackState.PLAYBACK_CONFIRMED || state == PlaybackState.PLAYBACK_FAILED) return
        lastPositionMillis = positionMillis.coerceAtLeast(0)
        if (state != PlaybackState.FIRST_FRAME) {
            // A first frame that never arrives while READY and playing is a failure; buffering and
            // a user pause are not given the same verdict.
            if (state == PlaybackState.STARTING && isPlaying && playbackState == READY) {
                if (startedAtMillis != null && nowMillis - startedAtMillis!! >= firstFrameTimeoutMillis) {
                    fail(PlaybackFailureKind.NO_FIRST_FRAME)
                }
            }
            return
        }
        if (!isPlaying || playbackState != READY) {
            playingSinceMillis = null
            return
        }
        if (playingSinceMillis == null) playingSinceMillis = nowMillis
        if (lastPositionMillis >= baselinePositionMillis + progressThresholdMillis) {
            state = PlaybackState.PLAYBACK_CONFIRMED
            return
        }
        val since = playingSinceMillis ?: return
        if (nowMillis - since >= stuckTimeoutMillis) fail(PlaybackFailureKind.NO_POSITION_PROGRESS)
    }

    fun onError(kind: PlaybackFailureKind = PlaybackFailureKind.NETWORK) = fail(kind)

    fun onAuthenticationRequired() = fail(PlaybackFailureKind.ACCESS)

    fun onDrmRequired() {
        state = PlaybackState.DRM_REQUIRED
        failure = PlaybackFailureKind.FORMAT
    }

    private fun fail(kind: PlaybackFailureKind) {
        state = PlaybackState.PLAYBACK_FAILED
        failure = kind
    }

    val isConfirmed: Boolean get() = state == PlaybackState.PLAYBACK_CONFIRMED

    companion object {
        private const val READY = 3
    }
}
