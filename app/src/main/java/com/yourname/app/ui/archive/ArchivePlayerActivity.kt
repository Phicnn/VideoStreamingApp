package com.yourname.app.ui.archive

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.ArchiveRepository
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.databinding.ActivityArchivePlayerBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ArchivePlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityArchivePlayerBinding
    private val repository = ArchiveRepository()
    private var player: ExoPlayer? = null
    private var request: Job? = null
    private var generation = 0
    private var resumePosition = 0L
    private var resumeWhenReady = true
    private var failed = false
    private var retryAt = 0L
    private var playbackErrorMessage = R.string.archive_player_error
    private val identifier: String get() = intent.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchivePlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        resumePosition = savedInstanceState?.getLong("position") ?: 0
        resumeWhenReady = savedInstanceState?.getBoolean("playWhenReady", true) ?: true
        failed = savedInstanceState?.getBoolean("failed", false) ?: false
        retryAt = savedInstanceState?.getLong("retryAt") ?: 0
        playbackErrorMessage = savedInstanceState?.getInt("errorMessage", R.string.archive_player_error) ?: R.string.archive_player_error
        binding.archiveBack.setOnClickListener { finish() }
        binding.archiveRetry.setOnClickListener { startPlayback() }
        binding.archiveBack.requestFocus()
        if (failed) showPlaybackError()
    }

    override fun onStart() {
        super.onStart()
        if (!failed) startPlayback()
    }

    private fun startPlayback() {
        if (SystemClock.elapsedRealtime() < retryAt) {
            binding.archivePlayerStatus.setText(R.string.archive_error_rate_limit)
            return
        }
        stopPlayback()
        if (!ArchiveSource.validIdentifier(identifier)) {
            failed = true
            binding.archivePlayerStatus.setText(R.string.archive_error_unavailable)
            binding.archivePlayerProgress.visibility = View.GONE
            binding.archiveRetry.visibility = View.GONE
            return
        }
        failed = false
        binding.archiveRetry.visibility = View.GONE
        binding.archivePlayerProgress.visibility = View.VISIBLE
        binding.archivePlayerStatus.setText(R.string.archive_resolving)
        val current = generation
        request = lifecycleScope.launch {
            try {
                val descriptor = repository.resolvePlayback(identifier)
                if (current != generation) return@launch
                binding.archivePlayerTitle.text = descriptor.title
                val instance = ExoPlayer.Builder(this@ArchivePlayerActivity).build()
                player = instance
                binding.archivePlayerView.player = instance
                instance.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (player !== instance || current != generation || failed) return
                        binding.archivePlayerProgress.visibility = if (playbackState == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                        binding.archivePlayerStatus.setText(when (playbackState) {
                            Player.STATE_BUFFERING -> R.string.archive_buffering
                            Player.STATE_READY -> if (instance.isPlaying) R.string.archive_playing else R.string.archive_ready
                            Player.STATE_ENDED -> R.string.archive_ended
                            else -> R.string.archive_resolving
                        })
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (player !== instance || current != generation || failed || instance.playbackState != Player.STATE_READY) return
                        binding.archivePlayerStatus.setText(if (isPlaying) R.string.archive_playing else R.string.archive_paused)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (player !== instance || current != generation) return
                        failed = true
                        playbackErrorMessage = errorMessage(error)
                        showPlaybackError()
                    }
                })
                val item = MediaItem.Builder().setUri(descriptor.uri).setMimeType(descriptor.mimeType)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(descriptor.title).build()).build()
                instance.setMediaItem(item)
                instance.seekTo(resumePosition.coerceAtLeast(0))
                instance.playWhenReady = resumeWhenReady
                instance.prepare()
            } catch (failure: ArchiveFailure) {
                if (current != generation) return@launch
                failed = true
                retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 0) * 1000
                binding.archivePlayerProgress.visibility = View.GONE
                binding.archivePlayerStatus.text = archiveError(failure)
                binding.archiveRetry.visibility = View.VISIBLE
            }
        }
    }

    private fun showPlaybackError() {
        binding.archivePlayerProgress.visibility = View.GONE
        binding.archivePlayerStatus.setText(playbackErrorMessage)
        binding.archiveRetry.visibility = View.VISIBLE
    }

    private fun errorMessage(error: PlaybackException): Int {
        val response = generateSequence(error.cause) { it.cause }.take(8)
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (response != null) return when (response.responseCode) {
            401, 403 -> R.string.archive_error_access
            404, 410 -> R.string.archive_error_unavailable
            429 -> R.string.archive_error_rate_limit
            else -> R.string.archive_error_network
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> R.string.archive_error_network
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> R.string.archive_error_timeout
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> R.string.archive_error_unavailable
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> R.string.archive_error_format
            else -> R.string.archive_player_error
        }
    }

    private fun rememberPosition() {
        player?.let {
            resumePosition = it.currentPosition.coerceAtLeast(0)
            resumeWhenReady = it.playWhenReady
        }
    }

    private fun stopPlayback() {
        generation++
        request?.cancel()
        rememberPosition()
        val previous = player
        player = null
        binding.archivePlayerView.player = null
        previous?.release()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        rememberPosition()
        outState.putLong("position", resumePosition)
        outState.putBoolean("playWhenReady", resumeWhenReady)
        outState.putBoolean("failed", failed)
        outState.putLong("retryAt", retryAt)
        outState.putInt("errorMessage", playbackErrorMessage)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        stopPlayback()
        super.onStop()
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }

    companion object {
        fun intent(context: Context, identifier: String) = Intent(context, ArchivePlayerActivity::class.java)
            .putExtra(EXTRA_ARCHIVE_IDENTIFIER, identifier)
    }
}
