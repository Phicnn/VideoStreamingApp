package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebPlaybackCapability
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.playback.PlaybackSubject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiziyouDiscoveryAdapterTest {
    private val source = WebDiscoverySource(
        key = "site-diziyou",
        label = "Diziyou",
        url = "https://www.diziyou.one",
        support = WebSourceSupport(
            adapterId = "diziyou-html-search",
            reachability = WebReachability.REACHABLE,
            autoSearch = WebAutoSearch.SUPPORTED,
            permission = WebPermission.GRANTED,
            playback = WebPlaybackCapability.UNVERIFIED,
        ),
    )

    private val html = """
        <a href="https://www.diziyou.one/lost-ollie/">Lost Ollie</a>
        <a href="https://www.diziyou.one/lost-ollie-1-sezon-1-bolum/">Lost Ollie 1. Sezon 1. Bölüm</a>
        <a href="https://www.diziyou.one/lost-ollie-1-sezon-2-bolum/">Lost Ollie 1. Sezon 2. Bölüm</a>
    """.trimIndent()

    private fun adapter() = DiziyouDiscoveryAdapter { _, _ -> html }

    @Test fun exactSeasonAndEpisodePageIsSelected() = runBlocking {
        val request = DiscoveryRequest.episode(
            subject = PlaybackSubject.SeriesEpisode(156935, 1, 2),
            seriesTitle = "Lost Ollie",
            seriesOriginalTitle = "Lost Ollie",
            firstAirYear = "2022",
            episodeTitle = "2. Bölüm",
            airDate = null,
        )
        val hit = adapter().search(source, request)
        assertEquals("https://www.diziyou.one/lost-ollie-1-sezon-2-bolum/", hit?.finalUrl)
        assertEquals(1, hit?.seasonNumber)
        assertEquals(2, hit?.episodeNumber)
        assertEquals(DiscoveryMediaType.SERIES_EPISODE, hit?.mediaType)
    }

    @Test fun missingEpisodeIsNotReplacedBySeriesPage() = runBlocking {
        val request = DiscoveryRequest.episode(
            subject = PlaybackSubject.SeriesEpisode(156935, 1, 9),
            seriesTitle = "Lost Ollie",
            seriesOriginalTitle = null,
            firstAirYear = "2022",
            episodeTitle = "9. Bölüm",
            airDate = null,
        )
        assertNull(adapter().search(source, request))
    }
}
