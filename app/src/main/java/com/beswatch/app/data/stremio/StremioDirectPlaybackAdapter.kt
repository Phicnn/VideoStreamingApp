package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.data.playback.ResolvedSubtitleTrack
import java.net.URI

/** Shared direct-URI adapter; it never performs stream, title, IMDb or subtitle discovery. */
internal object StremioDirectPlaybackAdapter {
    fun resolve(
        candidate: PlaybackCandidate,
        direct: String,
        requireAllowedHosts: Boolean,
        subtitles: List<ResolvedSubtitleTrack> = emptyList(),
    ): ResolvedPlayback {
        val media = runCatching { URI(direct) }.getOrNull()
            ?: throw StremioException("Gecersiz medya adresi")
        if (!media.scheme.equals("https", ignoreCase = true)) {
            throw StremioException("Yalniz HTTPS medya desteklenir")
        }
        val host = media.host?.lowercase() ?: throw StremioException("Medya host yok")
        val path = media.path.orEmpty().lowercase()
        if (!path.endsWith(".m3u8") && !path.endsWith(".mp4")) {
            throw StremioException("Desteklenmeyen medya bicimi")
        }
        if (requireAllowedHosts && candidate.allowedHosts.isEmpty()) {
            throw StremioSecurityException("Anime medya host izni gerekli")
        }
        if (candidate.allowedHosts.isNotEmpty() && !candidate.allowedHosts.contains(host)) {
            throw StremioException("Medya host izinli degil")
        }
        val mime = candidate.mimeType ?: if (path.endsWith(".m3u8")) {
            "application/x-mpegURL"
        } else {
            "video/mp4"
        }
        return ResolvedPlayback(
            uri = direct,
            mimeType = mime,
            headers = candidate.headers,
            candidateId = candidate.candidateId,
            allowedHosts = if (requireAllowedHosts) candidate.allowedHosts else candidate.allowedHosts.ifEmpty { setOf(host) },
            subtitleTracks = subtitles,
        )
    }
}
