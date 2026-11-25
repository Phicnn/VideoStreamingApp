package com.beswatch.app.ui.catalog

import android.os.Looper
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.database.AppDatabase
import com.beswatch.app.database.WatchHistoryEntity
import com.beswatch.app.data.library.TmdbFavorite
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.library.TmdbSeriesFavorite
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity
import com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TmdbHomeRailsTest {
    private fun movie(id: Int, title: String) = TmdbCatalogMovie(
        id = id,
        title = title,
        originalTitle = title,
        year = "2024",
        overview = null,
        posterUrl = null,
        backdropUrl = null,
        rating = 7.0,
        voteCount = 10,
        genreIds = emptyList(),
    )

    private fun page(vararg items: TmdbCatalogMovie) =
        TmdbCatalogPage(1, 1, items.size, items.toList())

    private fun series(id: Int, title: String) = TmdbCatalogSeries(
        id = id,
        name = title,
        originalName = title,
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
        val activity = controller.get()
        val deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos()
        do {
            layout(activity)
            if (rail(activity, R.id.catalogContinueRail).findViewHolderForAdapterPosition(0) != null) {
                return controller to activity
            }
            Thread.sleep(10)
        } while (System.nanoTime() < deadline)
        error("The seeded Continue card did not finish loading")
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

    private fun idle(activity: Fixture, millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(millis))
        layout(activity)
    }

    private fun rail(activity: Fixture, id: Int) = activity.findViewById<RecyclerView>(id)

    @Before fun reset() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        LocalCatalogHomeFixture.sources = emptyList()
        LocalCatalogHomeFixture.contents = emptyList()
        LocalCatalogHomeFixture.favorites = emptyList()
        Fixture.popularCalls = 0
        Fixture.trendingCalls = 0
        Fixture.popularError = null
        Fixture.trendingError = null
        Fixture.popularGate = null
        Fixture.trendingGate = null
        Fixture.sectionError = null
        Fixture.movieRequests.clear()
        Fixture.seriesRequests.clear()
        Fixture.unfilteredMovieGate = null
        Fixture.tmdbFavorites = emptyList()
        Fixture.seriesFavorites = emptyList()
        Fixture.seriesPopularCalls = 0
        Fixture.seriesPopularError = null
        Fixture.embeddedThumbnailLoads = 0
        Fixture.sectionPages.clear()
        Fixture.sectionPages[1] = TmdbCatalogPage(1, 2, 2, listOf(movie(301, "Filmler Bir"), movie(302, "Filmler İki")))
        Fixture.sectionPages[2] = TmdbCatalogPage(2, 2, 1, listOf(movie(303, "Filmler Üç")))
        Fixture.popular = page(movie(101, "PopÃ¼ler Bir"), movie(102, "PopÃ¼ler Ä°ki"))
        Fixture.trending = page(movie(201, "KeÅŸfet Bir"), movie(202, "KeÅŸfet Ä°ki"))
        Fixture.seriesPopular = TmdbSeriesPage(1, 1, 2, listOf(
            series(601, "Popüler Dizi Bir"), series(602, "Popüler Dizi İki")))
        Fixture.seriesSectionPages.clear()
        Fixture.seriesSectionPages[1] = TmdbSeriesPage(1, 1, 2, listOf(
            series(611, "Dizi Bir"), series(612, "Dizi İki")))
    }

    @Test fun popularAndTrendingRenderWithoutAnySourceRegistryRecords() {
        val (controller, activity) = screen()
        assertEquals(1, Fixture.popularCalls)
        assertEquals(1, Fixture.trendingCalls)
        assertTrue(activity.findViewById<View>(R.id.catalogPopularHeader).isShown)
        assertTrue(activity.findViewById<View>(R.id.catalogDiscoverHeader).isShown)
        assertTrue(rail(activity, R.id.catalogPopularRail).isShown)
        assertTrue(rail(activity, R.id.catalogMovieRail).isShown)
        assertEquals(2, rail(activity, R.id.catalogPopularRail).adapter!!.itemCount)
        assertEquals(2, rail(activity, R.id.catalogMovieRail).adapter!!.itemCount)
        assertEquals(0, activity.findViewById<android.view.ViewGroup>(R.id.catalogSourceShelves).childCount)
        controller.pause().stop().destroy()
    }

    @Test fun loadingEmptyAndRetryStatesAreVisibleAndDoNotCrash() {
        Fixture.popularGate = CompletableDeferred()
        Fixture.trendingGate = CompletableDeferred()
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.catalogPopularStatus).isShown)
        assertEquals(activity.getString(R.string.tmdb_home_loading), activity.findViewById<TextView>(R.id.catalogPopularStatus).text.toString())
        assertEquals(activity.getString(R.string.tmdb_home_loading), activity.findViewById<TextView>(R.id.catalogDiscoverStatus).text.toString())
        Fixture.popularGate!!.complete(Unit)
        Fixture.trendingGate!!.complete(Unit)
        layout(activity)
        assertTrue(rail(activity, R.id.catalogPopularRail).isShown)

        Fixture.popular = page()
        Fixture.popularError = null
        Fixture.trending = page()
        activity.findViewById<Button>(R.id.catalogPopularRetry).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.findViewById<TextView>(R.id.catalogPopularStatus).isShown)
        assertEquals(activity.getString(R.string.tmdb_home_empty), activity.findViewById<TextView>(R.id.catalogPopularStatus).text.toString())
        assertFalse(activity.findViewById<Button>(R.id.catalogPopularRetry).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun networkFailureShowsRetryAndRetryRecovers() {
        Fixture.popularError = TmdbCatalogException.Network
        Fixture.trendingError = TmdbCatalogException.Network
        val (controller, activity) = screen()
        assertEquals(activity.getString(R.string.tmdb_details_network_error), activity.findViewById<TextView>(R.id.catalogPopularStatus).text.toString())
        assertTrue(activity.findViewById<Button>(R.id.catalogPopularRetry).isShown)
        assertTrue(activity.findViewById<Button>(R.id.catalogDiscoverRetry).isShown)

        Fixture.popularError = null
        Fixture.trendingError = null
        activity.findViewById<Button>(R.id.catalogPopularRetry).performClick()
        activity.findViewById<Button>(R.id.catalogDiscoverRetry).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertEquals(2, rail(activity, R.id.catalogPopularRail).adapter!!.itemCount)
        assertEquals(2, rail(activity, R.id.catalogMovieRail).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun configuredMissingTmdmDoesNotCrashHome() {
        Fixture.popularError = TmdbCatalogException.NotConfigured
        Fixture.trendingError = TmdbCatalogException.NotConfigured
        val (controller, activity) = screen()
        assertEquals(activity.getString(R.string.tmdb_details_not_configured), activity.findViewById<TextView>(R.id.catalogPopularStatus).text.toString())
        assertEquals(activity.getString(R.string.tmdb_details_not_configured), activity.findViewById<TextView>(R.id.catalogDiscoverStatus).text.toString())
        assertTrue(activity.findViewById<View>(R.id.catalogPopularHeader).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun popularCardOpensTmdbDetailsWithIdAndBackRestoresCardFocus() {
        val first = screen(); val controller = first.first; val activity = first.second
        val card = requireNotNull(rail(activity, R.id.catalogPopularRail).findViewHolderForAdapterPosition(0)).itemView
        card.requestFocus(); layout(activity)
        assertTrue(card.hasFocus())
        card.performClick(); shadowOf(Looper.getMainLooper()).idle()
        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(TmdbMovieDetailsActivity::class.java.name, started.component?.className)
        assertEquals(101, started.getIntExtra(TmdbMovieDetailsActivity.EXTRA_TMDB_ID, 0))

        controller.pause().resume().visible()
        layout(activity)
        val returned = requireNotNull(rail(activity, R.id.catalogPopularRail).findViewHolderForAdapterPosition(0)).itemView
        assertTrue(returned.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun popularSeriesCardOpensDetailsWithTheSeriesId() {
        val (controller, activity) = screen()
        val card = requireNotNull(
            rail(activity, R.id.catalogSeriesPopularRail).findViewHolderForAdapterPosition(0)
        ).itemView
        card.requestFocus(); layout(activity)
        card.performClick(); idle(activity, 100)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesDetailsActivity::class.java.name, started.component?.className)
        assertEquals(601, started.getIntExtra(TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))

        controller.pause().stop().destroy()
    }

    @Test fun popularSeriesRailIsInVerticalTraversalAndCardFocusWorks() {
        val (controller, activity) = screen()
        val popular = requireNotNull(
            rail(activity, R.id.catalogPopularRail).findViewHolderForAdapterPosition(0)
        ).itemView
        assertTrue(popular.requestFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        layout(activity)
        val series = requireNotNull(
            rail(activity, R.id.catalogSeriesPopularRail).findViewHolderForAdapterPosition(0)
        ).itemView
        assertTrue(series.hasFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
        layout(activity)
        assertNotNull(rail(activity, R.id.catalogSeriesPopularRail).findFocus())
        controller.pause().stop().destroy()
    }

    @Test fun tvWordmarkStaysInRailAndContinueStartsAtTheTopOfHome() {
        val (controller, activity) = screen()
        val brand = activity.findViewById<TextView>(R.id.catalogRailBrand)
        val header = activity.findViewById<View>(R.id.catalogBrandHeader)
        val content = activity.findViewById<View>(R.id.catalogContent)
        val home = activity.findViewById<View>(R.id.catalogHomeScroll)
        assertTrue(brand.isShown)
        assertEquals(View.GONE, header.visibility)
        assertEquals(content.paddingTop, home.top)
        assertEquals(0, activity.findViewById<View>(R.id.catalogContinueSection).top)
        assertTrue(activity.findViewById<View>(R.id.catalogRailSeries).requestFocus()); layout(activity)
        assertTrue(brand.isShown)
        assertEquals(activity.getString(R.string.filmhub_tv_brand), brand.text.toString())
        assertEquals(View.GONE, header.visibility)
        val card = requireNotNull(rail(activity, R.id.catalogPopularRail).findViewHolderForAdapterPosition(0)).itemView
        assertTrue(card.requestFocus()); layout(activity)
        assertTrue(brand.isShown)
        assertEquals("BES\nWatch", brand.text.toString())
        assertEquals(View.GONE, header.visibility)
        assertEquals(content.paddingTop, home.top)
        controller.pause().stop().destroy()
    }

    @Test fun tvRailKeepsSelectionWhenFocusMovesAcrossEveryDestination() = verifyRailFocusRoundTrip()

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletRailKeepsSelectionWhenFocusMovesAcrossEveryDestination() = verifyRailFocusRoundTrip()

    private fun verifyRailFocusRoundTrip() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Saved Film", null))
        val (controller, activity) = screen()
        val rail = activity.findViewById<View>(R.id.catalogRail)
        val destinations = listOf(
            R.id.catalogNavHome to R.id.catalogContinueRail,
            R.id.catalogNavDiscover to R.id.catalogGrid,
            R.id.catalogRailMovies to R.id.catalogGrid,
            R.id.catalogRailSeries to R.id.catalogGrid,
            R.id.catalogNavMyList to R.id.catalogMyListGrid,
        )
        val entries = (destinations.map { it.first } + listOf(R.id.catalogNavSources, R.id.catalogNavSearch, R.id.catalogRailSettings))
            .map { activity.findViewById<MaterialButton>(it) }
        fun key(code: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            layout(activity)
        }
        fun assertRailState(expanded: Boolean, selected: View) {
            assertEquals(if (expanded) 176 else 64, rail.width)
            assertEquals(expanded, rail.hasFocus())
            assertEquals(listOf(selected), entries.filter { it.isSelected })
            for (entry in entries) {
                assertNotNull(entry.icon)
                assertTrue(entry.contentDescription.isNotBlank())
                assertEquals(if (expanded) entry.contentDescription.toString() else "", entry.text.toString())
            }
        }
        for ((destinationId, gridId) in destinations) {
            val destination = activity.findViewById<View>(destinationId)
            assertTrue(destination.requestFocus()); layout(activity)
            key(KeyEvent.KEYCODE_ENTER)
            assertSame(destination, activity.window.decorView.findFocus())
            assertRailState(expanded = true, selected = destination)
            enterDestinationContent(activity, destinationId)
            assertTrue(activity.findViewById<View>(gridId).hasFocus())
            assertRailState(expanded = false, selected = destination)
            key(KeyEvent.KEYCODE_DPAD_LEFT)
            assertSame(destination, activity.window.decorView.findFocus())
            assertRailState(expanded = true, selected = destination)
        }
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneHeaderHasNoSeriesShortcut() {
        val (controller, activity) = screen()
        idle(activity, 200)
        assertTrue(activity.findViewById<View>(R.id.catalogBrandHeader).isShown)
        assertNoPhoneSeriesShortcut(activity)
        controller.pause().stop().destroy()
    }

    @Test fun tvDpadMovesAcrossPosterCards() {
        val (controller, activity) = screen()
        val first = requireNotNull(rail(activity, R.id.catalogPopularRail).findViewHolderForAdapterPosition(0)).itemView
        assertTrue(first.requestFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
        layout(activity)
        val focused = rail(activity, R.id.catalogPopularRail).findFocus()
        assertNotNull(focused)
        assertTrue(focused !== first)
        controller.pause().stop().destroy()
    }

    @Test fun tvVerticalDpadSkipsAnEmptyDiscoverShelf() {
        Fixture.trending = page()
        val (controller, activity) = screen()
        val continueCard = requireNotNull(
            rail(activity, R.id.catalogContinueRail).findViewHolderForAdapterPosition(0)
        ).itemView
        assertTrue(continueCard.requestFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        layout(activity)
        val popularFocus = rail(activity, R.id.catalogPopularRail).findFocus()
        assertNotNull(popularFocus)
        assertEquals(
            0,
            rail(activity, R.id.catalogPopularRail).getChildAdapterPosition(
                rail(activity, R.id.catalogPopularRail).findContainingItemView(popularFocus!!)!!
            )
        )
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        layout(activity)
        assertNotNull(rail(activity, R.id.catalogSeriesPopularRail).findFocus())
        homeKey(activity, KeyEvent.KEYCODE_DPAD_UP)
        assertNotNull(rail(activity, R.id.catalogPopularRail).findFocus())
        homeKey(activity, KeyEvent.KEYCODE_DPAD_UP)
        assertTrue(continueCard.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun tvDizilerRailStaysInTheSharedShell() {
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogRailSeries).performClick()
        idle(activity, 200)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.findViewById<View>(R.id.catalogDiscover).isShown)
        assertEquals(activity.getString(R.string.tmdb_series_title), activity.findViewById<TextView>(R.id.catalogHeading).text.toString())
        assertEquals(2, rail(activity, R.id.catalogGrid).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phonePopularSeriesActionStillOpensTheSharedSeriesSection() {
        val (controller, activity) = screen()
        idle(activity, 200)
        assertNoPhoneSeriesShortcut(activity)
        val popularAll = activity.findViewById<View>(R.id.catalogSeriesPopularAll)
        assertTrue("the Popüler Diziler rail action must remain on phone", popularAll.isShown)
        popularAll.performClick()
        idle(activity, 200)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.findViewById<View>(R.id.catalogDiscover).isShown)
        assertEquals(
            activity.getString(R.string.tmdb_series_title),
            activity.findViewById<TextView>(R.id.catalogHeading).text.toString(),
        )
        assertEquals(2, rail(activity, R.id.catalogGrid).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    private fun assertNoPhoneSeriesShortcut(activity: Fixture) {
        assertEquals(
            "the removed series shortcut id must no longer be generated",
            0,
            activity.resources.getIdentifier("catalogSeriesShortcut", "id", activity.packageName),
        )
        // The shortcut was a sibling of the brand header; the Discover "Diziler" chip lives inside
        // the scroll content and must remain, so only the header container is checked here.
        val headerContainer = activity.findViewById<View>(R.id.catalogBrandHeader).parent as ViewGroup
        val shortcutLabel = activity.getString(R.string.tmdb_series_title)
        val noHeaderShortcut = (0 until headerContainer.childCount)
            .map { headerContainer.getChildAt(it) }
            .filterIsInstance<Button>()
            .none { it.text?.toString() == shortcutLabel }
        assertTrue("no legacy series shortcut button may remain next to the header", noHeaderShortcut)
    }

    @Test fun dizilerDetailBackReturnsToTheSameGridCardWithRailVisible() {
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogRailSeries).performClick()
        idle(activity, 200)
        val grid = rail(activity, R.id.catalogGrid)
        val card = requireNotNull(grid.findViewHolderForAdapterPosition(0)).itemView
        card.requestFocus(); card.performClick(); idle(activity, 100)
        assertEquals(
            TmdbSeriesDetailsActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )
        controller.pause().resume().visible(); idle(activity, 200)
        assertTrue(activity.findViewById<View>(R.id.catalogDiscover).isShown)
        assertTrue(activity.findViewById<View>(R.id.catalogRail).isShown)
        val returned = requireNotNull(rail(activity, R.id.catalogGrid).findViewHolderForAdapterPosition(0)).itemView
        assertTrue(returned.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun dizilerSectionReentryRebuildsTheSharedGridAdapter() {
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogRailSeries).performClick()
        idle(activity, 200)
        assertEquals(2, rail(activity, R.id.catalogGrid).adapter!!.itemCount)
        activity.findViewById<View>(R.id.catalogNavHome).performClick()
        idle(activity, 200)
        activity.findViewById<View>(R.id.catalogRailSeries).performClick()
        idle(activity, 200)
        assertTrue(activity.findViewById<View>(R.id.catalogDiscover).isShown)
        assertEquals(2, rail(activity, R.id.catalogGrid).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun popularSeriesRailLoadsAndRetriesIndependently() {
        Fixture.seriesPopularError = TmdbCatalogException.Network
        val (controller, activity) = screen()
        assertEquals(activity.getString(R.string.tmdb_details_network_error),
            activity.findViewById<TextView>(R.id.catalogSeriesPopularStatus).text.toString())
        assertTrue(activity.findViewById<View>(R.id.catalogSeriesPopularRetry).isShown)
        assertEquals(2, rail(activity, R.id.catalogPopularRail).adapter!!.itemCount)
        Fixture.seriesPopularError = null
        activity.findViewById<View>(R.id.catalogSeriesPopularRetry).performClick()
        idle(activity, 100)
        assertEquals(2, rail(activity, R.id.catalogSeriesPopularRail).adapter!!.itemCount)
        assertFalse(activity.findViewById<View>(R.id.catalogSeriesPopularRetry).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun homeShelvesFollowTheSameVisualAndDpadOrder() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Saved Film", null))
        val (controller, activity) = screen()
        val shelves = listOf(
            R.id.catalogContinueRail,
            R.id.catalogMovieRail,
            R.id.catalogPopularRail,
            R.id.catalogSeriesPopularRail,
            R.id.catalogFavoritesRail,
        ).map { rail(activity, it) }
        val continueSection = activity.findViewById<View>(R.id.catalogContinueSection)
        assertTrue(continueSection.isShown)
        val shelfRows = listOf(continueSection) + shelves.drop(1)
        assertTrue(shelfRows.zipWithNext().all { (a, b) -> a.bottom <= b.top })
        assertEquals(activity.getString(R.string.catalog_nav_movies), activity.findViewById<TextView>(R.id.catalogPopularTitle).text.toString())
        assertEquals(activity.getString(R.string.catalog_nav_series), activity.findViewById<TextView>(R.id.catalogSeriesPopularTitle).text.toString())
        assertTrue(requireNotNull(shelves.first().findViewHolderForAdapterPosition(0)).itemView.requestFocus())
        for (shelf in shelves.drop(1)) {
            homeKey(activity, KeyEvent.KEYCODE_DPAD_DOWN)
            assertTrue(requireNotNull(shelf.findViewHolderForAdapterPosition(0)).itemView.hasFocus())
        }
        for (shelf in shelves.dropLast(1).asReversed()) {
            homeKey(activity, KeyEvent.KEYCODE_DPAD_UP)
            assertTrue(requireNotNull(shelf.findViewHolderForAdapterPosition(0)).itemView.hasFocus())
        }
        controller.pause().stop().destroy()
    }

    @Test fun seeAllAndSidebarOpenTheSameDestinationsAndReturnHomeOnBack() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Saved Film", null))
        val (controller, activity) = screen()
        val actions = listOf(
            Triple(R.id.catalogMovieRail, R.id.catalogDiscoverAll, R.id.catalogNavDiscover),
            Triple(R.id.catalogPopularRail, R.id.catalogPopularAll, R.id.catalogRailMovies),
            Triple(R.id.catalogSeriesPopularRail, R.id.catalogSeriesPopularAll, R.id.catalogRailSeries),
            Triple(R.id.catalogFavoritesRail, R.id.catalogFavoritesAll, R.id.catalogNavMyList),
        )
        val navHome = activity.findViewById<View>(R.id.catalogNavHome)
        val home = activity.findViewById<View>(R.id.catalogHomeScroll)
        for ((shelfId, actionId, destinationId) in actions) {
            val shelf = rail(activity, shelfId)
            val action = activity.findViewById<View>(actionId)
            val destination = activity.findViewById<View>(destinationId)
            val grid = rail(activity, if (destinationId == R.id.catalogNavMyList) R.id.catalogMyListGrid else R.id.catalogGrid)
            val lastCard = requireNotNull(shelf.findViewHolderForAdapterPosition(shelf.adapter!!.itemCount - 1)).itemView
            assertTrue(lastCard.requestFocus()); layout(activity)
            homeKey(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue(action.hasFocus())
            homeKey(activity, KeyEvent.KEYCODE_DPAD_LEFT)
            assertTrue(lastCard.hasFocus())
            homeKey(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
            var expectedCount: Int? = null
            for (trigger in listOf(action, destination)) {
                assertTrue(trigger.requestFocus()); layout(activity)
                homeKey(activity, KeyEvent.KEYCODE_ENTER)
                assertNull(shadowOf(activity).nextStartedActivity)
                assertFalse(home.isShown)
                assertTrue(destination.isSelected)
                assertSame(destination, activity.window.decorView.findFocus())
                assertTrue(grid.isShown)
                val count = requireNotNull(grid.adapter).itemCount
                assertTrue("Destination ${destination.id} via ${trigger.id} should have populated content", count > 0)
                expectedCount?.let { assertEquals(it, count) }
                expectedCount = count
                enterDestinationContent(activity, destinationId)
                assertTrue(grid.hasFocus())
                activity.onBackPressedDispatcher.onBackPressed(); layout(activity)
                assertTrue(home.isShown)
                assertTrue(navHome.isSelected)
                assertFalse(destination.isSelected)
            }
        }
        controller.pause().stop().destroy()
    }

    private fun homeKey(activity: Fixture, code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        layout(activity)
    }

    private fun enterDestinationContent(activity: Fixture, destinationId: Int) {
        homeKey(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        if (destinationId == R.id.catalogNavDiscover) {
            assertTrue(activity.findViewById<View>(R.id.catalogSectionFilters).hasFocus())
            homeKey(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        }
        if (destinationId == R.id.catalogNavDiscover || destinationId == R.id.catalogRailMovies ||
            destinationId == R.id.catalogRailSeries
        ) {
            assertTrue(activity.findViewById<View>(R.id.catalogGenreChips).hasFocus())
            homeKey(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        }
    }

    @Test fun moviesAndDiscoverSectionsUseTmdbGridAndOpenDetails() {
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMovies).performClick()
        idle(activity, 100)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        assertEquals(2, grid.adapter!!.itemCount)
        assertTrue(grid.isShown)
        val card = requireNotNull(grid.findViewHolderForAdapterPosition(0)).itemView
        card.performClick(); idle(activity, 100)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbMovieDetailsActivity::class.java.name, started.component?.className)
        assertEquals(301, started.getIntExtra(TmdbMovieDetailsActivity.EXTRA_TMDB_ID, 0))
        controller.pause().stop().destroy()
    }

    @Test fun discoverTypeAndGenreRowsReachMixedEndpointsAndKeepTypedDetailFocus() {
        Fixture.seriesSectionPages[1] = TmdbSeriesPage(1, 1, 1, listOf(series(301, "Matching Series")))
        val (controller, activity) = screen()
        val discover = activity.findViewById<View>(R.id.catalogNavDiscover)
        assertTrue(discover.requestFocus()); layout(activity)
        homeKey(activity, KeyEvent.KEYCODE_ENTER)
        assertEquals(listOf(1 to null), Fixture.movieRequests)
        assertEquals(listOf(1 to null), Fixture.seriesRequests)
        val types = activity.findViewById<ViewGroup>(R.id.catalogSectionFilters)
        assertEquals(listOf(R.id.catalogFilterAll, R.id.catalogNavMovies, R.id.catalogNavSeries),
            (0 until types.childCount).map { types.getChildAt(it).id })
        val genres = activity.findViewById<ViewGroup>(R.id.catalogGenreChips)
        val all = genres.getChildAt(0)
        val action = requireNotNull(genres.findViewWithTag<View>("genre:28"))
        assertEquals("genre:all", all.tag)
        assertEquals(activity.getString(R.string.catalog_tmdb_genre_all), (all as Button).text.toString())
        assertFalse(activity.findViewById<View>(R.id.catalogGenreOverflow).isShown)
        homeKey(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(types.getChildAt(0).hasFocus())
        homeKey(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(all.hasFocus())
        homeKey(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(action.hasFocus())
        homeKey(activity, KeyEvent.KEYCODE_ENTER)
        assertTrue(action.hasFocus() && action.isSelected)
        assertEquals(1 to 28, Fixture.movieRequests.last())
        assertEquals(1 to 10759, Fixture.seriesRequests.last())
        homeKey(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        val grid = rail(activity, R.id.catalogGrid)
        assertEquals(3, grid.adapter!!.itemCount)
        val movieCard = requireNotNull(grid.findViewHolderForAdapterPosition(0)).itemView
        val seriesCard = requireNotNull(grid.findViewHolderForAdapterPosition(1)).itemView
        assertTrue(movieCard.hasFocus())
        assertTrue(seriesCard.requestFocus())
        homeKey(activity, KeyEvent.KEYCODE_ENTER)
        val details = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesDetailsActivity::class.java.name, details.component?.className)
        assertEquals(301, details.getIntExtra(TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))
        controller.pause().resume().visible(); layout(activity)
        assertTrue(action.isSelected)
        assertTrue(requireNotNull(grid.findViewHolderForAdapterPosition(1)).itemView.hasFocus())
        assertEquals(listOf(1 to null, 1 to 28), Fixture.movieRequests)
        assertEquals(listOf(1 to null, 1 to 10759), Fixture.seriesRequests)
        controller.pause().stop().destroy()
    }

    @Test fun aNewBrowseFilterCancelsPendingResultsAndOnlyPublishesTheNewQuery() {
        val pending = CompletableDeferred<TmdbCatalogPage>()
        Fixture.unfilteredMovieGate = pending
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogLoading).isShown)
        assertFalse(rail(activity, R.id.catalogGrid).isShown)
        val types = activity.findViewById<ViewGroup>(R.id.catalogSectionFilters)
        types.findViewById<View>(R.id.catalogNavSeries).performClick(); layout(activity)
        assertTrue(types.findViewById<View>(R.id.catalogNavSeries).isSelected)
        assertEquals(listOf(1 to null), Fixture.movieRequests)
        assertEquals(listOf(1 to null, 1 to null), Fixture.seriesRequests)
        val grid = rail(activity, R.id.catalogGrid)
        assertEquals(2, grid.adapter!!.itemCount)
        pending.complete(page(movie(999, "Cancelled Movie"))); layout(activity)
        assertEquals(2, grid.adapter!!.itemCount)
        assertTrue(types.findViewById<View>(R.id.catalogNavSeries).isSelected)
        assertFalse(activity.findViewById<View>(R.id.catalogLoading).isShown)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneTapChangesBrowseTypeAndGenreWithoutOpeningAnotherScreen() {
        val (controller, activity) = screen()
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        val types = activity.findViewById<ViewGroup>(R.id.catalogSectionFilters)
        types.findViewById<View>(R.id.catalogNavMovies).performClick(); layout(activity)
        val genres = activity.findViewById<ViewGroup>(R.id.catalogGenreChips)
        val mystery = requireNotNull(genres.findViewWithTag<View>("genre:9648"))
        mystery.performClick(); layout(activity)
        assertTrue(mystery.isSelected)
        assertTrue(types.findViewById<View>(R.id.catalogNavMovies).isSelected)
        assertTrue(activity.findViewById<View>(R.id.catalogGenreScroll).canScrollHorizontally(1))
        assertEquals(listOf(1 to null, 1 to null, 1 to 9648), Fixture.movieRequests)
        assertEquals(listOf(1 to null), Fixture.seriesRequests)
        assertEquals(2, rail(activity, R.id.catalogGrid).adapter!!.itemCount)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun sectionPaginationAppendsWithoutMixingSources() {
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMovies).performClick()
        idle(activity, 100)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        assertEquals(2, grid.adapter!!.itemCount)
        val more = activity.findViewById<View>(R.id.catalogMore)
        assertTrue(more.isShown)
        more.performClick(); idle(activity, 150)
        assertEquals(3, grid.adapter!!.itemCount)
        assertFalse(more.isShown)
        controller.pause().stop().destroy()
    }

    @Test fun sectionEmptyStateIsHonest() {
        Fixture.sectionPages.clear()
        Fixture.sectionPages[1] = TmdbCatalogPage(1, 1, 0, emptyList())
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMovies).performClick()
        idle(activity, 100)
        assertTrue(activity.findViewById<View>(R.id.catalogEmpty).isShown)
        assertTrue(activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter!!.itemCount == 0)
        controller.pause().stop().destroy()
    }

    @Test fun sectionErrorShowsRetryAndRetryRecovers() {        Fixture.sectionError = TmdbCatalogException.Network
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMovies).performClick()
        idle(activity, 100)
        assertTrue(activity.findViewById<View>(R.id.catalogSectionRetry).isShown)
        Fixture.sectionError = null
        activity.findViewById<Button>(R.id.catalogSectionRetry).performClick()
        idle(activity, 200)
        assertTrue(activity.findViewById<RecyclerView>(R.id.catalogGrid).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun unifiedMyListShowsArchiveAndTmdbFavoritesAndRoutesEachDetail() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Archive Film", null))
        Fixture.tmdbFavorites = listOf(TmdbFavorite(501, "TMDb Film", "https://image.tmdb.org/t/p/w500/poster.jpg"))
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMyList).performClick()
        idle(activity, 200)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertEquals(2, grid.adapter!!.itemCount)
        val tmdbCard = requireNotNull(grid.findViewHolderForAdapterPosition(1)).itemView
        val poster = tmdbCard.findViewById<ImageView>(R.id.myListImage)
        assertTrue("TMDb My List poster must load instead of the fallback", poster.drawable is BitmapDrawable)
        assertTrue(Fixture.embeddedThumbnailLoads > 0)
        tmdbCard.performClick(); idle(activity, 100)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbMovieDetailsActivity::class.java.name, started.component?.className)
        assertEquals(501, started.getIntExtra(TmdbMovieDetailsActivity.EXTRA_TMDB_ID, 0))
        controller.pause().stop().destroy()
    }

    @Test fun favoriteChangesRefreshHomePreviewAndEmbeddedListTogether() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Archive Film", null))
        Fixture.tmdbFavorites = listOf(TmdbFavorite(501, "TMDb Film", null))
        Fixture.seriesFavorites = listOf(TmdbSeriesFavorite(601, "TMDb Dizi", null))
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMyList).performClick(); idle(activity, 200)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertEquals(3, grid.adapter!!.itemCount)

        activity.findViewById<View>(R.id.catalogNavHome).performClick(); idle(activity, 200)
        Fixture.seriesFavorites = emptyList()
        controller.pause().resume().visible(); idle(activity, 300)
        val home = activity.findViewById<RecyclerView>(R.id.catalogFavoritesRail)
        val homeTags = (0 until home.adapter!!.itemCount)
            .mapNotNull { home.findViewHolderForAdapterPosition(it)?.itemView?.tag }
        assertFalse("Removed series favorite must leave Home preview", "tmdb:tv:601" in homeTags)

        activity.findViewById<View>(R.id.catalogNavMyList).performClick(); idle(activity, 200)
        val refreshed = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertEquals(2, refreshed.adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun unifiedMyListIncludesSeriesFavoritesAndRoutesToSeriesDetails() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Archive Film", null))
        Fixture.tmdbFavorites = listOf(TmdbFavorite(501, "TMDb Film", null))
        Fixture.seriesFavorites = listOf(TmdbSeriesFavorite(601, "TMDb Dizi", null))
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMyList).performClick()
        idle(activity, 200)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertEquals(3, grid.adapter!!.itemCount)
        val seriesCard = (0 until grid.adapter!!.itemCount)
            .mapNotNull { grid.findViewHolderForAdapterPosition(it)?.itemView }
            .first { it.tag == "tmdb:tv:601" }
        seriesCard.requestFocus()
        seriesCard.performClick(); idle(activity, 100)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesDetailsActivity::class.java.name, started.component?.className)
        assertEquals(601, started.getIntExtra(TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))

        controller.pause().resume()
        idle(activity, 200)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        val returned = (0 until grid.adapter!!.itemCount)
            .mapNotNull { grid.findViewHolderForAdapterPosition(it)?.itemView }
            .first { it.tag == "tmdb:tv:601" }
        assertTrue("Series My List focus must return to the selected card", returned.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun myListReturnsToTheArchiveCardAfterArchiveDetails() {
        LocalCatalogHomeFixture.favorites = listOf(
            ArchiveEntry("film-one", "Archive Film", null),
            ArchiveEntry("film-two", "Second Film", null),
        )
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMyList).performClick()
        idle(activity, 200)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        val first = requireNotNull(grid.findViewHolderForAdapterPosition(0)).itemView
        first.requestFocus()
        first.performClick(); idle(activity, 100)
        assertEquals(
            com.beswatch.app.ui.archive.ArchiveDetailsActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )

        controller.pause().resume()
        idle(activity, 200)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        val returned = requireNotNull(grid.findViewHolderForAdapterPosition(0)).itemView
        assertTrue("Archive My List focus must return to the selected card", returned.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun myListReturnsToTheTmdbCardAfterTmdbDetails() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Archive Film", null))
        Fixture.tmdbFavorites = listOf(
            TmdbFavorite(501, "TMDb Film", "https://image.tmdb.org/t/p/w500/poster.jpg"),
        )
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMyList).performClick()
        idle(activity, 200)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        val tmdbCard = requireNotNull(grid.findViewHolderForAdapterPosition(1)).itemView
        tmdbCard.requestFocus()
        tmdbCard.performClick(); idle(activity, 100)
        assertEquals(
            TmdbMovieDetailsActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )

        controller.pause().resume()
        idle(activity, 200)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        val returned = requireNotNull(grid.findViewHolderForAdapterPosition(1)).itemView
        assertTrue("TMDb My List focus must return to the selected card", returned.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun embeddedMyListRefreshesAfterReturningFromADetailWhileItStayedOpen() {
        LocalCatalogHomeFixture.favorites = listOf(
            ArchiveEntry("film-one", "Archive Film", null),
            ArchiveEntry("film-two", "Second Film", null),
        )
        Fixture.tmdbFavorites = emptyList()
        Fixture.seriesFavorites = emptyList()
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMyList).performClick(); idle(activity, 200)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertEquals(2, grid.adapter!!.itemCount)
        requireNotNull(grid.findViewHolderForAdapterPosition(0)).itemView.performClick()
        idle(activity, 100)
        assertEquals(
            com.beswatch.app.ui.archive.ArchiveDetailsActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )

        // Details removed the favorite; the embedded Listem stayed open behind it.
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-two", "Second Film", null))
        controller.pause().resume().visible(); idle(activity, 300)

        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        val refreshed = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertEquals("a removed favorite must not survive as a stale embedded card", 1, refreshed.adapter!!.itemCount)
        assertEquals("film-two", refreshed.findViewHolderForAdapterPosition(0)?.itemView?.tag)
        controller.pause().stop().destroy()
    }

    @Test fun searchReturnDoesNotReloadTheOpenEmbeddedList() {
        LocalCatalogHomeFixture.favorites = listOf(ArchiveEntry("film-one", "Archive Film", null))
        Fixture.tmdbFavorites = emptyList()
        Fixture.seriesFavorites = emptyList()
        val (controller, activity) = screen()
        activity.findViewById<View>(R.id.catalogNavMyList).performClick(); idle(activity, 200)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        val adapterBefore = requireNotNull(grid.adapter)
        assertEquals(1, adapterBefore.itemCount)

        activity.findViewById<View>(R.id.catalogNavSearch).performClick(); idle(activity, 100)
        assertNotNull(shadowOf(activity).nextStartedActivity)
        controller.pause().resume().visible(); idle(activity, 300)

        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        val after = activity.findViewById<RecyclerView>(R.id.catalogMyListGrid)
        assertSame("search return must not rebuild the open embedded Listem", adapterBefore, after.adapter)
        assertEquals(1, after.adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun continueRailKeepsNonFavoriteMovieProgressFromTheStore() {
        val database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
        ).build()
        try {
            val dao = database.historyDao()
            runBlocking(Dispatchers.IO) {
                dao.insertOrUpdate(
                    WatchHistoryEntity("tmdb:movie:157336", "Interstellar", "", 1_397_000, 0, 0, false),
                )
            }
            Fixture.libraryStore = TmdbLibraryStore(dao = { dao })
            Fixture.tmdbFavorites = emptyList()
            Fixture.seriesFavorites = emptyList()
            LocalCatalogHomeFixture.favorites = emptyList()
            val (controller, activity) = screen()
            val rail = rail(activity, R.id.catalogContinueRail)
            val cards = (0 until rail.adapter!!.itemCount)
                .mapNotNull { rail.findViewHolderForAdapterPosition(it)?.itemView }
            val movieCard = cards.firstOrNull { it.tag == "tmdb:movie:157336" }
            assertNotNull("non-favorite movie progress must stay in the Home continue rail", movieCard)
            assertEquals(
                "Interstellar · 23:17",
                movieCard!!.findViewById<TextView>(R.id.continueTitle).text.toString(),
            )
            controller.pause().stop().destroy()
        } finally {
            Fixture.libraryStore = null
            database.close()
        }
    }

    @Test fun hiddenTmdbContinueCardLeavesTheHomeRailAndReturnsAfterAWatchedSave() {
        val database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
        ).build()
        try {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val prefs = context.getSharedPreferences("tmdb_continue_hidden_home", android.content.Context.MODE_PRIVATE)
                .also { it.edit().clear().commit() }
            val dao = database.historyDao()
            // Home and WebPlayback own separate store instances in production; they share only prefs.
            val homeLibrary = TmdbLibraryStore(dao = { dao }, hiddenPreferences = prefs)
            val playerLibrary = TmdbLibraryStore(dao = { dao }, hiddenPreferences = prefs)
            runBlocking(Dispatchers.IO) {
                playerLibrary.saveMovieProgress(157336, 1_397_000, "Interstellar").getOrThrow()
                homeLibrary.hideMovie(157336).getOrThrow()
            }
            Fixture.libraryStore = homeLibrary
            Fixture.tmdbFavorites = emptyList()
            Fixture.seriesFavorites = emptyList()
            LocalCatalogHomeFixture.favorites = emptyList()
            val (controller, activity) = screen()
            fun continueTags(): List<String> {
                val rail = rail(activity, R.id.catalogContinueRail)
                return (0 until rail.adapter!!.itemCount)
                    .mapNotNull { rail.findViewHolderForAdapterPosition(it)?.itemView?.tag as? String }
            }
            assertFalse("hidden TMDb movie must leave the Home continue rail", "tmdb:movie:157336" in continueTags())
            assertEquals("hiding never resets the stored position", 1_397_000L,
                runBlocking(Dispatchers.IO) { homeLibrary.loadMovieProgress(157336) })

            // The player unhides through its own instance; Home must reflect it without a restart.
            runBlocking(Dispatchers.IO) {
                playerLibrary.saveMovieProgress(157336, 1_397_000, "Interstellar").getOrThrow()
            }
            controller.pause().resume().visible()
            val deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos()
            do {
                idle(activity, 50)
                if ("tmdb:movie:157336" in continueTags()) break
                Thread.sleep(10)
            } while (System.nanoTime() < deadline)
            assertTrue("watching again must restore the Home continue card: ${continueTags()}",
                "tmdb:movie:157336" in continueTags())
            controller.pause().stop().destroy()
        } finally {
            Fixture.libraryStore = null
            database.close()
        }
    }

    class Fixture : LocalCatalogHomeFixture() {
        override val tmdbHomeEnabled: Boolean get() = true
        override fun createTmdbLibraryStore(): TmdbLibraryStore =
            libraryStore ?: super.createTmdbLibraryStore()
        override suspend fun loadContinueItems() = listOf(
            ArchiveEntry("resume", "Continue", null)
        )
        override suspend fun loadContinueThumbnail(identifier: String): android.graphics.Bitmap? = null
        override suspend fun loadTmdbPopular(): TmdbCatalogPage {
            popularCalls++
            popularGate?.await()
            popularError?.let { throw it }
            return popular ?: TmdbCatalogPage(1, 1, 0, emptyList())
        }
        override suspend fun loadTmdbTrending(): TmdbCatalogPage {
            trendingCalls++
            trendingGate?.await()
            trendingError?.let { throw it }
            return trending ?: TmdbCatalogPage(1, 1, 0, emptyList())
        }
        override suspend fun loadTmdbMovieSectionPage(page: Int, genreId: Int?): TmdbCatalogPage {
            movieRequests += page to genreId
            if (genreId == null) unfilteredMovieGate?.let { return it.await() }
            sectionError?.let { throw it }
            return sectionPages[page] ?: TmdbCatalogPage(page, page, 0, emptyList())
        }
        override suspend fun loadHomeTmdbFavorites(): List<TmdbFavorite> = tmdbFavorites
        override suspend fun loadHomeTmdbSeriesFavorites(): List<TmdbSeriesFavorite> = seriesFavorites
        override suspend fun loadTmdbSeriesPopular(): TmdbSeriesPage {
            seriesPopularCalls++
            seriesPopularError?.let { throw it }
            return seriesPopular
        }
        override suspend fun loadTmdbSeriesSectionPage(page: Int, genreId: Int?): TmdbSeriesPage {
            seriesRequests += page to genreId
            return seriesSectionPages[page] ?: TmdbSeriesPage(page, page, 0, emptyList())
        }
        override suspend fun loadEmbeddedMyListThumbnail(identifier: String): Bitmap? {
            if (TmdbLibraryStore.movieId(identifier) != null) {
                embeddedThumbnailLoads++
                return Bitmap.createBitmap(8, 12, Bitmap.Config.ARGB_8888)
            }
            return null
        }
        companion object {
            var libraryStore: TmdbLibraryStore? = null
            var popularCalls = 0
            var trendingCalls = 0
            var embeddedThumbnailLoads = 0
            var popular: TmdbCatalogPage? = null
            var trending: TmdbCatalogPage? = null
            val sectionPages = mutableMapOf<Int, TmdbCatalogPage>()
            var tmdbFavorites: List<TmdbFavorite> = emptyList()
            var seriesFavorites: List<TmdbSeriesFavorite> = emptyList()
            var sectionError: TmdbCatalogException? = null
            val movieRequests = mutableListOf<Pair<Int, Int?>>()
            val seriesRequests = mutableListOf<Pair<Int, Int?>>()
            var unfilteredMovieGate: CompletableDeferred<TmdbCatalogPage>? = null
            var popularError: TmdbCatalogException? = null
            var trendingError: TmdbCatalogException? = null
            var popularGate: CompletableDeferred<Unit>? = null
            var trendingGate: CompletableDeferred<Unit>? = null
            var seriesPopular: TmdbSeriesPage = TmdbSeriesPage(1, 1, 0, emptyList())
            var seriesPopularError: TmdbCatalogException? = null
            var seriesPopularCalls = 0
            val seriesSectionPages = mutableMapOf<Int, TmdbSeriesPage>()
        }
    }
}

