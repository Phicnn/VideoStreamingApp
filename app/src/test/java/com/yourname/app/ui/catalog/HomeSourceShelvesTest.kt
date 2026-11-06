package com.yourname.app.ui.catalog

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.catalog.*
import com.yourname.app.ui.archive.ArchiveDetailsActivity
import com.yourname.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi", shadows = [com.yourname.app.data.catalog.AndroidAtomicRenameShadow::class])
@LooperMode(LooperMode.Mode.PAUSED)
class HomeSourceShelvesTest {
    @get:Rule val temporary=org.junit.rules.TemporaryFolder()
    private fun source(key: String, provider: HomeProvider = HomeProvider.M3U) = HomeSource(key, "https://example.org/$key.m3u", provider)
    @Before fun reset() {
        SourcesFixture.sources = listOf(source("one"))
        SourcesFixture.loaders.clear(); SourcesFixture.starts.clear(); SourcesFixture.resolves.clear()
        SourcesFixture.failure = null; SourcesFixture.resolvePending = null; SourcesFixture.readFailure = false
        SourcesFixture.index=null
        SourcesFixture.contents = (0..14).map { HomeSourceItem("id$it", "Source title $it", null, "https://example.org/$it.mp4", SourceContentIdentity.pending(ContentProvider.M3U)) }
    }
    private fun screen(): org.robolectric.android.controller.ActivityController<SourcesFixture> {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        return Robolectric.buildActivity(SourcesFixture::class.java).setup().visible().also { layout(it.get()) }
    }
    private fun layout(activity: SourcesFixture) {
        repeat(5) {
            val root = activity.window.decorView
            root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 360, 800); shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun shelf(activity: SourcesFixture, index: Int = 0) = activity.findViewById<LinearLayout>(R.id.catalogSourceShelves).getChildAt(index) as LinearLayout
    private fun rail(activity: SourcesFixture, index: Int = 0) = shelf(activity, index).getChildAt(3) as RecyclerView
    private fun status(activity: SourcesFixture) = (shelf(activity).getChildAt(1) as TextView).text.toString()
    private fun countText(activity: SourcesFixture, count: Int) =
        activity.resources.getQuantityString(R.plurals.home_sources_count, count, count)
    private fun retry(activity: SourcesFixture) = (shelf(activity).getChildAt(2) as Button).also {
        // The same string is sentence case elsewhere; the shelf must not force capitals.
        assertNull(it.transformationMethod)
    }
    private fun click(activity: SourcesFixture) { rail(activity).findViewHolderForAdapterPosition(0)!!.itemView.performClick(); layout(activity) }

    @Test fun realTitlesRenderTheNaturalPageAndM3uUsesSharedPlayerOnlyAfterClick() {
        val screen = screen(); val a = screen.get()
        assertEquals(15, rail(a).adapter!!.itemCount)
        assertEquals("Source title 0", rail(a).findViewHolderForAdapterPosition(0)!!.itemView.findViewById<TextView>(R.id.myListTitle).text)
        assertNull(shadowOf(a).nextStartedActivity); assertTrue(SourcesFixture.resolves.isEmpty())
        click(a); click(a)
        assertEquals(ArchivePlayerActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        assertNull(shadowOf(a).nextStartedActivity)
        screen.pause().stop().destroy()
    }
    @Test fun archiveOpensIdentifierDetailsAndDoesNotResolve() {
        SourcesFixture.sources = listOf(source("archive", HomeProvider.ARCHIVE))
        SourcesFixture.contents = listOf(HomeSourceItem("transient-ui-row", "Archive film", null, identity = SourceContentIdentity.archiveFeatureFilm("id0")!!))
        val screen = screen(); val a = screen.get(); layout(a); click(a)
        val intent = shadowOf(a).nextStartedActivity
        assertEquals(ArchiveDetailsActivity::class.java.name, intent.component?.className)
        assertEquals("id0", intent.getStringExtra("com.yourname.app.archive.IDENTIFIER"))
        assertTrue(SourcesFixture.resolves.isEmpty()); screen.pause().stop().destroy()
    }
    @Test fun archiveNeverUsesTransientUiKeyWhenValidatedAliasIsAbsent() {
        SourcesFixture.sources=listOf(source("archive",HomeProvider.ARCHIVE))
        val screen=screen(); val a=screen.get(); layout(a); click(a)
        assertNull(shadowOf(a).nextStartedActivity)
        assertTrue(SourcesFixture.resolves.isEmpty())
        screen.pause().stop().destroy()
    }
    @Test fun persistedMetadataCannotPopulateCardsOrLaunchAndFreshResultIsCapturedSeparately() {
        val directory=temporary.newFolder()
        val source=SourcesFixture.sources.single()
        val index=CatalogIndexStore(directory,{SourcesFixture.sources})
        val old=SourcesFixture.contents.map { it.copy(title="Cached title") }
        runBlocking { assertTrue(index.capture(source,old,1)) }
        SourcesFixture.index=index
        val pending=CompletableDeferred<List<HomeSourceItem>>(); SourcesFixture.loaders[source.key]=pending
        val screen=screen(); val a=screen.get()
        assertTrue(rail(a).adapter==null || rail(a).adapter!!.itemCount==0)
        assertNull(shadowOf(a).nextStartedActivity)
        pending.complete(SourcesFixture.contents); layout(a)
        assertEquals("Source title 0",rail(a).findViewHolderForAdapterPosition(0)!!.itemView.findViewById<TextView>(R.id.myListTitle).text)
        awaitIndex(a) { runBlocking { index.read().singleOrNull()?.rows?.firstOrNull()?.title=="Source title 0" } }
        assertNull(shadowOf(a).nextStartedActivity)
        screen.pause().stop().destroy()
    }
    @Test fun optionalMetadataFailureDoesNotFailFreshUiOrBlockSharedPlayer() {
        SourcesFixture.index=CatalogIndexStore(temporary.newFile(),{SourcesFixture.sources})
        val screen=screen(); val a=screen.get()
        assertEquals(countText(a, 15),status(a))
        click(a)
        assertEquals(ArchivePlayerActivity::class.java.name,shadowOf(a).nextStartedActivity.component?.className)
        screen.pause().stop().destroy()
    }
    @Test fun stoppingHomeCancelsMetadataWriteWithoutReplacingLastSnapshot() {
        val directory=temporary.newFolder(); val source=SourcesFixture.sources.single()
        val original=CatalogIndexStore(directory,{SourcesFixture.sources})
        runBlocking { assertTrue(original.capture(source,SourcesFixture.contents.map { it.copy(title="Previous metadata") },1)) }
        val entered=java.util.concurrent.CountDownLatch(1); val release=java.util.concurrent.CountDownLatch(1)
        SourcesFixture.index=CatalogIndexStore(directory,{SourcesFixture.sources}) { output,bytes ->
            output.write(bytes); entered.countDown(); check(release.await(5,java.util.concurrent.TimeUnit.SECONDS))
        }
        val screen=screen()
        try { assertTrue(entered.await(5,java.util.concurrent.TimeUnit.SECONDS)); screen.pause().stop() }
        finally { release.countDown() }
        assertEquals("Previous metadata",runBlocking { original.read().single().rows.first().title })
        screen.destroy()
    }
    private fun awaitIndex(a:SourcesFixture,condition:()->Boolean) {
        repeat(200) { layout(a); if(condition()) return; Thread.sleep(5) }
        fail("Timed out awaiting optional metadata capture")
    }
    @Test fun tilvidsResolvesFreshOnEachExplicitSelectionAndStopDiscardsOldResolution() {
        SourcesFixture.sources = listOf(source("tilvids", HomeProvider.TILVIDS))
        SourcesFixture.resolvePending = CompletableDeferred()
        val screen = screen(); val a = screen.get(); layout(a)
        assertTrue(SourcesFixture.resolves.isEmpty()); click(a)
        assertEquals(listOf(SourcesFixture.UUID), SourcesFixture.resolves)
        screen.pause().stop()
        val old = SourcesFixture.resolvePending!!; SourcesFixture.resolvePending = null
        screen.restart().start().resume().visible(); layout(a)
        old.complete("https://example.org/stale.mp4"); layout(a)
        assertNull(shadowOf(a).nextStartedActivity)
        assertEquals(countText(a, 6), status(a))
        click(a)
        assertEquals(listOf(SourcesFixture.UUID, SourcesFixture.UUID), SourcesFixture.resolves)
        assertEquals(ArchivePlayerActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        screen.pause().stop().destroy()
    }
    @Test fun boundedTwoLoadsAndPerSourceLoadingEmptyErrorRetry() {
        SourcesFixture.sources = (0..2).map { source("s$it") }
        val first = CompletableDeferred<List<HomeSourceItem>>(); val second = CompletableDeferred<List<HomeSourceItem>>()
        SourcesFixture.loaders["s0"] = first; SourcesFixture.loaders["s1"] = second
        val screen = screen(); val a = screen.get()
        assertEquals(listOf("s0", "s1"), SourcesFixture.starts)
        assertEquals(a.getString(R.string.home_sources_loading), status(a))
        first.complete(emptyList()); layout(a)
        assertEquals(listOf("s0", "s1", "s2"), SourcesFixture.starts)
        assertEquals(a.getString(R.string.home_sources_no_items), status(a))
        second.completeExceptionally(IllegalStateException("offline")); layout(a)
        val retry = shelf(a, 1).getChildAt(2) as Button
        assertEquals(View.VISIBLE, retry.visibility)
        SourcesFixture.loaders.remove("s1"); retry.performClick(); layout(a)
        assertEquals(15, rail(a, 1).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }
    @Test fun removedSourceCannotPublishStaleLoadAfterResumeAndNoFocusSteal() {
        val pending = CompletableDeferred<List<HomeSourceItem>>()
        SourcesFixture.loaders["one"] = pending
        val screen = screen(); val a = screen.get()
        val search = a.findViewById<View>(R.id.catalogNavSearch)
        assertTrue(search.requestFocus()); a.onUserInteraction()
        assertTrue(search.hasFocus())
        screen.pause().stop(); SourcesFixture.sources = emptyList()
        screen.restart().start().resume().visible(); layout(a)
        pending.complete(SourcesFixture.contents); layout(a)
        val container = a.findViewById<LinearLayout>(R.id.catalogSourceShelves)
        assertTrue(container.getChildAt(0) is TextView)
        assertEquals(a.getString(R.string.home_sources_empty), (container.getChildAt(0) as TextView).text)
        assertTrue(search.hasFocus())
        assertNull(shadowOf(a).nextStartedActivity)
        screen.pause().stop().destroy()
    }
    @Test fun rateLimitRetryWaitsForCooldownThenLoads() {
        SourcesFixture.failure = ArchiveFailure(ArchiveErrorKind.RATE_LIMIT, 2)
        val screen = screen(); val a = screen.get()
        assertEquals(a.getString(R.string.source_health_operation_failed,
            a.getString(R.string.source_health_rate_limit)), status(a))
        assertTrue(retry(a).minimumHeight >= 48)
        assertNull(retry(a).backgroundTintList)
        assertTrue(retry(a).background is android.graphics.drawable.StateListDrawable)
        assertTrue(retry(a).requestFocus())
        assertTrue(retry(a).hasFocus())
        assertEquals(1, SourcesFixture.starts.size)
        SourcesFixture.failure = null; retry(a).performClick(); layout(a)
        assertEquals(1, SourcesFixture.starts.size)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        retry(a).performClick(); layout(a)
        assertEquals(2, SourcesFixture.starts.size)
        assertEquals(15, rail(a).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }
    @Test fun sourceReadFailureShowsRetryWithoutInventedCatalogue() {
        SourcesFixture.readFailure = true
        val screen = screen(); val a = screen.get()
        assertTrue(SourcesFixture.starts.isEmpty())
        val container = a.findViewById<LinearLayout>(R.id.catalogSourceShelves)
        val retry = container.getChildAt(0) as Button
        assertEquals(a.getString(R.string.home_sources_read_error), retry.text)
        assertEquals(View.GONE, a.findViewById<View>(R.id.catalogMovieRail).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.catalogSeriesRail).visibility)
        SourcesFixture.readFailure = false; retry.performClick(); layout(a)
        assertEquals(15, rail(a).adapter!!.itemCount)
        assertEquals(listOf("one"), SourcesFixture.starts)
        screen.pause().stop().destroy()
    }
    @Test fun removedSelectedSourceReturnsFocusToVisibleSourcesAction() {
        val screen = screen(); val a = screen.get()
        val card = rail(a).findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.requestFocus()); click(a)
        assertNotNull(shadowOf(a).nextStartedActivity)
        screen.pause().stop(); SourcesFixture.sources = emptyList()
        screen.restart().start().resume().visible(); layout(a)
        assertTrue(a.findViewById<View>(R.id.catalogFeatureDetails).hasFocus())
        screen.pause().stop().destroy()
    }
    @Test fun missingSelectedItemAfterRecreationFallsBackAndLegacyDemoFocusIsSafe() {
        val screen = screen(); val a = screen.get()
        assertTrue(rail(a).findViewHolderForAdapterPosition(0)!!.itemView.requestFocus())
        val state = Bundle(); screen.pause().saveInstanceState(state).stop().destroy()
        SourcesFixture.contents = listOf(HomeSourceItem("replacement", "New item", null, "https://example.org/new.mp4", SourceContentIdentity.pending(ContentProvider.M3U)))
        val recreated = Robolectric.buildActivity(SourcesFixture::class.java).create(state).start().resume().visible()
        layout(recreated.get())
        assertTrue(recreated.get().findViewById<View>(R.id.catalogFeatureDetails).hasFocus())
        recreated.pause().stop().destroy()
        val legacy = Bundle().apply { putBundle("catalog.sections", Bundle().apply {
            putBundle("home", Bundle().apply { putString("catalog.focusTarget", "movie:old-demo") })
        }) }
        val old = Robolectric.buildActivity(SourcesFixture::class.java).create(legacy).start().resume().visible()
        layout(old.get())
        assertTrue(old.get().findViewById<View>(R.id.catalogFeatureDetails).hasFocus())
        old.pause().stop().destroy()
    }
    @Test fun railHiddenWhileLoadingOrFailingAndVisibleForLoadedItems() {
        val pending = CompletableDeferred<List<HomeSourceItem>>()
        SourcesFixture.sources = listOf(source("tilvids", HomeProvider.TILVIDS), source("failing"))
        SourcesFixture.loaders["tilvids"] = pending
        SourcesFixture.loaders["failing"] = CompletableDeferred<List<HomeSourceItem>>().apply {
            completeExceptionally(IllegalStateException("offline"))
        }
        val screen = screen(); val a = screen.get()
        // Loading and failed-with-zero-items shelves must not reserve the fixed 220 dp rail.
        assertEquals(View.GONE, rail(a, 0).visibility)
        assertEquals(View.GONE, rail(a, 1).visibility)
        pending.complete(SourcesFixture.contents); layout(a)
        assertEquals(View.VISIBLE, rail(a, 0).visibility)
        assertEquals(6, rail(a, 0).adapter!!.itemCount)
        // A failure after a successful load keeps the already loaded cards and their rail visible.
        val resolving = CompletableDeferred<String>(); SourcesFixture.resolvePending = resolving
        click(a)
        resolving.completeExceptionally(IllegalStateException("offline")); layout(a)
        assertEquals(View.VISIBLE, rail(a, 0).visibility)
        assertEquals(6, rail(a, 0).adapter!!.itemCount)
        screen.pause().stop().destroy()
    }
    @Test fun downFromARailRevealsAndFocusesTheClippedNextShelfRow() {
        SourcesFixture.sources = (0..2).map { source("s$it") }
        val screen = screen(); val a = screen.get()
        val scroll = a.findViewById<ScrollView>(R.id.catalogHomeScroll)
        val contentRoot = scroll.getChildAt(0) as ViewGroup
        // Park the third shelf's rail just below the viewport while the second shelf's first card stays visible.
        val clipped = rail(a, 2)
        val rect = Rect(0, 0, clipped.width, clipped.height)
        contentRoot.offsetDescendantRectToMyCoords(clipped, rect)
        scroll.scrollTo(0, (rect.top - scroll.height - 1).coerceAtLeast(0))
        layout(a)
        val card = rail(a, 1).findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.requestFocus()); layout(a)
        assertTrue(card.getGlobalVisibleRect(Rect()))
        assertFalse(rail(a, 2).getGlobalVisibleRect(Rect()))
        val before = scroll.scrollY
        assertTrue(a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)))
        val target = rail(a, 2).findViewHolderForAdapterPosition(0)!!.itemView
        assertEquals(target, rail(a, 2).findFocus())
        assertTrue("DOWN must scroll the clipped row into view", scroll.scrollY > before)
        assertTrue(target.getGlobalVisibleRect(Rect()))
        // The bottom row must not wrap focus back to the feature CTA.
        assertTrue(a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)))
        assertFalse(a.findViewById<View>(R.id.catalogFeatureDetails).hasFocus())
        screen.pause().stop().destroy()
    }
    @Test fun hiddenHomeCancelsPendingResolutionAndCanPlayAfterReturning() {
        SourcesFixture.sources = listOf(source("tilvids", HomeProvider.TILVIDS))
        val pending = CompletableDeferred<String>(); SourcesFixture.resolvePending = pending
        val screen = screen(); val a = screen.get(); layout(a); click(a)
        a.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(a)
        pending.complete("https://example.org/stale.mp4"); layout(a)
        assertNull(shadowOf(a).nextStartedActivity)
        SourcesFixture.resolvePending = null
        a.findViewById<View>(R.id.catalogNavHome).performClick(); layout(a)
        assertEquals(countText(a, 6), status(a))
        click(a)
        assertEquals(ArchivePlayerActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        screen.pause().stop().destroy()
    }
    @Test fun emptyReadyShelfKeepsItsEmptyMessageWhenHomeIsLeftAndReturned() {
        SourcesFixture.contents = emptyList()
        val screen = screen(); val a = screen.get()
        assertEquals(a.getString(R.string.home_sources_no_items), status(a))
        a.findViewById<View>(R.id.catalogNavDiscover).performClick(); layout(a)
        a.findViewById<View>(R.id.catalogNavHome).performClick(); layout(a)
        assertEquals(a.getString(R.string.home_sources_no_items), status(a))
        screen.pause().stop().destroy()
    }
    @Test fun sixtyItemShelfRendersSixtyCards() {
        SourcesFixture.contents = (0 until 60).map { HomeSourceItem("id$it", "Source title $it", null,
            "https://example.org/$it.mp4", SourceContentIdentity.pending(ContentProvider.M3U)) }
        val screen = screen(); val a = screen.get()
        assertEquals(60, rail(a).adapter!!.itemCount)
        assertEquals(countText(a, 60), status(a))
        screen.pause().stop().destroy()
    }
}

class SourcesFixture : LocalCatalogHomeFixture() {
    override fun createCatalogIndexStore()=index
    override fun readHomeSources(): List<HomeSource> {
        if (readFailure) error("unreadable source store")
        return sources
    }
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> {
        starts += source.key
        failure?.let { throw it }
        val loaded = loaders[source.key]?.let { withContext(NonCancellable) { it.await() } } ?: contents
        return if (source.provider == HomeProvider.TILVIDS) loaded.map { it.copy(identity = SourceContentIdentity.tilvids(UUID)!!) } else loaded
    }
    override suspend fun resolveHomeTilvids(uuid: String): String {
        resolves += uuid
        return resolvePending?.let { withContext(NonCancellable) { it.await() } } ?: "https://example.org/fresh.mp4"
    }
    override suspend fun loadHomeSourceThumbnail(url: String, tilvids: Boolean): Bitmap? = null
    companion object {
        const val UUID = "12345678-1234-1234-1234-123456789abc"
        var index:CatalogIndexStore?=null
        var sources = emptyList<HomeSource>()
        var contents = emptyList<HomeSourceItem>()
        val starts = mutableListOf<String>()
        val resolves = mutableListOf<String>()
        val loaders = mutableMapOf<String, CompletableDeferred<List<HomeSourceItem>>>()
        var failure: Exception? = null
        var readFailure = false
        var resolvePending: CompletableDeferred<String>? = null
    }
}
