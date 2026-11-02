package com.yourname.app.ui

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.*
import com.yourname.app.ui.archive.ArchiveCatalogActivity
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class UrlEntryActivityTest {
    @Before fun reset() {
        RuntimeEnvironment.getApplication().getSharedPreferences("submitted_url_history", Context.MODE_PRIVATE).edit().clear().commit()
        RuntimeEnvironment.getApplication().getSharedPreferences("archive_source", Context.MODE_PRIVATE).edit().clear().commit()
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
        assertEquals(SourceResultsActivity::class.java.name, target.component?.className)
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
        row(activity).findViewById<View>(R.id.urlHistoryLoad).performClick()
        assertEquals("https://film.invalid/old?q=1#video", field(activity).text.toString())
        assertEquals(activity.getString(R.string.url_loaded), activity.findViewById<TextView>(R.id.tvStatus).text.toString())
        row(activity).findViewById<View>(R.id.urlHistoryDelete).performClick()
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
    private fun screen() = Robolectric.buildActivity(UrlEntryFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun submit(activity: UrlEntryFixture) { field(activity).setText("https://film.invalid/page?id=42#video"); activity.findViewById<View>(R.id.btnStartStreaming).performClick(); shadowOf(Looper.getMainLooper()).idle() }
    private fun field(activity: UrlEntryFixture) = activity.findViewById<EditText>(R.id.etUrlInput)
    private fun row(activity: UrlEntryFixture) = activity.findViewById<RecyclerView>(R.id.urlHistoryItems).findViewHolderForAdapterPosition(0)!!.itemView
    private fun layout(activity: UrlEntryFixture) {
        val decor = activity.window.decorView
        repeat(2) { decor.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY)); decor.layout(0, 0, 320, 640); shadowOf(Looper.getMainLooper()).idle() }
    }
}

class UrlEntryFixture : MainActivity()
