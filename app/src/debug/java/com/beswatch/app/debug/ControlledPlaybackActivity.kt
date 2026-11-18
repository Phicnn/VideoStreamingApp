package com.beswatch.app.debug

import android.os.Bundle
import android.util.Log
import com.beswatch.app.data.library.EpisodeProgressSink
import com.beswatch.app.data.library.MovieProgressSink
import com.beswatch.app.data.library.TmdbLibraryKey
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackResolver
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.ui.archive.ArchivePlayerActivity

/**
 * Debug-only controlled playback harness. It is absent from release source sets and never exposed
 * through the production TMDb detail screen.
 */
class ControlledPlaybackActivity : ArchivePlayerActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        PlaybackResolverRegistry.register(ControlledResolver)
        PlaybackHostRegistry.register(
            ControlledResolver.id,
            setOf("test-streams.mux.dev", "test-videos.co.uk"),
        )
        val mode = intent.getStringExtra("mode") ?: "hls"
        val episodeMode = mode.startsWith("episode-")
        val movieMode = mode.startsWith("movie-")
        val subject: PlaybackSubject? = when {
            episodeMode -> PlaybackSubject.SeriesEpisode(1, 0, 1)
            movieMode -> PlaybackSubject.Movie(999)
            else -> null
        }
        val candidates = when (mode) {
            "subtitle-mp4" -> listOf(candidate("controlled-subtitle-mp4", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk"))
            "mp4" -> listOf(candidate("controlled-mp4", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk"))
            "movie-resume", "movie-mp4" -> listOf(
                candidate("controlled-movie-mp4", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk", subject),
            )
            "episode-mp4", "episode-resume" -> listOf(candidate("controlled-episode-mp4", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk", subject))
            "fallback" -> listOf(
                candidate("controlled-bad-mp4", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk"),
                candidate("controlled-mp4-fallback", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk"),
            )
            "episode-fallback" -> listOf(
                candidate("controlled-bad-mp4", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk", subject),
                candidate("controlled-episode-mp4", PlaybackCapability.DIRECT_MP4, "test-videos.co.uk", subject),
            )
            "episode-hls" -> listOf(candidate("controlled-episode-hls", PlaybackCapability.DIRECT_HLS, "test-streams.mux.dev", subject))
            else -> listOf(candidate("controlled-hls", PlaybackCapability.DIRECT_HLS, "test-streams.mux.dev"))
        }
        val title = when {
            episodeMode -> "Kontrollu Test - EPISODE"
            movieMode -> "Kontrollu Test - MOVIE"
            else -> "Kontrollu Test - ${mode.uppercase()}"
        }
        val session = PlaybackSessionStore.create(
            candidates,
            ControlledResolver.id,
            subject?.libraryKey ?: "tmdb:controlled:test",
            title,
            subject = subject,
            posterUrl = null,
            startPositionMillis = if (mode == "episode-resume") 2_000L else 0L,
        )
        intent.putExtra(EXTRA_PLAYBACK_SESSION, session)
        super.onCreate(savedInstanceState)
    }

    override fun createEpisodeProgressSink(): EpisodeProgressSink = ControlledEpisodeProgressSink

    override fun createMovieProgressSink(): MovieProgressSink = ControlledMovieProgressSink

    private fun candidate(
        id: String,
        capability: PlaybackCapability,
        host: String,
        subject: PlaybackSubject? = null,
    ) = PlaybackCandidate(
        candidateId = id,
        sourceKey = "controlled",
        tmdbKey = subject?.libraryKey ?: "tmdb:controlled:test",
        pageUrl = "https://$host/",
        capability = capability,
        resolverId = ControlledResolver.id,
        authorization = PlaybackAuthorization.GRANTED,
        allowedHosts = setOf(host),
        subject = subject,
    )

    private object ControlledMovieProgressSink : MovieProgressSink {
        override suspend fun loadMovieProgress(movieId: Int): Long = 2_000L

        override suspend fun saveMovieProgress(
            movieId: Int,
            position: Long,
            title: String?,
            posterUrl: String?,
        ): Result<Unit> {
            Log.i("ControlledMovieProgress", "save movieId=$movieId positionMs=$position title=${title ?: ""}")
            return Result.success(Unit)
        }
    }

    private object ControlledEpisodeProgressSink : EpisodeProgressSink {
        private val values = mutableMapOf<String, Long>()

        override suspend fun loadEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Long =
            values[TmdbLibraryKey.episode(seriesId, seasonNumber, episodeNumber)] ?: 0L

        override suspend fun saveEpisodeProgress(
            seriesId: Int,
            seasonNumber: Int,
            episodeNumber: Int,
            position: Long,
            title: String?,
            posterUrl: String?,
        ): Result<Unit> {
            val key = TmdbLibraryKey.episode(seriesId, seasonNumber, episodeNumber)
            values[key] = position
            Log.i("ControlledEpisodeProgress", "save key=$key positionMs=$position title=${title ?: ""}")
            return Result.success(Unit)
        }
    }

    private object ControlledResolver : PlaybackResolver {
        override val id = "controlled-test"
        override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback {
            val mp4 = candidate.capability == PlaybackCapability.DIRECT_MP4
            val bad = candidate.candidateId.contains("bad")
            val subtitles = if (candidate.candidateId.contains("subtitle")) {
                listOf(
                    "data:text/vtt;charset=utf-8," + java.net.URLEncoder.encode(
                        "WEBVTT\n\n00:00:00.000 --> 00:00:08.000\nBESWatch Türkçe altyazı\n",
                        "UTF-8",
                    ),
                )
            } else emptyList()
            return ResolvedPlayback(
                uri = when {
                    bad -> "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/missing.mp4"
                    mp4 -> "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"
                    else -> "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
                },
                mimeType = if (mp4) "video/mp4" else "application/x-mpegURL",
                candidateId = candidate.candidateId,
                allowedHosts = candidate.allowedHosts,
                subtitles = subtitles,
            )
        }
    }
}
