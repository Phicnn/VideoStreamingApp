package com.beswatch.app.ui.catalog

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.view.InputEvent
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.SourceProgressStore
import com.beswatch.app.data.catalog.SourceResumeRef
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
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
class ArchiveContinueHomeTest {
    private val entries = listOf(ArchiveEntry("first", "First saved film", null), ArchiveEntry("second", "Second saved film", null))

    @Before fun reset() {
        ContinueHomeFixture.hideFailure = false
        ContinueHomeFixture.items = entries
        ContinueHomeFixture.pending = null
        ContinueHomeFixture.thumbnailRequest = null
        ContinueHomeFixture.thumbnailsStarted = 0
        ContinueHomeFixture.thumbnailsCancelled = 0
    }

    @Test fun sourceProgressSharesArchiveRailAndRemainsHideableWhenSourceIsMissing() {
        val context = RuntimeEnvironment.getApplication()
        val store = SourceProgressStore.get(context)
        val ref = SourceResumeRef.forId(HomeSources.fromUrl("https://missing.invalid/playlist.m3u")!!, "episode-2")!!
        runBlocking { store.save(ref, "Episode 2", 15000, 60000).join() }
        val home = home()
        val activity = home.get()
        try {
            assertEquals(3, rail(activity).adapter!!.itemCount)
            val source = card(activity, 0)
            assertEquals("Episode 2", source.findViewById<TextView>(R.id.continueTitle).text.toString())
            assertEquals(250, source.findViewById<android.widget.ProgressBar>(R.id.continueProgress).progress)
            assertEquals(entries[0].title, card(activity, 1).findViewById<TextView>(R.id.continueTitle).text.toString())
            source.performClick()
            val launch = shadowOf(activity).nextStartedActivity
            assertEquals(ref, ArchivePlayerActivity.validatedSourceResume(launch))
            assertNull(ArchivePlayerActivity.validatedStream(launch))
            home.pause().stop().restart().start().resume().visible()
            layout(activity)
            val remove = card(activity, 0).findViewById<View>(R.id.continueRemove)
            remove.requestFocus()
            remove.performClick()
            runBlocking { assertTrue(store.continuing().none { it.ref == ref }) }
            layout(activity)
            assertEquals(2, rail(activity).adapter!!.itemCount)
            assertEquals(entries[0].title, card(activity, 0).findViewById<TextView>(R.id.continueTitle).text.toString())
        } finally {
            home.pause().stop().destroy()
            runBlocking { store.save(ref, "Episode 2", 0, 60000).join() }
        }
    }

    @Test fun railIsBoundedHorizontalHomeOnlyAndLeavesGridSelectionAlone() {
        val home = home()
        val activity = home.get()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogContinueSection).visibility)
        assertEquals(LinearLayoutManager.HORIZONTAL, (rail(activity).layoutManager as LinearLayoutManager).orientation)
        assertEquals(64, rail(activity).height)
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertEquals(entries[0].title, card(activity, 0).findViewById<TextView>(R.id.continueTitle).text.toString())
        assertEquals(entries[0].title, card(activity, 0).contentDescription)
        assertTrue("Initial focus must belong to visible Home content", activity.window.decorView.findFocus()?.isShown == true && activity.findViewById<View>(R.id.catalogHomeScroll).hasFocus())
        activity.findViewById<View>(R.id.catalogNavMovies).performClick()
        layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogContinueSection).visibility)
        activity.onBackPressedDispatcher.onBackPressed()
        layout(activity)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogContinueSection).visibility)
        home.pause().stop().destroy()
    }

    @Test fun thumbnailsAreCancelledWhenRailIsHiddenAndWhenHomeStops() {
        ContinueHomeFixture.thumbnailRequest = CompletableDeferred()
        val home = home()
        val activity = home.get()
        val initial = ContinueHomeFixture.thumbnailsStarted
        assertTrue(initial > 0)
        activity.findViewById<View>(R.id.catalogNavMovies).performClick()
        layout(activity)
        assertEquals(initial, ContinueHomeFixture.thumbnailsCancelled)
        activity.onBackPressedDispatcher.onBackPressed()
        layout(activity)
        assertTrue(ContinueHomeFixture.thumbnailsStarted > initial)
        home.pause().stop()
        assertEquals(ContinueHomeFixture.thumbnailsStarted, ContinueHomeFixture.thumbnailsCancelled)
        home.destroy()
    }

    @Test fun dpadActionsOpenPlayerOnceWithResumeIntent() {
        val home = home()
        val activity = home.get()
        card(activity, 0).requestFocus()
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        layout(activity)
        assertEquals("second", activity.window.decorView.findFocus()?.tag)
        key(activity, KeyEvent.KEYCODE_DPAD_CENTER)
        card(activity, 1).performClick()
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(ArchivePlayerActivity::class.java.name, intent.component?.className)
        assertEquals(setOf("com.beswatch.app.archive.IDENTIFIER", ArchivePlayerActivity.EXTRA_START_OVER), intent.extras!!.keySet())
        assertFalse(intent.getBooleanExtra(ArchivePlayerActivity.EXTRA_START_OVER, true))
        assertEquals("second", intent.getStringExtra("com.beswatch.app.archive.IDENTIFIER"))
        assertTrue(ArchivePlayerActivity.isSubtitleArchiveLaunch(intent, enabled = true))
        assertFalse(ArchivePlayerActivity.isSubtitleArchiveLaunch(intent, enabled = false))
        assertNull(ArchivePlayerActivity.validatedSubtitleMovieId(intent, enabled = true))
        assertNull(shadowOf(activity).nextStartedActivity)
        home.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals("second", activity.window.decorView.findFocus()?.tag)
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogFavoritesAll).hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun completedItemDisappearsOnReturnAndFocusFallsBackSafely() {
        val home = home()
        val activity = home.get()
        card(activity, 0).requestFocus()
        card(activity, 0).performClick()
        ContinueHomeFixture.items = emptyList()
        home.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogContinueSection).visibility)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertTrue(activity.findViewById<View>(R.id.catalogArchive).hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun hideUsesIndependentActionRetainsCardOnErrorAndRetryFocusesNextThenSource() {
        val home = home()
        val activity = home.get()
        val remove = card(activity, 0).findViewById<View>(R.id.continueRemove)
        remove.requestFocus()
        ContinueHomeFixture.hideFailure = true
        remove.performClick()
        layout(activity)
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.catalogContinueRetry).visibility)
        assertNull(shadowOf(activity).nextStartedActivity)
        ContinueHomeFixture.hideFailure = false
        activity.findViewById<View>(R.id.catalogContinueRetry).performClick()
        layout(activity)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals("second:remove", activity.window.decorView.findFocus()?.tag)
        card(activity, 0).findViewById<View>(R.id.continueRemove).performClick()
        layout(activity)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.catalogContinueSection).visibility)
        assertTrue(activity.findViewById<View>(R.id.catalogArchive).hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun leftFromTheSecondCardLandsOnTheFirstCardNotItsRemoveButton() {
        val home = home()
        val activity = home.get()
        card(activity, 1).requestFocus()
        layout(activity)
        assertEquals("second", activity.window.decorView.findFocus()?.tag)
        activity.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_LEFT))
        layout(activity)
        // The remove X must not be the first stop when moving back through the rail.
        assertEquals("first", activity.window.decorView.findFocus()?.tag)
        home.pause().stop().destroy()
    }
    @Test fun recreationRestoresExactRemoveTargetWithoutLaunch() {
        val home = home()
        val activity = home.get()
        card(activity, 0).findViewById<View>(R.id.continueRemove).requestFocus()
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(ContinueHomeFixture::class.java).create(state).start().resume().visible()
        layout(recreated.get())
        assertEquals("first:remove", recreated.get().window.decorView.findFocus()?.tag)
        assertNull(shadowOf(recreated.get()).nextStartedActivity)
        recreated.pause().stop().destroy()
    }

    @Test fun railIdentitySurvivesRecreationWithoutChangingGridState() {
        val home = home()
        val activity = home.get()
        card(activity, 1).requestFocus()
        val state = Bundle()
        home.pause().saveInstanceState(state).stop().destroy()
        val recreated = Robolectric.buildActivity(ContinueHomeFixture::class.java).create(state).start()
            .restoreInstanceState(state).resume().visible()
        layout(recreated.get())
        assertEquals("second", recreated.get().window.decorView.findFocus()?.tag)
        recreated.pause().stop().destroy()
    }

    @Test fun delayedLoadCannotStealNewHeaderFocus() {
        val delayed = CompletableDeferred<List<ArchiveEntry>>()
        ContinueHomeFixture.pending = delayed
        val home = home()
        val activity = home.get()
        activity.findViewById<View>(R.id.catalogLegacy).requestFocus()
        delayed.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertTrue(activity.findViewById<View>(R.id.catalogLegacy).hasFocus())
        home.pause().stop().destroy()
    }

    @Test fun staleLoadFromStoppedSessionCannotReplaceRefreshedItems() {
        val delayed = CompletableDeferred<List<ArchiveEntry>>()
        ContinueHomeFixture.pending = delayed
        val home = home()
        home.pause().stop()
        ContinueHomeFixture.pending = null
        ContinueHomeFixture.items = listOf(entries[1])
        home.restart().start().resume().visible()
        layout(home.get())
        delayed.complete(entries)
        shadowOf(Looper.getMainLooper()).idle()
        layout(home.get())
        assertEquals(1, rail(home.get()).adapter!!.itemCount)
        assertEquals("second", card(home.get(), 0).tag)
        home.pause().stop().destroy()
    }

    private fun home() = Robolectric.buildActivity(ContinueHomeFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun rail(activity: Activity) = activity.findViewById<RecyclerView>(R.id.catalogContinueRail)
    private fun card(activity: Activity, index: Int) = rail(activity).findViewHolderForAdapterPosition(index)!!.itemView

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

class ContinueHomeFixture : CatalogHomeActivity() {
    override val tmdbHomeEnabled: Boolean get() = false
    override suspend fun loadHomeFavorites() = emptyList<ArchiveEntry>()
    override suspend fun loadContinueThumbnail(identifier: String): Bitmap? {
        val request = thumbnailRequest ?: return null
        thumbnailsStarted++
        return try { request.await() } finally { thumbnailsCancelled++ }
    }
    override suspend fun loadContinueItems(): List<ArchiveEntry> {
        val request = pending
        return if (request == null) items else withContext(NonCancellable) { request.await() }
    }

    override fun hideContinueItem(identifier: String): kotlinx.coroutines.Deferred<Result<Unit>> {
        if (hideFailure) return CompletableDeferred(Result.failure(IllegalStateException("storage")))
        items = items.filterNot { it.identifier == identifier }
        return CompletableDeferred(Result.success(Unit))
    }
    companion object {
        var hideFailure = false
        var items = emptyList<ArchiveEntry>()
        var pending: CompletableDeferred<List<ArchiveEntry>>? = null
        var thumbnailRequest: CompletableDeferred<Bitmap?>? = null
        var thumbnailsStarted = 0
        var thumbnailsCancelled = 0
    }
}
