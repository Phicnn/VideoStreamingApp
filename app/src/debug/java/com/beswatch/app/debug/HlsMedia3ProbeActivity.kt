package com.beswatch.app.debug

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.media.AudioManager
import android.media.MediaCodecList
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

/**
 * Debug-only controlled HLS probe. It intentionally uses plain Media3/ExoPlayer and a local HTTP
 * fixture server; it is not wired to production playback or to the TMDb detail Play button.
 */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class HlsMedia3ProbeActivity : Activity() {
    private lateinit var player: ExoPlayer
    private lateinit var status: TextView
    private lateinit var playerView: PlayerView
    private val handler = Handler(Looper.getMainLooper())
    private var videoTrack = false
    private var audioTrack = false
    private var firstFrame = false
    private var audioDecoder = false
    private var errorText: String? = null
    @Volatile private var videoDecoder = "-"
    @Volatile private var audioDecoderName = "-"
    @Volatile private var renderedFrames = 0
    @Volatile private var droppedFrames = 0
    private var firstFrameAtMs = 0L
    private var bufferingCount = 0
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL) ?: DEFAULT_MASTER
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(220, 0, 0, 0))
            textSize = 12f
            setPadding(12, 8, 12, 8)
            text = "HLS probe\nURL=$url\nAV1 decoder: ${av1Decoders().ifEmpty { "NONE" }}"
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(Button(this).apply {
            text = "Pause"
            setOnClickListener { player.pause(); logState("PAUSE") }
        })
        controls.addView(Button(this).apply {
            text = "Resume"
            setOnClickListener { player.play(); logState("RESUME") }
        })
        controls.addView(Button(this).apply {
            text = "Seek +2s"
            setOnClickListener {
                val target = (player.currentPosition + 2_000).coerceAtMost(player.duration.coerceAtLeast(0))
                player.seekTo(target)
                logState("SEEK target=$target")
            }
        })
        playerView = PlayerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            useController = true
        }
        root.addView(status)
        root.addView(controls)
        root.addView(playerView)
        setContentView(root)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(this)),
            )
            .build()
        playerView.player = player
        player.setVideoFrameMetadataListener { _, _, _, _ ->
            val count = ++renderedFrames
            if (count % 20 == 0) {
                Log.i(TAG, "RENDERED_FRAMES=$count")
                runOnUiThread { updateStatus() }
            }
        }
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                for (group in tracks.groups) {
                    for (index in 0 until group.length) {
                        val format = group.getTrackFormat(index)
                        val kind = when (group.type) {
                            androidx.media3.common.C.TRACK_TYPE_VIDEO -> "VIDEO"
                            androidx.media3.common.C.TRACK_TYPE_AUDIO -> "AUDIO"
                            else -> "TRACK"
                        }
                        if (kind == "VIDEO") videoTrack = true
                        if (kind == "AUDIO") audioTrack = true
                        if (kind == "VIDEO" &&
                            format.sampleMimeType.equals("video/av01", ignoreCase = true) &&
                            !group.isSupported
                        ) {
                            errorText = "AV1 decoder yok: cihaz video/av01 desteklemiyor."
                        }
                        Log.i(
                            TAG,
                            "TRACK kind=$kind supported=${group.isSupported} mime=${format.sampleMimeType} " +
                                "codecs=${format.codecs} size=${format.width}x${format.height} " +
                                "channels=${format.channelCount} lang=${format.language} bitrate=${format.bitrate}",
                        )
                    }
                }
                updateStatus()
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
                if (firstFrameAtMs == 0L) firstFrameAtMs = android.os.SystemClock.elapsedRealtime()
                Log.i(TAG, "FIRST_FRAME position=${player.currentPosition}")
                updateStatus()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) bufferingCount++
                Log.i(TAG, "STATE=$playbackState position=${player.currentPosition} duration=${player.duration}")
                updateStatus()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.i(TAG, "IS_PLAYING=$isPlaying position=${player.currentPosition}")
                updateStatus()
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = "${error.errorCodeName}: ${error.message}"
                Log.e(TAG, "PLAYER_ERROR $errorText", error)
                updateStatus()
            }
        })
        val item = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady = true
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                videoDecoder = decoderName
                Log.i(TAG, "VIDEO_DECODER=$decoderName initMs=$initializationDurationMs")
                runOnUiThread { updateStatus() }
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializationDurationMs: Long,
            ) {
                audioDecoder = true
                audioDecoderName = decoderName
                Log.i(TAG, "AUDIO_DECODER=$decoderName initMs=$initializationDurationMs")
                runOnUiThread { updateStatus() }
            }

            override fun onVideoFrameProcessingOffset(
                eventTime: AnalyticsListener.EventTime,
                totalProcessingOffsetUs: Long,
                frameCount: Int,
            ) {
                renderedFrames += frameCount
                if (renderedFrames % 20 == 0) {
                    Log.i(TAG, "VIDEO_FRAMES=$renderedFrames offsetUs=$totalProcessingOffsetUs")
                    runOnUiThread { updateStatus() }
                }
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                this@HlsMedia3ProbeActivity.droppedFrames += droppedFrames
                Log.i(TAG, "DROPPED_FRAMES=${this@HlsMedia3ProbeActivity.droppedFrames} elapsedMs=$elapsedMs")
                runOnUiThread { updateStatus() }
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long,
            ) {
                Log.i(TAG, "AUDIO_UNDERRUN buffer=$bufferSize ms=$bufferSizeMs sinceFeed=$elapsedSinceLastFeedMs")
            }
        })
        handler.post(monitor)
    }

    private val monitor = object : Runnable {
        override fun run() {
            updateStatus()
            handler.postDelayed(this, 500)
        }
    }

    private fun updateStatus() {
        val musicActive = runCatching { audioManager.isMusicActive }.getOrDefault(false)
        status.text = buildString {
            append("HLS probe\n")
            append("state=").append(player.playbackState)
            append(" pos=").append(player.currentPosition)
            append(" dur=").append(player.duration)
            append(" videoTrack=").append(videoTrack)
            append(" audioTrack=").append(audioTrack)
            append(" firstFrame=").append(firstFrame)
            append(" musicActive=").append(musicActive).append('\n')
            append("AV1 decoders=").append(av1Decoders().ifEmpty { "NONE" })
            append(" videoDec=").append(videoDecoder).append('\n')
            append("audioDec=").append(audioDecoderName)
            append(" frames=").append(renderedFrames)
            append(" dropped=").append(droppedFrames)
            append(" buffering=").append(bufferingCount)
            if (firstFrameAtMs > 0 && renderedFrames > 0) {
                val elapsed = (android.os.SystemClock.elapsedRealtime() - firstFrameAtMs).coerceAtLeast(1)
                append(" fps=").append("%.1f".format(renderedFrames * 1000.0 / elapsed))
            }
            errorText?.let { append("\nERROR=").append(it) }
        }
    }

    private fun logState(prefix: String) {
        Log.i(TAG, "$prefix state=${player.playbackState} pos=${player.currentPosition} dur=${player.duration}")
        updateStatus()
    }

    private fun av1Decoders(): String {
        val codecs = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { !it.isEncoder && it.supportedTypes.any { type -> type.equals("video/av01", true) } }
                .joinToString(",") { it.name }
        }.getOrElse { "QUERY_FAILED:${it.javaClass.simpleName}" }
        return codecs
    }

    override fun onPause() {
        player.pause()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player.release()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "probe.url"
        const val DEFAULT_MASTER = "http://10.0.2.2:8123/master.m3u8"
        private const val TAG = "HlsMedia3Probe"
    }
}
