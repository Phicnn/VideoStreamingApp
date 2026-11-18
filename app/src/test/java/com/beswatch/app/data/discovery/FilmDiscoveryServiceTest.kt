package com.beswatch.app.data.discovery

import android.content.Context
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.data.web.FilmSourceOrigin
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.SiteSource
import com.beswatch.app.data.web.SiteSourceFactory
import com.beswatch.app.data.web.SiteDiscoveryCapability
import com.beswatch.app.data.web.PlaybackStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FilmDiscoveryServiceTest {
    private val movie = TmdbMovie(
        id = 157336,
        title = "Yıldızlararası",
        originalTitle = "Interstellar",
        year = "2014",
        overview = null,
        rating = null,
        voteCount = 0,
        genres = emptyList(),
        cast = emptyList(),
        directors = emptyList(),
        posterUrl = null,
        backdropUrl = null,
    )

    @Test fun foundFullhdPageIsAutoPersistedAsDiscovered() {
        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("film_discovery_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = FilmSourceStore(prefs)
        val site = SiteSourceFactory.fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        val found = FilmDiscoveryOutcome(
            site,
            WebDiscoveryStatus.FOUND,
            "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/",
        )
        val result = FilmDiscoveryService().persistFounds(listOf(found), movie, store).single()
        assertEquals(WebDiscoveryStatus.FOUND, result.status)
        val stored = store.forMovie(157336).single()
        assertEquals("https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/", stored.pageUrl)
        assertEquals(FilmSourceOrigin.DISCOVERED, stored.origin)
        assertTrue(!stored.playbackUserConfirmed)
    }

    @Test fun unsupportedUnknownSiteIsNotPersisted() {
        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("film_discovery_test_unknown", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = FilmSourceStore(prefs)
        val site = SiteSourceFactory.fromUrl("https://example.com").getOrThrow()
        val outcome = FilmDiscoveryOutcome(site, WebDiscoveryStatus.UNSUPPORTED)
        val result = FilmDiscoveryService().persistFounds(listOf(outcome), movie, store).single()
        assertEquals(WebDiscoveryStatus.UNSUPPORTED, result.status)
        assertTrue(store.forMovie(157336).isEmpty())
    }
}
