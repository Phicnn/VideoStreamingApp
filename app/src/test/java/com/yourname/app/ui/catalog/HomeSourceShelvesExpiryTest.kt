package com.yourname.app.ui.catalog

import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.catalog.*
import com.yourname.app.data.playability.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class HomeSourceShelvesExpiryTest {
    @Before fun reset() = ExpiryFixture.reset()

    private fun source(provider: HomeProvider = HomeProvider.M3U) = HomeSource("one", "https://example.org/list", provider)
    private fun item(id: String) = HomeSourceItem(id, "Title $id", null, "https://example.org/$id.mp4",
        SourceContentIdentity.pending(ContentProvider.M3U))
    private fun seed(source: HomeSource, items: List<HomeSourceItem>, ttls: List<Long>) {
        val keys = PlayabilityKey.keys(source, items)
        items.indices.forEach { index -> ExpiryFixture.store.record(PlayabilityRecord(source.key, source.provider,
            keys[index], PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, ExpiryFixture.wall, ttls[index])) }
    }
    private fun configure(items: List<HomeSourceItem> = listOf(item("a")), source: HomeSource = source()) {
        ExpiryFixture.sources = listOf(source); ExpiryFixture.items = items
    }
    private fun screen() = Robolectric.buildActivity(ExpiryFixture::class.java).setup().visible().also {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        layout(it.get())
    }
    private fun layout(activity: ExpiryFixture) {
        repeat(5) {
            val root = activity.window.decorView
            root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 360, 800); shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun shelf(activity: ExpiryFixture) = activity.findViewById<LinearLayout>(R.id.catalogSourceShelves).getChildAt(0) as LinearLayout
    private fun rail(activity: ExpiryFixture) = shelf(activity).getChildAt(3) as RecyclerView
    private fun card(activity: ExpiryFixture, index: Int = 0) = rail(activity).findViewHolderForAdapterPosition(index)!!.itemView
    private fun shelves(activity: ExpiryFixture): HomeSourceShelves = CatalogHomeActivity::class.java
        .getDeclaredField("sourceShelves").apply { isAccessible = true }.get(activity) as HomeSourceShelves
    private fun advance(activity: ExpiryFixture, millis: Long) {
        ExpiryFixture.wall += millis
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis)); layout(activity)
    }

    @Test fun simultaneousExpiryRemovesCardsAndStartsOnePassWithoutRefetch() {
        configure(listOf(item("a"), item("b")))
        val controller = screen(); val activity = controller.get()
        ExpiryFixture.gates["a"] = CompletableDeferred(); ExpiryFixture.gates["b"] = CompletableDeferred()
        advance(activity, 1_000)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("a", "b", "a", "b"), ExpiryFixture.calls)
        assertEquals(1, ExpiryFixture.loads)
        assertNull(shadowOf(activity).nextStartedActivity)
        ExpiryFixture.gates.values.forEach { it.complete(Unit) }; layout(activity)
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertEquals(2, shelves(activity).verificationSummaries().single().publishedCards)
        controller.pause().stop().destroy()
    }

    @Test fun failedRevalidationDoesNotAutopollOrLoop() {
        configure()
        val controller = screen(); val activity = controller.get()
        ExpiryFixture.failing = setOf("a")
        advance(activity, 1_000)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("a", "a"), ExpiryFixture.calls)
        advance(activity, 10_000)
        assertEquals(listOf("a", "a"), ExpiryFixture.calls)
        assertEquals(View.VISIBLE, shelf(activity).getChildAt(2).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun forwardJumpClickAtExactBoundaryCannotLaunchBeforeTimerWakes() {
        configure()
        val controller = screen(); val activity = controller.get()
        ExpiryFixture.gates["a"] = CompletableDeferred()
        ExpiryFixture.wall += 1_000
        card(activity).performClick(); layout(activity)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("a", "a"), ExpiryFixture.calls)
        controller.pause().stop().destroy()
    }

    @Test fun backwardClockJumpMakesFutureEvidenceUnclickable() {
        configure()
        val controller = screen(); val activity = controller.get()
        ExpiryFixture.gates["a"] = CompletableDeferred()
        ExpiryFixture.wall -= 1
        card(activity).performClick(); layout(activity)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("a", "a"), ExpiryFixture.calls)
        controller.pause().stop().destroy()
    }

    @Test fun expiryDuringAnActivePassCoalescesOneFollowupAndKeepsFreshCards() {
        val items = listOf(item("a"), item("b"))
        configure(items); seed(source(), listOf(items[0]), listOf(100))
        ExpiryFixture.gates["b"] = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        ExpiryFixture.gates["a"] = CompletableDeferred()
        advance(activity, 100)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("b"), ExpiryFixture.calls)
        ExpiryFixture.gates.getValue("b").complete(Unit); layout(activity)
        assertEquals(listOf("b", "a"), ExpiryFixture.calls)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals("Title b", card(activity).findViewById<TextView>(R.id.myListTitle).text.toString())
        ExpiryFixture.gates.getValue("a").complete(Unit); layout(activity)
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("b", "a"), ExpiryFixture.calls)
        controller.pause().stop().destroy()
    }

    @Test fun stopAndHiddenHomeCancelExpiryAndResumeChecksCurrentWallWithoutRefetch() {
        configure()
        val controller = screen(); val activity = controller.get()
        activity.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(activity)
        advance(activity, 1_000)
        assertEquals(listOf("a"), ExpiryFixture.calls)
        ExpiryFixture.gates["a"] = CompletableDeferred()
        activity.findViewById<View>(R.id.catalogNavHome).performClick(); layout(activity)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("a", "a"), ExpiryFixture.calls)
        assertEquals(1, ExpiryFixture.loads)
        controller.pause().stop()
        assertEquals(listOf("a"), ExpiryFixture.cancelled)
        advance(activity, 1_000)
        assertEquals(listOf("a", "a"), ExpiryFixture.calls)
        ExpiryFixture.gates.getValue("a").complete(Unit)
        controller.start().resume().visible(); layout(activity)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("a", "a", "a"), ExpiryFixture.calls)
        assertEquals(1, ExpiryFixture.loads)
        controller.pause().stop().destroy()
    }

    @Test fun replacementCancelsOldRevalidationAndCannotPublishOldCards() {
        configure()
        val controller = screen(); val activity = controller.get()
        val old = CompletableDeferred<Unit>(); ExpiryFixture.gates["a"] = old
        advance(activity, 1_000)
        ExpiryFixture.sources = listOf(source().copy(url = "https://example.org/replacement"))
        ExpiryFixture.items = listOf(item("b"))
        shelves(activity).resume(); layout(activity)
        assertEquals(listOf("a"), ExpiryFixture.cancelled)
        old.complete(Unit); layout(activity)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals("Title b", card(activity).findViewById<TextView>(R.id.myListTitle).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun sameKeyRevisionReplacementCannotRearmOldExpiryOrCoalescedVerification() {
        val items = listOf(item("a"), item("b"), item("c"))
        configure(items); seed(source(), items, listOf(100, 200, 5_000))
        val controller = screen(); val activity = controller.get()
        val old = CompletableDeferred<Unit>(); ExpiryFixture.gates["a"] = old
        advance(activity, 100) // a is being reverified; b and c still have fresh evidence.
        advance(activity, 100) // b expires during that held pass and requests one coalesced pass.
        val field = HomeSourceShelves::class.java.getDeclaredField("shelves").apply { isAccessible = true }
        val oldShelf = (field.get(shelves(activity)) as Map<*, *>)["one"]!!
        fun oldField(name: String) = oldShelf.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(oldShelf)
        assertEquals(true, oldField("reverifyPending"))
        assertTrue((oldField("verify") as Job).isActive)
        assertTrue((oldField("expiry") as Job).isActive)
        val oldProgress = oldField("nextProbeIndex")

        ExpiryFixture.sources = listOf(source().copy(revision = 1))
        ExpiryFixture.items = listOf(item("replacement"))
        shelves(activity).resume(); layout(activity)
        assertEquals(false, oldField("reverifyPending"))
        assertFalse((oldField("verify") as Job).isActive)
        assertFalse((oldField("expiry") as Job).isActive)
        assertEquals(listOf("a"), ExpiryFixture.cancelled)
        assertEquals(listOf("a", "replacement"), ExpiryFixture.calls)
        old.complete(Unit); advance(activity, 400)
        assertEquals("cancelled old pass cannot mutate future continuation", oldProgress, oldField("nextProbeIndex"))
        assertEquals(listOf("a", "replacement"), ExpiryFixture.calls)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals("Title replacement", card(activity).findViewById<TextView>(R.id.myListTitle).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun tilvidsResolutionRechecksFreshnessBeforeLaunch() {
        val uuid = "12345678-1234-1234-1234-123456789abc"
        val item = HomeSourceItem(uuid, "Tilvids", null, null, SourceContentIdentity.tilvids(uuid)!!)
        configure(listOf(item), source(HomeProvider.TILVIDS))
        ExpiryFixture.resolveGate = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        card(activity).performClick(); layout(activity)
        ExpiryFixture.gates[uuid] = CompletableDeferred()
        ExpiryFixture.wall += 1_000
        ExpiryFixture.resolveGate!!.complete("https://example.org/video.mp4"); layout(activity)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(listOf(uuid, uuid), ExpiryFixture.calls)
        controller.pause().stop().destroy()
    }

    @Test fun expiryMovesFocusToNearestSurvivorAndReaddDoesNotStealUserFocus() {
        val items = listOf(item("a"), item("b"))
        configure(items); seed(source(), items, listOf(100, 1_000))
        val controller = screen(); val activity = controller.get()
        assertTrue(card(activity).requestFocus()); layout(activity)
        ExpiryFixture.gates["a"] = CompletableDeferred()
        advance(activity, 100)
        assertEquals("Title b", rail(activity).findFocus()!!.findViewById<TextView>(R.id.myListTitle).text.toString())
        val cta = activity.findViewById<View>(R.id.catalogFeatureDetails)
        shelves(activity).userInteraction(); assertTrue(cta.requestFocus())
        ExpiryFixture.gates.getValue("a").complete(Unit); layout(activity)
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertTrue(cta.hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun freshClickDuringRevalidationLaunchesOnceAndCancelsHomeWork() {
        val items = listOf(item("a"), item("b"))
        configure(items); seed(source(), items, listOf(100, 1_000))
        val controller = screen(); val activity = controller.get()
        ExpiryFixture.gates["a"] = CompletableDeferred()
        advance(activity, 100)
        card(activity).performClick(); layout(activity)
        assertNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(listOf("a"), ExpiryFixture.cancelled)
        advance(activity, 2_000)
        assertEquals(listOf("a"), ExpiryFixture.calls)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun allFreshSurvivorsStayVisibleAndFocusedWhileCachesAreDeliveredAgain() {
        val items = listOf(item("a"), item("b"), item("c"))
        configure(items); seed(source(), items, listOf(100, 1_000, 1_000))
        val controller = screen(); val activity = controller.get()
        assertTrue(card(activity, 2).requestFocus()); layout(activity)
        ExpiryFixture.gates["a"] = CompletableDeferred()
        advance(activity, 100)
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertEquals("Title c", rail(activity).findFocus()!!.findViewById<TextView>(R.id.myListTitle).text.toString())
        ExpiryFixture.gates.getValue("a").complete(Unit); layout(activity)
        assertEquals(3, rail(activity).adapter!!.itemCount)
        assertEquals("Title c", rail(activity).findFocus()!!.findViewById<TextView>(R.id.myListTitle).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun realDpadMoveCancelsPendingReaddRestorationBeforeFrameworkLayout() {
        val items = listOf(item("a"), item("b"), item("c"))
        configure(items); seed(source(), items, listOf(100, 1_000, 1_000))
        val controller = screen(); val activity = controller.get()
        assertTrue(card(activity, 2).requestFocus()); layout(activity)
        ExpiryFixture.gates["a"] = CompletableDeferred()
        advance(activity, 100)
        assertEquals("Title c", rail(activity).findFocus()!!.findViewById<TextView>(R.id.myListTitle).text.toString())
        // Re-add a before the next layout: the old holder positions cannot describe the new list yet.
        ExpiryFixture.gates.getValue("a").complete(Unit)
        assertTrue(activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)))
        val chosen = activity.window.decorView.findFocus()
        assertNotNull("the consumed D-pad move must select a destination", chosen)
        assertTrue(chosen!!.isAttachedToWindow)
        assertFalse("UP must leave the source rail", rail(activity).hasFocus())
        assertNotSame(rail(activity), chosen)
        layout(activity)
        assertSame("later layout/restore must honor the user's actual destination", chosen, activity.window.decorView.findFocus())
        assertTrue(chosen.hasFocus())
        controller.pause().stop().destroy()
    }
}

class ExpiryFixture : LocalCatalogHomeFixture() {
    override fun readHomeSources() = sources
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> { loads++; return items }
    override suspend fun loadHomeSourceThumbnail(url: String, tilvids: Boolean): Bitmap? = null
    override fun createPlayabilityCoordinator() = coordinator
    override suspend fun resolveHomeTilvids(uuid: String) = resolveGate?.await() ?: "https://example.org/video.mp4"

    companion object {
        var wall = 10_000L
        var sources = emptyList<HomeSource>()
        var items = emptyList<HomeSourceItem>()
        var failing = emptySet<String>()
        var loads = 0
        val calls = mutableListOf<String>()
        val cancelled = mutableListOf<String>()
        val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
        var resolveGate: CompletableDeferred<String>? = null
        var store = PlayabilityStore()
        var coordinator = coordinator()
        fun reset() {
            wall = 10_000; sources = emptyList(); items = emptyList(); failing = emptySet(); loads = 0
            calls.clear(); cancelled.clear(); gates.clear(); resolveGate = null; store = PlayabilityStore()
            coordinator = coordinator()
        }
        private fun coordinator() = PlayabilityCoordinator(store = store, clock = { wall }, verifier = { source, item ->
            calls += item.id
            try { gates[item.id]?.await() } catch (cancel: CancellationException) { cancelled += item.id; throw cancel }
            val failed = item.id in failing
            PlayabilityRecord(source.key, source.provider, item.id,
                if (failed) PlayabilityState.FAILED else PlayabilityState.VERIFIED,
                if (failed) null else PlayabilityEvidence.STREAM_PROBE, wall, if (failed) 0 else 1_000,
                if (failed) ArchiveErrorKind.NETWORK else null)
        })
    }
}
