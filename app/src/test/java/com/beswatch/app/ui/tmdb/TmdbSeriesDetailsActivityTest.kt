package com.beswatch.app.ui.tmdb

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.descendants
import com.beswatch.app.R
import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.discovery.DiscoveryHit
import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoveryAdapter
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred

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

    private fun screen(): Pair<org.robolectric.android.controller.ActivityController<Fixture>, Fixture> {
        val intent = TmdbSeriesDetailsActivity.intent(
            org.robolectric.RuntimeEnvironment.getApplication(),
            7,
        )
        val controller = Robolectric.buildActivity(Fixture::class.java, intent).setup().visible()
        layout(controller.get())
        return controller to controller.get()
    }

    private fun layout(activity: Fixture) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        repeat(4) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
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
        Fixture.favoriteState = false
        Fixture.failure = null
        Fixture.gateSeason = null
        Fixture.gate = null
        Fixture.episodeProgress = 0L
        Fixture.sources = emptyList()
        Fixture.adapter = null
        Fixture.provider = null
        Fixture.progressCalls = 0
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
            buttons.first { it.tag == 0 }.text.toString(),
        )
        assertEquals("S1 | 1", buttons.first { it.tag == 1 }.text.toString())
        assertEquals("S2 | 1", buttons.first { it.tag == 2 }.text.toString())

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
        assertEquals("1. Sezon 2 Bölümü", episodeRows(activity).single()
            .findViewById<TextView>(R.id.episodeTitle).text.toString())
        Fixture.gate!!.complete(Unit); idle(activity)
        assertEquals(1, episodeRows(activity).size)
        assertEquals("1. Sezon 2 Bölümü", episodeRows(activity).single()
            .findViewById<TextView>(R.id.episodeTitle).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun episodePlayIsDisabledAndNeverFocusable() {
        val (controller, activity) = screen()
        val row = episodeRows(activity).first()
        val play = row.findViewById<Button>(R.id.episodePlay)
        assertFalse(play.isEnabled)
        assertFalse(play.isFocusable)
        assertTrue(row.findViewById<View>(R.id.episodePlayNote).isShown)
        assertTrue((row.findViewById<TextView>(R.id.episodePlayNote).text)
            .contains(activity.getString(R.string.tmdb_series_play_unavailable)))
        assertEquals("1. Sezon 1 Bölümü", row.findViewById<TextView>(R.id.episodeTitle).text.toString())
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
        assertTrue(row.findViewById<View>(R.id.episodePlayNote).isShown)
        assertTrue(row.findViewById<View>(R.id.episodeSourceStatus).isShown)
        assertTrue(row.findViewById<TextView>(R.id.episodeSourceStatus).text
            .contains(activity.getString(R.string.tmdb_source_discovery_empty)))
        controller.pause().stop().destroy()
    }

    @Test fun lastOpenedEpisodeCardShowsVerifiedPositionWithoutFakeWhenUnknown() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        context.getSharedPreferences("series_resume_state", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        com.beswatch.app.data.library.SeriesResumeStore(context).save(7, 2, 5)
        Fixture.episodeProgress = 24_000L
        val (controller, activity) = screen()
        idle(activity)
        assertTrue(activity.findViewById<View>(R.id.tmdbSeriesResumeCard).isShown)
        assertEquals(
            "Sezon 2 / Bölüm 5",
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
        assertTrue(status.text.contains(activity.getString(R.string.tmdb_episode_discovery_found)))
        assertFalse(row.findViewById<Button>(R.id.episodePlay).isEnabled)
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

    class Fixture : TmdbSeriesDetailsActivity() {
        override suspend fun loadSeries(id: Int): TmdbSeries {
            failure?.let { throw it }
            return fixtureSeries(specialName)
        }

        override suspend fun loadSeason(seriesId: Int, seasonNumber: Int): TmdbSeason {
            calls += seasonNumber
            if (seasonNumber == gateSeason) gate?.await()
            return fixtureSeason(seasonNumber)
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
            return episodeProgress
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

private fun fixtureSeason(season: Int): TmdbSeason = TmdbSeason(
    seriesId = 7,
    seasonNumber = season,
    name = if (season == 0) "Specials" else "Sezon $season",
    overview = null,
    airDate = null,
    posterUrl = null,
    cast = emptyList(),
    episodes = listOf(fixtureEpisode(season, 1)),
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
