package com.yourname.app.ui.catalog

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.data.catalog.HomeSource
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.SourceContentIdentity
import com.yourname.app.data.playability.PlayabilityCoordinator
import com.yourname.app.data.playability.PlayabilityEvidence
import com.yourname.app.data.playability.PlayabilityRecord
import com.yourname.app.data.playability.PlayabilityState
import com.yourname.app.data.playability.PlayabilityTtl
import com.yourname.app.ui.archive.ArchiveDetailsActivity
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
        home.get().findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(home.get())
        assertEquals(2, grid(home.get()).adapter!!.itemCount)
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
}

open class SectionFixture : CatalogHomeActivity() {
    override fun createCatalogIndexStore(): com.yourname.app.data.catalog.CatalogIndexStore? = null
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