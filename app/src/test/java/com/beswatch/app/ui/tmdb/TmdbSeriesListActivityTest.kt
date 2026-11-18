package com.beswatch.app.ui.tmdb

import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TmdbSeriesListActivityTest {
    private fun series(id: Int, name: String = "Dizi $id") = TmdbCatalogSeries(
        id = id,
        name = name,
        originalName = name,
        firstAirYear = "2024",
        overview = null,
        posterUrl = null,
        backdropUrl = null,
        rating = 7.0,
        voteCount = 10,
        genreIds = emptyList(),
    )

    private fun screen(): Pair<org.robolectric.android.controller.ActivityController<Fixture>, Fixture> {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        layout(controller.get())
        return controller to controller.get()
    }

    private fun layout(activity: Fixture) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun idle(activity: Fixture) {
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
    }

    @Before fun reset() {
        Fixture.pages.clear()
        Fixture.calls.clear()
        Fixture.failure = null
    }

    @Test fun popularListRendersAndRoutesToSeriesDetails() {
        Fixture.pages["POPULAR:1"] = TmdbSeriesPage(1, 1, 1, listOf(series(41)))
        val (controller, activity) = screen()
        assertEquals(listOf("POPULAR:1"), Fixture.calls)
        val grid = activity.findViewById<RecyclerView>(R.id.tmdbListGrid)
        assertEquals(1, grid.adapter!!.itemCount)
        grid.findViewHolderForAdapterPosition(0)!!.itemView.performClick()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesDetailsActivity::class.java.name, started.component?.className)
        assertEquals(41, started.getIntExtra(TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))
        controller.pause().stop().destroy()
    }

    @Test fun modeButtonsSwitchBetweenPopularTrendingAndDiscover() {
        Fixture.pages["POPULAR:1"] = TmdbSeriesPage(1, 1, 1, listOf(series(1)))
        Fixture.pages["TRENDING:1"] = TmdbSeriesPage(1, 1, 1, listOf(series(2)))
        Fixture.pages["DISCOVER:1"] = TmdbSeriesPage(1, 1, 1, listOf(series(3)))
        val (controller, activity) = screen()
        activity.findViewById<Button>(R.id.tmdbListTrending).performClick(); idle(activity)
        assertEquals("TRENDING", Fixture.lastMode)
        assertTrue(activity.findViewById<Button>(R.id.tmdbListTrending).isSelected)
        activity.findViewById<Button>(R.id.tmdbListDiscover).performClick(); idle(activity)
        assertEquals("DISCOVER", Fixture.lastMode)
        assertTrue(activity.findViewById<Button>(R.id.tmdbListDiscover).isSelected)
        controller.pause().stop().destroy()
    }

    @Test fun moreLoadsTheNextSeriesPageWithoutDuplicates() {
        Fixture.pages["POPULAR:1"] = TmdbSeriesPage(1, 2, 2, listOf(series(1), series(2)))
        Fixture.pages["POPULAR:2"] = TmdbSeriesPage(2, 2, 2, listOf(series(2), series(3)))
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbListMore).isShown)
        activity.findViewById<Button>(R.id.tmdbListMore).performClick(); idle(activity)
        assertEquals(3, activity.findViewById<RecyclerView>(R.id.tmdbListGrid).adapter!!.itemCount)
        assertEquals(listOf("POPULAR:1", "POPULAR:2"), Fixture.calls)
        assertFalse(activity.findViewById<View>(R.id.tmdbListMore).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun listErrorShowsRetryAndRetryRecovers() {
        Fixture.failure = TmdbCatalogException.Network
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbListRetry).isShown)
        assertTrue(activity.findViewById<TextView>(R.id.tmdbListStatus).text
            .contains(activity.getString(R.string.tmdb_details_network_error)))
        Fixture.failure = null
        Fixture.pages["POPULAR:1"] = TmdbSeriesPage(1, 1, 1, listOf(series(8)))
        activity.findViewById<Button>(R.id.tmdbListRetry).performClick(); idle(activity)
        assertEquals(1, activity.findViewById<RecyclerView>(R.id.tmdbListGrid).adapter!!.itemCount)
        assertFalse(activity.findViewById<View>(R.id.tmdbListRetry).isShown)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun tvListCardsTakeFocusAndBackWorks() {
        Fixture.pages["POPULAR:1"] = TmdbSeriesPage(1, 1, 1, listOf(series(9)))
        val (controller, activity) = screen()
        val card = activity.findViewById<RecyclerView>(R.id.tmdbListGrid)
            .findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.requestFocus()); layout(activity)
        assertTrue(card.hasFocus())
        activity.findViewById<View>(R.id.tmdbListBack).performClick()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    class Fixture : TmdbSeriesListActivity() {
        override suspend fun loadPage(page: Int): TmdbSeriesPage {
            val mode = currentMode().name
            lastMode = mode
            calls += "$mode:$page"
            failure?.let { throw it }
            return pages["$mode:$page"] ?: TmdbSeriesPage(page, page, 0, emptyList())
        }

        override suspend fun loadThumbnail(url: String): android.graphics.Bitmap? = null

        companion object {
            val pages = mutableMapOf<String, TmdbSeriesPage>()
            val calls = mutableListOf<String>()
            var failure: TmdbCatalogException? = null
            var lastMode = ""
        }
    }
}
