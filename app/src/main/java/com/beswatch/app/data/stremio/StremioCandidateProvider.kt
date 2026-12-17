package com.beswatch.app.data.stremio

import com.beswatch.app.data.discovery.WebDiscoveryResult
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCandidateProvider
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackSubject
import java.net.URI
import java.util.UUID

/** Candidate provider over user-installed Stremio add-ons (no web discovery required). */
class StremioCandidateProvider(
    private val storeProvider: () -> StremioAddonStore?,
) : PlaybackCandidateProvider {
    override fun candidateFor(
        sourceKey: String,
        movieTmdbId: Int,
        discovery: WebDiscoveryResult,
    ): PlaybackCandidate? = null

    override fun candidateFor(
        sourceKey: String,
        subject: PlaybackSubject,
        discovery: WebDiscoveryResult,
    ): PlaybackCandidate? = null

    /** One candidate per discovered direct source; multiple add-ons/sources stay separate. */
    suspend fun candidatesFor(
        context: android.content.Context,
        subject: PlaybackSubject,
        imdbId: String?,
    ): List<PlaybackCandidate> {
        val discovery = StremioMultiSourceEngine(storeProvider = storeProvider)
            .discover(context, subject, imdbId)
        return discovery.sources.mapIndexedNotNull { index, source ->
            val uri = runCatching { URI(source.url) }.getOrNull() ?: return@mapIndexedNotNull null
            val path = uri.path.orEmpty().lowercase()
            val capability = when {
                path.endsWith(".m3u8") -> PlaybackCapability.DIRECT_HLS
                path.endsWith(".mp4") -> PlaybackCapability.DIRECT_MP4
                else -> return@mapIndexedNotNull null
            }
            PlaybackCandidate(
                candidateId = UUID.randomUUID().toString(),
                sourceKey = "stremio:${source.addonId}",
                tmdbKey = subject.libraryKey,
                pageUrl = source.url,
                playerPageUrl = source.url,
                capability = capability,
                resolverId = StremioPlaybackResolver.ID,
                authorization = PlaybackAuthorization.GRANTED,
                allowedHosts = setOf(source.host),
                subject = subject,
                priority = 100 - index,
                label = source.title ?: source.addonName,
                description = source.description,
                quality = source.quality,
                mimeType = source.mimeType,
                headers = source.headers,
                subtitleEndpoint = StremioAddonStore.subtitleEndpoint(
                    source.addonUrl,
                    StremioIdentityMapper.streamType(subject),
                    StremioIdentityMapper.streamId(subject, imdbId).orEmpty(),
                ),
            )
        }
    }

    /** Compatibility single candidate: first enabled add-on stream endpoint (legacy flow). */
    override fun candidateFor(
        sourceKey: String,
        subject: PlaybackSubject,
        imdbId: String?,
    ): PlaybackCandidate? {
        val addonStore = storeProvider() ?: return null
        val addon = addonStore.read().firstOrNull { it.enabled } ?: return null
        if (!addon.resources.contains("stream")) return null
        val type = StremioIdentityMapper.streamType(subject)
        if (!addon.types.contains(type)) return null
        if (addon.idPrefixes.isNotEmpty() && !addon.idPrefixes.contains("tt")) return null
        val streamId = StremioIdentityMapper.streamId(subject, imdbId) ?: return null
        val endpoint = StremioAddonStore.streamEndpoint(addon.url, type, streamId)
        val host = runCatching { URI(addon.url).host?.lowercase() }.getOrNull() ?: return null
        return PlaybackCandidate(
            candidateId = UUID.randomUUID().toString(),
            sourceKey = "stremio:${addon.id}",
            tmdbKey = subject.libraryKey,
            pageUrl = endpoint,
            capability = PlaybackCapability.DIRECT_HLS,
            resolverId = StremioPlaybackResolver.ID,
            authorization = PlaybackAuthorization.GRANTED,
            allowedHosts = emptySet(),
            subject = subject,
        ).copy(priority = 100)
    }
}
