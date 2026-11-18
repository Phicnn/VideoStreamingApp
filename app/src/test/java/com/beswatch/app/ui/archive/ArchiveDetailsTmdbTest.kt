package com.beswatch.app.ui.archive

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.beswatch.app.R
import com.beswatch.app.data.archive.*
import com.beswatch.app.data.tmdb.TmdbMovie
import kotlinx.coroutines.*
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
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveDetailsTmdbTest {
    @Before fun reset() { TmdbDetailsFixture.reset() }
    private fun movie() = TmdbMovie(42, "Bir Film", "The Film", "1931", "Türkçe açıklama", 7.3, 123,
        listOf("Dram"), listOf("Real Actor"), listOf("Real Director"),
        "https://image.tmdb.org/t/p/w500/poster.jpg", "https://image.tmdb.org/t/p/w500/backdrop.jpg")
    private fun screen(state: Bundle? = null) = Robolectric.buildActivity(TmdbDetailsFixture::class.java,
        Intent(RuntimeEnvironment.getApplication(), TmdbDetailsFixture::class.java).putExtra(EXTRA_ARCHIVE_IDENTIFIER, "film"))
        .create(state).start().resume().visible().also { idle() }
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun text(a: ArchiveDetailsActivity, id: Int) = a.findViewById<TextView>(id).text.toString()
    private fun bitmap(a: ArchiveDetailsActivity, id: Int) = (a.findViewById<ImageView>(id).drawable as BitmapDrawable).bitmap

    @Test fun onlyAcceptedDatedMovieIsHandedToSubtitleSearch() {
        TmdbDetailsFixture.metadata = { movie() }
        val accepted = screen()
        accepted.get().findViewById<View>(R.id.archivePlay).performClick()
        val matchedIntent = shadowOf(accepted.get()).nextStartedActivity
        assertEquals(42, ArchivePlayerActivity.validatedSubtitleMovieId(matchedIntent, enabled = true))
        assertNull(ArchivePlayerActivity.validatedSubtitleMovieId(matchedIntent, enabled = false))
        accepted.pause().stop().destroy()

        TmdbDetailsFixture.reset()
        TmdbDetailsFixture.metadata = { movie().copy(year = "1999") }
        val rejected = screen()
        rejected.get().findViewById<View>(R.id.archivePlay).performClick()
        val unmatchedIntent = shadowOf(rejected.get()).nextStartedActivity
        assertNull(ArchivePlayerActivity.validatedSubtitleMovieId(unmatchedIntent, enabled = true))
        rejected.pause().stop().destroy()
    }

    @Test fun heldOrFailedEnrichmentNeverBlocksPlaySourceProgressFavoritesOrPrimaryFocus() {
        val sourceReady = CompletableDeferred<Unit>()
        TmdbDetailsFixture.sourceReady = sourceReady
        val gate = CompletableDeferred<TmdbMovie?>()
        TmdbDetailsFixture.metadata = { gate.await() }
        val controller = screen(); val a = controller.get()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        assertTrue(a.findViewById<View>(R.id.archiveBack).requestFocus())
        sourceReady.complete(Unit); idle()
        val play = a.findViewById<View>(R.id.archivePlay)
        assertTrue(play.isEnabled); assertTrue(a.findViewById<View>(R.id.archiveFavorite).isEnabled)
        assertEquals("The Film", text(a, R.id.archiveDetailTitle))
        assertEquals("Source overview", text(a, R.id.archiveDetailSummary))
        assertEquals(250, a.findViewById<android.widget.ProgressBar>(R.id.archiveWatchProgress).progress)
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveStatus).visibility)
        a.window.decorView.measure(View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY))
        a.window.decorView.layout(0, 0, 960, 540); a.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        assertTrue(play.hasFocus())
        gate.completeExceptionally(java.io.IOException("fixture optional failure")); idle()
        assertTrue(play.isEnabled && play.hasFocus())
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveTmdbMetadata).visibility)
        assertEquals("Source overview", text(a, R.id.archiveDetailSummary))
        controller.pause().stop().destroy()
    }

    @Test fun acceptedImagesBeatLateSourceCoverWithoutPollutingSourceCacheAndProgressRefreshReusesMetadata() {
        val poster = Bitmap.createBitmap(8, 12, Bitmap.Config.ARGB_8888)
        val backdrop = Bitmap.createBitmap(12, 8, Bitmap.Config.ARGB_8888)
        val source = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val sourceGate = CompletableDeferred<Bitmap?>()
        TmdbDetailsFixture.metadata = { movie() }
        TmdbDetailsFixture.images = { if (it.contains("poster")) poster else backdrop }
        TmdbDetailsFixture.cover = { sourceGate.await() }
        val controller = screen(); val a = controller.get()
        assertSame(poster, bitmap(a, R.id.archiveCover)); assertSame(backdrop, bitmap(a, R.id.archiveBackdrop))
        assertTrue(text(a, R.id.archiveTmdbRating).contains("123"))
        assertEquals("Dram", (a.findViewById<android.view.ViewGroup>(R.id.archiveTmdbGenres).getChildAt(0) as TextView).text.toString())
        assertTrue(text(a, R.id.archiveTmdbDirector).contains("Real Director"))
        assertTrue(text(a, R.id.archiveTmdbCast).contains("Real Actor"))
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.archiveMoreDetails).visibility)
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.archiveTmdbPeople).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveDetailLicense).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveSummaryToggle).visibility)
        assertFalse(a.findViewById<View>(R.id.archiveDetailBody).let { body ->
            fun containsNotice(view: View): Boolean = (view is TextView && view.text.toString() == a.getString(R.string.tmdb_notice)) ||
                (view is android.view.ViewGroup && (0 until view.childCount).any { containsNotice(view.getChildAt(it)) })
            containsNotice(body)
        })
        assertEquals("The Film", text(a, R.id.archiveDetailTitle))
        assertEquals("Türkçe açıklama", text(a, R.id.archiveDetailSummary))
        sourceGate.complete(source); idle()
        assertSame(poster, bitmap(a, R.id.archiveCover)); assertSame(backdrop, bitmap(a, R.id.archiveBackdrop))
        assertEquals(listOf(source), TmdbDetailsFixture.savedCovers)
        assertEquals("Source overview", TmdbDetailsFixture.savedSnapshot!!.summary)
        ReflectionHelpers.callInstanceMethod<Unit>(a, "refreshProgress"); idle()
        assertEquals(1, TmdbDetailsFixture.metadataCalls)
        assertEquals(2, TmdbDetailsFixture.imageCalls.size)
        assertSame(poster, bitmap(a, R.id.archiveCover))
        assertEquals(250, a.findViewById<android.widget.ProgressBar>(R.id.archiveWatchProgress).progress)
        controller.pause().stop().destroy()
    }

    @Test fun stoppedOldResponseCannotReplaceFreshResumeAndChangedIdentifierIsRejected() {
        val old = CompletableDeferred<TmdbMovie?>()
        TmdbDetailsFixture.metadata = { withContext(NonCancellable) { old.await() } }
        val controller = screen(); val a = controller.get()
        controller.pause().stop()
        TmdbDetailsFixture.metadata = { movie().copy(overview = "Fresh overview", rating = 8.4) }
        controller.restart().resume().visible(); idle()
        assertEquals("Fresh overview", text(a, R.id.archiveDetailSummary))
        old.complete(movie().copy(overview = "Obsolete overview")); idle()
        assertEquals("Fresh overview", text(a, R.id.archiveDetailSummary))
        assertEquals(2, TmdbDetailsFixture.metadataCalls)
        controller.pause().stop().destroy()
        TmdbDetailsFixture.reset()
        val stale = CompletableDeferred<TmdbMovie?>()
        TmdbDetailsFixture.metadata = { stale.await() }
        val changed = screen(); changed.get().intent.putExtra(EXTRA_ARCHIVE_IDENTIFIER, "different")
        stale.complete(movie()); idle()
        assertEquals(View.GONE, changed.get().findViewById<View>(R.id.archiveTmdbMetadata).visibility)
        assertTrue(TmdbDetailsFixture.imageCalls.isEmpty())
        changed.pause().stop().destroy()
    }

    @Test fun recreationDropsOldResponseAndCompletedNoMatchNeverAutoRetries() {
        val gate = CompletableDeferred<TmdbMovie?>()
        TmdbDetailsFixture.metadata = { withContext(NonCancellable) { gate.await() } }
        val first = screen(); val saved = Bundle()
        first.pause().saveInstanceState(saved).stop().destroy()
        TmdbDetailsFixture.metadata = { null }
        val second = screen(saved); val a = second.get()
        gate.complete(movie()); idle()
        assertEquals("Source overview", text(a, R.id.archiveDetailSummary))
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveTmdbMetadata).visibility)
        assertTrue(a.findViewById<View>(R.id.archivePlay).isEnabled)
        val calls = TmdbDetailsFixture.metadataCalls
        second.pause().stop().restart().resume(); idle()
        assertEquals(calls, TmdbDetailsFixture.metadataCalls)
        second.pause().stop().destroy()
    }

    @Test fun mismatchedMovieAndAbsentOverviewNeverInventFields() {
        TmdbDetailsFixture.metadata = { movie().copy(year = "1932") }
        val wrong = screen()
        assertEquals(View.GONE, wrong.get().findViewById<View>(R.id.archiveTmdbMetadata).visibility)
        assertTrue(TmdbDetailsFixture.imageCalls.isEmpty())
        wrong.pause().stop().destroy()
        TmdbDetailsFixture.metadata = { movie().copy(overview = null, rating = null, voteCount = 0, genres = emptyList(), cast = emptyList(), directors = emptyList(), posterUrl = null, backdropUrl = null) }
        val empty = screen()
        assertEquals("Source overview", text(empty.get(), R.id.archiveDetailSummary))
        assertEquals(View.GONE, empty.get().findViewById<View>(R.id.archiveTmdbRating).visibility)
        assertEquals(View.GONE, empty.get().findViewById<View>(R.id.archiveTmdbGenres).visibility)
        assertEquals(View.GONE, empty.get().findViewById<View>(R.id.archiveMoreDetails).visibility)
        empty.pause().stop().destroy()
    }

    @Test fun partialImageWorkResumesWithoutRepeatingMetadataOrAcceptingOldBitmap() {
        val old = CompletableDeferred<Bitmap?>()
        val fresh = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        TmdbDetailsFixture.metadata = { movie() }
        TmdbDetailsFixture.images = { withContext(NonCancellable) { old.await() } }
        val controller = screen(); val a = controller.get()
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.archiveTmdbMetadata).visibility)
        controller.pause().stop()
        TmdbDetailsFixture.images = { fresh }
        controller.restart().resume().visible(); idle()
        old.complete(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)); idle()
        assertEquals(1, TmdbDetailsFixture.metadataCalls)
        assertSame(fresh, bitmap(a, R.id.archiveCover))
        assertSame(fresh, bitmap(a, R.id.archiveBackdrop))
        controller.pause().stop().destroy()
    }
}

class TmdbDetailsFixture : ArchiveDetailsActivity() {
    override suspend fun loadSnapshot(): ArchiveDetailsSnapshot? = null
    override suspend fun saveSnapshot(details: ArchiveDetails): Boolean { savedSnapshot = ArchiveDetailsSnapshot.from(details); return true }
    override suspend fun loadCachedCover(id: String): Bitmap? = null
    override suspend fun saveCachedCover(id: String, bitmap: Bitmap): Boolean { savedCovers += bitmap; return true }
    override suspend fun loadFavorite() = false
    override suspend fun loadProgress() = 30_000L
    override suspend fun loadCover(identifier: String) = cover()
    override suspend fun loadArchiveDetails(): ArchiveDetails {
        sourceReady?.await()
        return ArchiveDetails(ArchiveEntry("film", "The Film", "1931"), "Source overview", "2:00", null,
            listOf(ArchiveVideo("film.mp4", "h.264", 10, 120.0)), ArchiveAvailability.AVAILABLE)
    }
    override suspend fun loadTmdbDetails(details: ArchiveDetails): TmdbMovie? { metadataCalls++; yield(); return metadata() }
    override suspend fun loadTmdbImage(url: String): Bitmap? { imageCalls += url; return images(url) }
    companion object {
        var metadata: suspend () -> TmdbMovie? = { null }
        var images: suspend (String) -> Bitmap? = { null }
        var cover: suspend () -> Bitmap? = { null }
        var metadataCalls = 0
        val imageCalls = mutableListOf<String>()
        val savedCovers = mutableListOf<Bitmap>()
        var savedSnapshot: ArchiveDetailsSnapshot? = null
        var sourceReady: CompletableDeferred<Unit>? = null
        fun reset() { metadata = { null }; images = { null }; cover = { null }; metadataCalls = 0; imageCalls.clear(); savedCovers.clear(); savedSnapshot = null; sourceReady = null }
    }
}
