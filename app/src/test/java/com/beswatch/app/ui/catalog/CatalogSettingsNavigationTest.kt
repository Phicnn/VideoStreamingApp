package com.beswatch.app.ui.catalog

import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.beswatch.app.R
import com.beswatch.app.ui.SettingsActivity
import com.beswatch.app.ui.tmdb.TmdbSearchActivity
import com.google.android.material.button.MaterialButton
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class CatalogSettingsNavigationTest {
    @Before fun reset() { LocalCatalogHomeFixture.sources = emptyList(); LocalCatalogHomeFixture.contents = emptyList() }

    @Test fun phoneHeaderOpensSettingsOnceAndReturnsToGear() = verifyNavigation()
    @Test @Config(qualifiers = "w500dp-h900dp-television-mdpi")
    fun portraitTvRailPinsSettingsAtBottomAndReturnsToGear() = verifyNavigation()
    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun wideTvRailPinsSettingsAtBottomAndReturnsToGear() = verifyNavigation()
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletRailPinsSettingsAtBottomAndReturnsToGear() = verifyNavigation()
    @Test @Config(qualifiers = "w500dp-h320dp-television-mdpi")
    fun shortTvRailScrollsSearchAbovePinnedGear() = verifyNavigation()

    private fun verifyNavigation() {
        val controller = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).setup().visible()
        val activity = controller.get()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val config = activity.resources.configuration
        fun layout() {
            val decor = activity.window.decorView
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
        layout()
        val headerGear = activity.findViewById<View>(R.id.catalogSettings)
        val railGear = activity.findViewById<View>(R.id.catalogRailSettings)
        val gear = railGear ?: headerGear
        val source = activity.findViewById<View>(R.id.catalogNavSources)
        assertEquals("Ayarlar", gear.contentDescription)
        assertTrue(gear.width >= 48 && gear.height >= 48 && gear.getGlobalVisibleRect(Rect()))
        assertTrue(source.isShown)
        assertEquals(1, listOfNotNull(headerGear, railGear).count { it.isShown })
        val navigation = activity.findViewById<ViewGroup>(R.id.catalogNavigation)
        assertEquals(if (railGear != null) 7 else 5, navigation.childCount)
        assertNotSame(navigation, gear.parent)
        val search = activity.findViewById<View>(R.id.catalogNavSearch)
        if (railGear != null) {
            assertEquals(View.GONE, headerGear.visibility)
            val rail = activity.findViewById<ViewGroup>(R.id.catalogRail)
            assertSame(rail, gear.parent)
            assertEquals(rail.height - rail.paddingBottom, gear.bottom)
            assertEquals(rail.width - rail.paddingLeft - rail.paddingRight, gear.width)
            assertEquals(48, gear.height)
            assertEquals(24, (gear as MaterialButton).iconSize)
            assertTrue(gear.left >= 0 && gear.right <= rail.width)
            val scroll = activity.findViewById<android.widget.ScrollView>(R.id.catalogNavigationScroll)
            scroll.isSmoothScrollingEnabled = false
            assertTrue(scroll.bottom <= gear.top)
            assertTrue(gear.requestFocus()); layout()
            assertEquals(176, rail.width)
            assertEquals(gear.contentDescription, gear.text)
            assertSame(search, gear.focusSearch(View.FOCUS_UP))
            assertTrue(search.requestFocus()); layout()
            val visibleSearch = Rect()
            assertTrue(search.getGlobalVisibleRect(visibleSearch))
            assertEquals(search.height, visibleSearch.height())
            assertSame(gear, search.focusSearch(View.FOCUS_DOWN))
            assertTrue(gear.requestFocus())
            val rightOfGear = gear.focusSearch(View.FOCUS_RIGHT)
            assertTrue(rightOfGear == null || rightOfGear.id != R.id.catalogSettings)
            assertFalse(gear.isSelected)
            assertTrue(activity.findViewById<View>(R.id.catalogNavHome).isSelected)
        } else {
            assertEquals(2, (gear.parent as ViewGroup).childCount)
        }
        assertTrue(gear.requestFocus()); assertTrue(gear.hasFocus())
        gear.performClick(); gear.performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().restart().start().resume().visible(); layout()
        assertTrue(gear.hasFocus())
        assertTrue(activity.findViewById<View>(R.id.catalogNavHome).isSelected)
        activity.findViewById<View>(R.id.catalogNavSearch).performClick()
        assertEquals(TmdbSearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        controller.pause().stop().destroy()
    }
}
