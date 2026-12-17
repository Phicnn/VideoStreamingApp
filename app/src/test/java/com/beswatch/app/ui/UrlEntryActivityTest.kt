package com.beswatch.app.ui

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.*
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi-finger")
@LooperMode(LooperMode.Mode.PAUSED)
class UrlEntryActivityTest {
    @Before fun reset() {
        UrlEntryFixture.failWrites = false
        RuntimeEnvironment.getApplication().getSharedPreferences("submitted_url_history", Context.MODE_PRIVATE).edit().clear().commit()
        RuntimeEnvironment.getApplication().getSharedPreferences("archive_source", Context.MODE_PRIVATE).edit().clear().commit()
        RuntimeEnvironment.getApplication().getSharedPreferences("source_registry", Context.MODE_PRIVATE).edit().clear().commit()
    }
    @Test fun historyReturnPreservesTextRowsFocusAndActionsWhenCoverMetadataChanges() {
        val store = SubmittedUrlHistoryStore(RuntimeEnvironment.getApplication())
        val source = "https://list.invalid/catalog.m3u"
        store.add(source).getOrThrow()
        val controller = screen(); val activity = controller.get()
        val originalRow = row(activity)
        val more = row(activity).findViewById<View>(R.id.urlHistoryMore)
        assertTrue(more.requestFocusFromTouch())
        controller.pause().stop()
        store.rememberCover(source, "https://images.invalid/art.jpg").getOrThrow()
        controller.restart().start().resume().visible(); layout(activity)
        assertSame(originalRow, row(activity))
        assertTrue(row(activity).findViewById<View>(R.id.urlHistoryMore).hasFocus())
        action(activity, R.id.urlHistoryLoad)
        assertEquals(source, field(activity).text.toString())
        assertNull(shadowOf(activity).nextStartedActivity)
        action(activity, R.id.urlHistoryDelete)
        assertTrue(store.read().isEmpty()); assertTrue(store.covers().isEmpty())
        controller.pause().stop().destroy()
    }
    @Test fun returnRefreshesChangedSourceHistoryWithoutOpeningSource() {
        val store = SubmittedUrlHistoryStore(RuntimeEnvironment.getApplication())
        store.add("https://list.invalid/first.m3u").getOrThrow()
        val controller = screen()
        controller.pause().stop()
        store.add("https://list.invalid/second.m3u").getOrThrow()
        controller.restart().start().resume().visible(); layout(controller.get())
        assertEquals("https://list.invalid/second.m3u", row(controller.get()).tag)
        assertEquals(2, controller.get().findViewById<RecyclerView>(R.id.urlHistoryItems).adapter!!.itemCount)
        assertNull(shadowOf(controller.get()).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun backClosesRevealedActionsBeforeExitingWithoutInvokingThem() {
        SubmittedUrlHistoryStore(RuntimeEnvironment.getApplication()).add("https://list.invalid/catalog.m3u").getOrThrow()
        val controller = screen(); val activity = controller.get()
        row(activity).findViewById<View>(R.id.urlHistoryMore).performClick()
        assertTrue((row(activity) as SubmittedUrlRow).actionsVisible)
        activity.onBackPressedDispatcher.onBackPressed()
        assertFalse(activity.isFinishing)
        assertFalse((row(activity) as SubmittedUrlRow).actionsVisible)
        assertNull(shadowOf(activity).nextStartedActivity)
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi-notouch")
    fun televisionActionsHave48dpBoundsAndRouteHorizontallyAndVertically() {
        val store = SubmittedUrlHistoryStore(RuntimeEnvironment.getApplication())
        store.add("https://list.invalid/one.m3u").getOrThrow(); store.add("https://list.invalid/two.m3u").getOrThrow()
        val controller = screen(); val activity = controller.get()
        val list = activity.findViewById<RecyclerView>(R.id.urlHistoryItems)
        val first = list.findViewHolderForAdapterPosition(0)!!.itemView as SubmittedUrlRow
        val second = list.findViewHolderForAdapterPosition(1)!!.itemView as SubmittedUrlRow
        assertEquals(View.GONE, first.more.visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.urlHistoryHint).visibility)
        assertTrue(first.load.isShown && first.delete.isShown)
        for (button in listOf(first.load, first.delete)) {
            assertTrue(button.width >= 48 && button.height >= 48)
            assertTrue(button.contentDescription.isNotBlank())
            assertNull(button.backgroundTintList)
        }
        first.title.requestFocusFromTouch()
        assertSame(first.load, first.title.focusSearch(View.FOCUS_RIGHT))
        assertSame(first.delete, first.load.focusSearch(View.FOCUS_RIGHT))
        first.delete.requestFocus()
        first.delete.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_DOWN))
        assertTrue(second.delete.hasFocus())
        second.delete.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_UP))
        assertTrue(first.delete.hasFocus())
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi-notouch")
    fun failedDeleteKeepsRowAndRetryDeletesOnlyEntryWithNeighbourFocus() {
        val store = SubmittedUrlHistoryStore(RuntimeEnvironment.getApplication())
        store.add("https://list.invalid/one.m3u").getOrThrow(); store.add("https://list.invalid/two.m3u").getOrThrow()
        val controller = screen(); val activity = controller.get()
        val original = row(activity)
        original.findViewById<View>(R.id.urlHistoryDelete).requestFocusFromTouch()
        UrlEntryFixture.failWrites = true
        action(activity, R.id.urlHistoryDelete)
        assertSame(original, row(activity)); assertEquals(2, store.read().size)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.urlHistoryRetry).visibility)
        UrlEntryFixture.failWrites = false
        activity.findViewById<View>(R.id.urlHistoryRetry).performClick(); layout(activity)
        assertEquals(listOf("https://list.invalid/one.m3u"), store.read())
        assertTrue(row(activity).findViewById<View>(R.id.urlHistoryDelete).hasFocus())
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun backVisibleAndPhysicalExitWithoutStartingPlayback() {
        for (physical in listOf(false, true)) {
            val controller = screen(); val activity = controller.get()
            if (physical) activity.onBackPressedDispatcher.onBackPressed() else activity.findViewById<View>(R.id.urlBack).performClick()
            assertTrue(activity.isFinishing)
            assertNull(shadowOf(activity).nextStartedActivity)
            controller.pause().stop().destroy()
        }
    }
    @Test fun submitDispatchesOnlyResultsOnceWithFullPageUrlAndNoInlineControls() {
        val controller = screen(); val activity = controller.get()
        assertNull(activity.findViewById<View>(R.id.playerView))
        assertNull(activity.findViewById<View>(R.id.btnRewind))
        submit(activity); activity.findViewById<View>(R.id.btnStartStreaming).performClick()
        val target = shadowOf(activity).nextStartedActivity
        assertEquals(DirectWebPlayerActivity::class.java.name, target.component?.className)
        assertEquals("https://film.invalid/page?id=42#video", target.getStringExtra(target.extras!!.keySet().single()))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(listOf("https://film.invalid/page?id=42#video"), SubmittedUrlHistoryStore(activity).read())
        controller.pause().stop().destroy()
    }
    @Test fun historyLoadOnlyPopulatesAndDeleteDoesNotNavigateOrChangeArchive() {
        val context = RuntimeEnvironment.getApplication()
        SubmittedUrlHistoryStore(context).add("https://film.invalid/old?q=1#video").getOrThrow()
        SavedArchiveSourceStore(context).save().getOrThrow()
        val controller = screen(); val activity = controller.get()
        action(activity, R.id.urlHistoryLoad)
        assertEquals("https://film.invalid/old?q=1#video", field(activity).text.toString())
        assertEquals(activity.getString(R.string.url_loaded), activity.findViewById<TextView>(R.id.tvStatus).text.toString())
        action(activity, R.id.urlHistoryDelete)
        assertTrue(SubmittedUrlHistoryStore(context).read().isEmpty())
        assertNotNull(SavedArchiveSourceStore(context).getSavedUrl())
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun recreationKeepsFieldCursorWithoutDispatchOrAutoplay() {
        val controller = screen(); val activity = controller.get()
        field(activity).setText("https://film.invalid/page?id=42#video"); field(activity).setSelection(2, 6)
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(UrlEntryFixture::class.java).create(state).start().resume().visible()
        layout(recreated.get())
        assertEquals(2, field(recreated.get()).selectionStart); assertEquals(6, field(recreated.get()).selectionEnd)
        assertNull(shadowOf(recreated.get()).nextStartedActivity)
        recreated.pause().stop().destroy()
    }
    @Test fun supportedArchiveStillRoutesAndInvalidInputNeverStartsScrape() {
        val controller = screen(); val activity = controller.get()
        field(activity).setText("https://user:secret@film.invalid/")
        activity.findViewById<View>(R.id.btnStartStreaming).performClick()
        field(activity).setText("archive.org")
        activity.findViewById<View>(R.id.btnStartStreaming).performClick()
        assertEquals(ArchiveCatalogActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertEquals(listOf(ArchiveSource.CANONICAL_URL), SubmittedUrlHistoryStore(activity).read())
        assertNull(SavedArchiveSourceStore(activity).getSavedUrl())
        assertTrue(com.beswatch.app.data.catalog.SourceRegistryStore(activity).read().isEmpty())
        controller.pause().stop().destroy()
    }
    @Test fun explicitManagerRoutePrefillsWithoutBrowsingOrRegisteringAndGuardsLaunch() {
        val controller=screen(); val activity=controller.get()
        field(activity).setText("https://example.org/list.m3u?token=private")
        activity.findViewById<View>(R.id.urlManageSources).performClick()
        activity.findViewById<View>(R.id.urlManageSources).performClick()
        val intent=shadowOf(activity).nextStartedActivity
        assertEquals(UnifiedSourcesActivity::class.java.name,intent.component?.className)
        assertEquals("https://example.org/list.m3u?token=private",intent.getStringExtra("source.registry.url"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(SubmittedUrlHistoryStore(activity).read().isEmpty())
        assertTrue(com.beswatch.app.data.catalog.SourceRegistryStore(activity).read().isEmpty())
        controller.pause().stop().destroy()
    }
    @Test fun corruptHistoryIsDistinctErrorAndRetryDoesNotScrape() {
        RuntimeEnvironment.getApplication().getSharedPreferences("submitted_url_history", Context.MODE_PRIVATE).edit().putInt("pages", 2).commit()
        val controller = screen(); val activity = controller.get()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.urlHistoryRetry).visibility)
        activity.findViewById<View>(R.id.urlHistoryRetry).performClick()
        assertEquals(activity.getString(R.string.url_history_error), activity.findViewById<TextView>(R.id.tvStatus).text.toString())
        controller.pause().stop().destroy()
    }
    private fun action(activity: UrlEntryFixture, id: Int) {
        val row = row(activity) as SubmittedUrlRow
        if (!row.actionsVisible) row.more.performClick()
        row.findViewById<View>(id).performClick()
    }
    private fun screen() = Robolectric.buildActivity(UrlEntryFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun submit(activity: UrlEntryFixture) { field(activity).setText("https://film.invalid/page?id=42#video"); activity.findViewById<View>(R.id.btnStartStreaming).performClick(); shadowOf(Looper.getMainLooper()).idle() }
    private fun field(activity: UrlEntryFixture) = activity.findViewById<EditText>(R.id.etUrlInput)
    private fun row(activity: UrlEntryFixture) = activity.findViewById<RecyclerView>(R.id.urlHistoryItems).findViewHolderForAdapterPosition(0)!!.itemView
    private fun layout(activity: UrlEntryFixture) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        repeat(2) { decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY)); decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp); shadowOf(Looper.getMainLooper()).idle() }
    }
}

class UrlEntryFixture : MainActivity() {
    override fun createHistoryStore(): SubmittedUrlHistoryStore {
        val prefs = getSharedPreferences("submitted_url_history", Context.MODE_PRIVATE)
        return SubmittedUrlHistoryStore(object : android.content.SharedPreferences by prefs {
            override fun edit(): android.content.SharedPreferences.Editor {
                val editor = prefs.edit()
                return object : android.content.SharedPreferences.Editor by editor {
                    override fun putString(key: String?, value: String?): android.content.SharedPreferences.Editor { editor.putString(key, value); return this }
                    override fun commit() = if (failWrites) false else editor.commit()
                }
            }
        })
    }
    companion object { var failWrites = false }
}

