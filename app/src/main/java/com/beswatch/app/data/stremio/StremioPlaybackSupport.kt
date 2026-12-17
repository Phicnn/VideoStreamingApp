package com.beswatch.app.data.stremio

import android.content.Context
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.AnimePlaybackPayload
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.ui.archive.ArchivePlayerActivity

/** Single production entry for Stremio: resolver registration, discovery and launch. */
object StremioPlaybackSupport {
    private var appContext: Context? = null
    private var registered = false

    fun initialize(context: Context) {
        appContext = context.applicationContext
        if (!registered || PlaybackResolverRegistry.find(StremioPlaybackResolver.ID) == null) {
            PlaybackResolverRegistry.register(StremioPlaybackResolver(appContext))
            registered = true
        }
    }

    fun storeOrNull(): StremioAddonStore? = appContext?.let(::StremioAddonStore)

    fun hasEnabledAddon(context: Context): Boolean =
        runCatching { StremioAddonStore(context).read().any { it.enabled } }.getOrDefault(false)

    fun canPlay(context: Context, imdbId: String?): Boolean {
        initialize(context)
        return StremioIdentityMapper.normalizeImdbId(imdbId) != null && hasEnabledAddon(context)
    }

    suspend fun discover(
        context: Context,
        subject: PlaybackSubject,
        imdbId: String?,
    ): StremioDiscovery {
        initialize(context)
        return StremioMultiSourceEngine(storeProvider = ::storeOrNull).discover(context, subject, imdbId)
    }

    /** Creates a session for the selected source and opens the existing resolved player. */
    fun launch(
        context: Context,
        candidate: PlaybackCandidate,
        title: String,
        startPositionMs: Long = 0L,
    ): Boolean {
        initialize(context)
        val resolver = PlaybackResolverRegistry.find(candidate.resolverId) ?: return false
        val sessionId = PlaybackSessionStore.create(
            candidates = listOf(candidate),
            resolverId = resolver.id,
            tmdbKey = candidate.tmdbKey,
            title = title,
            subject = candidate.subject,
            startPositionMillis = startPositionMs.coerceAtLeast(0L),
        )
        context.startActivity(ArchivePlayerActivity.resolvedIntent(context, sessionId, title))
        return true
    }

    /** Anime-only registration and launch; the legacy stremio resolver is left untouched. */
    private fun initializeAnime() {
        if (PlaybackResolverRegistry.find(AnimePlaybackResolver.ID) == null) {
            PlaybackResolverRegistry.register(AnimePlaybackResolver())
        }
    }

    fun launchAnime(
        context: Context,
        decision: AnimeCandidateDecision,
        title: String,
        selectedCandidateId: String? = null,
        startPositionMs: Long = 0L,
    ): Boolean {
        initializeAnime()
        val options = when (decision) {
            is AnimeCandidateDecision.Single -> listOf(decision.candidate)
            is AnimeCandidateDecision.Multiple -> decision.candidates
            is AnimeCandidateDecision.Unavailable -> return false
        }
        val candidate = when {
            selectedCandidateId == null && options.size == 1 -> options.single()
            selectedCandidateId != null -> options.singleOrNull { it.candidateId == selectedCandidateId }
            else -> null
        } ?: return false
        val identity = candidate.anime?.identity ?: return false
        if (candidate.subject != null || candidate.kind != PlaybackSessionKind.ANIME) return false
        val resolver = PlaybackResolverRegistry.find(candidate.resolverId) as? AnimePlaybackResolver ?: return false
        val sessionId = PlaybackSessionStore.create(
            candidates = listOf(candidate),
            resolverId = resolver.id,
            tmdbKey = "",
            title = title,
            subject = null,
            startPositionMillis = startPositionMs.coerceAtLeast(0L),
            kind = PlaybackSessionKind.ANIME,
            anime = AnimePlaybackPayload(identity),
        )
        context.startActivity(ArchivePlayerActivity.resolvedIntent(context, sessionId, title))
        return true
    }

    suspend fun candidates(
        context: Context,
        subject: PlaybackSubject,
        imdbId: String?,
    ): List<PlaybackCandidate> {
        initialize(context)
        val provider = PlaybackCandidateProviders.production() as? StremioCandidateProvider
            ?: return emptyList()
        return provider.candidatesFor(context, subject, imdbId)
    }
}
