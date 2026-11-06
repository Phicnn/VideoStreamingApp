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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveDetailsActivityTest {
    @Test fun readyStatusDoesNotInterruptSynopsisAndLoadingOrFailureRestoresFeedback() {
        val controller = details().visible()
        val activity = controller.get()
        val status = activity.findViewById<android.widget.TextView>(R.id.archiveStatus)
        show(activity, 0)
        assertEquals(activity.getString(R.string.archive_mp4_available), status.text.toString())
        assertEquals(View.GONE, status.visibility)
        measure(activity)
        assertEquals(activity.findViewById<View>(R.id.archiveSynopsis).bottom + 20,
            activity.findViewById<View>(R.id.archiveActions).top)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "load")
        assertEquals(View.VISIBLE, status.visibility)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showRefreshFailure", ClassParameter.from(String::class.java, "Refresh failed"))
        assertEquals(View.VISIBLE, status.visibility)
        assertTrue(status.text.contains("Refresh failed"))
        show(activity, 0)
        assertEquals(View.GONE, status.visibility)
        for (availability in ArchiveAvailability.values().filter { it != ArchiveAvailability.AVAILABLE }) {
            show(activity, 0, availability)
            assertEquals(View.VISIBLE, status.visibility)
            assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveRetry).visibility)
            measure(activity)
            assertEquals(activity.findViewById<View>(R.id.archiveActions).bottom + 12, status.top)
        }
        controller.pause().stop().destroy()
    }

    @Test fun primaryActionIsEnabledBeforeDeferredFocusAndReceivesFocusAfterLayout() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = details().visible()
        val activity = controller.get()
        val back = activity.findViewById<View>(R.id.archiveBack)
        val play = activity.findViewById<Button>(R.id.archivePlay)
        assertTrue(back.requestFocus())
        assertFalse(play.isEnabled)
        show(activity, 12_000)
        assertTrue(play.isEnabled)
        assertTrue(back.hasFocus())
        assertNotNull(ReflectionHelpers.getField<Any?>(activity, "primaryFocus"))
        measure(activity)
        activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        assertTrue(play.hasFocus())
        assertNull(ReflectionHelpers.getField<Any?>(activity, "primaryFocus"))
        controller.pause().stop().destroy()
    }

    @Test fun deferredFocusPreservesAnotherOwnerAndRealInputCancelsEvenWhenBackRemainsFocused() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = details().visible()
        val activity = controller.get()
        show(activity, 12_000)
        measure(activity)
        val restart = activity.findViewById<View>(R.id.archiveStartOver)
        assertTrue(restart.requestFocus())
        activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        assertTrue(restart.hasFocus())
        val back = activity.findViewById<View>(R.id.archiveBack)
        assertTrue(back.requestFocus())
        show(activity, 12_000)
        activity.onUserInteraction()
        assertNull(ReflectionHelpers.getField<Any?>(activity, "primaryFocus"))
        measure(activity)
        activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        assertTrue(back.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun reloadStopAndObsoleteGenerationCannotApplyDeferredFocus() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = details().visible()
        val activity = controller.get()
        val back = activity.findViewById<View>(R.id.archiveBack)
        assertTrue(back.requestFocus())
        show(activity, 0)
        val current = ReflectionHelpers.getField<Int>(activity, "generation")
        ReflectionHelpers.setField(activity, "generation", current + 1)
        measure(activity)
        activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        assertTrue(back.hasFocus())
        show(activity, 0)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "load")
        assertNull(ReflectionHelpers.getField<Any?>(activity, "primaryFocus"))
        show(activity, 0)
        controller.pause().stop()
        assertNull(ReflectionHelpers.getField<Any?>(activity, "primaryFocus"))
        activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        assertTrue(back.hasFocus())
        controller.destroy()
    }

    @Test fun availableProgressShowsStackedResumeAndRestartWhileZeroShowsOnlyPlay() {
        val controller = details()
        val activity = controller.get()
        // Available real Archive identifiers expose all three action capabilities.
        activity.findViewById<View>(R.id.archiveFavorite).visibility = View.VISIBLE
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
    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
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
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = details().visible()
        val activity = controller.get()
        val play = activity.findViewById<Button>(R.id.archivePlay)
        val restart = activity.findViewById<Button>(R.id.archiveStartOver)
        val favorite = activity.findViewById<Button>(R.id.archiveFavorite)
        favorite.visibility = View.VISIBLE
        favorite.isEnabled = true
        favorite.setText(R.string.archive_favorite_remove)
        val fullSummary = "Long synopsis ".repeat(400)
        show(activity, 12_000, summary = fullSummary)
        measure(activity)
        activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        measure(activity)
        val cover = activity.findViewById<android.widget.ImageView>(R.id.archiveCover)
        assertFalse(cover.isFocusable)
        val television = activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
        val wideCover = activity.resources.configuration.screenWidthDp - (if (television) 176 else 0) >= 600
        assertEquals(if (wideCover) (if (television) 168 else 200) else 112, cover.width)
        assertEquals(if (wideCover) (if (television) 252 else 300) else 168, cover.height)
        assertNotNull(cover.drawable)
        assertTrue(play.getGlobalVisibleRect(android.graphics.Rect()))
        assertTrue(activity.findViewById<View>(R.id.archiveDetailTitle).getGlobalVisibleRect(android.graphics.Rect()))
        val synopsis = activity.findViewById<View>(R.id.archiveSynopsis)
        val actions = activity.findViewById<LinearLayout>(R.id.archiveActions)
        assertEquals(synopsis.bottom + (20 * activity.resources.displayMetrics.density).toInt(), actions.top)
        val summary = activity.findViewById<android.widget.TextView>(R.id.archiveDetailSummary)
        assertEquals(4, summary.maxLines)
        assertEquals(fullSummary, summary.text.toString())
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveSummaryToggle).visibility)
        val toggle = activity.findViewById<Button>(R.id.archiveSummaryToggle)
        toggle.performClick(); measure(activity)
        assertEquals(Int.MAX_VALUE, summary.maxLines)
        assertEquals(fullSummary, summary.text.toString())
        toggle.performClick(); measure(activity)
        assertEquals(4, summary.maxLines)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveMoreDetails).visibility)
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
        activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        measure(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveSummaryToggle).visibility)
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

    @Test fun watchProgressUsesRealFirstVideoDurationClampsAndDoesNotChangeResumeActions() {
        val controller = details(); val activity = controller.get()
        val data = ArchiveDetails(ArchiveEntry("invalid:id", "Real title", "1931"), "Real summary", "metadata runtime", null,
            listOf(com.yourname.app.data.archive.ArchiveVideo("first.mp4", "h.264", 10, 120.0),
                com.yourname.app.data.archive.ArchiveVideo("second.mp4", "h.264", 20, 7200.0)), ArchiveAvailability.AVAILABLE)
        fun render(position: Long) = ReflectionHelpers.callInstanceMethod<Unit>(activity, "showDetails",
            ClassParameter.from(ArchiveDetails::class.java, data), ClassParameter.from(Long::class.javaPrimitiveType!!, position))
        render(30_000)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveWatchProgressGroup).visibility)
        assertEquals(250, activity.findViewById<android.widget.ProgressBar>(R.id.archiveWatchProgress).progress)
        assertEquals("00:30 / 02:00 izlendi", activity.findViewById<android.widget.TextView>(R.id.archiveWatchTime).text.toString())
        assertEquals(activity.getString(R.string.archive_resume), activity.findViewById<Button>(R.id.archivePlay).text.toString())
        render(Long.MAX_VALUE)
        assertEquals(1000, activity.findViewById<android.widget.ProgressBar>(R.id.archiveWatchProgress).progress)
        assertEquals("02:00 / 02:00 izlendi", activity.findViewById<android.widget.TextView>(R.id.archiveWatchTime).text.toString())
        for (position in listOf(0L, -1L, Long.MIN_VALUE)) {
            render(position)
            assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveWatchProgressGroup).visibility)
        }
        controller.pause().stop().destroy()
    }

    @Test fun absentInvalidDurationAndUnavailableDataNeverInventProgressOrMetadata() {
        val controller = details(); val activity = controller.get()
        for (duration in listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -5.0, 0.0, Double.MAX_VALUE, 0.0001)) {
            val data = ArchiveDetails(ArchiveEntry("invalid:id", "Film", null), null, null, null,
                listOf(com.yourname.app.data.archive.ArchiveVideo("first.mp4", "h.264", 10, duration),
                    com.yourname.app.data.archive.ArchiveVideo("second.mp4", "h.264", 20, 120.0)), ArchiveAvailability.AVAILABLE)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "showDetails", ClassParameter.from(ArchiveDetails::class.java, data),
                ClassParameter.from(Long::class.javaPrimitiveType!!, 30_000L))
            assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveWatchProgressGroup).visibility)
            assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveMetadata).visibility)
            assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveSynopsis).visibility)
        }
        show(activity, 30_000, ArchiveAvailability.RESTRICTED)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveWatchProgressGroup).visibility)
        assertFalse(activity.findViewById<View>(R.id.archivePlay).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test fun longDateAndRuntimeStackAndWrapWithinTheInfoColumn() {
        val controller = details().visible(); val activity = controller.get()
        val data = ArchiveDetails(ArchiveEntry("invalid:id", "Film", "A long supplied date ".repeat(3)),
            "Synopsis", "A long supplied runtime ".repeat(3), null, emptyList(), ArchiveAvailability.AVAILABLE)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showDetails", ClassParameter.from(ArchiveDetails::class.java, data),
            ClassParameter.from(Long::class.javaPrimitiveType!!, 0L))
        repeat(3) { measure(activity) }
        val metadata = activity.findViewById<LinearLayout>(R.id.archiveMetadata)
        assertEquals(LinearLayout.VERTICAL, metadata.orientation)
        for (id in listOf(R.id.archiveDetailDate, R.id.archiveDetailRuntime)) {
            val text = activity.findViewById<android.widget.TextView>(id)
            assertTrue("id=$id child=(${text.left},${text.top},${text.right},${text.bottom}) parent=${metadata.width}x${metadata.height} pending=${metadata.isLayoutRequested} childPending=${text.isLayoutRequested}",
                text.left >= 0 && text.right <= metadata.width)
            assertTrue(text.layout.lineCount > 1)
            for (line in 0 until text.layout.lineCount) assertEquals(0, text.layout.getEllipsisCount(line))
        }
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

    private fun show(activity: ArchiveDetailsActivity, position: Long, availability: ArchiveAvailability = ArchiveAvailability.AVAILABLE, summary: String? = "Film synopsis") {
        val details = ArchiveDetails(ArchiveEntry("invalid:id", "Film", null), summary, null, null, emptyList(), availability)
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showDetails", ClassParameter.from(ArchiveDetails::class.java, details),
            ClassParameter.from(Long::class.javaPrimitiveType!!, position))
    }
}
