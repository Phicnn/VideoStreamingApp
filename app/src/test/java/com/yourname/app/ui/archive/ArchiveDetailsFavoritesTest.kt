package com.yourname.app.ui.archive

import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveDetails
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.ArchiveProgressStore
import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.data.archive.ArchiveAvailability
import com.yourname.app.data.archive.ArchiveDetailsSnapshot
import com.yourname.app.database.HistoryDao
import com.yourname.app.database.WatchHistoryEntity
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveDetailsFavoritesTest {
    @Test fun actualDetailsReadsTypedLegacyProgressAndFavoriteWithoutRewritesAndWritesKeepLegacyKey() {
        val app=RuntimeEnvironment.getApplication()
        val prefs=app.getSharedPreferences("details-identity-hidden",Context.MODE_PRIVATE)
        prefs.edit().clear().putStringSet("hidden",setOf("identity-film")).commit()
        val dao=IdentityDetailsHistory()
        val expected=WatchHistoryEntity("archive:identity-film","Existing title","poster",42_000,2,3,true)
        dao.rows[expected.id]=expected
        IdentityDetailsFixture.store=ArchiveProgressStore(prefs) { dao }
        val hidden=prefs.all.toMap()
        val controller=Robolectric.buildActivity(IdentityDetailsFixture::class.java,
            ArchiveDetailsActivity.intent(app,"identity-film")).setup().visible()
        val a=controller.get()
        awaitIdentity { a.findViewById<Button>(R.id.archiveFavorite).isEnabled && a.findViewById<View>(R.id.archivePlay).visibility==View.VISIBLE }
        assertEquals(a.getString(R.string.archive_resume),a.findViewById<Button>(R.id.archivePlay).text.toString())
        assertEquals(a.getString(R.string.archive_favorite_remove),a.findViewById<Button>(R.id.archiveFavorite).text.toString())
        assertEquals(expected,dao.rows[expected.id]); assertEquals(0,dao.inserts)
        assertEquals(hidden,prefs.all)
        assertEquals(listOf("archive:identity-film","archive:identity-film"),dao.readIds.toList())
        a.findViewById<Button>(R.id.archiveFavorite).performClick()
        awaitIdentity { dao.rows[expected.id]?.isFavorite==false && a.findViewById<Button>(R.id.archiveFavorite).isEnabled }
        assertEquals(expected.copy(isFavorite=false,title="Current title"),dao.rows[expected.id])
        assertEquals(setOf("archive:identity-film"),dao.rows.keys)
        assertEquals(hidden,prefs.all)
        controller.pause().stop().destroy()
    }
    private fun awaitIdentity(condition:()->Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if(condition()) return
            Thread.sleep(5)
        }
        fail("Timed out awaiting real legacy read/write through Details")
    }
    @Before fun reset() {
        FavoriteDetailsFixture.saved = false
        FavoriteDetailsFixture.readFailure = false
        FavoriteDetailsFixture.writeFailure = false
        FavoriteDetailsFixture.reads = 0
        FavoriteDetailsFixture.writes.clear()
        FavoriteDetailsFixture.pendingRead = null
        FavoriteDetailsFixture.pendingWrite = null
        FavoriteDetailsFixture.metadataGate = null
    }

    @Test fun validVideoCanBeSavedDespiteMetadataNetworkFailure() {
        val controller = details()
        val activity = controller.get()
        val favorite = activity.findViewById<Button>(R.id.archiveFavorite)
        assertEquals(View.VISIBLE, favorite.visibility)
        assertTrue(favorite.isEnabled)
        favorite.performClick()
        assertEquals(listOf(true), FavoriteDetailsFixture.writes)
        assertEquals(activity.getString(R.string.archive_favorite_remove), favorite.text.toString())
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archivePlay).visibility)
        favorite.performClick()
        assertEquals(listOf(true, false), FavoriteDetailsFixture.writes)
        assertEquals(activity.getString(R.string.archive_favorite_add), favorite.text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun passiveFavoriteStateIsQuietButLoadingWriteConfirmationAndReadErrorRemainVisible() {
        val read = CompletableDeferred<Boolean>()
        FavoriteDetailsFixture.pendingRead = read
        val controller = details()
        val activity = controller.get()
        val status = activity.findViewById<TextView>(R.id.archiveFavoriteStatus)
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(activity.getString(R.string.archive_favorite_loading), status.text.toString())
        read.complete(false)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.GONE, status.visibility)
        assertEquals(activity.getString(R.string.archive_favorite_not_saved), status.text.toString())
        val write = CompletableDeferred<Result<Unit>>()
        FavoriteDetailsFixture.pendingWrite = write
        activity.findViewById<Button>(R.id.archiveFavorite).performClick()
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(activity.getString(R.string.archive_favorite_loading), status.text.toString())
        write.complete(Result.success(Unit))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(activity.getString(R.string.archive_favorite_saved), status.text.toString())
        assertEquals(activity.getString(R.string.archive_favorite_remove), activity.findViewById<Button>(R.id.archiveFavorite).text.toString())
        FavoriteDetailsFixture.pendingRead = null
        controller.pause().resume()
        assertEquals(View.GONE, status.visibility)
        FavoriteDetailsFixture.readFailure = true
        controller.pause().resume()
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(activity.getString(R.string.archive_favorite_error), status.text.toString())
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveFavoriteRetry).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun favoriteActionRemainsUsableWhileMetadataIsLoading() {
        FavoriteDetailsFixture.metadataGate = CompletableDeferred()
        val controller = details()
        val favorite = controller.get().findViewById<Button>(R.id.archiveFavorite)
        assertTrue(favorite.isEnabled)
        favorite.performClick()
        assertTrue(FavoriteDetailsFixture.saved)
        assertEquals(View.GONE, controller.get().findViewById<View>(R.id.archivePlay).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun invalidIdentifierHasNoFavoriteActionOrStorageRequests() {
        val controller = details("bad:id")
        assertEquals(View.GONE, controller.get().findViewById<View>(R.id.archiveFavorite).visibility)
        assertEquals(0, FavoriteDetailsFixture.reads)
        controller.pause().stop().destroy()
    }

    @Test fun failedReadIsVisibleAndRetryRestoresKnownState() {
        FavoriteDetailsFixture.readFailure = true
        val controller = details()
        val activity = controller.get()
        assertFalse(activity.findViewById<Button>(R.id.archiveFavorite).isEnabled)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveFavoriteStatus).visibility)
        assertEquals(activity.getString(R.string.archive_favorite_error), activity.findViewById<TextView>(R.id.archiveFavoriteStatus).text.toString())
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveFavoriteRetry).visibility)
        FavoriteDetailsFixture.readFailure = false
        FavoriteDetailsFixture.saved = true
        activity.findViewById<Button>(R.id.archiveFavoriteRetry).performClick()
        assertTrue(activity.findViewById<Button>(R.id.archiveFavorite).isEnabled)
        assertEquals(activity.getString(R.string.archive_favorite_remove), activity.findViewById<Button>(R.id.archiveFavorite).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun failedWriteDoesNotClaimSuccessAndRetryUsesSameDesiredState() {
        FavoriteDetailsFixture.writeFailure = true
        val controller = details()
        val activity = controller.get()
        activity.findViewById<Button>(R.id.archiveFavorite).performClick()
        assertFalse(FavoriteDetailsFixture.saved)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveFavoriteStatus).visibility)
        assertEquals(activity.getString(R.string.archive_favorite_error), activity.findViewById<TextView>(R.id.archiveFavoriteStatus).text.toString())
        assertEquals(activity.getString(R.string.archive_favorite_add), activity.findViewById<Button>(R.id.archiveFavorite).text.toString())
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveFavoriteRetry).visibility)
        FavoriteDetailsFixture.writeFailure = false
        activity.findViewById<Button>(R.id.archiveFavoriteRetry).performClick()
        assertEquals(listOf(true, true), FavoriteDetailsFixture.writes)
        assertTrue(FavoriteDetailsFixture.saved)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveFavoriteRetry).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun inFlightGuardPreventsDuplicateWritesAndDestroyDoesNotCancelPersistence() {
        val pending = CompletableDeferred<Result<Unit>>()
        FavoriteDetailsFixture.pendingWrite = pending
        val controller = details()
        val button = controller.get().findViewById<Button>(R.id.archiveFavorite)
        button.performClick()
        button.performClick()
        assertEquals(listOf(true), FavoriteDetailsFixture.writes)
        assertFalse(button.isEnabled)
        controller.pause().stop().destroy()
        assertFalse(pending.isCancelled)
        pending.complete(Result.success(Unit))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun stoppedReadCannotOverwriteNewFavoriteState() {
        val old = CompletableDeferred<Boolean>()
        FavoriteDetailsFixture.pendingRead = old
        val controller = details()
        controller.pause().stop()
        FavoriteDetailsFixture.pendingRead = null
        FavoriteDetailsFixture.saved = true
        controller.restart().start().resume()
        old.complete(false)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(controller.get().getString(R.string.archive_favorite_remove), controller.get().findViewById<Button>(R.id.archiveFavorite).text.toString())
        controller.pause().stop().destroy()
    }

    private fun details(id: String = "film") = Robolectric.buildActivity(FavoriteDetailsFixture::class.java,
        Intent(RuntimeEnvironment.getApplication(), FavoriteDetailsFixture::class.java).putExtra(EXTRA_ARCHIVE_IDENTIFIER, id)).setup()
}

class IdentityDetailsFixture : ArchiveDetailsActivity() {
    override suspend fun loadTmdbDetails(details: ArchiveDetails): com.yourname.app.data.tmdb.TmdbMovie? = null
    override fun createProgressStore()=store
    override suspend fun loadArchiveDetails()=ArchiveDetails(ArchiveEntry("identity-film","Current title",null),null,null,null,emptyList(),ArchiveAvailability.AVAILABLE)
    override suspend fun loadSnapshot():ArchiveDetailsSnapshot?=null
    override suspend fun saveSnapshot(details:ArchiveDetails)=true
    override suspend fun loadCachedCover(id:String):Bitmap?=null
    override suspend fun saveCachedCover(id:String,bitmap:Bitmap)=true
    override suspend fun loadCover(identifier:String):Bitmap?=null
    companion object { lateinit var store:ArchiveProgressStore }
}
class IdentityDetailsHistory : HistoryDao {
    val rows=java.util.concurrent.ConcurrentHashMap<String,WatchHistoryEntity>()
    val readIds:MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    @Volatile var inserts=0
    override suspend fun getById(contentId:String):WatchHistoryEntity? { readIds+=contentId; return rows[contentId] }
    override suspend fun insertOrUpdate(history:WatchHistoryEntity) { inserts++; rows[history.id]=history }
    override suspend fun getArchiveFavorites()=rows.values.filter { it.id.startsWith("archive:") && it.isFavorite }
    override suspend fun getArchiveProgress(limit:Int)=rows.values.filter { it.id.startsWith("archive:") && it.currentPosition>0 }.take(limit)
    override suspend fun getAllHistory()=rows.values.toList()
    override suspend fun getFavorites()=rows.values.filter { it.isFavorite }
}

class FavoriteDetailsFixture : ArchiveDetailsActivity() {
    override suspend fun loadTmdbDetails(details: ArchiveDetails): com.yourname.app.data.tmdb.TmdbMovie? = null
    override suspend fun loadSnapshot(): com.yourname.app.data.archive.ArchiveDetailsSnapshot? = null
    override suspend fun saveSnapshot(details: ArchiveDetails) = true
    override suspend fun loadCachedCover(id: String): android.graphics.Bitmap? = null
    override suspend fun saveCachedCover(id: String, bitmap: android.graphics.Bitmap) = true
    override suspend fun loadCover(identifier: String): android.graphics.Bitmap? = null
    override suspend fun loadArchiveDetails(): ArchiveDetails = metadataGate?.await() ?: throw ArchiveFailure(ArchiveErrorKind.NETWORK)
    override suspend fun loadFavorite(): Boolean {
        reads++
        if (readFailure) error("Storage read failed")
        val pending = pendingRead
        return if (pending == null) saved else withContext(NonCancellable) { pending.await() }
    }
    override fun setFavorite(desired: Boolean): Deferred<Result<Unit>> {
        writes.add(desired)
        pendingWrite?.let { return it }
        return if (writeFailure) CompletableDeferred(Result.failure(IllegalStateException("Storage write failed")))
        else { saved = desired; CompletableDeferred(Result.success(Unit)) }
    }
    companion object {
        var saved = false
        var readFailure = false
        var writeFailure = false
        var reads = 0
        val writes = mutableListOf<Boolean>()
        var pendingRead: CompletableDeferred<Boolean>? = null
        var pendingWrite: CompletableDeferred<Result<Unit>>? = null
        var metadataGate: CompletableDeferred<ArchiveDetails>? = null
    }
}
