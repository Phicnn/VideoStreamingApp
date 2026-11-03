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

class FavoriteDetailsFixture : ArchiveDetailsActivity() {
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
