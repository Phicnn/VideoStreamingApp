package com.yourname.app.ui

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi-finger")
@LooperMode(LooperMode.Mode.PAUSED)
class SubmittedUrlAdapterTest {
    private class Screen {
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val activity = controller.get()
        val loaded = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        val items = (0..9).map { "https://source.invalid/$it/catalog.m3u?query=long-address" }
        val list = RecyclerView(activity).apply { layoutManager = LinearLayoutManager(activity) }
        val adapter = SubmittedUrlAdapter(items, { loaded.add(it) }, { deleted.add(it) })
        init { activity.setContentView(list); list.adapter = adapter; layout() }
        fun layout() {
            list.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
            list.layout(0, 0, 320, 400)
            shadowOf(Looper.getMainLooper()).idle()
        }
        fun holder(index: Int) = list.findViewHolderForAdapterPosition(index) as SubmittedUrlAdapter.Holder
        fun close() { controller.pause().stop().destroy() }
    }
    private fun event(view: View, action: Int, x: Float, y: Float, time: Long) {
        MotionEvent.obtain(time, time + 10, action, x, y, 0).also { view.dispatchTouchEvent(it); it.recycle() }
    }
    private fun swipe(view: View, left: Boolean, cancel: Boolean = false) {
        val start = if (left) 220f else 50f
        val end = if (left) 50f else 220f
        val time = SystemClock.uptimeMillis()
        event(view, MotionEvent.ACTION_DOWN, start, 30f, time)
        event(view, MotionEvent.ACTION_MOVE, (start + end) / 2, 30f, time + 16)
        event(view, MotionEvent.ACTION_MOVE, end, 30f, time + 32)
        event(view, if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, end, 30f, time + 48)
    }

    @Test fun realSwipeRevealsOneRowNeverExecutesAndRightSwipeCloses() {
        val screen = Screen()
        val first = screen.holder(0).row
        val second = screen.holder(1).row
        assertFalse(first.actionsVisible)
        assertFalse(first.load.isFocusable || first.delete.isClickable)
        first.load.performClick(); first.delete.performClick()
        assertTrue(screen.loaded.isEmpty() && screen.deleted.isEmpty())
        swipe(first, true)
        assertTrue(first.actionsVisible)
        assertTrue(first.load.isFocusable && first.delete.isClickable)
        swipe(second, true)
        assertFalse(first.actionsVisible); assertTrue(second.actionsVisible)
        assertTrue(screen.loaded.isEmpty() && screen.deleted.isEmpty())
        swipe(second, false)
        assertFalse(second.actionsVisible)
        assertFalse(screen.adapter.closeActions())
        screen.close()
    }
    @Test fun overflowAndAccessibilityOfferNoSwipeAccessAndRecycleResets() {
        val screen = Screen()
        val holder = screen.holder(0)
        val row = holder.row
        assertTrue(row.more.isShown)
        assertTrue(row.more.contentDescription.isNotBlank())
        row.more.performClick()
        assertTrue(row.actionsVisible)
        assertTrue(screen.loaded.isEmpty() && screen.deleted.isEmpty())
        row.load.performClick()
        assertEquals(listOf(screen.items[0]), screen.loaded)
        assertFalse(row.actionsVisible)
        assertTrue(ViewCompat.performAccessibilityAction(row.title, R.id.urlHistoryDeleteAccessibility, null))
        assertEquals(listOf(screen.items[0]), screen.deleted)
        row.more.performClick()
        screen.adapter.onViewRecycled(holder)
        assertFalse(row.actionsVisible)
        assertFalse(row.load.isFocusable || row.delete.isClickable)
        assertFalse(screen.adapter.closeActions())
        screen.adapter.onBindViewHolder(holder, 1)
        assertEquals(screen.items[1], row.title.contentDescription)
        assertFalse(row.actionsVisible)
        screen.close()
    }
    @Test fun cancelledSwipeRestoresPreviousStateAndNeverInvokesAnAction() {
        val screen = Screen()
        val row = screen.holder(0).row
        swipe(row, true, cancel = true)
        assertFalse(row.actionsVisible)
        val time = SystemClock.uptimeMillis()
        event(row, MotionEvent.ACTION_DOWN, 220f, 30f, time)
        event(row, MotionEvent.ACTION_MOVE, 90f, 30f, time + 16)
        screen.adapter.closeActions()
        assertFalse(row.load.isShown)
        row.more.performClick()
        swipe(row, false, cancel = true)
        assertTrue(row.actionsVisible)
        assertTrue(screen.loaded.isEmpty() && screen.deleted.isEmpty())
        screen.close()
    }
    @Test fun verticalGestureThroughRecyclerViewScrollsWithoutRevealingOrActing() {
        val screen = Screen()
        val time = SystemClock.uptimeMillis()
        event(screen.list, MotionEvent.ACTION_DOWN, 150f, 300f, time)
        event(screen.list, MotionEvent.ACTION_MOVE, 148f, 240f, time + 16)
        event(screen.list, MotionEvent.ACTION_MOVE, 145f, 80f, time + 32)
        event(screen.list, MotionEvent.ACTION_UP, 145f, 60f, time + 48)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(screen.list.computeVerticalScrollOffset() > 0)
        for (index in 0 until screen.list.childCount) assertFalse((screen.list.getChildAt(index) as SubmittedUrlRow).actionsVisible)
        assertTrue(screen.loaded.isEmpty() && screen.deleted.isEmpty())
        screen.close()
    }

    @Test @Config(qualifiers = "tvdpi")
    fun historyLoadAndDeleteTargetsStayAtLeastFortyEightDpAtTvdpi() {
        val screen = Screen()
        val metrics = RuntimeEnvironment.getApplication().resources.displayMetrics
        // tvdpi is exactly 213 dpi; the old toInt() rounding produced 63 px for 48 dp.
        assertEquals(213, metrics.densityDpi)
        val minimum = (48 * metrics.density).roundToInt()
        assertEquals(64, minimum)
        val row = screen.holder(0).row
        for (action in listOf(row.load, row.delete)) {
            assertTrue("History action width ${action.width}px is below 48 dp (${minimum}px)",
                action.width >= minimum)
            assertTrue("History action height ${action.height}px is below 48 dp (${minimum}px)",
                action.height >= minimum)
        }
        screen.close()
    }
}
