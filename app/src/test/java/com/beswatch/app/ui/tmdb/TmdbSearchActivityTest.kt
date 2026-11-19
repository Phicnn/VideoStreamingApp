package com.beswatch.app.ui.tmdb

import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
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
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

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
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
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
        Fixture.holdUncancellableMovie = false
        Fixture.pendingMovie = null
    }

    @Test fun blankQueryShowsThePromptAndAllFirstWithoutClearOrResults() {
        val (controller, activity) = screen()
        assertEquals("Ara", activity.findViewById<TextView>(R.id.tmdbSearchHeading).text.toString())
        val scopes = activity.findViewById<ViewGroup>(R.id.tmdbSearchScopes)
        assertEquals(listOf(R.id.tmdbSearchScopeAll, R.id.tmdbSearchScopeMovies, R.id.tmdbSearchScopeSeries),
            (0 until scopes.childCount).map { scopes.getChildAt(it).id })
        assertTrue(scopes.getChildAt(0).isSelected)
        assertEquals(40, scopes.getChildAt(0).height)
        assertEquals(8, scopes.getChildAt(1).left - scopes.getChildAt(0).right)
        assertTrue(activity.findViewById<View>(R.id.tmdbSearchPrompt).isShown)
        assertFalse(activity.findViewById<View>(R.id.tmdbSearchClear).isShown)
        assertFalse(grid(activity).isShown)
        controller.pause().stop().destroy()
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

    @Test fun scopeChangeDuringDebounceNeverShowsOrRequestsOldScopeRowsForTheNewQuery() {
        Fixture.pages["ab:1"] = page(movie(1))
        Fixture.seriesPages["ab:1"] = seriesPage(seriesItem(2))
        Fixture.seriesPages["abc:1"] = seriesPage(seriesItem(3))
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        assertEquals(2, grid(activity).adapter!!.itemCount)
        query(activity).setText("abc")
        assertFalse(grid(activity).isShown)
        activity.findViewById<Button>(R.id.tmdbSearchScopeSeries).performClick()
        idle(activity, 200)
        assertEquals(listOf("ab:1"), Fixture.calls)
        assertEquals(listOf("ab:1"), Fixture.seriesCalls)
        idle(activity, 200)
        assertEquals("abc", query(activity).text.toString())
        assertEquals(listOf("ab:1"), Fixture.calls)
        assertEquals(listOf("ab:1", "abc:1"), Fixture.seriesCalls)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertEquals("Dizi 3", grid(activity).findViewHolderForAdapterPosition(0)!!.itemView.contentDescription)
        controller.pause().stop().destroy()
    }

    @Test fun clearInvalidatesLateResultsEvenWhenTheRequestIgnoresCancellation() {
        Fixture.holdUncancellableMovie = true
        Fixture.seriesPages["ab:1"] = seriesPage(seriesItem(2))
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        val clear = activity.findViewById<View>(R.id.tmdbSearchClear)
        assertTrue(clear.isShown)
        clear.performClick(); layout(activity)
        assertEquals("", query(activity).text.toString())
        assertTrue(query(activity).hasFocus())
        assertFalse(clear.isShown)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        requireNotNull(Fixture.pendingMovie).resume(page(movie(99)))
        idle(activity, 400)
        assertTrue(activity.findViewById<View>(R.id.tmdbSearchPrompt).isShown)
        assertFalse(grid(activity).isShown)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        assertFalse(activity.findViewById<View>(R.id.tmdbSearchProgress).isShown)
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

    @Test fun technicalSearchFailureUsesProviderNeutralCopyAndKeepsRetry() {
        Fixture.failure = TmdbCatalogException.Authentication
        val (controller, activity) = screen()
        query(activity).setText("ab"); idle(activity, 450)
        assertEquals(activity.getString(R.string.tmdb_search_error), status(activity).text.toString())
        assertTrue(activity.findViewById<View>(R.id.tmdbSearchRetry).isShown)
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
        assertEquals("Sonuç bulunamadı", status(activity).text.toString())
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
        val query = query(activity)
        assertTrue(query.requestFocus())
        query.setSelection(query.length())
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(activity.findViewById<View>(R.id.tmdbSearchClear).hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        val all = activity.findViewById<View>(R.id.tmdbSearchScopeAll)
        assertTrue(all.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(card.hasFocus())
        assertEquals(6, (grid(activity).layoutManager as GridLayoutManager).spanCount)
        val poster = card.findViewById<View>(R.id.myListImage)
        assertEquals(1.5, poster.height.toDouble() / poster.width, 0.01)
        key(activity, KeyEvent.KEYCODE_DPAD_UP)
        assertTrue(all.hasFocus())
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
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(grid(activity).isShown)
        grid(activity).findViewHolderForAdapterPosition(0)!!.itemView.performClick()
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
        assertEquals(2, grid(activity).adapter!!.itemCount)
        assertFalse(seriesStatus(activity).text.contains(activity.getString(R.string.tmdb_details_network_error)))
        controller.pause().stop().destroy()
    }

    @Test fun allScopeShowsOneTypedGridAndKeepsSeriesPagingAndBackFocus() {
        Fixture.pages["ab:1"] = page(movie(21))
        Fixture.seriesPages["ab:1"] = seriesPage(seriesItem(21), totalPages = 2)
        Fixture.seriesPages["ab:2"] = seriesPage(seriesItem(22), page = 2, totalPages = 2)
        val (controller, activity) = screen()
        activity.findViewById<Button>(R.id.tmdbSearchScopeAll).performClick()
        query(activity).setText("ab"); idle(activity, 450)
        val grid = grid(activity)
        assertEquals(2, grid.adapter!!.itemCount)
        activity.findViewById<Button>(R.id.tmdbSearchSeriesMore).performClick(); idle(activity, 120)
        assertEquals(3, grid.adapter!!.itemCount)
        assertEquals(listOf("ab:1", "ab:2"), Fixture.seriesCalls)
        assertEquals(listOf("ab:1"), Fixture.calls)
        val series = requireNotNull(grid.findViewHolderForAdapterPosition(1)).itemView
        assertTrue(series.requestFocus())
        series.performClick()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesDetailsActivity::class.java.name, started.component?.className)
        assertEquals(21, started.getIntExtra(TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals("ab", query(activity).text.toString())
        assertTrue(activity.findViewById<View>(R.id.tmdbSearchScopeAll).isSelected)
        assertSame(series, grid.findFocus())
        assertEquals(3, grid.adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    private fun key(activity: Fixture, code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        layout(activity)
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
            if (query == "ab" && holdUncancellableMovie) return suspendCoroutine { pendingMovie = it }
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
            var holdUncancellableMovie = false
            var pendingMovie: Continuation<TmdbCatalogPage>? = null
        }
    }
}
