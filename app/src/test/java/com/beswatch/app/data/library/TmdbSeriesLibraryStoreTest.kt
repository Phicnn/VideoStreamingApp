package com.beswatch.app.data.library

import android.content.Context
import androidx.room.Room
import com.beswatch.app.data.archive.ArchiveProgressStore
import com.beswatch.app.database.AppDatabase
import com.beswatch.app.database.WatchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TmdbSeriesLibraryStoreTest {
    private lateinit var database: AppDatabase

    @Before fun open() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
    }

    @After fun close() = database.close()

    @Test fun seriesFavoriteIsNotAProgressRowAndFilmAndArchiveRemainSeparate() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val archive = ArchiveProgressStore { dao }
        val library = TmdbLibraryStore(dao = { dao })

        archive.setFavorite("film1", true, "Archive Film").await().getOrThrow()
        archive.save("film1", 55_000).join()
        library.setFavorite(42, "TMDb Film", "https://image.tmdb.org/t/p/w500/film.jpg", true).getOrThrow()
        library.setSeriesFavorite(42, "TMDb Dizi", "https://image.tmdb.org/t/p/w500/series.jpg", true).getOrThrow()

        val film = dao.getById("tmdb:movie:42")!!
        val series = dao.getById("tmdb:tv:42")!!
        assertEquals(0L, series.currentPosition)
        assertEquals(-1, series.seasonIndex)
        assertEquals(-1, series.episodeIndex)
        assertTrue(series.isFavorite)
        assertEquals("tmdb:movie:42", film.id)
        assertEquals("tmdb:tv:42", series.id)
        assertTrue(library.isFavorite(42))
        assertTrue(library.isSeriesFavorite(42))
        assertEquals(listOf("TMDb Film"), library.favorites().map { it.title })
        assertEquals(listOf("TMDb Dizi"), library.seriesFavorites().map { it.title })
        assertEquals(0L, library.loadEpisodeProgress(42, 0, 1))
        assertTrue(library.continuingEpisodes(10).isEmpty())
        assertEquals(55_000L, archive.load("film1"))
        assertTrue(archive.isFavorite("film1"))
    }

    @Test fun episodeProgressIsKeptPerExactSeasonAndEpisodeAndSurvivesFavoriteRemoval() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })
        library.setSeriesFavorite(7, "Dizi", null, true).getOrThrow()

        library.saveEpisodeProgress(7, 0, 1, 10_000).getOrThrow()
        library.saveEpisodeProgress(7, 0, 2, 20_000).getOrThrow()
        library.saveEpisodeProgress(7, 1, 1, 30_000).getOrThrow()

        assertEquals(10_000L, library.loadEpisodeProgress(7, 0, 1))
        assertEquals(20_000L, library.loadEpisodeProgress(7, 0, 2))
        assertEquals(30_000L, library.loadEpisodeProgress(7, 1, 1))
        assertEquals(3, library.continuingEpisodes(10).size)
        val progress = library.continuingEpisodes(10).associateBy { Triple(it.seriesId, it.seasonNumber, it.episodeNumber) }
        assertEquals(10_000L, progress.getValue(Triple(7, 0, 1)).position)
        assertEquals("TMDb S0E1", progress.getValue(Triple(7, 0, 1)).title)

        library.setSeriesFavorite(7, "Dizi", null, false).getOrThrow()
        assertFalse(library.isSeriesFavorite(7))
        assertEquals(3, library.continuingEpisodes(10).size)
        assertEquals(10_000L, library.loadEpisodeProgress(7, 0, 1))
        assertTrue(dao.getById("tmdb:tv:7")!!.currentPosition == 0L)
    }

    @Test fun episodeWritesNeverBecomeFavoritesAndInvalidInputsDoNotTouchRows() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })

        assertTrue(library.setSeriesFavorite(0, "Invalid", null, true).isFailure)
        assertTrue(library.saveEpisodeProgress(0, 0, 1, 1).isFailure)
        assertTrue(library.saveEpisodeProgress(1, -1, 1, 1).isFailure)
        assertTrue(library.saveEpisodeProgress(1, 0, -1, 1).isFailure)
        assertTrue(library.saveEpisodeProgress(1, 0, 1, -1).isFailure)
        assertEquals(0L, library.loadEpisodeProgress(1, 0, 1))
        assertNull(dao.getById("tmdb:tv:1:s00e01"))

        library.saveEpisodeProgress(1, 0, 1, 0).getOrThrow()
        assertFalse(dao.getById("tmdb:tv:1:s00e01")!!.isFavorite)
        assertTrue(library.continuingEpisodes(10).isEmpty())
        assertTrue(library.favorites().isEmpty())
        assertTrue(library.seriesFavorites().isEmpty())
    }

    @Test fun malformedOrFavoriteEpisodeRowsAreNotPresentedAsContinueItems() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })
        dao.insertOrUpdate(WatchHistoryEntity("tmdb:tv:9:s00e01", "Bad favorite", "", 100, 0, 1, true))
        dao.insertOrUpdate(WatchHistoryEntity("tmdb:tv:9:s00e02", "Malformed", "", 100, 2, 2, false))
        dao.insertOrUpdate(WatchHistoryEntity("archive:keep", "Archive", "", 50, 0, 0, true))

        assertTrue(library.continuingEpisodes(10).isEmpty())
        assertEquals(0L, library.loadEpisodeProgress(9, 0, 1))
        assertTrue(dao.getById("archive:keep")!!.isFavorite)
    }

    @Test fun legacyMojibakeTitleStaysInRoomAndResumeIdentityIsUnchanged() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })
        val legacyTitle =
            "Lost Ollie \u00C3\u0192\u00E2\u20AC\u0161\u00C3\u201A\u00C2\u00B7 S1E2"

        library.saveEpisodeProgress(7, 1, 2, 42_000, legacyTitle).getOrThrow()

        assertEquals("tmdb:tv:7:s01e02", dao.getById("tmdb:tv:7:s01e02")!!.id)
        assertEquals(legacyTitle, dao.getById("tmdb:tv:7:s01e02")!!.title)
        assertEquals(42_000L, library.loadEpisodeProgress(7, 1, 2))
        assertEquals(legacyTitle, library.continuingEpisodes(10).single().title)
        assertEquals(1, library.continuingEpisodes(10).single().seasonNumber)
        assertEquals(2, library.continuingEpisodes(10).single().episodeNumber)
    }

    @Test fun hiddenEpisodeStillFeedsTheSeriesDetailFallbackQuery() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("tmdb_continue_hidden_series_detail", Context.MODE_PRIVATE)
            .also { it.edit().clear().commit() }
        val library = TmdbLibraryStore(dao = { dao }, hiddenPreferences = prefs)
        library.saveEpisodeProgress(7, 1, 2, 42_000, "Episode Two").getOrThrow()
        library.hideEpisode(7, 1, 2).getOrThrow()

        // TmdbSeriesDetailsActivity.loadLastEpisode uses the default, non-hidden-aware query.
        val detailFallback = library.continuingEpisodes(100).firstOrNull { it.seriesId == 7 }
        assertEquals(1, detailFallback?.seasonNumber)
        assertEquals(2, detailFallback?.episodeNumber)
        assertEquals(42_000L, detailFallback?.position)
    }

    @Test fun roomVersionStaysOneAndNoMigrationIsNeeded() {
        val cursor = database.openHelper.writableDatabase.query("PRAGMA user_version")
        cursor.use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
    }
}
