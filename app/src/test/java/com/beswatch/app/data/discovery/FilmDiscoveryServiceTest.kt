package com.beswatch.app.data.discovery

import android.content.Context
import com.beswatch.app.data.catalog.ContentCategory
import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.data.web.FilmSourceOrigin
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.SiteSource
import com.beswatch.app.data.web.SiteSourceFactory
import com.beswatch.app.data.web.SiteDiscoveryCapability
import com.beswatch.app.data.web.PlaybackStrategy
import com.beswatch.app.scraper.GenericHtmlStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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

    // POC-02A: generic adapter selection, detail propagation and safe persistence boundaries.

    private fun customSite(): SiteSource = SiteSource(
        sourceId = "site-film.example",
        providerId = "custom:film.example",
        siteName = "film.example",
        baseUrl = "https://film.example/film/aile-plani-the-family-plan/",
        enabled = true,
        discoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
        playerCapabilities = setOf(PlaybackStrategy.UNSUPPORTED),
        allowedHosts = setOf("film.example"),
        lastCheckedAt = null,
        contentCategories = setOf(ContentCategory.MOVIE),
    )

    private fun genericMovie() = TmdbMovie(
        id = 1,
        title = "Aile Planı",
        originalTitle = "The Family Plan",
        year = "2023",
        overview = null,
        rating = null,
        voteCount = 0,
        genres = emptyList(),
        cast = emptyList(),
        directors = emptyList(),
        posterUrl = null,
        backdropUrl = null,
    )

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/scraper/$name")?.bufferedReader()?.use { it.readText() }
            ?: error("Missing fixture $name")

    @Test fun knownProviderKeepsItsProfileAdapterEvenWithBroadGenericPermission() {
        val site = SiteSourceFactory.fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        val service = FilmDiscoveryService(
            genericAdapter = GenericHtmlDiscoveryAdapter(),
            genericPermission = { true },
        )

        val support = service.supportFor(site)
        assertEquals("fullhd-autocomplete", support.adapterId)
        assertEquals(WebAutoSearch.SUPPORTED, support.autoSearch)
        assertEquals(WebPermission.GRANTED, support.permission)
    }

    @Test fun customSourceIsGenericOnlyWhenExplicitlyPermitted() {
        val site = customSite()
        val permitted = FilmDiscoveryService(
            genericAdapter = GenericHtmlDiscoveryAdapter(),
            genericPermission = { it.sourceId == site.sourceId },
        )
        assertEquals(GenericHtmlDiscoveryAdapter.ID, permitted.supportFor(site).adapterId)

        val denied = FilmDiscoveryService()
        assertNull(denied.supportFor(site).adapterId)
        assertEquals(WebPermission.DENIED, denied.supportFor(site).permission)
        assertEquals(WebAutoSearch.UNSUPPORTED, denied.supportFor(site).autoSearch)
    }

    @Test fun permittedGenericSourceReturnsDetailedOutcomeAndIsNotPersisted() = runBlocking {
        val site = customSite()
        val adapter = GenericHtmlDiscoveryAdapter(fetch = { fixture("generic_jsonld_movie.html") })
        val service = FilmDiscoveryService(
            coordinator = WebDiscoveryCoordinator(
                adapters = listOf(adapter),
                hostResolver = { listOf("93.184.216.34") },
            ),
            genericAdapter = adapter,
            genericPermission = { it.sourceId == site.sourceId },
        )

        val outcome = service.discover(listOf(site), genericMovie()).single()
        assertEquals(WebDiscoveryStatus.FOUND, outcome.status)
        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, outcome.analysisStatus)
        assertEquals("film.example", outcome.site.siteName)
        assertEquals("https://film.example/film/aile-plani-the-family-plan/", outcome.pageUrl)
        assertEquals(listOf("https://cdn.film.example/media/aile-plani/master.m3u8"), outcome.mediaCandidates)
        assertTrue(outcome.iframeCandidates.isEmpty())

        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("film_discovery_generic_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = FilmSourceStore(prefs)
        val persisted = service.persistFounds(listOf(outcome), genericMovie(), store).single()
        assertEquals(WebDiscoveryStatus.UNSUPPORTED, persisted.status)
        assertTrue(store.forMovie(1).isEmpty())
    }

    @Test fun unpermittedCustomSourceIsPermissionDeniedAndFetchesNothing() = runBlocking {
        var fetches = 0
        val adapter = GenericHtmlDiscoveryAdapter(fetch = { fetches++; fixture("generic_jsonld_movie.html") })
        val service = FilmDiscoveryService(
            coordinator = WebDiscoveryCoordinator(
                adapters = listOf(adapter),
                hostResolver = { listOf("93.184.216.34") },
            ),
            genericAdapter = adapter,
            genericPermission = { false },
        )

        val outcome = service.discover(listOf(customSite()), genericMovie()).single()
        assertEquals(WebDiscoveryStatus.PERMISSION_DENIED, outcome.status)
        assertEquals(0, fetches)
        assertNull(outcome.analysisStatus)
        assertNull(outcome.pageUrl)
    }

    // POC-02A.1 stabilization: per-run details, wiring guard, status preservation.

    private fun serviceWith(
        adapter: GenericHtmlDiscoveryAdapter,
        permission: (SiteSource) -> Boolean,
        deadlineMillis: Long = 15_000,
        hostResolver: suspend (String) -> List<String> = { listOf("93.184.216.34") },
    ) = FilmDiscoveryService(
        coordinator = WebDiscoveryCoordinator(
            adapters = listOf(adapter),
            hostResolver = hostResolver,
            deadlineMillis = deadlineMillis,
        ),
        genericAdapter = adapter,
        genericPermission = permission,
    )

    @Test fun defaultCoordinatorIncludesTheSuppliedGenericAdapter() {
        val service = FilmDiscoveryService(genericAdapter = GenericHtmlDiscoveryAdapter())
        assertEquals(
            GenericHtmlDiscoveryAdapter.ID,
            service.supportFor(customSite()).adapterId,
        )
    }

    @Test fun explicitCoordinatorWithoutTheGenericAdapterFailsFast() {
        assertThrows(IllegalArgumentException::class.java) {
            FilmDiscoveryService(
                coordinator = WebDiscoveryCoordinator(adapters = SiteDiscoveryAdapters.all),
                genericAdapter = GenericHtmlDiscoveryAdapter(),
            )
        }
    }

    @Test fun secondRunWithUnsafeSourceUrlDoesNotReuseStaleDetails() = runBlocking {
        var fetches = 0
        val adapter = GenericHtmlDiscoveryAdapter(fetch = { fetches++; fixture("generic_jsonld_movie.html") })
        val service = serviceWith(adapter, permission = { true })
        val first = service.discover(listOf(customSite()), genericMovie()).single()
        assertEquals(WebDiscoveryStatus.FOUND, first.status)
        assertTrue(first.mediaCandidates.isNotEmpty())

        val unsafe = customSite().copy(baseUrl = "javascript:alert(1)")
        val second = service.discover(listOf(unsafe), genericMovie()).single()
        assertEquals(WebDiscoveryStatus.ERROR, second.status)
        assertNull(second.analysisStatus)
        assertNull(second.pageUrl)
        assertTrue(second.mediaCandidates.isEmpty())
        assertTrue(second.iframeCandidates.isEmpty())
        assertEquals(1, fetches)
    }

    @Test fun secondRunAfterPermissionRevokedHasNoStaleDetails() = runBlocking {
        var fetches = 0
        val adapter = GenericHtmlDiscoveryAdapter(fetch = { fetches++; fixture("generic_jsonld_movie.html") })
        val coordinator = WebDiscoveryCoordinator(
            adapters = listOf(adapter),
            hostResolver = { listOf("93.184.216.34") },
        )
        val permitted = FilmDiscoveryService(coordinator = coordinator, genericAdapter = adapter, genericPermission = { true })
        assertEquals(WebDiscoveryStatus.FOUND, permitted.discover(listOf(customSite()), genericMovie()).single().status)

        val revoked = FilmDiscoveryService(coordinator = coordinator, genericAdapter = adapter, genericPermission = { false })
        val second = revoked.discover(listOf(customSite()), genericMovie()).single()
        assertEquals(WebDiscoveryStatus.PERMISSION_DENIED, second.status)
        assertNull(second.analysisStatus)
        assertNull(second.pageUrl)
        assertTrue(second.mediaCandidates.isEmpty())
        assertEquals(1, fetches)
    }

    @Test fun secondRunTimeoutDoesNotReuseStaleDetails() = runBlocking {
        var calls = 0
        val adapter = GenericHtmlDiscoveryAdapter(fetch = {
            calls++
            if (calls == 1) fixture("generic_jsonld_movie.html")
            else {
                kotlinx.coroutines.delay(2_000)
                fixture("generic_jsonld_movie.html")
            }
        })
        val service = serviceWith(adapter, permission = { true }, deadlineMillis = 300)
        val first = service.discover(listOf(customSite()), genericMovie()).single()
        assertEquals(WebDiscoveryStatus.FOUND, first.status)
        assertTrue(first.mediaCandidates.isNotEmpty())

        val second = service.discover(listOf(customSite()), genericMovie()).single()
        assertEquals(WebDiscoveryStatus.TIMEOUT, second.status)
        assertNull(second.analysisStatus)
        assertNull(second.pageUrl)
        assertTrue(second.mediaCandidates.isEmpty())
        assertTrue(second.iframeCandidates.isEmpty())
    }

    @Test fun sequentialSuccessfulRunsKeepTheirOwnResults() = runBlocking {
        var fixtureName = "generic_jsonld_movie.html"
        val adapter = GenericHtmlDiscoveryAdapter(fetch = { fixture(fixtureName) })
        val service = serviceWith(adapter, permission = { true })

        val first = service.discover(listOf(customSite()), genericMovie()).single()
        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, first.analysisStatus)
        assertEquals(listOf("https://cdn.film.example/media/aile-plani/master.m3u8"), first.mediaCandidates)
        assertTrue(first.iframeCandidates.isEmpty())

        fixtureName = "generic_iframe_only.html"
        val second = service.discover(listOf(customSite()), genericMovie()).single()
        assertEquals(GenericHtmlStatus.MEDIA_CANDIDATE_FOUND, second.analysisStatus)
        assertTrue(second.mediaCandidates.isEmpty())
        assertEquals(listOf("https://film.example/player/1?ref=film"), second.iframeCandidates)
    }

    @Test fun ambiguousParseErrorAndUnsupportedStatusesArePreservedWithoutPersistence() = runBlocking {
        val cases = listOf(
            "generic_ambiguous.html" to GenericHtmlStatus.AMBIGUOUS,
            "generic_broken_jsonld.html" to GenericHtmlStatus.UNSUPPORTED,
            "generic_missing_metadata.html" to GenericHtmlStatus.UNSUPPORTED,
        )
        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("film_discovery_status_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = FilmSourceStore(prefs)

        for ((fixtureName, expected) in cases) {
            val adapter = GenericHtmlDiscoveryAdapter(fetch = { fixture(fixtureName) })
            val service = serviceWith(adapter, permission = { true })
            val outcome = service.discover(listOf(customSite()), genericMovie()).single()
            assertEquals(expected, outcome.analysisStatus)
            assertTrue(outcome.status != WebDiscoveryStatus.FOUND)
            assertNull(outcome.pageUrl)
            service.persistFounds(listOf(outcome), genericMovie(), store)
            assertTrue(store.forMovie(1).isEmpty())
        }
    }
}
