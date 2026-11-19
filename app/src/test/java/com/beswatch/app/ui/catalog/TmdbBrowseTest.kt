package com.beswatch.app.ui.catalog

import com.beswatch.app.data.catalog.ContentKind
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TmdbBrowseTest {
    @Test fun mixedActionUsesEndpointSpecificIdsAndKeepsDistinctMediaTypes() = runBlocking {
        val query = TmdbBrowseQuery(null, 28)
        val first = TmdbBrowseResult().loadNext(query, { page, genre ->
            assertEquals(1, page)
            assertEquals(28, genre)
            moviePage(page, 2, 1, 2)
        }, { page, genre ->
            assertEquals(1, page)
            assertEquals(10759, genre)
            tvPage(page, 1, 1, 3)
        })
        assertEquals(listOf("MOVIE:1", "SERIES:1", "MOVIE:2", "SERIES:3"), first.items.map { it.key })
        assertTrue(first.hasMore)
        val last = first.loadNext(query, { page, genre ->
            assertEquals(2, page)
            assertEquals(28, genre)
            moviePage(page, 2, 2, 4)
        }, { _, _ -> error("The TV endpoint is exhausted") })
        assertEquals(first.items.map { it.key } + "MOVIE:4", last.items.map { it.key })
        assertFalse(last.hasMore)
    }

    @Test fun movieOnlyThrillerNeverRequestsAnUnfilteredTvPage() = runBlocking {
        val last = TmdbBrowseResult().loadNext(TmdbBrowseQuery(null, 53), { page, genre ->
            assertEquals(53, genre)
            moviePage(page, 1, 41)
        }, { _, _ -> error("Thriller has no direct TV mapping") })
        assertEquals(ContentKind.MOVIE, last.items.single().kind)
        assertFalse(last.hasMore)
        assertTrue(TmdbBrowseGenres.choices(ContentKind.SERIES).none { it.id == 53 })
        assertEquals("Aksiyon ve Macera", TmdbBrowseGenres.choices(ContentKind.SERIES).first().label)
    }

    @Test fun failedMixedPageCanBeRetriedWithBothOriginalCursors() = runBlocking {
        val query = TmdbBrowseQuery(null, 9648)
        val initial = TmdbBrowseResult()
        try {
            initial.loadNext(query, { page, _ -> moviePage(page, 2, 1) },
                { _, _ -> throw TmdbCatalogException.Network })
            fail("A missing endpoint must surface the failure")
        } catch (_: TmdbCatalogException.Network) {
            assertFalse(initial.loaded)
        }
        val result = initial.loadNext(query, { page, genre ->
            assertEquals(1, page)
            assertEquals(9648, genre)
            moviePage(page, 2, 1)
        }, { page, genre ->
            assertEquals(1, page)
            assertEquals(9648, genre)
            tvPage(page, 2, 2)
        })
        assertEquals(2, result.items.size)
    }

    @Test fun singleTypeUsesOnlyItsServerAndUnfilteredRequestOmitsGenre() = runBlocking {
        val result = TmdbBrowseResult().loadNext(TmdbBrowseQuery(ContentKind.SERIES, null),
            { _, _ -> error("The user selected series") }, { page, genre ->
                assertNull(genre)
                tvPage(page, 1, *(1..20).toList().toIntArray())
            })
        assertEquals(20, result.items.size)
        assertTrue(result.items.all { it.kind == ContentKind.SERIES })
    }

    private fun moviePage(page: Int, total: Int, vararg ids: Int) = TmdbCatalogPage(page, total, ids.size,
        ids.map { TmdbCatalogMovie(it, "Film $it", "", null, null, null, null, null, 0, emptyList()) })

    private fun tvPage(page: Int, total: Int, vararg ids: Int) = TmdbSeriesPage(page, total, ids.size,
        ids.map { TmdbCatalogSeries(it, "Dizi $it", "", null, null, null, null, null, 0, emptyList()) })
}
