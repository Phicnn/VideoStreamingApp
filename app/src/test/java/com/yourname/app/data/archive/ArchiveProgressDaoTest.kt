package com.yourname.app.data.archive

import androidx.room.Room
import com.yourname.app.database.AppDatabase
import com.yourname.app.database.WatchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchiveProgressDaoTest {
    @Test fun archiveFavoriteQueryHasNoLimitAndRemovalKeepsActualRoomProgress() = runBlocking(Dispatchers.IO) {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        try {
            val dao = database.historyDao()
            val store = ArchiveProgressStore { dao }
            for (index in 1..25) store.setFavorite("film$index", true, "Film %02d".format(index)).await().getOrThrow()
            dao.insertOrUpdate(WatchHistoryEntity("legacy", "A", "", 123, 0, 0, true))
            dao.insertOrUpdate(WatchHistoryEntity("ARCHIVE:wrong", "A", "", 123, 0, 0, true))
            assertEquals(25, dao.getArchiveFavorites().size)
            assertEquals((1..25).map { "archive:film$it" }, dao.getArchiveFavorites().map { it.id })
            store.save("film1", 55_000).join()
            store.setFavorite("film1", false).await().getOrThrow()
            assertEquals(24, dao.getArchiveFavorites().size)
            assertEquals(55_000L, dao.getById("archive:film1")!!.currentPosition)
            assertFalse(dao.getById("archive:film1")!!.isFavorite)
            assertTrue(dao.getById("legacy")!!.isFavorite)
        } finally { database.close() }
    }

    @Test fun queryIsArchiveOnlyPositiveBoundedAndDeterministic() = runBlocking(Dispatchers.IO) {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        try {
            val dao = database.historyDao()
            fun row(id: String, position: Long = 123, title: String = "Same") =
                WatchHistoryEntity(id, title, "", position, 0, 0, false)
            for (index in 15 downTo 0) dao.insertOrUpdate(row("archive:film%02d".format(index)))
            for (entry in listOf(row("legacy", title = "A"), row("ARCHIVE:wrong", title = "A"),
                row("archive:zero", 0, "A"), row("archive:negative", -1, "A"))) dao.insertOrUpdate(entry)
            val first = dao.getArchiveProgress(10)
            assertEquals((0..9).map { "archive:film%02d".format(it) }, first.map { it.id })
            assertEquals(first, dao.getArchiveProgress(10))
            dao.insertOrUpdate(row("archive:alphabetical", title = "alpha"))
            assertEquals("archive:alphabetical", dao.getArchiveProgress(10).first().id)
        } finally {
            database.close()
        }
    }
}
