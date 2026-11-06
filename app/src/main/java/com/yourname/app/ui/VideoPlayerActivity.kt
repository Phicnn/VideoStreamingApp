package com.yourname.app.ui

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.yourname.app.databinding.ActivityVideoPlayerBinding
import com.yourname.app.player.ExoPlayerManager
import com.yourname.app.player.PlayerTrackControls
import com.yourname.app.data.archive.SubmittedUrlHistoryStore

class VideoPlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityVideoPlayerBinding
    private lateinit var playerManager: ExoPlayerManager
    private lateinit var trackControls: PlayerTrackControls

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
        }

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
        trackControls.attach(null)
        super.onDestroy()
        playerManager.release()
    }
    override fun onStop() {
        trackControls.dismiss()
        super.onStop()
    }
    companion object {
        private const val EXTRA_STREAM = "com.yourname.app.RESOLVED_STREAM"
        fun streamIntent(context: Context, url: String): Intent? = SubmittedUrlHistoryStore.validUrl(url)?.let {
            Intent(context, VideoPlayerActivity::class.java).putExtra(EXTRA_STREAM, it)
        }
    }
}
