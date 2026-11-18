package com.beswatch.app.data.playback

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
    /** Typed identity for new callers; older movie candidates may leave this null. */
    val subject: PlaybackSubject? = null,
)

enum class PlaybackCapability { DIRECT_HLS, DIRECT_MP4, UNSUPPORTED, AUTH_REQUIRED, DRM_REQUIRED }

enum class PlaybackAuthorization { GRANTED, DENIED, UNKNOWN }

data class ResolvedPlayback(
    val uri: String,
    val mimeType: String,
    val headers: Map<String, String> = emptyMap(),
    val expiresAtMillis: Long? = null,
    val subtitles: List<String> = emptyList(),
    val candidateId: String,
    val allowedHosts: Set<String> = emptySet(),
)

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
)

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
    ): String {
        require(candidates.isNotEmpty())
        require(candidates.size <= 3)
        require(resolverId.isNotBlank())
        if (sessions.size >= MAX_SESSIONS) sessions.remove(sessions.keys.first())
        val id = UUID.randomUUID().toString()
        sessions[id] = PlaybackSession(
            id, candidates.take(3), resolverId, tmdbKey, sanitizeTitle(title), nowMillis,
            nowMillis + TTL_MILLIS, subject, posterUrl, startPositionMillis.coerceAtLeast(0),
        )
        return id
    }

    @Synchronized
    fun get(id: String, nowMillis: Long = System.currentTimeMillis()): PlaybackSession? {
        val session = sessions[id] ?: return null
        if (nowMillis >= session.expiresAtMillis) {
            sessions.remove(id)
            return null
        }
        return session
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
}

object PlaybackCandidateProviders {
    fun production(): PlaybackCandidateProvider? = null
}
