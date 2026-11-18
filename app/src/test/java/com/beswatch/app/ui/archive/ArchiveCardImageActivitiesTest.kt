package com.beswatch.app.ui.archive

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveCardImageActivitiesTest {
    @Before fun reset() {
        ThumbnailCatalogFixture.started = 0
        ThumbnailCatalogFixture.cancelled = 0
        ThumbnailCatalogFixture.pending = CompletableDeferred()
        ThumbnailMyListFixture.started = 0
        ThumbnailMyListFixture.cancelled = 0
        ThumbnailMyListFixture.pending = CompletableDeferred()
        ThumbnailMyListFixture.readGate = null
    }

    @Test fun catalogueLoadingAndStopCancelImagesWithoutChangingDetailsDestination() {
        val controller = catalogue()
        val activity = controller.get()
        val grid = activity.findViewById<RecyclerView>(R.id.archiveGrid)
        assertTrue(ThumbnailCatalogFixture.started > 0)
        grid.findViewHolderForAdapterPosition(0)!!.itemView.performClick()
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(ArchiveDetailsActivity::class.java.name, intent.component?.className)
        assertEquals("first", intent.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER))
        ReflectionHelpers.setField(activity, "loading", true)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showState")
        assertEquals(ThumbnailCatalogFixture.started, ThumbnailCatalogFixture.cancelled)
        val previous = ThumbnailCatalogFixture.started
        ReflectionHelpers.setField(activity, "loading", false)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showState")
        assertTrue(ThumbnailCatalogFixture.started > previous)
        controller.pause().stop()
        assertEquals(ThumbnailCatalogFixture.started, ThumbnailCatalogFixture.cancelled)
        controller.destroy()
    }

    @Test fun emptyCatalogueHidesGridAndCancelsVisibleHolderImages() {
        val controller = catalogue()
        val activity = controller.get()
        assertTrue(ThumbnailCatalogFixture.started > 0)
        ReflectionHelpers.getField<MutableList<ArchiveEntry>>(activity, "entries").clear()
        activity.findViewById<RecyclerView>(R.id.archiveGrid).adapter!!.notifyDataSetChanged()
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showState")
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveGrid).visibility)
        assertEquals(ThumbnailCatalogFixture.started, ThumbnailCatalogFixture.cancelled)
        controller.pause().stop().destroy()
    }

    @Test fun myListRefreshHidesAndCancelsImagesThenVisibleRowsReloadUntilStop() {
        val controller = Robolectric.buildActivity(ThumbnailMyListFixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertTrue(ThumbnailMyListFixture.started > 0)
        val gate = CompletableDeferred<List<ArchiveEntry>>()
        ThumbnailMyListFixture.readGate = gate
        controller.pause().resume()
        assertEquals(View.GONE, activity.findViewById<View>(R.id.myListItems).visibility)
        assertEquals(ThumbnailMyListFixture.started, ThumbnailMyListFixture.cancelled)
        val previous = ThumbnailMyListFixture.started
        gate.complete(listOf(ArchiveEntry("first", "First", null)))
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.myListItems).visibility)
        assertTrue(ThumbnailMyListFixture.started > previous)
        controller.pause().stop()
        assertEquals(ThumbnailMyListFixture.started, ThumbnailMyListFixture.cancelled)
        controller.destroy()
    }

    private fun catalogue() = Robolectric.buildActivity(ThumbnailCatalogFixture::class.java).create(Bundle().apply {
        // Restored local data avoids all catalogue metadata/network requests.
        putInt("page", 1)
        putBoolean("hasMore", false)
        putStringArrayList("ids", arrayListOf("first", "second"))
        putStringArrayList("titles", arrayListOf("First", "Second"))
        putStringArrayList("dates", arrayListOf("", ""))
    }).start().resume().visible().also { layout(it.get()) }

    private fun layout(activity: Activity) {
        val decor = activity.window.decorView
        val root = ReflectionHelpers.callInstanceMethod<Any>(decor, "getViewRootImpl")
        Shadow.extract<ShadowViewRootImpl>(root).callWindowFocusChanged(true)
        val config = activity.resources.configuration
        repeat(3) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}

class ThumbnailCatalogFixture : ArchiveCatalogActivity() {
    override suspend fun loadThumbnail(identifier: String): Bitmap? {
        started++
        return try { pending.await() } finally { cancelled++ }
    }
    companion object {
        var started = 0
        var cancelled = 0
        var pending = CompletableDeferred<Bitmap?>()
    }
}

class ThumbnailMyListFixture : ArchiveMyListActivity() {
    override val includeTmdbFavorites = false
    override suspend fun loadFavorites() = readGate?.await() ?: listOf(ArchiveEntry("first", "First", null), ArchiveEntry("second", "Second", null))
    override suspend fun loadThumbnail(identifier: String): Bitmap? {
        started++
        return try { pending.await() } finally { cancelled++ }
    }
    companion object {
        var started = 0
        var cancelled = 0
        var pending = CompletableDeferred<Bitmap?>()
        var readGate: CompletableDeferred<List<ArchiveEntry>>? = null
    }
}
