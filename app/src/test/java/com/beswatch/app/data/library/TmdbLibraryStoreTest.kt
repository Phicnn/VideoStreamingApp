package com.beswatch.app.data.library

import androidx.room.Room
import com.beswatch.app.data.archive.ArchiveProgressStore
import com.beswatch.app.database.AppDatabase
import com.beswatch.app.database.WatchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class TmdbLibraryStoreTest {
    private lateinit var database: AppDatabase

    @Before fun open() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
    }

    @After fun close() = database.close()

    @Test fun tmdbFavoritesShareTheExistingTableWithoutTouchingArchiveData() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val archive = ArchiveProgressStore { dao }
        val library = TmdbLibraryStore(dao = { dao })

        archive.setFavorite("film1", true, "Archive Film").await().getOrThrow()
        archive.save("film1", 55_000).join()
        library.setFavorite(
            42, "TMDb Film", "https://image.tmdb.org/t/p/w500/poster.jpg", true,
        ).getOrThrow()

        val tmdbRow = dao.getById("tmdb:movie:42")!!
        assertEquals("TMDb Film", tmdbRow.title)
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", tmdbRow.posterUrl)
        assertEquals(0L, tmdbRow.currentPosition)
        assertTrue(tmdbRow.isFavorite)
        assertTrue(library.isFavorite(42))
        assertEquals(1, library.favorites().size)
        assertEquals("TMDb Film", library.favorites().single().title)

        assertTrue(archive.isFavorite("film1"))
        assertEquals(55_000L, archive.load("film1"))
        assertEquals(listOf("archive:film1"), dao.getArchiveFavorites().map { it.id })

        library.setFavorite(42, "TMDb Film", null, false).getOrThrow()
        assertFalse(library.isFavorite(42))
        assertEquals(1, dao.getArchiveFavorites().size)
        assertEquals(55_000L, archive.load("film1"))
        assertNotNull(dao.getById("tmdb:movie:42"))
    }

    @Test fun invalidIdsAndUnsafePostersFailWithoutWritingArchiveRows() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })
        assertTrue(library.setFavorite(0, "Invalid", null, true).isFailure)

        library.setFavorite(7, "Unsafe", "https://evil.test/poster.jpg", true).getOrThrow()
        assertTrue(dao.getById("tmdb:movie:7")!!.posterUrl.isEmpty())
        assertEquals(1, library.favorites().size)
        assertTrue(dao.getArchiveFavorites().isEmpty())

        assertNull(TmdbLibraryStore.movieId("archive:film1"))
        assertNull(TmdbLibraryStore.movieId("tmdb:movie:0"))
        assertNull(TmdbLibraryStore.movieId("tmdb:movie:abc"))
        assertEquals(7, TmdbLibraryStore.movieId("tmdb:movie:7"))
    }

    @Test fun favoriteTogglePreservesExistingTmdbProgressAndSortsDeterministically() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })
        dao.insertOrUpdate(WatchHistoryEntity("tmdb:movie:9", "Zeta", "", 1234, 0, 0, true))
        dao.insertOrUpdate(WatchHistoryEntity("tmdb:movie:3", "Alpha", "", 0, 0, 0, true))
        dao.insertOrUpdate(WatchHistoryEntity("archive:keep", "Archive", "", 50, 0, 0, true))

        library.setFavorite(9, "Zeta", null, false).getOrThrow()
        assertEquals(1234L, dao.getById("tmdb:movie:9")!!.currentPosition)
        assertFalse(library.isFavorite(9))
        assertEquals(listOf("Alpha"), library.favorites().map { it.title })
        assertEquals(50L, dao.getById("archive:keep")!!.currentPosition)
        assertTrue(dao.getById("archive:keep")!!.isFavorite)
    }

    @Test fun favoriteStatusNeverHidesStoredMovieProgressOrContinueCards() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })
        dao.insertOrUpdate(WatchHistoryEntity("tmdb:movie:42", "Favorite Film", "", 456, 0, 0, true))
        dao.insertOrUpdate(WatchHistoryEntity("tmdb:movie:7", "Plain Film", "", 900, 0, 0, false))
        dao.insertOrUpdate(WatchHistoryEntity("tmdb:movie:9", "Unwatched Favorite", "", 0, 0, 0, true))

        assertEquals("a favorite's stored position is still its movie progress", 456L, library.loadMovieProgress(42))
        assertEquals(0L, library.loadMovieProgress(9))
        val continuing = library.continuingMovies(10)
        assertEquals(listOf("Favorite Film", "Plain Film"), continuing.map { it.title })
        assertEquals(listOf(456L, 900L), continuing.map { it.position })

        // Favorite toggling keeps the watched position in both directions.
        library.setFavorite(42, "Favorite Film", null, true).getOrThrow()
        assertEquals(456L, dao.getById("tmdb:movie:42")!!.currentPosition)
        assertEquals(456L, library.loadMovieProgress(42))
        assertEquals(456L, library.continuingMovies(10).single { it.movieId == 42 }.position)
    }

    @Test fun movieProgressIsKeyedByTmdbMovieAndNeverLeaksIntoEpisodes() = runBlocking(Dispatchers.IO) {
        val dao = database.historyDao()
        val library = TmdbLibraryStore(dao = { dao })
        assertEquals(Result.success(Unit), library.saveMovieProgress(157336, 5_075_000, "Interstellar", null))
        assertEquals(5_075_000L, library.loadMovieProgress(157336))
        assertEquals(5_075_000L, dao.getById("tmdb:movie:157336")!!.currentPosition)

        library.saveEpisodeProgress(157336, 2, 5, 1_475_000, "Episode")
        assertEquals(5_075_000L, library.loadMovieProgress(157336))
        assertEquals(1_475_000L, library.loadEpisodeProgress(157336, 2, 5))

        val movieCards = library.continuingMovies(10)
        assertEquals(listOf(157336), movieCards.map { it.movieId })
        assertEquals(5_075_000L, movieCards.single().position)
        assertTrue(library.clearMovieProgress(157336).isSuccess)
        assertEquals(0L, library.loadMovieProgress(157336))
    }

    @Test fun invalidMovieProgressIsRejected() = runBlocking(Dispatchers.IO) {
        val library = TmdbLibraryStore(dao = { database.historyDao() })
        assertTrue(library.saveMovieProgress(0, 1000).isFailure)
        assertTrue(library.saveMovieProgress(1, -1).isFailure)
        assertEquals(0L, library.loadMovieProgress(0))
    }
}

