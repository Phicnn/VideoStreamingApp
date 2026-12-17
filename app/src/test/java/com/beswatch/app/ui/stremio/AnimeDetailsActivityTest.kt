package com.beswatch.app.ui.stremio

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.playback.AnimePlaybackPayload
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSession
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.stremio.AnimeCandidateDecision
import com.beswatch.app.data.stremio.AnimeCandidateFailure
import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import com.beswatch.app.data.stremio.AnimeOwnerAuthorization
import com.beswatch.app.data.stremio.AnimePlaybackOwner
import com.beswatch.app.data.stremio.StremioAddon
import com.beswatch.app.data.stremio.StremioClient
import com.beswatch.app.data.stremio.StremioDiscovery
import com.beswatch.app.data.stremio.StremioMetaVideo
import com.beswatch.app.data.stremio.StremioMeta
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.StremioCatalogItem
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class AnimeDetailsActivityTest {
    private val controllers = mutableListOf<ActivityController<out AnimeDetailsActivity>>()

    @After fun tearDown() {
        controllers.forEach { it.destroy() }
        PlaybackSessionStore.clear()
        PlaybackResolverRegistry.clear()
        PlaybackHostRegistry.clear()
        nextFixture = null
        memberGates.clear()
        memberArtwork.clear()
        fixtureMetadata = META
    }

    @Test fun technicalProvenanceReachesExactBindingWithoutImplicitDiscovery() {
        val activity = screen()
        val binding = source(activity)
        assertEquals(2, episodes(activity).adapter?.itemCount)
        assertEquals("catalog", binding.catalog.id)
        assertEquals("anime", binding.catalog.type)
        assertEquals(mapOf("search" to "applied query", "genre" to "Action"), binding.values)
        assertEquals(0, activity.discoveries)
        assertNull(nextPlayer(activity))
    }

    @Test fun compactHeroReusesSeriesGeometryAndHonestRatingWithNonFocusableGenreChips() {
        fixtureMeta {
            it.put("imdbRating", "8.6")
            it.put("genres", org.json.JSONArray(listOf("Action", "Fantasy")))
        }
        val activity = screen()
        val poster = activity.findViewById<View>(R.id.animePoster)
        val info = activity.findViewById<View>(R.id.animeInfo)
        assertEquals(poster.parent, info.parent)
        assertEquals(android.widget.LinearLayout.HORIZONTAL, (poster.parent as android.widget.LinearLayout).orientation)
        assertEquals(activity.resources.getDimensionPixelSize(R.dimen.beswatch_series_poster_width), poster.width)
        assertEquals(activity.resources.getDimensionPixelSize(R.dimen.beswatch_series_poster_height), poster.height)
        val metadata = activity.findViewById<android.widget.TextView>(R.id.animeMetadata).text.toString()
        assertEquals("2024 · 24m · IMDb puanı: 8.6", metadata)
        assertFalse(metadata.contains("TMDb"))
        val genres = activity.findViewById<com.google.android.material.chip.ChipGroup>(R.id.animeGenres)
        assertEquals(2, genres.childCount)
        assertEquals("Action", (genres.getChildAt(0) as com.google.android.material.chip.Chip).text.toString())
        assertFalse(genres.getChildAt(0).isFocusable)
        assertFalse(genres.getChildAt(0).isClickable)
        val backdrop = activity.findViewById<View>(R.id.animeBackdrop)
        assertEquals(activity.resources.getDimensionPixelSize(R.dimen.beswatch_series_backdrop_height),
            (backdrop.parent as View).height)
        assertEquals(3, (backdrop.parent as ViewGroup).childCount) // Image + accepted shade + fade.
        assertEquals(activity.getColor(R.color.beswatch_series_page),
            (activity.findViewById<View>(R.id.animeBrowser).background as android.graphics.drawable.ColorDrawable).color)
        assertEquals(0, activity.discoveries)
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun initialOverflowToggleHasMeasuredBoundsBeforeAnyInteraction() {
        fixtureMeta { it.put("description", "Gerçek uzun açıklama, model değiştirilmez. ".repeat(60).trim()) }
        val activity = screen()
        val summary = activity.findViewById<android.widget.TextView>(R.id.animeDescription)
        val toggle = activity.findViewById<View>(R.id.animeSummaryToggle)
        val back = activity.findViewById<View>(R.id.animeBack)
        val last = summary.layout.lineCount - 1
        val evidence = "generation=${ReflectionHelpers.getField<Int>(activity, "metadataGeneration")} " +
            "overflow=${ReflectionHelpers.getField<Boolean>(activity, "summaryOverflows")} " +
            "lines=${summary.layout.lineCount} ellipsis=${summary.layout.getEllipsisCount(last)} " +
            "visibility=${toggle.visibility} measured=${toggle.measuredWidth}x${toggle.measuredHeight} " +
            "bounds=${toggle.width}x${toggle.height} focusable=${toggle.isFocusable} " +
            "backDown=${back.nextFocusDownId} resolvedDown=${back.focusSearch(View.FOCUS_DOWN)?.id}"
        println("ADUI-B1 initial: $evidence")
        assertEquals(evidence, View.VISIBLE, toggle.visibility)
        assertTrue(evidence, toggle.measuredWidth > 0 && toggle.measuredHeight > 0)
        assertTrue(evidence, toggle.width > 0 && toggle.height > 0)
        assertEquals("Daha fazla", (toggle as android.widget.Button).text.toString())
        assertEquals(toggle.id, activity.findViewById<View>(R.id.animeBack).nextFocusDownId)
    }

    @Test fun pendingAndHiddenSummaryCannotEnterExplicitOrDefaultFocusNavigation() {
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        val toggle = activity.findViewById<View>(R.id.animeSummaryToggle)
        assertSummaryExcluded(activity)
        val gate = CompletableDeferred<StremioMeta>()
        memberGates["kitsu:50024"] = gate
        selector.getChildAt(1).performClick()
        awaitCondition { "kitsu:50024" in activity.memberCalls }
        assertSummaryExcluded(activity)
        gate.complete(memberMeta("kitsu:50024", "anime").copy(
            description = "First line\nSecond line\nThird line",
        ))
        awaitCondition { sourceOrNull(activity)?.meta?.id == "kitsu:50024" }
        // Metadata is ready, but its new text/toggle have not been measured yet.
        println("ADUI-B1 pending: visibility=${toggle.visibility} size=${toggle.width}x${toggle.height} " +
            "focusable=${toggle.isFocusable}")
        assertSummaryExcluded(activity)
        layout(activity)
        assertEquals(View.VISIBLE, toggle.visibility)
        assertTrue(toggle.width > 0 && toggle.height > 0)
        assertEquals(toggle, activity.findViewById<View>(R.id.animeBack).focusSearch(View.FOCUS_DOWN))
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun memberSwitchMeasuresLongShortAbsentAndLongAgainWithoutInteraction() {
        val long = "Provider supplied long synopsis. ".repeat(80).trim()
        memberGates["kitsu:13209"] = CompletableDeferred(
            memberMeta("kitsu:13209", "anime").copy(description = long),
        )
        memberGates["kitsu:60000"] = CompletableDeferred(
            memberMeta("kitsu:60000", "anime").copy(description = null),
        )
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        val toggle = activity.findViewById<View>(R.id.animeSummaryToggle)
        assertTrue(toggle.visibility == View.VISIBLE && toggle.width > 0 && toggle.height > 0)
        selector.getChildAt(1).performClick()
        awaitMember(activity, "kitsu:50024")
        assertEquals(View.GONE, toggle.visibility)
        assertSummaryExcluded(activity)
        selector.getChildAt(2).performClick()
        awaitMember(activity, "kitsu:60000")
        assertEquals(View.GONE, toggle.visibility)
        assertSummaryExcluded(activity)
        selector.getChildAt(0).performClick()
        awaitMember(activity, "kitsu:13209")
        assertTrue(toggle.visibility == View.VISIBLE && toggle.width > 0 && toggle.height > 0)
        assertEquals(long, source(activity).meta.description)
        assertEquals("Daha fazla", (toggle as android.widget.Button).text.toString())
    }

    @Test fun obsoleteSummaryMeasurementCannotRevealToggleDuringNextMemberLoad() {
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        memberGates["kitsu:50024"] = CompletableDeferred(memberMeta("kitsu:50024", "anime").copy(
            description = "First line\nSecond line\nThird line",
        ))
        selector.getChildAt(1).performClick()
        awaitCondition(drainMainQueue = false) { sourceOrNull(activity)?.meta?.id == "kitsu:50024" }
        // Leave that member's measurement queued, then invalidate its metadata generation.
        val obsolete = requireNotNull(ReflectionHelpers.getField<android.view.ViewTreeObserver.OnPreDrawListener?>(
            activity, "summaryMeasurement",
        ))
        val gate = CompletableDeferred<StremioMeta>()
        memberGates["kitsu:60000"] = gate
        selector.getChildAt(2).performClick()
        awaitCondition { "kitsu:60000" in activity.memberCalls }
        layout(activity)
        assertSummaryExcluded(activity)
        gate.complete(memberMeta("kitsu:60000", "anime").copy(
            description = "Current first line\nCurrent second line\nCurrent third line",
        ))
        awaitMember(activity, "kitsu:60000")
        val toggle = activity.findViewById<View>(R.id.animeSummaryToggle)
        val owner = activity.window.decorView.findFocus()
        assertTrue(toggle.visibility == View.VISIBLE && toggle.width > 0 && toggle.height > 0)
        // Simulate an already-dispatched observer snapshot arriving late, not another traversal.
        // It must neither remeasure/reapply current text nor cancel the current member's draw.
        assertTrue("An obsolete generation cannot cancel a current draw", obsolete.onPreDraw())
        assertEquals(owner, activity.window.decorView.findFocus())
        assertFalse(toggle.isLayoutRequested)
        assertFalse(ReflectionHelpers.getField<Boolean>(activity, "summaryMeasurementPending"))
        assertEquals("kitsu:60000", source(activity).meta.id)
    }

    @Test fun memberAndMetadataRefreshKeepExistingFocusOwnerWhenSummaryBecomesVisible() {
        val long = "First line\nSecond line\nThird line"
        memberGates["kitsu:50024"] = CompletableDeferred(
            memberMeta("kitsu:50024", "anime").copy(description = long),
        )
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        val member = selector.getChildAt(1)
        assertTrue(member.requestFocus())
        member.performClick()
        awaitMember(activity, "kitsu:50024")
        assertTrue(member.hasFocus())
        val toggle = activity.findViewById<View>(R.id.animeSummaryToggle)
        assertTrue(toggle.visibility == View.VISIBLE && toggle.width > 0 && toggle.height > 0)
        val gate = CompletableDeferred<StremioMeta>()
        memberGates["kitsu:50024"] = gate
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "load")
        assertTrue(member.hasFocus())
        assertSummaryExcluded(activity)
        gate.complete(memberMeta("kitsu:50024", "anime").copy(description = long))
        awaitMember(activity, "kitsu:50024")
        assertTrue("Metadata/layout callbacks must not steal member focus", member.hasFocus())
        assertEquals(toggle, selector.getChildAt(0).focusSearch(View.FOCUS_UP))
        assertEquals(member, episode(activity, 0).focusSearch(View.FOCUS_LEFT))
    }

    private fun assertSummaryExcluded(activity: AnimeDetailsActivity) {
        val toggle = activity.findViewById<View>(R.id.animeSummaryToggle)
        assertFalse("Pending/hidden summary must not remain focusable", toggle.isFocusable)
        assertFalse(toggle.isFocusableInTouchMode)
        assertFalse(activity.window.decorView.getFocusables(View.FOCUS_DOWN).contains(toggle))
        val controls = listOf(activity.findViewById<View>(R.id.animeBack),
            activity.findViewById<View>(R.id.animeRetry)) +
            (activity.findViewById<ViewGroup>(R.id.animeMembers)).let { group ->
                (0 until group.childCount).map { group.getChildAt(it) }
            } + (0 until episodes(activity).childCount).map { episodes(activity).getChildAt(it) }
        controls.forEach { control ->
            assertFalse("Explicit link from ${control.id} must exclude hidden summary",
                listOf(control.nextFocusUpId, control.nextFocusDownId,
                    control.nextFocusLeftId, control.nextFocusRightId).contains(toggle.id))
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun descriptionMoreLessKeepsFullModelAndToggleStateWithNativeBrowserLinks() {
        // The existing provider parser trims field boundaries before creating the immutable model.
        // NATIVE graphics is required here: only real text measurement makes the single-paragraph
        // synopsis overflow the two-line clamp and reveal the production toggle.
        val description = "Gerçek uzun açıklama, model değiştirilmez. ".repeat(60).trim()
        fixtureMeta { it.put("description", description) }
        val activity = screen()
        val summary = activity.findViewById<android.widget.TextView>(R.id.animeDescription)
        val toggle = activity.findViewById<android.widget.Button>(R.id.animeSummaryToggle)
        assertEquals(2, summary.maxLines)
        assertEquals(description, summary.text.toString())
        assertEquals(description, source(activity).meta.description)
        assertEquals(View.VISIBLE, toggle.visibility)
        assertEquals("Daha fazla", toggle.text.toString())
        assertTrue(toggle.performClick())
        layout(activity)
        assertEquals(Int.MAX_VALUE, summary.maxLines)
        assertNull(summary.ellipsize)
        assertEquals("Daha az", toggle.text.toString())
        assertTrue(toggle.performClick())
        layout(activity)
        assertEquals(2, summary.maxLines)
        assertEquals(android.text.TextUtils.TruncateAt.END, summary.ellipsize)
        assertEquals(description, source(activity).meta.description)
        assertEquals(0, activity.discoveries)
    }

    @Test fun descriptionToggleKeepsFocusAcrossExpandAndCollapse() {
        // Three explicit lines genuinely overflow the two-line clamp in both graphics modes, so the
        // toggle is revealed by the production measured-overflow path and the LEGACY focus fixture
        // can own the focus assertions that NATIVE mode cannot host.
        val description = "First line\nSecond line\nThird line"
        memberGates["kitsu:13209"] = CompletableDeferred(
            memberMeta("kitsu:13209", "anime").copy(description = description),
        )
        val activity = unifiedScreen()
        val summary = activity.findViewById<android.widget.TextView>(R.id.animeDescription)
        val toggle = activity.findViewById<android.widget.Button>(R.id.animeSummaryToggle)
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        assertEquals(View.VISIBLE, toggle.visibility)
        assertEquals(description, summary.text.toString())
        val back = activity.findViewById<View>(R.id.animeBack)
        // Establish only the navigation origin in LEGACY; never force focus onto the toggle.
        assertTrue(back.requestFocus())
        val down = requireNotNull(back.focusSearch(View.FOCUS_DOWN))
        assertEquals(toggle, down)
        println("ADUI-B1 focus target: visibility=${down.visibility} size=${down.width}x${down.height}")
        assertTrue("Header must not resolve to a zero-sized focus stop", down.width > 0 && down.height > 0)
        assertTrue(down.requestFocus())
        assertEquals(activity.findViewById<View>(R.id.animeBack), toggle.focusSearch(View.FOCUS_UP))
        assertEquals(selector.getChildAt(0), toggle.focusSearch(View.FOCUS_DOWN))
        assertEquals(toggle, selector.getChildAt(0).focusSearch(View.FOCUS_UP))
        assertTrue(toggle.performClick())
        layout(activity)
        assertEquals(Int.MAX_VALUE, summary.maxLines)
        assertNull(summary.ellipsize)
        assertEquals("Daha az", toggle.text.toString())
        assertTrue("Expanded synopsis must keep the toggle as focus owner", toggle.hasFocus())
        assertTrue(toggle.performClick())
        layout(activity)
        assertEquals(2, summary.maxLines)
        assertEquals(android.text.TextUtils.TruncateAt.END, summary.ellipsize)
        assertEquals("Daha fazla", toggle.text.toString())
        assertTrue("Collapsed synopsis must keep the toggle as focus owner", toggle.hasFocus())
        assertEquals(description, source(activity).meta.description)
        // Expanding/collapsing is rendering only: no stream or discovery request may be issued.
        assertTrue(activity.httpPaths.all { it == "/manifest.json" || it.startsWith("/meta/") })
        assertNull(nextPlayer(activity))

        // Single-member layout: without a member selector the toggle's DOWN link is the first row.
        fixtureMeta { it.put("description", description) }
        val single = screen()
        val singleToggle = single.findViewById<android.widget.Button>(R.id.animeSummaryToggle)
        assertEquals(View.VISIBLE, singleToggle.visibility)
        assertTrue(singleToggle.width > 0 && singleToggle.height > 0)
        assertEquals(singleToggle, single.findViewById<View>(R.id.animeBack).focusSearch(View.FOCUS_DOWN))
        assertEquals(episode(single, 0), singleToggle.focusSearch(View.FOCUS_DOWN))
        assertEquals(singleToggle, episode(single, 0).focusSearch(View.FOCUS_UP))
    }

    @Test fun singleMemberHidesEmptySelectorAndShortOrAbsentDescriptionsHaveNoToggle() {
        val activity = screen()
        assertEquals(View.GONE, activity.findViewById<View>(R.id.animeMembersScroll).visibility)
        assertEquals(0, activity.findViewById<ViewGroup>(R.id.animeMembers).childCount)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.animeSummaryToggle).visibility)
        assertSummaryExcluded(activity)
        val browser = activity.findViewById<View>(R.id.animeBrowser)
        assertEquals(browser.width, activity.findViewById<View>(R.id.animeEpisodesPane).width)
        val first = episode(activity, 0)
        assertEquals(first, activity.findViewById<View>(R.id.animeBack).focusSearch(View.FOCUS_DOWN))
        assertEquals(activity.findViewById<View>(R.id.animeBack), first.focusSearch(View.FOCUS_LEFT))
        fixtureMeta { it.remove("description") }
        val absent = screen()
        assertEquals(View.GONE, absent.findViewById<View>(R.id.animeDescription).visibility)
        assertEquals(View.GONE, absent.findViewById<View>(R.id.animeSummaryToggle).visibility)
        assertSummaryExcluded(absent)
        fixtureMeta { it.put("description", "First line\nSecond line") }
        val twoLines = screen()
        assertEquals("First line\nSecond line",
            twoLines.findViewById<android.widget.TextView>(R.id.animeDescription).text.toString())
        assertEquals(View.GONE, twoLines.findViewById<View>(R.id.animeSummaryToggle).visibility)
        assertSummaryExcluded(twoLines)
    }

    @Test fun episodeRowsUseOnlySuppliedFieldsKeepOpaqueActionsAndRecycleWithoutArtworkFetches() {
        val activity = screen()
        val videos = (1..500).map {
            StremioMetaVideo("opaque /:+% $it", "Actual title $it", null, it,
                "Large synopsis that must not be rendered".repeat(30), if (it == 1) "23m" else null)
        }
        adapter(activity).submit(videos)
        val row = episode(activity, 0)
        assertEquals("Bölüm 1 · 23m", row.findViewById<android.widget.TextView>(R.id.animeEpisodeMeta).text.toString())
        assertEquals("Actual title 1", row.findViewById<android.widget.TextView>(R.id.animeEpisodeText).text.toString())
        assertFalse(row.contentDescription.contains("synopsis"))
        assertFalse(row.findViewById<android.widget.ImageView>(R.id.animeEpisodeStill).drawable is BitmapDrawable)
        assertTrue(episodes(activity).childCount < 20)
        val obsoleteClick = requireNotNull(shadowOf(row).onClickListener)
        val obsoleteFocus = requireNotNull(row.onFocusChangeListener)
        val missing = StremioMetaVideo(null, null, null, null, null, null)
        adapter(activity).submit(listOf(missing))
        obsoleteClick.onClick(row)
        obsoleteFocus.onFocusChange(row, true)
        assertNull(ReflectionHelpers.getField<StremioMetaVideo?>(activity, "lastSelected"))
        val rebound = episode(activity, 0)
        assertEquals(View.GONE, rebound.findViewById<View>(R.id.animeEpisodeMeta).visibility)
        assertEquals(activity.getString(R.string.anime_episode_unknown),
            rebound.findViewById<android.widget.TextView>(R.id.animeEpisodeText).text.toString())
        rebound.performClick()
        assertEquals(activity.getString(R.string.anime_playback_unavailable),
            activity.findViewById<android.widget.TextView>(R.id.animeAvailability).text.toString())
        assertEquals(0, activity.discoveries)
        assertTrue(activity.httpPaths.all { it == "/manifest.json" || it.startsWith("/meta/") })
        assertNull(nextPlayer(activity))
        assertNoAnimeSessions()
    }

    @Test fun emptyEpisodeResponseShowsHonestMessageWithoutFocusableEmptyList() {
        fixtureMeta { it.put("videos", org.json.JSONArray()) }
        val activity = screen()
        assertEquals(0, adapter(activity).itemCount)
        assertEquals(View.GONE, episodes(activity).visibility)
        assertFalse(episodes(activity).isFocusable)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.animeAvailability).visibility)
        assertEquals(activity.getString(R.string.anime_member_empty),
            activity.findViewById<android.widget.TextView>(R.id.animeAvailability).text.toString())
        assertEquals(View.NO_ID, activity.findViewById<View>(R.id.animeBack).nextFocusDownId)
        assertEquals(0, activity.discoveries)
    }

    @Test fun returnedCatalogMismatchesFailClosedBeforeMetadataOrStreamRetrieval() {
        listOf(
            AnimeDetailsActivity.intent(
                RuntimeEnvironment.getApplication(), NAMESPACE, "anime", "provider:1",
                catalogId = "wrong-日本語-catalog", catalogType = "anime",
            ),
            AnimeDetailsActivity.intent(
                RuntimeEnvironment.getApplication(), NAMESPACE, "anime", "provider:1",
                catalogId = "catalog", catalogType = "series",
            ),
        ).forEach { intent ->
            val activity = screen(intent = intent, requireBinding = false, expectFailure = true)
            assertNull(sourceOrNull(activity))
            assertEquals(View.GONE, activity.findViewById<View>(R.id.animeBody).visibility)
            assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.animeRetry).visibility)
            assertEquals(activity.getString(R.string.anime_error),
                activity.findViewById<android.widget.TextView>(R.id.animeStatus).text.toString())
            assertEquals(listOf("/manifest.json"), activity.httpPaths)
            assertTrue(activity.httpPaths.none { it.startsWith("/meta/") || it.startsWith("/stream/") })
            assertEquals(0, activity.discoveries)
            assertNull(nextPlayer(activity))
        }
    }

    @Test fun legacyAndForeignOrBlankSelectionsPerformNoStreamQueries() {
        val activity = screen(intent = metadataOnlyIntent(), requireBinding = false)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.animeBody).visibility)
        assertEquals("Anime", activity.findViewById<android.widget.TextView>(R.id.animeDetailTitle).text)
        assertEquals("2024 · 24m",
            activity.findViewById<android.widget.TextView>(R.id.animeMetadata).text.toString())
        assertEquals("Real fixture description",
            activity.findViewById<android.widget.TextView>(R.id.animeDescription).text.toString())
        assertEquals(2, adapter(activity).itemCount)
        assertNull(sourceOrNull(activity))

        val original = adapter(activity).videos().first()
        select(activity, original)
        select(activity, original.copy())
        select(activity, original.copy(id = null))
        select(activity, original.copy(id = " "))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, activity.discoveries)
        assertNull(sourceOrNull(activity))
        assertNull(nextPlayer(activity))
    }

    @Test fun duplicateClickThenFocusChangeInvalidatesOldPendingOperation() {
        val gate = CompletableDeferred<StremioDiscovery>()
        nextFixture = FixtureActivity(Actor.MULTIPLE, gate)
        val controller = screenAsController()
        val activity = controller.get()
        episode(activity, 0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        episode(activity, 0).performClick()
        assertEquals(1, activity.discoveries)
        assertNotNull(ReflectionHelpers.getField<Any?>(activity, "pending"))

        assertTrue(episode(activity, 1).requestFocus())
        assertNull(ReflectionHelpers.getField<Any?>(activity, "pending"))
        gate.complete(StremioDiscovery(emptyList(), emptyList(), 1))
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(picker(activity))
        assertNull(nextPlayer(activity))
        controller.pause().stop()
    }

    @Test fun pickerCancellationDoesNotRepeatDiscoveryAndStopCancelsPendingSelection() {
        nextFixture = FixtureActivity(Actor.MULTIPLE)
        val activity = screen()
        episode(activity, 0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = picker(activity)
        assertNotNull(dialog)
        assertEquals(1, activity.discoveries)
        dialog!!.cancel()
        shadowOf(Looper.getMainLooper()).idle()

        assertNull(picker(activity))
        assertEquals(1, activity.discoveries)
        assertEquals(activity.getString(R.string.anime_selection_canceled),
            activity.findViewById<android.widget.TextView>(R.id.animeAvailability).text.toString())
        assertNull(nextPlayer(activity))

        val gate = CompletableDeferred<StremioDiscovery>()
        nextFixture = FixtureActivity(Actor.MULTIPLE, gate)
        val stoppedController = screenAsController()
        val stopped = stoppedController.get()
        episode(stopped, 0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, stopped.discoveries)
        stoppedController.pause().stop()
        gate.complete(StremioDiscovery(emptyList(), emptyList(), 1))
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(ReflectionHelpers.getField<Any?>(stopped, "pending"))
        assertNull(nextPlayer(stopped))
    }

    @Test fun stopCancelsPendingSingleLookupWithoutStartingPlaybackOrCreatingSession() {
        val gate = CompletableDeferred<StremioDiscovery>()
        nextFixture = FixtureActivity(Actor.SINGLE, gate)
        val controller = screenAsController()
        val activity = controller.get()
        try {
            episode(activity, 0).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, activity.discoveries)
            assertNotNull(ReflectionHelpers.getField<Any?>(activity, "pending"))
            assertFalse(gate.isCompleted)

            controller.pause().stop()
            awaitPendingCleared(activity)
            gate.complete(StremioDiscovery(emptyList(), emptyList(), 1))
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals(1, activity.discoveries)
            assertNull(nextPlayer(activity))
            val sessions = ReflectionHelpers.getField<Map<String, PlaybackSession>>(
                PlaybackSessionStore, "sessions",
            )
            assertTrue(sessions.values.none { it.kind == PlaybackSessionKind.ANIME })
        } finally {
            gate.cancel()
        }
    }

    @Test fun resumeRestoresSelectedEpisodeFocusAndClearsOnlyStoppedLoadingMessage() {
        val gate = CompletableDeferred<StremioDiscovery>()
        nextFixture = FixtureActivity(Actor.SINGLE, gate)
        val controller = screenAsController()
        val activity = controller.get()
        try {
            episode(activity, 0).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, activity.discoveries)
            assertNotNull(ReflectionHelpers.getField<Any?>(activity, "pending"))
            assertFalse(gate.isCompleted)
            assertNull(nextPlayer(activity))
            assertNoAnimeSessions()

            controller.pause().stop()
            awaitPendingCleared(activity)
            assertEquals(activity.getString(R.string.anime_episode_loading),
                activity.findViewById<android.widget.TextView>(R.id.animeAvailability).text.toString())
            assertEquals(1, activity.discoveries)
            assertNull(nextPlayer(activity))
            assertNoAnimeSessions()

            controller.start().resume().visible()
            shadowOf(Looper.getMainLooper()).idle()
            layout(activity)

            assertEquals(activity.getString(R.string.anime_episode_prompt),
                activity.findViewById<android.widget.TextView>(R.id.animeAvailability).text.toString())
            assertTrue(episode(activity, 0).isFocused)
            assertNull(ReflectionHelpers.getField<Any?>(activity, "pending"))
            assertEquals(1, activity.discoveries)
            assertNull(nextPlayer(activity))
            assertNoAnimeSessions()
        } finally {
            gate.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test fun singleLaunchCarriesOnlyOpaqueTypedSessionAndOwnerIdentity() {
        nextFixture = FixtureActivity(Actor.SINGLE)
        val activity = screen()
        episode(activity, 0).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val launched = nextPlayer(activity)
        assertNotNull(launched)
        assertFalse(launched!!.hasExtra(ArchivePlayerActivity.EXTRA_STREAM))
        val sessionId = launched.getStringExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION)
        val session = requireNotNull(PlaybackSessionStore.get(sessionId.orEmpty()))
        assertEquals(PlaybackSessionKind.ANIME, session.kind)
        assertEquals(0L, session.startPositionMillis)
        assertNull(session.subject)
        val identity = requireNotNull(session.anime?.identity)
        assertEquals("provider:1:1", identity.rawVideoId)
        assertEquals(NAMESPACE, identity.providerNamespace)
        assertEquals("one", session.candidates.single().candidateId)
    }

    @Test fun multipleLaunchUsesTheExactPickerCandidateAndSurvivesLaunchingOnStop() {
        nextFixture = FixtureActivity(Actor.MULTIPLE)
        val controller = screenAsController()
        val activity = controller.get()
        episode(activity, 0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = requireNotNull(picker(activity))
        val root = dialog.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val scroll = root.getChildAt(1) as ViewGroup
        (scroll.getChildAt(0) as ViewGroup).getChildAt(1).performClick()
        controller.pause().stop()

        val launched = requireNotNull(nextPlayer(activity))
        assertFalse(launched.hasExtra(ArchivePlayerActivity.EXTRA_STREAM))
        val session = requireNotNull(PlaybackSessionStore.get(
            launched.getStringExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION).orEmpty(),
        ))
        assertEquals(PlaybackSessionKind.ANIME, session.kind)
        assertEquals(0L, session.startPositionMillis)
        assertNull(session.subject)
        assertEquals("two", session.candidates.single().candidateId)
    }

    @Test fun unifiedSelectorUsesProviderLabelsAndMemberScopedExactIdentityWithoutAuthority() = kotlinx.coroutines.runBlocking {
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        assertEquals(3, selector.childCount)
        assertEquals("Black Clover · 2017", (selector.getChildAt(0) as android.widget.Button).text.toString())
        assertEquals("Black Clover 2nd Season · 2026", (selector.getChildAt(1) as android.widget.Button).text.toString())
        assertTrue(selector.getChildAt(1).isFocusable)
        selector.getChildAt(1).performClick()
        awaitMember(activity, "kitsu:50024")
        val bound = source(activity)
        assertEquals("Provider kitsu:50024",
            activity.findViewById<android.widget.TextView>(R.id.animeDetailTitle).text.toString())
        assertEquals("2026 · IMDb puanı: 8.0",
            activity.findViewById<android.widget.TextView>(R.id.animeMetadata).text.toString())
        val video = bound.meta.videos.single()
        val result = requireNotNull(AnimeEpisodeSelectionController().selectEpisode(bound, video))
        assertEquals(AnimeEpisodeIdentity(NAMESPACE, "anime", "kitsu:50024", "kitsu:50024:2", 7, 2), result.identity)
        assertEquals(AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED), result.decision)
        assertTrue(bound.meta.id !in listOf("anime-group:", "Season 2"))
        assertTrue(activity.httpPaths.none { it.startsWith("/stream/") })
        assertNull(nextPlayer(activity))
        assertNoAnimeSessions()
    }

    @Test fun rapidMemberSwitchesClearOldEpisodesAndIgnoreOutOfOrderNonCooperativeResponse() {
        val activity = unifiedScreen()
        val old = CompletableDeferred<StremioMeta>()
        memberGates["kitsu:50024"] = old
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        selector.getChildAt(1).performClick()
        awaitCondition { "kitsu:50024" in activity.memberCalls }
        assertEquals(0, adapter(activity).itemCount)
        assertNull(sourceOrNull(activity))
        assertEquals("Black Clover 2nd Season",
            activity.findViewById<android.widget.TextView>(R.id.animeDetailTitle).text.toString())
        assertEquals("", activity.findViewById<android.widget.TextView>(R.id.animeDescription).text.toString())
        assertEquals(View.GONE, episodes(activity).visibility)
        assertFalse(episodes(activity).isFocusable)
        assertEquals(View.NO_ID, selector.getChildAt(1).nextFocusRightId)
        selector.getChildAt(2).performClick()
        awaitMember(activity, "kitsu:60000")
        old.complete(memberMeta("kitsu:50024", "anime"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("kitsu:60000", source(activity).meta.id)
        assertEquals("kitsu:60000:2", adapter(activity).videos().single().id)
        assertTrue(selector.getChildAt(2).isSelected)
        assertFalse(selector.getChildAt(1).isSelected)
        assertEquals("Provider kitsu:60000",
            activity.findViewById<android.widget.TextView>(R.id.animeDetailTitle).text.toString())
    }

    @Test fun missingMemberKeepsSelectorUsableWithNoStaleEpisodeActions() {
        val activity = unifiedScreen()
        val failed = CompletableDeferred<StremioMeta>().apply { completeExceptionally(IllegalStateException("missing")) }
        memberGates["kitsu:50024"] = failed
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        selector.getChildAt(1).performClick()
        awaitCondition { activity.findViewById<View>(R.id.animeRetry).visibility == View.VISIBLE }
        assertNull(sourceOrNull(activity))
        assertEquals(0, adapter(activity).itemCount)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.animeBody).visibility)
        assertTrue(selector.getChildAt(2).performClick())
        awaitMember(activity, "kitsu:60000")
        assertEquals(1, adapter(activity).itemCount)
    }

    @Test fun unifiedSelectorDpadNavigationAndBackUseExistingNativeFocusPath() {
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        assertTrue("Native key injection requires a window-focused fixture", activity.hasWindowFocus())
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val first = selector.getChildAt(0)
        val second = selector.getChildAt(1)
        assertTrue(first.requestFocus())
        layout(activity)
        assertEquals(android.widget.LinearLayout.VERTICAL, selector.orientation)
        assertEquals(second, first.focusSearch(View.FOCUS_DOWN))
        val firstRow = episode(activity, 0)
        assertEquals(firstRow, first.focusSearch(View.FOCUS_RIGHT))
        assertTrue(firstRow.requestFocus())
        assertEquals(first, firstRow.focusSearch(View.FOCUS_LEFT))
        assertEquals(activity.findViewById<View>(R.id.animeBack), first.focusSearch(View.FOCUS_UP))
        // Robolectric does not emulate ViewRootImpl key-to-focus translation;
        // real D-pad key delivery is deferred to the device gate.
        assertTrue(second.requestFocus())
        layout(activity)
        assertTrue("Second provider selector must receive D-pad focus; actual=${activity.window.decorView.findFocus()}", second.hasFocus())
        second.performClick()
        awaitMember(activity, "kitsu:50024")
        assertTrue(second.isSelected)
        assertEquals("kitsu:50024:2", adapter(activity).videos().single().id)
        val currentRow = episode(activity, 0)
        assertEquals(currentRow, second.focusSearch(View.FOCUS_RIGHT))
        assertEquals(second, currentRow.focusSearch(View.FOCUS_LEFT))
        assertEquals(currentRow, second.focusSearch(View.FOCUS_RIGHT))
        activity.onBackPressed()
        assertTrue(activity.isFinishing)
        assertNull(nextPlayer(activity))
    }

    @Test fun longMemberLabelsRemainAccessibleAndFailedMemberRetryHasNativeFocusExit() {
        val longName = "Provider supplied very long continuation title ".repeat(8).trim()
        val activity = unifiedScreen(memberLabels = listOf(longName, "Continuation", "Final"))
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        val first = selector.getChildAt(0) as android.widget.Button
        assertEquals("$longName · 2017", first.text.toString())
        assertEquals(first.text.toString(), first.contentDescription.toString())
        assertEquals(3, first.maxLines)
        assertEquals(android.text.TextUtils.TruncateAt.END, first.ellipsize)
        assertTrue(first.width > 0)
        assertEquals(selector.width, first.width)
        memberGates["kitsu:50024"] = CompletableDeferred<StremioMeta>().apply {
            completeExceptionally(IllegalStateException("missing"))
        }
        selector.getChildAt(1).performClick()
        awaitCondition { activity.findViewById<View>(R.id.animeRetry).visibility == View.VISIBLE }
        layout(activity)
        val retry = activity.findViewById<View>(R.id.animeRetry)
        assertEquals(retry, selector.getChildAt(2).focusSearch(View.FOCUS_DOWN))
        assertEquals(selector.getChildAt(1), retry.focusSearch(View.FOCUS_UP))
        assertTrue(selector.getChildAt(1).isSelected)
        memberGates.remove("kitsu:50024")
        retry.performClick()
        awaitMember(activity, "kitsu:50024")
        assertEquals(View.GONE, retry.visibility)
        assertEquals(1, adapter(activity).itemCount)
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun selectedMemberArtworkUsesItsFetchedRecordAndMissingArtworkResetsPlaceholder() {
        val first = "https://assets.fanart.tv/fanart/member-first.jpg"
        val firstBackground = "https://assets.fanart.tv/fanart/member-first-bg.jpg"
        val second = "https://media.kitsu.app/member-second.jpg"
        val secondBackground = "https://media.kitsu.app/member-second-bg.jpg"
        memberArtwork["kitsu:13209"] = first to firstBackground
        memberArtwork["kitsu:50024"] = second to secondBackground
        val calls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val loader = ArchiveThumbnailLoader { url ->
            calls.add(url.toString())
            val color = if (url.toString().contains("member-first")) android.graphics.Color.RED else android.graphics.Color.BLUE
            artworkConnection(url, color)
        }
        val activity = unifiedScreen(loader)
        awaitArtwork(activity, android.graphics.Color.RED)
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        selector.getChildAt(1).performClick()
        awaitMember(activity, "kitsu:50024")
        awaitArtwork(activity, android.graphics.Color.BLUE)
        assertTrue(selector.getChildAt(1).isSelected)
        assertEquals(second, source(activity).meta.poster)
        selector.getChildAt(0).performClick()
        awaitMember(activity, "kitsu:13209")
        awaitArtwork(activity, android.graphics.Color.RED)
        assertEquals(first, source(activity).meta.poster)
        assertEquals(listOf(
            first.replace("/fanart/", "/bigpreview/"), firstBackground.replace("/fanart/", "/bigpreview/"),
            second, secondBackground,
        ), calls.toList())
        selector.getChildAt(2).performClick()
        awaitMember(activity, "kitsu:60000")
        assertFalse(activity.findViewById<android.widget.ImageView>(R.id.animePoster).drawable is BitmapDrawable)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.animeBackdrop).visibility)
        assertEquals(4, calls.size)
        assertNull(nextPlayer(activity))
        assertNoAnimeSessions()
    }

    @Test fun memberTransitionKeepsSelectorFocusAndSelectedMemberIdentity() {
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        val first = selector.getChildAt(0)
        val second = selector.getChildAt(1)
        assertTrue(second.requestFocus())
        assertTrue(second.performClick())
        awaitMember(activity, "kitsu:50024")
        assertTrue("Selected member must keep the D-pad focus owner", second.hasFocus())
        assertTrue(second.isSelected)
        assertFalse(first.isSelected)
        assertEquals("kitsu:50024", source(activity).meta.id)
        assertEquals("kitsu:50024:2", adapter(activity).videos().single().id)
        assertTrue(first.performClick())
        awaitMember(activity, "kitsu:13209")
        assertTrue(first.isSelected)
        assertFalse(second.isSelected)
        assertEquals("kitsu:13209", source(activity).meta.id)
        assertEquals("kitsu:13209:2", adapter(activity).videos().single().id)
        assertNull(nextPlayer(activity))
        assertNoAnimeSessions()
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun memberChangeResetsExpandedSynopsisAndRejectsObsoleteRows() {
        memberGates["kitsu:13209"] = CompletableDeferred(memberMeta("kitsu:13209", "anime").copy(
            description = "Long first member synopsis ".repeat(80).trim(),
        ))
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        val toggle = activity.findViewById<android.widget.Button>(R.id.animeSummaryToggle)
        assertEquals(View.VISIBLE, toggle.visibility)
        toggle.performClick()
        layout(activity)
        val obsolete = episode(activity, 0)
        val obsoleteClick = requireNotNull(shadowOf(obsolete).onClickListener)
        selector.getChildAt(1).performClick()
        awaitMember(activity, "kitsu:50024")
        obsoleteClick.onClick(obsolete)
        assertEquals(View.GONE, toggle.visibility)
        assertEquals(2, activity.findViewById<android.widget.TextView>(R.id.animeDescription).maxLines)
        assertEquals("Description", activity.findViewById<android.widget.TextView>(R.id.animeDescription).text.toString())
        assertEquals("kitsu:50024:2", adapter(activity).videos().single().id)
        assertEquals(activity.getString(R.string.anime_episode_prompt),
            activity.findViewById<android.widget.TextView>(R.id.animeAvailability).text.toString())
        assertNull(nextPlayer(activity))
        assertNoAnimeSessions()
    }

    @Test fun memberChangeKeepsSelectorFocusAndRebindsHeaderFocusLinks() {
        memberGates["kitsu:13209"] = CompletableDeferred(memberMeta("kitsu:13209", "anime").copy(
            description = "Long first member synopsis ".repeat(80).trim(),
        ))
        val activity = unifiedScreen()
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        val obsolete = episode(activity, 0)
        val obsoleteClick = requireNotNull(shadowOf(obsolete).onClickListener)
        assertTrue(selector.getChildAt(1).requestFocus())
        assertTrue(selector.getChildAt(1).performClick())
        awaitMember(activity, "kitsu:50024")
        obsoleteClick.onClick(obsolete)
        assertTrue(
            "Selected member must keep the D-pad focus owner after the member change",
            selector.getChildAt(1).hasFocus(),
        )
        assertEquals(activity.findViewById<View>(R.id.animeBack), selector.getChildAt(0).focusSearch(View.FOCUS_UP))
        assertEquals("kitsu:50024:2", adapter(activity).videos().single().id)
        assertEquals(activity.getString(R.string.anime_episode_prompt),
            activity.findViewById<android.widget.TextView>(R.id.animeAvailability).text.toString())
        assertNull(nextPlayer(activity))
        assertNoAnimeSessions()
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun cancelledOldMemberArtworkCannotOverwriteNewMemberImages() {
        memberArtwork["kitsu:13209"] = "https://images.invalid/old.jpg" to null
        memberArtwork["kitsu:50024"] = "https://images.invalid/current.jpg" to "https://images.invalid/current-bg.jpg"
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val loader = ArchiveThumbnailLoader { url ->
            if (url.path == "/old.jpg") object : HttpURLConnection(url) {
                override fun connect() = Unit
                override fun usingProxy() = false
                // Deliberately non-cooperative transport: ownership must still reject its late result.
                override fun disconnect() = Unit
                override fun getResponseCode(): Int {
                    entered.countDown()
                    check(release.await(3, TimeUnit.SECONDS))
                    return 200
                }
                override fun getInputStream() = ByteArrayInputStream(artworkBytes(android.graphics.Color.RED))
            } else artworkConnection(url, android.graphics.Color.BLUE)
        }
        try {
            val activity = unifiedScreen(loader)
            awaitCondition { entered.count == 0L }
            val oldJob = ReflectionHelpers.getField<kotlinx.coroutines.Job>(activity, "images")
            activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers).getChildAt(1).performClick()
            awaitMember(activity, "kitsu:50024")
            awaitArtwork(activity, android.graphics.Color.BLUE)
            release.countDown()
            awaitCondition { oldJob.isCompleted }
            awaitArtwork(activity, android.graphics.Color.BLUE)
            assertEquals("kitsu:50024", source(activity).meta.id)
            assertNull(nextPlayer(activity))
        } finally {
            release.countDown()
        }
    }

    private fun artworkBytes(color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            bitmap.recycle()
            output.toByteArray()
        }
    }

    private fun artworkConnection(url: URL, color: Int): HttpURLConnection {
        val bytes = artworkBytes(color)
        return object : HttpURLConnection(url) {
            override fun connect() = Unit
            override fun usingProxy() = false
            override fun disconnect() = Unit
            override fun getResponseCode() = 200
            override fun getContentType() = "image/png"
            override fun getInputStream() = ByteArrayInputStream(bytes)
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun fetchedMemberEpisodeArtworkSwitchesWithRawBindingStopsAndNeverDiscoversStreams() {
        for (id in listOf("kitsu:13209", "kitsu:50024")) {
            val m = memberMeta(id, "anime")
            memberGates[id] = CompletableDeferred(m.copy(videos = m.videos.map {
                it.copy(thumbnail = "https://changing-cdn.fixture.test/$id/frame")
            }))
        }
        val calls = java.util.Collections.synchronizedList(mutableListOf<String>())
        val loader = ArchiveThumbnailLoader({ uri, live ->
            assertTrue(live())
            calls.add(uri.toString())
            artworkConnection(uri.toURL(), if (uri.path.contains("13209")) android.graphics.Color.RED else android.graphics.Color.BLUE)
        }, { error("No legacy artwork supplied by fixture") })
        val activity = unifiedScreen(loader)
        fun still() = episode(activity, 0).findViewById<android.widget.ImageView>(R.id.animeEpisodeStill)
        awaitCondition { (still().drawable as? BitmapDrawable)?.bitmap?.getPixel(0, 0) == android.graphics.Color.RED }
        val selector = activity.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
        selector.getChildAt(1).performClick()
        awaitMember(activity, "kitsu:50024")
        awaitCondition { (still().drawable as? BitmapDrawable)?.bitmap?.getPixel(0, 0) == android.graphics.Color.BLUE }
        assertEquals("kitsu:50024:2", adapter(activity).videos().single().id)
        val controller = controllers.last()
        controller.pause().stop()
        assertFalse(still().drawable is BitmapDrawable)
        controller.start().resume()
        layout(activity)
        awaitCondition { (still().drawable as? BitmapDrawable)?.bitmap?.getPixel(0, 0) == android.graphics.Color.BLUE }
        assertEquals(2, calls.size) // restart uses admitted, policy-aware shared cache
        assertTrue(activity.httpPaths.none { it.startsWith("/stream/") })
        assertNull(nextPlayer(activity))
        assertNoAnimeSessions()
    }

    private fun awaitArtwork(activity: AnimeDetailsActivity, color: Int) {
        awaitCondition {
            listOf(R.id.animePoster, R.id.animeBackdrop).all { id ->
                val image = activity.findViewById<android.widget.ImageView>(id)
                image.visibility == View.VISIBLE && (image.drawable as? BitmapDrawable)?.bitmap?.getPixel(0, 0) == color
            }
        }
    }

    private fun unifiedScreen(
        loader: ArchiveThumbnailLoader? = null,
        memberLabels: List<String> = listOf("Black Clover", "Black Clover 2nd Season", "Provider continuation"),
    ): UnifiedFixtureActivity {
        val intent = AnimeDetailsActivity.intent(
            RuntimeEnvironment.getApplication(), NAMESPACE, "anime", "kitsu:13209",
            "catalog", "anime", members = listOf(
                StremioCatalogItem("kitsu:13209", "anime", memberLabels[0], "2017"),
                StremioCatalogItem("kitsu:50024", "anime", memberLabels[1], "2026"),
                StremioCatalogItem("kitsu:60000", "anime", memberLabels[2], "2028"),
            ),
        )
        val controller = Robolectric.buildActivity(UnifiedFixtureActivity::class.java, intent)
        if (loader != null) ReflectionHelpers.setField(controller.get(), "thumbnailLoader\$delegate", lazy { loader })
        controller.setup().visible().windowFocusChanged(true)
        controllers += controller
        val activity = controller.get()
        awaitMember(activity, "kitsu:13209")
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        return activity
    }

    private fun fixtureMeta(change: (org.json.JSONObject) -> Unit) {
        val json = org.json.JSONObject(META)
        change(json.getJSONObject("meta"))
        fixtureMetadata = json.toString()
    }

    private fun awaitMember(activity: AnimeDetailsActivity, id: String) {
        awaitCondition { sourceOrNull(activity)?.meta?.id == id }
        layout(activity)
        assertEquals(id, source(activity).meta.id)
    }

    private fun awaitCondition(drainMainQueue: Boolean = true, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (!condition() && System.nanoTime() < deadline) {
            if (drainMainQueue) shadowOf(Looper.getMainLooper()).idle()
            else shadowOf(Looper.getMainLooper()).runOneTask()
            Thread.sleep(1)
        }
        assertTrue("Expected fixture completion before deadline", condition())
    }

    private fun sendNativeKey(code: Int) {
        val sent = java.util.concurrent.CompletableFuture.runAsync {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code)
        }
        awaitCondition { sent.isDone }
        sent.get()
    }

    class UnifiedFixtureActivity : AnimeDetailsActivity() {
        val memberCalls = mutableListOf<String>()
        val httpPaths = mutableListOf<String>()
        override fun installedAddons() = listOf(ADDON.copy(idPrefixes = listOf("kitsu:")))
        override fun createClient() = StremioClient({ listOf("93.184.216.34") }) { url ->
            httpPaths += url.path
            JsonConnection(url, MANIFEST.replace("provider:", "kitsu:"), 200)
        }
        override suspend fun fetchMemberMeta(
            addon: StremioAddon, manifest: StremioManifest, type: String, id: String,
        ): StremioMeta {
            memberCalls += id
            // Deliberately ignores cancellation, so the real screen's guard must reject late data.
            return memberGates[id]?.let { gate ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { gate.await() }
            } ?: memberMeta(id, type)
        }
    }

    private fun screenAsController(
        intent: Intent = technicalIntent(),
        requireBinding: Boolean = true,
        expectFailure: Boolean = false,
    ): ActivityController<FixtureActivity> {
        val controller = Robolectric.buildActivity(FixtureActivity::class.java, intent)
            .setup().visible().windowFocusChanged(true)
        controllers += controller
        awaitLoaded(controller.get(), requireBinding, expectFailure)
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        return controller
    }

    private fun screen(
        intent: Intent = technicalIntent(),
        requireBinding: Boolean = true,
        expectFailure: Boolean = false,
    ): FixtureActivity = screenAsController(intent, requireBinding, expectFailure).get()

    private fun awaitLoaded(
        activity: FixtureActivity, requireBinding: Boolean, expectFailure: Boolean = false,
    ) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (activity.findViewById<View>(R.id.animeBody).visibility != View.VISIBLE &&
            activity.findViewById<View>(R.id.animeRetry).visibility != View.VISIBLE &&
            System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        assertEquals(if (expectFailure) View.GONE else View.VISIBLE,
            activity.findViewById<View>(R.id.animeBody).visibility)
        if (expectFailure) {
            assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.animeRetry).visibility)
            assertNull(sourceOrNull(activity))
        } else if (requireBinding) assertNotNull(sourceOrNull(activity)) else assertNull(sourceOrNull(activity))
        layout(activity)
    }

    private fun awaitPendingCleared(activity: FixtureActivity) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (ReflectionHelpers.getField<Any?>(activity, "pending") != null &&
            System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        assertNull(ReflectionHelpers.getField<Any?>(activity, "pending"))
    }

    private fun technicalIntent(): Intent = AnimeDetailsActivity.intent(
        RuntimeEnvironment.getApplication(), NAMESPACE, "anime", "provider:1",
        "catalog", "anime", "applied query", "Action",
    )

    private fun metadataOnlyIntent(): Intent = AnimeDetailsActivity.intent(
        RuntimeEnvironment.getApplication(), NAMESPACE, "anime", "provider:1",
    )

    private fun episodes(activity: AnimeDetailsActivity): RecyclerView = activity.findViewById(R.id.animeEpisodes)
    private fun adapter(activity: AnimeDetailsActivity) = episodes(activity).adapter as AnimeEpisodeAdapter
    private fun sourceOrNull(activity: AnimeDetailsActivity) =
        ReflectionHelpers.getField<AnimeSourceBinding?>(activity, "source")
    private fun source(activity: AnimeDetailsActivity): AnimeSourceBinding = requireNotNull(sourceOrNull(activity))
    private fun picker(activity: AnimeDetailsActivity): com.beswatch.app.ui.tmdb.StremioSourcePickerDialog? =
        ReflectionHelpers.getField(activity, "picker")
    private fun nextPlayer(activity: AnimeDetailsActivity): Intent? = shadowOf(activity).nextStartedActivity?.takeIf {
        it.component?.className == ArchivePlayerActivity::class.java.name
    }

    private fun assertNoAnimeSessions() {
        val sessions = ReflectionHelpers.getField<Map<String, PlaybackSession>>(
            PlaybackSessionStore, "sessions",
        )
        assertTrue(sessions.values.none { it.kind == PlaybackSessionKind.ANIME })
    }

    private fun select(activity: AnimeDetailsActivity, video: StremioMetaVideo) {
        ReflectionHelpers.callInstanceMethod<Unit>(
            activity, "selectEpisode", ClassParameter.from(StremioMetaVideo::class.java, video),
        )
    }

    private fun episode(activity: AnimeDetailsActivity, position: Int): View {
        episodes(activity).scrollToPosition(position)
        layout(activity)
        return requireNotNull(episodes(activity).findViewHolderForAdapterPosition(position)).itemView
    }

    private fun layout(activity: AnimeDetailsActivity) {
        val decor = activity.window.decorView
        fun traversal() {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, 960, 540)
        }
        traversal()
        // ViewRootImpl cancels a draw when a pre-draw listener requests a geometry change.
        // Honour that real request once, never force a subtree or blindly repeat layout.
        if (decor.viewTreeObserver.dispatchOnPreDraw()) {
            assertTrue("Cancelled summary draw must schedule an actual traversal", decor.isLayoutRequested)
            traversal()
            assertFalse("Summary measurement must settle in one requested traversal",
                decor.viewTreeObserver.dispatchOnPreDraw())
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    enum class Actor { OWNER, SINGLE, MULTIPLE }

    class FixtureActivity(
        defaultActor: Actor = Actor.OWNER,
        defaultGate: CompletableDeferred<StremioDiscovery>? = null,
    ) : AnimeDetailsActivity() {
        var discoveries = 0
            private set
        val httpPaths = mutableListOf<String>()
        private val actor: Actor = nextFixture?.actor ?: defaultActor
        private val gate: CompletableDeferred<StremioDiscovery>? = nextFixture?.gate ?: defaultGate

        override fun installedAddons(): List<StremioAddon> = listOf(ADDON)

        override fun createClient() = StremioClient({ listOf("93.184.216.34") }) { url ->
            httpPaths += url.path
            JsonConnection(url, when {
                url.path.endsWith("/manifest.json") -> MANIFEST
                url.path.startsWith("/meta/") -> fixtureMetadata
                else -> null
            }, httpStatus(url))
        }

        private fun httpStatus(url: URL) = when {
            url.path.endsWith("/manifest.json") || url.path.startsWith("/meta/") -> 200
            else -> 404
        }

        override fun createSelectionController(): AnimeEpisodeSelectionController {
            val owner = AnimePlaybackOwner(AnimeOwnerAuthorization(NAMESPACE, setOf("media.fixture.test")))
            return AnimeEpisodeSelectionController(
                ownerProvider = { if (actor == Actor.OWNER) null else owner },
                ioDispatcher = Dispatchers.Unconfined,
                discover = { _, _ ->
                    discoveries++
                    gate?.await() ?: StremioDiscovery(emptyList(), emptyList(), 1)
                },
                candidates = { identity, _, _ -> when (actor) {
                    Actor.OWNER -> AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED)
                    Actor.SINGLE -> AnimeCandidateDecision.Single(candidate("one", identity))
                    Actor.MULTIPLE -> AnimeCandidateDecision.Multiple(listOf(
                        candidate("one", identity), candidate("two", identity),
                    ))
                } },
            )
        }
    }

    private class JsonConnection(url: URL, private val body: String?, private val status: Int) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun setRequestProperty(key: String?, value: String?) = Unit
        override fun getResponseCode() = status
        override fun getInputStream() = ByteArrayInputStream((body ?: "{}").toByteArray())
    }

    private companion object {
        const val NAMESPACE = "https://provider.fixture.test"
        var nextFixture: FixtureActivity? = null
        val memberGates = mutableMapOf<String, CompletableDeferred<StremioMeta>>()
        val memberArtwork = mutableMapOf<String, Pair<String?, String?>>()
        fun memberMeta(id: String, type: String) = StremioMeta(
            id, type, "Provider $id", description = "Description", genres = listOf("Action"),
            releaseInfo = "2026", imdbRating = "8.0",
            poster = memberArtwork[id]?.first, background = memberArtwork[id]?.second,
            videos = listOf(StremioMetaVideo("$id:2", "Provider episode", 7, 2, null, null)),
        )

        fun candidate(id: String, identity: AnimeEpisodeIdentity) = PlaybackCandidate(
            candidateId = id, sourceKey = "fixture", tmdbKey = "",
            pageUrl = "https://media.fixture.test/$id.mp4",
            playerPageUrl = "https://media.fixture.test/$id.mp4",
            resolverId = PlaybackSessionValidator.ANIME_RESOLVER_ID,
            authorization = PlaybackAuthorization.GRANTED,
            allowedHosts = setOf("media.fixture.test"),
            kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(identity),
        )

        val ADDON = StremioAddon(
            NAMESPACE, "provider.fixture", "Provider", "1", listOf("anime"),
            listOf("meta", "catalog", "stream"), listOf("provider:"),
        )
        const val MANIFEST = """{"id":"provider.fixture","name":"Provider","version":"1",
            "types":["anime"],"idPrefixes":["provider:"],"resources":["meta","catalog","stream"],
            "catalogs":[{"id":"catalog","type":"anime","name":"Catalog","extra":[
            {"name":"search"},{"name":"genre","options":["Action"]}]}]}"""
        const val META = """{"meta":{"id":"provider:1","type":"anime","name":"Anime",
            "releaseInfo":"2024","runtime":"24m","description":"Real fixture description",
            "videos":[{"id":"provider:1:1","title":"First","season":1,"episode":1},
            {"id":"provider:1:2","title":"Second","season":1,"episode":2}]}}"""
        var fixtureMetadata = META
    }
}
