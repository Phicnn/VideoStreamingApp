package com.beswatch.app.ui.tmdb

import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.descendants
import com.beswatch.app.R
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.data.web.VerifiedWebPage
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
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import com.beswatch.app.ui.web.WebPlaybackActivity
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TmdbMovieDetailsActivityTest {
    private fun movie(overview: String = "Turkish overview.") = TmdbMovie(
        id = 42,
        title = "Film",
        originalTitle = "The Film",
        year = "2024",
        overview = overview,
        rating = 7.3,
        voteCount = 123,
        genres = listOf("Dram", "Aksiyon"),
        cast = listOf("Actor One", "Actor Two"),
        directors = listOf("Director"),
        posterUrl = null,
        backdropUrl = null,
        runtimeMinutes = 135,
    )

    private fun screen(movieId: Int = 42): Pair<org.robolectric.android.controller.ActivityController<Fixture>, Fixture> {
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            Intent(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext, Fixture::class.java)
                .putExtra(TmdbMovieDetailsActivity.EXTRA_TMDB_ID, movieId),
        ).setup().visible()
        layout(controller.get())
        return controller to controller.get()
    }

    @Before fun reset() {
        Fixture.movie = movie()
        Fixture.favorite = false
        Fixture.failure = null
        Fixture.saves = 0
        Fixture.progressMs = 0L
        Fixture.verifiedPage = null
        Fixture.discoverySources = emptyList()
        Fixture.discoveryAdapter = null
        Fixture.candidateProvider = null
        Fixture.playbackResolver = null
        PlaybackResolverRegistry.clear()
        PlaybackSessionStore.clear()
    }

    @Test fun supportedFixtureAdapterShowsPageFoundButNeverEnablesPlay() {
        Fixture.discoverySources = listOf(
            WebDiscoverySource(
                key = "web-fixture",
                label = "Web · example.com",
                url = "https://example.com/",
                support = WebSourceSupport(
                    adapterId = "fixture",
                    reachability = WebReachability.REACHABLE,
                    autoSearch = WebAutoSearch.SUPPORTED,
                    permission = WebPermission.GRANTED,
                ),
            )
        )
        Fixture.discoveryAdapter = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("example.com")
            override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest) =
                DiscoveryHit("Film", "The Film", "2024", null, "https://example.com/movie")
        }
        val (controller, activity) = screen()
        val row = activity.findViewById<ViewGroup>(R.id.tmdbDiscoveryRows).getChildAt(0) as TextView
        assertTrue(row.text.contains(activity.getString(R.string.tmdb_source_discovery_found)))
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test fun authorizedProviderEnablesPlayAndPassesOnlyAnOpaqueSessionId() {
        Fixture.discoverySources = listOf(
            WebDiscoverySource(
                key = "web-fixture",
                label = "Web · example.com",
                url = "https://example.com/",
                support = WebSourceSupport(
                    adapterId = "fixture",
                    reachability = WebReachability.REACHABLE,
                    autoSearch = WebAutoSearch.SUPPORTED,
                    permission = WebPermission.GRANTED,
                ),
            )
        )
        Fixture.discoveryAdapter = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("example.com")
            override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest) =
                DiscoveryHit("Film", "The Film", "2024", null, "https://example.com/movie")
        }
        Fixture.candidateProvider = object : PlaybackCandidateProvider {
            override fun candidateFor(sourceKey: String, movieTmdbId: Int, discovery: com.beswatch.app.data.discovery.WebDiscoveryResult) =
                PlaybackCandidate(
                    candidateId = "fixture-candidate",
                    sourceKey = sourceKey,
                    tmdbKey = "tmdb:movie:$movieTmdbId",
                    pageUrl = discovery.pageUrl.orEmpty(),
                    capability = PlaybackCapability.DIRECT_HLS,
                    resolverId = "fixture-resolver",
                    authorization = PlaybackAuthorization.GRANTED,
                    allowedHosts = setOf("example.com"),
                )
        }
        Fixture.playbackResolver = object : PlaybackResolver {
            override val id = "fixture-resolver"
            override suspend fun resolve(candidate: PlaybackCandidate) =
                ResolvedPlayback("https://example.com/movie.m3u8", "application/x-mpegURL",
                    candidateId = candidate.candidateId, allowedHosts = setOf("example.com"))
        }
        PlaybackResolverRegistry.register(Fixture.playbackResolver!!)
        PlaybackSessionStore.clear()
        val (controller, activity) = screen()
        val play = activity.findViewById<Button>(R.id.tmdbDetailsPlay)
        assertTrue(play.isEnabled)
        play.performClick()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(ArchivePlayerActivity::class.java.name, started.component?.className)
        assertTrue(started.hasExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION))
        assertFalse(started.hasExtra(ArchivePlayerActivity.EXTRA_STREAM))
        val session = PlaybackSessionStore.get(started.getStringExtra(ArchivePlayerActivity.EXTRA_PLAYBACK_SESSION).orEmpty())
        assertEquals("fixture-candidate", session?.candidates?.single()?.candidateId)
        assertEquals("fixture-resolver", session?.resolverId)
        PlaybackSessionStore.clear()
        PlaybackResolverRegistry.clear()
        controller.pause().stop().destroy()
    }

    @Test fun noRegisteredWebSourceShowsAnEmptyDiscoverySectionWithoutPlayback() {
        val (controller, activity) = screen()
        assertEquals(activity.getString(R.string.tmdb_source_discovery_empty), activity.findViewById<TextView>(R.id.tmdbDiscoveryStatus).text.toString())
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test fun unsupportedWebSourceShowsItsStatusAndNeverEnablesPlay() {
        Fixture.discoverySources = listOf(
            WebDiscoverySource(
                key = "web-fixture",
                label = "Web · fixture.test",
                url = "https://fixture.test/",
                support = WebSourceSupport.adapterless(),
            )
        )
        val (controller, activity) = screen()
        val rows = activity.findViewById<ViewGroup>(R.id.tmdbDiscoveryRows)
        assertEquals(1, rows.childCount)
        val row = rows.getChildAt(0) as TextView
        assertTrue(row.text.contains(activity.getString(R.string.tmdb_source_discovery_unsupported)))
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneDetailsScrollAndBackRemainUsable() {
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbDetailsScroll).isShown)
        assertEquals("Film", activity.findViewById<TextView>(R.id.tmdbDetailsTitle).text.toString())
        assertEquals(
            LinearLayout.VERTICAL,
            activity.findViewById<LinearLayout>(R.id.tmdbDetailsPresentation).orientation
        )
        assertEquals(
            LinearLayout.VERTICAL,
            activity.findViewById<LinearLayout>(R.id.tmdbDetailsActions).orientation
        )
        assertTrue(activity.findViewById<View>(R.id.tmdbDetailsPoster).width >= 112)
        activity.findViewById<View>(R.id.tmdbDetailsBack).performClick()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test fun missingOrInvalidRuntimeIsNotRendered() {
        Fixture.movie = movie().copy(runtimeMinutes = null)
        val (first, firstActivity) = screen()
        assertFalse(firstActivity.findViewById<View>(R.id.tmdbDetailsRuntime).isShown)
        first.pause().stop().destroy()

        Fixture.movie = movie().copy(runtimeMinutes = 0)
        val (second, secondActivity) = screen()
        assertFalse(secondActivity.findViewById<View>(R.id.tmdbDetailsRuntime).isShown)
        second.pause().stop().destroy()
    }

    @Test fun wideLayoutKeepsLargePosterAndStackedActionRows() {
        val (controller, activity) = screen()
        assertEquals(
            LinearLayout.HORIZONTAL,
            activity.findViewById<LinearLayout>(R.id.tmdbDetailsPresentation).orientation
        )
        assertEquals(
            LinearLayout.VERTICAL,
            activity.findViewById<LinearLayout>(R.id.tmdbDetailsActions).orientation
        )
        assertEquals(
            LinearLayout.HORIZONTAL,
            activity.findViewById<LinearLayout>(R.id.tmdbDetailsPrimaryRow).orientation
        )
        assertEquals(
            LinearLayout.HORIZONTAL,
            activity.findViewById<LinearLayout>(R.id.tmdbDetailsSecondaryRow).orientation
        )
        assertEquals(
            LinearLayout.HORIZONTAL,
            activity.findViewById<LinearLayout>(R.id.tmdbDetailsSourceRow).orientation
        )
        assertTrue(activity.findViewById<View>(R.id.tmdbDetailsPoster).width >= 200)
        controller.pause().stop().destroy()
    }

    @Test fun tvUnconfirmedDiscoveredSourceEnablesPlayWithoutManualConfirmation() {
        val id = 4242
        Fixture.movie = movie().copy(
            id = id,
            title = "Source Film",
            originalTitle = "Source Film",
            year = "2024",
        )
        val context = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation().targetContext
        val source = com.beswatch.app.data.web.FilmSource(
            tmdbId = id,
            title = "Source Film",
            year = "2024",
            providerId = "fullhd",
            providerName = "FullHD Filmizlesene",
            pageUrl = "https://www.fullhdfilmizlesene.now/film/source-film/",
            filmMatchVerified = true,
            playbackUserConfirmed = false,
            playbackTechnicallyConfirmed = false,
            lastVerifiedAt = 1L,
            origin = com.beswatch.app.data.web.FilmSourceOrigin.DISCOVERED,
            discoveryMethod = "AUTOCOMPLETE",
        )
        assertTrue(
            com.beswatch.app.data.web.FilmSourceStore(context)
                .upsertDiscovered(source).isSuccess,
        )

        val (controller, activity) = screen(id)

        assertTrue(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)
        assertFalse(
            com.beswatch.app.data.web.FilmSourceStore(context)
                .findById(source.id)!!.playbackUserConfirmed,
        )
        controller.pause().stop().destroy()
    }

    @Test fun tvDiscoveredSourceFollowsSiteEnabledDeletedAndUnreadableState() {
        val id = 4244
        Fixture.movie = movie().copy(
            id = id,
            title = "Site Eligibility Film",
            originalTitle = "Site Eligibility Film",
            year = "2024",
        )
        val context = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation().targetContext
        val sitePrefs = context.getSharedPreferences("site_source_registry", android.content.Context.MODE_PRIVATE)
        val siteStore = com.beswatch.app.data.web.SiteSourceStore(sitePrefs)
        val site = com.beswatch.app.data.web.SiteSourceFactory
            .fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        val source = com.beswatch.app.data.web.FilmSource(
            tmdbId = id,
            title = "Site Eligibility Film",
            year = "2024",
            providerId = "fullhd",
            providerName = "FullHD Filmizlesene",
            pageUrl = "https://www.fullhdfilmizlesene.now/film/site-eligibility-film/",
            filmMatchVerified = true,
            playbackUserConfirmed = false,
            playbackTechnicallyConfirmed = false,
            lastVerifiedAt = 1L,
            origin = com.beswatch.app.data.web.FilmSourceOrigin.DISCOVERED,
            discoveryMethod = "AUTOCOMPLETE",
        )
        assertTrue(
            com.beswatch.app.data.web.FilmSourceStore(context)
                .upsertDiscovered(source).isSuccess,
        )
        sitePrefs.edit().clear().commit()

        fun playEnabled(): Boolean {
            val (controller, activity) = screen(id)
            val enabled = activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled
            controller.pause().stop().destroy()
            return enabled
        }

        try {
            // No site document is legacy/initial data, not proof of deletion.
            assertTrue(playEnabled())

            assertTrue(siteStore.upsert(site).isSuccess)
            assertTrue(playEnabled())

            assertTrue(siteStore.setEnabled(site.sourceId, false).isSuccess)
            assertFalse(playEnabled())

            assertTrue(siteStore.setEnabled(site.sourceId, true).isSuccess)
            assertTrue(playEnabled())

            assertTrue(siteStore.delete(site.sourceId).isSuccess)
            assertFalse(playEnabled())

            val corrupt = "{broken"
            assertTrue(sitePrefs.edit().putString(
                com.beswatch.app.data.web.SiteSourceStore.DOCUMENT,
                corrupt,
            ).commit())
            assertTrue(playEnabled())
            assertEquals(corrupt, sitePrefs.getString(
                com.beswatch.app.data.web.SiteSourceStore.DOCUMENT,
                null,
            ))
        } finally {
            sitePrefs.edit().clear().commit()
        }
    }

    @Test fun tvManualSourceIgnoresDisabledAndDeletedSite() {
        val id = 4245
        Fixture.movie = movie().copy(
            id = id,
            title = "Manual Source Film",
            originalTitle = "Manual Source Film",
            year = "2024",
        )
        val context = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation().targetContext
        val sitePrefs = context.getSharedPreferences("site_source_registry", android.content.Context.MODE_PRIVATE)
        val siteStore = com.beswatch.app.data.web.SiteSourceStore(sitePrefs)
        val site = com.beswatch.app.data.web.SiteSourceFactory
            .fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        val source = com.beswatch.app.data.web.FilmSource(
            tmdbId = id,
            title = "Manual Source Film",
            year = "2024",
            providerId = "fullhd",
            providerName = "FullHD Filmizlesene",
            pageUrl = "https://www.fullhdfilmizlesene.now/film/manual-source-film/",
            filmMatchVerified = true,
            playbackUserConfirmed = false,
            playbackTechnicallyConfirmed = false,
            lastVerifiedAt = 1L,
            origin = com.beswatch.app.data.web.FilmSourceOrigin.MANUAL,
        )
        assertTrue(
            com.beswatch.app.data.web.FilmSourceStore(context)
                .upsert(source).isSuccess,
        )
        sitePrefs.edit().clear().commit()

        fun playEnabled(): Boolean {
            val (controller, activity) = screen(id)
            val enabled = activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled
            controller.pause().stop().destroy()
            return enabled
        }

        try {
            assertTrue(siteStore.upsert(site).isSuccess)
            assertTrue(siteStore.setEnabled(site.sourceId, false).isSuccess)
            assertTrue(playEnabled())
            assertTrue(siteStore.delete(site.sourceId).isSuccess)
            assertTrue(playEnabled())
        } finally {
            sitePrefs.edit().clear().commit()
        }
    }

    @Test fun phoneUnconfirmedDiscoveredSourceKeepsPlayDisabled() {
        val id = 4243
        Fixture.movie = movie().copy(
            id = id,
            title = "Phone Source Film",
            originalTitle = "Phone Source Film",
            year = "2024",
        )
        val context = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation().targetContext
        val source = com.beswatch.app.data.web.FilmSource(
            tmdbId = id,
            title = "Phone Source Film",
            year = "2024",
            providerId = "fullhd",
            providerName = "FullHD Filmizlesene",
            pageUrl = "https://www.fullhdfilmizlesene.now/film/phone-source-film/",
            filmMatchVerified = true,
            playbackUserConfirmed = false,
            playbackTechnicallyConfirmed = false,
            lastVerifiedAt = 1L,
            origin = com.beswatch.app.data.web.FilmSourceOrigin.DISCOVERED,
            discoveryMethod = "AUTOCOMPLETE",
        )
        assertTrue(
            com.beswatch.app.data.web.FilmSourceStore(context)
                .upsertDiscovered(source).isSuccess,
        )

        org.robolectric.RuntimeEnvironment.setQualifiers("w360dp-h640dp")
        try {
            val (controller, activity) = screen(id)
            assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)
            controller.pause().stop().destroy()
        } finally {
            org.robolectric.RuntimeEnvironment.setQualifiers("w960dp-h540dp-television-mdpi")
        }
    }

    @Test fun noProgressShowsOnePrimaryPlayActionAndNoFakeProgress() {
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbDetailsPlay).isShown)
        assertFalse(activity.findViewById<View>(R.id.tmdbDetailsContinue).isShown)
        assertFalse(activity.findViewById<View>(R.id.tmdbDetailsRestart).isShown)
        assertFalse(activity.findViewById<View>(R.id.tmdbDetailsProgressBlock).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun progressShowsContinueAndRestartButHidesTheDuplicatePlayButton() {
        Fixture.progressMs = 361_000L
        val (controller, activity) = screen()
        val play = activity.findViewById<View>(R.id.tmdbDetailsPlay)
        val continueButton = activity.findViewById<View>(R.id.tmdbDetailsContinue)
        val restart = activity.findViewById<View>(R.id.tmdbDetailsRestart)
        assertFalse(play.isShown)
        assertTrue(continueButton.isShown)
        assertTrue(restart.isShown)
        assertFalse(continueButton.isEnabled)
        assertFalse(restart.isEnabled)
        assertTrue(activity.findViewById<View>(R.id.tmdbDetailsProgressBlock).isShown)
        assertTrue(
            activity.findViewById<TextView>(R.id.tmdbDetailsProgressLabel)
                .text.toString().contains("6:01")
        )
        controller.pause().stop().destroy()
    }

    @Test fun myListEntryAloneReadsStoredProgressAndResumeRestartCarryTheirStartPositions() {
        val context = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation().targetContext
        context.getSharedPreferences("film_source_registry", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        Fixture.progressMs = 361_000L
        Fixture.verifiedPage = VerifiedWebPage(
            tmdbId = 42,
            title = "Film",
            year = "2024",
            pageUrl = "https://www.fullhdfilmizlesene.now/film/film-2024/",
        )
        // Exactly the intent ArchiveMyListActivity starts: only the TMDb id, no position or entry flag.
        val controller = Robolectric.buildActivity(
            Fixture::class.java,
            TmdbMovieDetailsActivity.intent(context, 42),
        ).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertEquals(setOf(TmdbMovieDetailsActivity.EXTRA_TMDB_ID), activity.intent.extras!!.keySet())

        val play = activity.findViewById<View>(R.id.tmdbDetailsPlay)
        val continueButton = activity.findViewById<Button>(R.id.tmdbDetailsContinue)
        val restart = activity.findViewById<Button>(R.id.tmdbDetailsRestart)
        assertFalse(play.isShown)
        assertTrue(continueButton.isShown && continueButton.isEnabled)
        assertTrue(restart.isShown && restart.isEnabled)

        continueButton.performClick(); shadowOf(Looper.getMainLooper()).idle()
        var started = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(WebPlaybackActivity::class.java.name, started.component?.className)
        assertEquals(361_000L, started.getLongExtra(WebPlaybackActivity.EXTRA_START_POSITION_MS, -1L))

        restart.performClick(); shadowOf(Looper.getMainLooper()).idle()
        started = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(WebPlaybackActivity::class.java.name, started.component?.className)
        assertEquals(0L, started.getLongExtra(WebPlaybackActivity.EXTRA_START_POSITION_MS, -1L))
        controller.pause().stop().destroy()
    }

    @Test fun metadataAndUnavailablePlaybackAreRenderedHonestly() {
        val (controller, activity) = screen()
        val root = activity.findViewById<View>(R.id.tmdbDetailsScroll)
        assertTrue(root.isShown)
        assertTrue((root as ViewGroup).descendants.filterIsInstance<TextView>()
            .none { it.text.toString() == activity.getString(R.string.tmdb_notice) })
        assertEquals("Film", activity.findViewById<TextView>(R.id.tmdbDetailsTitle).text.toString())
        assertEquals(activity.getString(R.string.tmdb_original_title, "The Film"), activity.findViewById<TextView>(R.id.tmdbDetailsOriginal).text.toString())
        assertEquals(activity.getString(R.string.tmdb_year, "2024"), activity.findViewById<TextView>(R.id.tmdbDetailsYear).text.toString())
        assertEquals(
            activity.getString(R.string.tmdb_runtime, activity.getString(R.string.tmdb_runtime_hours_minutes, 2, 15)),
            activity.findViewById<TextView>(R.id.tmdbDetailsRuntime).text.toString()
        )
        assertEquals(activity.getString(R.string.tmdb_rating, 7.3, 123), activity.findViewById<TextView>(R.id.tmdbDetailsRating).text.toString())
        assertEquals("Turkish overview.", activity.findViewById<TextView>(R.id.tmdbDetailsOverview).text.toString())
        assertEquals(activity.getString(R.string.tmdb_director, "Director"), activity.findViewById<TextView>(R.id.tmdbDetailsDirector).text.toString())
        assertEquals(activity.getString(R.string.tmdb_cast, "Actor One, Actor Two"), activity.findViewById<TextView>(R.id.tmdbDetailsCast).text.toString())
        assertEquals(2, activity.findViewById<android.view.ViewGroup>(R.id.tmdbDetailsGenres).childCount)

        val play = activity.findViewById<Button>(R.id.tmdbDetailsPlay)
        assertFalse(play.isEnabled)
        assertEquals(activity.getString(R.string.tmdb_play_unavailable_note), activity.findViewById<TextView>(R.id.tmdbDetailsPlayNote).text.toString())
        assertEquals(activity.getString(R.string.tmdb_favorite_add), activity.findViewById<Button>(R.id.tmdbDetailsFavorite).text.toString())
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    @Test fun favoriteToggleAndRecreationKeepTmdbFavoriteState() {
        val (controller, activity) = screen()
        activity.findViewById<Button>(R.id.tmdbDetailsFavorite).performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(Fixture.favorite)
        assertEquals(activity.getString(R.string.tmdb_favorite_remove), activity.findViewById<Button>(R.id.tmdbDetailsFavorite).text.toString())
        controller.pause().saveInstanceState(android.os.Bundle()).stop().destroy()

        val (second, recreated) = screen()
        assertTrue(Fixture.favorite)
        assertEquals(recreated.getString(R.string.tmdb_favorite_remove), recreated.findViewById<Button>(R.id.tmdbDetailsFavorite).text.toString())
        second.pause().stop().destroy()
    }

    @Test fun longOverviewCanExpandAndCollapse() {
        Fixture.movie = movie("Uzun aÃ§Ä±klama ".repeat(30))
        val (controller, activity) = screen()
        val toggle = activity.findViewById<Button>(R.id.tmdbDetailsSummaryToggle)
        assertEquals(View.VISIBLE, toggle.visibility)
        toggle.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Int.MAX_VALUE, activity.findViewById<TextView>(R.id.tmdbDetailsOverview).maxLines)
        assertEquals(activity.getString(R.string.archive_summary_collapse), toggle.text.toString())
        toggle.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, activity.findViewById<TextView>(R.id.tmdbDetailsOverview).maxLines)
        controller.pause().stop().destroy()
    }

    @Test fun detailFailureShowsSafeRetryAndRecovers() {
        Fixture.failure = TmdbCatalogException.Network
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<TextView>(R.id.tmdbDetailsStatus).isShown)
        assertEquals(activity.getString(R.string.tmdb_details_network_error), activity.findViewById<TextView>(R.id.tmdbDetailsStatus).text.toString())
        assertTrue(activity.findViewById<Button>(R.id.tmdbDetailsRetry).isShown)
        assertFalse(activity.findViewById<Button>(R.id.tmdbDetailsPlay).isEnabled)

        Fixture.failure = null
        activity.findViewById<Button>(R.id.tmdbDetailsRetry).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.findViewById<View>(R.id.tmdbDetailsContent).isShown)
        assertEquals("Film", activity.findViewById<TextView>(R.id.tmdbDetailsTitle).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun focusStartsAtBackAndSkippedPlayNeverStartsAnActivity() {
        val (controller, activity) = screen()
        assertTrue(activity.findViewById<View>(R.id.tmdbDetailsBack).hasFocus())
        val favorite = activity.findViewById<Button>(R.id.tmdbDetailsFavorite)
        assertTrue(favorite.requestFocus())
        assertTrue(favorite.hasFocus())
        val play = activity.findViewById<Button>(R.id.tmdbDetailsPlay)
        assertFalse(play.isEnabled)
        assertFalse(play.requestFocus())
        play.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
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

    class Fixture : TmdbMovieDetailsActivity() {
        override suspend fun loadMovie(id: Int): TmdbMovie = failure?.let { throw it } ?: requireNotNull(movie)
        override suspend fun loadFavorite(id: Int): Boolean = favorite
        override suspend fun loadMovieProgress(id: Int): Long = progressMs
        override fun verifiedWebPage(movie: TmdbMovie): VerifiedWebPage? = verifiedPage
        override suspend fun saveFavorite(id: Int, title: String, posterUrl: String?, favorite: Boolean): Result<Unit> {
            saves++
            Companion.favorite = favorite
            return Result.success(Unit)
        }
        override suspend fun loadImage(url: String): android.graphics.Bitmap? = null
        override fun readDiscoverySources(): List<WebDiscoverySource> = discoverySources
        override fun createDiscoveryAdapters(): List<WebDiscoveryAdapter> = listOfNotNull(discoveryAdapter)
        override fun createPlaybackCandidateProvider(): PlaybackCandidateProvider? = candidateProvider
        override suspend fun resolveDiscoveryHost(host: String): List<String> = listOf("93.184.216.34")

        companion object {
            var movie: TmdbMovie? = null
            var favorite = false
            var failure: TmdbCatalogException? = null
            var saves = 0
            var progressMs = 0L
            var verifiedPage: VerifiedWebPage? = null
            var discoverySources: List<WebDiscoverySource> = emptyList()
            var discoveryAdapter: WebDiscoveryAdapter? = null
            var candidateProvider: PlaybackCandidateProvider? = null
            var playbackResolver: PlaybackResolver? = null
        }
    }
}

