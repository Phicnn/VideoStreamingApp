package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackResolver
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.playback.ResolvedPlayback

/** Thin, selected-candidate-only Anime adapter. No second stream lookup or subtitle query. */
class AnimePlaybackResolver : PlaybackResolver {
    override val id: String = PlaybackSessionValidator.ANIME_RESOLVER_ID

    override suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback =
        resolveAt(candidate, System.currentTimeMillis())

    internal suspend fun resolveAt(candidate: PlaybackCandidate, nowMillis: Long): ResolvedPlayback {
        if (candidate.kind != PlaybackSessionKind.ANIME || candidate.anime == null ||
            candidate.subject != null || candidate.resolverId != id ||
            candidate.authorization != PlaybackAuthorization.GRANTED
        ) throw StremioSecurityException("Anime aday yetkilendirmesi gecersiz")
        val scoped = candidate.authorityLeaseId != null
        val scopeValid = PlaybackSessionValidator.candidateScopeValid(
            candidate, requireNotNull(candidate.anime).identity, nowMillis,
        )
        if (!scopeValid || (!scoped && PlaybackHostRegistry.authorizedHosts(id, candidate.allowedHosts) == null)) {
            throw StremioSecurityException("Anime aday yetkilendirmesi gecersiz")
        }
        val direct = candidate.playerPageUrl ?: throw StremioException("Secilmis Anime medya adresi yok")
        return StremioDirectPlaybackAdapter.resolve(
            candidate = candidate,
            direct = direct,
            requireAllowedHosts = true,
        )
    }

    companion object {
        const val ID = PlaybackSessionValidator.ANIME_RESOLVER_ID
    }
}
