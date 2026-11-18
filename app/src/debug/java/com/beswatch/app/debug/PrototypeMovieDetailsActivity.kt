package com.beswatch.app.debug

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebPlaybackCapability
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.playback.PlaybackCandidateProvider
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity

/**
 * Debug-only entry point for the 5B.2 technical prototype.
 *
 * `prototype.live=true` runs real, read-only fullhdfilm discovery and deliberately leaves the
 * playback provider null, so Play stays disabled. The default fixture mode exercises the complete
 * TMDb detail -> discovery -> candidate -> resolver -> Media3 path with an owned/controlled HLS
 * asset; it never pretends that the asset is a fullhdfilm stream.
 */
class PrototypeMovieDetailsActivity : TmdbMovieDetailsActivity() {
    private val live: Boolean
        get() = intent.getBooleanExtra(EXTRA_LIVE, false)

    override fun readDiscoverySources(): List<WebDiscoverySource> {
        val fixture = !live
        return listOf(
            if (fixture) {
                WebDiscoverySource(
                    key = PrototypePlaybackCandidateProvider.SOURCE_KEY,
                    label = "Kontrollü Prototip",
                    url = "https://example.com/film/big-buck-bunny",
                    support = WebSourceSupport(
                        adapterId = PrototypeFixtureDiscoveryAdapter().id,
                        reachability = WebReachability.REACHABLE,
                        autoSearch = WebAutoSearch.SUPPORTED,
                        permission = WebPermission.GRANTED,
                        playback = WebPlaybackCapability.DIRECT_SUPPORTED,
                    ),
                )
            } else {
                WebDiscoverySource(
                    key = "fullhdfilm-live",
                    label = "FullHDFilm (canlı keşif)",
                    url = "https://www.fullhdfilmizlesene.now/",
                    support = WebSourceSupport(
                        adapterId = FullHdFilmDiscoveryAdapter().id,
                        reachability = WebReachability.REACHABLE,
                        autoSearch = WebAutoSearch.SUPPORTED,
                        permission = WebPermission.GRANTED,
                        playback = WebPlaybackCapability.UNVERIFIED,
                    ),
                )
            },
        )
    }

    override fun createDiscoveryAdapters() =
        if (live) listOf(FullHdFilmDiscoveryAdapter()) else listOf(PrototypeFixtureDiscoveryAdapter())

    override fun createPlaybackCandidateProvider(): PlaybackCandidateProvider? =
        if (live) null else PrototypePlaybackCandidateProvider

    override suspend fun resolveDiscoveryHost(host: String): List<String> =
        if (!live && host.equals("example.com", ignoreCase = true)) {
            listOf("93.184.216.34")
        } else {
            super.resolveDiscoveryHost(host)
        }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        if (!live) {
            PlaybackResolverRegistry.register(PrototypePlaybackResolver)
            PlaybackHostRegistry.register(
                PrototypePlaybackResolver.id,
                setOf(PrototypePlaybackResolver.allowedHost),
            )
        }
        super.onCreate(savedInstanceState)
    }

    companion object {
        const val EXTRA_LIVE = "prototype.live"
    }
}
