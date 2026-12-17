package com.beswatch.app.ui.catalog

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
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.ui.MainActivity
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import com.beswatch.app.ui.archive.ArchiveMyListActivity
import com.beswatch.app.ui.tmdb.TmdbSearchActivity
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
    @Before fun reset() {
        ShowcaseFixture.continuing = listOf(ArchiveEntry("resume", "Continue real title", null))
        ShowcaseFixture.favorites = (1..12).map { ArchiveEntry("favorite$it", "Real favorite $it", null) }
        ShowcaseFixture.favoriteFailure = false
        ShowcaseFixture.pendingFavorites = null
        ShowcaseFixture.pendingImage = null
        ShowcaseFixture.imageStarts = 0; ShowcaseFixture.imageCancels = 0
        ShowcaseFixture.syntheticPosters = false
    }
    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun compactTvHomeFitsThreeRowsWithRealImageBindingsAndWritesSyntheticPreview() {
        ShowcaseFixture.syntheticPosters = true
        ShowcaseFixture.continuing = (1..2).map { ArchiveEntry("resume$it", "Continue film $it", null) }
        ShowcaseFixture.favorites = (1..5).map { ArchiveEntry("favorite$it", "Saved film $it", null) }
        val progress = com.beswatch.app.data.archive.ArchiveProgressStore.get(RuntimeEnvironment.getApplication())
        progress.rememberFraction("resume1", 40, 100)
        progress.rememberFraction("resume2", 65, 100)
        val home = screen(); val activity = home.get()
        val scroll = activity.findViewById<ScrollView>(R.id.catalogHomeScroll)
        val viewport = Rect(); assertTrue(scroll.getGlobalVisibleRect(viewport))
        val continueRail = list(activity, R.id.catalogContinueRail)
        val discover = list(activity, R.id.catalogMovieRail)
        val favorites = list(activity, R.id.catalogFavoritesRail)
        val rows = listOf(continueRail, discover, favorites)
        val bounds = rows.map { row -> Rect().also { row.getGlobalVisibleRect(it) } }
        assertTrue(bounds[0].bottom <= bounds[1].top && bounds[1].bottom <= bounds[2].top)
        // Bigger Keşfet posters are deliberate: the first fold holds continue + Keşfet, My List is below.
        assertEquals(5, favorites.adapter!!.itemCount)
        for ((row, count) in listOf(continueRail to 2, discover to 6)) {
            assertEquals(count, row.adapter!!.itemCount)
            for (index in 0 until count) {
                val card = row.findViewHolderForAdapterPosition(index)!!.itemView
                val full = IntArray(2); card.getLocationOnScreen(full)
                assertTrue("Card $index in row ${row.id} must fit the first TV fold: y=${full[1]}, h=${card.height}, viewport=$viewport", full[1] >= viewport.top && full[1] + card.height <= viewport.bottom)
                assertTrue(full[0] >= viewport.left && full[0] + card.width <= viewport.right)
                assertTrue(card.width >= 48 && card.height >= 48)
                val image = card.findViewById<ImageView>(if (row === continueRail) R.id.continueThumbnail else R.id.myListImage)
                assertTrue(image.drawable is BitmapDrawable)
                if (row !== continueRail) assertTrue(image.height.toFloat() / image.width in 1.49f..1.51f)
            }
        }
        val bar = continueRail.findViewHolderForAdapterPosition(0)!!.itemView.findViewById<android.widget.ProgressBar>(R.id.continueProgress)
        assertEquals(View.VISIBLE, bar.visibility); assertEquals(400, bar.progress)
        val brand = activity.findViewById<TextView>(R.id.catalogRailBrand)
        val brandLocation = IntArray(2); brand.getLocationOnScreen(brandLocation)
        val brandVisible = Rect(); brand.getGlobalVisibleRect(brandVisible)
        println("HOME_GEOMETRY initial brand=${brandLocation.toList()} h=${brand.height} visible=$brandVisible decorScroll=${activity.window.decorView.scrollY} viewport=$viewport lastRow=${bounds.last()}")
        val first = discover.findViewHolderForAdapterPosition(0)!!.itemView
        val width = first.width; val height = first.height
        assertTrue(first.requestFocus()); layout(activity)
        assertEquals(width, first.width); assertEquals(height, first.height)
        brand.getLocationOnScreen(brandLocation); brand.getGlobalVisibleRect(brandVisible)
        println("HOME_GEOMETRY focused brand=${brandLocation.toList()} h=${brand.height} visible=$brandVisible decorScroll=${activity.window.decorView.scrollY}")
        assertTrue("Header must remain fully visible in global window coordinates: $brandVisible", brandLocation[1] >= 0 && brandVisible.height() == brand.height)
        val bitmap = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(android.graphics.Canvas(bitmap))
        val output = java.io.File("build/reports/home-compact-preview-960x540.png")
        output.parentFile!!.mkdirs()
        output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        continueRail.findViewHolderForAdapterPosition(0)!!.itemView.requestFocus()
        // Down enters each row at its first card; the "show all" buttons stay reachable by focus request.
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(discover.findViewHolderForAdapterPosition(0)!!.itemView.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(favorites.findViewHolderForAdapterPosition(0)!!.itemView.hasFocus())
        assertFalse(activity.findViewById<View>(R.id.catalogRail).hasFocus())
        assertFalse(activity.findViewById<View>(R.id.catalogRail).hasFocus())
        val all = activity.findViewById<View>(R.id.catalogDiscoverAll)
        assertTrue(all.width >= 48 && all.height >= 48)
        all.requestFocus(); all.performClick(); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogDiscover).visibility)
        activity.onBackPressedDispatcher.onBackPressed(); layout(activity)
        assertTrue(all.hasFocus())
        home.pause().stop().destroy()
    }
    @Test fun phone320HasSixBottomDestinationsIncludingSearchAndCompactHonestFeature() = verifyGeometry(false, false)
    @Test @Config(qualifiers = "w600dp-h900dp-mdpi")
    fun tabletHasSixLeftDestinationsIncludingSearchAndUsablePortraitShelf() = verifyGeometry(true, false)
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
    fun wideTelevisionUsesSameSixDestinations() = verifyGeometry(true, true)

    @Test @Config(qualifiers = "w1280dp-h720dp-television-mdpi")
    fun coldTvFocusStartsInContentAndOnlyLeftEntersTheRail() {
        val home = screen(); val activity = home.get()
        val rail = activity.findViewById<View>(R.id.catalogRail)
        assertNotNull(activity.window.decorView.findFocus())
        assertFalse(rail.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_UP)
        assertFalse(rail.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        assertFalse(rail.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue(rail.hasFocus())
        home.pause().stop().destroy()
    }

    private fun verifyGeometry(rail: Boolean, television: Boolean) {
        val home = screen(); val activity = home.get()
        val nav = activity.findViewById<LinearLayout>(R.id.catalogNavigation)
        assertEquals(if (rail) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL, nav.orientation)
        assertEquals(if (rail) 8 else 6, nav.childCount)
        val destinations = listOf(
            listOf(R.id.catalogNavHome, R.id.catalogNavDiscover),
            if (rail) listOf(R.id.catalogRailMovies, R.id.catalogRailSeries, R.id.catalogNavAnime)
            else listOf(R.id.catalogNavAnime),
            listOf(R.id.catalogNavMyList, R.id.catalogNavSources, R.id.catalogNavSearch),
        ).flatten()
        for (id in destinations) {
            val button = activity.findViewById<Button>(id)
            if (rail) {
                assertTrue("Scrollable rail destination must accept focus", button.requestFocus())
                layout(activity)
            }
            assertTrue(button.getGlobalVisibleRect(Rect()))
            assertTrue(button.width >= 48 && button.height >= 48)
            assertTrue(button.contentDescription.isNotBlank())
            if (television) {
                assertTrue("Remote navigation target must accept focus", button.requestFocus())
                assertEquals(button.contentDescription, button.text)
            }
        }
        if (television) {
            val railView = activity.findViewById<View>(R.id.catalogRail)
            // The nav loop above leaves the rail focused; move focus to content so the strip collapses.
            activity.findViewById<View>(R.id.catalogContinueRail).requestFocus()
            layout(activity)
            // The rail is an icon strip until it takes focus, then it expands with labels and the brand.
            assertEquals(64, railView.width)
            activity.findViewById<View>(R.id.catalogNavHome).requestFocus()
            layout(activity)
            assertEquals(176, railView.width)
        }
        // Home is content-first; the source feature card is no longer shown.
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogFeature).visibility)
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
        assertEquals("favorite1", favorite.getStringExtra("com.beswatch.app.archive.IDENTIFIER"))
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertEquals("favorite1", activity.window.decorView.findFocus()?.tag)
        activity.findViewById<View>(R.id.catalogFavoritesAll).apply { requestFocus(); performClick(); performClick() }
        // Listem now opens inside the catalogue instead of a separate activity.
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogDiscover).visibility)
        activity.onBackPressedDispatcher.onBackPressed(); layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogHomeScroll).visibility)
        home.pause().stop().destroy()
    }
    @Test fun searchIconOpensRealSourceSearchOnceAndReturnsFocus() {
        val home = screen(); val activity = home.get()
        val search = activity.findViewById<View>(R.id.catalogNavSearch)
        assertTrue(search.requestFocus())
        search.performClick(); search.performClick(); layout(activity)
        assertEquals(TmdbSearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavHome).isSelected)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(search.hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun listRowAndVerticalScrollSurviveRecreation() {
        val home = screen(); val activity = home.get()
        repeat(3) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); layout(activity) }
        val rail = list(activity, R.id.catalogFavoritesRail)
        assertTrue("the Listem row must be visible", rail.visibility == View.VISIBLE)
        val manager = rail.layoutManager as LinearLayoutManager
        manager.scrollToPositionWithOffset(2, -16); layout(activity)
        val vertical = activity.findViewById<ScrollView>(R.id.catalogHomeScroll).scrollY
        val first = manager.findFirstVisibleItemPosition()
        val offset = manager.findViewByPosition(first)!!.left
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = screen(state)
        val restored = list(recreated.get(), R.id.catalogFavoritesRail).layoutManager as LinearLayoutManager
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
        assertEquals(com.beswatch.app.ui.UnifiedSourcesActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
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
        assertEquals(TmdbSearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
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
    @Test fun firstDownAfterTouchingMoreStaysInTheCatalogueRows() {
        val home = screen(touch = true); val activity = home.get()
        val more = activity.findViewById<View>(R.id.catalogMore)
        more.visibility = View.VISIBLE
        assertTrue(more.requestFocusFromTouch()); layout(activity)
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN); layout(activity)
        val focused = activity.window.decorView.findFocus()
        assertNotNull("Down must leave a focused node", focused)
        assertNotSame(activity.findViewById<View>(R.id.catalogNavHome), focused)
        val firstFavorite = list(activity, R.id.catalogFavoritesRail).findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue("Down from More lands in the Listem row, not the navigation rail",
            focused === firstFavorite || firstFavorite.hasFocus())
        home.pause().stop().destroy()
    }

}

class ShowcaseFixture : LocalCatalogHomeFixture() {
    override fun readHomeSources() = listOf(com.beswatch.app.data.catalog.HomeSource("fixture", "https://example.org/videos.m3u", com.beswatch.app.data.catalog.HomeProvider.M3U))
    override suspend fun loadHomeSource(source: com.beswatch.app.data.catalog.HomeSource) = (0 until if (syntheticPosters) 6 else 10).map {
        com.beswatch.app.data.catalog.HomeSourceItem("video$it", if (syntheticPosters) "Discover film ${it + 1}" else "Real source title $it", if (syntheticPosters) "https://example.org/poster$it.jpg" else null, "https://example.org/video$it.mp4", com.beswatch.app.data.catalog.SourceContentIdentity.pending(com.beswatch.app.data.catalog.ContentProvider.M3U))
    }
    override suspend fun loadHomeSourceThumbnail(url: String, tilvids: Boolean): Bitmap? = if (syntheticPosters) syntheticPoster(url) else null
    override suspend fun loadContinueItems() = continuing
    override suspend fun loadHomeFavorites(): List<ArchiveEntry> {
        if (favoriteFailure) error("local favorites read failure")
        return pendingFavorites?.let { withContext(NonCancellable) { it.await() } } ?: favorites
    }
    override suspend fun loadContinueThumbnail(identifier: String): Bitmap? {
        imageStarts++
        val pending = pendingImage
        return if (pending == null) { if (syntheticPosters) syntheticPoster(identifier) else Bitmap.createBitmap(8, 12, Bitmap.Config.ARGB_8888) }
        else try { pending.await() } finally { imageCancels++ }
    }
    override suspend fun loadFavoriteThumbnail(identifier: String, storedPoster: String?): Bitmap? =
        loadContinueThumbnail(identifier)
    companion object {
        var syntheticPosters = false
        private fun syntheticPoster(id: String): Bitmap {
            val bitmap = Bitmap.createBitmap(160, 240, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            val colors = intArrayOf(0xff324e69.toInt(), 0xff685535.toInt(), 0xff54436b.toInt(), 0xff30655a.toInt(), 0xff714747.toInt())
            canvas.drawColor(colors[(id.hashCode() and Int.MAX_VALUE) % colors.size])
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 16f }
            canvas.drawText("SYNTHETIC", 12f, 78f, paint)
            canvas.drawText("TEST IMAGE", 12f, 104f, paint)
            canvas.drawRect(12f, 132f, 148f, 138f, paint)
            return bitmap
        }
        var continuing = emptyList<ArchiveEntry>()
        var favorites = emptyList<ArchiveEntry>()
        var favoriteFailure = false
        var pendingFavorites: CompletableDeferred<List<ArchiveEntry>>? = null
        var pendingImage: CompletableDeferred<Bitmap?>? = null
        var imageStarts = 0; var imageCancels = 0
    }
}

