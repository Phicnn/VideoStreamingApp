package com.beswatch.app.ui.tmdb

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.descendants
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.discovery.DiscoveryHit
import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoveryAdapter
import com.beswatch.app.data.discovery.WebDiscoveryResult
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.discovery.WebHealth
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCandidateProvider
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackResolver
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbEpisode
import com.beswatch.app.data.tmdb.TmdbExternalIds
import com.beswatch.app.data.tmdb.TmdbSeason
import com.beswatch.app.data.tmdb.TmdbSeasonSummary
import com.beswatch.app.data.tmdb.TmdbSeries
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
import org.robolectric.android.controller.ActivityController
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TmdbSeriesDetailsActivityTest {
    private fun episode(season: Int, number: Int, name: String? = null) = TmdbEpisode(
        seriesId = 7,
        seasonNumber = season,
        episodeNumber = number,
        name = name ?: "Bölüm $number",
        overview = "Bölüm açıklaması $number",
        airDate = "2024-01-0${(number % 9) + 1}",
        runtimeMinutes = 45,
        stillUrl = null,
        rating = 7.0,
        voteCount = 3,
        guestStars = emptyList(),
        directors = emptyList(),
        writers = emptyList(),
        externalIds = TmdbExternalIds(),
    )

    private fun season(number: Int, vararg episodes: TmdbEpisode) = TmdbSeason(
        seriesId = 7,
        seasonNumber = number,
        name = if (number == 0) "Specials" else "Sezon $number",
        overview = null,
        airDate = null,
        posterUrl = null,
        cast = emptyList(),
        episodes = episodes.toList(),
    )

    private fun series() = TmdbSeries(
        id = 7,
        name = "Test Dizisi",
        originalName = "Test Show",
        firstAirDate = "2024-02-01",
        lastAirDate = "2024-03-01",
        status = "Returning Series",
        numberOfSeasons = 2,
        numberOfEpisodes = 4,
        overview = "Uzun bir dizi açıklaması. ".repeat(30),
        rating = 8.2,
        voteCount = 100,
        genres = listOf("Dram", "Gizem"),
        genreIds = listOf(18, 9648),
        cast = listOf("Oyuncu Bir", "Oyuncu İki"),
        creators = listOf("Yaratıcı"),
        posterUrl = null,
        backdropUrl = null,
        externalIds = TmdbExternalIds(imdbId = "tt1234567", tvdbId = 42),
        seasons = listOf(
            TmdbSeasonSummary(0, "Specials", null, null, null, 1),
            TmdbSeasonSummary(1, "Sezon 1", null, null, null, 2),
            TmdbSeasonSummary(2, "Sezon 2", null, null, null, 1),
        ),
    )

    private fun launchIntent() =
        TmdbSeriesDetailsActivity.intent(org.robolectric.RuntimeEnvironment.getApplication(), 7)

    private fun screen(intent: Intent = launchIntent()): Pair<ActivityController<Fixture>, Fixture> {
        val controller = Robolectric.buildActivity(Fixture::class.java, intent).setup().visible()
        layout(controller.get())
        return controller to controller.get()
    }

    private fun recreate(controller: ActivityController<Fixture>, intent: Intent): ActivityController<Fixture> {
        val state = Bundle()
        controller.pause().saveInstanceState(state).stop().destroy()
        return Robolectric.buildActivity(Fixture::class.java, intent)
            .create(state).start().restoreInstanceState(state).resume().visible()
    }

    private fun layout(activity: Fixture) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        val density = activity.resources.displayMetrics.density
        val width = (config.screenWidthDp * density).roundToInt()
        val height = (config.screenHeightDp * density).roundToInt()
        repeat(4) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, width, height)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun idle(activity: Fixture, millis: Long = 1) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
        layout(activity)
    }

    private fun seasonButtons(activity: Fixture): List<Button> {
        val list = activity.findViewById<LinearLayout>(R.id.tmdbSeriesSeasonsList)
        return (0 until list.childCount).map { list.getChildAt(it) as Button }
    }

    private fun episodeRows(activity: Fixture): List<View> {
        val list = activity.findViewById<LinearLayout>(R.id.tmdbSeriesEpisodesList)
        return (0 until list.childCount).map { list.getChildAt(it) }
    }

    @Before fun reset() {
        Fixture.calls.clear()
        Fixture.specialName = "Specials"
        Fixture.favoriteWrites.clear()
        Fixture.favoriteState = false
        Fixture.failure = null
        Fixture.gateSeason = null
        Fixture.gate = null
        Fixture.episodeProgress = 0L
        Fixture.episodePositions = emptyMap()
        Fixture.sources = emptyList()
        Fixture.adapter = null
        Fixture.provider = null
        Fixture.progressCalls = 0
        Fixture.episodeCount = 1
        org.robolectric.RuntimeEnvironment.getApplication()
            .getSharedPreferences("series_resume_state", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        PlaybackResolverRegistry.clear()
        PlaybackSessionStore.clear()
    }

    @Test fun rendersMetadataAndLoadsOnlySelectedSeasonLazily() {
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<ViewGroup>(android.R.id.content).descendants.filterIsInstance<TextView>()
            .none { it.text.toString() == activity.getString(R.string.tmdb_notice) })
        assertEquals("Test Dizisi", activity.findViewById<TextView>(R.id.tmdbSeriesTitle).text.toString())
        assertTrue(activity.findViewById<TextView>(R.id.tmdbSeriesMetadata).text.contains("2024"))
        assertTrue(activity.findViewById<TextView>(R.id.tmdbSeriesMetadata).text.contains("8.2"))
        assertEquals(3, seasonButtons(activity).size)
        assertTrue(seasonButtons(activity)[1].isSelected)
        assertEquals(listOf(1), Fixture.calls)
        assertEquals(1, episodeRows(activity).size)
        assertTrue(activity.findViewById<TextView>(R.id.tmdbSeriesCast).text.contains("Oyuncu Bir"))
        controller.pause().stop().destroy()
    }

    @Test fun localizedSpecialSeasonNameIsRepairedAndNormalSeasonsStayStable() {
        Fixture.specialName = "\u00C3\u2013zel G\u00C3\u00B6sterim"
        val (controller, activity) = screen()
        val buttons = seasonButtons(activity)
        assertEquals(
            "S0 | Specials | \u00D6zel G\u00F6sterim | 1",
            buttons.first { it.tag == 0 }.contentDescription.toString(),
        )
        assertEquals("S0 Specials\n\u00D6zel G\u00F6sterim", buttons.first { it.tag == 0 }.text.toString())
        assertEquals("S1 1. Sezon", buttons.first { it.tag == 1 }.text.toString())
        assertEquals("S2 2. Sezon", buttons.first { it.tag == 2 }.text.toString())

        buttons.first { it.tag == 0 }.performClick(); idle(activity)
        assertEquals(listOf(1, 0), Fixture.calls)
        assertTrue(buttons.first { it.tag == 0 }.isSelected)
        assertEquals(1, episodeRows(activity).size)

        buttons.first { it.tag == 1 }.performClick(); idle(activity)
        assertEquals(listOf(1, 0, 1), Fixture.calls)
        assertTrue(buttons.first { it.tag == 1 }.isSelected)
        assertEquals(1, episodeRows(activity).size)

        buttons.first { it.tag == 2 }.performClick(); idle(activity)
        assertEquals(listOf(1, 0, 1, 2), Fixture.calls)
        assertTrue(buttons.first { it.tag == 2 }.isSelected)
        assertEquals(1, episodeRows(activity).size)
        controller.pause().stop().destroy()
    }

    @Test fun specialsSeasonZeroIsSelectableAndLazy() {
        val (controller, activity) = screen()
        seasonButtons(activity).first { it.tag == 0 }.performClick(); idle(activity)
        assertEquals(listOf(1, 0), Fixture.calls)
        assertTrue(seasonButtons(activity).first { it.tag == 0 }.isSelected)
        assertEquals(1, episodeRows(activity).size)
        controller.pause().stop().destroy()
    }

    @Test fun seasonChangeRaceKeepsTheLatestSelection() {
        Fixture.gateSeason = 0
        Fixture.gate = CompletableDeferred()
        val (controller, activity) = screen()
        seasonButtons(activity).first { it.tag == 0 }.performClick(); idle(activity)
        seasonButtons(activity).first { it.tag == 2 }.performClick(); idle(activity)
        assertEquals("Sezon 2 Bölümü", episodeRows(activity).single()
            .findViewById<TextView>(R.id.episodeTitle).text.toString())
        Fixture.gate!!.complete(Unit); idle(activity)
        assertEquals(1, episodeRows(activity).size)
        assertEquals("Sezon 2 Bölümü", episodeRows(activity).single()
            .findViewById<TextView>(R.id.episodeTitle).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun episodePlayIsDisabledAndNeverFocusable() {
        val (controller, activity) = screen()
        val row = episodeRows(activity).first()
        val play = row.findViewById<Button>(R.id.episodePlay)
        assertFalse(play.isEnabled)
        assertFalse(play.isFocusable)
        assertFalse(play.isShown)
        assertFalse(row.findViewById<View>(R.id.episodePlayNote).isShown)
        assertFalse(row.findViewById<View>(R.id.episodeSourceStatus).isShown)
        assertEquals("Sezon 1 Bölümü", row.findViewById<TextView>(R.id.episodeTitle).text.toString())
        assertEquals("S1E1 · 45 dk", row.findViewById<TextView>(R.id.episodeMeta).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun favoriteCanBeAddedAndRemovedWithoutEpisodeProgress() {
        val (controller, activity) = screen()
        val favorite = activity.findViewById<Button>(R.id.tmdbSeriesFavorite)
        assertTrue(favorite.isEnabled)
        favorite.performClick(); idle(activity)
        assertEquals(listOf(true), Fixture.favoriteWrites)
        assertTrue(Fixture.favoriteState)
        favorite.performClick(); idle(activity)
        assertEquals(listOf(true, false), Fixture.favoriteWrites)
        assertFalse(Fixture.favoriteState)
        controller.pause().stop().destroy()
    }

    @Test fun detailErrorShowsRetryAndRecovers() {
        Fixture.failure = TmdbCatalogException.Network
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbSeriesRetry).isShown)
        assertTrue(activity.findViewById<TextView>(R.id.tmdbSeriesStatus).text
            .contains(activity.getString(R.string.tmdb_details_network_error)))
        Fixture.failure = null
        activity.findViewById<Button>(R.id.tmdbSeriesRetry).performClick(); idle(activity)
        assertTrue(activity.findViewById<View>(R.id.tmdbSeriesContent).isShown)
        assertEquals(3, seasonButtons(activity).size)
        controller.pause().stop().destroy()
    }

    private fun episodeSource() = WebDiscoverySource(
        key = "web-fixture",
        label = "Web · fixture.test",
        url = "https://fixture.test/",
        support = WebSourceSupport(
            adapterId = "fixture",
            reachability = WebReachability.REACHABLE,
            autoSearch = WebAutoSearch.SUPPORTED,
            permission = WebPermission.GRANTED,
        ),
    )

    private fun episodeAdapter() = object : WebDiscoveryAdapter {
        override val id = "fixture"
        override fun allowedHosts(source: WebDiscoverySource) = setOf("fixture.test")
        override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
        override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit {
            val episode = requireNotNull(request.episode)
            return DiscoveryHit(
                title = "Test Dizisi",
                year = "2024",
                requestedUrl = "https://fixture.test/show/s${episode.seasonNumber}e${episode.episodeNumber}",
                finalUrl = "https://fixture.test/show/s${episode.seasonNumber}e${episode.episodeNumber}",
                mediaType = com.beswatch.app.data.discovery.DiscoveryMediaType.SERIES_EPISODE,
                seasonNumber = episode.seasonNumber,
                episodeNumber = episode.episodeNumber,
            )
        }
    }

    private fun episodeCandidate(
        subject: PlaybackSubject.SeriesEpisode = PlaybackSubject.SeriesEpisode(7, 0, 1),
    ) = PlaybackCandidate(
        candidateId = "episode-candidate",
        sourceKey = "web-fixture",
        tmdbKey = subject.libraryKey,
        pageUrl = "https://fixture.test/show",
        capability = PlaybackCapability.DIRECT_HLS,
        resolverId = "episode-resolver",
        authorization = PlaybackAuthorization.GRANTED,
        allowedHosts = setOf("fixture.test"),
        subject = subject,
    )

    private fun episodeProvider(candidate: PlaybackCandidate) = object : PlaybackCandidateProvider {
        override fun candidateFor(
            sourceKey: String,
            movieTmdbId: Int,
            discovery: com.beswatch.app.data.discovery.WebDiscoveryResult,
        ): PlaybackCandidate? = null

        override fun candidateFor(
            sourceKey: String,
            episode: PlaybackSubject.SeriesEpisode,
            discovery: com.beswatch.app.data.discovery.WebDiscoveryResult,
        ): PlaybackCandidate? = candidate
    }

    private fun registerEpisodeResolver() {
        PlaybackResolverRegistry.register(object : PlaybackResolver {
            override val id = "episode-resolver"
            override suspend fun resolve(candidate: PlaybackCandidate) = ResolvedPlayback(
                "https://fixture.test/episode.m3u8",
                "application/x-mpegURL",
                candidateId = candidate.candidateId,
                allowedHosts = setOf("fixture.test"),
            )
        })
    }

    @Test fun productionEpisodeHasNoSourceAndPlayStaysDisabled() {
        val (controller, activity) = screen()
        val row = episodeRows(activity).single()
        row.performClick(); idle(activity)
        val play = row.findViewById<Button>(R.id.episodePlay)
        assertFalse(play.isEnabled)
        assertFalse(play.isFocusable)
        assertFalse(row.findViewById<View>(R.id.episodePlayNote).isShown)
        assertTrue(row.findViewById<View>(R.id.episodeSourceStatus).isShown)
        assertEquals(activity.getString(R.string.beswatch_series_source_empty),
            row.findViewById<TextView>(R.id.episodeSourceStatus).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun lastOpenedEpisodeCardShowsVerifiedPositionWithoutFakeWhenUnknown() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        com.beswatch.app.data.library.SeriesResumeStore(context).save(7, 2, 5)
        Fixture.episodeProgress = 24_000L
        val (controller, activity) = screen()
        idle(activity)
        assertTrue(activity.findViewById<View>(R.id.tmdbSeriesResumeCard).isShown)
        assertEquals(
            "S2E5",
            activity.findViewById<TextView>(R.id.tmdbSeriesResumeTitle).text.toString(),
        )
        assertTrue(activity.findViewById<TextView>(R.id.tmdbSeriesResumeProgress).text.contains("0:24"))
        controller.pause().stop().destroy()
    }

    @Test fun storedProgressAloneIsVisibleButNeverEnablesPlayback() {
        Fixture.episodeProgress = 12_000L
        val (controller, activity) = screen()
        idle(activity)
        val row = episodeRows(activity).single()
        assertTrue(row.findViewById<View>(R.id.episodeProgress).isShown)
        assertEquals(
            "Kaldığınız yer: 0:12",
            row.findViewById<TextView>(R.id.episodeProgress).text.toString(),
        )
        assertFalse(row.findViewById<Button>(R.id.episodePlay).isEnabled)
        assertFalse(row.findViewById<Button>(R.id.episodePlay).isFocusable)
        controller.pause().stop().destroy()
    }

    @Test fun foundPageWithoutProviderDoesNotEnablePlayback() {
        Fixture.sources = listOf(episodeSource())
        Fixture.adapter = episodeAdapter()
        val (controller, activity) = screen()
        val row = episodeRows(activity).single()
        row.performClick(); idle(activity, 500)
        val status = row.findViewById<TextView>(R.id.episodeSourceStatus)
        assertEquals(activity.getString(R.string.beswatch_series_source_found), status.text.toString())
        assertFalse(row.findViewById<Button>(R.id.episodePlay).isEnabled)
        assertFalse(row.findViewById<View>(R.id.episodePlayNote).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun authorizedExactEpisodeCandidateEnablesContinueAndBuildsTypedSession() {
        Fixture.sources = listOf(episodeSource())
        Fixture.adapter = episodeAdapter()
        Fixture.provider = episodeProvider(episodeCandidate())
        Fixture.episodeProgress = 12_000L
        registerEpisodeResolver()
        val (controller, activity) = screen()
        seasonButtons(activity).first { it.tag == 0 }.performClick(); idle(activity)
        val row = episodeRows(activity).single()
        row.performClick(); idle(activity, 500)
        val play = row.findViewById<Button>(R.id.episodePlay)
        assertTrue("source=${row.findViewById<TextView>(R.id.episodeSourceStatus).text} note=${row.findViewById<TextView>(R.id.episodePlayNote).text}", play.isEnabled)
        assertTrue(play.isFocusable)
        assertEquals(activity.getString(R.string.tmdb_episode_continue), play.text.toString())
        assertEquals(activity.getString(R.string.beswatch_series_source_found),
            row.findViewById<TextView>(R.id.episodeSourceStatus).text.toString())
        assertFalse(row.findViewById<View>(R.id.episodePlayNote).isShown)
        assertNull(shadowOf(activity).nextStartedActivity)
        play.performClick()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(ArchivePlayerActivity::class.java.name, started.component?.className)
        assertTrue(started.hasExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION))
        assertFalse(started.hasExtra(ArchivePlayerActivity.EXTRA_STREAM))
        val session = PlaybackSessionStore.get(
            started.getStringExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION).orEmpty()
        )
        assertEquals(PlaybackSubject.SeriesEpisode(7, 0, 1), session?.subject)
        assertEquals("tmdb:tv:7:s00e01", session?.tmdbKey)
        assertEquals(12_000L, session?.startPositionMillis)
        assertEquals("episode-candidate", session?.candidates?.single()?.candidateId)
        controller.pause().stop().destroy()
    }

    @Test fun candidateForAnotherEpisodeIsRejected() {
        Fixture.sources = listOf(episodeSource())
        Fixture.adapter = episodeAdapter()
        Fixture.provider = episodeProvider(episodeCandidate(PlaybackSubject.SeriesEpisode(7, 1, 1)))
        registerEpisodeResolver()
        val (controller, activity) = screen()
        seasonButtons(activity).first { it.tag == 0 }.performClick(); idle(activity)
        val row = episodeRows(activity).single()
        row.performClick(); idle(activity, 500)
        val badPlay = row.findViewById<Button>(R.id.episodePlay)
        assertFalse("source=${row.findViewById<TextView>(R.id.episodeSourceStatus).text} note=${row.findViewById<TextView>(R.id.episodePlayNote).text} enabled=${badPlay.isEnabled}", badPlay.isEnabled)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "en-rUS-w960dp-h540dp-television-mdpi")
    fun nextPlayerResultUsesExactAdjacentEpisodeAndItsOwnPosition() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        Fixture.sources = listOf(episodeSource())
        Fixture.adapter = episodeAdapter()
        Fixture.episodeCount = 2
        Fixture.episodePositions = mapOf(1 to 12_000L, 2 to 37_000L)
        Fixture.provider = object : PlaybackCandidateProvider by episodeProvider(episodeCandidate()) {
            override fun candidateFor(
                sourceKey: String,
                episode: PlaybackSubject.SeriesEpisode,
                discovery: WebDiscoveryResult,
            ) = episodeCandidate(episode).copy(candidateId = "episode-${episode.episodeNumber}")
        }
        registerEpisodeResolver()
        val (controller, activity) = screen()
        assertEquals(
            Configuration.UI_MODE_TYPE_TELEVISION,
            activity.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK,
        )
        val shadow = shadowOf(activity)
        val firstRow = episodeRows(activity).first()
        assertTrue(firstRow.requestFocus())
        fun key(code: Int): Boolean {
            val down = activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            return down
        }
        assertTrue(key(KeyEvent.KEYCODE_DPAD_CENTER))
        idle(activity, 500)
        assertNull(shadow.nextStartedActivityForResult)

        val play = firstRow.findViewById<Button>(R.id.episodePlay)
        assertTrue("episode row should retain focus during discovery", firstRow.isFocused)
        val decorFocus = activity.window.decorView.findFocus()
        assertTrue(
            "episode row should own decorated focus; current=${activity.currentFocus} decor=$decorFocus " +
                "rowFocused=${firstRow.isFocused} rowId=${firstRow.id} playId=${play.id} " +
                "playShown=${play.isShown} playEnabled=${play.isEnabled} " +
                "playFocusable=${play.isFocusable} windowFocus=${activity.window.decorView.hasWindowFocus()} " +
                "touchMode=${activity.window.decorView.isInTouchMode}",
            (activity.currentFocus ?: decorFocus) === firstRow,
        )
        assertTrue("exact authorized action should be enabled", play.isEnabled)
        assertTrue("authorized action should be visible and focusable", play.isShown && play.isFocusable)
        assertEquals(View.LAYOUT_DIRECTION_LTR, firstRow.layoutDirection)
        val rightHandled = key(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue(
            "right should target episode action, touchMode=${play.isInTouchMode}, " +
                "actionBounds=${play.width}×${play.height}, currentFocus=${activity.currentFocus?.javaClass?.simpleName}",
            rightHandled,
        )
        assertTrue(play.hasFocus())
        assertTrue(key(KeyEvent.KEYCODE_DPAD_LEFT))
        assertTrue(firstRow.isFocused)
        assertTrue(key(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertTrue(key(KeyEvent.KEYCODE_DPAD_CENTER))
        val firstPlayer = requireNotNull(shadow.nextStartedActivityForResult).intent
        val firstSession = PlaybackSessionStore.get(
            firstPlayer.getStringExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION).orEmpty(),
        )
        assertEquals("tmdb:tv:7:s01e01", firstSession?.tmdbKey)
        assertEquals(12_000L, firstSession?.startPositionMillis)

        shadow.receiveResult(
            firstPlayer,
            Activity.RESULT_OK,
            Intent().putExtra(ArchivePlayerActivity.RESULT_EPISODE_NAV, ArchivePlayerActivity.EPISODE_NAV_NEXT),
        )
        idle(activity, 500)
        val nextPlayer = requireNotNull(shadow.nextStartedActivityForResult).intent
        val nextSession = PlaybackSessionStore.get(
            nextPlayer.getStringExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION).orEmpty(),
        )
        assertEquals("tmdb:tv:7:s01e02", nextSession?.tmdbKey)
        assertEquals(PlaybackSubject.SeriesEpisode(7, 1, 2), nextSession?.subject)
        assertEquals(37_000L, nextSession?.startPositionMillis)
        assertEquals("episode-2", nextSession?.candidates?.single()?.candidateId)
        assertNull(shadow.nextStartedActivityForResult)
        controller.pause().stop().destroy()
    }

    @Test fun episodeRowTapExpandsInlineAndRestoresTwoLines() {
        val (controller, activity) = screen()
        val row = episodeRows(activity).single()
        val overview = row.findViewById<TextView>(R.id.episodeOverview)
        assertEquals(2, overview.maxLines)
        row.performClick(); layout(activity)
        assertEquals(Int.MAX_VALUE, overview.maxLines)
        row.performClick(); layout(activity)
        assertEquals(2, overview.maxLines)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun tvSeasonAndEpisodeRowsAreFocusableAndBackWorks() {
        val (controller, activity) = screen()
        val season = seasonButtons(activity).first { it.tag == 1 }
        assertTrue(season.requestFocus()); layout(activity)
        assertTrue(season.hasFocus())
        val row = episodeRows(activity).single()
        assertTrue(row.requestFocus()); layout(activity)
        assertTrue(row.hasFocus())
        assertFalse(row.findViewById<Button>(R.id.episodePlay).isFocusable)
        activity.findViewById<View>(R.id.tmdbSeriesBack).performClick()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun tvPlacesEpisodeRowsBesideFullWidthSeasonControlsWithResumePresent() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        com.beswatch.app.data.library.SeriesResumeStore(context).save(7, 1, 2)
        Fixture.episodeProgress = 18_000
        Fixture.episodeCount = 3
        val (controller, activity) = screen()
        val seasons = activity.findViewById<LinearLayout>(R.id.tmdbSeriesSeasonsList)
        val seasonPane = activity.findViewById<View>(R.id.tmdbSeriesSeasonsPane)
        val episodes = activity.findViewById<LinearLayout>(R.id.tmdbSeriesEpisodesList)
        val rows = episodeRows(activity)
        fun top(view: View) = IntArray(2).also { view.getLocationInWindow(it) }[1]
        fun left(view: View) = IntArray(2).also { view.getLocationInWindow(it) }[0]
        assertEquals(960, activity.resources.configuration.screenWidthDp)
        assertEquals(540, activity.resources.configuration.screenHeightDp)
        assertEquals(LinearLayout.VERTICAL, seasons.orientation)
        assertEquals(LinearLayout.VERTICAL, episodes.orientation)
        assertTrue(activity.findViewById<View>(R.id.tmdbSeriesResumeCard).isShown)
        assertTrue(seasonPane.width > 0)
        assertTrue(seasonButtons(activity).all { it.width == seasonPane.width })
        assertEquals(3, rows.size)
        assertTrue(rows.all { it.width == episodes.width && it.height > 0 })
        assertTrue(left(seasons) + seasonPane.width < left(rows.first()))
        assertEquals(top(seasons), top(rows.first()))
        assertTrue(top(rows[1]) >= top(rows[0]) + rows[0].height)
        assertTrue(top(rows[2]) >= top(rows[1]) + rows[1].height)
        assertEquals("S1E2 · 45 dk", rows[1].findViewById<TextView>(R.id.episodeMeta).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun recreationRestoresSelectedSeasonEpisodeFocusAndScroll() {
        Fixture.episodeCount = 10
        val intent = launchIntent()
        val (controller, activity) = screen(intent)
        val seasons = activity.findViewById<LinearLayout>(R.id.tmdbSeriesSeasonsList)
        assertEquals(LinearLayout.HORIZONTAL, seasons.orientation)
        seasonButtons(activity).first { it.tag == 2 }.performClick()
        idle(activity)
        val selected = episodeRows(activity)[8]
        selected.performClick()
        assertTrue(selected.requestFocus())
        idle(activity)
        val oldScroll = activity.findViewById<android.widget.ScrollView>(R.id.tmdbSeriesScroll).scrollY
        assertTrue(oldScroll > 0)

        val restored = recreate(controller, intent)
        idle(restored.get())
        assertTrue(seasonButtons(restored.get()).first { it.tag == 2 }.isSelected)
        val restoredRow = episodeRows(restored.get())[8]
        assertEquals("tmdb:tv:7:s02e09", restoredRow.tag)
        assertTrue(restoredRow.isSelected)
        assertTrue(restoredRow.hasFocus())
        assertTrue(restoredRow.findViewById<View>(R.id.episodeOverview).isShown)
        assertEquals(oldScroll, restored.get().findViewById<android.widget.ScrollView>(R.id.tmdbSeriesScroll).scrollY)
        restored.pause().stop().destroy()
    }

    @Test fun homeTargetSurvivesRecreationBeforeLaunchAndIsNotRelaunchedAfterConsumption() {
        Fixture.sources = listOf(episodeSource())
        Fixture.adapter = episodeAdapter()
        Fixture.provider = episodeProvider(episodeCandidate())
        Fixture.gateSeason = 0
        Fixture.gate = CompletableDeferred()
        registerEpisodeResolver()
        val intent = launchIntent()
            .putExtra(TmdbSeriesDetailsActivity.EXTRA_TARGET_SEASON, 0)
            .putExtra(TmdbSeriesDetailsActivity.EXTRA_TARGET_EPISODE, 1)
            .putExtra(TmdbSeriesDetailsActivity.EXTRA_TARGET_POSITION, 24_000L)
        val (before, activity) = screen(intent)
        assertNull(shadowOf(activity).nextStartedActivity)

        val ready = recreate(before, intent)
        Fixture.gate!!.complete(Unit)
        idle(ready.get(), 500)
        val started = shadowOf(ready.get()).nextStartedActivity
        assertEquals(ArchivePlayerActivity::class.java.name, started?.component?.className)
        val sessionId = started?.getStringExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION).orEmpty()
        val session = PlaybackSessionStore.get(sessionId)
        assertEquals("tmdb:tv:7:s00e01", session?.tmdbKey)
        assertEquals(24_000L, session?.startPositionMillis)

        val after = recreate(ready, intent)
        idle(after.get(), 500)
        assertNull(shadowOf(after.get()).nextStartedActivity)
        assertTrue(seasonButtons(after.get()).first { it.tag == 0 }.isSelected)
        after.pause().stop().destroy()
    }

    @Test fun searchingTransitionsToErrorWithoutExposingPlaybackAction() {
        val gate = CompletableDeferred<Unit>()
        Fixture.sources = listOf(episodeSource())
        Fixture.adapter = object : WebDiscoveryAdapter by episodeAdapter() {
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit {
                gate.await()
                error("fixture failure")
            }
        }
        val (controller, activity) = screen()
        val row = episodeRows(activity).single()
        val status = row.findViewById<TextView>(R.id.episodeSourceStatus)
        row.performClick()
        idle(activity)
        assertEquals(activity.getString(R.string.beswatch_series_source_searching), status.text.toString())
        gate.complete(Unit)
        idle(activity, 500)
        assertEquals(activity.getString(R.string.beswatch_series_source_error), status.text.toString())
        assertFalse(row.findViewById<Button>(R.id.episodePlay).isShown)
        assertFalse(row.findViewById<View>(R.id.episodePlayNote).isShown)
        controller.pause().stop().destroy()
    }

    class Fixture : TmdbSeriesDetailsActivity() {
        override suspend fun loadSeries(id: Int): TmdbSeries {
            failure?.let { throw it }
            return fixtureSeries(specialName)
        }

        override suspend fun loadSeason(seriesId: Int, seasonNumber: Int): TmdbSeason {
            calls += seasonNumber
            if (seasonNumber == gateSeason) gate?.await()
            return fixtureSeason(seasonNumber, episodeCount)
        }

        override suspend fun loadFavorite(id: Int): Boolean = favoriteState

        override suspend fun saveFavorite(
            id: Int,
            title: String,
            posterUrl: String?,
            desired: Boolean,
        ): Result<Unit> {
            favoriteWrites += desired
            favoriteState = desired
            return Result.success(Unit)
        }

        override suspend fun loadImage(url: String): android.graphics.Bitmap? = null

        override suspend fun loadEpisodeProgress(seriesId: Int, seasonNumber: Int, episodeNumber: Int): Long {
            progressCalls++
            return episodePositions[episodeNumber] ?: episodeProgress
        }

        override fun readDiscoverySources(): List<WebDiscoverySource> = sources

        override fun createDiscoveryAdapters(): List<WebDiscoveryAdapter> = listOfNotNull(adapter)

        override fun createPlaybackCandidateProvider(): PlaybackCandidateProvider? = provider

        override suspend fun resolveDiscoveryHost(host: String): List<String> = listOf("93.184.216.34")

        companion object {
            val calls = mutableListOf<Int>()
            var specialName = "Specials"
            val favoriteWrites = mutableListOf<Boolean>()
            var favoriteState = false
            var failure: TmdbCatalogException? = null
            var gateSeason: Int? = null
            var gate: CompletableDeferred<Unit>? = null
            var episodeProgress = 0L
            var episodePositions: Map<Int, Long> = emptyMap()
            var episodeCount = 1
            var progressCalls = 0
            var sources: List<WebDiscoverySource> = emptyList()
            var adapter: WebDiscoveryAdapter? = null
            var provider: PlaybackCandidateProvider? = null
        }
    }
}

private fun fixtureEpisode(season: Int, number: Int): TmdbEpisode = TmdbEpisode(
    seriesId = 7,
    seasonNumber = season,
    episodeNumber = number,
    name = "Sezon $season Bölümü",
    overview = "Açıklama $season-$number",
    airDate = "2024-01-01",
    runtimeMinutes = 45,
    stillUrl = null,
    rating = 7.0,
    voteCount = 2,
    guestStars = emptyList(),
    directors = emptyList(),
    writers = emptyList(),
    externalIds = TmdbExternalIds(),
)

private fun fixtureSeason(season: Int, episodeCount: Int): TmdbSeason = TmdbSeason(
    seriesId = 7,
    seasonNumber = season,
    name = if (season == 0) "Specials" else "Sezon $season",
    overview = null,
    airDate = null,
    posterUrl = null,
    cast = emptyList(),
    episodes = (1..episodeCount).map { fixtureEpisode(season, it) },
)

private fun fixtureSeries(specialName: String = "Specials"): TmdbSeries = TmdbSeries(
    id = 7,
    name = "Test Dizisi",
    originalName = "Test Show",
    firstAirDate = "2024-02-01",
    lastAirDate = "2024-03-01",
    status = "Returning Series",
    numberOfSeasons = 2,
    numberOfEpisodes = 4,
    overview = "Uzun bir dizi açıklaması. ".repeat(30),
    rating = 8.2,
    voteCount = 100,
    genres = listOf("Dram"),
    genreIds = listOf(18),
    cast = listOf("Oyuncu Bir"),
    creators = listOf("Yaratıcı"),
    posterUrl = null,
    backdropUrl = null,
    externalIds = TmdbExternalIds(imdbId = "tt1234567", tvdbId = 42),
    seasons = listOf(
        TmdbSeasonSummary(0, specialName, null, null, null, 1),
        TmdbSeasonSummary(1, "Sezon 1", null, null, null, 1),
        TmdbSeasonSummary(2, "Sezon 2", null, null, null, 1),
    ),
)
