package com.yourname.app.ui.catalog

import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.InputEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.data.catalog.CatalogItem
import com.yourname.app.data.catalog.CatalogRepository
import com.yourname.app.data.catalog.CatalogType
import com.yourname.app.data.catalog.HomeSources
import com.yourname.app.data.catalog.LocalDemoCatalogRepository
import com.yourname.app.data.catalog.SourceRegistryStore
import com.yourname.app.data.playability.PlayabilityCoordinator
import com.yourname.app.data.playability.PlayabilityEvidence
import com.yourname.app.data.playability.PlayabilityRecord
import com.yourname.app.data.playability.PlayabilityState
import com.yourname.app.data.playability.PlayabilityTtl
import com.yourname.app.ui.MainActivity
import com.yourname.app.ui.SourceManagementActivity
import com.yourname.app.ui.archive.ArchiveCatalogActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class CatalogActivitiesTest {
    private val items = LocalDemoCatalogRepository().getItems()

    @Test fun touchOpensMovieAndSeriesDetailsWithOnlyStableIdentity() {
        val home = home()
        for (type in CatalogType.values()) {
            val index = items.indexOfFirst { it.type == type }
            val card = grid(home.get()).findViewHolderForAdapterPosition(index)!!.itemView
            touch(card)
            val intent = shadowOf(home.get()).nextStartedActivity
            assertEquals(CatalogDetailsActivity::class.java.name, intent.component!!.className)
            assertEquals(setOf(CatalogDetailsActivity.EXTRA_ITEM_ID), intent.extras!!.keySet())
            assertEquals(items[index].id, intent.getStringExtra(CatalogDetailsActivity.EXTRA_ITEM_ID))
            home.pause().stop()
            val details = Robolectric.buildActivity(CatalogDetailsActivity::class.java, intent).setup().visible()
            layout(details.get())
            assertEquals(items[index].title, text(details, R.id.catalogDetailTitle))
            assertEquals(items[index].summary, text(details, R.id.catalogDetailSummary))
            assertTrue(text(details, R.id.catalogDetailMetadata).contains(items[index].year.toString()))
            assertTrue(text(details, R.id.catalogDetailMetadata).contains(items[index].genre))
            assertEquals(View.GONE, details.get().findViewById<View>(R.id.catalogUnavailable).visibility)
            details.pause().stop().destroy()
            home.restart().start().resume().visible(); layout(home.get())
        }
        home.pause().stop().destroy()
    }

    @Test fun missingBlankAndUnknownDetailsIdentitiesShowUnavailableAndWorkingBack() {
        for (id in listOf(null, "", " ", "unknown")) {
            val intent = Intent(RuntimeEnvironment.getApplication(), CatalogDetailsActivity::class.java)
            if (id != null) intent.putExtra(CatalogDetailsActivity.EXTRA_ITEM_ID, id)
            val details = Robolectric.buildActivity(CatalogDetailsActivity::class.java, intent).setup().visible()
            layout(details.get())
            assertEquals(View.VISIBLE, details.get().findViewById<View>(R.id.catalogUnavailable).visibility)
            assertEquals(View.GONE, details.get().findViewById<View>(R.id.catalogDetailContent).visibility)
            assertTrue(text(details, R.id.catalogUnavailable).isNotBlank())
            details.get().findViewById<Button>(R.id.catalogBack).performClick()
            assertTrue(details.get().isFinishing)
            details.pause().stop().destroy()
        }
    }

    @Test fun emptyCatalogueStillReachesLegacyUrlScreen() {
        val home = Robolectric.buildActivity(EmptyCatalogHomeActivity::class.java).setup().visible()
        home.get().findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(home.get())
        assertEquals(0, grid(home.get()).adapter!!.itemCount)
        assertEquals(View.GONE, grid(home.get()).visibility)
        assertEquals(View.VISIBLE, home.get().findViewById<View>(R.id.catalogEmpty).visibility)
        val legacy = home.get().findViewById<Button>(R.id.catalogNavSources)
        assertTrue(legacy.hasFocus())
        legacy.performClick()
        assertEquals(MainActivity::class.java.name, shadowOf(home.get()).nextStartedActivity.component!!.className)
        home.pause().stop().destroy()
    }

    @Test fun dpadMovesBetweenCardsActivatesDetailsAndBothHeaderActionsWithoutTrap() {
        val home = home()
        val activity = home.get()
        val first = grid(activity).findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(first.hasFocus())
        val background = first.background as StateListDrawable
        val focusedAppearance = background.current
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(items[1].id, activity.window.decorView.findFocus()!!.tag)
        assertNotSame(focusedAppearance, background.current)
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(items[1].id, intent.getStringExtra(CatalogDetailsActivity.EXTRA_ITEM_ID))
        home.pause().stop()
        val details = Robolectric.buildActivity(CatalogDetailsActivity::class.java, intent).setup().visible()
        layout(details.get())
        key(details.get(), KeyEvent.KEYCODE_BACK)
        assertTrue(details.get().isFinishing)
        details.pause().stop().destroy()
        home.restart().start().resume().visible()
        layout(activity)
        assertEquals(items[1].id, activity.window.decorView.findFocus()!!.tag)
        activity.findViewById<View>(R.id.catalogNavSources).requestFocus()
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavSources).hasFocus())
        activity.findViewById<View>(R.id.catalogNavHome).performClick(); layout(activity)
        val archive = activity.findViewById<Button>(R.id.catalogArchive)
        archive.requestFocus(); layout(activity)
        assertTrue(archive.getGlobalVisibleRect(Rect()))
        key(activity, KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue(activity.findViewById<View>(R.id.catalogLegacy).hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(MainActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogLegacy).hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(archive.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        val sourceManagement = shadowOf(activity).nextStartedActivity
        assertEquals(SourceManagementActivity::class.java.name, sourceManagement.component!!.className)
        assertEquals(ArchiveSource.CANONICAL_URL, sourceManagement.getStringExtra("source.registry.url"))
        assertFalse(archive.isEnabled)
        archive.performClick(); assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(archive.isEnabled && archive.hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun savedArchiveRegistryOpensArchiveCatalogueInsteadOfSourceManagement() {
        val context = RuntimeEnvironment.getApplication()
        SourceRegistryStore(context).confirm(requireNotNull(HomeSources.fromUrl(ArchiveSource.CANONICAL_URL)), 0).getOrThrow()
        val home = home()
        home.get().findViewById<Button>(R.id.catalogArchive).performClick()
        val intent = shadowOf(home.get()).nextStartedActivity
        assertEquals(ArchiveCatalogActivity::class.java.name, intent.component!!.className)
        assertNull(intent.getStringExtra("source.registry.url"))
        home.pause().stop().destroy()
    }

    @Test fun phoneUsesTwoColumnsAndStackedScrollableDetails() {
        verifyPresentation(2, LinearLayout.VERTICAL)
    }

    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun expandedUsesFourColumnsAndSideBySideDetails() {
        verifyPresentation(4, LinearLayout.HORIZONTAL)
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun televisionWidthUsesFiveColumnsAndSideBySideDetails() {
        verifyPresentation(5, LinearLayout.HORIZONTAL)
        assertEquals(40, RuntimeEnvironment.getApplication().resources.getDimensionPixelSize(R.dimen.catalog_gutter))
    }

    @Test fun scrolledSelectionSurvivesDetailsBackAndHomeRecreationAtExactOffset() {
        val home = home()
        val list = grid(home.get())
        val manager = list.layoutManager as GridLayoutManager
        manager.scrollToPositionWithOffset(8, -24)
        layout(home.get())
        val card = list.findViewHolderForAdapterPosition(10)!!.itemView
        card.requestFocus()
        layout(home.get())
        val firstPosition = manager.findFirstVisibleItemPosition()
        val firstOffset = manager.findViewByPosition(firstPosition)!!.top
        card.performClick()
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause().stop()
        val details = Robolectric.buildActivity(CatalogDetailsActivity::class.java, intent).setup().visible()
        layout(details.get())
        key(details.get(), KeyEvent.KEYCODE_BACK)
        assertTrue(details.get().isFinishing)
        details.pause().stop().destroy()
        home.restart().start().resume().visible()
        layout(home.get())
        assertEquals(items[10].id, home.get().window.decorView.findFocus()!!.tag)
        assertEquals(firstPosition, manager.findFirstVisibleItemPosition())
        assertEquals(firstOffset, manager.findViewByPosition(firstPosition)!!.top)
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        val restored = grid(recreated.get()).layoutManager as GridLayoutManager
        assertEquals(items[10].id, recreated.get().window.decorView.findFocus()!!.tag)
        assertEquals(firstPosition, restored.findFirstVisibleItemPosition())
        assertEquals(firstOffset, restored.findViewByPosition(firstPosition)!!.top)
        recreated.pause().stop().destroy()
    }

    @Test fun widthChangeRetainsLogicalSelectionWithNewColumnCount() {
        val home = home()
        val manager = grid(home.get()).layoutManager as GridLayoutManager
        manager.scrollToPositionWithOffset(8, 0)
        layout(home.get())
        grid(home.get()).findViewHolderForAdapterPosition(10)!!.itemView.requestFocus()
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        RuntimeEnvironment.setQualifiers("w800dp-h1280dp-mdpi")
        val expanded = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        layout(expanded.get())
        assertEquals(4, (grid(expanded.get()).layoutManager as GridLayoutManager).spanCount)
        assertEquals(items[10].id, expanded.get().window.decorView.findFocus()!!.tag)
        assertTrue(expanded.get().window.decorView.findFocus()!!.getGlobalVisibleRect(Rect()))
        expanded.pause().stop().destroy()
    }

    @Test fun legacyHeaderFocusSurvivesRecreation() {
        val home = home()
        home.get().findViewById<View>(R.id.catalogNavHome).performClick(); layout(home.get())
        home.get().findViewById<View>(R.id.catalogLegacy).requestFocus()
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        assertTrue(recreated.get().findViewById<View>(R.id.catalogLegacy).hasFocus())
        recreated.pause().stop().destroy()
    }

    @Test fun detailsRecreationRetainsSeriesIdentityAndMetadata() {
        val series = items.first { it.type == CatalogType.SERIES }
        val intent = CatalogDetailsActivity.intent(RuntimeEnvironment.getApplication(), series.id)
        val details = Robolectric.buildActivity(CatalogDetailsActivity::class.java, intent).setup().visible()
        val state = Bundle()
        details.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(CatalogDetailsActivity::class.java, intent).create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        assertEquals(series.title, text(recreated, R.id.catalogDetailTitle))
        assertEquals(series.summary, text(recreated, R.id.catalogDetailSummary))
        assertEquals("${series.seasonCount} sezon", text(recreated, R.id.catalogDetailLength))
        recreated.pause().stop().destroy()
    }

    @Test fun mobileAndTvLaunchersResolveHomeWithOptionalInputFeaturesAndLocalBanner() {
        val context = RuntimeEnvironment.getApplication()
        for (category in listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(context.packageName)
            assertEquals(CatalogHomeActivity::class.java.name, context.packageManager.resolveActivity(intent, 0)!!.activityInfo.name)
        }
        val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_CONFIGURATIONS)
        for (name in listOf("android.software.leanback", "android.hardware.touchscreen")) {
            val feature = info.reqFeatures!!.first { it.name == name }
            assertEquals(0, feature.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED)
        }
        assertNotNull(context.packageManager.getApplicationBanner(context.applicationInfo))
    }

    private fun home() = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java).setup().visible().also { layout(it.get()); it.get().findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(it.get()); grid(it.get()).findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
    private fun grid(activity: CatalogHomeActivity) = activity.findViewById<RecyclerView>(R.id.catalogGrid)
    private fun text(controller: ActivityController<CatalogDetailsActivity>, id: Int) = controller.get().findViewById<TextView>(id).text.toString()

    private fun verifyPresentation(columns: Int, orientation: Int) {
        val home = home()
        assertEquals(columns, (grid(home.get()).layoutManager as GridLayoutManager).spanCount)
        val card = grid(home.get()).findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.width >= 48 && card.height >= 48)
        assertTrue(card.getGlobalVisibleRect(Rect()))
        val details = Robolectric.buildActivity(CatalogDetailsActivity::class.java,
            CatalogDetailsActivity.intent(home.get(), items[0].id)).setup().visible()
        layout(details.get())
        assertEquals(orientation, details.get().findViewById<LinearLayout>(R.id.catalogDetailContent).orientation)
        assertTrue(details.get().findViewById<View>(R.id.catalogBack).getGlobalVisibleRect(Rect()))
        assertTrue(details.get().findViewById<View>(R.id.catalogDetailText).width > 0)
        details.pause().stop().destroy()
        home.pause().stop().destroy()
    }

    private fun layout(activity: android.app.Activity) {
        val decor = activity.window.decorView
        val root = ReflectionHelpers.callInstanceMethod<Any>(decor, "getViewRootImpl")
        Shadow.extract<ShadowViewRootImpl>(root).callWindowFocusChanged(true)
        val config = activity.resources.configuration
        repeat(2) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun key(activity: android.app.Activity, keyCode: Int) {
        // Deliver through ViewRoot's input stages, which perform default D-pad focus navigation.
        val root = ReflectionHelpers.callInstanceMethod<Any>(activity.window.decorView, "getViewRootImpl")
        ReflectionHelpers.callInstanceMethod<Unit>(root, "dispatchInputEvent", ClassParameter.from(InputEvent::class.java, KeyEvent(KeyEvent.ACTION_DOWN, keyCode)))
        ReflectionHelpers.callInstanceMethod<Unit>(root, "dispatchInputEvent", ClassParameter.from(InputEvent::class.java, KeyEvent(KeyEvent.ACTION_UP, keyCode)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun touch(view: View) {
        val time = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, view.width / 2f, view.height / 2f, 0)
        val up = MotionEvent.obtain(time, time + 10, MotionEvent.ACTION_UP, view.width / 2f, view.height / 2f, 0)
        assertTrue(view.dispatchTouchEvent(down))
        assertTrue(view.dispatchTouchEvent(up))
        down.recycle()
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}

open class LocalCatalogHomeFixture : CatalogHomeActivity() {
    override fun createCatalogIndexStore(): com.yourname.app.data.catalog.CatalogIndexStore? = null
    override fun readHomeSources() = emptyList<com.yourname.app.data.catalog.HomeSource>()
    // Shelves stay hermetic: otherwise the direct-URL gate would probe the network and render no
    // card. Production still receives the real coordinator from the activity's default factory.
    override fun createPlayabilityCoordinator() = PlayabilityCoordinator(
        verifier = { source, item -> PlayabilityRecord(source.key, source.provider, item.id,
            PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, System.currentTimeMillis(),
            PlayabilityTtl.of(source.provider)) })
    override suspend fun loadContinueItems() = emptyList<com.yourname.app.data.archive.ArchiveEntry>()
    override suspend fun loadHomeFavorites() = emptyList<com.yourname.app.data.archive.ArchiveEntry>()
    override suspend fun loadContinueThumbnail(identifier: String): android.graphics.Bitmap? = null
}

class EmptyCatalogHomeActivity : LocalCatalogHomeFixture() {
    override fun createRepository(): CatalogRepository = object : CatalogRepository {
        override fun getItems(): List<CatalogItem> = emptyList()
        override fun findById(id: String): CatalogItem? = null
    }
}
