package com.beswatch.app.ui.archive

import android.app.Activity
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.view.InputEvent
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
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
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveMyListActivityTest {
    private val entries = listOf(ArchiveEntry("first", "First film", null), ArchiveEntry("second", "Second film", null), ArchiveEntry("third", "Third film", null))
    @Before fun reset() {
        MyListFixture.items = entries
        MyListFixture.readFailure = false
        MyListFixture.pendingRead = null
        MyListFixture.readAttached.clear()
        MyListFixture.readTouch.clear()
        MyListFixture.tmdbEnabled = false
        MyListFixture.movies = emptyList()
        MyListFixture.series = emptyList()
    }

    @Test fun emptyListIsDifferentFromStorageFailureAndActivityIsNotExported() {
        MyListFixture.items = emptyList()
        val controller = screen()
        val activity = controller.get()
        assertEquals(activity.getString(R.string.archive_my_list_empty), status(activity))
        assertEquals(View.GONE, activity.findViewById<View>(R.id.myListRetry).visibility)
        assertEquals(View.GONE, list(activity).visibility)
        val context = RuntimeEnvironment.getApplication()
        assertFalse(context.packageManager.getActivityInfo(ComponentName(context, ArchiveMyListActivity::class.java), 0).exported)
        controller.pause().stop().destroy()
    }

    @Test fun failedReadShowsRetryAndSuccessfulRetryLoadsAllItems() {
        MyListFixture.readFailure = true
        val controller = screen()
        val activity = controller.get()
        assertEquals(activity.getString(R.string.archive_my_list_error), status(activity))
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.myListRetry).visibility)
        MyListFixture.readFailure = false
        MyListFixture.items = (1..25).map { ArchiveEntry("film$it", "Film $it", null) }
        activity.findViewById<Button>(R.id.myListRetry).performClick()
        layout(activity)
        assertEquals(25, list(activity).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    @Test fun refreshFailureAfterASuccessfulRenderBringsTheExplanationBack() {
        MyListFixture.readFailure = false
        MyListFixture.items = (1..3).map { ArchiveEntry("film$it", "Film $it", null) }
        val controller = screen()
        val activity = controller.get()
        assertEquals(3, list(activity).adapter!!.itemCount)
        // Content hides the status; a failure must bring the explanation back instead of a silent Retry.
        assertEquals(View.GONE, activity.findViewById<View>(R.id.myListStatus).visibility)
        MyListFixture.readFailure = true
        controller.pause().resume(); layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.myListStatus).visibility)
        assertEquals(activity.getString(R.string.archive_my_list_error), status(activity))
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.myListRetry).visibility)
        controller.pause().stop().destroy()
        MyListFixture.readFailure = false
        MyListFixture.items = emptyList()
    }
    @Test fun coldStartLandsOnTheFirstPosterInsteadOfBack() {
        MyListFixture.readFailure = false
        MyListFixture.items = (1..3).map { ArchiveEntry("film$it", "Film $it", null) }
        val controller = screen()
        val activity = controller.get()
        assertEquals(3, list(activity).adapter!!.itemCount)
        assertTrue("Cold start must land on the first poster", poster(activity, 0).hasFocus())
        controller.pause().stop().destroy()
        MyListFixture.items = emptyList()
    }
    @Test fun titleMatchingUsesTurkishCasingNormalizedWhitespaceAndLiteralSubstring() {
        val films = listOf(ArchiveEntry("a", "IŞIK", null), ArchiveEntry("b", "İNCİ", null),
            ArchiveEntry("c", "A\t  [.*] film", null), ArchiveEntry("d", "x".repeat(180) + " SON", null))
        fun ids(query: String) = ArchiveMyListActivity.filterItems(films, query).map { it.identifier }
        assertEquals(listOf("a"), ids(" ışık "))
        assertEquals(listOf("b"), ids("inci"))
        assertEquals(listOf("c"), ids(" A\n[.*] "))
        assertEquals(listOf("d"), ids("son"))
        assertEquals(listOf("d"), ids("x".repeat(160) + "nomatch"))
        assertEquals(films, ArchiveMyListActivity.filterItems(films, " \n "))
    }

    @Test fun typingFiltersLocallyNoMatchesDiffersFromEmptyAndClearKeepsFocus() {
        val controller = screen()
        val activity = controller.get()
        val search = activity.findViewById<EditText>(R.id.myListSearch)
        search.requestFocus()
        val reads = MyListFixture.readAttached.size
        search.setText(" second ")
        layout(activity)
        assertEquals(1, list(activity).adapter!!.itemCount)
        assertEquals("second", poster(activity, 0).tag)
        assertTrue(search.hasFocus())
        search.setText("nothing")
        layout(activity)
        assertEquals(activity.getString(R.string.archive_my_list_no_match), status(activity))
        assertEquals(View.GONE, list(activity).visibility)
        val clear = activity.findViewById<View>(R.id.myListSearchClear)
        clear.requestFocus(); clear.performClick()
        layout(activity)
        assertEquals(3, list(activity).adapter!!.itemCount)
        assertTrue(clear.hasFocus())
        search.setText("x".repeat(200))
        assertEquals(160, search.length())
        search.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)
        assertEquals(reads, MyListFixture.readAttached.size)
        controller.pause().stop().destroy()
    }

    @Test fun latestQueryDuringLoadFiltersResponseWithoutStealingSearchFocus() {
        MyListFixture.pendingRead = CompletableDeferred()
        val controller = screen()
        val activity = controller.get()
        val search = activity.findViewById<EditText>(R.id.myListSearch)
        search.requestFocus(); search.setText("first"); search.setText("third")
        MyListFixture.pendingRead!!.complete(entries)
        layout(activity)
        assertEquals(1, MyListFixture.readAttached.size)
        assertEquals(1, list(activity).adapter!!.itemCount)
        assertEquals("third", poster(activity, 0).tag)
        assertTrue(search.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun recreationKeepsQueryCursorAndSearchControlWhilePosterRestorationIsCancelled() {
        val controller = screen()
        val activity = controller.get()
        poster(activity, 1).requestFocus()
        val search = activity.findViewById<EditText>(R.id.myListSearch)
        search.requestFocus(); search.setText("second"); search.setSelection(1, 3)
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(MyListFixture::class.java).create(state).start().resume().visible()
        layout(recreated.get())
        val restored = recreated.get().findViewById<EditText>(R.id.myListSearch)
        assertEquals("second", restored.text.toString())
        assertEquals(1, restored.selectionStart); assertEquals(3, restored.selectionEnd)
        assertTrue(restored.hasFocus())
        assertEquals(1, list(recreated.get()).adapter!!.itemCount)
        recreated.pause().stop().destroy()
    }

    @Test fun filteredDetailsReturnAndRecreationKeepExactSelectedCardThenRemovalShowsNoMatch() {
        val controller = screen()
        val activity = controller.get()
        activity.findViewById<EditText>(R.id.myListSearch).setText("second")
        layout(activity)
        poster(activity, 0).apply { requestFocus(); performClick() }
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals("second", activity.window.decorView.findFocus()?.tag)
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(MyListFixture::class.java).create(state).start().resume().visible()
        layout(recreated.get())
        assertEquals("second", recreated.get().window.decorView.findFocus()?.tag)
        poster(recreated.get(), 0).performClick()
        MyListFixture.items = entries.filterNot { it.identifier == "second" }
        recreated.pause().stop().restart().start().resume().visible()
        layout(recreated.get())
        assertEquals(recreated.get().getString(R.string.archive_my_list_no_match), status(recreated.get()))
        assertTrue(recreated.get().findViewById<View>(R.id.myListSearch).hasFocus())
        recreated.pause().stop().destroy()
    }

    @Test fun compactGridContainsOnlyAccessiblePosters() = verifyPresentation(2)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletGridContainsOnlyAccessiblePosters() = verifyPresentation(4)
    @Test fun unifiedFullListMergesArchiveMovieAndSeriesFavoritesInOneOrderAndRoutesDetails() {
        MyListFixture.tmdbEnabled = true
        MyListFixture.items = listOf(ArchiveEntry("zulu", "Zulu Film", null))
        MyListFixture.movies = listOf(com.beswatch.app.data.library.TmdbFavorite(7, "Alpha Film", null))
        MyListFixture.series = listOf(com.beswatch.app.data.library.TmdbSeriesFavorite(9, "Beta Dizi", null))
        val controller = screen()
        val activity = controller.get()
        layout(activity)
        assertEquals(
            listOf("tmdb:movie:7", "tmdb:tv:9", "zulu"),
            (0 until 3).map { poster(activity, it).tag },
        )
        poster(activity, 0).performClick()
        var started = shadowOf(activity).nextStartedActivity
        assertEquals(com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity::class.java.name, started.component?.className)
        assertEquals(7, started.getIntExtra(com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity.EXTRA_TMDB_ID, 0))
        assertEquals(setOf(com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity.EXTRA_TMDB_ID),
            started.extras!!.keySet())

        controller.pause().resume().visible()
        layout(activity)
        poster(activity, 1).performClick()
        started = shadowOf(activity).nextStartedActivity
        assertEquals(com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity::class.java.name, started.component?.className)
        assertEquals(9, started.getIntExtra(com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity.EXTRA_SERIES_ID, 0))
        assertEquals(setOf(com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity.EXTRA_SERIES_ID),
            started.extras!!.keySet())

        controller.pause().resume().visible()
        layout(activity)
        poster(activity, 2).performClick()
        started = shadowOf(activity).nextStartedActivity
        assertEquals(ArchiveDetailsActivity::class.java.name, started.component?.className)
        assertEquals(setOf(EXTRA_ARCHIVE_IDENTIFIER), started.extras!!.keySet())
        assertEquals("zulu", started.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER))
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun televisionGridContainsOnlyAccessiblePosters() = verifyPresentation(5)

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun dpadPosterOpensDetailsOnceAndReturnRestoresExactPoster() {
        val controller = screen()
        val activity = controller.get()
        poster(activity, 0).requestFocus()
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocused(activity, "second")
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        poster(activity, 1).performClick()
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(ArchiveDetailsActivity::class.java.name, intent.component?.className)
        assertEquals(setOf(EXTRA_ARCHIVE_IDENTIFIER), intent.extras!!.keySet())
        assertEquals("second", intent.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER))
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertFocused(activity, "second")
        controller.pause().stop().destroy()
    }

    @Test fun synchronousRecreationRestoresExactSelectedPosterAfterAttachment() {
        val state = savedSecondPoster()
        val recreated = Robolectric.buildActivity(MyListFixture::class.java).create(state).start().restoreInstanceState(state).resume()
        assertFalse(MyListFixture.readAttached.last())
        println("MyList sync restore read: attached=${MyListFixture.readAttached.last()}, touch=${MyListFixture.readTouch.last()}")
        assertTrue(ReflectionHelpers.getField<Boolean>(recreated.get(), "restoreFocusPending"))
        recreated.visible()
        layout(recreated.get())
        assertFocused(recreated.get(), "second")
        assertFalse(ReflectionHelpers.getField<Boolean>(recreated.get(), "restoreFocusPending"))
        recreated.pause().stop().destroy()
    }

    @Test fun asynchronousRecreationRestoresExactSelectedPosterAfterDataArrives() {
        val state = savedSecondPoster()
        val pending = CompletableDeferred<List<ArchiveEntry>>()
        MyListFixture.pendingRead = pending
        val recreated = Robolectric.buildActivity(MyListFixture::class.java).create(state).start().restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        pending.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(recreated.get())
        assertFocused(recreated.get(), "second")
        recreated.pause().stop().destroy()
    }

    @Test fun asynchronousDetailsReturnRestoresExactPoster() {
        val controller = screen()
        val activity = controller.get()
        poster(activity, 1).apply { requestFocus(); performClick() }
        val pending = CompletableDeferred<List<ArchiveEntry>>()
        MyListFixture.pendingRead = pending
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        pending.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertFocused(activity, "second")
        controller.pause().stop().destroy()
    }

    @Test fun removalInDetailsRefreshesToFirstSurvivingPosterThenBackWhenEmpty() {
        val controller = screen()
        val activity = controller.get()
        poster(activity, 1).apply { requestFocus(); performClick() }
        // Details owns favorite removal; the next local read reflects its committed result.
        MyListFixture.items = listOf(entries[0], entries[2])
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertFocused(activity, "first")
        poster(activity, 0).performClick()
        MyListFixture.items = emptyList()
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertTrue(activity.findViewById<View>(R.id.myListBack).hasFocus())
        assertEquals(View.GONE, list(activity).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun removalThenRestoreFavoriteRefreshesImmediatelyWithoutAStaleCard() {
        val controller = screen()
        val activity = controller.get()
        poster(activity, 1).apply { requestFocus(); performClick() }
        // Details removed the favorite and persisted it; the next local read returns the survivors.
        MyListFixture.items = listOf(entries[0], entries[2])
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals("a removed favorite must not leave a stale card", 2, list(activity).adapter!!.itemCount)
        assertEquals(listOf("first", "third"), (0..1).map { poster(activity, it).tag })
        assertFocused(activity, "first")

        // Re-favoriting restores the same card; the fixture data ends exactly where it started.
        MyListFixture.items = entries
        controller.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals(3, list(activity).adapter!!.itemCount)
        assertEquals(entries.map { it.identifier }, (0..2).map { poster(activity, it).tag })
        assertEquals(entries, MyListFixture.items)
        controller.pause().stop().destroy()
    }

    @Test fun touchModeDataArrivalCannotStealHeaderFocus() {
        val pending = CompletableDeferred<List<ArchiveEntry>>()
        MyListFixture.pendingRead = pending
        val controller = Robolectric.buildActivity(MyListFixture::class.java).create(Bundle().apply { putString("selectedId", "second") }).start().resume().visible()
        val activity = controller.get()
        layout(activity)
        val root = ReflectionHelpers.callInstanceMethod<Any>(activity.window.decorView, "getViewRootImpl")
        ReflectionHelpers.callInstanceMethod<Boolean>(root, "ensureTouchMode", ClassParameter.from(Boolean::class.javaPrimitiveType!!, true))
        val back = activity.findViewById<View>(R.id.myListBack)
        back.isFocusableInTouchMode = true
        back.requestFocus()
        pending.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertTrue(list(activity).isInTouchMode)
        assertTrue(back.hasFocus())
        assertFalse(poster(activity, 1).hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun userInteractionDuringLoadingCancelsDeferredFocusRestore() {
        val pending = CompletableDeferred<List<ArchiveEntry>>()
        MyListFixture.pendingRead = pending
        val controller = Robolectric.buildActivity(MyListFixture::class.java).create(Bundle().apply { putString("selectedId", "second") }).start().resume().visible()
        val activity = controller.get()
        layout(activity)
        activity.onUserInteraction()
        activity.findViewById<View>(R.id.myListBack).requestFocus()
        pending.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertTrue(activity.findViewById<View>(R.id.myListBack).hasFocus())
        assertFalse(ReflectionHelpers.getField<Boolean>(activity, "restoreFocusPending"))
        controller.pause().stop().destroy()
    }

    @Test fun unsuccessfulFocusRequestRemainsPendingUntilPosterCanAcceptFocus() {
        val pending = CompletableDeferred<List<ArchiveEntry>>()
        MyListFixture.pendingRead = pending
        val controller = Robolectric.buildActivity(MyListFixture::class.java).create(Bundle().apply { putString("selectedId", "second") }).start().resume().visible()
        val activity = controller.get()
        list(activity).addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { if (view.tag == "second") view.isFocusable = false }
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        pending.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertTrue(ReflectionHelpers.getField<Boolean>(activity, "restoreFocusPending"))
        poster(activity, 1).isFocusable = true
        activity.onWindowFocusChanged(true)
        assertFocused(activity, "second")
        assertFalse(ReflectionHelpers.getField<Boolean>(activity, "restoreFocusPending"))
        controller.pause().stop().destroy()
    }

    @Test fun stoppedReadCannotReplaceFreshListWithStaleRows() {
        val old = CompletableDeferred<List<ArchiveEntry>>()
        MyListFixture.pendingRead = old
        val controller = screen()
        controller.pause().stop()
        MyListFixture.pendingRead = null
        MyListFixture.items = listOf(entries[1])
        controller.restart().start().resume().visible()
        old.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(controller.get())
        assertEquals(1, list(controller.get()).adapter!!.itemCount)
        assertEquals("second", poster(controller.get(), 0).tag)
        controller.pause().stop().destroy()
    }

    private fun verifyPresentation(columns: Int) {
        val controller = screen()
        val activity = controller.get()
        assertEquals(columns, (list(activity).layoutManager as GridLayoutManager).spanCount)
        val card = poster(activity, 0)
        assertTrue(card is android.widget.LinearLayout)
        assertTrue(card.isFocusable && card.isClickable)
        assertEquals("First film", card.contentDescription)
        assertNotNull(card.findViewById<ImageView>(R.id.myListImage).drawable)
        assertEquals("First film", card.findViewById<android.widget.TextView>(R.id.myListTitle).text.toString())
        assertTrue(card.width >= 48 && card.height >= 48)
        controller.pause().stop().destroy()
    }
    private fun savedSecondPoster(): Bundle {
        val controller = screen()
        poster(controller.get(), 1).requestFocus()
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        assertEquals("second", state.getString("selectedId"))
        assertNotNull(state.getParcelable<android.os.Parcelable>("layoutState"))
        return state
    }
    private fun assertFocused(activity: Activity, id: String) {
        assertEquals("Exact poster identity must be restored", id, activity.window.decorView.findFocus()?.tag)
        val index = MyListFixture.items.indexOfFirst { it.identifier == id }
        assertTrue(poster(activity, index).hasFocus())
    }
    private fun screen() = Robolectric.buildActivity(MyListFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun list(activity: Activity) = activity.findViewById<RecyclerView>(R.id.myListItems)
    private fun poster(activity: Activity, index: Int) = list(activity).findViewHolderForAdapterPosition(index)!!.itemView
    private fun status(activity: Activity) = activity.findViewById<TextView>(R.id.myListStatus).text.toString()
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
    private fun key(activity: Activity, key: Int) {
        val root = ReflectionHelpers.callInstanceMethod<Any>(activity.window.decorView, "getViewRootImpl")
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) ReflectionHelpers.callInstanceMethod<Unit>(root,
            "dispatchInputEvent", ClassParameter.from(InputEvent::class.java, KeyEvent(action, key)))
        shadowOf(Looper.getMainLooper()).idle()
    }
}

class MyListFixture : ArchiveMyListActivity() {
    override val includeTmdbFavorites get() = tmdbEnabled
    override suspend fun loadMovieFavorites() = movies
    override suspend fun loadSeriesFavorites() = series
    override suspend fun loadThumbnail(identifier: String): Bitmap? = null
    override suspend fun loadFavorites(): List<ArchiveEntry> {
        val recycler = findViewById<RecyclerView>(R.id.myListItems)
        readAttached.add(recycler.isAttachedToWindow)
        readTouch.add(recycler.isInTouchMode)
        if (readFailure) error("Storage read failed")
        val pending = pendingRead
        return if (pending == null) items else withContext(NonCancellable) { pending.await() }
    }
    companion object {
        var items = emptyList<ArchiveEntry>()
        var readFailure = false
        val readAttached = mutableListOf<Boolean>()
        val readTouch = mutableListOf<Boolean>()
        var pendingRead: CompletableDeferred<List<ArchiveEntry>>? = null
        var tmdbEnabled = false
        var movies = emptyList<com.beswatch.app.data.library.TmdbFavorite>()
        var series = emptyList<com.beswatch.app.data.library.TmdbSeriesFavorite>()
    }
}
