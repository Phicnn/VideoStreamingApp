package com.beswatch.app.ui.archive

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.beswatch.app.R
import com.beswatch.app.data.archive.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveDetailsOfflineTest {
    @Before fun reset() {
        val rows = mutableMapOf<String, com.beswatch.app.database.WatchHistoryEntity>()
        val dao = object : com.beswatch.app.database.HistoryDao {
            override suspend fun getArchiveFavorites() = rows.values.filter { it.isFavorite }
            override suspend fun getArchiveProgress(limit: Int) = rows.values.filter { it.currentPosition > 0 }.take(limit)
            override suspend fun getAllHistory() = rows.values.toList()
            override suspend fun getById(contentId: String) = rows[contentId]
            override suspend fun insertOrUpdate(history: com.beswatch.app.database.WatchHistoryEntity) { rows[history.id] = history }
            override suspend fun getFavorites() = getArchiveFavorites()
        }
        // Isolate the shared store from Robolectric's per-test SQLite connection resets.
        ReflectionHelpers.setStaticField(ArchiveProgressStore::class.java, "instance", ArchiveProgressStore { dao })
        OfflineDetailsFixture.snapshot = saved()
        OfflineDetailsFixture.details = fresh()
        OfflineDetailsFixture.failure = null
        OfflineDetailsFixture.pending = null
        OfflineDetailsFixture.cover = null; OfflineDetailsFixture.cachedCover = null
        OfflineDetailsFixture.disk = null
        OfflineDetailsFixture.saveFails = false
        OfflineDetailsFixture.realFavoriteWrite = false
    }
    @After fun releaseStore() { ReflectionHelpers.setStaticField(ArchiveProgressStore::class.java, "instance", null) }
    private fun saved() = ArchiveDetailsSnapshot(ArchiveEntry("offline_film", "Saved title", "1931"), "Saved synopsis", "1:23", "Saved license")
    private fun fresh(availability: ArchiveAvailability = ArchiveAvailability.AVAILABLE) = ArchiveDetails(ArchiveEntry("offline_film", "Fresh title", "1932"), "Fresh synopsis", "2:00", null, emptyList(), availability)

    @Test fun cachedFieldsAppearWhilePendingButEveryFreshUnavailableStateIsAuthoritative() {
        for (availability in ArchiveAvailability.values().filter { it != ArchiveAvailability.AVAILABLE }) {
            OfflineDetailsFixture.snapshot = saved()
            val gate = CompletableDeferred<ArchiveDetails>()
            OfflineDetailsFixture.pending = gate
            val controller = screen(); val activity = controller.get()
            assertEquals("Saved title", title(activity))
            assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveDetailBody).visibility)
            assertEquals(activity.getString(R.string.archive_saved_details_refreshing), status(activity))
            assertNoPlay(activity)
            activity.findViewById<View>(R.id.archivePlay).performClick()
            assertNull(shadowOf(activity).nextStartedActivity)
            gate.complete(fresh(availability))
            await { title(activity) == "Fresh title" }
            assertNoPlay(activity)
            assertFalse(status(activity).contains(activity.getString(R.string.archive_saved_details_unavailable)))
            assertEquals("Fresh title", OfflineDetailsFixture.snapshot!!.entry.title)
            controller.pause().stop().destroy()
        }
    }
    @Test fun offlineRetryAndCooldownKeepBodyAndCachedProgressCannotEnablePlayback() {
        OfflineDetailsFixture.failure = ArchiveFailure(ArchiveErrorKind.NETWORK)
        val controller = screen(); val activity = controller.get()
        await { activity.findViewById<View>(R.id.archiveRetry).visibility == View.VISIBLE }
        val body = activity.findViewById<View>(R.id.archiveDetailBody)
        assertEquals("Saved title", title(activity))
        assertTrue(status(activity).contains(activity.getString(R.string.archive_saved_details_unavailable)))
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "refreshProgress")
        assertNoPlay(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveWatchProgressGroup).visibility)
        OfflineDetailsFixture.failure = ArchiveFailure(ArchiveErrorKind.TIMEOUT)
        activity.findViewById<View>(R.id.archiveRetry).performClick()
        assertEquals(View.VISIBLE, body.visibility)
        await { status(activity).contains(activity.getString(R.string.archive_error_timeout)) }
        assertEquals("Saved synopsis", activity.findViewById<TextView>(R.id.archiveDetailSummary).text.toString())
        ReflectionHelpers.setField(activity, "retryAt", SystemClock.elapsedRealtime() + 30_000)
        activity.findViewById<View>(R.id.archiveRetry).performClick()
        assertEquals(View.VISIBLE, body.visibility)
        assertTrue(status(activity).contains(activity.getString(R.string.archive_error_rate_limit)))
        assertNoPlay(activity)
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        val recreated = screen(state)
        assertEquals("Saved title", title(recreated.get()))
        assertTrue(status(recreated.get()).contains(recreated.get().getString(R.string.archive_error_rate_limit)))
        assertNoPlay(recreated.get())
        recreated.pause().stop().destroy()
    }
    @Test fun firstOfflineVisitHasTruthfulErrorAndNoInventedCachedInformation() {
        OfflineDetailsFixture.snapshot = null
        OfflineDetailsFixture.failure = ArchiveFailure(ArchiveErrorKind.NETWORK)
        val controller = screen(); val activity = controller.get()
        await { activity.findViewById<View>(R.id.archiveRetry).visibility == View.VISIBLE }
        assertEquals(activity.getString(R.string.archive_error_network), status(activity))
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveDetailBody).visibility)
        assertFalse(activity.findViewById<ImageView>(R.id.archiveCover).drawable is BitmapDrawable)
        assertNoPlay(activity)
        controller.pause().stop().destroy()
    }
    @Test fun optionalCacheWriteFailureNeverBlocksFreshDisplayOrPlaybackEligibility() {
        OfflineDetailsFixture.snapshot = null; OfflineDetailsFixture.saveFails = true
        val controller = screen(); val activity = controller.get()
        await { title(activity) == "Fresh title" }
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archivePlay).visibility)
        assertTrue(activity.findViewById<View>(R.id.archivePlay).isEnabled)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveStatus).visibility)
        assertNull(OfflineDetailsFixture.snapshot)
        OfflineDetailsFixture.failure = ArchiveFailure(ArchiveErrorKind.NETWORK)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "load")
        assertEquals("Fresh title", title(activity)); assertNoPlay(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveStatus).visibility)
        controller.pause().stop().destroy()
    }
    @Test fun freshDataAndCoverSurviveNewActivityAndNewDiskStoreOfflineWithoutBundleBitmaps() {
        val directory = File(RuntimeEnvironment.getApplication().filesDir, "offline-details-integration")
        OfflineDetailsFixture.disk = ArchiveDetailsSnapshotStore(directory)
        OfflineDetailsFixture.snapshot = null
        OfflineDetailsFixture.cover = Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888)
        val controller = screen(); val activity = controller.get()
        await { title(activity) == "Fresh title" && activity.findViewById<ImageView>(R.id.archiveCover).drawable is BitmapDrawable }
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        assertFalse(state.keySet().any { it.contains("bitmap", true) || it.contains("snapshot", true) })
        OfflineDetailsFixture.disk = ArchiveDetailsSnapshotStore(directory)
        OfflineDetailsFixture.snapshot = null; OfflineDetailsFixture.cover = null; OfflineDetailsFixture.cachedCover = null
        OfflineDetailsFixture.failure = ArchiveFailure(ArchiveErrorKind.NETWORK)
        val recreated = screen(state); val restored = recreated.get()
        await { title(restored) == "Fresh title" && restored.findViewById<ImageView>(R.id.archiveCover).drawable is BitmapDrawable && restored.findViewById<View>(R.id.archiveRetry).visibility == View.VISIBLE }
        assertSame((restored.findViewById<ImageView>(R.id.archiveCover).drawable as BitmapDrawable).bitmap,
            (restored.findViewById<ImageView>(R.id.archiveBackdrop).drawable as BitmapDrawable).bitmap)
        assertTrue(status(restored).contains(restored.getString(R.string.archive_saved_details_unavailable)))
        assertNoPlay(restored)
        recreated.pause().stop().destroy()
    }
    @Test fun cachedFavoriteUsesDisplayTitleAndStoppedMetadataCannotOverwriteReturn() {
        OfflineDetailsFixture.realFavoriteWrite = true
        val old = CompletableDeferred<ArchiveDetails>()
        OfflineDetailsFixture.pending = old
        val controller = screen(); val activity = controller.get()
        activity.findViewById<View>(R.id.archiveFavorite).performClick()
        await { activity.findViewById<View>(R.id.archiveFavorite).isEnabled }
        val favorites = runBlocking { ArchiveProgressStore.get(activity).favorites() }
        assertEquals("Saved title", favorites.single { it.identifier == "offline_film" }.title)
        controller.pause().stop()
        OfflineDetailsFixture.pending = null
        OfflineDetailsFixture.failure = ArchiveFailure(ArchiveErrorKind.NETWORK)
        controller.restart().resume()
        old.complete(fresh())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Saved title", title(activity))
        assertNoPlay(activity)
        controller.pause().stop().destroy()
    }
    private fun screen(state: Bundle? = null) = Robolectric.buildActivity(OfflineDetailsFixture::class.java,
        Intent(RuntimeEnvironment.getApplication(), OfflineDetailsFixture::class.java).putExtra(EXTRA_ARCHIVE_IDENTIFIER, "offline_film"))
        .create(state).start().resume().visible()
    private fun title(activity: ArchiveDetailsActivity) = activity.findViewById<TextView>(R.id.archiveDetailTitle).text.toString()
    private fun status(activity: ArchiveDetailsActivity) = activity.findViewById<TextView>(R.id.archiveStatus).text.toString()
    private fun assertNoPlay(activity: ArchiveDetailsActivity) {
        for (id in listOf(R.id.archivePlay, R.id.archiveStartOver)) {
            assertEquals(View.GONE, activity.findViewById<View>(id).visibility)
            assertFalse(activity.findViewById<View>(id).isEnabled)
        }
    }
    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000
        while (!condition() && System.nanoTime() < deadline) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
        assertTrue("Timed out waiting for asynchronous fixture", condition())
    }
}

class OfflineDetailsFixture : ArchiveDetailsActivity() {
    override suspend fun loadTmdbDetails(details: ArchiveDetails): com.beswatch.app.data.tmdb.TmdbMovie? = null
    override suspend fun loadSnapshot() = disk?.load("offline_film") ?: snapshot
    override suspend fun saveSnapshot(details: ArchiveDetails): Boolean {
        if (saveFails) return false
        disk?.let { return it.save(details) }
        snapshot = ArchiveDetailsSnapshot.from(details)
        return true
    }
    override suspend fun loadCachedCover(id: String) = disk?.loadCover(id) ?: cachedCover
    override suspend fun saveCachedCover(id: String, bitmap: Bitmap): Boolean {
        disk?.let { return it.saveCover(id, bitmap) }
        cachedCover = bitmap
        return !saveFails
    }
    override suspend fun loadCover(identifier: String) = cover
    override suspend fun loadArchiveDetails(): ArchiveDetails {
        failure?.let { throw it }
        return pending?.let { withContext(NonCancellable) { it.await() } } ?: details
    }
    override suspend fun loadFavorite() = false
    override fun setFavorite(desired: Boolean): Deferred<Result<Unit>> = if (realFavoriteWrite) super.setFavorite(desired) else CompletableDeferred(Result.success(Unit))
    companion object {
        var snapshot: ArchiveDetailsSnapshot? = null
        lateinit var details: ArchiveDetails
        var failure: ArchiveFailure? = null
        var pending: CompletableDeferred<ArchiveDetails>? = null
        var cover: Bitmap? = null
        var cachedCover: Bitmap? = null
        var disk: ArchiveDetailsSnapshotStore? = null
        var saveFails = false
        var realFavoriteWrite = false
    }
}
