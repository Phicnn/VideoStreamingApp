package com.yourname.app.ui.catalog

import com.yourname.app.data.catalog.ContentProvider
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.SourceContentIdentity
import com.yourname.app.data.tmdb.TmdbMovie
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class PosterEnricherTest {
    private val poster = "https://image.tmdb.org/t/p/w500/poster.jpg"

    private fun movie(url: String?) = TmdbMovie(1, "Sex Madness", "Sex Madness", "1938", null, null, 0,
        emptyList(), emptyList(), emptyList(), url, null)

    private fun item(id: String, date: String?) = HomeSourceItem(id, "Sex Madness", "https://archive.org/services/img/$id",
        identity = SourceContentIdentity.pending(ContentProvider.M3U), date = date)

    @Test fun aTmdbPosterReplacesTheArchiveCover() = runBlocking {
        val enricher = PosterEnricher(movie = { _, _ -> movie(poster) })
        val out = enricher.enrich(listOf(item("a", "1938-01-01")))
        assertEquals(poster, out.single().poster)
    }

    @Test fun withoutATmdbMatchTheSourceArtworkStays() = runBlocking {
        val enricher = PosterEnricher(movie = { _, _ -> null })
        val out = enricher.enrich(listOf(item("a", "1938-01-01")))
        assertEquals("https://archive.org/services/img/a", out.single().poster)
    }

    @Test fun theSameTitleIsLookedUpOnlyOnce() = runBlocking {
        val calls = AtomicInteger()
        val enricher = PosterEnricher(movie = { _, _ -> calls.incrementAndGet(); movie(poster) })
        enricher.enrich(listOf(item("a", "1938-01-01")))
        enricher.enrich(listOf(item("b", "1938-01-01")))
        assertEquals(1, calls.get())
    }

    @Test fun aRowWithoutADateFallsBackToTheTitleSearch() = runBlocking {
        val enricher = PosterEnricher(
            movie = { _, _ -> throw AssertionError("year lookup must not run") },
            search = { poster },
        )
        assertEquals(poster, enricher.poster("Sex Madness", null))
    }

    @Test fun anUnknownTitleKeepsTheSourceArtwork() = runBlocking {
        val enricher = PosterEnricher(movie = { _, _ -> null }, search = { null })
        assertNull(enricher.poster("Some Obscure Film", null))
    }
}