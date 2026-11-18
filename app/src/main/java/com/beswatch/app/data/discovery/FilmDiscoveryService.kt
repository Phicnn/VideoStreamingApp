package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebPlaybackCapability
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.catalog.ContentCategory
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.data.web.FilmSource
import com.beswatch.app.data.web.FilmSourceOrigin
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.PlaybackStrategies
import com.beswatch.app.data.web.SiteSource
import com.beswatch.app.data.web.WebProviders

data class FilmDiscoveryOutcome(
    val site: SiteSource,
    val status: WebDiscoveryStatus,
    val pageUrl: String? = null,
    val message: String? = null,
)

/**
 * Runs the existing bounded coordinator against registered SITE_SOURCE rows. Only provider-owned
 * search adapters resolve page candidates; a guessed slug is never accepted.
 */
class FilmDiscoveryService(
    private val coordinator: WebDiscoveryCoordinator = WebDiscoveryCoordinator(
        adapters = SiteDiscoveryAdapters.all,
    ),
) {
    suspend fun discover(
        sites: List<SiteSource>,
        movie: TmdbMovie,
        category: ContentCategory = ContentCategory.MOVIE,
    ): List<FilmDiscoveryOutcome> {
        val enabled = com.beswatch.app.data.web.SiteSourceEligibility.forCategory(
            sites,
            category,
            WebDiscoveryCoordinator.MAX_SOURCES,
        )
        val byKey = enabled.associateBy { it.sourceId }
        val sources = enabled.map { site ->
            val profile = WebProviders.byId(site.providerId)
            val adapterId = profile?.discoveryAdapterId
            WebDiscoverySource(
                key = site.sourceId,
                label = site.siteName,
                url = site.baseUrl,
                support = WebSourceSupport(
                    adapterId = adapterId,
                    reachability = WebReachability.REACHABLE,
                    autoSearch = if (adapterId != null) WebAutoSearch.SUPPORTED else WebAutoSearch.UNSUPPORTED,
                    permission = if (adapterId != null) WebPermission.GRANTED else WebPermission.DENIED,
                    playback = WebPlaybackCapability.UNVERIFIED,
                ),
            )
        }
        if (sources.isEmpty()) return emptyList()
        val request = DiscoveryRequest.movie(
            tmdbId = movie.id,
            title = movie.title,
            originalTitle = movie.originalTitle,
            year = movie.year,
            imdbId = movie.imdbId,
        )
        return coordinator.discover(sources, request).mapNotNull { result ->
            byKey[result.sourceKey]?.let { site ->
                FilmDiscoveryOutcome(site, result.status, result.pageUrl, result.message)
            }
        }
    }

    /** Persists only exact FOUND results and never replaces a manual row for the same provider. */
    fun persistFounds(
        outcomes: List<FilmDiscoveryOutcome>,
        movie: TmdbMovie,
        store: FilmSourceStore,
        now: Long = System.currentTimeMillis(),
    ): List<FilmDiscoveryOutcome> = outcomes.map { outcome ->
        if (outcome.status != WebDiscoveryStatus.FOUND || outcome.pageUrl == null) return@map outcome
        val profile = WebProviders.byId(outcome.site.providerId) ?: return@map outcome.copy(
            status = WebDiscoveryStatus.UNSUPPORTED,
            message = "Sağlayıcı profili yok.",
        )
        if (PlaybackStrategies.choose(profile) == com.beswatch.app.data.web.PlaybackStrategy.UNSUPPORTED) {
            return@map outcome.copy(
                status = WebDiscoveryStatus.UNSUPPORTED,
                message = "Desteklenen oynatma yöntemi yok.",
            )
        }
        val source = FilmSource(
            tmdbId = movie.id,
            title = movie.title,
            year = movie.year,
            providerId = profile.id,
            providerName = profile.name,
            pageUrl = outcome.pageUrl,
            filmMatchVerified = true,
            playbackUserConfirmed = false,
            playbackTechnicallyConfirmed = false,
            lastVerifiedAt = now,
            origin = FilmSourceOrigin.DISCOVERED,
            discoveryMethod = outcome.site.discoveryCapability.name,
        )
        store.upsertDiscovered(source).fold(
            onSuccess = { stored ->
                if (stored) outcome.copy(message = "Film sayfası bulundu; kaynak listesine eklendi.")
                else outcome.copy(message = "Film sayfası bulundu; mevcut manuel kayıt korundu.")
            },
            onFailure = { error ->
                outcome.copy(status = WebDiscoveryStatus.ERROR, message = error.message ?: "Kaydedilemedi.")
            },
        )
    }
}
