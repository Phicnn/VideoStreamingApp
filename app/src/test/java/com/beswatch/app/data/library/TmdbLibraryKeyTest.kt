package com.beswatch.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmdbLibraryKeyTest {
    @Test fun movieAndSeriesWithTheSameNumericIdNeverCollide() {
        val movie = TmdbLibraryKey.movie(42)
        val series = TmdbLibraryKey.series(42)
        assertEquals("tmdb:movie:42", movie)
        assertEquals("tmdb:tv:42", series)
        assertEquals(TmdbLibraryKey.Parsed.Movie(42), TmdbLibraryKey.parse(movie))
        assertEquals(TmdbLibraryKey.Parsed.Series(42), TmdbLibraryKey.parse(series))
        assertEquals(42, TmdbLibraryKey.movieId(movie))
        assertEquals(42, TmdbLibraryKey.seriesId(series))
        assertNull(TmdbLibraryKey.movieId(series))
        assertNull(TmdbLibraryKey.seriesId(movie))
    }

    @Test fun episodeUsesRealTvdbSeasonAndEpisodeNumbersIncludingSpecials() {
        val episode = TmdbLibraryKey.episode(1399, 0, 1)
        assertEquals("tmdb:tv:1399:s00e01", episode)
        assertEquals(
            TmdbLibraryKey.Parsed.Episode(1399, 0, 1),
            TmdbLibraryKey.parse(episode),
        )
        assertEquals(Triple(1399, 0, 1), TmdbLibraryKey.episodeParts(episode))
        assertNull(TmdbLibraryKey.seriesId(episode))
        assertNull(TmdbLibraryKey.movieId(episode))
    }

    @Test fun largeSeasonAndEpisodeNumbersAreNotTruncated() {
        val episode = TmdbLibraryKey.episode(7, 100, 101)
        assertEquals("tmdb:tv:7:s100e101", episode)
        assertEquals(
            TmdbLibraryKey.Parsed.Episode(7, 100, 101),
            TmdbLibraryKey.parse(episode),
        )
        assertEquals(
            TmdbLibraryKey.Parsed.Episode(7, 999, 1000),
            TmdbLibraryKey.parse(TmdbLibraryKey.episode(7, 999, 1000)),
        )
        assertEquals(
            TmdbLibraryKey.Parsed.Episode(7, Int.MAX_VALUE, Int.MAX_VALUE),
            TmdbLibraryKey.parse(TmdbLibraryKey.episode(7, Int.MAX_VALUE, Int.MAX_VALUE)),
        )
    }

    @Test fun invalidNegativeOverflowAndNonCanonicalKeysAreRejected() {
        for (bad in listOf(
            "",
            "tmdb:movie:0",
            "tmdb:movie:-1",
            "tmdb:movie:abc",
            "tmdb:movie:9999999999",
            "tmdb:tv:0",
            "tmdb:tv:-1",
            "tmdb:tv:42:s1e2",
            "tmdb:tv:42:s01e2",
            "tmdb:tv:42:s001e002",
            "tmdb:tv:42:s01e02/extra",
        )) {
            assertNull(bad, TmdbLibraryKey.parse(bad))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun movieGenerationRejectsInvalidId() {
        TmdbLibraryKey.movie(0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun seriesGenerationRejectsInvalidId() {
        TmdbLibraryKey.series(-1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun episodeGenerationRejectsInvalidSeason() {
        TmdbLibraryKey.episode(1, -1, 1)
    }
}
