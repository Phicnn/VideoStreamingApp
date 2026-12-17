package com.beswatch.app.ui.tmdb

import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveAvailability
import com.beswatch.app.data.archive.ArchiveDetails
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchivePage
import com.beswatch.app.data.archive.ArchiveVideo
import com.beswatch.app.data.discovery.ArchiveDiscoveryMovie
import com.beswatch.app.data.discovery.ArchiveDiscoverySource
import com.beswatch.app.data.discovery.ArchiveDiscoveryState
import com.beswatch.app.data.discovery.ArchiveMovieDiscovery
import com.beswatch.app.data.discovery.WebDiscoveryAdapter
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.data.web.VerifiedWebPage
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TmdbArchiveDiscoveryTest {

    private fun movie() = TmdbMovie(
        id = 42,
        title = "Aşkın Kanunu",
        originalTitle = "The Law of Love",
        year = "1969",
        overview = "Archive test filmi.",
        rating = 7.3,
        voteCount = 12,
        genres = listOf("Dram"),
        cast = listOf("Actor"),
        directors = listOf("Director"),
        posterUrl = null,
        backdropUrl = null,
        runtimeMinutes = 90,
    )

    @Before fun reset() {
        Fixture.movie = movie()
        Fixture.archiveEnabled = true
        Fixture.searchResults = emptyList()
        Fixture.details = emptyMap()
        Fixture.searchCount = 0
        Fixture.detailCount = 0
    }

    @Test fun strongCandidateStartsExistingArchivePlayerOnlyOnExplicitTap() {
        Fixture.searchResults = listOf(ArchiveEntry("ask", "Aşkın Kanunu", "1969"))
        Fixture.details = mapOf("ask" to detail("ask", "Aşkın Kanunu", 1969))
        val (controller, activity) = screen()

        assertEquals(activity.getString(R.string.tmdb_archive_film_found), status(activity))
        val row = rows(activity).single() as TextView
        assertTrue(row.text.contains("oynat"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)

        row.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val started = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(ArchivePlayerActivity::class.java.name, started.component?.className)
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test fun confirmationBandRequiresDialogAndDoesNotAutoOpen() {
        Fixture.searchResults = listOf(ArchiveEntry("ask", "Aşkın Kanunu", "1970"))
        Fixture.details = mapOf("ask" to detail("ask", "Aşkın Kanunu", 1970))
        val (controller, activity) = screen()

        val row = rows(activity).single() as TextView
        assertTrue(row.text.contains("onayla"))
        assertNull(shadowOf(activity).nextStartedActivity)
        row.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull("no player may start before confirmation", shadowOf(activity).nextStartedActivity)

        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.isShowing)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            ArchivePlayerActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )
        controller.pause().stop().destroy()
    }

    @Test fun ambiguousMatchesAreListedWithoutAction() {
        Fixture.searchResults = listOf(
            ArchiveEntry("a", "Aşkın Kanunu", "1969"),
            ArchiveEntry("b", "Aşkın Kanunu", "1969"),
        )
        val (controller, activity) = screen()

        assertEquals(activity.getString(R.string.tmdb_archive_ambiguous), status(activity))
        val rows = rows(activity)
        assertEquals(2, rows.size)
        rows.forEach { row ->
            row.performClick()
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(activity.findViewById<Button>(R.id.tmdbArchiveRetry).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun mediaUnresolvedRowIsNotClickableAndShowsReason() {
        Fixture.searchResults = listOf(ArchiveEntry("ask", "Aşkın Kanunu", "1969"))
        Fixture.details = mapOf(
            "ask" to detail("ask", "Aşkın Kanunu", 1969, ArchiveAvailability.NO_MP4, emptyList()),
        )
        val (controller, activity) = screen()

        assertEquals(activity.getString(R.string.tmdb_archive_media_unresolved), status(activity))
        val row = rows(activity).single() as TextView
        assertTrue(row.text.contains("medya yok"))
        assertFalse(row.isClickable)
        row.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun unavailableSourceShowsIndependentStatusAndRetry() {
        Fixture.archiveEnabled = false
        val (controller, activity) = screen()

        assertEquals(activity.getString(R.string.tmdb_archive_unavailable), status(activity))
        assertTrue(rows(activity).isEmpty())
        assertTrue(activity.findViewById<Button>(R.id.tmdbArchiveRetry).isShown)
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun retryRunsArchiveDiscoveryAgain() {
        Fixture.searchResults = listOf(ArchiveEntry("ask", "Aşkın Kanunu", "1969"))
        Fixture.details = mapOf("ask" to detail("ask", "Aşkın Kanunu", 1969))
        val (controller, activity) = screen()
        val before = Fixture.searchCount
        assertTrue(before >= 1)
        activity.findViewById<Button>(R.id.tmdbArchiveRetry).performClick()
        waitFor(activity) { Fixture.searchCount > before }
        assertTrue(Fixture.searchCount > before)
        controller.pause().stop().destroy()
    }

    @Test fun titleEmbeddedYearStrongRowOpensPlayerOnlyOnExplicitTap() {
        Fixture.movie = movie().copy(
            id = 961,
            title = "The General",
            originalTitle = "The General",
            year = "1926",
        )
        Fixture.searchResults = listOf(ArchiveEntry("TheGeneral1926", "The General 1926", null))
        Fixture.details = mapOf(
            "TheGeneral1926" to detail("TheGeneral1926", "The General 1926", null),
        )
        val (controller, activity) = screen()

        assertEquals(activity.getString(R.string.tmdb_archive_film_found), status(activity))
        val row = rows(activity).single() as TextView
        assertTrue(row.text.contains("oynat"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)
        row.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            ArchivePlayerActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )
        controller.pause().stop().destroy()
    }

    @Test fun rejectedRowsNeverClaimNoMedia() {
        Fixture.movie = movie().copy(
            id = 961,
            title = "The General",
            originalTitle = "The General",
            year = "1926",
        )
        Fixture.searchResults = listOf(
            ArchiveEntry("TheGeneral1926", "The General 1926", null),
            ArchiveEntry("mismatch", "The General (complete & clearer) (1926)", null),
        )
        Fixture.details = mapOf(
            "TheGeneral1926" to detail("TheGeneral1926", "The General 1926", null),
        )
        val (controller, activity) = screen()

        val texts = rows(activity).map { (it as TextView).text.toString() }
        assertTrue("expected a rejected row, was $texts", texts.any { it.contains("eşleşmedi") })
        assertTrue("rejected rows must not claim no media: $texts", texts.none { it.contains("medya yok") })
        controller.pause().stop().destroy()
    }

    @Test fun ambiguousPlayableCandidatesRequireConfirmationAndNeverAutoPlay() {
        Fixture.movie = movie().copy(
            id = 961,
            title = "The General",
            originalTitle = "The General",
            year = "1926",
        )
        Fixture.searchResults = listOf(
            ArchiveEntry("TheGeneral1926", "The General 1926", null),
            ArchiveEntry("TheGeneral1926Copy", "The General 1926", null),
        )
        Fixture.details = mapOf(
            "TheGeneral1926" to detail("TheGeneral1926", "The General 1926", null),
            "TheGeneral1926Copy" to detail("TheGeneral1926Copy", "The General 1926", null),
        )
        val (controller, activity) = screen()

        assertEquals(activity.getString(R.string.tmdb_archive_ambiguous), status(activity))
        val rows = rows(activity).filterIsInstance<TextView>()
        assertEquals(2, rows.size)
        assertTrue("playable ambiguous rows must offer confirmation: ${rows.map { it.text }}", rows.all { it.text.contains("onayla") })
        assertTrue(rows.none { it.text.contains("eşleşmedi") || it.text.contains("medya yok") })
        assertNull(shadowOf(activity).nextStartedActivity)
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)

        rows.first().performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull("no player before explicit confirmation", shadowOf(activity).nextStartedActivity)
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.isShowing)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            ArchivePlayerActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )
        controller.pause().stop().destroy()
    }

    private fun detail(
        identifier: String,
        title: String,
        year: Int?,
        availability: ArchiveAvailability = ArchiveAvailability.AVAILABLE,
        videos: List<ArchiveVideo> = listOf(ArchiveVideo("$identifier.mp4", "h.264", 1_000, 90.0)),
    ) = ArchiveDetails(
        entry = ArchiveEntry(identifier, title, year?.toString()),
        summary = null,
        runtime = null,
        license = "https://creativecommons.org/publicdomain/mark/1.0/",
        videos = videos,
        availability = availability,
    )

    private fun screen(): Pair<org.robolectric.android.controller.ActivityController<Fixture>, Fixture> {
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            Intent(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext,
                Fixture::class.java,
            ).putExtra(TmdbMovieDetailsActivity.EXTRA_TMDB_ID, 42),
        ).setup().visible()
        val activity = controller.get()
        layout(activity)
        waitFor(activity) { status(activity).isNotEmpty() && status(activity) != activity.getString(R.string.tmdb_archive_searching) }
        layout(activity)
        return controller to activity
    }

    private fun status(activity: Fixture): String =
        activity.findViewById<TextView>(R.id.tmdbArchiveStatus).text.toString()

    private fun rows(activity: Fixture): List<View> {
        val container = activity.findViewById<LinearLayout>(R.id.tmdbArchiveRows)
        return (0 until container.childCount).map { container.getChildAt(it) }
    }

    private fun waitFor(activity: Fixture, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline && !condition()) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun layout(activity: Fixture) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private class FakeSource : ArchiveDiscoverySource {
        override suspend fun search(titleQuery: String, year: Int?): ArchivePage {
            Fixture.searchCount++
            return ArchivePage(Fixture.searchResults, hasMore = false)
        }

        override suspend fun details(identifier: String): ArchiveDetails {
            Fixture.detailCount++
            return Fixture.details[identifier]
                ?: throw com.beswatch.app.data.archive.ArchiveFailure(
                    com.beswatch.app.data.archive.ArchiveErrorKind.UNAVAILABLE,
                )
        }
    }

    class Fixture : TmdbMovieDetailsActivity() {
        override suspend fun loadMovie(id: Int): TmdbMovie = requireNotNull(movie)
        override suspend fun loadFavorite(id: Int): Boolean = false
        override suspend fun loadMovieProgress(id: Int): Long = 0L
        override suspend fun loadImage(url: String): android.graphics.Bitmap? = null
        override fun verifiedWebPage(movie: TmdbMovie): VerifiedWebPage? = null
        override fun readDiscoverySources(): List<WebDiscoverySource> = emptyList()
        override fun createDiscoveryAdapters(): List<WebDiscoveryAdapter> = emptyList()
        override fun archiveSourceEnabled(): Boolean = archiveEnabled
        override fun createArchiveMovieDiscovery(): ArchiveMovieDiscovery = ArchiveMovieDiscovery(
            source = FakeSource(),
            enabled = { archiveEnabled },
            deadlineMillis = 5_000,
        )

        companion object {
            var movie: TmdbMovie? = null
            var archiveEnabled = true
            var searchResults: List<ArchiveEntry> = emptyList()
            var details: Map<String, ArchiveDetails> = emptyMap()
            var searchCount = 0
            var detailCount = 0
        }
    }
}

