package com.beswatch.app.data.library

import com.beswatch.app.data.archive.ArchiveEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryListTest {
    @Test fun archiveMoviesAndSeriesUseOneStableTitleOrder() {
        val rows = LibraryList.merge(
            archive = listOf(ArchiveEntry("zulu", "Zulu Film", null)),
            movies = listOf(TmdbFavorite(7, "Alpha Film", "https://image.tmdb.org/t/p/w500/a.jpg")),
            series = listOf(TmdbSeriesFavorite(9, "Beta Dizi", "https://image.tmdb.org/t/p/w500/b.jpg")),
        )
        assertEquals(
            listOf("tmdb:movie:7", "tmdb:tv:9", "zulu"),
            rows.map { it.entry.identifier },
        )
        assertEquals("zulu", rows[2].entry.identifier)
        assertEquals("https://image.tmdb.org/t/p/w500/a.jpg", rows[0].posterUrl)
        assertEquals(mapOf("tmdb:movie:7" to "https://image.tmdb.org/t/p/w500/a.jpg"),
            LibraryList.posters(rows).filterKeys { it.startsWith("tmdb:movie:") })
    }

    @Test fun equalTitlesBreakTiesByCanonicalKeyAndNoProgressRowsAreEmitted() {
        val rows = LibraryList.merge(
            archive = listOf(ArchiveEntry("archive-a", "Same", null)),
            movies = listOf(TmdbFavorite(2, "Same", null)),
            series = listOf(TmdbSeriesFavorite(1, "Same", null)),
        )
        assertEquals(
            listOf("archive-a", "tmdb:movie:2", "tmdb:tv:1"),
            rows.map { it.entry.identifier },
        )
        // Episode-progress keys are not part of this API at all; only favorites are accepted.
        assertEquals(3, rows.size)
    }
}
