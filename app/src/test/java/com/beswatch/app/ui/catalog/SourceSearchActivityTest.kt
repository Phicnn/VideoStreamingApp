package com.beswatch.app.ui.catalog

import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.catalog.*
import com.beswatch.app.data.playability.*
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.*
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
class SourceSearchActivityTest {
    @Before fun reset() = SearchFixture.reset()
    private fun source(key: String = "one", provider: HomeProvider = HomeProvider.M3U) = HomeSource(key, "https://$key.example/list?token=SECRET", provider)
    private fun item(id: String, title: String = "Title $id") = HomeSourceItem(id, title, null,
        "https://cdn.example/$id.mp4?signature=PRIVATE", SourceContentIdentity.pending(ContentProvider.M3U))
    private fun setup(items: List<HomeSourceItem> = listOf(item("a")), source: HomeSource = source()) {
        SearchFixture.sources = listOf(source); SearchFixture.contents = mapOf(source.key to items)
    }
    private fun screen(saved: Bundle? = null, touch: Boolean = false) = run {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(touch)
        val controller = Robolectric.buildActivity(SearchFixture::class.java)
        (if (saved == null) controller.setup() else controller.create(saved).start().resume()).visible().also { layout(it.get()) }
    }
    private fun layout(activity: SearchFixture) {
        repeat(5) {
            val root = activity.window.decorView
            root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 360, 800); shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun grid(activity: SearchFixture) = activity.findViewById<RecyclerView>(R.id.sourceSearchItems)
    private fun query(activity: SearchFixture) = activity.findViewById<EditText>(R.id.sourceSearchQuery)
    private fun status(activity: SearchFixture) = activity.findViewById<TextView>(R.id.sourceSearchStatus)
    private fun card(activity: SearchFixture, index: Int = 0) = grid(activity).findViewHolderForAdapterPosition(index)!!.itemView

    @Test fun localTurkishLiteralSearchKeepsSourceScopedDuplicatesAndNeverReloadsPerKey() {
        val a = source("one"); val b = source("two")
        SearchFixture.sources = listOf(a, b)
        SearchFixture.contents = mapOf(a.key to listOf(item("same", "İSTANBUL [A].+")), b.key to listOf(item("same", "İSTANBUL [A].+")))
        val screen = screen(); val activity = screen.get()
        assertEquals(2, grid(activity).adapter!!.itemCount)
        for (text in listOf("istanbul", "[a].+", "no match", "")) { query(activity).setText(text); layout(activity) }
        assertEquals(2, SearchFixture.loads.size)
        assertEquals(2, SearchFixture.probes.size)
        assertEquals(2, grid(activity).adapter!!.itemCount)
        assertTrue(card(activity).contentDescription.toString().contains("one.example"))
        assertFalse(card(activity).contentDescription.toString().contains("SECRET"))
        assertTrue(activity.findViewById<View>(R.id.sourceSearchScope).isShown)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(SourceSearchActivity.matchesTitle("IŞIK", "ışık"))
        assertFalse(SourceSearchActivity.matchesTitle("IŞIK", "isik"))
        screen.pause().stop().destroy()
    }

    @Test fun mixedProviderCardsUseTheirExistingRoutesOnlyAfterExplicitSelection() {
        for (provider in HomeProvider.values().filter { it != HomeProvider.WEB }) {
            SearchFixture.reset()
            val entry = when (provider) {
                HomeProvider.ARCHIVE -> HomeSourceItem("film", "Film", null, null, SourceContentIdentity.archiveFeatureFilm("film")!!)
                HomeProvider.TILVIDS -> HomeSourceItem(SearchFixture.UUID, "Video", null, null, SourceContentIdentity.tilvids(SearchFixture.UUID)!!)
                else -> item("a")
            }
            setup(listOf(entry), source(provider = provider))
            val screen = screen(); val activity = screen.get()
            assertNull(shadowOf(activity).nextStartedActivity)
            card(activity).performClick(); layout(activity)
            val intent = shadowOf(activity).nextStartedActivity
            assertNotNull(provider.name, intent)
            assertEquals(if (provider == HomeProvider.ARCHIVE) ArchiveDetailsActivity::class.java.name else ArchivePlayerActivity::class.java.name, intent.component?.className)
            assertEquals(if (provider == HomeProvider.TILVIDS) 1 else 0, SearchFixture.resolves)
            assertNull(shadowOf(activity).nextStartedActivity)
            screen.pause().stop().destroy()
        }
    }

    @Test fun successiveVerifiedResultsDoNotStealQueryFocusOrAnnounceEveryCard() {
        setup(listOf(item("a"), item("b"), item("c")))
        for (id in listOf("a", "b", "c")) SearchFixture.probeGates[id] = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        assertTrue(query(activity).requestFocus())
        for (id in listOf("a", "b")) {
            SearchFixture.probeGates.getValue(id).complete(Unit); layout(activity)
            assertTrue(query(activity).hasFocus())
            assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, status(activity).accessibilityLiveRegion)
        }
        SearchFixture.probeGates.getValue("c").complete(Unit); layout(activity)
        assertEquals(3, grid(activity).adapter!!.itemCount)
        assertTrue(query(activity).hasFocus())
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, status(activity).accessibilityLiveRegion)
        screen.pause().stop().destroy()
    }

    @Test fun deadlinePublishesOnlyVerifiedPrefixAndExplicitRetryContinuesWithoutAutoQueue() {
        setup((0 until 7).map { item("id$it") })
        SearchFixture.probeGates["id0"] = CompletableDeferred(); SearchFixture.probeGates["id1"] = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9)); layout(activity)
        assertEquals(2, SearchFixture.probes.size)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        assertTrue(status(activity).text.toString().contains(activity.getString(R.string.source_search_partial, 1)))
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.sourceSearchRetry).visibility)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20)); layout(activity)
        assertEquals(2, SearchFixture.probes.size)
        activity.findViewById<View>(R.id.sourceSearchRetry).performClick(); layout(activity)
        assertEquals("id2", SearchFixture.probes[2].second)
        assertEquals(5, grid(activity).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }

    @Test fun removedRevisedOrExpiredResultCannotLaunchEvenBeforeAnotherFrame() {
        for (change in listOf("removed", "revision", "expiry")) {
            SearchFixture.reset(); setup(); SearchFixture.ttl = 1_000
            val screen = screen(); val activity = screen.get()
            when (change) {
                "removed" -> SearchFixture.sources = emptyList()
                "revision" -> SearchFixture.sources = listOf(source().copy(revision = 1))
                else -> SearchFixture.wall += 1_000
            }
            card(activity).performClick(); layout(activity)
            assertNull(change, shadowOf(activity).nextStartedActivity)
            assertEquals(change, 0, grid(activity).adapter!!.itemCount)
            screen.pause().stop().destroy()
        }
    }

    @Test fun nearestExpiryRemovesResultsAndDoesNotProbeUntilExplicitRetry() {
        setup(); SearchFixture.ttl = 1_000
        val screen = screen(); val activity = screen.get()
        SearchFixture.wall += 1_000
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)); layout(activity)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        assertEquals(1, SearchFixture.probes.size)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.sourceSearchRetry).visibility)
        screen.pause().stop().destroy()
    }

    @Test fun tilvidsResolutionRechecksExpiryAndStopRejectsLateResolution() {
        for (stop in listOf(false, true)) {
            SearchFixture.reset()
            setup(listOf(HomeSourceItem(SearchFixture.UUID, "Video", null, null, SourceContentIdentity.tilvids(SearchFixture.UUID)!!)), source(provider = HomeProvider.TILVIDS))
            SearchFixture.ttl = 1_000; SearchFixture.resolveGate = CompletableDeferred()
            val screen = screen(); val activity = screen.get()
            card(activity).performClick(); layout(activity)
            if (stop) screen.pause().stop() else SearchFixture.wall += 1_000
            SearchFixture.resolveGate!!.complete("https://cdn.example/late.mp4"); layout(activity)
            assertNull(shadowOf(activity).nextStartedActivity)
            if (stop) screen.destroy() else screen.pause().stop().destroy()
        }
    }

    @Test fun loadConcurrencyIsTwoAndStoppingDoesNotStartQueuedSources() {
        SearchFixture.sources = (1..3).map { source("source$it") }
        SearchFixture.contents = SearchFixture.sources.associate { it.key to listOf(item("a")) }
        SearchFixture.sources.forEach { SearchFixture.loadGates[it.key] = CompletableDeferred() }
        val screen = screen(); val activity = screen.get()
        assertEquals(2, SearchFixture.loads.size)
        screen.pause().stop()
        SearchFixture.loadGates.values.forEach { it.complete(Unit) }; layout(activity)
        assertEquals(2, SearchFixture.loads.size)
        assertTrue(SearchFixture.probes.isEmpty())
        screen.destroy()
    }

    @Test fun originalProviderWindowsAreBoundedAndPartialScopeRemainsVisible() {
        val archive = source("archive", HomeProvider.ARCHIVE); val playlist = source("playlist")
        SearchFixture.sources = listOf(archive, playlist)
        SearchFixture.contents = mapOf(archive.key to (0 until 10).map { item("archive$it") }, playlist.key to (0 until HomeSources.MAX_SHELF_ITEMS + 5).map { item("list$it") })
        val screen = screen(); val activity = screen.get()
        assertEquals(6, SearchFixture.probes.count { it.first == archive.key })
        assertEquals(HomeSources.MAX_SHELF_ITEMS, SearchFixture.probes.count { it.first == playlist.key })
        assertEquals(6 + HomeSources.MAX_SHELF_ITEMS, grid(activity).adapter!!.itemCount)
        assertTrue(status(activity).text.toString().contains(activity.getString(R.string.source_search_partial, 2)))
        screen.pause().stop().destroy()
    }

    @Test fun queryCursorAndHashedSelectionRestoreWithoutRawStreamsOrMalformedStateCrash() {
        setup(listOf(item("a", "Alpha"), item("b", "Beta")))
        val first = screen(); val activity = first.get()
        query(activity).setText("a"); query(activity).setSelection(0); layout(activity)
        assertTrue(card(activity, 1).requestFocus()); layout(activity)
        val state = Bundle(); first.pause().saveInstanceState(state).stop().destroy()
        assertTrue(state.getString("selected")!!.matches(Regex("[a-f0-9]{64}")))
        assertFalse(state.toString().contains("PRIVATE"))
        val second = screen(state); val recreated = second.get()
        assertEquals("a", query(recreated).text.toString())
        assertEquals(0, query(recreated).selectionStart)
        assertTrue(card(recreated, 1).hasFocus())
        second.pause().stop().destroy()
        val bad = screen(Bundle().apply { putInt("query", 9); putString("selected", "https://invalid/stream"); putInt("cursor", Int.MAX_VALUE) })
        assertEquals("", query(bad.get()).text.toString())
        bad.pause().stop().destroy()
    }

    private fun filters(activity: SearchFixture) = activity.findViewById<LinearLayout>(R.id.sourceSearchFilters)
    private fun chip(activity: SearchFixture, index: Int) = filters(activity).getChildAt(index) as Button

    @Test fun sourceChipsFilterLoadedResultsLocallyWithoutReloadingOrProbing() {
        val a = source("one"); val b = source("two")
        SearchFixture.sources = listOf(a, b)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha")), b.key to listOf(item("b1", "Alpha")))
        val screen = screen(); val activity = screen.get()
        assertEquals(2, grid(activity).adapter!!.itemCount)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.sourceSearchFilterScroll).visibility)
        assertEquals(3, filters(activity).childCount)
        assertTrue(chip(activity, 0).text.contains("2"))
        val loads = SearchFixture.loads.size; val probes = SearchFixture.probes.size
        chip(activity, 1).performClick(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(card(activity).contentDescription.toString().contains("one.example"))
        assertTrue(chip(activity, 1).isSelected)
        assertEquals(loads, SearchFixture.loads.size)
        assertEquals(probes, SearchFixture.probes.size)
        chip(activity, 0).performClick(); layout(activity)
        assertEquals(2, grid(activity).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }

    @Test fun filterSelectionIsHashedRestorableAndResetsWhenItsSourceDisappears() {
        val a = source("one"); val b = source("two")
        SearchFixture.sources = listOf(a, b)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha")), b.key to listOf(item("b1", "Alpha")))
        val first = screen(); val activity = first.get()
        chip(activity, 2).performClick(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(card(activity).contentDescription.toString().contains("two.example"))
        val state = Bundle(); first.pause().saveInstanceState(state).stop().destroy()
        assertTrue(state.getString("filter")!!.matches(Regex("[a-f0-9]{64}")))
        assertFalse(state.toString().contains("SECRET"))
        val second = screen(state); val recreated = second.get()
        assertEquals(1, grid(recreated).adapter!!.itemCount)
        assertTrue(card(recreated).contentDescription.toString().contains("two.example"))
        SearchFixture.sources = listOf(a)
        second.pause(); second.resume(); layout(recreated)
        assertEquals(1, grid(recreated).adapter!!.itemCount)
        assertEquals(View.GONE, recreated.findViewById<View>(R.id.sourceSearchFilterScroll).visibility)
        second.pause().stop().destroy()
    }

    private fun chipFor(activity: SearchFixture, text: String): Button? =
        (0 until filters(activity).childCount).map { filters(activity).getChildAt(it) as Button }.firstOrNull { it.text.contains(text) }

    @Test fun statusStaysCompactAndDoesNotRepeatTheScopeText() {
        val a = source("one")
        SearchFixture.sources = listOf(a)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha One")))
        val screen = screen(); val activity = screen.get()
        assertEquals(1, grid(activity).adapter!!.itemCount)
        val text = status(activity).text.toString()
        assertTrue(text, text.lines().size <= 2)
        assertFalse(text, text.contains(activity.getString(R.string.source_search_scope)))
        assertTrue(text, text.contains(activity.getString(R.string.source_search_count, 1)))
        screen.pause().stop().destroy()
    }
    @Test fun catalogueResultsFollowTheChosenSourceFilterAndChipCounts() {
        val a = source("one"); val b = source("two")
        SearchFixture.sources = listOf(a, b)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha One")), b.key to listOf(item("b1", "Alpha Two")))
        SearchFixture.catalogue = mapOf(a.key to listOf(item("cat", "Alpha Dressed")))
        val screen = screen(); val activity = screen.get()
        query(activity).setText("alpha"); layout(activity)
        assertEquals(2, grid(activity).adapter!!.itemCount)
        activity.findViewById<View>(R.id.sourceSearchCatalogue).performClick(); layout(activity)
        assertEquals(3, grid(activity).adapter!!.itemCount)
        assertTrue(chip(activity, 0).text.contains("3"))
        chipFor(activity, "two.example")!!.performClick(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(card(activity).contentDescription.toString().contains("two.example"))
        assertFalse(card(activity).contentDescription.toString().contains("Dressed"))
        assertTrue(chip(activity, 0).text.contains("3"))
        screen.pause().stop().destroy()
    }

    @Test fun expiredCatalogueResultDisappearsInsteadOfStayingInert() {
        val a = source("one")
        SearchFixture.sources = listOf(a)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha One")))
        SearchFixture.catalogue = mapOf(a.key to listOf(item("cat", "Alpha Dressed")))
        SearchFixture.ttl = 1_000
        val screen = screen(); val activity = screen.get()
        query(activity).setText("alpha"); layout(activity)
        activity.findViewById<View>(R.id.sourceSearchCatalogue).performClick(); layout(activity)
        assertEquals(2, grid(activity).adapter!!.itemCount)
        SearchFixture.wall += 1_000
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2)); layout(activity)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }

    @Test fun catalogueStatusReportsTheHonestCandidateDenominator() {
        val a = source("one")
        SearchFixture.sources = listOf(a)
        SearchFixture.contents = mapOf(a.key to listOf(item("loaded", "Loaded One")))
        SearchFixture.catalogue = mapOf(a.key to listOf(item("good", "Alpha Good"), item("bad", "Alpha Bad")))
        SearchFixture.failing = setOf("bad")
        val screen = screen(); val activity = screen.get()
        query(activity).setText("alpha"); layout(activity)
        activity.findViewById<View>(R.id.sourceSearchCatalogue).performClick(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(status(activity).text.toString().contains(activity.getString(R.string.source_search_catalogue_count, 1, 2)))
        screen.pause().stop().destroy()
    }

    @Test fun catalogueStatusAdmitsWhenOnlyTheFirstCandidateBatchWasSearched() {
        val a = source("one")
        SearchFixture.sources = listOf(a)
        SearchFixture.contents = mapOf(a.key to listOf(item("loaded", "Loaded One")))
        SearchFixture.catalogue = mapOf(a.key to (0 until 12).map { item("c$it", "Alpha $it") })
        val screen = screen(); val activity = screen.get()
        query(activity).setText("alpha"); layout(activity)
        activity.findViewById<View>(R.id.sourceSearchCatalogue).performClick(); layout(activity)
        assertTrue(status(activity).text.toString().contains(activity.getString(R.string.source_search_catalogue_truncated, 12)))
        screen.pause().stop().destroy()
    }
    @Test fun moreResultsPagesTheCatalogueForwardWithoutReprobingPageOne() {
        val a = source("one")
        SearchFixture.sources = listOf(a)
        SearchFixture.contents = mapOf(a.key to listOf(item("loaded", "Loaded One")))
        SearchFixture.catalogue = mapOf(a.key to (0 until 12).map { item("p$it", "Alpha $it") })
        SearchFixture.cataloguePageTwo = mapOf(a.key to listOf(item("p12", "Alpha 12")))
        SearchFixture.catalogueHasMore = true
        val screen = screen(); val activity = screen.get()
        query(activity).setText("alpha"); layout(activity)
        activity.findViewById<View>(R.id.sourceSearchCatalogue).performClick(); layout(activity)
        assertEquals(12, grid(activity).adapter!!.itemCount)
        val more = activity.findViewById<View>(R.id.sourceSearchMore)
        assertEquals(View.VISIBLE, more.visibility)
        more.performClick(); layout(activity)
        assertEquals(13, grid(activity).adapter!!.itemCount)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.sourceSearchMore).visibility)
        assertEquals(listOf(1, 2), SearchFixture.catalogueCalls.map { it.third })
        screen.pause().stop().destroy()
    }
    @Test fun catalogueSearchFindsTitlesTheHomeScreenNeverLoaded() {
        val a = source("one")
        SearchFixture.sources = listOf(a)
        SearchFixture.contents = mapOf(a.key to listOf(item("loaded", "Loaded One")))
        SearchFixture.catalogue = mapOf(a.key to listOf(item("dressed", "Dressed to Kill")))
        val screen = screen(); val activity = screen.get()
        assertEquals(1, grid(activity).adapter!!.itemCount)
        query(activity).setText("dressed"); layout(activity)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        assertTrue(SearchFixture.catalogueCalls.isEmpty())
        val catalogue = activity.findViewById<View>(R.id.sourceSearchCatalogue)
        assertEquals(View.VISIBLE, catalogue.visibility)
        catalogue.performClick(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(card(activity).contentDescription.toString().contains("Dressed to Kill"))
        assertTrue(SearchFixture.probes.any { it.second == "dressed" })
        assertEquals(1, SearchFixture.catalogueCalls.size)
        screen.pause().stop().destroy()
    }

    @Test fun catalogueSearchWithoutMatchesSaysSoInsteadOfShowingNothing() {
        val a = source("one")
        SearchFixture.sources = listOf(a)
        SearchFixture.contents = mapOf(a.key to listOf(item("loaded", "Loaded One")))
        SearchFixture.catalogue = emptyMap()
        val screen = screen(); val activity = screen.get()
        query(activity).setText("zzz"); layout(activity)
        activity.findViewById<View>(R.id.sourceSearchCatalogue).performClick(); layout(activity)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        assertTrue(status(activity).text.toString().contains(activity.getString(R.string.source_search_catalogue_none)))
        screen.pause().stop().destroy()
    }

    @Test fun chipActivationKeepsFocusInsideTheFilterRowAndNeverFallsToBack() {
        val a = source("one"); val b = source("two")
        SearchFixture.sources = listOf(a, b)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha")), b.key to listOf(item("b1", "Alpha")))
        val screen = screen(); val activity = screen.get()
        assertTrue(chip(activity, 1).requestFocus())
        chip(activity, 1).performClick(); layout(activity)
        assertTrue(filters(activity).hasFocus())
        assertTrue(chip(activity, 1).isSelected)
        assertTrue(chip(activity, 1).hasFocus())
        assertFalse(activity.findViewById<View>(R.id.sourceSearchBack).hasFocus())
        screen.pause().stop().destroy()
    }

    @Test fun aTransientRegistryReadFailureDoesNotDiscardTheChosenSource() {
        val a = source("one"); val b = source("two")
        SearchFixture.sources = listOf(a, b)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha")), b.key to listOf(item("b1", "Alpha")))
        val screen = screen(); val activity = screen.get()
        chip(activity, 2).performClick(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        SearchFixture.registryFails = true
        screen.pause(); screen.resume(); layout(activity)
        SearchFixture.registryFails = false
        screen.pause(); screen.resume(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        assertTrue(card(activity).contentDescription.toString().contains("two.example"))
        screen.pause().stop().destroy()
    }

    @Test fun filteredSourceWithoutTitleMatchExplainsTheEmptyResult() {
        val a = source("one"); val b = source("two")
        SearchFixture.sources = listOf(a, b)
        SearchFixture.contents = mapOf(a.key to listOf(item("a1", "Alpha")), b.key to listOf(item("b1", "Beta")))
        val screen = screen(); val activity = screen.get()
        query(activity).setText("a"); layout(activity)
        assertEquals(2, grid(activity).adapter!!.itemCount)
        chip(activity, 2).performClick(); layout(activity)
        assertEquals(1, grid(activity).adapter!!.itemCount)
        query(activity).setText("alp"); layout(activity)
        assertEquals(0, grid(activity).adapter!!.itemCount)
        assertTrue(status(activity).text.toString().contains(activity.getString(R.string.source_search_filter_none)))
        // The chosen chip stays visible even at zero matches (alongside the source that still matches), so the
        // empty grid always has an explanation and a way back.
        assertEquals(3, filters(activity).childCount)
        assertTrue(chip(activity, 2).isSelected)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.sourceSearchFilterScroll).visibility)
        screen.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun tvAndTouchInputHaveReachableBackAndQueryWithoutProgressFocusSteal() {
        setup()
        val screen = screen(); val activity = screen.get()
        val root = activity.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY)); root.layout(0, 0, 960, 540)
        assertTrue(query(activity).height >= 48)
        assertTrue(activity.findViewById<View>(R.id.sourceSearchBack).height >= 48)
        assertTrue(query(activity).requestFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.findViewById<View>(R.id.sourceSearchBack).performClick()
        assertTrue(activity.isFinishing)
        screen.pause().stop().destroy()
        val phone = screen(touch = true)
        query(phone.get()).setText("a"); layout(phone.get())
        assertTrue(query(phone.get()).hasFocus())
        assertNull(shadowOf(phone.get()).nextStartedActivity)
        phone.pause().stop().destroy()
    }
}

class SearchFixture : SourceSearchActivity() {
    override fun readEnabledSources() = if (registryFails) throw IllegalStateException("registry unavailable") else sources
    override suspend fun loadSource(source: HomeSource): List<HomeSourceItem> {
        loads += source.key
        val result = contents[source.key].orEmpty()
        loadGates[source.key]?.await()
        return result
    }
    override suspend fun catalogueCandidates(source: HomeSource, query: String, page: Int): Pair<List<HomeSourceItem>, Boolean> {
        catalogueCalls += Triple(source.key, query, page)
        val items = if (page == 1) catalogue[source.key].orEmpty() else cataloguePageTwo[source.key].orEmpty()
        return items.filter { SourceSearchActivity.matchesTitle(it.title, query) } to (catalogueHasMore && page == 1)
    }
    override fun createCoordinator() = coordinator
    override suspend fun loadThumbnail(url: String, tilvids: Boolean): Bitmap? = null
    override suspend fun resolveTilvids(uuid: String): String {
        resolves++
        return withContext(NonCancellable) { resolveGate?.await() ?: "https://cdn.example/video.mp4" }
    }
    companion object {
        const val UUID = "12345678-1234-1234-1234-123456789abc"
        var wall = 10_000L
        var ttl = 100_000L
        var catalogueCalls = mutableListOf<Triple<String, String, Int>>()
        var catalogue = emptyMap<String, List<HomeSourceItem>>()
        var cataloguePageTwo = emptyMap<String, List<HomeSourceItem>>()
        var catalogueHasMore = false
        var registryFails = false
        var failing = emptySet<String>()
        var sources = emptyList<HomeSource>()
        var contents = emptyMap<String, List<HomeSourceItem>>()
        val loads = mutableListOf<String>()
        val probes = mutableListOf<Pair<String, String>>()
        val loadGates = mutableMapOf<String, CompletableDeferred<Unit>>()
        val probeGates = mutableMapOf<String, CompletableDeferred<Unit>>()
        var resolveGate: CompletableDeferred<String>? = null
        var resolves = 0
        var coordinator = buildCoordinator()
        fun reset() {
            wall = 10_000; ttl = 100_000; sources = emptyList(); contents = emptyMap(); loads.clear(); probes.clear()
            registryFails = false; failing = emptySet()
            catalogue = emptyMap(); cataloguePageTwo = emptyMap(); catalogueHasMore = false; catalogueCalls = mutableListOf()
            loadGates.clear(); probeGates.clear(); resolveGate = null; resolves = 0; coordinator = buildCoordinator()
        }
        private fun buildCoordinator() = PlayabilityCoordinator(clock = { wall }, verifier = { source, item ->
            probes += source.key to item.id
            probeGates[item.id]?.await()
            if (item.id in failing)
                PlayabilityRecord(source.key, source.provider, item.id, PlayabilityState.FAILED, null, wall, ttl)
            else
                PlayabilityRecord(source.key, source.provider, item.id, PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, wall, ttl)
        })
    }
}
