package com.beswatch.app.ui.tmdb

import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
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
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TmdbSearchActivityTest {
    private fun movie(id: Int, title: String = "Film $id", posterUrl: String? = null) = TmdbCatalogMovie(
        id = id,
        title = title,
        originalTitle = title,
        year = "2024",
        overview = null,
        posterUrl = posterUrl,
        backdropUrl = null,
        rating = 7.0,
        voteCount = 10,
        genreIds = emptyList(),
    )

    private fun page(vararg items: TmdbCatalogMovie, page: Int = 1, totalPages: Int = 1) =
        TmdbCatalogPage(page, totalPages, items.size, items.toList())

    private fun seriesItem(id: Int, name: String = "Dizi $id") = TmdbCatalogSeries(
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

    private fun seriesPage(vararg items: TmdbCatalogSeries, page: Int = 1, totalPages: Int = 1) =
        TmdbSeriesPage(page, totalPages, items.size, items.toList())

    private fun seriesGrid(activity: Fixture) =
        activity.findViewById<RecyclerView>(R.id.tmdbSearchSeriesResults)

    private fun seriesStatus(activity: Fixture) =
        activity.findViewById<TextView>(R.id.tmdbSearchSeriesStatus)

    private fun screen(): Pair<org.robolectric.android.controller.ActivityController<Fixture>, Fixture> {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        layout(controller.get())
        return controller to controller.get()
    }

    private fun layout(activity: Fixture) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        repeat(4) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun query(activity: Fixture) = activity.findViewById<EditText>(R.id.tmdbSearchQuery)
    private fun grid(activity: Fixture) = activity.findViewById<RecyclerView>(R.id.tmdbSearchResults)
    private fun status(activity: Fixture) = activity.findViewById<TextView>(R.id.tmdbSearchStatus)

    @Before fun reset() {
        Fixture.pages.clear()
        Fixture.calls.clear()
        Fixture.failure = null
        Fixture.gate = null
        Fixture.started = null
        Fixture.cancelled.clear()
        Fixture.loadedThumbnails.clear()
        Fixture.seriesPages.clear()
        Fixture.seriesCalls.clear()
        Fixture.seriesFailure = null
        Fixture.seriesGate = null
        Fixture.seriesStarted = null
    }

    @Test fun resultPostersUseTheSharedImageLoader() {
        val poster = "https://image.tmdb.org/t/p/w500/poster.jpg"
        Fixture.pages["ab:1"] = page(movie(1, "Posterli", poster))
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        layout(activity)
        assertEquals(listOf(poster), Fixture.loadedThumbnails)
        controller.pause().stop().destroy()
    }

    @Test fun searchRequiresTwoCharactersAndDebounces() {
        Fixture.pages["ab:1"] = page(movie(1))
        val (controller, activity) = screen()
        query(activity).setText("a"); idle(activity, 500)
        assertTrue(Fixture.calls.isEmpty())
        assertTrue(status(activity).text.contains(activity.getString(R.string.tmdb_search_minimum)))

        query(activity).setText("ab"); idle(activity, 200)
        assertTrue(Fixture.calls.isEmpty())
        idle(activity, 200)
        assertEquals(listOf("ab:1"), Fixture.calls)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun changingQueryCancelsThePreviousRequestAndKeepsOnlyNewResults() {
        Fixture.pages["ab:1"] = page(movie(1, "Eski"))
        Fixture.pages["abc:1"] = page(movie(2, "Yeni"))
        val gate = CompletableDeferred<Unit>()
        Fixture.gate = gate
        Fixture.started = CompletableDeferred()
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 400)
        assertNotNull(Fixture.started)
        query(activity).setText("abc"); idle(activity, 450)
        assertTrue("old request must be cancelled", "ab" in Fixture.cancelled)
        assertEquals("abc:1", Fixture.calls.last())
        assertEquals(1, grid(activity).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun errorShowsRetryAndRetryRecovers() {
        Fixture.failure = TmdbCatalogException.Network
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        assertTrue(status(activity).isShown)
        assertEquals(activity.getString(R.string.tmdb_details_network_error), status(activity).text.toString())
        assertTrue(activity.findViewById<Button>(R.id.tmdbSearchRetry).isShown)

        Fixture.failure = null
        Fixture.pages["ab:1"] = page(movie(3))
        activity.findViewById<Button>(R.id.tmdbSearchRetry).performClick(); idle(activity, 100)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertFalse(activity.findViewById<Button>(R.id.tmdbSearchRetry).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun pagingAppendsOnceAndDoesNotRepeatPageOne() {
        Fixture.pages["ab:1"] = page(movie(1), page = 1, totalPages = 2)
        Fixture.pages["ab:2"] = page(movie(2), page = 2, totalPages = 2)
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        val more = activity.findViewById<Button>(R.id.tmdbSearchMore)
        assertTrue(more.isShown)
        more.performClick(); idle(activity, 100)
        assertEquals(listOf("ab:1", "ab:2"), Fixture.calls)
        assertEquals(2, grid(activity).adapter!!.itemCount)
        assertFalse(more.isShown)
        controller.pause().stop().destroy()
    }

    @Test fun resultSelectionOpensTmdbDetailsWithTheMovieId() {
        Fixture.pages["ab:1"] = page(movie(42))
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        val first = requireNotNull(grid(activity).findViewHolderForAdapterPosition(0)).itemView
        first.performClick(); idle(activity, 50)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbMovieDetailsActivity::class.java.name, started.component?.className)
        assertEquals(42, started.getIntExtra(TmdbMovieDetailsActivity.EXTRA_TMDB_ID, 0))
        controller.pause().stop().destroy()
    }

    @Test fun emptyResultAndLoadingStateAreHonest() {
        Fixture.pages["ab:1"] = page()
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        assertTrue(status(activity).text.contains(activity.getString(R.string.tmdb_search_empty)))
        controller.pause().stop().destroy()

        Fixture.gate = CompletableDeferred()
        Fixture.started = CompletableDeferred()
        val second = screen(); val loadingActivity = second.second
        query(loadingActivity).setText("cd"); idle(loadingActivity, 450)
        assertTrue(loadingActivity.findViewById<View>(R.id.tmdbSearchProgress).isShown)
        assertEquals(0, grid(loadingActivity).adapter!!.itemCount)
        Fixture.gate!!.complete(Unit); idle(loadingActivity, 100)
        assertFalse(loadingActivity.findViewById<View>(R.id.tmdbSearchProgress).isShown)
        second.first.pause().stop().destroy()
    }

    @Test fun recreationRestoresQueryAndResults() {
        Fixture.pages["ab:1"] = page(movie(7))
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()

        val recreated = Robolectric.buildActivity(Fixture::class.java)
            .create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        assertEquals("ab", query(recreated.get()).text.toString())
        assertEquals(1, grid(recreated.get()).adapter!!.itemCount)
        recreated.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun tvCardsCanTakeDpadFocusAndBackWorks() {
        Fixture.pages["ab:1"] = page(movie(9))
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        val card = requireNotNull(grid(activity).findViewHolderForAdapterPosition(0)).itemView
        assertTrue(card.requestFocus()); layout(activity)
        assertTrue(card.hasFocus())
        activity.findViewById<View>(R.id.tmdbSearchBack).performClick()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test fun seriesScopeUsesTvSearchAndRoutesToSeriesDetails() {
        Fixture.seriesPages["ab:1"] = seriesPage(seriesItem(42, "Dizi Kırk İki"))
        val (controller, activity) = screen()
        activity.findViewById<Button>(R.id.tmdbSearchScopeSeries).performClick()
        query(activity).setText("ab"); idle(activity, 450)
        assertEquals(listOf("ab:1"), Fixture.seriesCalls)
        assertTrue(Fixture.calls.isEmpty())
        assertEquals(1, seriesGrid(activity).adapter!!.itemCount)
        assertTrue(seriesGrid(activity).isShown)
        assertFalse(grid(activity).isShown)
        seriesGrid(activity).findViewHolderForAdapterPosition(0)!!.itemView.performClick()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesDetailsActivity::class.java.name, started.component?.className)
        assertEquals(42, started.getIntExtra(TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))
        controller.pause().stop().destroy()
    }

    @Test fun allScopeKeepsMovieAndSeriesErrorsIndependent() {
        Fixture.pages["ab:1"] = page(movie(7))
        Fixture.seriesFailure = TmdbCatalogException.Network
        val (controller, activity) = screen()
        activity.findViewById<Button>(R.id.tmdbSearchScopeAll).performClick()
        query(activity).setText("ab"); idle(activity, 450)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(seriesStatus(activity).isShown)
        assertTrue(seriesStatus(activity).text.contains(activity.getString(R.string.tmdb_details_network_error)))
        assertTrue(grid(activity).isShown)
        assertFalse(status(activity).text.toString().contains(activity.getString(R.string.tmdb_details_network_error)))

        Fixture.seriesFailure = null
        Fixture.seriesPages["ab:1"] = seriesPage(seriesItem(11))
        activity.findViewById<Button>(R.id.tmdbSearchSeriesRetry).performClick(); idle(activity, 120)
        assertEquals(1, seriesGrid(activity).adapter!!.itemCount)
        assertFalse(seriesStatus(activity).text.contains(activity.getString(R.string.tmdb_details_network_error)))
        controller.pause().stop().destroy()
    }

    @Test fun allScopeShowsSeparateSectionsAndSeriesPaging() {
        Fixture.pages["ab:1"] = page(movie(1))
        Fixture.seriesPages["ab:1"] = seriesPage(seriesItem(21), totalPages = 2)
        Fixture.seriesPages["ab:2"] = seriesPage(seriesItem(22), page = 2, totalPages = 2)
        val (controller, activity) = screen()
        activity.findViewById<Button>(R.id.tmdbSearchScopeAll).performClick()
        query(activity).setText("ab"); idle(activity, 450)
        assertTrue(activity.findViewById<View>(R.id.tmdbSearchMoviesHeader).isShown)
        assertTrue(activity.findViewById<View>(R.id.tmdbSearchSeriesHeader).isShown)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertEquals(1, seriesGrid(activity).adapter!!.itemCount)
        activity.findViewById<Button>(R.id.tmdbSearchSeriesMore).performClick(); idle(activity, 120)
        assertEquals(2, seriesGrid(activity).adapter!!.itemCount)
        assertEquals(listOf("ab:1", "ab:2"), Fixture.seriesCalls)
        controller.pause().stop().destroy()
    }

    private fun idle(activity: Fixture, millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
        layout(activity)
    }

    class Fixture : TmdbSearchActivity() {
        override val debounceMillis: Long get() = 350L
        override suspend fun search(query: String, page: Int): TmdbCatalogPage {
            calls += "$query:$page"
            started?.complete(Unit)
            if (query == "ab" || query == "cd") {
                gate?.let { held ->
                    try {
                        held.await()
                    } finally {
                        cancelled += query
                    }
                }
            }
            failure?.let { throw it }
            return pages["$query:$page"] ?: TmdbCatalogPage(page, page, 0, emptyList())
        }
        override suspend fun loadThumbnail(url: String): android.graphics.Bitmap? {
            loadedThumbnails += url
            return android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        }
        override suspend fun searchSeries(query: String, page: Int): TmdbSeriesPage {
            seriesCalls += "$query:$page"
            seriesStarted?.complete(Unit)
            if (query == "ab" || query == "cd") {
                seriesGate?.let { held -> held.await() }
            }
            seriesFailure?.let { throw it }
            return seriesPages["$query:$page"] ?: TmdbSeriesPage(page, page, 0, emptyList())
        }

        companion object {
            val pages = mutableMapOf<String, TmdbCatalogPage>()
            val calls = mutableListOf<String>()
            val cancelled = mutableListOf<String>()
            val loadedThumbnails = mutableListOf<String>()
            var failure: TmdbCatalogException? = null
            var gate: CompletableDeferred<Unit>? = null
            var started: CompletableDeferred<Unit>? = null
            val seriesPages = mutableMapOf<String, TmdbSeriesPage>()
            val seriesCalls = mutableListOf<String>()
            var seriesFailure: TmdbCatalogException? = null
            var seriesGate: CompletableDeferred<Unit>? = null
            var seriesStarted: CompletableDeferred<Unit>? = null
        }
    }
}
