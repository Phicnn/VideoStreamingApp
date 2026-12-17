package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import java.net.URI
import java.util.UUID

data class PlaybackCandidate(
    val candidateId: String,
    val sourceKey: String,
    val tmdbKey: String,
    val pageUrl: String,
    val playerPageUrl: String? = null,
    val playerKind: String? = null,
    val capability: PlaybackCapability = PlaybackCapability.DIRECT_HLS,
    val resolverId: String? = null,
    val authorization: PlaybackAuthorization = PlaybackAuthorization.UNKNOWN,
    val allowedHosts: Set<String> = emptySet(),
    val subtitleHints: List<String> = emptyList(),
    val priority: Int = 0,
    val label: String? = null,
    val description: String? = null,
    val quality: String? = null,
    val mimeType: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitleEndpoint: String? = null,
    /** Typed identity for new callers; older movie candidates may leave this null. */
    val subject: PlaybackSubject? = null,
    val kind: PlaybackSessionKind = PlaybackSessionKind.LEGACY,
    val anime: AnimePlaybackPayload? = null,
    /** Non-secret local references for scoped Anime owner leases only. */
    val authorityLeaseId: String? = null,
    val authorityLeaseNonce: String? = null,
    val authoritySourceRevision: String? = null,
    val authorityConfigurationDigest: String? = null,
) {
    override fun toString() = "PlaybackCandidate(kind=$kind, capability=$capability, private=[redacted])"
}

enum class PlaybackSessionKind { LEGACY, ANIME }

/** Foreign provider identity is never represented as a TMDb [PlaybackSubject]. */
data class AnimePlaybackPayload(val identity: AnimeEpisodeIdentity) {
    override fun toString() = "AnimePlaybackPayload([redacted])"
}

enum class PlaybackCapability { DIRECT_HLS, DIRECT_MP4, UNSUPPORTED, AUTH_REQUIRED, DRM_REQUIRED }

enum class PlaybackAuthorization { GRANTED, DENIED, UNKNOWN }

data class ResolvedSubtitleTrack(
    val url: String,
    val language: String?,
    val label: String?,
    val mimeType: String?,
) {
    override fun toString() = "ResolvedSubtitleTrack([redacted])"
}
data class ResolvedPlayback(
    val uri: String,
    val mimeType: String,
    val headers: Map<String, String> = emptyMap(),
    val expiresAtMillis: Long? = null,
    val subtitles: List<String> = emptyList(),
    val candidateId: String,
    val allowedHosts: Set<String> = emptySet(),
    val subtitleTracks: List<ResolvedSubtitleTrack> = emptyList(),
    val transportPolicy: ScopedTransportPolicy? = null,
) {
    override fun toString() = "ResolvedPlayback(private=[redacted])"
}

enum class PlaybackState {
    RESOLVED,
    STREAM_VERIFIED,
    STARTING,
    FIRST_FRAME,
    PLAYBACK_CONFIRMED,
    PLAYBACK_FAILED,
    AUTH_REQUIRED,
    DRM_REQUIRED,
    UNSUPPORTED_ENCRYPTION,
    MEDIA_UNRESOLVED,
}

enum class PlaybackFailureKind {
    NETWORK,
    TIMEOUT,
    UNAVAILABLE,
    ACCESS,
    RATE_LIMIT,
    FORMAT,
    SECURITY,
    NO_FIRST_FRAME,
    NO_POSITION_PROGRESS,
    ALL_CANDIDATES_FAILED,
    SESSION_EXPIRED,
}

data class PlaybackResult(
    val state: PlaybackState,
    val candidateId: String? = null,
    val failure: PlaybackFailureKind? = null,
    val retryAfterSeconds: Long? = null,
)

interface PlaybackResolver {
    val id: String
    suspend fun resolve(candidate: PlaybackCandidate): ResolvedPlayback
}

/** Production is intentionally empty until an authorized provider/resolver exists. */
object PlaybackResolverRegistry {
    private val resolvers = linkedMapOf<String, PlaybackResolver>()

    @Synchronized
    fun register(resolver: PlaybackResolver) {
        resolvers[resolver.id] = resolver
    }

    @Synchronized
    fun find(id: String?): PlaybackResolver? = id?.let(resolvers::get)

    @Synchronized
    fun clear() = resolvers.clear()
}

data class PlaybackSession(
    val id: String,
    val candidates: List<PlaybackCandidate>,
    val resolverId: String,
    val tmdbKey: String,
    val title: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val subject: PlaybackSubject? = null,
    val posterUrl: String? = null,
    val startPositionMillis: Long = 0L,
    val kind: PlaybackSessionKind = PlaybackSessionKind.LEGACY,
    val anime: AnimePlaybackPayload? = null,
)

enum class PlaybackSessionValidation { VALID, EXPIRED, MIXED_IDENTITY, MALFORMED }

/** Public player-side gate; malformed or foreign sessions never fall back to legacy playback. */
object PlaybackSessionValidator {
    const val ANIME_RESOLVER_ID = "stremio-anime"

    fun validate(
        session: PlaybackSession,
        nowMillis: Long = System.currentTimeMillis(),
    ): PlaybackSessionValidation {
        if (nowMillis >= session.expiresAtMillis || session.createdAtMillis >= session.expiresAtMillis) {
            return PlaybackSessionValidation.EXPIRED
        }
        if (session.candidates.isEmpty() || session.candidates.size > 3) return PlaybackSessionValidation.MALFORMED
        val identities = session.candidates.map { it.anime?.identity }.distinct()
        if (session.kind == PlaybackSessionKind.ANIME) {
            val identity = session.anime?.identity ?: return PlaybackSessionValidation.MIXED_IDENTITY
            if (session.subject != null || identities != listOf(identity)) return PlaybackSessionValidation.MIXED_IDENTITY
            if (session.resolverId != ANIME_RESOLVER_ID) return PlaybackSessionValidation.MIXED_IDENTITY
            if (session.candidates.any { candidate ->
                    candidate.kind != PlaybackSessionKind.ANIME || candidate.subject != null ||
                        candidate.resolverId != ANIME_RESOLVER_ID || candidate.tmdbKey.isNotBlank() ||
                        session.tmdbKey.isNotBlank() || candidate.authorization != PlaybackAuthorization.GRANTED ||
                        (candidate.capability != PlaybackCapability.DIRECT_HLS &&
                            candidate.capability != PlaybackCapability.DIRECT_MP4) ||
                        candidate.allowedHosts.isEmpty() || candidate.playerPageUrl.isNullOrBlank() ||
                        candidate.subtitleEndpoint != null || candidate.subtitleHints.isNotEmpty()
                }
            ) return PlaybackSessionValidation.MALFORMED
            val scopedCandidates = session.candidates.filter { it.authorityLeaseId != null }
            if (scopedCandidates.isNotEmpty() && scopedCandidates.size != session.candidates.size) {
                return PlaybackSessionValidation.MALFORMED
            }
            if (session.candidates.any {
                    !candidateScopeValid(it, identity, nowMillis)
                }
            ) return PlaybackSessionValidation.MALFORMED
        } else {
            if (session.anime != null || identities.any { it != null } ||
                session.candidates.any { it.kind != PlaybackSessionKind.LEGACY }
            ) return PlaybackSessionValidation.MIXED_IDENTITY
        }
        return if (session.candidates.all { it.resolverId == session.resolverId }) {
            PlaybackSessionValidation.VALID
        } else {
            PlaybackSessionValidation.MIXED_IDENTITY
        }
    }

    /** Legacy candidates require no lease here; their global grants are checked separately. */
    internal fun candidateScopeValid(
        candidate: PlaybackCandidate,
        identity: AnimeEpisodeIdentity,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val references = listOf(
            candidate.authorityLeaseId, candidate.authorityLeaseNonce,
            candidate.authoritySourceRevision, candidate.authorityConfigurationDigest,
        )
        if (references.all { it == null }) return true
        val leaseId = candidate.authorityLeaseId
        val nonce = candidate.authorityLeaseNonce
        val revision = candidate.authoritySourceRevision
        val digest = candidate.authorityConfigurationDigest
        val direct = candidate.playerPageUrl
        val host = runCatching {
            URI(requireNotNull(direct)).host?.lowercase()?.removeSurrounding("[", "]")
        }.getOrNull()
        if (leaseId.isNullOrBlank() || nonce.isNullOrBlank() || revision.isNullOrBlank() ||
            digest.isNullOrBlank() || host.isNullOrBlank()
        ) return false
        return PlaybackHostRegistry.authorizedScopedHosts(
            ANIME_RESOLVER_ID, leaseId, identity, revision, digest, nonce,
            candidate.allowedHosts, nowMillis = nowMillis,
        ) != null && PlaybackHostRegistry.authorizedScopedHosts(
            ANIME_RESOLVER_ID, leaseId, identity, revision, digest, nonce,
            setOf(host), role = ScopedHostRole.MEDIA, nowMillis = nowMillis,
        ) != null
    }
}

/** In-memory-only transport: no URL, token, Cookie or Authorization is placed in an Intent. */
object PlaybackSessionStore {
    private const val MAX_SESSIONS = 8
    private const val TTL_MILLIS = 60_000L
    private val sessions = linkedMapOf<String, PlaybackSession>()

    @Synchronized
    fun create(
        candidates: List<PlaybackCandidate>,
        resolverId: String,
        tmdbKey: String,
        title: String,
        nowMillis: Long = System.currentTimeMillis(),
        subject: PlaybackSubject? = null,
        posterUrl: String? = null,
        startPositionMillis: Long = 0L,
        kind: PlaybackSessionKind = PlaybackSessionKind.LEGACY,
        anime: AnimePlaybackPayload? = null,
    ): String {
        require(candidates.isNotEmpty())
        require(candidates.size <= 3)
        require(resolverId.isNotBlank())
        if (sessions.size >= MAX_SESSIONS) sessions.remove(sessions.keys.first())
        val id = UUID.randomUUID().toString()
        val session = PlaybackSession(
            id, candidates.take(3), resolverId, tmdbKey, sanitizeTitle(title), nowMillis,
            nowMillis + TTL_MILLIS, subject, posterUrl, startPositionMillis.coerceAtLeast(0),
            kind, anime,
        )
        require(PlaybackSessionValidator.validate(session, nowMillis) == PlaybackSessionValidation.VALID) {
            "Mixed, malformed or inconsistent playback session"
        }
        sessions[id] = session
        return id
    }

    @Synchronized
    fun get(id: String, nowMillis: Long = System.currentTimeMillis()): PlaybackSession? {
        val session = sessions[id] ?: return null
        if (nowMillis >= session.expiresAtMillis) {
            sessions.remove(id)
            return null
        }
        return session.takeIf {
            PlaybackSessionValidator.validate(it, nowMillis) == PlaybackSessionValidation.VALID
        }
    }

    @Synchronized
    fun remove(id: String) { sessions.remove(id) }

    @Synchronized
    fun clear() = sessions.clear()

    private fun sanitizeTitle(value: String) =
        value.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(240)
}

/**
 * A provider is the only bridge from a discovery result to a playable candidate. The production
 * registry is empty; a FOUND result must never enable Play by itself.
 */
interface PlaybackCandidateProvider {
    fun candidateFor(
        sourceKey: String,
        movieTmdbId: Int,
        discovery: com.beswatch.app.data.discovery.WebDiscoveryResult,
    ): PlaybackCandidate?

    /**
     * Typed entry point. The default keeps existing movie-only providers source-compatible and
     * deliberately returns null for episodes unless an authorized provider overrides it.
     */
    fun candidateFor(
        sourceKey: String,
        subject: PlaybackSubject,
        discovery: com.beswatch.app.data.discovery.WebDiscoveryResult,
    ): PlaybackCandidate? = when (subject) {
        is PlaybackSubject.Movie -> candidateFor(sourceKey, subject.tmdbId, discovery)
        is PlaybackSubject.SeriesEpisode -> candidateFor(sourceKey, subject, discovery)
    }

    fun candidateFor(
        sourceKey: String,
        episode: PlaybackSubject.SeriesEpisode,
        discovery: com.beswatch.app.data.discovery.WebDiscoveryResult,
    ): PlaybackCandidate? = null

    /** Direct subject entry without web discovery (user-installed add-on). */
    fun candidateFor(
        sourceKey: String,
        subject: PlaybackSubject,
        imdbId: String?,
    ): PlaybackCandidate? = null
}

/**
 * Stream discovery remains fail-closed until a separately authorized provider contract
 * is ready. Returning metadata never enables a playable candidate by itself.
 */
object PlaybackCandidateProviders {
    fun production(): PlaybackCandidateProvider? = null
}
