package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SiteDiscoveryAdaptersTest {
    private val request = DiscoveryRequest.movie(
        tmdbId = 157336,
        title = "Yıldızlararası",
        originalTitle = "Interstellar",
        year = "2014",
    )

    private fun source(url: String) = WebDiscoverySource(
        key = "site-test",
        label = "Test",
        url = url,
        support = WebSourceSupport(
            adapterId = "test",
            reachability = WebReachability.REACHABLE,
            autoSearch = WebAutoSearch.SUPPORTED,
            permission = WebPermission.GRANTED,
        ),
    )

    @Test fun fullhdAdapterUsesTheSearchResultSlugRatherThanGuessingOne() = runBlocking {
        val json = """[{"baslik":"Yıldızlararası","altbaslik":"Interstellar","dizilink":"yildizlararasi-2","yil":"2014","prefix":"film"}]"""
        val hit = FullHdDiscoveryAdapter { _, _ -> json }.search(
            source("https://www.fullhdfilmizlesene.now"),
            request,
        )
        assertEquals("https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/", hit?.finalUrl)
        assertEquals("2014", hit?.year)
    }

    @Test fun fullhdAdapterRejectsAWrongSearchHit() = runBlocking {
        val json = """[{"baslik":"Tenet","altbaslik":"Tenet","dizilink":"tenet-fh","yil":"2020","prefix":"film"}]"""
        assertNull(
            FullHdDiscoveryAdapter { _, _ -> json }.search(
                source("https://www.fullhdfilmizlesene.now"),
                request,
            ),
        )
    }

    @Test fun filmdozuAdapterParsesThePublicSearchCard() = runBlocking {
        val html = """
            <html><body><article>
              <a href="/film/yildizlararasi" itemprop="url">
                <h3 class="card-title" itemprop="name">Yıldızlararası</h3>
                <div class="card-info"><span>2014</span><span>8.7</span></div>
              </a>
            </article></body></html>
        """.trimIndent()
        val hit = FilmDozuDiscoveryAdapter { _, _ -> html }.search(source("https://filmdozu.com"), request)
        assertEquals("https://filmdozu.com/film/yildizlararasi", hit?.finalUrl)
        assertTrue(hit?.title?.contains("Yıldızlararası") == true)
    }

    @Test fun filmdozuAdapterRejectsAWrongYearCard() = runBlocking {
        val html = """
            <html><body><article><a href="/film/yildizlararasi">
              <h3>Yıldızlararası</h3><div class="card-info"><span>2015</span></div>
            </a></article></body></html>
        """.trimIndent()
        assertNull(FilmDozuDiscoveryAdapter { _, _ -> html }.search(source("https://filmdozu.com"), request))
    }
}
