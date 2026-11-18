package com.beswatch.app.ui.archive

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.ArchivePage
import com.beswatch.app.data.archive.ArchiveSort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Before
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
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveCatalogFiltersTest {
    @Before fun reset() {
        FilterCatalogFixture.calls.clear()
        FilterCatalogFixture.handler = { FilterCatalogFixture.reply(it) }
    }

    @Test fun draftsDoNotFetchAndApplyResetsAllResultPages() {
        val controller = screen()
        val activity = controller.get()
        draft(activity, "  A   film ", "1940", ArchiveSort.DATE_NEWEST)
        layout(activity)
        assertEquals(View.VISIBLE, pending(activity).visibility)
        assertTrue(summary(activity).startsWith("Gösterilen:"))
        assertFalse(summary(activity).contains("1940"))
        assertEquals(1, FilterCatalogFixture.calls.size)
        activity.findViewById<View>(R.id.archiveMore).performClick()
        assertEquals(FilterRequest(2, "", null, ArchiveSort.POPULAR), FilterCatalogFixture.calls.last())
        assertEquals(2, grid(activity).adapter!!.itemCount)
        apply(activity)
        assertEquals(FilterRequest(1, "A film", 1940, ArchiveSort.DATE_NEWEST), FilterCatalogFixture.calls.last())
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertEquals(1, ReflectionHelpers.getField<Int>(activity, "page"))
        assertTrue(summary(activity).contains("1940"))
        assertEquals(View.GONE, pending(activity).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun normalizedSameCriteriaDoNotResetPageOrRequest() {
        val controller = screen()
        val activity = controller.get()
        draft(activity, "film", "1940", ArchiveSort.DATE_OLDEST)
        apply(activity)
        activity.findViewById<View>(R.id.archiveMore).performClick()
        val requests = FilterCatalogFixture.calls.size
        draft(activity, " film ", "1940", ArchiveSort.DATE_OLDEST)
        layout(activity)
        assertEquals(View.GONE, pending(activity).visibility)
        apply(activity)
        assertEquals(requests, FilterCatalogFixture.calls.size)
        assertEquals(2, ReflectionHelpers.getField<Int>(activity, "page"))
        assertEquals(2, grid(activity).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun invalidYearDoesNotCancelPendingAppliedRequestOrReplaceCriteria() {
        val controller = screen()
        val activity = controller.get()
        val pending = CompletableDeferred<ArchivePage>()
        FilterCatalogFixture.handler = { pending.await() }
        draft(activity, "accepted", "1940", ArchiveSort.DATE_NEWEST)
        apply(activity)
        val generation = ReflectionHelpers.getField<Int>(activity, "requestGeneration")
        val request = ReflectionHelpers.getField<Job>(activity, "request")
        draft(activity, "invalid", "10000", ArchiveSort.DATE_OLDEST)
        apply(activity)
        assertNotNull(year(activity).error)
        assertEquals(View.VISIBLE, pending(activity).visibility)
        assertTrue(summary(activity).contains("1940"))
        assertFalse(summary(activity).contains("10000"))
        assertEquals(generation, ReflectionHelpers.getField<Int>(activity, "requestGeneration"))
        assertTrue(request.isActive)
        assertEquals(1940, ReflectionHelpers.getField<Int>(activity, "appliedYear"))
        assertEquals(ArchiveSort.DATE_NEWEST, ReflectionHelpers.getField<ArchiveSort>(activity, "appliedSort"))
        pending.complete(ArchivePage(listOf(ArchiveEntry("accepted", "Accepted", null)), false))
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertEquals("accepted", grid(activity).findViewHolderForAdapterPosition(0)!!.itemView.tag)
        controller.pause().stop().destroy()
    }

    @Test fun moreAndRetryAlwaysUseAppliedTitleYearAndSort() {
        val controller = screen()
        val activity = controller.get()
        draft(activity, "applied", "1940", ArchiveSort.DATE_OLDEST)
        apply(activity)
        FilterCatalogFixture.handler = { throw ArchiveFailure(ArchiveErrorKind.NETWORK) }
        activity.findViewById<View>(R.id.archiveMore).performClick()
        draft(activity, "draft", "1999", ArchiveSort.POPULAR)
        FilterCatalogFixture.handler = { FilterCatalogFixture.reply(it) }
        activity.findViewById<Button>(R.id.archiveRetry).performClick()
        assertEquals(FilterRequest(2, "applied", 1940, ArchiveSort.DATE_OLDEST), FilterCatalogFixture.calls.last())
        assertEquals(2, grid(activity).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun clearResetsEveryDraftAndAppliedFilterAndRejectsStaleResponse() {
        val controller = screen()
        val activity = controller.get()
        val stale = CompletableDeferred<ArchivePage>()
        FilterCatalogFixture.handler = { withContext(NonCancellable) { stale.await() } }
        draft(activity, "old", "1940", ArchiveSort.DATE_NEWEST)
        apply(activity)
        FilterCatalogFixture.handler = { ArchivePage(listOf(ArchiveEntry("current", "Current", null)), false) }
        activity.findViewById<View>(R.id.archiveSearchClear).performClick()
        assertEquals("", title(activity).text.toString())
        assertEquals("", year(activity).text.toString())
        assertEquals(ArchiveSort.POPULAR.ordinal, sort(activity).selectedItemPosition)
        assertEquals(FilterRequest(1, "", null, ArchiveSort.POPULAR), FilterCatalogFixture.calls.last())
        layout(activity)
        assertEquals(View.GONE, pending(activity).visibility)
        stale.complete(ArchivePage(listOf(ArchiveEntry("stale", "Stale", null)), true))
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertEquals("current", grid(activity).findViewHolderForAdapterPosition(0)!!.itemView.tag)
        controller.pause().stop().destroy()
    }

    @Test fun changedFiltersAndClearRetainSourceCooldownAndRetryUsesDefaultsAfterExpiry() {
        val controller = screen()
        val activity = controller.get()
        FilterCatalogFixture.handler = { throw ArchiveFailure(ArchiveErrorKind.RATE_LIMIT, 60) }
        draft(activity, "limited", "1940", ArchiveSort.DATE_OLDEST)
        apply(activity)
        val retryAt = ReflectionHelpers.getField<Long>(activity, "retryAt")
        val calls = FilterCatalogFixture.calls.size
        draft(activity, "changed", "1941", ArchiveSort.DATE_NEWEST)
        apply(activity)
        activity.findViewById<View>(R.id.archiveSearchClear).performClick()
        assertEquals(calls, FilterCatalogFixture.calls.size)
        assertEquals(retryAt, ReflectionHelpers.getField<Long>(activity, "retryAt"))
        ReflectionHelpers.setField(activity, "retryAt", 0L)
        FilterCatalogFixture.handler = { FilterCatalogFixture.reply(it) }
        draft(activity, "unsent", "1999", ArchiveSort.DATE_OLDEST)
        activity.findViewById<Button>(R.id.archiveRetry).performClick()
        assertEquals(FilterRequest(1, "", null, ArchiveSort.POPULAR), FilterCatalogFixture.calls.last())
        controller.pause().stop().destroy()
    }

    @Test fun bothTitleAndYearImeApplyCurrentDrafts() {
        val controller = screen()
        val activity = controller.get()
        draft(activity, "first", "1940", ArchiveSort.DATE_NEWEST)
        year(activity).onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        assertEquals(FilterRequest(1, "first", 1940, ArchiveSort.DATE_NEWEST), FilterCatalogFixture.calls.last())
        title(activity).setText("second")
        title(activity).onEditorAction(EditorInfo.IME_ACTION_SEARCH)
        assertEquals(FilterRequest(1, "second", 1940, ArchiveSort.DATE_NEWEST), FilterCatalogFixture.calls.last())
        controller.pause().stop().destroy()
    }

    @Test fun recreationKeepsDistinctAppliedAndDraftFiltersPaginationAndSortFocus() {
        val controller = screen()
        val activity = controller.get()
        draft(activity, "applied", "1940", ArchiveSort.DATE_NEWEST)
        apply(activity)
        activity.findViewById<View>(R.id.archiveMore).performClick()
        draft(activity, "draft", "999", ArchiveSort.DATE_OLDEST)
        year(activity).setSelection(1, 2)
        sort(activity).requestFocus()
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        val calls = FilterCatalogFixture.calls.size
        val recreated = Robolectric.buildActivity(FilterCatalogFixture::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        val restored = recreated.get()
        layout(restored)
        assertEquals(calls, FilterCatalogFixture.calls.size)
        assertEquals("draft", title(restored).text.toString())
        assertEquals("999", year(restored).text.toString())
        assertEquals(1, year(restored).selectionStart)
        assertEquals(2, year(restored).selectionEnd)
        assertEquals(ArchiveSort.DATE_OLDEST.ordinal, sort(restored).selectedItemPosition)
        assertEquals(1940, ReflectionHelpers.getField<Int>(restored, "appliedYear"))
        assertEquals(ArchiveSort.DATE_NEWEST, ReflectionHelpers.getField<ArchiveSort>(restored, "appliedSort"))
        assertEquals(2, ReflectionHelpers.getField<Int>(restored, "page"))
        assertEquals(2, grid(restored).adapter!!.itemCount)
        assertTrue(sort(restored).hasFocus())
        assertEquals(View.VISIBLE, pending(restored).visibility)
        recreated.pause().stop().destroy()
    }

    @Test fun legacyBundleDefaultsRemainAllYearsAndPopularAndDetailsReturnKeepsDrafts() {
        val state = Bundle().apply {
            putInt("page", 1); putBoolean("hasMore", true)
            putString("appliedQuery", "legacy"); putString("queryDraft", "unsent")
            putStringArrayList("ids", arrayListOf("legacy")); putStringArrayList("titles", arrayListOf("Legacy")); putStringArrayList("dates", arrayListOf(""))
        }
        val controller = Robolectric.buildActivity(FilterCatalogFixture::class.java).create(state).start().resume().visible()
        val activity = controller.get()
        layout(activity)
        assertTrue(FilterCatalogFixture.calls.isEmpty())
        assertEquals("", year(activity).text.toString())
        assertEquals(ArchiveSort.POPULAR.ordinal, sort(activity).selectedItemPosition)
        activity.findViewById<View>(R.id.archiveMore).performClick()
        assertEquals(FilterRequest(2, "legacy", null, ArchiveSort.POPULAR), FilterCatalogFixture.calls.last())
        draft(activity, "unsent", "1940", ArchiveSort.DATE_OLDEST)
        layout(activity)
        grid(activity).findViewHolderForAdapterPosition(0)!!.itemView.performClick()
        assertEquals(ArchiveDetailsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        val calls = FilterCatalogFixture.calls.size
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals(calls, FilterCatalogFixture.calls.size)
        assertEquals("unsent", title(activity).text.toString())
        assertEquals("1940", year(activity).text.toString())
        assertEquals(ArchiveSort.DATE_OLDEST.ordinal, sort(activity).selectedItemPosition)
        assertEquals(2, ReflectionHelpers.getField<Int>(activity, "page"))
        controller.pause().stop().destroy()
    }

    @Test fun compactControlsAreAccessibleAndDoNotOverlap() = verifyControls()
    @Test @Config(qualifiers = "w500dp-h540dp-television-mdpi")
    fun narrowTelevisionControlsAreAccessibleAndDoNotOverlap() = verifyControls()

    @Test fun eachDraftOnlyUpdatesPendingFeedbackAndApplySubmitsOnce() {
        val controller = screen()
        val activity = controller.get()
        val initial = summary(activity)
        title(activity).setText("  ")
        assertEquals(View.GONE, pending(activity).visibility)
        year(activity).setText("999")
        assertEquals(View.VISIBLE, pending(activity).visibility)
        year(activity).setText("")
        assertEquals(View.GONE, pending(activity).visibility)
        sort(activity).setSelection(ArchiveSort.DATE_OLDEST.ordinal)
        layout(activity)
        assertEquals(View.VISIBLE, pending(activity).visibility)
        assertEquals(initial, summary(activity))
        assertEquals(1, FilterCatalogFixture.calls.size)
        apply(activity)
        layout(activity)
        assertEquals(2, FilterCatalogFixture.calls.size)
        assertEquals(View.GONE, pending(activity).visibility)
        assertTrue(summary(activity).contains("Tarih eski"))
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi")
    fun televisionStartsCompactAndRestoresExpandedDraftPanel() {
        val controller = screen()
        val activity = controller.get()
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveFilterPanel).visibility)
        assertTrue("grid=${grid(activity).height}, root=${activity.window.decorView.height}, panel=${activity.findViewById<View>(R.id.archiveFilterPanel).visibility}, query=${activity.findViewById<View>(R.id.archiveQuery).height}, status=${activity.findViewById<View>(R.id.archiveStatus).height}", grid(activity).height > 200)
        activity.findViewById<View>(R.id.archiveFilterToggle).performClick()
        draft(activity, "draft", "1940", ArchiveSort.DATE_NEWEST)
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(FilterCatalogFixture::class.java).create(state).start().resume().visible()
        val restored = recreated.get()
        layout(restored)
        assertEquals(View.VISIBLE, restored.findViewById<View>(R.id.archiveFilterPanel).visibility)
        assertEquals("1940", year(restored).text.toString())
        apply(restored)
        assertEquals(View.GONE, restored.findViewById<View>(R.id.archiveFilterPanel).visibility)
        restored.findViewById<View>(R.id.archiveFilterToggle).performClick()
        val calls = FilterCatalogFixture.calls.size
        apply(restored)
        assertEquals(calls, FilterCatalogFixture.calls.size)
        assertEquals(View.GONE, restored.findViewById<View>(R.id.archiveFilterPanel).visibility)
        year(restored).setText("999")
        apply(restored)
        assertEquals(View.VISIBLE, restored.findViewById<View>(R.id.archiveFilterPanel).visibility)
        assertNotNull(year(restored).error)
        recreated.pause().stop().destroy()
    }

    @Test fun userScrollLoadsOnceAndInsertionOrIdleNeverChainsAndErrorsRequireRetry() {
        val controller = screen()
        val activity = controller.get()
        val listeners = ReflectionHelpers.getField<List<RecyclerView.OnScrollListener>>(grid(activity), "mScrollListeners")
        val listener = listeners.last()
        listener.onScrolled(grid(activity), 0, 10)
        assertEquals(1, FilterCatalogFixture.calls.size)
        listener.onScrollStateChanged(grid(activity), RecyclerView.SCROLL_STATE_DRAGGING)
        listener.onScrolled(grid(activity), 0, 10)
        listener.onScrolled(grid(activity), 0, 10)
        assertEquals(2, FilterCatalogFixture.calls.size)
        FilterCatalogFixture.handler = { throw ArchiveFailure(ArchiveErrorKind.NETWORK) }
        listener.onScrollStateChanged(grid(activity), RecyclerView.SCROLL_STATE_DRAGGING)
        listener.onScrolled(grid(activity), 0, 10)
        val count = FilterCatalogFixture.calls.size
        listener.onScrollStateChanged(grid(activity), RecyclerView.SCROLL_STATE_DRAGGING)
        listener.onScrolled(grid(activity), 0, 10)
        assertEquals(count, FilterCatalogFixture.calls.size)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.archiveMore).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveRetry).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun sortSelectedAndDropdownRowsAreExplicitlyWhite() {
        val controller = screen()
        val activity = controller.get()
        val spinner = sort(activity)
        val selected = spinner.adapter.getView(0, null, spinner) as TextView
        val dropdown = (spinner.adapter as android.widget.SpinnerAdapter).getDropDownView(0, null, spinner) as TextView
        assertEquals(android.graphics.Color.WHITE, selected.currentTextColor)
        assertEquals(android.graphics.Color.WHITE, dropdown.currentTextColor)
        controller.pause().stop().destroy()
    }

    @Test fun clearInvalidDraftRemovesPendingAndErrorWithoutRefetchingSameDefaults() {
        val controller = screen()
        val activity = controller.get()
        year(activity).setText("10000")
        apply(activity)
        assertNotNull(year(activity).error)
        activity.findViewById<View>(R.id.archiveSearchClear).performClick()
        layout(activity)
        assertNull(year(activity).error)
        assertEquals(View.GONE, pending(activity).visibility)
        assertEquals(1, FilterCatalogFixture.calls.size)
        controller.pause().stop().destroy()
    }

    private fun verifyControls() {
        val controller = screen()
        val activity = controller.get()
        if (activity.findViewById<View>(R.id.archiveFilterPanel).visibility != View.VISIBLE) activity.findViewById<View>(R.id.archiveFilterToggle).performClick()
        layout(activity)
        val year = year(activity)
        val sort = sort(activity)
        assertTrue(year.height >= 48 && year.width >= 48 && sort.height >= 48 && sort.width >= 48)
        assertTrue(year.getGlobalVisibleRect(Rect()) && sort.getGlobalVisibleRect(Rect()))
        val yearRect = Rect(); val sortRect = Rect(); val applyRect = Rect()
        year.getGlobalVisibleRect(yearRect); sort.getGlobalVisibleRect(sortRect)
        val submit = activity.findViewById<Button>(R.id.archiveSearchSubmit)
        assertTrue(submit.getGlobalVisibleRect(applyRect))
        assertTrue(yearRect.right <= sortRect.left)
        assertTrue(applyRect.top >= yearRect.bottom && applyRect.top >= sortRect.bottom)
        assertEquals(grid(activity).width, submit.width)
        assertTrue(submit.height >= 48)
        assertEquals("Uygula", submit.text.toString())
        assertEquals(R.id.archiveYear, activity.findViewById<TextView>(R.id.archiveYearLabel).labelFor)
        assertEquals(R.id.archiveSort, activity.findViewById<TextView>(R.id.archiveSortLabel).labelFor)
        assertTrue(activity.findViewById<TextView>(R.id.archiveQuery).maxLines in 1..2)
                
        // The TV header keeps the layout scale (no 12 sp override) so year and sort stay readable.
                
        assertEquals(activity.resources.getDimension(R.dimen.catalog_body_size), activity.findViewById<TextView>(R.id.archiveStatus).textSize, 0.5f)
        listOf(title(activity), year, sort, submit, activity.findViewById<View>(R.id.archiveSearchClear)).forEach {
            assertTrue(it.requestFocus())
            assertTrue(it.hasFocus())
        }
        assertNotNull(year.contentDescription)
        assertNotNull(sort.contentDescription)
        assertEquals(3, sort.adapter.count)
        assertTrue(grid(activity).height > 0)
        controller.pause().stop().destroy()
    }
    private fun screen() = Robolectric.buildActivity(FilterCatalogFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun title(activity: Activity) = activity.findViewById<EditText>(R.id.archiveSearch)
    private fun year(activity: Activity) = activity.findViewById<EditText>(R.id.archiveYear)
    private fun sort(activity: Activity) = activity.findViewById<Spinner>(R.id.archiveSort)
    private fun grid(activity: Activity) = activity.findViewById<RecyclerView>(R.id.archiveGrid)
    private fun summary(activity: Activity) = activity.findViewById<TextView>(R.id.archiveQuery).text.toString()
    private fun pending(activity: Activity) = activity.findViewById<TextView>(R.id.archiveFilterPending)
    private fun apply(activity: Activity) = activity.findViewById<Button>(R.id.archiveSearchSubmit).performClick()
    private fun draft(activity: Activity, draftTitle: String, draftYear: String, draftSort: ArchiveSort) {
        title(activity).setText(draftTitle)
        year(activity).setText(draftYear)
        sort(activity).setSelection(draftSort.ordinal)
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

data class FilterRequest(val page: Int, val title: String, val year: Int?, val sort: ArchiveSort)

class FilterCatalogFixture : ArchiveCatalogActivity() {
    override suspend fun loadThumbnail(identifier: String): Bitmap? = null
    override suspend fun searchPage(page: Int, title: String, year: Int?, sort: ArchiveSort): ArchivePage {
        val request = FilterRequest(page, title, year, sort)
        calls.add(request)
        return handler(request)
    }
    companion object {
        val calls = mutableListOf<FilterRequest>()
        var handler: suspend (FilterRequest) -> ArchivePage = { reply(it) }
        fun reply(request: FilterRequest) = ArchivePage(listOf(ArchiveEntry("page${request.page}", "Page ${request.page}", null)), request.page < 3)
    }
}
