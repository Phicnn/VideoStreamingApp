package com.beswatch.app.ui

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import java.util.Locale
import androidx.appcompat.app.AppCompatActivity
import com.beswatch.app.databinding.ActivityVideoPlayerBinding
import com.beswatch.app.player.ExoPlayerManager
import com.beswatch.app.player.PlayerTrackControls
import com.beswatch.app.data.archive.SubmittedUrlHistoryStore

class VideoPlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityVideoPlayerBinding
    private lateinit var playerManager: ExoPlayerManager
    private lateinit var trackControls: PlayerTrackControls
    private val progressHandler = Handler(Looper.getMainLooper())
    private val progressRunnable = object : Runnable {
        override fun run() {
            val player = playerManager.player
            if (player != null) {
                val position = player.currentPosition.coerceAtLeast(0L)
                val duration = player.duration.coerceAtLeast(0L)
                binding.videoTime.text = if (duration > 0L) {
                    "${formatTime(position)} / ${formatTime(duration)}"
                } else {
                    formatTime(position)
                }
            }
            progressHandler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVideoPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        playerManager = ExoPlayerManager(this)
        binding.playerView.player = playerManager.player
        trackControls = PlayerTrackControls(binding.videoTracks) {}
        trackControls.attach(playerManager.player)
        binding.videoBack.setOnClickListener { finish() }
        if (intent.hasExtra(EXTRA_STREAM)) {
            val url = SubmittedUrlHistoryStore.validUrl(intent.getStringExtra(EXTRA_STREAM).orEmpty())
            if (url == null) { finish(); return }
            binding.btnPrevEpisode.visibility = View.GONE
            binding.btnNextEpisode.visibility = View.GONE
            playerManager.playUrl(url)
            val startPositionMs = intent.getLongExtra(EXTRA_START_POSITION_MS, 0L)
            if (startPositionMs > 0L) {
                binding.playerView.postDelayed({
                    playerManager.player?.seekTo(startPositionMs)
                }, 600L)
            }
        }

        progressHandler.post(progressRunnable)

        binding.btnPlayPause.setOnClickListener {
            playerManager.player?.let { player ->
                if (player.isPlaying) player.pause() else player.play()
            }
        }

        binding.btnRewind.setOnClickListener {
            playerManager.player?.let { player ->
                player.seekTo(player.currentPosition - 10000)
            }
        }

        binding.btnForward.setOnClickListener {
            playerManager.player?.let { player ->
                player.seekTo(player.currentPosition + 10000)
            }
        }

        binding.btnNextEpisode.setOnClickListener {
            playerManager.playNextEpisode()
        }

        binding.btnPrevEpisode.setOnClickListener {
            playerManager.playPreviousEpisode()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder().build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        }
        val controlPanel = binding.layoutControlPanel
        if (isInPictureInPictureMode) {
            trackControls.dismiss()
            controlPanel.visibility = View.GONE
            binding.videoBack.visibility = View.GONE
        } else {
            controlPanel.visibility = View.VISIBLE
            binding.videoBack.visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        progressHandler.removeCallbacks(progressRunnable)
        trackControls.attach(null)
        super.onDestroy()
        playerManager.release()
    }

    private fun formatTime(ms: Long): String {
        val total = ms / 1000L
        return String.format(Locale.ROOT, "%d:%02d", total / 60L, total % 60L)
    }
    override fun onStop() {
        trackControls.dismiss()
        super.onStop()
    }
    companion object {
        private const val EXTRA_STREAM = "com.beswatch.app.RESOLVED_STREAM"
        private const val EXTRA_START_POSITION_MS = "com.beswatch.app.START_POSITION_MS"
        fun streamIntent(context: Context, url: String, startPositionMs: Long = 0L): Intent? =
            SubmittedUrlHistoryStore.validUrl(url)?.let {
                Intent(context, VideoPlayerActivity::class.java).putExtra(EXTRA_STREAM, it).apply {
                    if (startPositionMs > 0L) putExtra(EXTRA_START_POSITION_MS, startPositionMs)
                }
            }
    }
}
