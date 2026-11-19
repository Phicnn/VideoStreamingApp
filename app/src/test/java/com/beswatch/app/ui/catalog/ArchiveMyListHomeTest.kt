package com.beswatch.app.ui.catalog

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ImageView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.library.TmdbFavorite
import com.beswatch.app.data.library.TmdbSeriesFavorite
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
class ArchiveMyListHomeTest {
    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun bothMyListSurfacesLoadStoredMoviePosterAndRecoverSeriesById() {
        val home = Robolectric.buildActivity(FavoritePosterFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        assertFavoriteImages(activity.findViewById(R.id.catalogFavoritesRail))

        activity.findViewById<View>(R.id.catalogNavMyList).performClick()
        layout(activity)
        assertFavoriteImages(activity.findViewById(R.id.catalogMyListGrid))
        assertTrue(activity.posterRequests.contains("https://image.tmdb.org/t/p/w500/movie.jpg"))
        assertTrue(activity.posterRequests.contains("https://image.tmdb.org/t/p/w500/series.jpg"))
        assertTrue(activity.metadataRequests.isNotEmpty())
        assertTrue(activity.metadataRequests.all { it == (null to 52) || it == (63 to null) })
        home.pause().stop().destroy()
    }

    private fun assertFavoriteImages(rail: RecyclerView) {
        fun imageAt(position: Int) = requireNotNull(rail.findViewHolderForAdapterPosition(position))
            .itemView.findViewById<ImageView>(R.id.myListImage)
        assertTrue(imageAt(0).drawable is BitmapDrawable)
        assertTrue(imageAt(1).drawable is BitmapDrawable)
        assertFalse(imageAt(2).drawable is BitmapDrawable)
        val fallbackCard = requireNotNull(rail.findViewHolderForAdapterPosition(2)).itemView
        assertEquals("Z — A long title that remains available to accessibility", fallbackCard.contentDescription)
    }

    class FavoritePosterFixture : CatalogHomeActivity() {
        override val tmdbHomeEnabled get() = true
        val metadataRequests = mutableListOf<Pair<Int?, Int?>>()
        val posterRequests = mutableListOf<String>()
        override fun readHomeSources() = emptyList<com.beswatch.app.data.catalog.HomeSource>()
        override fun createCatalogIndexStore(): com.beswatch.app.data.catalog.CatalogIndexStore? = null
        override suspend fun loadContinueItems() = emptyList<ArchiveEntry>()
        override suspend fun loadHomeFavorites() = emptyList<ArchiveEntry>()
        override suspend fun loadHomeTmdbFavorites() = listOf(
            TmdbFavorite(41, "A — Movie", "/movie.jpg"),
            TmdbFavorite(63, "Z — A long title that remains available to accessibility", null),
        )
        override suspend fun loadHomeTmdbSeriesFavorites() = listOf(TmdbSeriesFavorite(52, "S — Series", null))
        override suspend fun loadTmdbPopular() = com.beswatch.app.data.tmdb.TmdbCatalogPage(1, 1, 0, emptyList())
        override suspend fun loadTmdbTrending() = loadTmdbPopular()
        override suspend fun loadTmdbSeriesPopular() = com.beswatch.app.data.tmdb.TmdbSeriesPage(1, 1, 0, emptyList())
        override suspend fun loadFavoritePosterMetadata(movieId: Int?, seriesId: Int?): String? {
            metadataRequests += movieId to seriesId
            return if (seriesId == 52) "/series.jpg" else null
        }
        override suspend fun loadFavoritePosterUrl(url: String): Bitmap {
            posterRequests += url
            return Bitmap.createBitmap(8, 12, Bitmap.Config.ARGB_8888)
        }
    }

    @Before fun reset() {
        LocalCatalogHomeFixture.sources = emptyList()
        LocalCatalogHomeFixture.contents = emptyList()
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Film One", null))
    }

    @Test fun compactNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun expandedNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()
    @Test @Config(qualifiers = "w500dp-h900dp-television-mdpi")
    fun compactTvNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()
    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun expandedTvNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()

    @Test fun listNavigationPreservesGridOffsetAndSurvivesRecreation() {
        LocalCatalogHomeFixture.favorites = (0 until 12).map { index ->
            ArchiveEntry("film$index", "Film $index", "202$index")
        }
        val home = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        val navButton = activity.findViewById<Button>(R.id.catalogNavMyList)
        navButton.requestFocus(); layout(activity)
        navButton.performClick(); layout(activity)

        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertTrue(grid.isShown)
        assertEquals(12, grid.adapter!!.itemCount)
        val manager = grid.layoutManager as GridLayoutManager
        manager.scrollToPositionWithOffset(8, -24)
        layout(activity)
        val position = manager.findFirstVisibleItemPosition()
        val offset = manager.findViewByPosition(position)!!.top
        navButton.requestFocus(); layout(activity)

        home.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogMyList).isShown)
        assertEquals(position, manager.findFirstVisibleItemPosition())
        assertEquals(offset, manager.findViewByPosition(position)!!.top)
        assertTrue(navButton.hasFocus())

        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java)
            .create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        val nav = recreated.get().findViewById<Button>(R.id.catalogNavMyList)
        assertTrue(nav.hasFocus())

        // The embedded list must reload its favourites after process-style recreation and remain usable.
        nav.performClick(); layout(recreated.get())
        val reopened = recreated.get().findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertTrue(recreated.get().findViewById<View>(R.id.catalogMyList).isShown)
        assertEquals(12, reopened.adapter!!.itemCount)
        recreated.pause().stop().destroy()
    }

    private fun verifyNavigation() {
        val home = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        val button = activity.findViewById<Button>(R.id.catalogNavMyList)
        button.requestFocus()
        layout(activity)
        assertEquals(activity.getString(R.string.archive_my_list), button.text.toString())
        assertTrue(button.width >= 48 && button.height >= 48 && button.getGlobalVisibleRect(Rect()))
        button.requestFocus()
        button.performClick()
        layout(activity)

        assertNull(shadowOf(activity).nextStartedActivity)
        val myList = activity.findViewById<View>(R.id.catalogMyList)
        assertTrue(myList.isShown)
        assertTrue(button.isSelected)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertEquals(1, grid.adapter!!.itemCount)

        home.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertTrue(myList.isShown)
        assertTrue(button.hasFocus() || grid.hasFocus() || grid.findFocus() != null)

        activity.onBackPressedDispatcher.onBackPressed()
        layout(activity)
        assertFalse(myList.isShown)
        assertTrue(activity.findViewById<View>(R.id.catalogHomeScroll).isShown)
        assertTrue(button.hasFocus())
        home.pause().stop().destroy()
    }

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
