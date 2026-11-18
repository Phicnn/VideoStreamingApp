package com.beswatch.app.ui.catalog

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.GridLayoutManager
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.SourceContentIdentity
import com.beswatch.app.data.playability.PlayabilityCoordinator
import com.beswatch.app.data.playability.PlayabilityEvidence
import com.beswatch.app.data.playability.PlayabilityRecord
import com.beswatch.app.data.playability.PlayabilityState
import com.beswatch.app.data.playability.PlayabilityTtl
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * The three content filters are backed by the shared [VerifiedCatalogue]: they must show only currently
 * verified content, must stay honestly empty when nothing of that kind exists, and must hand the platform
 * only a stable identifier when a card is opened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class CatalogSectionsTest {
    @Test fun homeDiscoverCardFocusSurvivesResumeRendering() {
        val home = Robolectric.buildActivity(SectionFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        val rail = activity.findViewById<RecyclerView>(R.id.catalogMovieRail)
        assertTrue(rail.findViewHolderForAdapterPosition(1)!!.itemView.requestFocus()); layout(activity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(rail.findViewHolderForAdapterPosition(1)!!.itemView.hasFocus())
        assertTrue(!activity.findViewById<View>(R.id.catalogNavHome).hasFocus())
        home.pause().stop().destroy()
    }
    @Test fun asyncPagePreservesViewportAndCardFocusAndIgnoresDuplicateClicks() {
        AsyncPageFixture.pending = CompletableDeferred()
        AsyncPageFixture.requests = 0
        AsyncPageFixture.cancellations = 0
        val home = Robolectric.buildActivity(AsyncPageFixture::class.java).setup().visible()
        val activity = home.get()
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        val manager = grid(activity).layoutManager as GridLayoutManager
        manager.scrollToPositionWithOffset(2, -17); layout(activity)
        // Portrait cards leave the next row off-screen here; keep a focused visible card in row2.
        val card = grid(activity).findViewHolderForAdapterPosition(3)!!.itemView
        assertTrue(card.requestFocus()); layout(activity)
        val first = manager.findFirstVisibleItemPosition()
        val top = manager.findViewByPosition(first)!!.top
        val more = activity.findViewById<View>(R.id.catalogMore)
        more.performClick(); more.performClick(); layout(activity)
        assertEquals(1, AsyncPageFixture.requests)
        assertTrue(!more.isEnabled)
        AsyncPageFixture.pending.complete(AsyncPageFixture.items(10..19)); layout(activity)
        assertEquals(20, grid(activity).adapter!!.itemCount)
        assertEquals(first, manager.findFirstVisibleItemPosition())
        assertEquals(top, manager.findViewByPosition(first)!!.top)
        assertTrue(grid(activity).findViewHolderForAdapterPosition(3)!!.itemView.hasFocus())
        assertEquals(1, grid(activity).itemDecorationCount)
        more.performClick(); layout(activity)
        assertEquals(View.GONE, more.visibility)
        assertEquals(20, grid(activity).adapter!!.itemCount)
        home.pause().stop().destroy()
    }

    @Test fun stoppedPageCannotPublishAndCanBeRetriedAfterResume() {
        AsyncPageFixture.pending = CompletableDeferred()
        AsyncPageFixture.requests = 0
        AsyncPageFixture.cancellations = 0
        val home = Robolectric.buildActivity(AsyncPageFixture::class.java).setup().visible()
        val activity = home.get()
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        activity.findViewById<View>(R.id.catalogMore).performClick(); layout(activity)
        home.pause().stop()
        assertEquals(1, AsyncPageFixture.cancellations)
        AsyncPageFixture.pending.complete(AsyncPageFixture.items(10..19)); layout(activity)
        assertEquals(10, grid(activity).adapter!!.itemCount)
        AsyncPageFixture.pending = CompletableDeferred()
        home.restart().start().resume().visible(); layout(activity)
        val more = activity.findViewById<View>(R.id.catalogMore)
        assertTrue(more.isEnabled)
        more.performClick(); layout(activity)
        assertEquals(2, AsyncPageFixture.requests)
        activity.findViewById<View>(R.id.catalogNavHome).performClick(); layout(activity)
        AsyncPageFixture.pending.complete(AsyncPageFixture.items(10..19)); layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogDiscover).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogHomeScroll).visibility)
        home.pause().stop().destroy()
    }
    @Test fun moreIsAGridSiblingAndLoadsTheNextVerifiedBatch() {
        val home = Robolectric.buildActivity(PagedSectionFixture::class.java).setup().visible()
        val activity = home.get()
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        val more = activity.findViewById<View>(R.id.catalogMore)
        assertTrue(more.parent === grid(activity).parent)
        assertTrue(grid(activity).height > 0)
        assertEquals(20, grid(activity).adapter!!.itemCount)
        assertEquals(View.VISIBLE, more.visibility)
        more.performClick(); layout(activity)
        assertEquals(30, grid(activity).adapter!!.itemCount)
        assertEquals(1, grid(activity).itemDecorationCount)
        assertTrue(grid(activity).height > 0)
        home.pause().stop().destroy()
    }
    @Test fun pendingVerificationHidesEmptyAndCompletedEmptyDoesNotRestart() {
        LoadingSectionFixture.pending = CompletableDeferred()
        LoadingSectionFixture.requests = 0
        val home = Robolectric.buildActivity(LoadingSectionFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogLoading).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogEmpty).visibility)
        LoadingSectionFixture.pending.complete(emptyList()); layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogLoading).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogEmpty).visibility)
        activity.findViewById<View>(R.id.catalogNavMovies).performClick(); layout(activity)
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        assertEquals(1, LoadingSectionFixture.requests)
        home.pause().stop().destroy()
    }

    @Test fun failedVerificationStopsLoadingAndShowsHonestEmpty() {
        LoadingSectionFixture.pending = CompletableDeferred()
        LoadingSectionFixture.requests = 0
        val home = Robolectric.buildActivity(LoadingSectionFixture::class.java).setup().visible()
        val activity = home.get()
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        LoadingSectionFixture.pending.completeExceptionally(IllegalStateException("fixture failure")); layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogLoading).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogEmpty).visibility)
        assertEquals(1, LoadingSectionFixture.requests)
        home.pause().stop().destroy()
    }
    private fun layout(activity: Activity) {
        repeat(4) {
            val decor = activity.window.decorView
            decor.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, 360, 800)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun grid(activity: Activity) = activity.findViewById<RecyclerView>(R.id.catalogGrid)
    private fun touch(view: View) {
        val time = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, view.width / 2f, view.height / 2f, 0)
        val up = MotionEvent.obtain(time, time + 10, MotionEvent.ACTION_UP, view.width / 2f, view.height / 2f, 0)
        view.dispatchTouchEvent(down); view.dispatchTouchEvent(up)
        down.recycle(); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun enteringASectionLandsFocusOnACardInsteadOfTheBackButton() {
        val home = Robolectric.buildActivity(SectionFixture::class.java).setup().visible()
        layout(home.get())
        home.get().findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(home.get())
        val card = grid(home.get()).findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun enteringAnEmptySectionLandsFocusOnItsFilters() {
        val home = Robolectric.buildActivity(SectionFixture::class.java).setup().visible()
        layout(home.get())
        home.get().findViewById<View>(R.id.catalogNavSeries).performClick(); layout(home.get())
        assertTrue(home.get().findViewById<View>(R.id.catalogFilterAll).hasFocus())
        home.pause().stop().destroy()
    }
    @Test fun verifiedArchiveSectionShowsItemsAndOpensDetailsWithOnlyTheIdentifier() {
        val home = Robolectric.buildActivity(SectionFixture::class.java).setup().visible()
        layout(home.get())
        val discover = home.get().findViewById<RecyclerView>(R.id.catalogMovieRail)
        assertEquals("Film One", discover.findViewHolderForAdapterPosition(0)!!.itemView.findViewById<TextView>(R.id.myListTitle).text.toString())
        home.get().findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(home.get())
        assertEquals(2, grid(home.get()).adapter!!.itemCount)
        assertTrue("Grid must retain its weighted sibling height", grid(home.get()).height > 0)
        assertEquals(1, grid(home.get()).itemDecorationCount)
        val spacing = android.graphics.Rect()
        grid(home.get()).getItemDecorationAt(0).getItemOffsets(spacing, grid(home.get()).getChildAt(0), grid(home.get()), RecyclerView.State())
        assertEquals(20, spacing.bottom)
        assertEquals("Film One", grid(home.get()).findViewHolderForAdapterPosition(0)!!.itemView.findViewById<TextView>(R.id.myListTitle).text.toString())
        touch(grid(home.get()).findViewHolderForAdapterPosition(0)!!.itemView)
        val intent = shadowOf(home.get()).nextStartedActivity
        assertEquals(ArchiveDetailsActivity::class.java.name, intent.component!!.className)
        val extras = intent.extras!!
        assertEquals(1, extras.keySet().size)
        assertEquals("film", extras.getString(extras.keySet().first()))
        home.pause().stop().destroy()
    }

    @Test fun seriesSectionIsHonestlyEmptyWhenNothingIsClassified() {
        val home = Robolectric.buildActivity(SectionFixture::class.java).setup().visible()
        layout(home.get())
        home.get().findViewById<View>(R.id.catalogNavSeries).performClick(); layout(home.get())
        assertEquals(0, grid(home.get()).adapter!!.itemCount)
        assertEquals(View.VISIBLE, home.get().findViewById<View>(R.id.catalogEmpty).visibility)
        assertTrue(home.get().findViewById<TextView>(R.id.catalogEmpty).text.toString().contains("dizi", ignoreCase = true))
        assertNull(shadowOf(home.get()).nextStartedActivity)
        home.pause().stop().destroy()
    }

    @Test fun emptyHomeStillReachesSourceManagement() {
        val home = Robolectric.buildActivity(EmptySectionFixture::class.java).setup().visible()
        layout(home.get())
        home.get().findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(home.get())
        assertEquals(0, grid(home.get()).adapter!!.itemCount)
        assertEquals(View.VISIBLE, home.get().findViewById<View>(R.id.catalogEmpty).visibility)
        home.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w1280dp-h720dp-television-mdpi")
    fun myListOpensInsideTheCatalogueAndKeepsTheRail() {
        val home = Robolectric.buildActivity(SectionFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        activity.findViewById<View>(R.id.catalogNavMyList).performClick(); layout(activity)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogDiscover).visibility)
        assertTrue(activity.findViewById<View>(R.id.catalogRail).isShown)
        assertTrue(activity.findViewById<View>(R.id.catalogNavMyList).isSelected)
        assertTrue(activity.findViewById<View>(R.id.catalogMyList).findViewById<View>(R.id.catalogMyListHeading).isShown)
        activity.onBackPressedDispatcher.onBackPressed(); layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogMyList).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogHomeScroll).visibility)
        home.pause().stop().destroy()
    }

}

open class SectionFixture : CatalogHomeActivity() {
    override val tmdbHomeEnabled: Boolean get() = false
    override suspend fun lookupCatalogueMetadata(title: String, date: String?): com.beswatch.app.data.tmdb.TmdbLookup? = null
    override suspend fun loadHomeSourcePage(source: HomeSource, page: Int): List<HomeSourceItem> = emptyList()
    override fun createCatalogIndexStore(): com.beswatch.app.data.catalog.CatalogIndexStore? = null
    override fun readHomeSources(): List<HomeSource> = listOf(HomeSource("archive", ArchiveSource.CANONICAL_URL, HomeProvider.ARCHIVE))
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> = listOf(
        HomeSourceItem("film", "Film One", null, null, SourceContentIdentity.archiveFeatureFilm("film")!!),
        HomeSourceItem("film2", "Film Two", null, null, SourceContentIdentity.archiveFeatureFilm("film2")!!),
    )
    override fun createPlayabilityCoordinator() = PlayabilityCoordinator(verifier = { source, item ->
        PlayabilityRecord(source.key, source.provider, item.id, PlayabilityState.VERIFIED,
            PlayabilityEvidence.STREAM_PROBE, System.currentTimeMillis(), PlayabilityTtl.of(source.provider))
    })
    override suspend fun loadContinueItems(): List<ArchiveEntry> = emptyList()
    override suspend fun loadHomeFavorites(): List<ArchiveEntry> = emptyList()
    override suspend fun loadContinueThumbnail(identifier: String): android.graphics.Bitmap? = null
}

class EmptySectionFixture : SectionFixture() {
    override fun readHomeSources(): List<HomeSource> = emptyList()
}

class LoadingSectionFixture : SectionFixture() {
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> {
        requests++
        return pending.await()
    }
    companion object {
        lateinit var pending: CompletableDeferred<List<HomeSourceItem>>
        var requests = 0
    }
}

class PagedSectionFixture : SectionFixture() {
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> = (0..29).map {
        HomeSourceItem("film$it", "Film $it", null, null, SourceContentIdentity.archiveFeatureFilm("film$it")!!)
    }
}

class AsyncPageFixture : SectionFixture() {
    override suspend fun loadHomeSource(source: HomeSource) = items(0..9)
    override suspend fun loadHomeSourcePage(source: HomeSource, page: Int): List<HomeSourceItem> {
        if (page > 2) return emptyList()
        requests++
        return try { pending.await() }
        catch (cancelled: kotlinx.coroutines.CancellationException) { cancellations++; throw cancelled }
    }
    companion object {
        lateinit var pending: CompletableDeferred<List<HomeSourceItem>>
        var requests = 0
        var cancellations = 0
        fun items(range: IntRange) = range.map {
            HomeSourceItem("film$it", "Film $it", null, null, SourceContentIdentity.archiveFeatureFilm("film$it")!!)
        }
    }
}
