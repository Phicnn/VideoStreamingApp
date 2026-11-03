package com.yourname.app.ui.catalog

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import com.yourname.app.R
import com.yourname.app.data.archive.SavedArchiveSourceStore
import com.yourname.app.data.archive.SourceWritePreferences
import com.yourname.app.data.archive.ArchiveSource
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveSourceManagementTest {
    @Before fun reset() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("archive_source", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        SourceManagementFixture.preferences = SourceWritePreferences(prefs)
    }
    @Test fun showingAndCancellingNeverWritesOrNavigatesAndReturnsFocus() {
        val controller = screen()
        val activity = controller.get()
        val manage = activity.findViewById<View>(R.id.catalogManageSource)
        assertTrue(manage.width >= 48 && manage.height >= 48)
        assertTrue(manage.requestFocusFromTouch())
        manage.performClick()
        val dialog = dialog(activity)
        assertTrue(dialog.isShowing)
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).height >= 48)
        assertEquals(0, SourceManagementFixture.preferences.writes)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        assertTrue(manage.hasFocus())
        assertEquals(0, SourceManagementFixture.preferences.writes)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun explicitAddRemoveAndReAddRefreshLabelsWithoutOpeningCatalogue() {
        val controller = screen(); val activity = controller.get()
        changeShortcut(activity)
        assertEquals(activity.getString(R.string.catalog_archive_open), archive(activity).text.toString())
        changeShortcut(activity)
        assertEquals(activity.getString(R.string.catalog_archive_add), archive(activity).text.toString())
        changeShortcut(activity)
        assertEquals(3, SourceManagementFixture.preferences.writes)
        assertEquals(ArchiveSource.CANONICAL_URL, SourceManagementFixture.preferences.getString("last_source", null))
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun failedManagementWriteStaysOpenForRetryAndFailedAddDoesNotNavigate() {
        val controller = screen(); val activity = controller.get()
        SourceManagementFixture.preferences.fail = true
        manage(activity).performClick()
        val dialog = dialog(activity)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertTrue(dialog.isShowing)
        assertEquals(activity.getString(R.string.archive_retry), dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertNull(shadowOf(activity).nextStartedActivity)
        SourceManagementFixture.preferences.fail = false
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertFalse(dialog.isShowing)
        SourceManagementFixture.preferences.edit().remove("last_source").commit()
        SourceManagementFixture.preferences.fail = true
        archive(activity).performClick()
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(archive(activity).isEnabled)
        controller.pause().stop().destroy()
    }
    @Test fun savedOpenDoesNotResaveWhileAbsentAddSavesOnceAndGuardsLaunch() {
        val controller = screen(); val activity = controller.get()
        archive(activity).performClick()
        assertEquals(1, SourceManagementFixture.preferences.writes)
        assertNotNull(shadowOf(activity).nextStartedActivity)
        archive(activity).performClick()
        assertEquals(1, SourceManagementFixture.preferences.writes)
        controller.pause().stop().restart().start().resume().visible()
        archive(activity).performClick()
        assertEquals(1, SourceManagementFixture.preferences.writes)
        assertNotNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi")
    fun televisionManagementTargetRetainsMinimumBounds() {
        val controller = screen()
        assertTrue(manage(controller.get()).width >= 48 && manage(controller.get()).height >= 48)
        assertTrue(manage(controller.get()).requestFocusFromTouch())
        controller.pause().stop().destroy()
    }
    private fun screen() = Robolectric.buildActivity(SourceManagementFixture::class.java).setup().visible().also {
        val decor = it.get().window.decorView; val config = it.get().resources.configuration
        decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
        shadowOf(Looper.getMainLooper()).idle()
    }
    private fun changeShortcut(activity: SourceManagementFixture) {
        manage(activity).performClick()
        dialog(activity).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }
    private fun manage(activity: SourceManagementFixture) = activity.findViewById<View>(R.id.catalogManageSource)
    private fun archive(activity: SourceManagementFixture) = activity.findViewById<Button>(R.id.catalogArchive)
    private fun dialog(activity: SourceManagementFixture): AlertDialog {
        shadowOf(Looper.getMainLooper()).idle()
        return ReflectionHelpers.getField(activity, "sourceDialog")
    }
}

class SourceManagementFixture : CatalogHomeActivity() {
    override suspend fun loadHomeFavorites() = emptyList<com.yourname.app.data.archive.ArchiveEntry>()
    override fun createSourceStore() = SavedArchiveSourceStore(preferences)
    override suspend fun loadContinueItems() = emptyList<com.yourname.app.data.archive.ArchiveEntry>()
    companion object { internal lateinit var preferences: SourceWritePreferences }
}
