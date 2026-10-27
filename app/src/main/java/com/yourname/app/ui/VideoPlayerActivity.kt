package com.yourname.app.ui

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.yourname.app.databinding.ActivityVideoPlayerBinding
import com.yourname.app.player.ExoPlayerManager

class VideoPlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityVideoPlayerBinding
    private lateinit var playerManager: ExoPlayerManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVideoPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        playerManager = ExoPlayerManager(this)
        binding.playerView.player = playerManager.player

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
            controlPanel.visibility = View.GONE
        } else {
            controlPanel.visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        playerManager.release()
    }
}
