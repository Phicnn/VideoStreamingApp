package com.beswatch.app.data.archive

import com.beswatch.app.database.HistoryDao
import com.beswatch.app.database.WatchHistoryEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import android.content.Context
import android.content.SharedPreferences
import com.beswatch.app.data.catalog.ContentId
import com.beswatch.app.data.catalog.ContentIdentity
import com.beswatch.app.data.catalog.ContentKind

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchiveProgressStoreTest {
    @Test fun contentIdBridgeReadsExactLegacyRowWithoutRewritingRowsOrHiddenState() = runBlocking {
        val prefs=RuntimeEnvironment.getApplication().getSharedPreferences("identity-read",Context.MODE_PRIVATE)
        prefs.edit().clear().putStringSet("hidden",setOf("film")).commit()
        val dao=MemoryHistory()
        val expected=row("archive:film",42_000).copy(title="Saved title",posterUrl="poster",isFavorite=true,seasonIndex=2,episodeIndex=3)
        dao.rows[expected.id]=expected
        dao.rows["film"]=row("film",900)
        val before=dao.rows.toMap(); val hidden=prefs.all.toMap()
        val store=ArchiveProgressStore(prefs) { dao }
        val identity=ContentId.archiveFeatureFilm("film")!!
        assertEquals("archive:film",identity.legacyArchiveAlias)
        assertEquals(42_000L,store.load(identity)); assertTrue(store.isFavorite(identity))
        assertEquals(listOf("archive:film","archive:film"),dao.readIds)
        assertEquals(before,dao.rows); assertEquals(hidden,prefs.all); assertEquals(0,dao.inserts)
        assertTrue(store.continuing().isEmpty())
    }
    @Test fun malformedAliasesAndExternalKeysCannotReadOtherLegacyRows() = runBlocking {
        val dao=MemoryHistory(); dao.rows["archive:film"]=row("archive:film",12_000).copy(isFavorite=true)
        val store=ArchiveProgressStore { dao }
        val keys=listOf(ContentIdentity.shared("tmdb","film",ContentKind.MOVIE).id,
            ContentIdentity.shared("archive.feature_films","film",ContentKind.MOVIE).id) +
            listOf("archive:archive:film","archive:../film","archive:film?key=other","other:film").map { ContentId.fromLegacyArchiveAlias(it) }
        for (key in keys) { assertEquals(0L,store.load(key)); assertFalse(store.isFavorite(key)) }
        assertTrue(dao.readIds.isEmpty()); assertEquals(0,dao.inserts)
        assertEquals(12_000L,store.load(ContentId.fromLegacyArchiveAlias("archive:film")))
        assertTrue(store.isFavorite(ContentId.fromLegacyArchiveAlias("archive:film")))
    }
    @Test fun hiddenIdsSurviveStoreRestartPreserveRowsAndFilterBeforeLimit() = runBlocking {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("hidden-restart", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val dao = MemoryHistory()
        val store = ArchiveProgressStore(prefs) { dao }
        for (index in 1..14) store.save("film$index", 123, "%02d".format(index)).join()
        store.setFavorite("film1", true).await().getOrThrow()
        val before = dao.rows.getValue("archive:film1")
        for (index in 1..4) store.hide("film$index").await().getOrThrow()
        val restarted = ArchiveProgressStore(prefs) { dao }
        assertEquals((5..14).map { "film$it" }, restarted.continuing().map { it.identifier })
        assertEquals(before, dao.rows["archive:film1"])
        assertEquals(123L, restarted.load("film1"))
        assertTrue(restarted.isFavorite("film1"))
        restarted.save("film1", 456).join()
        assertTrue(restarted.continuing().any { it.identifier == "film1" })
        assertTrue(restarted.isFavorite("film1"))
        // The re-watch save also clears the persisted hidden marker and keeps the new position, so a
        // fresh store (not just the cached instance) still lists the item at the watched position.
        assertFalse(prefs.getStringSet("hidden", emptySet())!!.contains("film1"))
        assertEquals(setOf("film2", "film3", "film4"), prefs.getStringSet("hidden", emptySet()))
        val afterUnhide = ArchiveProgressStore(prefs) { dao }
        assertTrue(afterUnhide.continuing().any { it.identifier == "film1" })
        assertEquals(456L, afterUnhide.load("film1"))
        assertTrue(afterUnhide.isFavorite("film1"))
    }

    @Test fun saveQueuedBeforeHideCannotResurrectAndCancelledObserverDoesNotCancelHide() = runBlocking {
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val dao = object : MemoryHistory() {
            override suspend fun insertOrUpdate(history: WatchHistoryEntity) {
                entered.complete(Unit); release.await(); super.insertOrUpdate(history)
            }
        }
        val store = ArchiveProgressStore { dao }
        val save = store.save("film", 123)
        entered.await()
        val hide = store.hide("film")
        val observer = launch { hide.await() }
        observer.cancelAndJoin()
        release.complete(Unit)
        save.join(); hide.await().getOrThrow()
        assertTrue(store.continuing().isEmpty())
        assertEquals(123L, store.load("film"))
    }

    @Test fun failedHideCommitRetainsVisibilityAndFailedUnhideRemainsHidden() = runBlocking {
        val real = RuntimeEnvironment.getApplication().getSharedPreferences("failed-hide", Context.MODE_PRIVATE)
        real.edit().clear().commit()
        var fail = false
        val prefs = object : SharedPreferences by real {
            override fun edit(): SharedPreferences.Editor {
                val editor = real.edit()
                return object : SharedPreferences.Editor by editor {
                    override fun putStringSet(key: String?, values: Set<String>?): SharedPreferences.Editor {
                        editor.putStringSet(key, values)
                        return this
                    }
                    override fun commit(): Boolean = if (fail) false else editor.commit()
                }
            }
        }
        val dao = MemoryHistory()
        val store = ArchiveProgressStore(prefs) { dao }
        store.save("film", 123).join()
        fail = true
        assertTrue(store.hide("film").await().isFailure)
        assertEquals(1, store.continuing().size)
        fail = false
        store.hide("film").await().getOrThrow()
        fail = true
        store.save("film", 456).join()
        assertTrue(store.continuing().isEmpty())
        assertEquals(456L, store.load("film"))
        assertTrue(store.hide("bad:id").await().isFailure)
    }
    @Test fun explicitFavoriteWritesPreserveProgressAndProgressSavesPreserveFavorites() = runBlocking {
        val dao = MemoryHistory()
        val store = ArchiveProgressStore { dao }
        store.setFavorite("film", true, "Saved film").await().getOrThrow()
        assertEquals(0L, store.load("film"))
        assertTrue(store.isFavorite("film"))
        store.save("film", 42_000, "Resolved film").join()
        val previous = dao.rows.getValue("archive:film").copy(posterUrl = "poster", seasonIndex = 2, episodeIndex = 3)
        dao.rows[previous.id] = previous
        store.setFavorite("film", true).await().getOrThrow()
        assertTrue(store.isFavorite("film"))
        store.setFavorite("film", false).await().getOrThrow()
        store.setFavorite("film", false).await().getOrThrow()
        assertEquals(previous.copy(isFavorite = false), dao.rows[previous.id])
        assertEquals(42_000L, store.load("film"))
        store.setFavorite("missing", false).await().getOrThrow()
        assertFalse(dao.rows.containsKey("archive:missing"))
    }

    @Test fun favoritesAreNotTruncatedAndMalformedOrLegacyRowsAreIsolated() = runBlocking {
        val dao = MemoryHistory()
        val store = ArchiveProgressStore { dao }
        for (index in 1..25) store.setFavorite("film$index", true, "Film %02d".format(index)).await().getOrThrow()
        dao.rows["legacy"] = row("legacy", 99).copy(isFavorite = true)
        dao.rows["archive:bad:id"] = row("archive:bad:id", 99).copy(isFavorite = true)
        dao.rows["archive:fallback"] = row("archive:fallback", 0).copy(title = " ", isFavorite = true)
        val favorites = store.favorites()
        assertEquals(26, favorites.size)
        assertEquals((1..25).map { "film$it" }, favorites.filter { it.identifier.startsWith("film") }.map { it.identifier })
        assertEquals("fallback", favorites.single { it.identifier == "fallback" }.title)
        assertFalse(favorites.any { it.identifier == "legacy" || it.identifier == "bad:id" })
    }

    @Test fun favoriteErrorsAreSurfacedAndInvalidIdentifiersCannotWrite() = runBlocking {
        val store = ArchiveProgressStore { error("Storage unavailable") }
        assertTrue(runCatching { store.isFavorite("film") }.isFailure)
        assertTrue(runCatching { store.favorites() }.isFailure)
        assertTrue(store.setFavorite("film", true).await().isFailure)
        val dao = MemoryHistory()
        val validStore = ArchiveProgressStore { dao }
        assertTrue(validStore.setFavorite("bad:id", true).await().isFailure)
        assertTrue(runCatching { validStore.isFavorite("bad:id") }.isFailure)
        assertTrue(dao.rows.isEmpty())
    }

    @Test fun cancellingUiObserverDoesNotCancelFavoriteWriteOrLoseQueuedProgress() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val dao = object : MemoryHistory() {
            override suspend fun insertOrUpdate(history: WatchHistoryEntity) {
                if (history.isFavorite && history.currentPosition == 0L) { entered.complete(Unit); release.await() }
                super.insertOrUpdate(history)
            }
        }
        val store = ArchiveProgressStore { dao }
        val write = store.setFavorite("film", true)
        val observer = launch { write.await().getOrThrow() }
        entered.await()
        observer.cancelAndJoin()
        assertFalse(write.isCancelled)
        val progress = store.save("film", 123)
        release.complete(Unit)
        write.await().getOrThrow()
        progress.join()
        assertTrue(store.isFavorite("film"))
        assertEquals(123L, store.load("film"))
    }

    @Test fun continuingListIsBoundedOrderedAndCompletedEntriesDisappear() = runBlocking {
        val dao = MemoryHistory()
        val store = ArchiveProgressStore { dao }
        for (index in 12 downTo 1) store.save("film$index", 123, "Film %02d".format(index)).join()
        store.save("completed", 0, "A completed film").join()
        dao.rows["legacy"] = row("legacy", 123)
        assertEquals(10, store.continuing().size)
        assertEquals((1..10).map { "film$it" }, store.continuing().map { it.identifier })
        store.save("film1", 0).join()
        assertEquals("film2", store.continuing().first().identifier)
    }

    @Test fun continuingFiltersMalformedRowsAndUsesIdentifierForBlankTitle() = runBlocking {
        val dao = object : MemoryHistory() {
            override suspend fun getArchiveProgress(limit: Int) = listOf(
                row("legacy", 123), row("archive:bad:id", 123), row("archive:zero", 0),
                row("archive:negative", -1), row("archive:valid", 123).copy(title = " "))
        }
        assertEquals(listOf(ArchiveEntry("valid", "valid", null)), ArchiveProgressStore { dao }.continuing())
    }

    @Test fun resolvedTitleUpgradesFallbackWithoutChangingOtherMetadata() = runBlocking {
        val dao = MemoryHistory()
        val previous = row("archive:film", 123).copy(title = "film", posterUrl = "poster", isFavorite = true)
        dao.rows[previous.id] = previous
        val store = ArchiveProgressStore { dao }
        store.save("film", 456, "Resolved title").join()
        assertEquals(previous.copy(title = "Resolved title", currentPosition = 456), dao.rows[previous.id])
        store.save("film", 789, " ").join()
        assertEquals("Resolved title", store.continuing().single().title)
    }

    @Test fun reopenRestoresSeparateIdentifiersWithoutChangingLegacyHistory() = runBlocking {
        val dao = MemoryHistory()
        val legacy = row("film", 900)
        dao.rows[legacy.id] = legacy
        val store = ArchiveProgressStore { dao }
        store.save("film", 12_000).join()
        store.save("other", 34_000).join()
        val reopened = ArchiveProgressStore { dao }
        assertEquals(12_000L, reopened.load("film"))
        assertEquals(34_000L, reopened.load("other"))
        assertEquals(legacy, dao.rows["film"])
        assertFalse(dao.rows.getValue("archive:film").isFavorite)
    }

    @Test fun queuedFinalSaveCompletesBeforeReopenReadAndLaterWrites() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val dao = object : MemoryHistory() {
            override suspend fun insertOrUpdate(history: WatchHistoryEntity) {
                if (history.currentPosition == 123L) {
                    entered.complete(Unit)
                    release.await()
                }
                super.insertOrUpdate(history)
            }
        }
        val store = ArchiveProgressStore { dao }
        val first = store.save("film", 123)
        entered.await()
        val final = store.save("film", 456)
        release.complete(Unit)
        assertEquals(456L, store.load("film"))
        first.join()
        final.join()
    }

    @Test fun endedZeroPersistsAndMetadataIsPreserved() = runBlocking {
        val dao = MemoryHistory()
        val previous = row("archive:film", 123).copy(title = "Title", posterUrl = "poster", isFavorite = true)
        dao.rows[previous.id] = previous
        val store = ArchiveProgressStore { dao }
        store.save("film", 0).join()
        assertEquals(previous.copy(currentPosition = 0), dao.rows[previous.id])
        assertEquals(0L, ArchiveProgressStore { dao }.load("film"))
    }

    @Test fun missingNegativeInvalidAndOutOfDurationPositionsRestartSafely() = runBlocking {
        val dao = MemoryHistory()
        val store = ArchiveProgressStore { dao }
        assertEquals(0L, store.load("missing"))
        dao.rows["archive:film"] = row("archive:film", -12)
        assertEquals(0L, store.load("film"))
        store.save("film", -3).join()
        assertEquals(0L, dao.rows.getValue("archive:film").currentPosition)
        store.save("archive:film", 12).join()
        assertFalse(dao.rows.containsKey("archive:archive:film"))
        assertEquals(0L, store.load("archive:film"))
        assertEquals(0L, ArchiveProgressStore.validPosition(100, 100))
        assertEquals(0L, ArchiveProgressStore.validPosition(101, 100))
        assertEquals(99L, ArchiveProgressStore.validPosition(99, 100))
        assertEquals(123L, ArchiveProgressStore.validPosition(123, -1))
    }

    @Test fun databaseFailuresAreNonfatalAndDoNotBreakSubsequentOperations() = runBlocking {
        val dao = MemoryHistory()
        var broken = true
        val store = ArchiveProgressStore { if (broken) error("Unavailable") else dao }
        assertEquals(0L, store.load("film"))
        store.save("film", 123).join()
        broken = false
        store.save("film", 456).join()
        assertEquals(456L, store.load("film"))
    }

    private open class MemoryHistory : HistoryDao {
        val rows = mutableMapOf<String, WatchHistoryEntity>()
        val readIds=mutableListOf<String>()
        var inserts=0
        override suspend fun getArchiveFavorites() = rows.values.filter { it.id.startsWith("archive:") && it.isFavorite }
            .sortedWith(compareBy<WatchHistoryEntity> { it.title.lowercase(java.util.Locale.ROOT) }.thenBy { it.id })
        override suspend fun getArchiveProgress(limit: Int) = rows.values.filter { it.id.startsWith("archive:") && it.currentPosition > 0 }
            .sortedWith(compareBy<WatchHistoryEntity> { it.title.lowercase(java.util.Locale.ROOT) }.thenBy { it.id }).take(limit)
        override suspend fun getAllHistory() = rows.values.toList()
        override suspend fun getById(contentId: String): WatchHistoryEntity? { readIds+=contentId; return rows[contentId] }
        override suspend fun insertOrUpdate(history: WatchHistoryEntity) { inserts++; rows[history.id] = history }
        override suspend fun getFavorites() = rows.values.filter { it.isFavorite }
    }

    private fun row(id: String, position: Long) = WatchHistoryEntity(id, id, "", position, 0, 0, false)
}

