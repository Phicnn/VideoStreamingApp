package com.beswatch.app.ui.catalog

import android.app.Activity
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class CatalogRailFocusTest {
    @Before fun resetMyList() {
        MyListRailFixture.items = listOf(ArchiveEntry("favorite1", "Saved One", null), ArchiveEntry("favorite2", "Saved Two", null))
        MyListRailFixture.pendingFavorites = null
        MyListRailFixture.pendingCatalogue = null
    }

    @Test fun emptyAndCachedMyListEnterKeepRailUntilRightEntersContent() {
        MyListRailFixture.items = emptyList()
        val screen = Robolectric.buildActivity(MyListRailFixture::class.java).setup().visible()
        val activity = screen.get(); keyboard(activity)
        val menu = activity.findViewById<View>(R.id.catalogNavMyList)
        assertTrue(menu.requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertMyListRailFocus(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyListEmpty).visibility)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertMyListRailFocus(activity)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT); layout(activity)
        assertMyListContentFocus(activity)
        screen.pause().stop().destroy()
    }

    @Test fun populatedAndCachedMyListEnterKeepRailAndRightOpensDetailsOnce() {
        val screen = Robolectric.buildActivity(MyListRailFixture::class.java).setup().visible()
        val activity = screen.get(); keyboard(activity)
        val menu = activity.findViewById<View>(R.id.catalogNavMyList)
        assertTrue(menu.requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertEquals(2, myListGrid(activity).adapter!!.itemCount)
        assertMyListRailFocus(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertMyListRailFocus(activity)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT); layout(activity)
        assertMyListContentFocus(activity)
        val card = myListGrid(activity).findViewHolderForAdapterPosition(0)!!.itemView
        assertSame(card, activity.window.decorView.findFocus())
        key(activity, KeyEvent.KEYCODE_ENTER); key(activity, KeyEvent.KEYCODE_ENTER)
        val details = shadowOf(activity).nextStartedActivity
        assertEquals(ArchiveDetailsActivity::class.java.name, details.component?.className)
        assertEquals("favorite1", details.getStringExtra("com.beswatch.app.archive.IDENTIFIER"))
        assertNull(shadowOf(activity).nextStartedActivity)
        screen.pause().stop().restart().start().resume().visible(); layout(activity)
        // The embedded Listem reloads on detail return, so the card view is a new instance. The
        // intent is focus restoration to the same saved card: verify its stable identifier/tag.
        val returnedFocus = activity.window.decorView.findFocus()
        assertEquals("focus must return to the same saved card identity", "favorite1", returnedFocus?.tag)
        assertTrue(returnedFocus!!.hasFocus())
        assertEquals("favorite1", myListGrid(activity).findContainingItemView(returnedFocus)?.tag)
        assertMyListContentFocus(activity)
        screen.pause().stop().destroy()
    }

    @Test fun loadingMyListRetainsRailThroughResultsCatalogueRefreshAndResume() {
        MyListRailFixture.pendingFavorites = CompletableDeferred()
        MyListRailFixture.pendingCatalogue = CompletableDeferred()
        val screen = Robolectric.buildActivity(MyListRailFixture::class.java).setup().visible()
        val activity = screen.get(); keyboard(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavMyList).requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyListProgress).visibility)
        assertMyListRailFocus(activity)
        MyListRailFixture.pendingFavorites!!.complete(MyListRailFixture.items); layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogMyListProgress).visibility)
        assertMyListRailFocus(activity)
        MyListRailFixture.pendingCatalogue!!.complete(emptyList()); layout(activity)
        assertMyListRailFocus(activity)
        screen.pause().stop().restart().start().resume().visible(); layout(activity)
        assertMyListRailFocus(activity)
        screen.pause().stop().destroy()
    }

    @Test fun rightDuringMyListLoadingKeepsContentFocusAfterBothAsyncResults() {
        MyListRailFixture.pendingFavorites = CompletableDeferred()
        MyListRailFixture.pendingCatalogue = CompletableDeferred()
        val screen = Robolectric.buildActivity(MyListRailFixture::class.java).setup().visible()
        val activity = screen.get(); keyboard(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavMyList).requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT); layout(activity)
        assertMyListContentFocus(activity)
        MyListRailFixture.pendingFavorites!!.complete(MyListRailFixture.items); layout(activity)
        assertMyListContentFocus(activity)
        MyListRailFixture.pendingCatalogue!!.complete(emptyList()); layout(activity)
        assertMyListContentFocus(activity)
        screen.pause().stop().destroy()
    }

    @Test fun homeMyListAllUsesTheSameRailFocusAsTheSidebar() {
        val screen = Robolectric.buildActivity(MyListRailFixture::class.java).setup().visible()
        val activity = screen.get(); keyboard(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogFavoritesAll).requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertMyListRailFocus(activity)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT); layout(activity)
        assertMyListContentFocus(activity)
        assertSame(myListGrid(activity).findViewHolderForAdapterPosition(0)!!.itemView, activity.window.decorView.findFocus())
        assertTrue(activity.findViewById<View>(R.id.catalogNavMyList).isSelected)
        screen.pause().stop().destroy()
    }

    @Test fun pendingHomeMyListAllRetainsNavigationFocusAfterLoading() {
        MyListRailFixture.pendingFavorites = CompletableDeferred()
        val screen = Robolectric.buildActivity(MyListRailFixture::class.java).setup().visible()
        val activity = screen.get(); keyboard(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogFavoritesAll).requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertMyListRailFocus(activity)
        MyListRailFixture.pendingFavorites!!.complete(MyListRailFixture.items); layout(activity)
        assertMyListRailFocus(activity)
        screen.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneMyListNavigationStillEntersContent() {
        val screen = Robolectric.buildActivity(MyListRailFixture::class.java).setup().visible()
        val activity = screen.get(); keyboard(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavMyList).requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertTrue(myListGrid(activity).hasFocus())
        assertSame(myListGrid(activity).findViewHolderForAdapterPosition(0)!!.itemView, activity.window.decorView.findFocus())
        assertNull(shadowOf(activity).nextStartedActivity)
        screen.pause().stop().destroy()
    }

    @Test fun emptySeriesEnterKeepsExpandedRailUntilRightMovesIntoContent() {
        val screen = Robolectric.buildActivity(EmptySectionFixture::class.java).setup().visible()
        val activity = screen.get()
        keyboard(activity)
        val series = activity.findViewById<View>(R.id.catalogRailSeries)
        assertTrue(series.requestFocus()); layout(activity)
        assertRailFocus(activity, series)
        key(activity, KeyEvent.KEYCODE_ENTER)
        assertTrue(series.isSelected)
        assertRailFocus(activity, series)
        layout(activity)
        assertRailFocus(activity, series)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogEmpty).visibility)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertRailFocus(activity, series)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT); layout(activity)
        assertContentFocus(activity)
        screen.pause().stop().destroy()
    }

    @Test fun loadingSeriesKeepsRailThroughEmptyCompletionAndResumeRender() {
        LoadingSectionFixture.pending = CompletableDeferred()
        LoadingSectionFixture.requests = 0
        val screen = Robolectric.buildActivity(LoadingSectionFixture::class.java).setup().visible()
        val activity = screen.get()
        keyboard(activity)
        val series = activity.findViewById<View>(R.id.catalogRailSeries)
        assertTrue(series.requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogLoading).visibility)
        assertRailFocus(activity, series)
        LoadingSectionFixture.pending.complete(emptyList()); layout(activity)
        assertEquals(1, LoadingSectionFixture.requests)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogLoading).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogEmpty).visibility)
        assertRailFocus(activity, series)
        screen.pause().stop().restart().start().resume().visible(); layout(activity)
        assertRailFocus(activity, series)
        screen.pause().stop().destroy()
    }

    @Test fun rightBeforeLayoutAndLoadCompletionDoesNotRestoreOldRailFocus() {
        LoadingSectionFixture.pending = CompletableDeferred()
        LoadingSectionFixture.requests = 0
        val screen = Robolectric.buildActivity(LoadingSectionFixture::class.java).setup().visible()
        val activity = screen.get()
        keyboard(activity)
        val series = activity.findViewById<View>(R.id.catalogRailSeries)
        assertTrue(series.requestFocus()); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER)
        // Leave before the render's doOnNextLayout restoration can run.
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT); layout(activity)
        val contentFocus = activity.window.decorView.findFocus()
        assertContentFocus(activity)
        LoadingSectionFixture.pending.complete(emptyList()); layout(activity)
        assertSame(contentFocus, activity.window.decorView.findFocus())
        assertContentFocus(activity)
        screen.pause().stop().restart().start().resume().visible(); layout(activity)
        assertSame(contentFocus, activity.window.decorView.findFocus())
        assertContentFocus(activity)
        screen.pause().stop().destroy()
    }

    @Test fun completedSectionsKeepTheirActivatedRailDestinationFocused() {
        val screen = Robolectric.buildActivity(SectionFixture::class.java).setup().visible()
        val activity = screen.get()
        keyboard(activity)
        for (id in listOf(R.id.catalogRailSeries, R.id.catalogRailMovies, R.id.catalogNavDiscover, R.id.catalogNavHome)) {
            val destination = activity.findViewById<View>(id)
            assertTrue(destination.requestFocus()); layout(activity)
            key(activity, KeyEvent.KEYCODE_ENTER); layout(activity)
            assertTrue(destination.isSelected)
            assertRailFocus(activity, destination)
        }
        screen.pause().stop().destroy()
    }

    private fun keyboard(activity: Activity) {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        layout(activity)
        assertFalse(activity.window.decorView.isInTouchMode)
    }

    private fun assertRailFocus(activity: Activity, destination: View) {
        assertSame(destination, activity.window.decorView.findFocus())
        assertTrue(destination.hasFocus())
        assertTrue(destination.isShown)
        assertEquals(176, activity.findViewById<View>(R.id.catalogRail).width)
        assertEquals(176, activity.findViewById<View>(R.id.catalogRail).layoutParams.width)
    }

    private fun assertContentFocus(activity: Activity) {
        val all = activity.findViewById<LinearLayout>(R.id.catalogGenreChips).findViewWithTag<View>("genre:all")
        assertSame(all, activity.window.decorView.findFocus())
        assertTrue(all.hasFocus())
        assertFalse(activity.findViewById<View>(R.id.catalogRail).hasFocus())
        assertEquals(64, activity.findViewById<View>(R.id.catalogRail).width)
    }

    private fun assertMyListRailFocus(activity: Activity) {
        assertRailFocus(activity, activity.findViewById(R.id.catalogNavMyList))
        assertTrue(activity.findViewById<View>(R.id.catalogNavMyList).isSelected)
        for (id in listOf(R.id.catalogNavHome, R.id.catalogNavDiscover, R.id.catalogRailMovies, R.id.catalogRailSeries)) {
            assertFalse(activity.findViewById<View>(id).isSelected)
        }
        assertTrue(activity.findViewById<View>(R.id.catalogMyList).isShown)
    }

    private fun myListGrid(activity: Activity) = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)

    private fun assertMyListContentFocus(activity: Activity) {
        assertTrue(myListGrid(activity).hasFocus())
        assertFalse(activity.findViewById<View>(R.id.catalogRail).hasFocus())
        assertEquals(64, activity.findViewById<View>(R.id.catalogRail).width)
    }

    private fun key(activity: Activity, code: Int) {
        val handled = activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        // Robolectric omits ViewRootImpl's unhandled directional traversal. Use the real focus
        // search result only when the Activity did not handle Right; Enter remains real key dispatch.
        if (!handled && code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            val next = activity.window.decorView.findFocus()?.focusSearch(View.FOCUS_RIGHT)
            assertTrue("Unhandled Right must reach a focusable content view", next?.requestFocus() == true)
        }
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun layout(activity: Activity) {
        val config = activity.resources.configuration
        repeat(6) {
            val decor = activity.window.decorView
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}

class MyListRailFixture : SectionFixture() {
    override suspend fun loadHomeFavorites() = pendingFavorites?.await() ?: items
    override suspend fun loadHomeSource(source: HomeSource) = pendingCatalogue?.await() ?: super.loadHomeSource(source)
    override suspend fun loadEmbeddedMyListThumbnail(identifier: String): android.graphics.Bitmap? = null

    companion object {
        var items = emptyList<ArchiveEntry>()
        var pendingFavorites: CompletableDeferred<List<ArchiveEntry>>? = null
        var pendingCatalogue: CompletableDeferred<List<HomeSourceItem>>? = null
    }
}
