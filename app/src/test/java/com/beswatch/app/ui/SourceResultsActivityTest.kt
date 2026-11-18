package com.beswatch.app.ui

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import com.beswatch.app.R
import com.beswatch.app.scraper.ScrapedContent
import com.beswatch.app.scraper.StreamResolver
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.archive.TilvidsVideo
import com.beswatch.app.data.archive.TilvidsPage
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.WyzieMediaIdentity
import org.robolectric.util.ReflectionHelpers
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class SourceResultsActivityTest {
    @Before fun reset() {
        RuntimeEnvironment.getApplication().getSharedPreferences("submitted_url_history", Context.MODE_PRIVATE).edit().clear().commit()
        ResultsFixture.imageCalls.clear(); ResultsFixture.imageCancelled = 0; ResultsFixture.pendingImage = null
        ResultsFixture.fetches = 0; ResultsFixture.resolves = 0; ResultsFixture.cancels = 0
        ResultsFixture.result = ScrapedContent("Found film", "unused", "../embed/player")
        ResultsFixture.failure = false; ResultsFixture.pending = null; ResultsFixture.callback = null
        ResultsFixture.playlistLoads = 0
        ResultsFixture.playlistFailure = false
        ResultsFixture.pendingPlaylist = null
        ResultsFixture.playlist = listOf(M3uCatalogItem("First", "https://cdn.invalid/first.mp4?sig=one", "https://untrusted.invalid/art"),
            M3uCatalogItem("Second", "https://cdn.invalid/second.m3u8?sig=two"))
        ResultsFixture.tilvidsCalls.clear(); ResultsFixture.detailCalls.clear()
        ResultsFixture.listError = null; ResultsFixture.detailError = null
        ResultsFixture.pendingTilvids = null; ResultsFixture.pendingDetail = null
        ResultsFixture.emptyTilvids = false
    }
    @Test fun sourceHistoryRemembersFirstEligiblePosterWithoutPlaybackOrExtraCatalogueFetch() {
        val store = com.beswatch.app.data.archive.SubmittedUrlHistoryStore(RuntimeEnvironment.getApplication())
        val source = "https://list.invalid/catalog.m3u?source=one"
        store.add(source).getOrThrow()
        ResultsFixture.playlist = listOf(
            M3uCatalogItem("Signed art", "https://cdn.invalid/one.mp4", "https://images.invalid/art.jpg?token=private"),
            M3uCatalogItem("Wrong logo", "https://cdn.invalid/two.mp4", "https://cdn.invalid/two.mp4"),
            M3uCatalogItem("Cover", "https://cdn.invalid/three.mp4", "https://images.invalid/cover.jpg"))
        val controller = screen(source)
        assertEquals(mapOf(source to "https://images.invalid/cover.jpg"), store.covers())
        assertEquals(1, ResultsFixture.playlistLoads)
        assertNull(shadowOf(controller.get()).nextStartedActivity)
        controller.pause().stop().destroy()
        val tilvids = "https://tilvids.com/"
        store.add(tilvids).getOrThrow()
        val videos = screen(tilvids)
        assertEquals("https://tilvids.com/art/1.jpg", store.covers()[tilvids])
        assertTrue(ResultsFixture.detailCalls.isEmpty())
        videos.pause().stop().destroy()
    }
    @Test fun lateCatalogueArtworkCannotRecreateDeletedHistorySource() {
        val store = com.beswatch.app.data.archive.SubmittedUrlHistoryStore(RuntimeEnvironment.getApplication())
        val source = "https://list.invalid/catalog.m3u"
        store.add(source).getOrThrow()
        val pending = CompletableDeferred<List<M3uCatalogItem>>()
        ResultsFixture.pendingPlaylist = pending
        val controller = screen(source)
        store.remove(source).getOrThrow()
        pending.complete(listOf(M3uCatalogItem("Film", "https://cdn.invalid/film.mp4", "https://images.invalid/film.jpg")))
        idle(); layout(controller.get())
        assertTrue(store.read().isEmpty()); assertTrue(store.covers().isEmpty())
        assertEquals(1, controller.get().findViewById<RecyclerView>(R.id.sourcePlaylist).adapter!!.itemCount)
        controller.pause().stop().destroy()
    }
    @Test fun artworkLoadsOnlyPostersCancelsOnStopAndRestartsWithoutRefetching() {
        for (page in listOf("https://list.invalid/catalog.m3u", "https://tilvids.com/")) {
            ResultsFixture.imageCalls.clear()
            ResultsFixture.pendingImage = CompletableDeferred()
            val controller = screen(page)
            val calls = ResultsFixture.imageCalls.toList()
            assertTrue(calls.isNotEmpty())
            assertTrue(calls.all { (url, provider) -> if (provider) url.startsWith("https://tilvids.com/art/") else url == "https://untrusted.invalid/art" })
            val loads = ResultsFixture.playlistLoads to ResultsFixture.tilvidsCalls.size
            val cancelled = ResultsFixture.imageCancelled
            controller.pause().stop()
            assertEquals(cancelled + calls.size, ResultsFixture.imageCancelled)
            controller.restart().start().resume().visible(); layout(controller.get())
            assertEquals(loads, ResultsFixture.playlistLoads to ResultsFixture.tilvidsCalls.size)
            assertTrue(ResultsFixture.imageCalls.size > calls.size)
            assertNull(shadowOf(controller.get()).nextStartedActivity)
            controller.pause().stop().destroy()
        }
    }
    @Test fun fetchOnlyShowsCandidateAndRedactedSourceUntilExplicitTap() {
        val controller = screen(); val activity = controller.get()
        assertEquals(1, ResultsFixture.fetches); assertEquals(0, ResultsFixture.resolves)
        assertEquals("film.invalid/path/page", activity.findViewById<TextView>(R.id.sourceAddress).text.toString())
        assertEquals(View.VISIBLE, card(activity).visibility)
        assertEquals("Found film", activity.findViewById<TextView>(R.id.sourceResultTitle).text.toString())
        assertTrue(card(activity).height >= 48 && card(activity).width >= 48)
        assertNull(shadowOf(activity).nextStartedActivity)
        card(activity).performClick(); card(activity).performClick()
        assertEquals(1, ResultsFixture.resolves)
        assertEquals("https://film.invalid/embed/player", ResultsFixture.resolvedEmbed)
        ResultsFixture.callback!!.onStreamResolved("https://cdn.invalid/video.m3u8?token=private")
        ResultsFixture.callback!!.onStreamResolved("https://cdn.invalid/duplicate.m3u8")
        idle()
        assertEquals(VideoPlayerActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().resume()
        card(activity).performClick()
        assertFalse(card(activity).isEnabled)
        assertEquals(1, ResultsFixture.resolves)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().restart().start().resume().visible(); layout(activity)
        assertTrue(card(activity).isEnabled)
        assertEquals(1, ResultsFixture.resolves); assertEquals(1, ResultsFixture.fetches)
        controller.pause().stop().destroy()
    }
    @Test fun unsupportedIsEmptyButNetworkFailureOffersFetchRetry() {
        ResultsFixture.result = ScrapedContent("Page", "", "javascript:alert(1)")
        val empty = screen()
        assertEquals(empty.get().getString(R.string.source_results_empty), status(empty.get()))
        assertEquals(View.GONE, card(empty.get()).visibility)
        assertEquals(View.GONE, empty.get().findViewById<View>(R.id.sourceRetry).visibility)
        empty.pause().stop().destroy()
        ResultsFixture.failure = true
        val failed = screen(); val activity = failed.get()
        assertEquals(activity.getString(R.string.source_results_error), status(activity))
        ResultsFixture.failure = false; ResultsFixture.result = ScrapedContent("Film", "", "/player")
        activity.findViewById<View>(R.id.sourceRetry).performClick(); idle(); layout(activity)
        assertEquals(View.VISIBLE, card(activity).visibility)
        assertEquals(0, ResultsFixture.resolves)
        failed.pause().stop().destroy()
    }
    @Test fun resolverFailureKeepsCandidateAndRetryResolvesWithoutFetching() {
        val controller = screen(); val activity = controller.get()
        card(activity).performClick()
        val old = ResultsFixture.callback!!
        old.onError("timeout"); idle()
        assertEquals(View.VISIBLE, card(activity).visibility)
        assertEquals(activity.getString(R.string.url_failed), status(activity))
        activity.findViewById<View>(R.id.sourceRetry).performClick()
        assertEquals(2, ResultsFixture.resolves); assertEquals(1, ResultsFixture.fetches)
        old.onStreamResolved("https://cdn.invalid/stale.m3u8"); idle()
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun backAndStopRejectResolverCallbacksAndReturnNeverAutoplays() {
        for (back in listOf(false, true)) {
            val controller = screen(); val activity = controller.get()
            card(activity).performClick()
            val callback = ResultsFixture.callback!!
            if (back) activity.onBackPressedDispatcher.onBackPressed() else controller.pause().stop()
            callback.onStreamResolved("https://cdn.invalid/late.m3u8"); idle()
            assertNull(shadowOf(activity).nextStartedActivity)
            assertTrue(ResultsFixture.cancels > 0)
            if (back) { assertTrue(activity.isFinishing); controller.pause().stop() }
            else { controller.restart().start().resume().visible(); layout(activity); assertEquals(activity.getString(R.string.source_results_ready), status(activity)) }
            controller.destroy()
        }
    }
    @Test fun recreationRescansWithoutRestoringCandidateOrStreamAndOldFetchIsIgnored() {
        ResultsFixture.pending = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        val old = ResultsFixture.pending!!
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        assertFalse(state.keySet().any { it.contains("stream", true) || it.contains("embed", true) })
        ResultsFixture.pending = null
        val recreated = Robolectric.buildActivity(ResultsFixture::class.java, intent()).create(state).start().resume().visible()
        layout(recreated.get())
        old.complete(ScrapedContent("Old", "", "/old")); idle()
        assertEquals("Found film", recreated.get().findViewById<TextView>(R.id.sourceResultTitle).text.toString())
        assertEquals(0, ResultsFixture.resolves)
        assertNull(shadowOf(recreated.get()).nextStartedActivity)
        recreated.pause().stop().destroy()
    }
    @Test fun invalidPageDoesNotFetchAndActivityIsNotExported() {
        val controller = screen("https://user:secret@film.invalid/page")
        assertEquals(0, ResultsFixture.fetches)
        assertEquals(controller.get().getString(R.string.url_invalid), status(controller.get()))
        assertEquals("", controller.get().findViewById<TextView>(R.id.sourceAddress).text.toString())
        val context = RuntimeEnvironment.getApplication()
        assertFalse(context.packageManager.getActivityInfo(ComponentName(context, SourceResultsActivity::class.java), 0).exported)
        controller.get().findViewById<View>(R.id.sourceBack).performClick(); assertTrue(controller.get().isFinishing)
        controller.pause().stop().destroy()
    }
    @Test fun safeRelativeEmbedsRejectCredentialsAndNonHttp() {
        assertEquals("https://film.invalid/embed", SourceResultsActivity.safeEmbed("https://film.invalid/path/page?q=1", "../embed"))
        assertNull(SourceResultsActivity.safeEmbed("https://film.invalid/", "https://user:secret@embed.invalid/"))
        assertNull(SourceResultsActivity.safeEmbed("https://film.invalid/", "file:///video"))
        assertNull(SourceResultsActivity.safeEmbed("https://film.invalid/", ""))
        assertEquals("film.invalid/path", SourceResultsActivity.displayAddress("https://film.invalid/path?secret=value#private"))
    }
    @Test fun tilvidsUsesApiUuidCardsAndFreshDetailOnlyOnTapWithoutResolver() {
        val controller = screen("https://tilvids.com/"); val activity = controller.get()
        assertEquals(listOf(0), ResultsFixture.tilvidsCalls)
        assertEquals(0, ResultsFixture.fetches + ResultsFixture.playlistLoads + ResultsFixture.resolves)
        assertTrue(ResultsFixture.detailCalls.isEmpty())
        assertNull(shadowOf(activity).nextStartedActivity)
        val recycler = activity.findViewById<RecyclerView>(R.id.sourcePlaylist)
        val card = recycler.findViewHolderForAdapterPosition(0)!!.itemView
        assertEquals(ResultsFixture.uuid(1), card.tag)
        assertTrue(card.requestFocusFromTouch())
        card.performClick(); card.performClick(); idle()
        assertEquals(listOf(ResultsFixture.uuid(1)), ResultsFixture.detailCalls)
        val target = shadowOf(activity).nextStartedActivity
        assertEquals(ArchivePlayerActivity::class.java.name, target.component?.className)
        controller.pause().resume(); card.performClick(); idle()
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().restart().start().resume().visible(); layout(activity)
        assertEquals(ResultsFixture.uuid(1), activity.window.decorView.findFocus()?.tag)
        assertEquals(listOf(0), ResultsFixture.tilvidsCalls)
        controller.pause().stop().destroy()
    }
    @Test fun tilvidsUserPagingDoesNotChainOnLayoutAndStopsAtHundred() {
        val controller = screen("https://tilvids.com/"); val activity = controller.get()
        val recycler = activity.findViewById<RecyclerView>(R.id.sourcePlaylist)
        val listener = ReflectionHelpers.getField<List<RecyclerView.OnScrollListener>>(recycler, "mScrollListeners").last()
        listener.onScrolled(recycler, 0, 20); layout(activity)
        assertEquals(listOf(0), ResultsFixture.tilvidsCalls)
        (recycler.layoutManager as androidx.recyclerview.widget.GridLayoutManager).scrollToPosition(19); layout(activity)
        listener.onScrollStateChanged(recycler, RecyclerView.SCROLL_STATE_DRAGGING)
        listener.onScrolled(recycler, 0, 20); idle(); layout(activity)
        listener.onScrolled(recycler, 0, 20); layout(activity)
        assertEquals(listOf(0, 1), ResultsFixture.tilvidsCalls)
        repeat(3) { activity.findViewById<View>(R.id.sourceMore).performClick(); layout(activity) }
        assertEquals(listOf(0, 1, 2, 3, 4), ResultsFixture.tilvidsCalls)
        assertEquals(100, recycler.adapter!!.itemCount)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.sourceMore).visibility)
        assertEquals(activity.getString(R.string.source_tilvids_limit), status(activity))
        controller.pause().stop().destroy()
    }
    @Test fun tilvidsRateLimitAndDetailUnavailableStayVisibleForExplicitRetry() {
        ResultsFixture.listError = ArchiveFailure(ArchiveErrorKind.RATE_LIMIT, 60)
        val controller = screen("https://tilvids.com/"); val activity = controller.get()
        assertEquals(activity.getString(R.string.source_rate_limit), status(activity))
        activity.findViewById<View>(R.id.sourceRetry).performClick(); idle()
        assertEquals(1, ResultsFixture.tilvidsCalls.size)
        ResultsFixture.listError = null
        ReflectionHelpers.setField(activity, "retryAt", 0L)
        activity.findViewById<View>(R.id.sourceRetry).performClick(); layout(activity)
        val card = activity.findViewById<RecyclerView>(R.id.sourcePlaylist).findViewHolderForAdapterPosition(0)!!.itemView
        ResultsFixture.detailError = ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        card.performClick(); idle()
        assertEquals(activity.getString(R.string.source_unavailable), status(activity))
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.sourcePlaylist).visibility)
        assertNull(shadowOf(activity).nextStartedActivity)
        ResultsFixture.detailError = null
        activity.findViewById<View>(R.id.sourceRetry).performClick(); idle()
        assertEquals(2, ResultsFixture.detailCalls.size)
        assertNotNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun tilvidsRecreationRestoresUuidAndPagesWithoutStreamsAndStaleDetailCannotLaunch() {
        val controller = screen("https://tilvids.com/"); val activity = controller.get()
        activity.findViewById<View>(R.id.sourceMore).performClick(); layout(activity)
        val recycler = activity.findViewById<RecyclerView>(R.id.sourcePlaylist)
        (recycler.layoutManager as androidx.recyclerview.widget.GridLayoutManager).scrollToPosition(25); layout(activity)
        val card = recycler.findViewHolderForAdapterPosition(25)!!.itemView
        assertTrue(card.requestFocusFromTouch())
        ResultsFixture.pendingDetail = CompletableDeferred()
        card.performClick(); idle()
        val old = ResultsFixture.pendingDetail!!
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        assertEquals(ResultsFixture.uuid(26), state.getString("selectedVideoId"))
        assertFalse(state.keySet().any { it.contains("stream", true) || it.contains("videoUrl", true) })
        ResultsFixture.pendingDetail = null
        val recreated = Robolectric.buildActivity(ResultsFixture::class.java, intent("https://tilvids.com/")).create(state).start().resume().visible()
        layout(recreated.get())
        old.complete("https://cdn.invalid/stale.m3u8"); idle(); layout(recreated.get())
        assertNull(shadowOf(recreated.get()).nextStartedActivity)
        assertEquals(ResultsFixture.uuid(26), recreated.get().window.decorView.findFocus()?.tag)
        assertEquals(40, recreated.get().findViewById<RecyclerView>(R.id.sourcePlaylist).adapter!!.itemCount)
        recreated.pause().stop().destroy()
    }
    @Test fun tilvidsEmptyAndStoppedListResponseAreSafe() {
        ResultsFixture.emptyTilvids = true
        val empty = screen("https://tilvids.com/")
        assertEquals(empty.get().getString(R.string.source_tilvids_empty), status(empty.get()))
        empty.pause().stop().destroy()
        ResultsFixture.pendingTilvids = CompletableDeferred()
        val old = ResultsFixture.pendingTilvids!!
        val controller = screen("https://tilvids.com/")
        controller.get().findViewById<View>(R.id.sourceBack).performClick()
        controller.pause().stop()
        old.complete(TilvidsPage(listOf(TilvidsVideo(ResultsFixture.uuid(1), "Late")), false)); idle()
        assertNull(shadowOf(controller.get()).nextStartedActivity)
        assertEquals(View.GONE, controller.get().findViewById<View>(R.id.sourcePlaylist).visibility)
        controller.destroy()
    }
    @Test fun playlistUsesRecycledPlaceholderCardsAndDirectPlayerWithoutHtmlOrResolver() {
        val controller = screen("https://list.invalid/catalog.m3u?private=value")
        val activity = controller.get()
        assertEquals(1, ResultsFixture.playlistLoads)
        assertEquals(0, ResultsFixture.fetches); assertEquals(0, ResultsFixture.resolves)
        assertNull(shadowOf(activity).nextStartedActivity)
        val recycler = activity.findViewById<RecyclerView>(R.id.sourcePlaylist)
        assertEquals(2, recycler.adapter!!.itemCount)
        val card = recycler.findViewHolderForAdapterPosition(1)!!.itemView
        assertEquals("Second", card.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertNotNull(card.findViewById<android.widget.ImageView>(R.id.myListImage).drawable)
        assertTrue(card.requestFocusFromTouch())
        card.performClick(); card.performClick()
        val target = shadowOf(activity).nextStartedActivity
        assertEquals(ArchivePlayerActivity::class.java.name, target.component?.className)
        assertEquals("https://cdn.invalid/second.m3u8?sig=two", ArchivePlayerActivity.validatedStream(target))
        controller.pause().resume(); card.performClick()
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(0, ResultsFixture.resolves)
        controller.pause().stop().restart().start().resume().visible(); layout(activity)
        assertEquals(1, activity.window.decorView.findFocus()?.tag)
        assertEquals(1, ResultsFixture.playlistLoads)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun registeredPlaylistLaunchCarriesCurrentResumeRefAndKeepsExplicitSubtitlesWhenRegistrationChanges() {
        val registry = SourceRegistryStore(RuntimeEnvironment.getApplication())
        val source = HomeSources.fromUrl("https://list.invalid/catalog.m3u?source=one")!!
        val episode = WyzieMediaIdentity.from("tt0944947", "1", "2")!!
        ResultsFixture.playlist = listOf(M3uCatalogItem("Episode", "https://cdn.invalid/episode.mp4?sig=one",
            resumeId = "show-e2", subtitleIdentity = episode))
        registry.confirm(source, 1).getOrThrow()
        try {
            for (changed in listOf(false, true)) {
                val controller = screen(source.url)
                val activity = controller.get()
                if (changed) {
                    registry.setEnabled(source.key, false).getOrThrow()
                    registry.setEnabled(source.key, true).getOrThrow()
                }
                activity.findViewById<RecyclerView>(R.id.sourcePlaylist).findViewHolderForAdapterPosition(0)!!.itemView.performClick()
                val intent = shadowOf(activity).nextStartedActivity
                assertEquals("https://cdn.invalid/episode.mp4?sig=one", ArchivePlayerActivity.validatedStream(intent))
                assertEquals(episode, ArchivePlayerActivity.validatedSourceSubtitle(intent))
                assertEquals(if (changed) null else "show-e2", ArchivePlayerActivity.validatedSourceResume(intent)?.itemId)
                controller.pause().stop().destroy()
            }
        } finally { registry.remove(source.key).getOrThrow() }
    }
    @Test fun typedHlsIsOneResultWithoutFetchingSegmentsOrHtml() {
        val controller = screen("https://cdn.invalid/live.m3u8?token=private")
        val activity = controller.get()
        assertEquals(0, ResultsFixture.playlistLoads + ResultsFixture.fetches + ResultsFixture.resolves)
        val recycler = activity.findViewById<RecyclerView>(R.id.sourcePlaylist)
        assertEquals(1, recycler.adapter!!.itemCount)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun playlistErrorRetryEmptyAndCapAreDistinct() {
        ResultsFixture.playlistFailure = true
        val controller = screen("https://list.invalid/catalog.m3u")
        val activity = controller.get()
        assertEquals(activity.getString(R.string.source_results_error), status(activity))
        ResultsFixture.playlistFailure = false; ResultsFixture.playlist = emptyList()
        activity.findViewById<View>(R.id.sourceRetry).performClick(); layout(activity)
        assertEquals(activity.getString(R.string.source_playlist_empty), status(activity))
        controller.pause().stop().destroy()
        ResultsFixture.playlist = (1..2000).map { M3uCatalogItem("Video $it", "https://cdn.invalid/v$it.mp4") }
        val capped = screen("https://list.invalid/catalog.m3u")
        assertEquals(capped.get().getString(R.string.source_playlist_limit), status(capped.get()))
        assertEquals(2000, capped.get().findViewById<RecyclerView>(R.id.sourcePlaylist).adapter!!.itemCount)
        capped.pause().stop().destroy()
    }
    @Test fun playlistRecreationRestoresSelectedIndexWithoutPersistedStreamListAndRejectsOldLoad() {
        val controller = screen("https://list.invalid/catalog.m3u")
        val activity = controller.get()
        val recycler = activity.findViewById<RecyclerView>(R.id.sourcePlaylist)
        assertTrue(recycler.findViewHolderForAdapterPosition(1)!!.itemView.requestFocusFromTouch())
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        assertEquals(1, state.getInt("selectedIndex"))
        assertFalse(state.keySet().any { it.contains("stream", true) || it.contains("videoUrl", true) })
        ResultsFixture.pendingPlaylist = CompletableDeferred()
        val old = ResultsFixture.pendingPlaylist!!
        val recreated = Robolectric.buildActivity(ResultsFixture::class.java, intent("https://list.invalid/catalog.m3u")).create(state).start().resume().visible()
        layout(recreated.get())
        recreated.pause().stop()
        ResultsFixture.pendingPlaylist = null
        recreated.restart().start().resume().visible(); layout(recreated.get())
        old.complete(listOf(M3uCatalogItem("Stale", "https://cdn.invalid/old.mp4"))); idle(); layout(recreated.get())
        assertEquals(1, recreated.get().window.decorView.findFocus()?.tag)
        assertEquals(2, recreated.get().findViewById<RecyclerView>(R.id.sourcePlaylist).adapter!!.itemCount)
        assertNull(shadowOf(recreated.get()).nextStartedActivity)
        recreated.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi")
    fun televisionPlaylistCardsStayVisibleAndFocusable() {
        val controller = screen("https://list.invalid/catalog.m3u")
        val recycler = controller.get().findViewById<RecyclerView>(R.id.sourcePlaylist)
        val card = recycler.findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.getGlobalVisibleRect(android.graphics.Rect()))
        assertTrue(card.width >= 48 && card.height >= 48)
        assertTrue(card.requestFocusFromTouch())
        controller.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w844dp-h411dp-television-mdpi")
    fun televisionResultsHaveVisibleCardAndBackTargets() {
        val controller = screen(); val activity = controller.get()
        assertTrue(card(activity).getGlobalVisibleRect(android.graphics.Rect()))
        assertTrue(activity.findViewById<View>(R.id.sourceBack).height >= 48)
        assertTrue(card(activity).requestFocusFromTouch())
        controller.pause().stop().destroy()
    }
    private fun intent(page: String = "https://film.invalid/path/page?secret=value#private") = SourceResultsActivity.intent(RuntimeEnvironment.getApplication(), page).setClass(RuntimeEnvironment.getApplication(), ResultsFixture::class.java)
    private fun screen(page: String = "https://film.invalid/path/page?secret=value#private") = Robolectric.buildActivity(ResultsFixture::class.java, intent(page)).setup().visible().also { layout(it.get()) }
    private fun card(activity: ResultsFixture) = activity.findViewById<View>(R.id.sourceResultCard)
    private fun status(activity: ResultsFixture) = activity.findViewById<TextView>(R.id.sourceStatus).text.toString()
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun layout(activity: ResultsFixture) {
        val decor = activity.window.decorView; val config = activity.resources.configuration
        repeat(2) { idle(); decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY)); decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp) }
    }
}

class ResultsFixture : SourceResultsActivity() {
    override suspend fun loadThumbnail(url: String, tilvids: Boolean): android.graphics.Bitmap? {
        imageCalls.add(url to tilvids)
        try { return pendingImage?.await() } finally { if (!kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]!!.isActive) imageCancelled++ }
    }
    override suspend fun loadTilvids(page: Int): TilvidsPage {
        tilvidsCalls.add(page)
        listError?.let { throw it }
        return pendingTilvids?.let { withContext(NonCancellable) { it.await() } } ?: if (emptyTilvids) TilvidsPage(emptyList(), false)
            else TilvidsPage((1..20).map { TilvidsVideo(uuid(page * 20 + it), "Tilvids $it", "https://tilvids.com/art/$it.jpg") }, page < 4)
    }
    override suspend fun resolveTilvids(uuid: String): String {
        detailCalls.add(uuid)
        detailError?.let { throw it }
        return pendingDetail?.let { withContext(NonCancellable) { it.await() } } ?: "https://cdn.invalid/video.m3u8?sig=private"
    }
    override suspend fun loadPlaylist(url: String): List<M3uCatalogItem> {
        playlistLoads++
        if (playlistFailure) throw java.io.IOException("playlist unavailable")
        return pendingPlaylist?.let { withContext(NonCancellable) { it.await() } } ?: playlist
    }
    override suspend fun fetchPage(url: String): ScrapedContent {
        fetches++
        if (failure) throw java.io.IOException("network")
        return pending?.let { withContext(NonCancellable) { it.await() } } ?: result
    }
    override fun resolve(url: String, callback: StreamResolver.StreamCallback) { resolves++; resolvedEmbed = url; Companion.callback = callback }
    override fun cancelResolver() { cancels++ }
    companion object {
        val imageCalls = mutableListOf<Pair<String, Boolean>>()
        var imageCancelled = 0
        var pendingImage: CompletableDeferred<android.graphics.Bitmap?>? = null
        var fetches = 0; var resolves = 0; var cancels = 0
        var result = ScrapedContent("Found film", "", "/player")
        var resolvedEmbed = ""
        var failure = false
        var pending: CompletableDeferred<ScrapedContent>? = null
        var callback: StreamResolver.StreamCallback? = null
        var playlistLoads = 0
        var playlistFailure = false
        var playlist = emptyList<M3uCatalogItem>()
        var pendingPlaylist: CompletableDeferred<List<M3uCatalogItem>>? = null
        val tilvidsCalls = mutableListOf<Int>()
        val detailCalls = mutableListOf<String>()
        var listError: ArchiveFailure? = null
        var detailError: ArchiveFailure? = null
        var emptyTilvids = false
        var pendingTilvids: CompletableDeferred<TilvidsPage>? = null
        var pendingDetail: CompletableDeferred<String>? = null
        fun uuid(index: Int) = "00000000-0000-0000-0000-"+index.toString().padStart(12, '0')
    }
}
