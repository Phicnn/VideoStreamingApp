package com.yourname.app.ui.catalog

import android.graphics.Bitmap
import android.os.Looper
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.catalog.ContentProvider
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.data.catalog.HomeSource
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.HomeSources
import com.yourname.app.data.catalog.SourceContentIdentity
import com.yourname.app.data.playability.PlayabilityCoordinator
import com.yourname.app.data.playability.PlayabilityEvidence
import com.yourname.app.data.playability.PlayabilityEvidenceStore
import com.yourname.app.data.playability.PlayabilityKey
import com.yourname.app.data.playability.PlayabilityPersister
import com.yourname.app.data.playability.PlayabilityRecord
import com.yourname.app.data.playability.PlayabilityState
import com.yourname.app.data.playability.PlayabilityStore
import com.yourname.app.data.playability.PlayabilityTtl
import com.yourname.app.data.playability.VerificationMeasurement
import com.yourname.app.ui.SourceResultsActivity
import com.yourname.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class HomeSourceShelvesPlayabilityTest {
    @Before fun reset() = PlayabilityFixture.reset()

    @Test fun cachedCardTimingWaitsForVisibleAttachedCardPreDraw() {
        val source = source("one")
        val items = listOf(item("a", "Alpha"))
        PlayabilityFixture.sources = listOf(source)
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.seedFresh(source, items[0])
        PlayabilityFixture.loadGate = CompletableDeferred()
        val controller = screen()
        val activity = controller.get()
        shelf(activity).visibility = View.INVISIBLE
        PlayabilityFixture.loadGate!!.complete(Unit); layout(activity)
        val before = summaries(activity).single()
        assertEquals(1, before.publishedCards)
        assertEquals(1, before.count(VerificationMeasurement.Outcome.CACHE_VERIFIED))
        assertNull("adapter submission is not a visible frame", before.firstNonemptyRailPreDrawMillis)
        PlayabilityFixture.elapsed = 175
        shelf(activity).visibility = View.VISIBLE; layout(activity)
        rail(activity).viewTreeObserver.dispatchOnPreDraw()
        val observed = summaries(activity).single()
        assertEquals(75L, observed.firstNonemptyRailPreDrawMillis)
        assertEquals(0L, observed.totalMillis)
        assertEquals(rail(activity).adapter!!.itemCount, observed.publishedCards)
        PlayabilityFixture.elapsed = 300
        rail(activity).viewTreeObserver.dispatchOnPreDraw()
        assertEquals(observed, summaries(activity).single())
        assertTrue(PlayabilityFixture.calls.isEmpty())
        controller.pause().stop().destroy()
    }

    @Test fun deadlineSummaryReconcilesCacheActiveAndQueuedWithPublishedCards() {
        val source = source("archive", HomeProvider.ARCHIVE)
        val items = (1..6).map { archiveItem("film_$it") }
        PlayabilityFixture.sources = listOf(source)
        PlayabilityFixture.contents = mapOf("archive" to items)
        PlayabilityFixture.seedFresh(source, items[0])
        PlayabilityFixture.gate = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        val summary = summaries(activity).single()
        assertEquals(VerificationMeasurement.End.DEADLINE, summary.end)
        assertEquals(6, summary.outcomes.size)
        assertEquals(1, summary.count(VerificationMeasurement.Outcome.CACHE_VERIFIED))
        assertEquals(2, summary.count(VerificationMeasurement.Outcome.ACTIVE_DEADLINE))
        assertEquals(3, summary.count(VerificationMeasurement.Outcome.QUEUED_DEADLINE))
        assertEquals(0, summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
        assertEquals(rail(activity).adapter!!.itemCount, summary.publishedCards)
        controller.pause().stop().destroy()
    }

    @Test fun stoppedPassHasCancellationSummaryAndCannotObserveALaterFrame() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to (1..6).map { item("id$it", "Title $it") })
        PlayabilityFixture.gate = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        controller.pause().stop()
        rail(activity).viewTreeObserver.dispatchOnPreDraw()
        val summary = summaries(activity).single()
        assertEquals(VerificationMeasurement.End.CANCELLED, summary.end)
        assertEquals(2, summary.count(VerificationMeasurement.Outcome.ACTIVE_CANCELLED))
        assertEquals(4, summary.count(VerificationMeasurement.Outcome.QUEUED_CANCELLED))
        assertNull(summary.firstNonemptyRailPreDrawMillis)
        controller.destroy()
    }

    @Test fun m3uFullWindowDeadlinePublishesPartialCardsAndRequiresExplicitContinuation() {
        val source = source("one")
        val ceiling = HomeSources.MAX_SHELF_ITEMS
        val items = (0 until ceiling).map { item("id$it", "Title $it") }
        PlayabilityFixture.sources = listOf(source)
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.seedFresh(source, items[0])
        PlayabilityFixture.gate = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        assertTrue(rail(activity).findViewHolderForAdapterPosition(0)!!.itemView.requestFocus()); layout(activity)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        val summary = summaries(activity).single()
        assertEquals(VerificationMeasurement.End.DEADLINE, summary.end)
        assertEquals(ceiling, summary.windowSize)
        assertEquals(1, summary.count(VerificationMeasurement.Outcome.CACHE_VERIFIED))
        assertEquals(2, summary.count(VerificationMeasurement.Outcome.ACTIVE_DEADLINE))
        assertEquals(ceiling - 3, summary.count(VerificationMeasurement.Outcome.QUEUED_DEADLINE))
        assertEquals(0, summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
        assertEquals(1, summary.publishedCards)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals("Title 0", rail(activity).findFocus()!!.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertEquals(incompleteText(activity, 1), status(activity))
        assertFalse("the safety ceiling is not a displayed-card claim", status(activity).contains(ceiling.toString()))
        assertEquals(View.VISIBLE, retry(activity).visibility)
        val showAll = shelf(activity).getChildAt(4)
        assertEquals(View.VISIBLE, showAll.visibility)
        val calls = PlayabilityFixture.calls.toList()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(20)); layout(activity)
        assertEquals("deadline must not create a background retry loop", calls, PlayabilityFixture.calls)
        assertEquals(1, PlayabilityFixture.loads.size)
        retry(activity).performClick(); layout(activity)
        assertEquals(2, PlayabilityFixture.loads.size)
        assertEquals(4, PlayabilityFixture.calls.size)
        assertFalse("fresh prefix is reused", PlayabilityFixture.calls.contains("id0"))
        assertEquals(1, rail(activity).adapter!!.itemCount)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        showAll.performClick(); layout(activity)
        assertEquals(SourceResultsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        controller.pause().stop().destroy()
    }

    @Test fun manualRetryMovesFourFailedHeadEntriesBehindPreviouslyUntestedRows() {
        PlayabilityFixture.freshInstances = true
        val items = (0 until 10).map { item("id$it", "Title $it") }
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.failing = (0 until 4).map { "id$it" }.toSet()
        val screen = screen(); val activity = screen.get()
        assertEquals(listOf("id0", "id1", "id2", "id3"), PlayabilityFixture.calls)
        assertEquals(4, summaries(activity).single().count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
        assertEquals(6, summaries(activity).single().count(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(20)); layout(activity)
        assertEquals(4, PlayabilityFixture.calls.size)
        retry(activity).performClick(); layout(activity)
        assertEquals(2, PlayabilityFixture.loads.size)
        assertEquals((4 until 10).map { "id$it" } + (0 until 4).map { "id$it" }, PlayabilityFixture.calls.drop(4))
        assertEquals(6, rail(activity).adapter!!.itemCount)
        assertEquals(healthText(activity, countText(activity, 6)), status(activity))
        assertEquals(4, summaries(activity).single().count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
        assertEquals(6, summaries(activity).single().count(VerificationMeasurement.Outcome.NEW_VERIFIED))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(20)); layout(activity)
        assertEquals(14, PlayabilityFixture.calls.size)
        screen.pause().stop().destroy()
    }

    @Test fun manualRetryMovesDeadlineInterruptedHeadBehindUntestedRowsWithoutRotatingCards() {
        PlayabilityFixture.freshInstances = true
        val source = source("one")
        val items = (0 until 6).map { item("id$it", "Title $it") }
        PlayabilityFixture.sources = listOf(source)
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.seedFresh(source, items[5])
        PlayabilityFixture.gates["id0"] = CompletableDeferred()
        PlayabilityFixture.gates["id1"] = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        assertEquals(1, rail(activity).adapter!!.itemCount)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        assertEquals(listOf("id0", "id1"), PlayabilityFixture.calls)
        assertEquals(2, summaries(activity).single().count(VerificationMeasurement.Outcome.ACTIVE_DEADLINE))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(20)); layout(activity)
        assertEquals(2, PlayabilityFixture.calls.size)
        retry(activity).performClick(); layout(activity)
        assertEquals(listOf("id0", "id1", "id2", "id3", "id4", "id0", "id1"), PlayabilityFixture.calls)
        assertEquals(4, rail(activity).adapter!!.itemCount)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        val summary = summaries(activity).single()
        assertEquals(VerificationMeasurement.Outcome.ACTIVE_DEADLINE, summary.outcomes[0])
        assertEquals(VerificationMeasurement.Outcome.ACTIVE_DEADLINE, summary.outcomes[1])
        for (index in 2..4) assertEquals(VerificationMeasurement.Outcome.NEW_VERIFIED, summary.outcomes[index])
        assertEquals(VerificationMeasurement.Outcome.CACHE_VERIFIED, summary.outcomes[5])
        val titles = (0 until 4).map { index ->
            rail(activity).scrollToPosition(index); layout(activity)
            rail(activity).findViewHolderForAdapterPosition(index)!!.itemView.findViewById<TextView>(R.id.myListTitle).text.toString()
        }
        assertEquals((2..5).map { "Title $it" }, titles)
        assertEquals(2, PlayabilityFixture.loads.size)
        screen.pause().stop().destroy()
    }

    @Test fun changedSignedOrReorderedWindowResetsExplicitRetryScheduling() {
        for (change in listOf("metadata", "signed-url", "order", "size", "poster")) {
            PlayabilityFixture.reset()
            PlayabilityFixture.freshInstances = true
            val items = (0 until 8).map { item("id$it", "Title $it") }
            PlayabilityFixture.sources = listOf(source("one"))
            PlayabilityFixture.contents = mapOf("one" to items)
            PlayabilityFixture.failing = (0 until 4).map { "id$it" }.toSet()
            val screen = screen(); val activity = screen.get()
            assertEquals(listOf("id0", "id1", "id2", "id3"), PlayabilityFixture.calls)
            val changed = when (change) {
                "metadata" -> items.dropLast(1) + items.last().copy(title = "Updated")
                "signed-url" -> items.dropLast(1) + items.last().copy(playbackUrl = items.last().playbackUrl + "?signature=new")
                // Keep cursor 4 in range: dropping only the tail must still reset to canonical index 0.
                "size" -> items.dropLast(1)
                "poster" -> items.dropLast(1) + items.last().copy(poster = "https://images.example.org/updated.jpg")
                else -> items.drop(4) + items.take(4)
            }
            PlayabilityFixture.contents = mapOf("one" to changed)
            retry(activity).performClick(); layout(activity)
            // Known failures no longer abort a re-pass, so the changed window is probed to completion.
            assertEquals(change, changed.map { it.id }, PlayabilityFixture.calls.drop(4))
            assertEquals(change, 0, summaries(activity).single().probeStart)
            assertEquals(change, 0, summaries(activity).single().firstProbe)
            assertEquals(change, if (change == "size") 3 else 4, rail(activity).adapter!!.itemCount)
            screen.pause().stop().destroy()
        }
    }

    @Test fun revisionAndRemovalResetRetryContinuationToTheCanonicalStart() {
        val source = source("one")
        PlayabilityFixture.sources = listOf(source)
        PlayabilityFixture.contents = mapOf("one" to (0 until 8).map { item("id$it", "Title $it") })
        PlayabilityFixture.failing = (0 until 4).map { "id$it" }.toSet()
        val screen = screen(); val activity = screen.get()
        val firstFour = (0..3).map { "id$it" }
        assertEquals(firstFour, PlayabilityFixture.calls)
        PlayabilityFixture.sources = listOf(source.copy(revision = 1))
        sourceShelves(activity).resume(); layout(activity)
        // Canonical restart from zero; known failures do not abort, so the remaining rows verify too.
        assertEquals((0..7).map { "id$it" }, PlayabilityFixture.calls.drop(4))
        PlayabilityFixture.sources = emptyList()
        sourceShelves(activity).resume(); layout(activity)
        PlayabilityFixture.sources = listOf(source.copy(revision = 1))
        sourceShelves(activity).resume(); layout(activity)
        assertEquals(firstFour, PlayabilityFixture.calls.drop(12))
        assertEquals(3, PlayabilityFixture.loads.size)
        screen.pause().stop().destroy()
    }

    /** Save at cursor 8 after two bounded passes; all metadata loads rebuild identities. */
    private fun savedRetryProgress(): Bundle {
        PlayabilityFixture.reset()
        PlayabilityFixture.freshInstances = true
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to (0 until 16).map { item("id$it", "Title $it") })
        PlayabilityFixture.failing = (0 until 16).map { "id$it" }.toSet()
        val screen = screen(); val activity = screen.get()
        retry(activity).performClick(); layout(activity)
        val state = Bundle()
        screen.pause().saveInstanceState(state).stop().destroy()
        assertEquals(8, continuation(state).getInt("next"))
        return state
    }
    private fun continuation(state: Bundle): Bundle {
        val records = state.getBundle("home.sources.continuations")!!
        return records.getBundle(records.keySet().single())!!
    }
    private fun recreated(state: Bundle) = Robolectric.buildActivity(PlayabilityFixture::class.java)
        .create(state).start().resume().visible().also { layout(it.get()) }

    @Test fun recreationKeepsManualAnchorWhileInitialPassStaysCanonicalAndSavesOnlyHashes() {
        val state = savedRetryProgress()
        val records = state.getBundle("home.sources.continuations")!!
        assertEquals(1, records.size())
        assertTrue(records.keySet().single().matches(Regex("[0-9a-f]{64}")))
        val descriptor = continuation(state)
        assertEquals(setOf("version", "provider", "revision", "next", "window"), descriptor.keySet())
        assertEquals("M3U", descriptor.getString("provider"))
        assertTrue(descriptor.getString("window")!!.matches(Regex("[0-9a-f]{64}")))
        assertFalse(descriptor.toString().contains("https://"))
        assertFalse(descriptor.toString().contains("Title"))
        val screen = recreated(state); val activity = screen.get()
        assertEquals(0, summaries(activity).single().probeStart)
        assertEquals(0, summaries(activity).single().firstProbe)
        val afterInitial = Bundle(); sourceShelves(activity).save(afterInitial)
        assertEquals("canonical probing must not overwrite the saved manual anchor", 8, continuation(afterInitial).getInt("next"))
        val beforeRetry = PlayabilityFixture.calls.size
        retry(activity).performClick(); layout(activity)
        assertEquals(8, summaries(activity).single().probeStart)
        assertEquals("id8", PlayabilityFixture.calls[beforeRetry])
        val consumed = Bundle(); sourceShelves(activity).save(consumed)
        assertEquals("manual Retry resumes ordinary progress tracking", 0, continuation(consumed).getInt("next"))
        assertEquals("a later save must not alias the earlier descriptor", 8, continuation(state).getInt("next"))
        screen.pause().stop().destroy()
    }

    @Test fun recreationDiscardsProgressForChangedWindowRevisionOrProvider() {
        for (change in listOf("title", "url", "order", "size", "null-poster", "revision", "provider")) {
            val state = savedRetryProgress()
            val original = PlayabilityFixture.contents.getValue("one")
            PlayabilityFixture.contents = mapOf("one" to when (change) {
                "title" -> original.dropLast(1) + original.last().copy(title = "Changed")
                "url" -> original.dropLast(1) + original.last().copy(playbackUrl = original.last().playbackUrl + "?signature=changed")
                "order" -> original.dropLast(2) + original.takeLast(2).reversed()
                "size" -> original.dropLast(1)
                "null-poster" -> original.dropLast(1) + original.last().copy(poster = "")
                else -> original
            })
            PlayabilityFixture.sources = listOf(when (change) {
                "revision" -> source("one").copy(revision = 1)
                // Deliberately retain the same fixture window to isolate provider binding from size.
                "provider" -> source("one", HomeProvider.HLS)
                else -> source("one")
            })
            val screen = recreated(state); val activity = screen.get()
            val snapshot = Bundle(); sourceShelves(activity).save(snapshot)
            val expected = if (change == "provider") 4 else 12
            assertEquals(change, expected, continuation(snapshot).getInt("next"))
            val beforeRetry = PlayabilityFixture.calls.size
            retry(activity).performClick(); layout(activity)
            assertEquals(change, expected, summaries(activity).single().probeStart)
            assertEquals(change, "id$expected", PlayabilityFixture.calls[beforeRetry])
            screen.pause().stop().destroy()
        }
    }

    @Test fun malformedSavedContinuationIsIgnoredWithoutFreezingCanonicalProgress() {
        for (bad in listOf("index-type", "index-range", "fingerprint", "provider-type")) {
            val state = savedRetryProgress()
            val descriptor = continuation(state)
            when (bad) {
                "index-type" -> descriptor.putString("next", "8")
                "index-range" -> descriptor.putInt("next", 16) // Globally bounded, outside this window.
                "fingerprint" -> descriptor.putString("window", "0".repeat(64))
                else -> descriptor.putInt("provider", 1)
            }
            val screen = recreated(state); val activity = screen.get()
            val snapshot = Bundle(); sourceShelves(activity).save(snapshot)
            assertEquals(bad, 12, continuation(snapshot).getInt("next"))
            screen.pause().stop().destroy()
        }
    }

    @Test fun savedContinuationCannotBeOverwrittenByLaterOldActivityProbesOrCancellation() {
        PlayabilityFixture.freshInstances = true
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to (0 until 16).map { item("id$it", "Title $it") })
        PlayabilityFixture.failing = (0 until 16).map { "id$it" }.toSet()
        val first = screen(); val activity = first.get()
        val four = CompletableDeferred<Unit>(); val five = CompletableDeferred<Unit>()
        PlayabilityFixture.gates["id4"] = four; PlayabilityFixture.gates["id5"] = five
        retry(activity).performClick(); layout(activity)
        val state = Bundle(); first.pause().saveInstanceState(state)
        assertEquals(6, continuation(state).getInt("next"))
        // AppCompat lowers lifecycle state on save; a resumed old activity may advance afterwards.
        first.resume()
        four.complete(Unit); layout(activity)
        val later = Bundle(); sourceShelves(activity).save(later)
        assertEquals("old activity made further real progress after its snapshot", 9, continuation(later).getInt("next"))
        assertEquals(6, continuation(state).getInt("next"))
        first.stop().destroy()
        PlayabilityFixture.gates.clear()
        val second = recreated(state); val current = second.get()
        five.complete(Unit); layout(current)
        val snapshot = Bundle(); sourceShelves(current).save(snapshot)
        assertEquals(6, continuation(snapshot).getInt("next"))
        retry(current).performClick(); layout(current)
        assertEquals(6, summaries(current).single().probeStart)
        second.pause().stop().destroy()
    }

    @Test fun hlsDeadlineLeavesUntestedEvidenceAndRetryCanFinishWithoutAutoload() {
        PlayabilityFixture.sources = listOf(source("one", HomeProvider.HLS))
        PlayabilityFixture.contents = mapOf("one" to listOf(hlsItem()))
        PlayabilityFixture.gate = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        val summary = summaries(activity).single()
        assertEquals(VerificationMeasurement.End.DEADLINE, summary.end)
        assertEquals(1, summary.count(VerificationMeasurement.Outcome.ACTIVE_DEADLINE))
        assertEquals(0, summary.count(VerificationMeasurement.Outcome.QUEUED_DEADLINE))
        assertEquals(0, summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
        assertEquals(activity.getString(R.string.home_sources_verify_timeout), status(activity))
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(View.VISIBLE, retry(activity).visibility)
        assertEquals(View.VISIBLE, shelf(activity).getChildAt(4).visibility)
        PlayabilityFixture.gate!!.complete(Unit); layout(activity)
        assertEquals(1, PlayabilityFixture.calls.size)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        retry(activity).performClick(); layout(activity)
        assertEquals(2, PlayabilityFixture.calls.size)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals(countText(activity, 1), status(activity))
        assertEquals(View.GONE, retry(activity).visibility)
        assertEquals(View.GONE, shelf(activity).getChildAt(4).visibility)
        controller.pause().stop().destroy()
    }

    @Test fun verifiedPartialM3uCardStillPlaysAfterTheDeadline() {
        val source = source("one")
        val items = listOf(item("a", "Alpha"), item("b", "Beta"), item("c", "Gamma"))
        PlayabilityFixture.sources = listOf(source)
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.seedFresh(source, items[0])
        PlayabilityFixture.gate = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        assertEquals(incompleteText(activity, 1), status(activity))
        rail(activity).findViewHolderForAdapterPosition(0)!!.itemView.performClick(); layout(activity)
        assertEquals(ArchivePlayerActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun oneM3uRateLimitDoesNotArmAWholeSourceCooldown() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to (0..3).map { item("id$it", "Title $it") })
        PlayabilityFixture.rateLimited = setOf("id0")
        val controller = screen(); val activity = controller.get()
        assertEquals(4, PlayabilityFixture.calls.size)
        assertEquals(3, rail(activity).adapter!!.itemCount)
        assertEquals(healthText(activity, countText(activity, 3)), status(activity))
        assertEquals(VerificationMeasurement.End.COMPLETED, summaries(activity).single().end)
        assertEquals(View.GONE, retry(activity).visibility)
        rail(activity).findViewHolderForAdapterPosition(0)!!.itemView.performClick(); layout(activity)
        assertNotNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun exactSafetyCeilingRendersTheActualCountWithoutFullListWording() {
        val ceiling = HomeSources.MAX_SHELF_ITEMS
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to (0 until ceiling).map { item("id$it", "Title $it") })
        val controller = screen(); val activity = controller.get()
        assertEquals(ceiling, rail(activity).adapter!!.itemCount)
        assertEquals(countText(activity, ceiling), status(activity))
        assertEquals(View.GONE, shelf(activity).getChildAt(4).visibility)
        assertEquals(ceiling, PlayabilityFixture.calls.size)
        controller.pause().stop().destroy()
    }

    private fun sourceShelves(activity: PlayabilityFixture) = activity.shelves
    private fun summaries(activity: PlayabilityFixture) = sourceShelves(activity).verificationSummaries()

    @Test fun verifyingStatusIsShownWhileProbesAreStillInFlight() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to listOf(item("a", "Alpha")))
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()

        assertEquals(activity.getString(R.string.home_sources_verifying), status(activity))
        assertNull(rail(activity).adapter)
        PlayabilityFixture.gate!!.complete(Unit); layout(activity)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals(countText(activity, 1), status(activity))
        screen.pause().stop().destroy()
    }

    @Test fun successiveVerifiedCardsKeepStatusStableThenPublishOnceAndResumeSilently() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to listOf(item("a", "Alpha"), item("b", "Beta"), item("c", "Gamma")))
        for (id in listOf("a", "b", "c")) PlayabilityFixture.gates[id] = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        val statusView = shelf(activity).getChildAt(1) as TextView
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, statusView.accessibilityLiveRegion)
        assertEquals(activity.getString(R.string.home_sources_verifying), statusView.text.toString())
        assertTrue("verifying must not show a count", statusView.text.none(Char::isDigit))
        val written = recordTextChanges(statusView)
        for ((index, id) in listOf("a", "b").withIndex()) {
            PlayabilityFixture.gates.getValue(id).complete(Unit); layout(activity)
            assertEquals(index + 1, rail(activity).adapter!!.itemCount)
            assertEquals(activity.getString(R.string.home_sources_verifying), statusView.text.toString())
            assertTrue("individual card reveals must not rewrite the live status", written.isEmpty())
        }
        PlayabilityFixture.gates.getValue("c").complete(Unit); layout(activity)
        assertEquals(3, rail(activity).adapter!!.itemCount)
        val expected = countText(activity, 3)
        assertEquals(expected, statusView.text.toString())
        assertEquals("one final text change", listOf(expected), written)
        repeat(2) { sourceShelves(activity).resume(); layout(activity) }
        assertEquals("unchanged ready status must not be rewritten on resume", listOf(expected), written)
        screen.pause().stop().destroy()
    }

    @Test fun politeIncompleteStatusDoesNotBecomeADpadFocusTarget() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to listOf(item("a", "Alpha")))
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        val statusView = shelf(activity).getChildAt(1) as TextView
        val cta = activity.findViewById<View>(R.id.catalogFeatureDetails)
        assertTrue(cta.requestFocus()); layout(activity)
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, statusView.accessibilityLiveRegion)
        assertFalse(statusView.isFocusable)
        assertFalse(statusView.isClickable)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        assertEquals(activity.getString(R.string.home_sources_verify_timeout), statusView.text.toString())
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, statusView.accessibilityLiveRegion)
        assertFalse(statusView.requestFocus())
        assertTrue(cta.hasFocus())
        assertEquals(View.VISIBLE, retry(activity).visibility)
        assertTrue(retry(activity).isFocusable)
        screen.pause().stop().destroy()
    }

    @Test fun loadErrorIsAPoliteStatusWithAnActionableRetry() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.loadFailure = IllegalStateException("fixture load failure")
        val screen = screen(); val activity = screen.get()
        val statusView = shelf(activity).getChildAt(1) as TextView
        assertEquals(activity.getString(R.string.source_health_operation_failed,
            activity.getString(R.string.source_health_unknown)), statusView.text.toString())
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, statusView.accessibilityLiveRegion)
        assertFalse(statusView.isFocusable)
        assertEquals(View.VISIBLE, retry(activity).visibility)
        assertTrue(retry(activity).requestFocus())
        screen.pause().stop().destroy()
    }

    @Test fun hiddenOrStoppedShelfDoesNotRewriteLiveStatusFromCancelledProbes() {
        for (hide in listOf(true, false)) {
            PlayabilityFixture.reset()
            PlayabilityFixture.sources = listOf(source("one"))
            PlayabilityFixture.contents = mapOf("one" to listOf(item("a", "Alpha")))
            val gate = CompletableDeferred<Unit>(); PlayabilityFixture.gate = gate
            val screen = screen(); val activity = screen.get()
            val statusView = shelf(activity).getChildAt(1) as TextView
            val written = recordTextChanges(statusView)
            if (hide) activity.findViewById<View>(R.id.catalogNavDiscover).performClick()
            else screen.pause().stop()
            gate.complete(Unit); layout(activity)
            assertTrue("cancelled probes must not update hidden/stopped live status", written.isEmpty())
            assertEquals(activity.getString(R.string.home_sources_verifying), statusView.text.toString())
            if (hide) screen.pause().stop().destroy() else screen.destroy()
        }
    }

    @Test fun m3uShelfRendersOnlyProbeVerifiedCards() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to listOf(item("a", "Alpha"), item("b", "Beta"), item("c", "Gamma")))
        PlayabilityFixture.failing = setOf("a", "c")
        val screen = screen(); val activity = screen.get()

        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals("Beta", rail(activity).findViewHolderForAdapterPosition(0)!!.itemView
            .findViewById<TextView>(R.id.myListTitle).text)
        assertEquals(healthText(activity, countText(activity, 1)), status(activity))
        // Every card candidate is probed exactly once, including the ones that fail.
        assertEquals(listOf("a", "b", "c"), PlayabilityFixture.calls)
        screen.pause().stop().destroy()
    }

    @Test fun allFailingM3uShelfShowsNonePlayableWithRetryAndNoCards() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to listOf(item("a", "Alpha"), item("b", "Beta")))
        PlayabilityFixture.failing = setOf("a", "b")
        val screen = screen(); val activity = screen.get()

        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(View.GONE, rail(activity).visibility)
        assertEquals(healthText(activity, activity.getString(R.string.home_sources_none_playable)), status(activity))
        assertEquals(View.VISIBLE, retry(activity).visibility)
        val before = PlayabilityFixture.calls.size
        retry(activity).performClick(); layout(activity)
        assertEquals(before * 2, PlayabilityFixture.calls.size)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(View.VISIBLE, retry(activity).visibility)
        screen.pause().stop().destroy()
    }

    @Test fun hlsSingleItemIsGatedBothWays() {
        PlayabilityFixture.sources = listOf(source("live", HomeProvider.HLS))
        PlayabilityFixture.contents = mapOf("live" to listOf(hlsItem()))
        var screen = screen(); var activity = screen.get()
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals(countText(activity, 1), status(activity))
        screen.pause().stop().destroy()

        PlayabilityFixture.reset()
        PlayabilityFixture.sources = listOf(source("live", HomeProvider.HLS))
        PlayabilityFixture.contents = mapOf("live" to listOf(hlsItem()))
        PlayabilityFixture.failing = setOf("live")
        screen = screen(); activity = screen.get()
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(healthText(activity, activity.getString(R.string.home_sources_none_playable)), status(activity))
        assertEquals(View.VISIBLE, retry(activity).visibility)
        screen.pause().stop().destroy()
    }

    @Test fun freshCardsRenderImmediatelyAndThePendingCardAppends() {
        val homeSource = source("one")
        val items = listOf(item("a", "Alpha"), item("b", "Beta"), item("c", "Gamma"))
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.seedFresh(homeSource, items[0], items[1])
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()

        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertEquals(activity.getString(R.string.home_sources_verifying), status(activity))
        assertEquals(listOf("c"), PlayabilityFixture.calls)
        PlayabilityFixture.gate!!.complete(Unit); layout(activity)
        assertEquals(3, rail(activity).adapter!!.itemCount)
        assertEquals(listOf("Alpha", "Beta", "Gamma"), (0 until 3).map {
            rail(activity).findViewHolderForAdapterPosition(it)!!.itemView.findViewById<TextView>(R.id.myListTitle).text.toString()
        })
        assertEquals(countText(activity, 3), status(activity))
        screen.pause().stop().destroy()
    }

    @Test fun aVerifiedCardIsPlayableWhileTheProgressivePassIsStillVerifying() {
        val homeSource = source("one")
        val items = listOf(item("a", "Alpha"), item("b", "Beta"))
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.seedFresh(homeSource, items[0])
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        val cards = rail(activity)

        // One verified card is already visible while "Beta" is still being probed.
        assertEquals(1, cards.adapter!!.itemCount)
        assertEquals(activity.getString(R.string.home_sources_verifying), status(activity))
        assertEquals(listOf("b"), PlayabilityFixture.calls)
        val card = cards.findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue("the rail must not be busy while the load has finished", card.isEnabled)
        card.performClick(); layout(activity)
        val started = shadowOf(activity).nextStartedActivity
        assertNotNull("a verified card must start playback during the pass", started)
        assertEquals(ArchivePlayerActivity::class.java.name, started.component?.className)
        screen.pause().stop().destroy()
    }

    @Test fun fourConsecutiveFailuresReportUntestedRemainderWithExplicitContinuation() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to (0 until 6).map { item("id$it", "Title $it") })
        PlayabilityFixture.failing = (0 until 6).map { "id$it" }.toSet()
        val screen = screen(); val activity = screen.get()

        assertEquals(PlayabilityCoordinator.ABORT_AFTER_FAILURES, PlayabilityFixture.calls.size)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(View.GONE, rail(activity).visibility)
        assertEquals(healthText(activity), status(activity))
        assertTrue(status(activity).contains("4 içeriğin doğrulaması başarısız"))
        assertTrue(status(activity).contains("2 içerik henüz kontrol edilmedi"))
        assertFalse(status(activity).contains(activity.getString(R.string.home_sources_verify_timeout)))
        assertEquals(View.VISIBLE, retry(activity).visibility)
        assertEquals(View.VISIBLE, shelf(activity).getChildAt(4).visibility)
        assertEquals(4, summaries(activity).single().count(VerificationMeasurement.Outcome.COMPLETED_FAILURE))
        assertEquals(2, summaries(activity).single().count(VerificationMeasurement.Outcome.QUEUED_EARLY_ABORT))
        screen.pause().stop().destroy()
    }

    @Test fun sixDeadThenOneGoodVerifiesAndPublishesOnOneRetry() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.freshInstances = true
        PlayabilityFixture.contents = mapOf("one" to (0 until 7).map { item("id$it", "Title $it") })
        PlayabilityFixture.failing = (0..5).map { "id$it" }.toSet()
        PlayabilityFixture.gates["id6"] = CompletableDeferred()
        val screen = screen(); val activity = screen.get()

        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertEquals(1, PlayabilityFixture.loads.size)
        val firstCalls = PlayabilityFixture.calls.size
        layout(activity)
        retry(activity).performClick(); layout(activity)
        PlayabilityFixture.gates.getValue("id6").complete(Unit); layout(activity)

        val retryCalls = PlayabilityFixture.calls.drop(firstCalls)
        assertTrue("the retry must continue past the already-probed prefix",
            retryCalls.isNotEmpty() && retryCalls.first() != "id0")
        assertEquals(2, PlayabilityFixture.loads.size)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        val summary = summaries(activity).single()
        assertEquals(1, summary.count(VerificationMeasurement.Outcome.NEW_VERIFIED))
        assertEquals(1, summary.publishedCards)
        assertEquals(healthText(activity, countText(activity, 1)), status(activity))
        screen.pause().stop().destroy()
    }

    @Test fun deadOnlyShelfStillAbortsOnFirstPassAndDoesNotSpin() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.freshInstances = true
        PlayabilityFixture.contents = mapOf("one" to (0 until 12).map { item("id$it", "Title $it") })
        PlayabilityFixture.failing = (0 until 12).map { "id$it" }.toSet()
        val screen = screen(); val activity = screen.get()

        val summary = summaries(activity).single()
        assertEquals(VerificationMeasurement.End.EARLY_ABORT, summary.end)
        assertEquals(0, summary.publishedCards)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        assertTrue(summary.count(VerificationMeasurement.Outcome.COMPLETED_FAILURE) in 4..6)
        val settled = PlayabilityFixture.calls.size
        layout(activity)
        assertEquals("no probe may start after the pass settles", settled, PlayabilityFixture.calls.size)

        retry(activity).performClick(); layout(activity)
        val afterRetry = PlayabilityFixture.calls.size
        layout(activity)
        assertEquals("the retried pass must settle without spinning", afterRetry, PlayabilityFixture.calls.size)
        screen.pause().stop().destroy()
    }

    @Test fun aFocusedCardKeepsFocusWhenAPendingCardVerifies() {
        val homeSource = source("one")
        val items = listOf(item("a", "Alpha"), item("b", "Beta"))
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("one" to items)
        PlayabilityFixture.seedFresh(homeSource, items[0])
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        val cards = rail(activity)
        val card = cards.findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.requestFocus()); layout(activity)
        assertEquals("Alpha", card.findViewById<TextView>(R.id.myListTitle).text.toString())
        PlayabilityFixture.gate!!.complete(Unit); layout(activity)
        assertEquals(2, cards.adapter!!.itemCount)
        val focused = cards.findFocus()
        assertEquals("Alpha", focused!!.findViewById<TextView>(R.id.myListTitle).text.toString())
        screen.pause().stop().destroy()
    }

    @Test fun archiveAndTilvidsShelvesRenderOnlyProbeVerifiedItems() {
        val uuids = arrayOf("11111111-1111-1111-1111-111111111111", "22222222-2222-2222-2222-222222222222")
        PlayabilityFixture.sources = listOf(source("archive", HomeProvider.ARCHIVE), source("tilvids", HomeProvider.TILVIDS))
        PlayabilityFixture.contents = mapOf(
            "archive" to listOf(archiveItem("film_one"), archiveItem("film_two")),
            "tilvids" to uuids.map { tilvidsItem(it) })
        val screen = screen(); val activity = screen.get()

        assertEquals(2, rail(activity, 0).adapter!!.itemCount)
        assertEquals(2, rail(activity, 1).adapter!!.itemCount)
        assertEquals(setOf("film_one", "film_two", uuids[0], uuids[1]), PlayabilityFixture.calls.toSet())
        assertEquals(4, PlayabilityFixture.calls.size)
        assertEquals(countText(activity, 2), status(activity))
        screen.pause().stop().destroy()
    }

    @Test fun anArchiveShelfVerifiesOnlyTheWindowAndCountsRenderedCards() {
        val homeSource = source("archive", HomeProvider.ARCHIVE)
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("archive" to (1..8).map { archiveItem("film_$it") })
        PlayabilityFixture.failing = setOf("film_2", "film_4")
        val screen = screen(); val activity = screen.get()

        // Only the first six entries are verified; two fail, so four cards and a count of four.
        assertEquals(4, rail(activity).adapter!!.itemCount)
        assertEquals(healthText(activity, countText(activity, 4)), status(activity))
        assertEquals((1..6).map { "film_$it" }.toSet(), PlayabilityFixture.calls.toSet())
        assertEquals(6, PlayabilityFixture.calls.size)
        assertEquals(listOf("archive"), PlayabilityFixture.loads)
        val showAll = shelf(activity).getChildAt(4) as android.widget.Button
        assertEquals(View.VISIBLE, showAll.visibility)
        assertNull("a verification pass must not start an Activity", shadowOf(activity).nextStartedActivity)
        screen.pause().stop().destroy()
    }

    @Test fun aVerificationPassNeverStartsAnActivity() {
        PlayabilityFixture.sources = listOf(source("archive", HomeProvider.ARCHIVE))
        PlayabilityFixture.contents = mapOf("archive" to listOf(archiveItem("film_1"), archiveItem("film_2")))
        val screen = screen(); val activity = screen.get()

        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertNull(shadowOf(activity).nextStartedActivity)
        screen.pause().stop().destroy()
    }

    @Test fun shelfFlushPointsReachThePersister() {
        val fake = FakePersister()
        PlayabilityFixture.useFakePersister(fake)
        PlayabilityFixture.sources = listOf(source("archive", HomeProvider.ARCHIVE))
        PlayabilityFixture.contents = mapOf("archive" to listOf(archiveItem("film_1")))
        val screen = screen(); val activity = screen.get()
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertTrue("resume/reconcile must flush evidence", fake.flushes >= 1)

        val beforeStop = fake.flushes
        screen.pause().stop()
        assertEquals("stop must flush the snapshot exactly once", beforeStop + 1, fake.flushes)
        screen.destroy()
    }

    @Test fun aProcessRestartReusesPersistedEvidenceWithoutProbing() {
        PlayabilityFixture.sources = listOf(source("archive", HomeProvider.ARCHIVE))
        PlayabilityFixture.contents = mapOf("archive" to listOf(archiveItem("film_1"), archiveItem("film_2")))
        val first = screen(); val activity = first.get()
        assertEquals(2, rail(activity).adapter!!.itemCount)
        assertEquals(2, PlayabilityFixture.calls.size)
        first.pause().stop()
        PlayabilityFixture.flushEvidence()
        first.destroy()
        val probes = PlayabilityFixture.calls.size

        PlayabilityFixture.restartProcess()
        val second = screen(); val recreated = second.get()
        assertEquals(2, rail(recreated).adapter!!.itemCount)
        assertEquals("restored evidence must not re-probe", probes, PlayabilityFixture.calls.size)
        second.pause().stop().destroy()
    }

    @Test fun activityRecreationReadsAndWritesNoEvidenceAgain() {
        PlayabilityFixture.sources = listOf(source("archive", HomeProvider.ARCHIVE))
        PlayabilityFixture.contents = mapOf("archive" to listOf(archiveItem("film_1"), archiveItem("film_2")))
        val first = screen(); val activity = first.get()
        assertEquals(2, rail(activity).adapter!!.itemCount)
        first.pause().stop(); first.destroy()
        PlayabilityFixture.flushEvidence()
        val reads = PlayabilityFixture.persister!!.hydrateReads
        val writes = PlayabilityFixture.evidenceWrites
        val probes = PlayabilityFixture.calls.size

        val second = screen(); val recreated = second.get()
        assertEquals(2, rail(recreated).adapter!!.itemCount)
        assertEquals("recreation must not hydrate again", reads, PlayabilityFixture.persister!!.hydrateReads)
        assertEquals("recreation must not probe", probes, PlayabilityFixture.calls.size)
        second.pause().stop(); second.destroy()
        assertEquals("recreation must not write evidence", writes, PlayabilityFixture.evidenceWrites)
    }

    @Test fun oneColdPassCoalescesWritesAndAFreshReentryWritesNothing() {
        PlayabilityFixture.sources = listOf(source("archive", HomeProvider.ARCHIVE))
        PlayabilityFixture.contents = mapOf("archive" to listOf(archiveItem("film_1"), archiveItem("film_2")))
        val first = screen(); val activity = first.get()
        assertEquals(2, rail(activity).adapter!!.itemCount)
        PlayabilityFixture.flushEvidence()
        assertTrue("one cold pass must coalesce its writes", PlayabilityFixture.evidenceWrites in 1..2)
        first.pause().stop().destroy()

        val writes = PlayabilityFixture.evidenceWrites
        PlayabilityFixture.restartProcess()
        val second = screen(); val recreated = second.get()
        assertEquals(2, rail(recreated).adapter!!.itemCount)
        PlayabilityFixture.flushEvidence()
        assertEquals("a 0-probe re-entry must not write evidence", writes, PlayabilityFixture.evidenceWrites)
        second.pause().stop().destroy()
    }

    @Test fun rateLimitedPassArmsCooldownAndRetryDoesNotProbe() {
        val homeSource = source("archive", HomeProvider.ARCHIVE)
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("archive" to (1..4).map { archiveItem("film_$it") })
        PlayabilityFixture.rateLimited = setOf("film_1")
        val screen = screen(); val activity = screen.get()

        assertEquals(healthText(activity), status(activity))
        assertEquals(View.VISIBLE, retry(activity).visibility)
        val written = recordTextChanges(shelf(activity).getChildAt(1) as TextView)
        val probes = PlayabilityFixture.calls.size
        assertTrue("a 429 must stop the rest of the pass", probes < 4)
        retry(activity).performClick(); layout(activity)
        retry(activity).performClick(); layout(activity)
        assertEquals("a Retry inside the cooldown must not probe", probes, PlayabilityFixture.calls.size)
        assertTrue("identical cooldown messages must not rewrite the live status", written.isEmpty())
        assertEquals(healthText(activity), status(activity))
        screen.pause().stop().destroy()
    }

    @Test fun theDeadlinePublishesThePrefixVerifiedBeforeIt() {
        val homeSource = source("archive", HomeProvider.ARCHIVE)
        val items = listOf(archiveItem("film_1"), archiveItem("film_2"))
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("archive" to items)
        PlayabilityFixture.seedFresh(homeSource, items[0])
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals(activity.getString(R.string.home_sources_verifying), status(activity))

        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)

        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertEquals(incompleteText(activity, 1), status(activity))
        screen.pause().stop().destroy()
    }

    @Test fun aDeadlineWithoutEvidenceShowsTheHonestTimeoutMessage() {
        val homeSource = source("archive", HomeProvider.ARCHIVE)
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("archive" to listOf(archiveItem("film_1"), archiveItem("film_2")))
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        assertEquals(activity.getString(R.string.home_sources_verifying), status(activity))

        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)

        assertEquals(activity.getString(R.string.home_sources_verify_timeout), status(activity))
        assertEquals(View.VISIBLE, retry(activity).visibility)
        assertEquals(View.GONE, rail(activity).visibility)
        screen.pause().stop().destroy()
    }

    @Test fun focusSurvivesALaterArchiveReveal() {
        val homeSource = source("archive", HomeProvider.ARCHIVE)
        val items = listOf(archiveItem("film_1"), archiveItem("film_2"))
        PlayabilityFixture.sources = listOf(homeSource)
        PlayabilityFixture.contents = mapOf("archive" to items)
        PlayabilityFixture.seedFresh(homeSource, items[0])
        PlayabilityFixture.gate = CompletableDeferred()
        val screen = screen(); val activity = screen.get()
        val cards = rail(activity)
        val card = cards.findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue(card.requestFocus()); layout(activity)
        PlayabilityFixture.gate!!.complete(Unit); layout(activity)

        assertEquals(2, cards.adapter!!.itemCount)
        val focused = cards.findFocus()
        assertEquals("Film film_1", focused!!.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertNull(shadowOf(activity).nextStartedActivity)
        screen.pause().stop().destroy()
    }

    @Test fun sourceAboveSafetyCeilingRendersNoRailOffersTheFullListAndIsNotProbed() {
        val count = HomeSources.MAX_SHELF_ITEMS + 1
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to (0 until count).map { item("id$it", "Title $it") })
        val screen = screen(); val activity = screen.get()

        // Above the safety ceiling: no rail or probes, only the full-list action.
        assertEquals(View.GONE, rail(activity).visibility)
        assertEquals(0, rail(activity).adapter!!.itemCount)
        val showAll = shelf(activity).getChildAt(4) as android.widget.Button
        assertEquals(View.VISIBLE, showAll.visibility)
        assertEquals(activity.getString(R.string.catalog_my_list_view_all), showAll.text)
        assertEquals(activity.resources.getQuantityString(R.plurals.home_sources_total_count, count, count), status(activity))
        assertFalse("no cards are displayed in this branch", status(activity).contains("gösteriliyor"))
        assertTrue("the CTA shelf must not probe on Home", PlayabilityFixture.calls.isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        showAll.performClick(); layout(activity)
        assertEquals(SourceResultsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        screen.pause().stop().destroy()
    }

    private fun source(key: String, provider: HomeProvider = HomeProvider.M3U) =
        HomeSource(key, "https://example.org/$key", provider)

    private fun item(id: String, title: String) = HomeSourceItem(id, title, null,
        "https://cdn.example.org/$id.mp4", SourceContentIdentity.pending(ContentProvider.M3U))

    private fun hlsItem() = HomeSourceItem("live", "Live", null, "https://cdn.example.org/live.m3u8",
        SourceContentIdentity.pending(ContentProvider.HLS))

    private fun archiveItem(identifier: String) = HomeSourceItem(identifier, "Film $identifier", null, null,
        SourceContentIdentity.archiveFeatureFilm(identifier)!!)

    private fun tilvidsItem(uuid: String) = HomeSourceItem(uuid, "Video $uuid", null, null,
        SourceContentIdentity.tilvids(uuid)!!)

    private fun screen(): ActivityController<PlayabilityFixture> {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        return Robolectric.buildActivity(PlayabilityFixture::class.java).setup().visible().also { layout(it.get()) }
    }

    private fun layout(activity: PlayabilityFixture) {
        repeat(5) {
            val root = activity.window.decorView
            root.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 360, 800); shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun shelf(activity: PlayabilityFixture, index: Int = 0) =
        activity.findViewById<LinearLayout>(R.id.catalogSourceShelves).getChildAt(index) as LinearLayout
    private fun rail(activity: PlayabilityFixture, index: Int = 0) = shelf(activity, index).getChildAt(3) as RecyclerView
    @Test fun mixedFailureAndDeadlineKeepCardsAndRetryClearsExplanation() {
        PlayabilityFixture.sources = listOf(source("one"))
        PlayabilityFixture.contents = mapOf("one" to listOf(item("a", "Alpha"), item("b", "Beta"), item("c", "Gamma")))
        PlayabilityFixture.failing = setOf("b")
        PlayabilityFixture.gates["c"] = CompletableDeferred()
        val controller = screen(); val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(9)); layout(activity)
        assertEquals(1, rail(activity).adapter!!.itemCount)
        assertTrue(status(activity).startsWith(countText(activity, 1)))
        assertTrue(status(activity).contains("1 içeriğin doğrulaması başarısız"))
        assertTrue(status(activity).contains(activity.getString(R.string.source_health_unavailable)))
        assertTrue(status(activity).contains(activity.getString(R.string.home_sources_verify_timeout)))
        assertFalse(status(activity).contains("2 içeriğin doğrulaması başarısız"))
        PlayabilityFixture.failing = emptySet(); PlayabilityFixture.gates.clear()
        retry(activity).performClick(); layout(activity)
        assertEquals(3, rail(activity).adapter!!.itemCount)
        assertEquals(countText(activity, 3), status(activity))
        assertEquals(View.GONE, retry(activity).visibility)
        controller.pause().stop().destroy()
    }

    private fun healthText(activity: PlayabilityFixture, headline: String? = null): String =
        (listOfNotNull(headline) + com.yourname.app.ui.SourceHealthText.verification(activity, summaries(activity).single())).joinToString("\n")
    private fun status(activity: PlayabilityFixture) = (shelf(activity).getChildAt(1) as TextView).text.toString()
    private fun countText(activity: PlayabilityFixture, count: Int) =
        activity.resources.getQuantityString(R.plurals.home_sources_count, count, count)
    /** Text mutations are observable here; this fixture does not establish TalkBack speech. */
    private fun recordTextChanges(view: TextView): MutableList<String> {
        val written = mutableListOf<String>()
        view.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { written += s?.toString().orEmpty() }
        })
        return written
    }
    private fun incompleteText(activity: PlayabilityFixture, count: Int) =
        countText(activity, count) + "\n" + activity.getString(R.string.home_sources_verify_timeout)
    private fun retry(activity: PlayabilityFixture) = shelf(activity).getChildAt(2) as android.widget.Button
}

class PlayabilityFixture : LocalCatalogHomeFixture() {
    // Home retired these shelves. Exercise the retained component in its own visible host while
    // leaving the actual Home catalogue empty, so it cannot duplicate loads/probes or flushes.
    internal lateinit var shelves: HomeSourceShelves
        private set
    override fun readHomeSources(): List<HomeSource> = emptyList()
    override fun createPlayabilityCoordinator() = PlayabilityCoordinator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = LinearLayout(this).apply {
            id = R.id.catalogSourceShelves
            orientation = LinearLayout.VERTICAL
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(android.widget.Button(context).apply { id = R.id.catalogFeatureDetails; text = "Focus anchor" })
            addView(android.widget.Button(context).apply {
                id = R.id.catalogNavDiscover
                text = "Hide shelves"
                setOnClickListener { shelves.setVisible(false) }
            })
            addView(container)
        }
        setContentView(root)
        shelves = HomeSourceShelves(this, container, { sources }, { loadHomeSource(it) },
            { _, _ -> null }, { error("No Tilvids resolution expected") }, {},
            { intent, _ -> startActivity(intent) }, savedInstanceState, null, coordinator)
    }

    override fun onResume() {
        super.onResume()
        shelves.resume()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        shelves.save(outState)
    }

    override fun onStop() {
        shelves.stop()
        super.onStop()
    }
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> {
        loads += source.key
        loadFailure?.let { throw it }
        loadGate?.await()
        val loaded = contents[source.key].orEmpty()
        // Fresh instances per load: production never reuses identity objects across fetches.
        if (!freshInstances) return loaded
        return loaded.map {
            HomeSourceItem(it.id, it.title, it.poster, it.playbackUrl,
                SourceContentIdentity.pending(it.identity.provider))
        }
    }
    override suspend fun loadHomeSourceThumbnail(url: String, tilvids: Boolean): Bitmap? = null

    companion object {
        const val NOW = 10_000L
        var elapsed = 100L
        var sources: List<HomeSource> = emptyList()
        var contents: Map<String, List<HomeSourceItem>> = emptyMap()
        var failing: Set<String> = emptySet()
        var freshInstances = false
        var rateLimited: Set<String> = emptySet()
        var rateLimitRetryAfter: Long = 45L
        var gate: CompletableDeferred<Unit>? = null
        var loadGate: CompletableDeferred<Unit>? = null
        var loadFailure: Exception? = null
        val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
        val calls = mutableListOf<String>()
        val loads = mutableListOf<String>()
        var evidenceWrites = 0
        var directory: File = File(".")
        var evidenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var persister: PlayabilityEvidenceStore? = null
        var persisterOverride: PlayabilityPersister? = null
        var store = PlayabilityStore()
        var coordinator: PlayabilityCoordinator = buildCoordinator()

        fun reset() {
            elapsed = 100L
            sources = emptyList(); contents = emptyMap(); failing = emptySet(); rateLimited = emptySet()
            rateLimitRetryAfter = 45L; gate = null; loadGate = null; loadFailure = null; gates.clear(); calls.clear(); loads.clear(); evidenceWrites = 0
            freshInstances = false
            persisterOverride = null
            evidenceScope.cancel()
            evidenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            directory = File(RuntimeEnvironment.getApplication().cacheDir,
                "playability-" + java.util.UUID.randomUUID())
            store = PlayabilityStore(onDirty = { persister?.markDirty() })
            persister = PlayabilityEvidenceStore(directory, { sources },
                writeBody = { output, bytes -> evidenceWrites++; output.write(bytes) },
                scope = evidenceScope, nowMillis = { NOW })
            persister!!.attach(store)
            runBlocking { persister!!.hydrateOnce(store, NOW) }
            coordinator = buildCoordinator()
        }

        /** Awaits a flush; call after stop() when a test inspects persisted evidence. */
        fun flushEvidence() { runBlocking { persister?.flush() } }

        /** Substitutes a recording persister for the shelf flush assertions. */
        fun useFakePersister(fake: PlayabilityPersister) {
            persisterOverride = fake
            coordinator = buildCoordinator()
        }

        /** Simulates a fresh process: same evidence directory, new store/persister/coordinator. */
        fun restartProcess() {
            evidenceScope.cancel()
            evidenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            store = PlayabilityStore(onDirty = { persister?.markDirty() })
            persister = PlayabilityEvidenceStore(directory, { sources },
                writeBody = { output, bytes -> evidenceWrites++; output.write(bytes) },
                scope = evidenceScope, nowMillis = { NOW })
            persister!!.attach(store)
            runBlocking { persister!!.hydrateOnce(store, NOW) }
            coordinator = buildCoordinator()
        }

        /** Seeds the coordinator's store so these entries are already fresh before the screen opens. */
        fun seedFresh(source: HomeSource, vararg items: HomeSourceItem) {
            val keys = PlayabilityKey.keys(source, items.toList())
            items.forEachIndexed { index, _ ->
                store.record(PlayabilityRecord(source.key, source.provider, keys[index],
                    PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, NOW,
                    PlayabilityTtl.of(source.provider)))
            }
        }

        private fun buildCoordinator() = PlayabilityCoordinator(
            store = store,
            verifier = { source, item ->
                calls += item.id
                (gates[item.id] ?: gate)?.await()
                val limited = item.id in rateLimited
                val playable = !limited && item.id !in failing
                PlayabilityRecord(source.key, source.provider, item.id,
                    if (playable) PlayabilityState.VERIFIED else PlayabilityState.FAILED,
                    if (playable) PlayabilityEvidence.STREAM_PROBE else null,
                    NOW,
                    if (playable) PlayabilityTtl.of(source.provider) else 0L,
                    failure = when {
                        limited -> ArchiveErrorKind.RATE_LIMIT
                        playable -> null
                        else -> ArchiveErrorKind.UNAVAILABLE
                    },
                    retryAfterSeconds = if (limited) rateLimitRetryAfter else null)
            },
            clock = { NOW },
            persister = persisterOverride ?: persister,
            monotonicClock = { elapsed })
    }
}

private class FakePersister : PlayabilityPersister {
    var hydrates = 0
    var flushes = 0
    override suspend fun hydrateOnce(store: PlayabilityStore, now: Long) { hydrates++ }
    override fun markDirty() {}
    override fun flushAsync() { flushes++ }
    override suspend fun flush() = true
}
