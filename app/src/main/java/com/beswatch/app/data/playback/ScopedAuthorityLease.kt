package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity

/** Local bounded lease, not provider authentication or an endpoint revocation protocol. */
data class ScopedAuthorityLease(
    val id: String,
    val ownerNonce: String,
    val identity: AnimeEpisodeIdentity,
    val sourceRevision: String,
    val configurationDigest: String?,
    val discoveryOrigin: String,
    val mediaHosts: Set<String>,
    val redirectHosts: Set<String> = emptySet(),
    val segmentHosts: Set<String> = emptySet(),
    val keyHosts: Set<String> = emptySet(),
    val expiresAtMillis: Long,
    /** Captured at issuance; a delayed registration after namespace invalidation cannot revive it. */
    internal val registryGeneration: Long = PlaybackHostRegistry.namespaceGeneration(identity.providerNamespace),
) {
    fun allHosts(): Set<String> = mediaHosts + redirectHosts + segmentHosts + keyHosts

    override fun toString() = "ScopedAuthorityLease([redacted])"
}

enum class ScopedHostRole { MEDIA, REDIRECT, SEGMENT, KEY }
