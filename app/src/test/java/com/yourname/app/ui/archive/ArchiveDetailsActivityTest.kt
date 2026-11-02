package com.yourname.app.ui.archive

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveAvailability
import com.yourname.app.data.archive.ArchiveDetails
import com.yourname.app.data.archive.ArchiveEntry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveDetailsActivityTest {
    @Test fun availableProgressShowsStackedResumeAndRestartWhileZeroShowsOnlyPlay() {
        val controller = details()
        val activity = controller.get()
        val play = activity.findViewById<Button>(R.id.archivePlay)
        val restart = activity.findViewById<Button>(R.id.archiveStartOver)
        show(activity, 12_000)
        assertEquals(activity.getString(R.string.archive_resume), play.text.toString())
        assertEquals(View.VISIBLE, restart.visibility)
        assertTrue(play.isEnabled && restart.isEnabled)
        assertEquals(LinearLayout.VERTICAL, (play.parent as LinearLayout).orientation)
        assertTrue(play.isFocusable && restart.isFocusable)
        show(activity, 0)
        assertEquals(activity.getString(R.string.archive_play), play.text.toString())
        assertEquals(View.GONE, restart.visibility)
        controller.pause().stop().destroy()
    }

    @Test fun unavailableStatesAndRetryNeverExposeStalePlaybackActions() {
        val controller = details()
        val activity = controller.get()
        for (availability in ArchiveAvailability.values().filter { it != ArchiveAvailability.AVAILABLE }) {
            show(activity, 12_000, availability)
            assertEquals(View.GONE, activity.findViewById<View>(R.id.archivePlay).visibility)
            assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveStartOver).visibility)
        }
        show(activity, 12_000)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "load")
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archivePlay).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveStartOver).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun bothActionsLaunchCorrectIntentAndOneGuardPreventsDuplicateLaunches() {
        for (startOver in listOf(false, true)) {
            val controller = details()
            val activity = controller.get()
            show(activity, 12_000)
            val play = activity.findViewById<Button>(R.id.archivePlay)
            val restart = activity.findViewById<Button>(R.id.archiveStartOver)
            (if (startOver) restart else play).performClick()
            assertFalse(play.isEnabled || restart.isEnabled)
            play.performClick()
            restart.performClick()
            val launched = shadowOf(activity).nextStartedActivity
            assertEquals(ArchivePlayerActivity::class.java.name, launched.component?.className)
            assertEquals("invalid:id", launched.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER))
            assertEquals(startOver, launched.getBooleanExtra(ArchivePlayerActivity.EXTRA_START_OVER, false))
            assertNull(shadowOf(activity).nextStartedActivity)
            controller.pause().stop().destroy()
        }
    }

    @Test fun initialResumeDoesNotReloadButReturningFromPlayerRefreshesProgress() {
        val controller = details()
        val activity = controller.get()
        assertEquals(1, ReflectionHelpers.getField<Int>(activity, "generation"))
        show(activity, 12_000)
        activity.findViewById<Button>(R.id.archivePlay).performClick()
        controller.pause().resume()
        // Invalid fixture identifiers have no stored progress; refresh is local and cannot use network.
        assertEquals(2, ReflectionHelpers.getField<Int>(activity, "generation"))
        assertEquals(activity.getString(R.string.archive_play), activity.findViewById<Button>(R.id.archivePlay).text.toString())
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveStartOver).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun recreationWhilePlayerIsOpenDefersLoadUntilDetailsResumes() {
        val state = Bundle().apply { putBoolean("launchingPlayer", true) }
        val controller = Robolectric.buildActivity(ArchiveDetailsActivity::class.java,
            ArchiveDetailsActivity.intent(RuntimeEnvironment.getApplication(), "invalid:id")).create(state).start()
        assertEquals(0, ReflectionHelpers.getField<Int>(controller.get(), "generation"))
        controller.resume()
        assertEquals(1, ReflectionHelpers.getField<Int>(controller.get(), "generation"))
        assertFalse(ReflectionHelpers.getField<Boolean>(controller.get(), "launchingPlayer"))
        controller.pause().stop().destroy()
    }

    @Test fun compactActionsHaveEqualSecondaryWidthsAndReadableLabels() = verifyActionLayout(false)
    @Test @Config(qualifiers = "w600dp-h800dp-mdpi")
    fun tabletActionsStackWithinNarrowInfoColumn() = verifyActionLayout(false)
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi")
    fun televisionActionsUseSingleRow() = verifyActionLayout(true)
    @Test fun compactEnlargedFontLabelsRemainVisible() {
        RuntimeEnvironment.setFontScale(1.5f)
        try { verifyActionLayout(false) } finally { RuntimeEnvironment.setFontScale(1f) }
    }
    @Test @Config(qualifiers = "w600dp-h800dp-mdpi")
    fun tabletEnlargedFontLabelsRemainVisible() {
        RuntimeEnvironment.setFontScale(1.5f)
        try { verifyActionLayout(false) } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    private fun verifyActionLayout(wide: Boolean) {
        val controller = details().visible()
        val activity = controller.get()
        val play = activity.findViewById<Button>(R.id.archivePlay)
        val restart = activity.findViewById<Button>(R.id.archiveStartOver)
        val favorite = activity.findViewById<Button>(R.id.archiveFavorite)
        favorite.visibility = View.VISIBLE
        favorite.isEnabled = true
        favorite.setText(R.string.archive_favorite_remove)
        show(activity, 12_000)
        activity.findViewById<android.widget.TextView>(R.id.archiveDetailSummary).text = "Long synopsis ".repeat(1000)
        measure(activity)
        val cover = activity.findViewById<android.widget.ImageView>(R.id.archiveCover)
        assertFalse(cover.isFocusable)
        val wideCover = activity.resources.configuration.screenWidthDp >= 600
        assertEquals(if (wideCover) 220 else 96, cover.width)
        assertEquals(if (wideCover) 280 else 140, cover.height)
        assertNotNull(cover.drawable)
        assertTrue(play.getGlobalVisibleRect(android.graphics.Rect()))
        assertTrue(activity.findViewById<View>(R.id.archiveDetailTitle).getGlobalVisibleRect(android.graphics.Rect()))
        val synopsis = activity.findViewById<View>(R.id.archiveSynopsis)
        assertTrue(synopsis.top > activity.findViewById<View>(R.id.archiveActions).bottom)
        val actions = activity.findViewById<LinearLayout>(R.id.archiveActions)
        assertEquals(if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL, actions.orientation)
        assertTrue(play.height >= 56)
        assertTrue(kotlin.math.abs(restart.width - favorite.width) <= 1)
        for (button in listOf(play, restart, favorite)) {
            assertTrue(button.width >= 48 && button.height >= 48)
            assertTrue(button.requestFocus())
            assertTrue(button.hasFocus())
            val text = button.layout
            assertNotNull(text)
            assertTrue(text.lineCount <= 2)
            for (line in 0 until text.lineCount) assertEquals(0, text.getEllipsisCount(line))
            assertTrue(text.height <= button.height - button.compoundPaddingTop - button.compoundPaddingBottom)
        }
        val secondary = activity.findViewById<LinearLayout>(R.id.archiveSecondaryActions)
        if (wide) assertTrue(play.right <= secondary.left) else assertTrue(play.bottom <= secondary.top)
        show(activity, 0)
        measure(activity)
        assertEquals(View.GONE, restart.visibility)
        assertEquals(secondary.width, favorite.width)
        show(activity, 0, ArchiveAvailability.RESTRICTED)
        measure(activity)
        assertEquals(View.GONE, play.visibility)
        assertEquals(View.VISIBLE, favorite.visibility)
        assertEquals(actions.width, secondary.width)
        assertEquals(0, (secondary.layoutParams as LinearLayout.LayoutParams).marginStart)
        controller.pause().stop().destroy()
    }

    private fun measure(activity: ArchiveDetailsActivity) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
    }

    private fun details() = Robolectric.buildActivity(ArchiveDetailsActivity::class.java,
        ArchiveDetailsActivity.intent(RuntimeEnvironment.getApplication(), "invalid:id")).create().start().resume()

    private fun show(activity: ArchiveDetailsActivity, position: Long, availability: ArchiveAvailability = ArchiveAvailability.AVAILABLE) {
        val details = ArchiveDetails(ArchiveEntry("invalid:id", "Film", null), null, null, null, emptyList(), availability)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showDetails", ClassParameter.from(ArchiveDetails::class.java, details),
            ClassParameter.from(Long::class.javaPrimitiveType!!, position))
    }
}
