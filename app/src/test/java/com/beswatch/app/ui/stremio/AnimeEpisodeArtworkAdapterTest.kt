package com.beswatch.app.ui.stremio

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.data.archive.EpisodeArtworkFixtures
import com.beswatch.app.data.archive.EpisodeArtworkPolicy
import com.beswatch.app.data.stremio.StremioMetaVideo
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class AnimeEpisodeArtworkAdapterTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
    private val activity = controller.get()

    @After fun cleanup() { scope.cancel(); controller.destroy() }

    private fun bitmap(color: Int) = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    private fun rows(count: Int) = (0 until count).map {
        EpisodeArtworkFixtures.video("raw:$it", "https://cdn.fixture.test/$it")
    }
    private fun list(adapter: AnimeEpisodeAdapter): RecyclerView = RecyclerView(activity).apply {
        layoutManager = LinearLayoutManager(activity)
        itemAnimator = null
        this.adapter = adapter
        activity.setContentView(this)
    }
    private fun layout(list: RecyclerView) {
        list.measure(View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(180, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 640, 180)
        shadowOf(Looper.getMainLooper()).idle()
    }
    private fun holders(list: RecyclerView) = (0 until list.childCount).map {
        list.getChildViewHolder(list.getChildAt(it)) as AnimeEpisodeAdapter.Holder
    }
    private fun isBitmap(h: AnimeEpisodeAdapter.Holder) = h.binding.animeEpisodeStill.drawable is BitmapDrawable

    @Test fun longListStartsOnlyAttachedRowsAndLegacyDisplayOnlyNeverRequestsArtwork() {
        val calls = mutableListOf<String>()
        val adapter = AnimeEpisodeAdapter(scope) { calls.add(it.url); bitmap(Color.BLUE) }
        val videos = rows(1000)
        adapter.submit(videos)
        adapter.setImagesEnabled(true)
        val list = list(adapter)
        layout(list)
        assertTrue(calls.isEmpty()) // no trustworthy provider binding
        adapter.submit(videos, EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(videos)))
        layout(list)
        assertTrue(calls.isNotEmpty())
        assertTrue(calls.size <= list.childCount)
        assertTrue(calls.size < 10)
        assertTrue(calls.none { it.endsWith("/999") })
        val before = calls.size
        list.scrollToPosition(900)
        layout(list)
        assertTrue(calls.size > before)
        assertTrue(calls.size < 20)
    }

    @Test fun recycledOrReboundHolderRejectsCompletedNonCooperativeOldMemberBitmap() {
        val old = CompletableDeferred<Bitmap?>()
        val first = rows(1)
        val newer = listOf(EpisodeArtworkFixtures.video("raw:new-video", "https://other.fixture.test/new"))
        val blue = bitmap(Color.BLUE)
        val adapter = AnimeEpisodeAdapter(scope) {
            if (it.url.endsWith("/0")) withContext(NonCancellable) { old.await() } else blue
        }
        val list = list(adapter)
        adapter.submit(first, EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(first)))
        adapter.setImagesEnabled(true)
        layout(list)
        val obsolete = holders(list).single()
        adapter.onViewRecycled(obsolete)
        assertFalse(isBitmap(obsolete))
        adapter.submit(newer, EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(newer, "raw:new-member"), generation = 2))
        layout(list)
        old.complete(bitmap(Color.RED))
        shadowOf(Looper.getMainLooper()).idle()
        val h = holders(list).single()
        assertSame(blue, (h.binding.animeEpisodeStill.drawable as BitmapDrawable).bitmap)
        assertEquals("raw:new-video", h.itemView.tag)
    }

    @Test fun stopDetachesWorkResetsPlaceholderAndCannotPublishUntilEnabledAgain() {
        val gate = CompletableDeferred<Bitmap?>()
        val videos = rows(1)
        val adapter = AnimeEpisodeAdapter(scope) { withContext(NonCancellable) { gate.await() } }
        adapter.submit(videos, EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(videos)))
        adapter.setImagesEnabled(true)
        val list = list(adapter)
        layout(list)
        adapter.setImagesEnabled(false)
        val h = holders(list).single()
        assertFalse(isBitmap(h))
        gate.complete(bitmap(Color.BLUE))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(isBitmap(h))
        adapter.setImagesEnabled(true)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(isBitmap(h))
    }

    @Test fun providerConfigurationInvalidationRejectsInflightAndLaterRequests() {
        var current = true
        val gate = CompletableDeferred<Bitmap?>()
        var calls = 0
        val videos = rows(1)
        val adapter = AnimeEpisodeAdapter(scope) { calls++; gate.await() }
        adapter.submit(videos, EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(videos), current = { current }))
        adapter.setImagesEnabled(true)
        val list = list(adapter)
        layout(list)
        assertEquals(1, calls)
        current = false
        gate.complete(bitmap(Color.RED))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(isBitmap(holders(list).single()))
        adapter.setImagesEnabled(false)
        adapter.setImagesEnabled(true)
        assertEquals(1, calls)
    }

    @Test fun artworkPublicationDoesNotChangeFocusLinksClickOrExactEpisodeSelection() {
        val gate = CompletableDeferred<Bitmap?>()
        val videos = rows(1)
        var selected: StremioMetaVideo? = null
        val adapter = AnimeEpisodeAdapter(scope) { gate.await() }.apply {
            memberFocusId = 123
            headerFocusId = 456
            onEpisodeClick { selected = it }
        }
        adapter.submit(videos, EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(videos)))
        adapter.setImagesEnabled(true)
        val list = list(adapter)
        layout(list)
        val h = holders(list).single()
        h.itemView.requestFocus()
        val focused = activity.window.decorView.findFocus()
        gate.complete(bitmap(Color.BLUE))
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(focused, activity.window.decorView.findFocus())
        assertEquals(123, h.itemView.nextFocusLeftId)
        assertEquals(456, h.itemView.nextFocusUpId)
        assertFalse(h.binding.animeEpisodeStill.isFocusable)
        h.itemView.performClick()
        assertSame(videos.single(), selected)
    }
}
