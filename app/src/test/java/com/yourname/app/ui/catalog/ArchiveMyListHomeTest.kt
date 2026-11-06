package com.yourname.app.ui.catalog

import android.app.Activity
import android.graphics.Rect
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.Button
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.ui.archive.ArchiveMyListActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveMyListHomeTest {
    @Test fun compactNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun expandedNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()
    @Test @Config(qualifiers = "w500dp-h900dp-television-mdpi")
    fun compactTvNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()
    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun expandedTvNavigationOpensListOnceAndRestoresItsFocus() = verifyNavigation()

    @Test fun listNavigationPreservesGridOffsetAndSurvivesRecreation() {
        // The grid is backed by verified source content now, so seed enough rows to scroll past.
        LocalCatalogHomeFixture.sources = listOf(
            com.yourname.app.data.catalog.HomeSource("archive", "https://archive.org/details/feature_films",
                com.yourname.app.data.catalog.HomeProvider.ARCHIVE))
        LocalCatalogHomeFixture.contents = (0 until 12).map { index ->
            com.yourname.app.data.catalog.HomeSourceItem(
                "film$index", "Film $index", null, null,
                com.yourname.app.data.catalog.SourceContentIdentity.archiveFeatureFilm("film$index")!!)
        }
        val home = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        val manager = activity.findViewById<RecyclerView>(R.id.catalogGrid).layoutManager as GridLayoutManager
        manager.scrollToPositionWithOffset(8, -24)
        layout(activity)
        val position = manager.findFirstVisibleItemPosition()
        val offset = manager.findViewByPosition(position)!!.top
        activity.findViewById<Button>(R.id.catalogNavMyList).apply { requestFocus(); performClick() }
        home.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals(position, manager.findFirstVisibleItemPosition())
        assertEquals(offset, manager.findViewByPosition(position)!!.top)
        assertTrue(activity.findViewById<View>(R.id.catalogNavMyList).hasFocus())
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        assertTrue(recreated.get().findViewById<View>(R.id.catalogNavMyList).hasFocus())
        recreated.pause().stop().destroy()
    }

    private fun verifyNavigation() {
        val home = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).setup().visible()
        val activity = home.get()
        layout(activity)
        val button = activity.findViewById<Button>(R.id.catalogNavMyList)
        button.requestFocus()
        layout(activity)
        assertEquals(activity.getString(R.string.archive_my_list), button.text.toString())
        assertTrue(button.width >= 48 && button.height >= 48 && button.getGlobalVisibleRect(Rect()))
        button.requestFocus()
        button.performClick()
        button.performClick()
        assertEquals(ArchiveMyListActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertTrue(button.isEnabled && button.hasFocus())
        assertTrue(activity.findViewById<View>(R.id.catalogNavHome).isSelected)
        home.pause().stop().destroy()
    }

    private fun layout(activity: Activity) {
        val decor = activity.window.decorView
        val root = ReflectionHelpers.callInstanceMethod<Any>(decor, "getViewRootImpl")
        Shadow.extract<ShadowViewRootImpl>(root).callWindowFocusChanged(true)
        val config = activity.resources.configuration
        repeat(3) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
