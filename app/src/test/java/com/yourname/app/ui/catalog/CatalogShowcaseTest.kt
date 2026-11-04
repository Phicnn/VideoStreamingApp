package com.yourname.app.ui.catalog

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Looper
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.platform.app.InstrumentationRegistry
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.data.catalog.CatalogType
import com.yourname.app.data.catalog.LocalDemoCatalogRepository
import com.yourname.app.ui.MainActivity
import com.yourname.app.ui.archive.ArchiveDetailsActivity
import com.yourname.app.ui.archive.ArchiveMyListActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CatalogShowcaseTest {
    private val demos = LocalDemoCatalogRepository().getItems()
    @Before fun reset() {
        ShowcaseFixture.continuing = listOf(ArchiveEntry("resume", "Continue real title", null))
        ShowcaseFixture.favorites = (1..12).map { ArchiveEntry("favorite$it", "Real favorite $it", null) }
        ShowcaseFixture.favoriteFailure = false
        ShowcaseFixture.pendingFavorites = null
        ShowcaseFixture.pendingImage = null
        ShowcaseFixture.imageStarts = 0; ShowcaseFixture.imageCancels = 0
    }
    @Test fun phone320HasFiveBottomDestinationsIncludingSearchAndCompactHonestFeature() = verifyGeometry(false, false)
    @Test @Config(qualifiers = "w600dp-h900dp-mdpi")
    fun tabletHasFiveLeftDestinationsIncludingSearchAndUsablePortraitShelf() = verifyGeometry(true, false)
    @Test @Config(qualifiers = "w500dp-h900dp-television-mdpi")
    fun narrowTelevisionUsesCompactFocusLabelRailWithSearch() = verifyGeometry(true, true)
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi")
    fun shortTelevisionShowsRealContentBelowFeatureAndWorkingDpadNavigation() {
        verifyGeometry(true, true)
        val home = screen(); val activity = home.get()
        val nav = activity.findViewById<View>(R.id.catalogNavigation)
        activity.findViewById<View>(R.id.catalogNavHome).requestFocusFromTouch()
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(activity.findViewById<View>(R.id.catalogNavDiscover).hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogDiscover).visibility)
        key(activity, KeyEvent.KEYCODE_DPAD_UP)
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogHomeScroll).visibility)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertFalse(nav.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue(nav.hasFocus())
        home.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w1280dp-h720dp-television-mdpi")
    fun wideTelevisionUsesSameFiveDestinations() = verifyGeometry(true, true)

    private fun verifyGeometry(rail: Boolean, television: Boolean) {
        val home = screen(); val activity = home.get()
        val nav = activity.findViewById<LinearLayout>(R.id.catalogNavigation)
        assertEquals(if (rail) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL, nav.orientation)
        assertEquals(5, nav.childCount)
        for (id in listOf(R.id.catalogNavHome, R.id.catalogNavDiscover, R.id.catalogNavMyList, R.id.catalogNavSources)) {
            val button = activity.findViewById<Button>(id)
            assertTrue(button.getGlobalVisibleRect(Rect()))
            assertTrue(button.width >= 48 && button.height >= 48)
            assertTrue(button.contentDescription.isNotBlank())
            if (television) {
                assertTrue("Remote navigation target must accept focus", button.requestFocus())
                assertEquals(button.contentDescription, button.text)
            }
        }
        if (television) assertEquals(76, nav.width)
        val feature = activity.findViewById<View>(R.id.catalogFeature)
        val titleMetrics = activity.findViewById<TextView>(R.id.catalogFeatureTitle)
        val metadataMetrics = activity.findViewById<TextView>(R.id.catalogFeatureMetadata)
        val actionMetrics = activity.findViewById<com.google.android.material.button.MaterialButton>(R.id.catalogFeatureDetails)
        val metrics = activity.resources.displayMetrics
        assertTrue("Feature=${feature.height}, density=${metrics.density}, scaled=${metrics.scaledDensity}, fontScale=${activity.resources.configuration.fontScale}; title[h=${titleMetrics.height},size=${titleMetrics.textSize},line=${titleMetrics.lineHeight},layout=${titleMetrics.layout.height},fontPad=${titleMetrics.includeFontPadding},min=${titleMetrics.minimumHeight},pad=${titleMetrics.paddingTop}/${titleMetrics.paddingBottom}]; metadata[h=${metadataMetrics.height},size=${metadataMetrics.textSize},line=${metadataMetrics.lineHeight},layout=${metadataMetrics.layout.height},fontPad=${metadataMetrics.includeFontPadding},min=${metadataMetrics.minimumHeight},pad=${metadataMetrics.paddingTop}/${metadataMetrics.paddingBottom}]; action[h=${actionMetrics.height},min=${actionMetrics.minimumHeight},insets=${actionMetrics.insetTop}/${actionMetrics.insetBottom}]", feature.height <= 128)
        assertEquals(activity.getString(R.string.home_sources_feature_title), activity.findViewById<TextView>(R.id.catalogFeatureTitle).text.toString())
        val visible = Rect()
        assertTrue(activity.findViewById<RecyclerView>(R.id.catalogContinueRail).getGlobalVisibleRect(visible))
        assertTrue(visible.height() >= 48)
        assertNull(shadowOf(activity).nextStartedActivity)
        val favorites = list(activity, R.id.catalogFavoritesRail)
        assertEquals(10, favorites.adapter!!.itemCount)
        val poster = favorites.findViewHolderForAdapterPosition(0)!!.itemView
        val image = poster.findViewById<ImageView>(R.id.myListImage)
        val title = poster.findViewById<TextView>(R.id.myListTitle)
        assertTrue(image.height.toFloat() / image.width in 1.45f..1.55f)
        assertTrue(title.bottom <= poster.height - poster.paddingBottom)
        assertTrue(image.drawable is BitmapDrawable)
        assertEquals("Real favorite 1", title.text.toString())
        assertNull(poster.findViewById<View>(R.id.continueRemove))
        home.pause().stop().destroy()
    }
    @Test fun enlargedTextKeepsPortraitCoverAndUnclippedFavoriteTitle() {
        RuntimeEnvironment.setFontScale(1.5f)
        try {
            val home = screen(); val activity = home.get()
            val rail = list(activity, R.id.catalogFavoritesRail)
            val card = rail.findViewHolderForAdapterPosition(0)!!.itemView
            val title = card.findViewById<TextView>(R.id.myListTitle)
            val image = card.findViewById<ImageView>(R.id.myListImage)
            assertTrue(image.height.toFloat() / image.width in 1.45f..1.55f)
            assertTrue(title.bottom <= card.height - card.paddingBottom)
            assertTrue(card.height <= rail.height)
            assertTrue(title.textSize >= 21f)
            home.pause().stop().destroy()
        } finally { RuntimeEnvironment.setFontScale(1f) }
    }
    @Test fun featureAndFavoriteCardsOpenCorrectDetailsOnceAndViewAllUsesRealList() {
        val home = screen(); val activity = home.get()
        val feature = activity.findViewById<View>(R.id.catalogFeatureDetails)
        feature.performClick(); feature.performClick()
        val target = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, target.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        val card = list(activity, R.id.catalogFavoritesRail).findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue("Remote shelf target must accept focus", card.requestFocus()); layout(activity)
        card.performClick(); card.performClick()
        val favorite = shadowOf(activity).nextStartedActivity
        assertEquals(ArchiveDetailsActivity::class.java.name, favorite.component?.className)
        assertEquals("favorite1", favorite.getStringExtra("com.yourname.app.archive.IDENTIFIER"))
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertEquals("favorite1", activity.window.decorView.findFocus()?.tag)
        activity.findViewById<View>(R.id.catalogFavoritesAll).apply { requestFocus(); performClick(); performClick() }
        assertEquals(ArchiveMyListActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogFavoritesAll).hasFocus())
        home.pause().stop().destroy()
    }
    @Test fun searchIconOpensRealSourceSearchOnceAndReturnsFocus() {
        val home = screen(); val activity = home.get()
        val search = activity.findViewById<View>(R.id.catalogNavSearch)
        assertTrue(search.requestFocus())
        search.performClick(); search.performClick(); layout(activity)
        assertEquals(SourceSearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavHome).isSelected)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(search.hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun searchAndTypeFiltersAreLocalAndLegacySectionKeysRestoreDiscover() {
        val home = screen(); val activity = home.get()
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        val query = activity.findViewById<EditText>(R.id.catalogQuery)
        query.setText("Aurora"); layout(activity)
        assertEquals(1, list(activity, R.id.catalogGrid).adapter!!.itemCount)
        assertTrue(query.hasFocus())
        activity.findViewById<View>(R.id.catalogNavSeries).performClick(); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogEmpty).visibility)
        activity.findViewById<View>(R.id.catalogNavMovies).performClick(); layout(activity)
        assertEquals(1, list(activity, R.id.catalogGrid).adapter!!.itemCount)
        query.setText(""); layout(activity)
        assertEquals(6, list(activity, R.id.catalogGrid).adapter!!.itemCount)
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = screen(state)
        assertTrue(recreated.get().findViewById<View>(R.id.catalogNavDiscover).isSelected)
        assertTrue(recreated.get().findViewById<View>(R.id.catalogNavMovies).isSelected)
        recreated.get().onBackPressedDispatcher.onBackPressed(); layout(recreated.get())
        assertTrue(recreated.get().findViewById<View>(R.id.catalogNavHome).isSelected)
        recreated.pause().stop().destroy()
        for (type in listOf(CatalogType.MOVIE, CatalogType.SERIES)) {
            val legacy = screen(Bundle().apply { putString("catalog.activeSection", if (type == CatalogType.MOVIE) "movies" else "series") })
            assertTrue(legacy.get().findViewById<View>(R.id.catalogNavDiscover).isSelected)
            assertEquals(6, list(legacy.get(), R.id.catalogGrid).adapter!!.itemCount)
            assertEquals(View.GONE, legacy.get().findViewById<View>(R.id.catalogHomeScroll).visibility)
            legacy.pause().stop().destroy()
        }
    }
    @Test fun shelfSelectionAndBothScrollAxesSurviveDetailsReturnAndRecreation() {
        val home = screen(); val activity = home.get()
        val rail = realRail(activity)
        val manager = rail.layoutManager as LinearLayoutManager
        manager.scrollToPositionWithOffset(3, -12); layout(activity)
        val card = rail.findViewHolderForAdapterPosition(3)!!.itemView
        card.requestFocus(); layout(activity)
        val vertical = activity.findViewById<ScrollView>(R.id.catalogHomeScroll).scrollY
        val first = manager.findFirstVisibleItemPosition()
        val offset = manager.findViewByPosition(first)!!.left
        val selected = card.tag
        card.performClick(); assertNotNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertEquals(selected, activity.window.decorView.findFocus()?.tag)
        assertEquals(vertical, activity.findViewById<ScrollView>(R.id.catalogHomeScroll).scrollY)
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = screen(state)
        val restored = realRail(recreated.get()).layoutManager as LinearLayoutManager
        assertEquals(selected, recreated.get().window.decorView.findFocus()?.tag)
        assertEquals(vertical, recreated.get().findViewById<ScrollView>(R.id.catalogHomeScroll).scrollY)
        assertEquals(first, restored.findFirstVisibleItemPosition())
        assertEquals(offset, restored.findViewByPosition(first)!!.left)
        recreated.pause().stop().destroy()
    }
    @Test fun favoritesErrorsEmptyAndImageCancellationRemainIndependentFromContinue() {
        ShowcaseFixture.favoriteFailure = true
        ShowcaseFixture.pendingImage = CompletableDeferred()
        val home = screen(); val activity = home.get()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogFavoritesRetry).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogContinueSection).visibility)
        ShowcaseFixture.favoriteFailure = false
        activity.findViewById<View>(R.id.catalogFavoritesRetry).performClick(); layout(activity)
        val started = ShowcaseFixture.imageStarts
        assertTrue(started > 1)
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        assertEquals(started, ShowcaseFixture.imageCancels)
        activity.findViewById<View>(R.id.catalogNavHome).performClick(); layout(activity)
        assertTrue(ShowcaseFixture.imageStarts > started)
        home.pause().stop()
        assertEquals(ShowcaseFixture.imageStarts, ShowcaseFixture.imageCancels)
        ShowcaseFixture.favorites = emptyList()
        home.restart().start().resume().visible(); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogFavoritesEmpty).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogFavoritesRail).visibility)
        home.pause().stop().destroy()
    }
    @Test fun staleFavoritesCannotReplaceReturnDataOrStealHeaderFocusAndSourcesNeverAutoload() {
        val old = CompletableDeferred<List<ArchiveEntry>>()
        ShowcaseFixture.pendingFavorites = old
        val home = screen(); val activity = home.get()
        home.pause().stop()
        ShowcaseFixture.pendingFavorites = null
        ShowcaseFixture.favorites = listOf(ArchiveEntry("new", "New favorite", null))
        home.restart().start().resume().visible(); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavSearch).requestFocus())
        activity.onUserInteraction()
        old.complete(listOf(ArchiveEntry("old", "Old favorite", null)))
        layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavSearch).hasFocus())
        assertEquals("new", list(activity, R.id.catalogFavoritesRail).findViewHolderForAdapterPosition(0)!!.itemView.tag)
        activity.findViewById<View>(R.id.catalogNavSources).apply { requestFocus(); performClick(); performClick() }
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavSources).hasFocus())
        home.pause().stop().destroy()
    }
    @Test fun touchSearchLaunchesRealSourceSearchAndLateFavoritesDoNotLaunchAgain() {
        val pending = CompletableDeferred<List<ArchiveEntry>>()
        ShowcaseFixture.pendingFavorites = pending
        val home = screen(touch = true); val activity = home.get()
        val search = activity.findViewById<View>(R.id.catalogNavSearch)
        val time = android.os.SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            MotionEvent.obtain(time, time + 10, action, search.width / 2f, search.height / 2f, 0).also {
                assertTrue(search.dispatchTouchEvent(it)); it.recycle()
            }
        }
        layout(activity)
        assertTrue(activity.window.decorView.isInTouchMode)
        assertEquals(SourceSearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        pending.complete(listOf(ArchiveEntry("touch-favorite", "Touch result", null)))
        layout(activity)
        assertTrue(activity.window.decorView.isInTouchMode)
        assertFalse(activity.findViewById<View>(R.id.catalogFeatureDetails).hasFocus())
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().destroy()
    }

    private fun screen(state: Bundle? = null, touch: Boolean = false): org.robolectric.android.controller.ActivityController<ShowcaseFixture> {
        // Native graphics deliberately defaults each window to touch mode. Remote tests must state their input mode.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(touch)
        val controller = Robolectric.buildActivity(ShowcaseFixture::class.java).create(state).start().resume().visible()
        layout(controller.get())
        assertEquals("Fixture input mode must match the scenario", touch, controller.get().window.decorView.isInTouchMode)
        assertTrue("Fixture requires a focused window", controller.get().window.decorView.hasWindowFocus())
        return controller
    }
    private fun realRail(activity: Activity) = (activity.findViewById<LinearLayout>(R.id.catalogSourceShelves).getChildAt(0) as LinearLayout).getChildAt(3) as RecyclerView
    private fun list(activity: Activity, id: Int) = activity.findViewById<RecyclerView>(id)
    private fun layout(activity: Activity) {
        val decor = activity.window.decorView
        val root = ReflectionHelpers.callInstanceMethod<Any>(decor, "getViewRootImpl")
        Shadow.extract<ShadowViewRootImpl>(root).callWindowFocusChanged(true)
        val config = activity.resources.configuration
        repeat(4) { decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY)); decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp); shadowOf(Looper.getMainLooper()).idle() }
    }
    private fun key(activity: Activity, code: Int) {
        val root = ReflectionHelpers.callInstanceMethod<Any>(activity.window.decorView, "getViewRootImpl")
        val time = android.os.SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val event = KeyEvent(time, time, action, code, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, android.view.InputDevice.SOURCE_DPAD)
            ReflectionHelpers.callInstanceMethod<Unit>(root, "dispatchInputEvent", ClassParameter.from(InputEvent::class.java, event))
        }
        shadowOf(Looper.getMainLooper()).idle()
    }


}

class ShowcaseFixture : LocalCatalogHomeFixture() {
    override fun readHomeSources() = listOf(com.yourname.app.data.catalog.HomeSource("fixture", "https://example.org/videos.m3u", com.yourname.app.data.catalog.HomeProvider.M3U))
    override suspend fun loadHomeSource(source: com.yourname.app.data.catalog.HomeSource) = (0..9).map {
        com.yourname.app.data.catalog.HomeSourceItem("video$it", "Real source title $it", null, "https://example.org/video$it.mp4", com.yourname.app.data.catalog.SourceContentIdentity.pending(com.yourname.app.data.catalog.ContentProvider.M3U))
    }
    override suspend fun loadHomeSourceThumbnail(url: String, tilvids: Boolean): Bitmap? = null
    override suspend fun loadContinueItems() = continuing
    override suspend fun loadHomeFavorites(): List<ArchiveEntry> {
        if (favoriteFailure) error("local favorites read failure")
        return pendingFavorites?.let { withContext(NonCancellable) { it.await() } } ?: favorites
    }
    override suspend fun loadContinueThumbnail(identifier: String): Bitmap? {
        imageStarts++
        val pending = pendingImage
        return if (pending == null) Bitmap.createBitmap(8, 12, Bitmap.Config.ARGB_8888)
        else try { pending.await() } finally { imageCancels++ }
    }
    companion object {
        var continuing = emptyList<ArchiveEntry>()
        var favorites = emptyList<ArchiveEntry>()
        var favoriteFailure = false
        var pendingFavorites: CompletableDeferred<List<ArchiveEntry>>? = null
        var pendingImage: CompletableDeferred<Bitmap?>? = null
        var imageStarts = 0; var imageCancels = 0
    }
}
