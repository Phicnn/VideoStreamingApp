package com.beswatch.app.data.stremio

import android.content.Context
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackResolver
import com.beswatch.app.data.playback.ResolvedPlayback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import com.beswatch.app.data.playback.ResolvedSubtitleTrack
import java.net.URI
import java.net.URLDecoder

/** Resolves a selected direct Stremio source; keeps endpoint fallback for old candidates. */
class StremioPlaybackResolver(
    private val appContext: Context? = null,
    private val client: StremioClient = StremioClient(),
) : PlaybackResolver {
    override val id: String = ID

    override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback {
        candidate.playerPageUrl?.let { direct ->
            return StremioDirectPlaybackAdapter.resolve(
                candidate = candidate,
                direct = direct,
                requireAllowedHosts = false,
                subtitles = subtitleTracksFor(candidate),
            )
        }
        val endpoint = candidate.pageUrl
        val uri = runCatching { URI(endpoint) }.getOrNull()
            ?: throw StremioException("Gecersiz stream adresi")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw StremioException("Yalniz HTTPS stream desteklenir")
        }
        val stream = client.fetchStreams(endpoint).firstOrNull()
            ?: throw StremioException("Oynatilabilir stream bulunamadi")
        val media = runCatching { URI(stream.url) }.getOrNull()
            ?: throw StremioException("Gecersiz medya adresi")
        if (!media.scheme.equals("https", ignoreCase = true)) {
            throw StremioException("Yalniz HTTPS medya desteklenir")
        }
        val host = media.host?.lowercase() ?: throw StremioException("Medya host yok")
        val path = media.path.orEmpty().lowercase()
        val capability = when {
            path.endsWith(".m3u8") -> PlaybackCapability.DIRECT_HLS
            path.endsWith(".mp4") -> PlaybackCapability.DIRECT_MP4
            else -> throw StremioException("Desteklenmeyen medya bicimi")
        }
        if (candidate.capability != PlaybackCapability.DIRECT_HLS &&
            candidate.capability != PlaybackCapability.DIRECT_MP4
        ) {
            throw StremioException("Aday dogrudan oynatilabilir degil")
        }
        if (candidate.allowedHosts.isNotEmpty() && !candidate.allowedHosts.contains(host)) {
            throw StremioException("Medya host izinli degil")
        }
        return ResolvedPlayback(
            uri = stream.url,
            mimeType = stream.mimeType ?: if (capability == PlaybackCapability.DIRECT_HLS) {
                "application/x-mpegURL"
            } else {
                "video/mp4"
            },
            headers = stream.headers,
            candidateId = candidate.candidateId,
            allowedHosts = setOf(host),
            subtitleTracks = subtitleTracksFor(candidate),
        )
    }

    internal suspend fun subtitleTracksFor(candidate: PlaybackCandidate): List<ResolvedSubtitleTrack> {
        val context = appContext
        try {
            if (context != null) {
                val identity = subtitleIdentity(candidate)
                if (identity != null) {
                    // Provider query takes the base IMDb id once. Season/episode are
                    // appended by the subject, not twice through a pre-qualified identity.
                    val providerIdentity = StremioIdentityMapper.normalizeImdbId(
                        identity.substringBefore(':'),
                    ) ?: return emptyList()
                    return StremioSubtitlesSupport.query(
                        context, requireNotNull(candidate.subject), providerIdentity, client,
                    ).filterNot { it.failed }
                        .flatMap { it.subtitles }
                        .distinctBy { it.url }
                        .sortedBy { if (isTurkish(it.language, it.label)) 0 else 1 }
                        .map { it.toResolvedTrack() }
                }
            }
            // Legacy injected resolver candidates without an app Context still work.
            val endpoint = candidate.subtitleEndpoint?.takeIf { it.startsWith("https://") }
                ?: return emptyList()
            return withTimeout(5_000L) { client.fetchSubtitles(endpoint) }
                .sortedBy { if (isTurkish(it.language, it.label)) 0 else 1 }
                .map { it.toResolvedTrack() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return emptyList<ResolvedSubtitleTrack>()
        }
    }

    private fun subtitleIdentity(candidate: PlaybackCandidate): String? {
        val subject = candidate.subject ?: return null
        val endpoint = candidate.subtitleEndpoint ?: return null
        val parts = runCatching {
            URI(endpoint).path.trim('/').split('/').filter { it.isNotBlank() }
        }.getOrNull() ?: return null
        if (parts.size < 3 || parts.first() != "subtitles" ||
            parts[1] != StremioIdentityMapper.streamType(subject)
        ) {
            return null
        }
        val identity = runCatching {
            URLDecoder.decode(parts.drop(2).joinToString("/"), "UTF-8").removeSuffix(".json")
        }.getOrNull() ?: return null
        return when (subject) {
            is PlaybackSubject.Movie -> StremioIdentityMapper.normalizeImdbId(identity)
            is PlaybackSubject.SeriesEpisode -> {
                val fields = identity.split(':')
                val imdb = if (fields.size == 3) {
                    StremioIdentityMapper.normalizeImdbId(fields[0])
                } else {
                    null
                } ?: return null
                val expected = "$imdb:${subject.seasonNumber}:${subject.episodeNumber}"
                // Exact IMDb identity, including exact season and episode; no title matching.
                if (identity == expected) identity else null
            }
        }
    }

    private fun StremioSubtitle.toResolvedTrack(): ResolvedSubtitleTrack = ResolvedSubtitleTrack(
        url,
        language,
        label,
        subtitleMime(format, url),
    )

    private fun subtitleMime(format: String?, url: String): String {
        val value = format?.lowercase().orEmpty()
        return when {
            value.contains("vtt") || url.contains(".vtt", ignoreCase = true) -> "text/vtt"
            value.contains("srt") || url.contains(".srt", ignoreCase = true) -> "application/x-subrip"
            value.contains("ass") || url.contains(".ass", ignoreCase = true) -> "text/x-ssa"
            // OpenSubtitles and similar add-ons may omit `format` and use
            // an opaque download URL; their standard text format is SRT.
            else -> "application/x-subrip"
        }
    }

    private fun isTurkish(language: String?, label: String?): Boolean {
        val lang = language?.lowercase().orEmpty()
        if (lang in setOf("tr", "tur", "turkish", "tr-tr")) return true
        val text = label?.lowercase().orEmpty()
        return text.contains("türk") || text.contains("turk")
    }
    companion object {
        const val ID = "stremio"
    }
}
