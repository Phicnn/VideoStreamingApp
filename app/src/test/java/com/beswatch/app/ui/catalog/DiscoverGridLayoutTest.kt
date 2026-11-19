package com.beswatch.app.ui.catalog

import android.os.Looper
import android.graphics.Rect
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.HorizontalScrollView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class DiscoverGridLayoutTest {
    @Before fun reset() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        LocalCatalogHomeFixture.sources = emptyList()
        LocalCatalogHomeFixture.contents = emptyList()
        LocalCatalogHomeFixture.favorites = emptyList()
    }

    @Test fun railReflowChangesColumnsWithoutRebindingOrLosingThePosterAnchor() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        openDiscover(activity, 960, 540)
        val cards = grid(activity)
        val manager = cards.layoutManager as GridLayoutManager
        val genre = activity.findViewById<ViewGroup>(R.id.catalogGenreChips).findViewWithTag<View>("genre:28")
        assertTrue(genre.requestFocus())
        genre.performClick()
        layout(activity, 960, 540)
        assertTrue(genre.isSelected)
        assertColumns(activity, 132, 12, expected = 6)

        manager.scrollToPositionWithOffset(12, 0)
        layout(activity, 960, 540)
        val focused = requireNotNull(manager.findViewByPosition(12))
        assertTrue(focused.requestFocus())
        layout(activity, 960, 540)
        val position = cards.getChildAdapterPosition(focused)
        val offset = manager.getDecoratedTop(focused)
        val requests = activity.movieRequests.toList()
        val adapter = cards.adapter

        val navigation = activity.findViewById<View>(R.id.catalogNavDiscover)
        assertTrue(navigation.requestFocus())
        layout(activity, 960, 540)
        assertColumns(activity, 132, 12, expected = 5)
        assertTrue(navigation.hasFocus())
        assertSame(adapter, cards.adapter)
        val anchored = requireNotNull(manager.findViewByPosition(position))
        assertEquals(offset, manager.getDecoratedTop(anchored))
        assertEquals(requests, activity.movieRequests)
        assertTrue(genre.isSelected)

        assertTrue(anchored.requestFocus())
        layout(activity, 960, 540)
        assertColumns(activity, 132, 12, expected = 6)
        assertEquals(position, cards.getChildAdapterPosition(cards.findFocus()))
        assertEquals(offset, manager.getDecoratedTop(cards.findFocus()))
        assertSame(adapter, cards.adapter)
        assertEquals(requests, activity.movieRequests)
        assertTrue(genre.isSelected)
        controller.pause().stop().destroy()
    }

    @Test fun filtersAndTwoLinePosterSlotsHaveStableGeometry() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        openDiscover(activity, 960, 540)
        val heading = activity.findViewById<View>(R.id.catalogHeading)
        val types = activity.findViewById<ViewGroup>(R.id.catalogSectionFilters)
        val genres = activity.findViewById<ViewGroup>(R.id.catalogGenreRow)
        val chips = activity.findViewById<ViewGroup>(R.id.catalogGenreChips)
        val cards = grid(activity)
        assertEquals(activity.getString(R.string.catalog_demo_all), (types.getChildAt(0) as TextView).text.toString())
        assertEquals(activity.getString(R.string.catalog_tmdb_genre_all), (chips.getChildAt(0) as TextView).text.toString())
        assertEquals(12, types.top - heading.bottom)
        assertEquals(8, genres.top - types.bottom)
        assertEquals(16, windowPosition(cards)[1] - windowPosition(chips.getChildAt(0))[1] - chips.getChildAt(0).height)
        assertEquals(40, types.getChildAt(0).height)
        assertEquals(types.getChildAt(0).height, chips.getChildAt(0).height)
        val first = requireNotNull(cards.findViewHolderForAdapterPosition(0)).itemView
        val second = requireNotNull(cards.findViewHolderForAdapterPosition(1)).itemView
        val firstTitle = first.findViewById<TextView>(R.id.myListTitle)
        val secondTitle = second.findViewById<TextView>(R.id.myListTitle)
        val poster = first.findViewById<View>(R.id.myListImage)
        assertEquals(1.5, poster.height.toDouble() / poster.width, 0.01)
        assertEquals(2, firstTitle.maxLines)
        assertEquals(TextUtils.TruncateAt.END, secondTitle.ellipsize)
        assertEquals(firstTitle.height, secondTitle.height)
        assertEquals(first.bottom, second.bottom)
        controller.pause().stop().destroy()
    }

    @Test fun tmdbBrowseDestinationsShareChipStyleSpacingAndPosterAlignment() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        activity.includeSeriesInResults = true
        openDiscover(activity, 960, 540)
        val types = activity.findViewById<ViewGroup>(R.id.catalogSectionFilters)
        val type = types.getChildAt(0) as TextView
        val chipStyle = listOf(type.textSize, type.typeface, type.letterSpacing, type.paddingStart)
        for (destination in listOf(R.id.catalogNavDiscover, R.id.catalogRailMovies, R.id.catalogRailSeries)) {
            val discover = destination == R.id.catalogNavDiscover
            if (!discover) {
                activity.findViewById<View>(destination).performClick()
                layout(activity, 960, 540)
            }
            val heading = activity.findViewById<View>(R.id.catalogHeading)
            val genreRow = activity.findViewById<View>(R.id.catalogGenreRow)
            val chips = activity.findViewById<ViewGroup>(R.id.catalogGenreChips)
            val genre = chips.getChildAt(0) as TextView
            assertTrue(genre.requestFocus())
            layout(activity, 960, 540)
            val cards = grid(activity)
            val first = requireNotNull(cards.findViewHolderForAdapterPosition(0)).itemView
            val second = requireNotNull(cards.findViewHolderForAdapterPosition(1)).itemView
            assertEquals(discover, types.isShown)
            assertEquals(12, (if (discover) types else genreRow).top - heading.bottom)
            assertEquals(16, windowPosition(cards)[1] - windowPosition(genre)[1] - genre.height)
            assertEquals(40, genre.height)
            assertEquals(chipStyle, listOf(genre.textSize, genre.typeface, genre.letterSpacing, genre.paddingStart))
            assertEquals(8, chips.getChildAt(1).left - genre.right)
            assertEquals(windowPosition(heading)[0], windowPosition(genre)[0])
            assertEquals(windowPosition(heading)[0], windowPosition(first)[0])
            assertEquals(if (discover) 12 else 16, second.left - first.right)
            if (discover) {
                assertEquals(windowPosition(heading)[0], windowPosition(type)[0])
                assertEquals(8, types.getChildAt(1).left - type.right)
            }
        }
        val scroll = activity.findViewById<HorizontalScrollView>(R.id.catalogGenreScroll)
        scroll.isSmoothScrollingEnabled = false
        val long = requireNotNull(scroll.findViewWithTag<TextView>("genre:878"))
        assertTrue(long.requestFocus())
        layout(activity, 960, 540)
        val visible = Rect()
        assertTrue(long.getGlobalVisibleRect(visible))
        assertEquals(long.width, visible.width())
        assertEquals(1, long.lineCount)
        assertEquals(0, long.layout.getEllipsisCount(0))
        controller.pause().stop().destroy()
    }

    @Test fun scrollArrowHasASeparateSlotAndYieldsFocusAtTheEndOfTheLastPage() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        openDiscover(activity, 960, 540)
        val cards = grid(activity)
        val arrow = activity.findViewById<View>(R.id.catalogMore)
        assertTrue(arrow.isShown && cards.canScrollVertically(1))
        assertEquals(activity.getString(R.string.catalog_scroll_down), arrow.contentDescription.toString())
        assertTrue(cards.bottom <= arrow.top)
        assertTrue(arrow.requestFocus())
        cards.scrollToPosition(cards.adapter!!.itemCount - 1)
        layout(activity, 960, 540)
        assertFalse(cards.canScrollVertically(1))
        assertFalse(arrow.isShown)
        assertTrue(cards.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w1920dp-h1080dp-television-xhdpi")
    fun highDensityTvUsesLogicalDpAcrossTheLargeViewport() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        assertEquals(2f, activity.resources.displayMetrics.density)
        openDiscover(activity, 3840, 2160)
        assertColumns(activity, 132, 12, expected = 12)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneKeepsTwoReadableColumnsAndHorizontalGenreScrolling() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        openDiscover(activity, 360, 800)
        assertColumns(activity, 124, 10, expected = 2)
        val types = activity.findViewById<ViewGroup>(R.id.catalogSectionFilters)
        val genres = activity.findViewById<ViewGroup>(R.id.catalogGenreChips)
        assertEquals(40, types.getChildAt(0).height)
        assertEquals(40, genres.getChildAt(0).height)
        assertTrue(activity.findViewById<View>(R.id.catalogGenreScroll).canScrollHorizontally(1))
        assertTrue(activity.findViewById<View>(R.id.catalogNavigation).isShown)
        controller.pause().stop().destroy()
    }

    private fun openDiscover(activity: Fixture, width: Int, height: Int) {
        layout(activity, width, height)
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick()
        layout(activity, width, height)
        assertTrue(activity.findViewById<View>(R.id.catalogFilterAll).requestFocus())
        layout(activity, width, height)
        assertTrue(grid(activity).isShown)
    }

    private fun grid(activity: Fixture) = activity.findViewById<RecyclerView>(R.id.catalogGrid)

    private fun windowPosition(view: View): IntArray = IntArray(2).also(view::getLocationInWindow)

    private fun assertColumns(activity: Fixture, minimumDp: Int, gapDp: Int, expected: Int) {
        val list = grid(activity)
        val density = activity.resources.displayMetrics.density
        val viewport = list.width - list.paddingStart - list.paddingEnd
        val slot = (minimumDp * density).toInt() + (gapDp * density).toInt()
        val measured = (viewport / slot).coerceAtLeast(1)
        assertEquals("Measured viewport ${viewport}px at ${density}x", expected, measured)
        assertEquals(expected, (list.layoutManager as GridLayoutManager).spanCount)
    }

    private fun layout(activity: Fixture, width: Int, height: Int) {
        val decor = activity.window.decorView
        repeat(7) {
            shadowOf(Looper.getMainLooper()).idle()
            decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, width, height)
        }
    }

    class Fixture : LocalCatalogHomeFixture() {
        override val tmdbHomeEnabled = true
        var includeSeriesInResults = false
        val movieRequests = mutableListOf<Pair<Int, Int?>>()
        override suspend fun loadTmdbPopular() = TmdbCatalogPage(1, 1, 0, emptyList())
        override suspend fun loadTmdbTrending() = TmdbCatalogPage(1, 1, 0, emptyList())
        override suspend fun loadTmdbSeriesPopular() = TmdbSeriesPage(1, 1, 0, emptyList())
        override suspend fun loadTmdbSeriesSectionPage(page: Int, genreId: Int?): TmdbSeriesPage {
            val results = if (includeSeriesInResults) (1..20).map { id ->
                TmdbCatalogSeries(id, "Dizi $id", "Dizi $id", "2025", null, null, null, 0.0, 0, emptyList())
            } else emptyList()
            return TmdbSeriesPage(page, 1, results.size, results)
        }
        override suspend fun loadTmdbMovieSectionPage(page: Int, genreId: Int?): TmdbCatalogPage {
            movieRequests += page to genreId
            val results = (1..40).map { id ->
                val name = if (id == 2) "A title that needs more than two lines ".repeat(4) else "Film $id"
                TmdbCatalogMovie(id, name, name, "2025", null, null, null, 0.0, 0, emptyList())
            }
            return TmdbCatalogPage(page, 1, results.size, results)
        }
    }
}
