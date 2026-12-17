package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.AnimePlaybackPayload
import com.beswatch.app.data.playback.BoundedPlaybackTransport
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.ScopedAuthorityLease
import com.beswatch.app.data.playback.ScopedCredentialGrant
import com.beswatch.app.data.playback.ScopedCredentialPolicy
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.playback.PlaybackUrlPolicy
import java.net.InetAddress
import java.net.URI
import java.util.UUID

/** Explicit owner approval; returned metadata, headers, or URLs cannot construct this marker. */
data class AnimeOwnerAuthorization(
    val providerNamespace: String,
    val mediaHosts: Set<String>,
    val redirectHosts: Set<String> = emptySet(),
    val segmentHosts: Set<String> = emptySet(),
    val keyHosts: Set<String> = emptySet(),
    val headers: Map<String, String> = emptyMap(),
    /** Names/origins/roles only; values still come exclusively from the trusted owner baseline. */
    val credentialGrants: Set<ScopedCredentialGrant> = emptySet(),
    /** Non-secret process-local references supplied only by the scoped authority flow. */
    val authorityLeaseId: String? = null,
    val authorityLeaseNonce: String? = null,
    val authoritySourceRevision: String? = null,
    val authorityConfigurationDigest: String? = null,
) {
    init {
        require(StremioAddonStore.normalizeBaseUrl(providerNamespace) == providerNamespace)
        require(mediaHosts.isNotEmpty())
        require(allHosts().all(::validHost))
    }

    fun allHosts(): Set<String> = mediaHosts + redirectHosts + segmentHosts + keyHosts

    fun boundedHeaders(): Map<String, String> = BoundedPlaybackTransport.boundedHeaders(headers)

    override fun toString() = "AnimeOwnerAuthorization([redacted])"

    private fun validHost(host: String): Boolean {
        if (host.isBlank() || host != host.trim().lowercase()) return false
        if (host == "*" || host.any { it.isWhitespace() } || host.contains('/') || host.contains('*')) return false
        return runCatching { URI("https://$host").host == host }.getOrDefault(false)
    }
}

/** Non-default owner input for the controlled Anime candidate boundary. */
data class AnimePlaybackOwner(val authorization: AnimeOwnerAuthorization)

private enum class MergeOrder { OWNER_BASELINE_THEN_PROVIDER }

private fun selectedSourceHeaders(
    authorization: AnimeOwnerAuthorization,
    sourceHeaders: Map<String, String>,
    @Suppress("UNUSED_PARAMETER") mergeOrder: MergeOrder,
): Map<String, String> = ScopedCredentialPolicy.candidateHeaders(
    authorization.headers, sourceHeaders, authorization.credentialGrants,
)

enum class AnimeCandidateFailure {
    OWNER_REQUIRED,
    SECURITY,
    TIMEOUT,
    PROVIDER,
    UNAVAILABLE,
}

sealed interface AnimeCandidateDecision {
    data class Unavailable(val reason: AnimeCandidateFailure) : AnimeCandidateDecision
    data class Single(val candidate: PlaybackCandidate) : AnimeCandidateDecision
    data class Multiple(val candidates: List<PlaybackCandidate>) : AnimeCandidateDecision {
        init { require(candidates.size in 2..3) }
    }
}

/** Applies owner verification to already discovered metadata; performs no discovery or re-query. */
class AnimePlaybackCandidateFactory(
    private val resolve: (String) -> List<String> = { host ->
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
    },
) {
    fun select(
        identity: AnimeEpisodeIdentity,
        owner: AnimePlaybackOwner?,
        discovery: StremioDiscovery,
    ): AnimeCandidateDecision = select(identity, owner, discovery, System.currentTimeMillis())

    /** Bare metadata has no provenance, even if a caller also supplies an owner or global grant. */
    @Suppress("UNUSED_PARAMETER")
    fun select(
        identity: AnimeEpisodeIdentity,
        owner: AnimePlaybackOwner?,
        discovery: StremioDiscovery,
        nowMillis: Long,
    ): AnimeCandidateDecision = AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)

    fun select(
        identity: AnimeEpisodeIdentity,
        owner: AnimePlaybackOwner?,
        discovery: ScopedAnimeDiscovery,
        nowMillis: Long = System.currentTimeMillis(),
    ): AnimeCandidateDecision {
        if (owner == null || !discovery.valid(owner, identity)) {
            return AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)
        }
        val snapshot = discovery.authority.snapshot
        if (discovery.discovery.sources.any {
                it.addonId != snapshot.addonId ||
                    StremioAddonStore.normalizeBaseUrl(it.addonUrl) != snapshot.providerNamespace
            }) return AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.SECURITY)
        return selectVerified(identity, owner, discovery, nowMillis)
    }

    private fun selectVerified(
        identity: AnimeEpisodeIdentity,
        owner: AnimePlaybackOwner,
        scopedDiscovery: ScopedAnimeDiscovery,
        nowMillis: Long,
    ): AnimeCandidateDecision {
        val discovery = scopedDiscovery.discovery
        val authorization = owner.authorization
        if (StremioAddonStore.normalizeBaseUrl(identity.providerNamespace) != identity.providerNamespace ||
            authorization.providerNamespace != identity.providerNamespace
        ) return AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)

        val scopedFlow = listOf(
            authorization.authorityLeaseId, authorization.authorityLeaseNonce,
            authorization.authoritySourceRevision, authorization.authorityConfigurationDigest,
        ).any { it != null }
        val scopedLease = if (scopedFlow) {
            verifiedScope(authorization, identity, nowMillis)
        } else null
        if (!scopedFlow || scopedLease == null) {
            return AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)
        }

        var unsafeSource = false
        val verifiedSources = discovery.sources.mapIndexedNotNull { index, source ->
            val uri = runCatching { URI(source.url) }.getOrNull() ?: run {
                unsafeSource = true
                return@mapIndexedNotNull null
            }
            val host = uri.host?.lowercase()?.removeSurrounding("[", "]") ?: run {
                unsafeSource = true
                return@mapIndexedNotNull null
            }
            if (host !in authorization.mediaHosts) return@mapIndexedNotNull null
            if (!PlaybackUrlPolicy(setOf(host), resolve).networkAllowed(source.url)) {
                unsafeSource = true
                return@mapIndexedNotNull null
            }
            val capability = when {
                uri.path.orEmpty().endsWith(".m3u8", true) -> PlaybackCapability.DIRECT_HLS
                uri.path.orEmpty().endsWith(".mp4", true) -> PlaybackCapability.DIRECT_MP4
                else -> {
                    unsafeSource = true
                    return@mapIndexedNotNull null
                }
            }
            Triple(index, source, capability)
        }.take(3)

        val candidates = verifiedSources.map { (index, source, capability) ->
            // DNS may block: re-read the live source and lease using the authority's current clock.
            // Complete every DNS check before creating even the first candidate.
            if (!scopedDiscovery.valid(owner, identity)) {
                return AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)
            }
            PlaybackCandidate(
                candidateId = UUID.randomUUID().toString(),
                sourceKey = "stremio:${source.addonId}",
                tmdbKey = "",
                pageUrl = source.url,
                playerPageUrl = source.url,
                capability = capability,
                resolverId = PlaybackSessionValidator.ANIME_RESOLVER_ID,
                authorization = PlaybackAuthorization.GRANTED,
                allowedHosts = authorization.allHosts(),
                priority = 100 - index,
                label = source.title ?: source.addonName,
                description = source.description,
                quality = source.quality,
                mimeType = source.mimeType,
                headers = selectedSourceHeaders(
                    authorization,
                    source.headers,
                    MergeOrder.OWNER_BASELINE_THEN_PROVIDER,
                ),
                kind = PlaybackSessionKind.ANIME,
                anime = AnimePlaybackPayload(identity),
                authorityLeaseId = authorization.authorityLeaseId,
                authorityLeaseNonce = authorization.authorityLeaseNonce,
                authoritySourceRevision = authorization.authoritySourceRevision,
                authorityConfigurationDigest = authorization.authorityConfigurationDigest,
            )
        }

        // Do not publish earlier candidates if authority changed while assembling the selection.
        if (!scopedDiscovery.valid(owner, identity)) {
            return AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)
        }
        return when {
            candidates.size == 1 -> AnimeCandidateDecision.Single(candidates.single())
            candidates.size > 1 -> AnimeCandidateDecision.Multiple(candidates)
            unsafeSource -> AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.SECURITY)
            discovery.failures.any { it.message.contains("Security", ignoreCase = true) } ->
                AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.SECURITY)
            discovery.failures.any { it.message.contains("Timeout", ignoreCase = true) } ->
                AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.TIMEOUT)
            discovery.failures.isNotEmpty() -> AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.PROVIDER)
            discovery.sources.isNotEmpty() -> AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)
            else -> AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.UNAVAILABLE)
        }
    }

    private fun verifiedScope(
        authorization: AnimeOwnerAuthorization,
        identity: AnimeEpisodeIdentity,
        nowMillis: Long,
    ): ScopedAuthorityLease? {
        val leaseId = authorization.authorityLeaseId
        val nonce = authorization.authorityLeaseNonce
        val revision = authorization.authoritySourceRevision
        val digest = authorization.authorityConfigurationDigest
        if (leaseId.isNullOrBlank() || nonce.isNullOrBlank() || revision.isNullOrBlank() ||
            digest.isNullOrBlank()
        ) return null
        val lease = PlaybackHostRegistry.scopedLease(leaseId, nonce, nowMillis) ?: return null
        return lease.takeIf {
            lease.identity == identity && lease.discoveryOrigin == identity.providerNamespace &&
                lease.sourceRevision == revision && lease.configurationDigest == digest &&
                lease.mediaHosts == authorization.mediaHosts &&
                lease.redirectHosts == authorization.redirectHosts &&
                lease.segmentHosts == authorization.segmentHosts &&
                lease.keyHosts == authorization.keyHosts
        }
    }
}
