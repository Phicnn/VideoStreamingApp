package com.beswatch.app.ui.catalog

import android.app.Activity
import android.app.Dialog
import android.graphics.Rect
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.SourceContentIdentity
import com.beswatch.app.data.tmdb.TmdbLookup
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
class CatalogGenresTest {
    @Before fun reset() {
        GenreFixture.gates.clear()
        GenreFixture.cancelled = 0
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
    }

    @Test fun televisionHasSixPortraitsEqualGuttersAndGenreGapEvenWithExpandedRail() {
        val screen = screen(); val a = screen.get()
        movies(a)
        val grid = grid(a)
        assertEquals(6, (grid.layoutManager as GridLayoutManager).spanCount)
        assertEquals(View.GONE, a.findViewById<View>(R.id.catalogBrandHeader).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.catalogSectionFilters).visibility)
        assertPosterGeometry(a)
        val chips = bounds(a.findViewById(R.id.catalogGenreScroll))
        assertTrue(bounds(card(a, 0)).top - chips.bottom >= 20)
        val gaps = (0..4).map { bounds(card(a, it + 1)).left - bounds(card(a, it)).right }
        assertTrue(gaps.toString(), gaps.all { it == gaps[0] })
        assertTrue(gaps[0] >= 16)
        val before = card(a, 0).findViewById<ImageView>(R.id.myListImage).width
        assertTrue(a.findViewById<View>(R.id.catalogRailMovies).requestFocus()); layout(a)
        assertPosterGeometry(a)
        assertTrue(card(a, 0).findViewById<ImageView>(R.id.myListImage).width < before)
        screen.pause().stop().destroy()
    }

    @Test fun arrowsOnlyNavigateOkAppliesGenreAndDownEntersAVisibleCard() {
        val screen = screen(); val a = screen.get(); movies(a)
        val all = chip(a, "all")
        assertTrue(all.requestFocus())
        key(a, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(all.isSelected)
        assertEquals(19, grid(a).adapter!!.itemCount)
        val comedy = chip(a, "35")
        assertTrue(comedy.requestFocus())
        key(a, KeyEvent.KEYCODE_DPAD_CENTER); layout(a)
        assertTrue(chip(a, "35").isSelected)
        assertFalse(chip(a, "all").isSelected)
        assertEquals(3, grid(a).adapter!!.itemCount)
        assertEquals(0, (grid(a).layoutManager as GridLayoutManager).findFirstVisibleItemPosition())
        key(a, KeyEvent.KEYCODE_DPAD_DOWN); layout(a)
        val df = a.window.decorView.findFocus()
        assertTrue(grid(a).hasFocus())
        assertTrue(grid(a).findFocus()!!.getGlobalVisibleRect(Rect()))
        key(a, KeyEvent.KEYCODE_DPAD_UP); layout(a)
        assertTrue(chip(a, "35").hasFocus())
        screen.pause().stop().destroy()
    }

    @Test fun drawerListsActualGenresKeepsFocusAndRepresentsALateSelectionInTheRow() {
        val screen = screen(); val a = screen.get(); movies(a)
        val more = chip(a, "more")
        assertTrue(chip(a, "all").requestFocus()); assertGenreOverflowContrast(more, focused = false)
        val dimensions = more.width to more.height
        assertTrue(more.requestFocus()); assertGenreOverflowContrast(more, focused = true)
        assertNull(a.findViewById<LinearLayout>(R.id.catalogGenreChips).findViewWithTag<View>("genre:99"))
        val dialog = openDrawer(a)
        val root = dialog.window!!.decorView
        assertNotNull(root.findViewWithTag<View>("genre:all"))
        assertNotNull(root.findViewWithTag<View>("genre:-1"))
        assertNotNull(root.findViewWithTag<View>("genre:878"))
        assertNull(root.findViewWithTag<View>("genre:16"))
        val documentary = root.findViewWithTag<Button>("genre:99")
        assertTrue(documentary.requestFocus())
        dialogKey(dialog, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertNotNull(dialog.currentFocus)
        assertEquals(19, grid(a).adapter!!.itemCount)
        documentary.performClick(); layout(a)
        assertFalse(dialog.isShowing)
        assertTrue(chip(a, "99").isSelected)
        assertTrue(chip(a, "more").hasFocus())
        assertGenreOverflowContrast(more, focused = true)
        assertEquals(3, grid(a).adapter!!.itemCount)
        val back = openDrawer(a)
        dialogKey(back, KeyEvent.KEYCODE_BACK); layout(a)
        assertFalse(back.isShowing)
        assertTrue(chip(a, "more").hasFocus())
        assertTrue(chip(a, "99").isSelected)
        assertTrue(chip(a, "99").requestFocus())
        assertGenreOverflowContrast(more, focused = false)
        assertEquals(a.getColor(R.color.app_primary), (chip(a, "99").background.current as GradientDrawable).color!!.defaultColor)
        assertEquals(dimensions, more.width to more.height)
        screen.pause().stop().destroy()
    }

    @Test fun genreAndGridFocusSurviveDetailsReturnAndSectionSwitching() {
        val screen = screen(); val a = screen.get(); movies(a)
        chip(a, "35").performClick(); layout(a)
        assertTrue(card(a, 1).requestFocus())
        card(a, 1).performClick()
        assertNotNull(shadowOf(a).nextStartedActivity)
        screen.pause().stop().restart().start().resume().visible(); layout(a)
        assertTrue(chip(a, "35").isSelected)
        assertTrue(card(a, 1).hasFocus())
        a.findViewById<View>(R.id.catalogRailSeries).performClick(); layout(a)
        assertEquals(6, (grid(a).layoutManager as GridLayoutManager).spanCount)
        assertEquals(0, grid(a).adapter!!.itemCount)
        assertTrue(a.findViewById<TextView>(R.id.catalogEmpty).text.contains("dizi"))
        assertTrue(chip(a, "all").hasFocus())
        assertEquals(2, a.findViewById<LinearLayout>(R.id.catalogGenreChips).childCount)
        assertTrue(chip(a, "more").requestFocus()); assertGenreOverflowContrast(chip(a, "more"), focused = true)
        assertTrue(chip(a, "all").requestFocus()); assertGenreOverflowContrast(chip(a, "more"), focused = false)
        a.findViewById<View>(R.id.catalogRailMovies).performClick(); layout(a)
        assertTrue(chip(a, "35").isSelected)
        assertTrue(card(a, 1).hasFocus())
        screen.pause().stop().destroy()
    }

    @Test fun recreationRestoresGenreOpenDrawerAndItsFocusedOption() {
        val first = screen(); val a = first.get(); movies(a)
        chip(a, "35").performClick(); layout(a)
        val dialog = openDrawer(a)
        assertTrue(dialog.window!!.decorView.findViewWithTag<View>("genre:878").requestFocus())
        val saved = Bundle()
        first.pause().saveInstanceState(saved).stop().destroy()
        assertEquals("genre:878", saved.getString("catalog.genreDrawerFocus"))
        assertFalse(dialog.isShowing)
        val second = Robolectric.buildActivity(GenreFixture::class.java).create(saved).start().resume().visible()
        layout(second.get())
        val restored = ShadowDialog.getLatestDialog()
        assertTrue(restored.isShowing)
        assertEquals("genre:878", restored.currentFocus?.tag)
        assertTrue(chip(second.get(), "35").isSelected)
        dialogKey(restored, KeyEvent.KEYCODE_BACK); layout(second.get())
        assertTrue(chip(second.get(), "more").hasFocus())
        assertEquals(3, grid(second.get()).adapter!!.itemCount)
        second.pause().stop().destroy()
    }

    @Test fun asynchronousGenreCompletionDoesNotStealGridFocusOrChangeSelection() {
        val gate = CompletableDeferred<Unit>()
        GenreFixture.gates[6] = gate
        val screen = screen(); val a = screen.get(); movies(a)
        val focused = card(a, 2)
        assertTrue(focused.requestFocus())
        gate.complete(Unit); layout(a)
        assertTrue(focused.hasFocus())
        assertTrue(chip(a, "all").isSelected)
        assertEquals(19, grid(a).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }

    @Test fun stoppingDismissesDrawerAndCancelsPendingMetadata() {
        GenreFixture.gates[0] = CompletableDeferred()
        val screen = screen(); val a = screen.get(); movies(a)
        val dialog = openDrawer(a)
        screen.pause().stop()
        assertFalse(dialog.isShowing)
        assertTrue(GenreFixture.cancelled > 0)
        screen.destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun narrowTouchLayoutRetainsTwoColumnsAndBoundsTheDrawer() {
        val screen = screen(); val a = screen.get()
        a.findViewById<View>(R.id.catalogNavMovies).performClick(); layout(a)
        assertEquals(2, (grid(a).layoutManager as GridLayoutManager).spanCount)
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.catalogSectionFilters).visibility)
        val image = card(a, 0).findViewById<ImageView>(R.id.myListImage)
        assertEquals(image.width * 1.5f, image.height.toFloat(), 1f)
        val dialog = openDrawer(a)
        assertTrue(dialog.window!!.attributes.width <= a.resources.displayMetrics.widthPixels)
        assertTrue(dialog.window!!.decorView.width <= a.resources.displayMetrics.widthPixels)
        dialog.dismiss(); screen.pause().stop().destroy()
    }

    private fun assertPosterGeometry(a: Activity) {
        val firstTop = bounds(card(a, 0)).top
        val gridBounds = bounds(grid(a))
        (0..5).forEach { index ->
            val card = card(a, index)
            val image = card.findViewById<ImageView>(R.id.myListImage)
            val title = card.findViewById<TextView>(R.id.myListTitle)
            assertEquals(firstTop, bounds(card).top)
            assertEquals(image.width * 1.5f, image.height.toFloat(), 1f)
            assertTrue(bounds(image).left >= gridBounds.left && bounds(image).right <= gridBounds.right)
            assertTrue(bounds(title).top > bounds(image).bottom)
            assertEquals(Gravity.START, title.gravity and Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK)
        }
        assertTrue(bounds(card(a, 6)).top - bounds(card(a, 0)).bottom >= 20)
    }
    private fun screen() = Robolectric.buildActivity(GenreFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun movies(a: Activity) { a.findViewById<View>(R.id.catalogRailMovies).performClick(); layout(a) }
    private fun grid(a: Activity) = a.findViewById<RecyclerView>(R.id.catalogGrid)
    private fun card(a: Activity, index: Int) = grid(a).findViewHolderForAdapterPosition(index)!!.itemView
    private fun chip(a: Activity, key: String) = a.findViewById<LinearLayout>(R.id.catalogGenreChips).findViewWithTag<Button>("genre:$key")!!
    private fun bounds(view: View) = Rect().also { rect ->
        val position = IntArray(2); view.getLocationOnScreen(position)
        rect.set(position[0], position[1], position[0] + view.width, position[1] + view.height)
    }
    private fun layout(a: Activity) {
        val config = a.resources.configuration
        repeat(6) {
            val decor = a.window.decorView
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun key(a: Activity, code: Int) {
        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
    private fun dialogKey(dialog: Dialog, code: Int) {
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        shadowOf(Looper.getMainLooper()).idle()
    }
    private fun openDrawer(a: Activity): Dialog {
        val trigger = chip(a, "more")
        assertTrue(trigger.requestFocus()); trigger.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        return ShadowDialog.getLatestDialog().also { assertTrue(it.isShowing) }
    }
}

internal fun assertGenreOverflowContrast(button: Button, focused: Boolean) {
    assertEquals(focused, button.hasFocus())
    assertNull(button.backgroundTintList)
    (button as? androidx.core.view.TintableBackgroundView)?.let { assertNull(it.supportBackgroundTintList) }
    val focusDrawable = button.background.current
    val fill = if (focusDrawable is android.graphics.drawable.LayerDrawable) focusDrawable.getDrawable(1) as GradientDrawable
    else focusDrawable as GradientDrawable
    assertEquals(Color.parseColor(if (focused) "#F8F8FC" else "#282B33"), fill.color!!.defaultColor)
    assertEquals(Color.parseColor(if (focused) "#11131A" else "#FFFFFF"), button.currentTextColor)
}

class GenreFixture : SectionFixture() {
    override suspend fun loadHomeSource(source: HomeSource) = (0..18).map { index ->
        HomeSourceItem("film$index", "Fixture $index", null, null, SourceContentIdentity.archiveFeatureFilm("film$index")!!)
    }
    override suspend fun lookupCatalogueMetadata(title: String, date: String?): TmdbLookup? {
        val index = title.substringAfterLast(' ').toInt()
        try { gates[index]?.await() }
        catch (cancelled: kotlinx.coroutines.CancellationException) { GenreFixture.cancelled++; throw cancelled }
        return if (index == 18) null else TmdbLookup(null, listOf(listOf(18, 28, 35, 53, 99, 878)[index % 6]))
    }
    companion object {
        val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
        var cancelled = 0
    }
}
