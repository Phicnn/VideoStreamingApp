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
    /** Preserved generic analyzer status; null unless the generic adapter performed the lookup. */
    val analysisStatus: com.beswatch.app.scraper.GenericHtmlStatus? = null,
    val mediaCandidates: List<String> = emptyList(),
    val iframeCandidates: List<String> = emptyList(),
)

/**
 * Runs the existing bounded coordinator against registered SITE_SOURCE rows. Only provider-owned
 * search adapters resolve page candidates; a guessed slug is never accepted.
 *
 * POC-02A adds an optional generic adapter for explicitly permitted, profile-less sources. The
 * default construction keeps the production adapter set and enables no generic behavior.
 */
class FilmDiscoveryService(
    coordinator: WebDiscoveryCoordinator? = null,
    private val genericAdapter: GenericHtmlDiscoveryAdapter? = null,
    private val genericPermission: (SiteSource) -> Boolean = { false },
) {
    private val coordinator: WebDiscoveryCoordinator = coordinator ?: WebDiscoveryCoordinator(
        adapters = SiteDiscoveryAdapters.all + listOfNotNull(genericAdapter),
    )

    init {
        val adapter = genericAdapter
        if (adapter != null && !this.coordinator.hasAdapter(adapter.id)) {
            throw IllegalArgumentException(
                "Generic adapter '${adapter.id}' is not registered in the supplied coordinator.",
            )
        }
    }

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
        genericAdapter?.beginRun()
        val byKey = enabled.associateBy { it.sourceId }
        val sources = enabled.map { site ->
            WebDiscoverySource(
                key = site.sourceId,
                label = site.siteName,
                url = site.baseUrl,
                support = supportFor(site),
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
            val site = byKey[result.sourceKey] ?: return@mapNotNull null
            // Details are consumed only from this run and only for profile-less generic sources.
            val lookup = genericAdapter
                ?.takeIf { WebProviders.byId(site.providerId) == null }
                ?.consumeLookup(result.sourceKey)
            val found = result.status == WebDiscoveryStatus.FOUND
            FilmDiscoveryOutcome(
                site = site,
                status = result.status,
                pageUrl = if (found) lookup?.pageUrl ?: result.pageUrl else result.pageUrl,
                message = if (found) lookup?.reason ?: result.message else result.message,
                analysisStatus = lookup?.status,
                mediaCandidates = lookup?.mediaCandidates.orEmpty(),
                iframeCandidates = lookup?.iframeCandidates.orEmpty(),
            )
        }
    }

    /**
     * Keeps every known provider on its reviewed profile adapter. A profile-less source keeps the
     * registered generic adapter id but is only GRANTED when [genericPermission] explicitly allows it,
     * so the coordinator reports PERMISSION_DENIED (registration is never permission) with no fetch.
     */
    internal fun supportFor(site: SiteSource): WebSourceSupport {
        val profile = WebProviders.byId(site.providerId)
        if (profile != null) {
            val supported = profile.discoveryAdapterId != null
            return WebSourceSupport(
                adapterId = profile.discoveryAdapterId,
                reachability = WebReachability.REACHABLE,
                autoSearch = if (supported) WebAutoSearch.SUPPORTED else WebAutoSearch.UNSUPPORTED,
                permission = if (supported) WebPermission.GRANTED else WebPermission.DENIED,
                playback = WebPlaybackCapability.UNVERIFIED,
            )
        }
        val generic = genericAdapter
        if (generic != null) {
            val permitted = genericPermission(site)
            return WebSourceSupport(
                adapterId = generic.id,
                reachability = WebReachability.REACHABLE,
                autoSearch = if (permitted) WebAutoSearch.SUPPORTED else WebAutoSearch.UNSUPPORTED,
                permission = if (permitted) WebPermission.GRANTED else WebPermission.DENIED,
                playback = WebPlaybackCapability.UNVERIFIED,
            )
        }
        return WebSourceSupport(
            adapterId = null,
            reachability = WebReachability.REACHABLE,
            autoSearch = WebAutoSearch.UNSUPPORTED,
            permission = WebPermission.DENIED,
            playback = WebPlaybackCapability.UNVERIFIED,
        )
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
