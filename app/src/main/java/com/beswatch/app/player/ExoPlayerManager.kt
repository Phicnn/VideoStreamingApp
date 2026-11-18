package com.beswatch.app.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.beswatch.app.data.model.Series

class ExoPlayerManager(private val context: Context) {

    var player: ExoPlayer? = null
        private set

    private var currentSeasonIndex = 0
    private var currentEpisodeIndex = 0
    private var currentSeries: Series? = null
    private var currentStreamUrls: List<String> = emptyList()
    private var currentSourceIndex = 0
    private var retryCount = 0
    private val maxRetries = 3

    init {
        initializePlayer()
    }

    private fun initializePlayer() {
        player = ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    super.onPlayerError(error)
                    handlePlaybackError()
                }
            })
        }
    }

    fun loadSeries(series: Series, seasonIdx: Int = 0, episodeIdx: Int = 0) {
        currentSeries = series
        currentSeasonIndex = seasonIdx
        currentEpisodeIndex = episodeIdx
        playCurrentEpisode()
    }

    fun playSources(urls: List<String>) {
        currentStreamUrls = urls
        currentSourceIndex = 0
        retryCount = 0
        playCurrentSource()
    }

    fun playUrl(url: String) {
        playSources(listOf(url))
    }

    private fun playCurrentSource() {
        val url = currentStreamUrls.getOrNull(currentSourceIndex) ?: return
        player?.let { exo ->
            val mediaItem = MediaItem.fromUri(url)
            exo.setMediaItem(mediaItem)
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    private fun handlePlaybackError() {
        if (currentSourceIndex + 1 < currentStreamUrls.size) {
            currentSourceIndex++
            playCurrentSource()
        } else if (retryCount < maxRetries) {
            retryCount++
            playCurrentSource()
        }
    }

    fun playNextEpisode(): Boolean {
        val series = currentSeries ?: return false
        val episodes = series.seasons.getOrNull(currentSeasonIndex)?.episodes ?: return false

        if (currentEpisodeIndex + 1 < episodes.size) {
            currentEpisodeIndex++
            playCurrentEpisode()
            return true
        } else if (currentSeasonIndex + 1 < series.seasons.size) {
            currentSeasonIndex++
            currentEpisodeIndex = 0
            playCurrentEpisode()
            return true
        }
        return false
    }

    fun playPreviousEpisode(): Boolean {
        val series = currentSeries ?: return false

        if (currentEpisodeIndex > 0) {
            currentEpisodeIndex--
            playCurrentEpisode()
            return true
        } else if (currentSeasonIndex > 0) {
            currentSeasonIndex--
            val prevSeasonEpisodes = series.seasons[currentSeasonIndex].episodes
            currentEpisodeIndex = prevSeasonEpisodes.size - 1
            playCurrentEpisode()
            return true
        }
        return false
    }

    private fun playCurrentEpisode() {
        val series = currentSeries ?: return
        val episode = series.seasons.getOrNull(currentSeasonIndex)?.episodes?.getOrNull(currentEpisodeIndex) ?: return
        playSources(episode.streamUrls)
    }

    fun release() {
        player?.release()
        player = null
    }
}
