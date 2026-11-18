package com.beswatch.app.ui.catalog

import android.app.Activity
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.SourceContentIdentity
import com.beswatch.app.data.tmdb.TmdbLookup
import com.beswatch.app.ui.tmdb.TmdbSearchActivity
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class CatalogDiscoverTest {
    @Before fun reset() {
        DiscoverFixture.loads = 0
        DiscoverFixture.gates.clear()
        DiscoverFixture.favorDocumentary = false
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun referenceHierarchyHasSeparatedSegmentsAndSixCompletePortraitsWithMorePresent() {
        val screen = screen(); val a = screen.get(); discover(a)
        val hierarchy = listOf(R.id.catalogBrandHeader, R.id.catalogNotice, R.id.catalogHeading,
            R.id.catalogSectionFilters, R.id.catalogGenreHeader, R.id.catalogGenreRow, R.id.catalogContentsHeader, R.id.catalogGrid)
        hierarchy.filter { a.findViewById<View>(it).visibility == View.VISIBLE }
            .zipWithNext()
            .forEach { (before, after) -> assertTrue(bounds(a.findViewById(before)).bottom <= bounds(a.findViewById(after)).top) }
        assertEquals("Keşfet", a.findViewById<TextView>(R.id.catalogHeading).text.toString())
        assertEquals("Ara", a.findViewById<View>(R.id.catalogSettings).contentDescription)
        assertEquals("Tümü · Tümü", summary(a))
        assertEquals(0, a.resources.getIdentifier("catalogClearFilters", "id", a.packageName))
        assertTrue(bounds(a.findViewById(R.id.catalogNavMovies)).left - bounds(a.findViewById(R.id.catalogFilterAll)).right >= 8)
        assertTrue(bounds(a.findViewById(R.id.catalogNavSeries)).left - bounds(a.findViewById(R.id.catalogNavMovies)).right >= 8)
        val selected = a.findViewById<Button>(R.id.catalogFilterAll)
        assertTrue(selected.requestFocus())
        assertTrue(selected.isSelected && selected.hasFocus())
        assertEquals(a.getColor(R.color.app_primary), (selected.background.current as GradientDrawable).color!!.defaultColor)
        assertEquals(6, manager(a).spanCount)
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.catalogMore).visibility)
        val gap = bounds(card(a, 1)).left - bounds(card(a, 0)).right
        for (index in 0..5) {
            val image = card(a, index).findViewById<ImageView>(R.id.myListImage)
            assertEquals(image.width * 1.5f, image.height.toFloat(), 1f)
            val title = card(a, index).findViewById<TextView>(R.id.myListTitle)
            assertTrue("caption $index ${bounds(title)} outside grid ${bounds(grid(a))}", bounds(title).bottom <= bounds(grid(a)).bottom)
            assertEquals(bounds(card(a, 0)).top, bounds(card(a, index)).top)
            if (index > 0) assertEquals(gap, bounds(card(a, index)).left - bounds(card(a, index - 1)).right)
        }
        assertTrue(bounds(card(a, 0)).top - bounds(a.findViewById(R.id.catalogContentsHeader)).bottom >= 16)
        screen.pause().stop().destroy()
    }

    @Test fun typeArrowsOnlyMoveFocusAndOkFiltersInsideDiscoverWithoutReloads() {
        val screen = screen(); val a = screen.get(); discover(a)
        val all = a.findViewById<Button>(R.id.catalogFilterAll)
        assertTrue(all.requestFocus()); key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(all.isSelected)
        assertEquals(21, grid(a).adapter!!.itemCount)
        assertTrue(a.findViewById<View>(R.id.catalogNavMovies).hasFocus())
        key(a, KeyEvent.KEYCODE_DPAD_CENTER); layout(a)
        assertEquals(19, grid(a).adapter!!.itemCount)
        assertTrue(a.findViewById<View>(R.id.catalogNavMovies).isSelected)
        assertTrue(a.findViewById<View>(R.id.catalogNavDiscover).isSelected)
        assertEquals("Keşfet", a.findViewById<TextView>(R.id.catalogHeading).text.toString())
        assertEquals("Filmler · Tümü", summary(a))
        a.findViewById<View>(R.id.catalogNavSeries).performClick(); layout(a)
        assertEquals(0, grid(a).adapter!!.itemCount)
        assertTrue(a.findViewById<TextView>(R.id.catalogEmpty).text.contains("dizi"))
        assertEquals("Diziler · Tümü", summary(a))
        assertEquals(2, DiscoverFixture.loads)
        screen.pause().stop().destroy()
    }

    @Test fun eachAllFilterResetsOnlyItsOwnSelectionAndResetsGridToTheTop() {
        val screen = screen(); val a = screen.get(); discover(a)
        manager(a).scrollToPositionWithOffset(12, -10); layout(a)
        a.findViewById<View>(R.id.catalogNavMovies).performClick(); layout(a)
        assertEquals(0, manager(a).findFirstVisibleItemPosition())
        chooseGenre(a, "35")
        assertEquals(3, grid(a).adapter!!.itemCount)
        assertEquals("Filmler · Komedi", summary(a))
        chooseGenre(a, "all")
        assertEquals(19, grid(a).adapter!!.itemCount)
        assertEquals("Filmler · Tümü", summary(a))
        chooseGenre(a, "35")
        a.findViewById<View>(R.id.catalogFilterAll).performClick(); layout(a)
        assertEquals(3, grid(a).adapter!!.itemCount)
        assertEquals("Tümü · Komedi", summary(a))
        chooseGenre(a, "all")
        assertEquals(21, grid(a).adapter!!.itemCount)
        assertEquals(0, manager(a).findFirstVisibleItemPosition())
        assertEquals("Tümü · Tümü", summary(a))
        assertTrue(a.findViewById<View>(R.id.catalogFilterAll).isSelected)
        assertEquals(2, DiscoverFixture.loads)
        screen.pause().stop().destroy()
    }

    @Test fun detailsReturnAndRecreationKeepKindGenreAndSelectedCard() {
        val first = screen(); val a = first.get(); discover(a)
        a.findViewById<View>(R.id.catalogNavMovies).performClick(); layout(a); chooseGenre(a, "35")
        assertTrue(card(a, 1).requestFocus()); card(a, 1).performClick()
        assertNotNull(shadowOf(a).nextStartedActivity)
        first.pause().stop().restart().start().resume().visible(); layout(a)
        assertTrue(card(a, 1).hasFocus())
        assertEquals("Filmler · Komedi", summary(a))
        val saved = Bundle(); first.pause().saveInstanceState(saved).stop().destroy()
        val second = Robolectric.buildActivity(DiscoverFixture::class.java).create(saved).start().resume().visible()
        layout(second.get())
        assertEquals("Filmler · Komedi", summary(second.get()))
        assertTrue(second.get().findViewById<View>(R.id.catalogNavMovies).isSelected)
        assertEquals(3, grid(second.get()).adapter!!.itemCount)
        assertTrue(card(second.get(), 1).hasFocus())
        val legacy = Bundle(); second.pause().saveInstanceState(legacy).stop().destroy()
        legacy.getBundle("catalog.sections")!!.getBundle("discover")!!.putString("catalog.focusTarget", "discover:clear")
        val older = Robolectric.buildActivity(DiscoverFixture::class.java).create(legacy).start().resume().visible()
        layout(older.get())
        assertEquals("Filmler · Komedi", summary(older.get()))
        // Robolectric can leave Activity.currentFocus unset although the decor owns the focus.
        val actualFocus = older.get().window.decorView.findFocus()
        val focusPath = generateSequence(actualFocus) { it.parent as? View }.joinToString(" > ") {
            "${it.javaClass.simpleName}#${it.id}/${it.visibility}/attached=${it.isAttachedToWindow}"
        }
        val decor = older.get().window.decorView
        val kind = older.get().findViewById<View>(R.id.catalogNavMovies)
        val section = older.get().findViewById<View>(R.id.catalogDiscover)
        assertTrue("Restored focus path: $focusPath; rootFocus=${decor.findFocus()?.id}; " +
            "kind=${kind.isShown}/${kind.hasFocus()}/${kind.width}x${kind.height}; " +
            "section=${section.isShown}/${section.width}x${section.height}; " +
            "decor=${decor.visibility}/${decor.isAttachedToWindow}; lifecycle=${older.get().lifecycle.currentState}", actualFocus?.isShown == true)
        older.pause().stop().destroy()
    }

    @Test fun searchUsesCommonRouteRestoresItsHeaderTargetAndBackReturnsHome() {
        val screen = screen(); val a = screen.get(); discover(a)
        val search = a.findViewById<View>(R.id.catalogSettings)
        assertTrue(search.requestFocus()); key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(a.findViewById<View>(R.id.catalogFilterAll).hasFocus())
        key(a, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(chip(a, "all").hasFocus())
        val overflow = a.findViewById<Button>(R.id.catalogGenreOverflow)
        assertGenreOverflowContrast(overflow, focused = false)
        val dimensions = overflow.width to overflow.height
        assertTrue(overflow.requestFocus()); assertGenreOverflowContrast(overflow, focused = true)
        overflow.performClick(); shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)); layout(a)
        assertTrue(overflow.hasFocus()); assertGenreOverflowContrast(overflow, focused = true)
        key(a, KeyEvent.KEYCODE_DPAD_UP)
        assertTrue(a.findViewById<View>(R.id.catalogFilterAll).hasFocus())
        assertGenreOverflowContrast(overflow, focused = false)
        assertEquals(dimensions, overflow.width to overflow.height)
        assertTrue(search.requestFocus()); search.performClick(); search.performClick()
        assertEquals(TmdbSearchActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        assertNull(shadowOf(a).nextStartedActivity)
        screen.pause().stop().restart().start().resume().visible(); layout(a)
        assertTrue(search.hasFocus())
        a.onBackPressedDispatcher.onBackPressed(); layout(a)
        assertTrue(a.findViewById<View>(R.id.catalogNavHome).isSelected)
        assertEquals(View.GONE, a.findViewById<View>(R.id.catalogGenreHeader).visibility)
        screen.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun narrowViewportPinsOverflowAndKeepsLateSelectedGenreFullyVisible() {
        val screen = screen(); val a = screen.get(); discover(a)
        chooseGenre(a, "878")
        assertEquals(2, manager(a).spanCount)
        assertEquals("Tümü · Bilim Kurgu", summary(a))
        val scroll = a.findViewById<View>(R.id.catalogGenreScroll)
        val selected = chip(a, "878")
        val overflow = a.findViewById<View>(R.id.catalogGenreOverflow)
        assertTrue(selected.isSelected)
        assertTrue(bounds(selected).left >= bounds(scroll).left && bounds(selected).right <= bounds(scroll).right)
        assertTrue(overflow.getGlobalVisibleRect(Rect()))
        assertTrue(bounds(overflow).right <= a.resources.displayMetrics.widthPixels)
        val chips = a.findViewById<LinearLayout>(R.id.catalogGenreChips)
        assertTrue(chips.width <= scroll.width)
        assertTrue(selected.requestFocus()); key(a, KeyEvent.KEYCODE_DPAD_DOWN); layout(a)
        assertTrue(grid(a).hasFocus())
        val image = card(a, 0).findViewById<ImageView>(R.id.myListImage)
        assertEquals(image.width * 1.5f, image.height.toFloat(), 1f)
        screen.pause().stop().destroy()
    }

    @Test fun asyncGenresDoNotStealGridFocusAndRailRightReturnsToSelectedCard() {
        val gate = CompletableDeferred<Unit>(); DiscoverFixture.gates[6] = gate
        val later = CompletableDeferred<Unit>(); DiscoverFixture.gates[12] = later
        val screen = screen(); val a = screen.get(); discover(a)
        assertTrue(card(a, 4).requestFocus())
        gate.complete(Unit); layout(a)
        assertTrue(card(a, 4).hasFocus())
        val overflow = a.findViewById<Button>(R.id.catalogGenreOverflow)
        assertTrue(overflow.requestFocus()); later.complete(Unit); layout(a)
        assertTrue(overflow.hasFocus()); assertGenreOverflowContrast(overflow, focused = true)
        manager(a).scrollToPositionWithOffset(6, 0); layout(a)
        assertTrue(card(a, 6).requestFocus()); key(a, KeyEvent.KEYCODE_DPAD_LEFT); layout(a)
        assertTrue(a.findViewById<View>(R.id.catalogRail).hasFocus())
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT); layout(a)
        assertTrue(card(a, 6).hasFocus())
        assertTrue(a.findViewById<View>(R.id.catalogFilterAll).isSelected)
        screen.pause().stop().destroy()
    }

    @Test fun genreReorderingPreservesFocusedPillWithoutApplyingItsFilter() {
        DiscoverFixture.favorDocumentary = true
        val gate = CompletableDeferred<Unit>(); DiscoverFixture.gates[6] = gate
        val screen = screen(); val a = screen.get(); discover(a)
        val focused = chip(a, "35"); assertTrue(focused.requestFocus())
        gate.complete(Unit); layout(a)
        assertSame(focused, chip(a, "35"))
        assertTrue(focused.hasFocus())
        assertTrue(chip(a, "all").isSelected)
        assertEquals(21, grid(a).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }

    private fun screen() = Robolectric.buildActivity(DiscoverFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun discover(a: Activity) { a.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(a) }
    private fun grid(a: Activity) = a.findViewById<RecyclerView>(R.id.catalogGrid)
    private fun manager(a: Activity) = grid(a).layoutManager as GridLayoutManager
    private fun card(a: Activity, position: Int) = grid(a).findViewHolderForAdapterPosition(position)!!.itemView
    private fun chip(a: Activity, id: String) = a.findViewById<LinearLayout>(R.id.catalogGenreChips).findViewWithTag<Button>("genre:$id")!!
    private fun summary(a: Activity) = a.findViewById<TextView>(R.id.catalogFilterSummary).text.toString()
    private fun bounds(view: View) = Rect().also { rect ->
        val position = IntArray(2); view.getLocationOnScreen(position)
        rect.set(position[0], position[1], position[0] + view.width, position[1] + view.height)
    }
    private fun chooseGenre(a: Activity, id: String) {
        a.findViewById<View>(R.id.catalogGenreOverflow).performClick(); shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        dialog.window!!.decorView.findViewWithTag<View>("genre:$id").performClick(); layout(a)
    }
    private fun layout(a: Activity) {
        val config = a.resources.configuration
        repeat(6) {
            a.window.decorView.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            a.window.decorView.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun key(a: Activity, code: Int) {
        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}

class DiscoverFixture : SectionFixture() {
    override fun readHomeSources() = super.readHomeSources() + HomeSource("playlist", "https://example.org/list.m3u", HomeProvider.M3U)
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> {
        loads++
        return if (source.provider == HomeProvider.M3U) (0..1).map {
            HomeSourceItem("video$it", "Unclassified $it", null, "https://example.org/video$it.mp4", SourceContentIdentity.pending(ContentProvider.M3U))
        } else (0..18).map {
            HomeSourceItem("film$it", "Fixture $it", null, null, SourceContentIdentity.archiveFeatureFilm("film$it")!!)
        }
    }
    override suspend fun lookupCatalogueMetadata(title: String, date: String?): TmdbLookup? {
        if (!title.startsWith("Fixture ")) return null
        val index = title.substringAfterLast(' ').toInt()
        gates[index]?.await()
        if (index == 18) return null
        val id = if (favorDocumentary && index >= 6) 99 else listOf(18, 28, 35, 53, 99, 878)[index % 6]
        return TmdbLookup(null, listOf(id))
    }
    companion object {
        val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
        var loads = 0
        var favorDocumentary = false
    }
}
