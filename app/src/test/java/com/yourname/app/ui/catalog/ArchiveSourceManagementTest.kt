package com.yourname.app.ui.catalog

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.Button
import com.yourname.app.R
import com.yourname.app.data.archive.*
import com.yourname.app.data.catalog.*
import com.yourname.app.ui.SourceManagementActivity
import com.yourname.app.ui.archive.ArchiveCatalogActivity
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveSourceManagementTest {
    @Before fun reset() {
        val app = RuntimeEnvironment.getApplication()
        listOf("archive_source", "source_registry", "submitted_url_history").forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        RegistryHomeFixture.starts.clear()
    }
    @Test fun manageOpensExplicitManagerOnceWithoutSavingArchiveAndRestoresFocus() {
        val home = screen(); val a = home.get()
        val button = a.findViewById<View>(R.id.catalogManageSource)
        assertTrue(button.requestFocusFromTouch()); button.performClick(); button.performClick()
        assertEquals(SourceManagementActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        assertNull(shadowOf(a).nextStartedActivity)
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        assertNull(SavedArchiveSourceStore(a).getSavedUrl())
        home.pause().stop().restart().start().resume().visible(); layout(a)
        assertTrue(button.hasFocus())
        home.pause().stop().destroy()
    }
    @Test fun absentArchiveRoutesAnalysisWithoutImplicitSaveAndGuardsLaunch() {
        val home = screen(); val a = home.get()
        val button = a.findViewById<Button>(R.id.catalogArchive)
        button.performClick(); button.performClick()
        assertEquals(SourceManagementActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        assertNull(shadowOf(a).nextStartedActivity)
        assertTrue(SourceRegistryStore(a).read().isEmpty()); assertNull(SavedArchiveSourceStore(a).getSavedUrl())
        home.pause().stop().destroy()
    }
    @Test fun existingEvenDisabledArchiveOpensCatalogueAndRemovalDoesNotReimportLegacy() {
        val app = RuntimeEnvironment.getApplication(); SavedArchiveSourceStore(app).save().getOrThrow()
        val registry = SourceRegistryStore(app)
        registry.setEnabled(registry.read().single().source.key, false).getOrThrow()
        val home = screen(); val a = home.get()
        a.findViewById<View>(R.id.catalogArchive).performClick()
        assertEquals(ArchiveCatalogActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        home.pause().stop(); registry.remove("archive").getOrThrow()
        home.restart().start().resume().visible(); layout(a)
        assertEquals(a.getString(R.string.catalog_archive_add), a.findViewById<Button>(R.id.catalogArchive).text)
        a.findViewById<View>(R.id.catalogArchive).performClick()
        assertEquals(SourceManagementActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        assertTrue(registry.read().isEmpty()); assertNotNull(SavedArchiveSourceStore(a).getSavedUrl())
        home.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi")
    fun televisionManagementTargetRetainsMinimumBounds() {
        val home = screen(); val button = home.get().findViewById<View>(R.id.catalogManageSource)
        assertTrue(button.width >= 48 && button.height >= 48)
        home.pause().stop().destroy()
    }
    @Test fun homeIgnoresHistoryLoadsOnlyEnabledRegistryAndRefreshesOnlyChangedSource() {
        val app=RuntimeEnvironment.getApplication(); val registry=SourceRegistryStore(app)
        val first=HomeSources.fromUrl("https://example.org/one.m3u")!!
        val second=HomeSources.fromUrl("https://example.org/two.m3u")!!
        registry.confirm(first,1).getOrThrow(); registry.confirm(second,2).getOrThrow()
        SubmittedUrlHistoryStore(app).add("https://tilvids.com/").getOrThrow()
        val home=screen(); val a=home.get()
        assertEquals(listOf(first.key,second.key),RegistryHomeFixture.starts)
        home.pause().stop()
        registry.analyzed(first.key,registry.read()[0].source.revision,8).getOrThrow()
        home.restart().start().resume().visible(); layout(a)
        assertEquals(listOf(first.key,second.key,first.key),RegistryHomeFixture.starts)
        home.pause().stop(); registry.setEnabled(second.key,false).getOrThrow()
        home.restart().start().resume().visible(); layout(a)
        assertEquals(3,RegistryHomeFixture.starts.size)
        assertEquals(1,a.findViewById<android.widget.LinearLayout>(R.id.catalogSourceShelves).childCount)
        home.pause().stop().destroy()
    }
    private fun screen() = Robolectric.buildActivity(RegistryHomeFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun layout(a: RegistryHomeFixture) { val config=a.resources.configuration; repeat(3) {
        a.window.decorView.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
        a.window.decorView.layout(0,0,config.screenWidthDp,config.screenHeightDp); shadowOf(Looper.getMainLooper()).idle()
    } }
}
class RegistryHomeFixture : CatalogHomeActivity() {
    override suspend fun loadHomeFavorites() = emptyList<ArchiveEntry>()
    override suspend fun loadContinueItems() = emptyList<ArchiveEntry>()
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> { starts+=source.key; return emptyList() }
    companion object { val starts=mutableListOf<String>() }
}
