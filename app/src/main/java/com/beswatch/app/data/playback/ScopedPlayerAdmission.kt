package com.beswatch.app.data.playback

/** Read-only Anime admission at the player boundary; never falls back to a global host grant. */
object ScopedPlayerAdmission {
    fun authorizedHosts(
        candidate: PlaybackCandidate,
        resolverId: String,
        requestedHosts: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Set<String>? {
        try {
            if (candidate.kind != PlaybackSessionKind.ANIME ||
                resolverId != PlaybackSessionValidator.ANIME_RESOLVER_ID ||
                candidate.resolverId != resolverId
            ) return null
            val identity = candidate.anime?.identity ?: return null
            val leaseId = candidate.authorityLeaseId?.takeIf { it.isNotBlank() } ?: return null
            val nonce = candidate.authorityLeaseNonce?.takeIf { it.isNotBlank() } ?: return null
            val revision = candidate.authoritySourceRevision?.takeIf { it.isNotBlank() } ?: return null
            val digest = candidate.authorityConfigurationDigest?.takeIf { it.isNotBlank() } ?: return null
            if (!PlaybackSessionValidator.candidateScopeValid(candidate, identity, nowMillis) ||
                !PlaybackHostRegistry.validScope(leaseId, nonce, identity, revision, digest, nowMillis)
            ) return null
            val requested = requestedHosts.map { it.trim().lowercase() }.toSet()
            if (requested.isEmpty()) return null
            return PlaybackHostRegistry.authorizedScopedHosts(
                PlaybackSessionValidator.ANIME_RESOLVER_ID, leaseId, identity, revision, digest,
                nonce, requested, nowMillis = nowMillis,
            )?.takeIf { it == requested }
        } catch (_: Exception) {
            return null
        }
    }
}
