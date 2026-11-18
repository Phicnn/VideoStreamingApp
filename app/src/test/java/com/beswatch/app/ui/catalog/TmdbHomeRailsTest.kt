package com.beswatch.app.ui.catalog

import android.os.Looper
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.library.TmdbFavorite
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.library.TmdbSeriesFavorite
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import com.beswatch.app.ui.tmdb.TmdbListActivity
import com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity
import com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity
import com.beswatch.app.ui.tmdb.TmdbSeriesListActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test fun popularSeriesCardOpensDetailsAndAllOpensSeriesList() {
        val (controller, activity) = screen()
        val card = requireNotNull(
            rail(activity, R.id.catalogSeriesPopularRail).findViewHolderForAdapterPosition(0)
        ).itemView
        card.requestFocus(); layout(activity)
        card.performClick(); idle(activity, 100)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesDetailsActivity::class.java.name, started.component?.className)
        assertEquals(601, started.getIntExtra(TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))

        activity.findViewById<Button>(R.id.catalogSeriesPopularAll).performClick()
        val all = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbSeriesListActivity::class.java.name, all.component?.className)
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

    @Test fun tvWordmarkIsSingleAndMovesBetweenRailAndContentWhenRailCollapses() {
        val (controller, activity) = screen()
        val rail = requireNotNull(activity.findViewById<android.view.ViewGroup>(R.id.catalogRail))
        val railBrand = rail.getChildAt(0)
        assertTrue(activity.findViewById<View>(R.id.catalogBrandHeader).isShown)
        assertFalse(railBrand.isShown)
        assertTrue(activity.findViewById<View>(R.id.catalogRailSeries).requestFocus()); layout(activity)
        assertTrue(railBrand.isShown)
        assertFalse(activity.findViewById<View>(R.id.catalogBrandHeader).isShown)
        val card = requireNotNull(rail(activity, R.id.catalogPopularRail).findViewHolderForAdapterPosition(0)).itemView
        assertTrue(card.requestFocus()); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogBrandHeader).isShown)
        assertFalse(railBrand.isShown)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneHeaderAndSeriesShortcutShareResponsiveShell() {
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.catalogBrandHeader).isShown)
        val shortcut = activity.findViewById<View>(R.id.catalogSeriesShortcut)
        assertTrue(shortcut.isShown)
        shortcut.performClick(); idle(activity, 200)
        assertTrue(activity.findViewById<View>(R.id.catalogBrandHeader).isShown)
        assertFalse(shortcut.isShown)
        assertEquals(2, rail(activity, R.id.catalogGrid).adapter!!.itemCount)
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

    @Test fun tvVerticalDpadIncludesPopularBetweenContinueAndDiscover() {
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
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        layout(activity)
        assertNotNull(rail(activity, R.id.catalogMovieRail).findFocus())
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
    fun phoneDizilerShortcutStaysInTheSharedShell() {
        val (controller, activity) = screen()
        val shortcut = activity.findViewById<View>(R.id.catalogSeriesShortcut)
        assertTrue(shortcut.isShown)
        shortcut.performClick()
        idle(activity, 200)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.findViewById<View>(R.id.catalogDiscover).isShown)
        assertFalse(activity.findViewById<View>(R.id.catalogSeriesShortcut).isShown)
        assertEquals(2, rail(activity, R.id.catalogGrid).adapter!!.itemCount)
        controller.pause().stop().destroy()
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

    @Test fun viewAllActionsOpenTheTmdbLists() {
        val (controller, activity) = screen()
        val popular = activity.findViewById<Button>(R.id.catalogPopularAll)
        assertTrue(popular.isEnabled)
        popular.performClick()
        var started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbListActivity::class.java.name, started.component?.className)
        assertEquals(TmdbListActivity.MODE_POPULAR, started.getStringExtra("tmdb.list.mode"))

        val discover = activity.findViewById<Button>(R.id.catalogDiscoverAll)
        assertTrue(discover.isEnabled)
        discover.performClick()
        started = shadowOf(activity).nextStartedActivity
        assertEquals(TmdbListActivity::class.java.name, started.component?.className)
        assertEquals(TmdbListActivity.MODE_TRENDING, started.getStringExtra("tmdb.list.mode"))
        controller.pause().stop().destroy()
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

    class Fixture : LocalCatalogHomeFixture() {
        override val tmdbHomeEnabled: Boolean get() = true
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
        override suspend fun loadTmdbSectionPage(section: CatalogSection, page: Int): TmdbCatalogPage {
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
        override suspend fun loadTmdbSeriesSectionPage(page: Int): TmdbSeriesPage =
            seriesSectionPages[page] ?: TmdbSeriesPage(page, page, 0, emptyList())
        override suspend fun loadEmbeddedMyListThumbnail(identifier: String): Bitmap? {
            if (TmdbLibraryStore.movieId(identifier) != null) {
                embeddedThumbnailLoads++
                return Bitmap.createBitmap(8, 12, Bitmap.Config.ARGB_8888)
            }
            return null
        }
        companion object {
            var popularCalls = 0
            var trendingCalls = 0
            var embeddedThumbnailLoads = 0
            var popular: TmdbCatalogPage? = null
            var trending: TmdbCatalogPage? = null
            val sectionPages = mutableMapOf<Int, TmdbCatalogPage>()
            var tmdbFavorites: List<TmdbFavorite> = emptyList()
            var seriesFavorites: List<TmdbSeriesFavorite> = emptyList()
            var sectionError: TmdbCatalogException? = null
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

