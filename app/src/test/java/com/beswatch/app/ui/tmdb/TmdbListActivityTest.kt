package com.beswatch.app.ui.tmdb

import android.os.Looper
import android.view.View
import android.widget.Button
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class TmdbListActivityTest {
    private fun movie(id: Int) = TmdbCatalogMovie(
        id = id,
        title = "Film $id",
        originalTitle = "Film $id",
        year = "2024",
        overview = null,
        posterUrl = null,
        backdropUrl = null,
        rating = 7.0,
        voteCount = 10,
        genreIds = emptyList(),
    )

    private fun page(page: Int, vararg ids: Int) = TmdbCatalogPage(
        page,
        if (page == 1) 2 else 2,
        ids.size,
        ids.map(::movie),
    )

    private fun screen(): Pair<org.robolectric.android.controller.ActivityController<Fixture>, Fixture> {
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            TmdbListActivity.intent(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext,
                TmdbListActivity.MODE_POPULAR,
            ),
        ).setup().visible()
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

    @Before fun reset() {
        Fixture.pages.clear()
        Fixture.failure = null
        Fixture.calls.clear()
        Fixture.pages[1] = page(1, 1, 2)
        Fixture.pages[2] = page(2, 3)
    }

    @Test fun popularListLoadsAndPagesOnceThenOpensDetail() {
        val (controller, activity) = screen()
        val grid = activity.findViewById<RecyclerView>(R.id.tmdbListGrid)
        assertEquals(2, grid.adapter!!.itemCount)
        val more = activity.findViewById<Button>(R.id.tmdbListMore)
        assertTrue(more.isShown)
        more.performClick(); idle(activity)
        assertEquals(listOf(1, 2), Fixture.calls)
        assertEquals(3, grid.adapter!!.itemCount)
        assertFalse(more.isShown)

        val card = requireNotNull(grid.findViewHolderForAdapterPosition(0)).itemView
        card.performClick(); idle(activity)
        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(TmdbMovieDetailsActivity::class.java.name, started.component?.className)
        assertEquals(1, started.getIntExtra(TmdbMovieDetailsActivity.EXTRA_TMDB_ID, 0))
        controller.pause().stop().destroy()
    }

    @Test fun emptyListShowsAnEmptyStateWithoutMore() {
        Fixture.pages[1] = TmdbCatalogPage(1, 1, 0, emptyList())
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbListStatus).isShown)
        assertEquals(activity.getString(R.string.tmdb_search_empty), activity.findViewById<android.widget.TextView>(R.id.tmdbListStatus).text.toString())
        assertFalse(activity.findViewById<View>(R.id.tmdbListMore).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun errorShowsRetryAndRetryRecovers() {        Fixture.failure = TmdbCatalogException.Network
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbListRetry).isShown)
        Fixture.failure = null
        activity.findViewById<View>(R.id.tmdbListRetry).performClick(); idle(activity)
        assertEquals(2, activity.findViewById<RecyclerView>(R.id.tmdbListGrid).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    private fun idle(activity: Fixture) {
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
    }

    class Fixture : TmdbListActivity() {
        override suspend fun loadPage(page: Int): TmdbCatalogPage {
            calls += page
            failure?.let { throw it }
            return pages[page] ?: TmdbCatalogPage(page, page, 0, emptyList())
        }
        override suspend fun loadThumbnail(url: String): android.graphics.Bitmap? = null

        companion object {
            val pages = mutableMapOf<Int, TmdbCatalogPage>()
            val calls = mutableListOf<Int>()
            var failure: TmdbCatalogException? = null
        }
    }
}
