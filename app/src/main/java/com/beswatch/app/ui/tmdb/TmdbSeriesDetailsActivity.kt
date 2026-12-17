package com.beswatch.app.ui.tmdb

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.text.TextUtils
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoveryAdapter
import com.beswatch.app.data.discovery.WebDiscoveryCoordinator
import com.beswatch.app.data.discovery.WebDiscoveryResult
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.discovery.WebDiscoveryStatus
import com.beswatch.app.data.library.EpisodeRef
import com.beswatch.app.data.library.EpisodeTitleFormatter
import com.beswatch.app.data.library.SeriesResumeStore
import com.beswatch.app.data.library.TmdbLibraryKey
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCandidateProvider
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackState
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.stremio.StremioPlaybackSupport
import com.beswatch.app.ui.web.WebPlaybackActivity
import com.beswatch.app.ui.web.WebPlaybackPage
import com.beswatch.app.ui.web.WebPlaybackPageStore
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbEpisode
import com.beswatch.app.data.tmdb.TmdbSeason
import com.beswatch.app.data.tmdb.TmdbSeasonSummary
import com.beswatch.app.data.tmdb.TmdbSeries
import com.beswatch.app.data.tmdb.TmdbTvRepository
import com.beswatch.app.databinding.ActivityTmdbSeriesDetailsBinding
import com.beswatch.app.databinding.ItemTmdbEpisodeBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

open class TmdbSeriesDetailsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTmdbSeriesDetailsBinding
    private val repository by lazy { createRepository() }
    private val library by lazy { createLibraryStore() }
    private val imageLoader by lazy { ArchiveThumbnailLoader() }
    private val resumeStore by lazy { SeriesResumeStore(this) }
    private var lastEpisode: EpisodeRef? = null
    private var lastEpisodeProgress = 0L
    private var pendingAutoPlay: Pair<EpisodeRef, Long>? = null
    private var initialControlFocused = false
    private var wide = false
    private var userInteracted = false
    private var browserState: Bundle? = null
    private var playingEpisodeKey: String? = null
    private var playerReturnPending = false
    private var pendingPlayerNavigation: String? = null
    private var playerOutcome: Pair<String, Boolean>? = null
    private var expandedEpisodeKey: String? = null
    private var searchingEpisodeKey: String? = null

    private var series: TmdbSeries? = null
    private var favorite = false
    private var savingFavorite = false
    private var summaryExpanded = false
    private var summaryOverflows = false
    private var selectedSeasonNumber: Int? = null
    private var selectedSeason: TmdbSeriesSeason? = null
    private var seriesRequest: Job? = null
    private var seasonRequest: Job? = null
    private var seriesGeneration = 0
    private var seasonGeneration = 0
    private var episodeDiscoveryJob: Job? = null
    private var episodeDiscoveryGeneration = 0
    private var selectedEpisodeKey: String? = null
    private val episodeRows = LinkedHashMap<String, ItemTmdbEpisodeBinding>()
    private val episodeValues = LinkedHashMap<String, TmdbEpisode>()
    private val episodeProgress = LinkedHashMap<String, Long>()
    private val episodeCandidates = LinkedHashMap<String, MutableList<PlaybackCandidate>>()
    private val episodeWebPages = LinkedHashMap<String, String>()
    private val episodeWebPlaybackResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val navigation = result.data?.getStringExtra(WebPlaybackActivity.RESULT_NAV)
        if (navigation == WebPlaybackActivity.NAV_NEXT) {
            returnFromPlayer(ArchivePlayerActivity.EPISODE_NAV_NEXT)
        } else {
            returnFromPlayer()
        }
    }
    private val playbackResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val navigation = result.data?.getStringExtra(ArchivePlayerActivity.RESULT_EPISODE_NAV)
        val confirmed = result.data?.getStringExtra(ArchivePlayerActivity.RESULT_PLAYBACK_STATE) ==
            PlaybackState.PLAYBACK_CONFIRMED.name
        returnFromPlayer(navigation, confirmed.takeIf { navigation == null })
    }

    protected open fun createRepository(): TmdbTvRepository = TmdbTvRepository()
    protected open fun createLibraryStore(): TmdbLibraryStore = TmdbLibraryStore(this)
    protected open fun createDiscoveryAdapters(): List<WebDiscoveryAdapter> =
        com.beswatch.app.data.discovery.SiteDiscoveryAdapters.all
    protected open fun createPlaybackCandidateProvider(): PlaybackCandidateProvider? =
        PlaybackCandidateProviders.production()
    protected open suspend fun resolveDiscoveryHost(host: String): List<String> =
        withContext(Dispatchers.IO) { InetAddress.getAllByName(host).mapNotNull { it.hostAddress } }
    protected open fun readDiscoverySources(): List<WebDiscoverySource> {
        val sites = com.beswatch.app.data.web.SiteSourceStore(this).enabled()
            .filter { site ->
                com.beswatch.app.data.catalog.ContentCategory.TV_SERIES in site.contentCategories ||
                    site.providerId == com.beswatch.app.data.web.WebProviders.DIZIYOU.id
            }
        if (sites.isNotEmpty()) {
            return sites.take(WebDiscoveryCoordinator.MAX_SOURCES).map { site ->
                val profile = com.beswatch.app.data.web.WebProviders.byId(site.providerId)
                WebDiscoverySource(
                    key = site.sourceId,
                    label = site.siteName,
                    url = site.baseUrl,
                    support = WebSourceSupport(
                        adapterId = profile?.discoveryAdapterId,
                        reachability = com.beswatch.app.data.catalog.WebReachability.REACHABLE,
                        autoSearch = if (profile?.discoveryAdapterId != null) {
                            com.beswatch.app.data.catalog.WebAutoSearch.SUPPORTED
                        } else {
                            com.beswatch.app.data.catalog.WebAutoSearch.UNSUPPORTED
                        },
                        permission = if (profile?.discoveryAdapterId != null) {
                            com.beswatch.app.data.catalog.WebPermission.GRANTED
                        } else {
                            com.beswatch.app.data.catalog.WebPermission.DENIED
                        },
                        playback = com.beswatch.app.data.catalog.WebPlaybackCapability.UNVERIFIED,
                    ),
                )
            }
        }
        return SourceRegistryStore(this).read()
            .asSequence()
            .filter { it.enabled && it.source.provider == HomeProvider.WEB }
            .take(WebDiscoveryCoordinator.MAX_SOURCES)
            .map {
                WebDiscoverySource(
                    key = it.source.key,
                    label = it.source.label,
                    url = it.source.url,
                    support = it.web ?: WebSourceSupport.adapterless(),
                )
            }
            .toList()
    }
    protected open suspend fun loadEpisodeProgress(
        seriesId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
    ): Long = library.loadEpisodeProgress(seriesId, seasonNumber, episodeNumber)

    protected open suspend fun loadSeries(id: Int): TmdbSeries = repository.series(id)
    protected open suspend fun loadSeason(seriesId: Int, seasonNumber: Int): TmdbSeason =
        repository.season(seriesId, seasonNumber)
    protected open suspend fun loadFavorite(id: Int): Boolean = library.isSeriesFavorite(id)
    protected open suspend fun saveFavorite(id: Int, title: String, posterUrl: String?, favorite: Boolean): Result<Unit> =
        library.setSeriesFavorite(id, title, posterUrl, favorite)
    protected open suspend fun loadImage(url: String): Bitmap? =
        if (url.startsWith("https://image.tmdb.org/t/p/")) imageLoader.loadUrl(url, sameOriginOnly = true) else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTmdbSeriesDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configureResponsiveLayout()
        ViewCompat.setAccessibilityHeading(binding.tmdbSeriesTitle, true)
        ViewCompat.setAccessibilityHeading(binding.tmdbSeriesSeasonsHeading, true)
        summaryExpanded = savedInstanceState?.getBoolean(KEY_SUMMARY, false) ?: false
        selectedSeasonNumber = savedInstanceState?.getInt(KEY_SEASON, NO_SEASON)
            ?.takeUnless { it == NO_SEASON }
        browserState = savedInstanceState?.getBundle(KEY_BROWSER)
        selectedEpisodeKey = browserState?.getString(KEY_SELECTED_EPISODE)
        expandedEpisodeKey = browserState?.getString(KEY_EXPANDED_EPISODE)
        playingEpisodeKey = savedInstanceState?.getString(KEY_PLAYING_EPISODE)
        playerReturnPending = savedInstanceState?.getBoolean(KEY_PLAYER_RETURN_PENDING) == true
        pendingPlayerNavigation = savedInstanceState?.getString(KEY_PLAYER_NAVIGATION)
        savedInstanceState?.getString(KEY_PLAYER_OUTCOME)?.let { key ->
            playerOutcome = key to savedInstanceState.getBoolean(KEY_PLAYER_CONFIRMED)
        }

        val targetSeason = intent.getIntExtra(EXTRA_TARGET_SEASON, -1)
        val targetEpisode = intent.getIntExtra(EXTRA_TARGET_EPISODE, -1)
        val targetPosition = intent.getLongExtra(EXTRA_TARGET_POSITION, 0L).coerceAtLeast(0L)
        if (targetSeason >= 0 && targetEpisode >= 0) {
            lastEpisode = EpisodeRef(targetSeason, targetEpisode)
            lastEpisodeProgress = targetPosition
            if (savedInstanceState == null) {
                selectedSeasonNumber = targetSeason
                pendingAutoPlay = EpisodeRef(targetSeason, targetEpisode) to targetPosition
            }
        }
        if (savedInstanceState != null) {
            val pendingSeason = savedInstanceState.getInt(KEY_PENDING_SEASON, -1)
            val pendingEpisode = savedInstanceState.getInt(KEY_PENDING_EPISODE, -1)
            if (pendingSeason >= 0 && pendingEpisode >= 0) {
                pendingAutoPlay = EpisodeRef(pendingSeason, pendingEpisode) to
                    savedInstanceState.getLong(KEY_PENDING_POSITION)
            }
        }
        binding.tmdbSeriesBack.setOnClickListener { finish() }
        binding.tmdbSeriesRetry.setOnClickListener { load() }
        binding.tmdbSeriesEpisodeRetry.setOnClickListener { selectedSeason?.let { loadSeason(it) } }
        binding.tmdbSeriesFavorite.setOnClickListener { toggleFavorite() }
        binding.tmdbSeriesResumeContinue.setOnClickListener { resumeLastEpisode(restart = false) }
        binding.tmdbSeriesResumeRestart.setOnClickListener { resumeLastEpisode(restart = true) }
        binding.tmdbSeriesResumeEpisodes.setOnClickListener { focusEpisodes() }
        binding.tmdbSeriesSummaryToggle.setOnClickListener {
            summaryExpanded = !summaryExpanded
            applySummary()
        }
        load()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && (event.keyCode in
                KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER)
        ) {
            userInteracted = true
            browserState = null
        }
        if (event.action == KeyEvent.ACTION_DOWN && wide && moveEpisodeActionFocus(event.keyCode)) return true
        if (event.action == KeyEvent.ACTION_DOWN &&
            (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER) &&
            currentFocus == null &&
            lastEpisode != null &&
            binding.tmdbSeriesResumeCard.isVisible
        ) {
            resumeLastEpisode(restart = false)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun moveEpisodeActionFocus(keyCode: Int): Boolean {
        if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return false
        val focused = currentFocus ?: window.decorView.findFocus() ?: binding.root.findFocus() ?: return false
        val row = episodeRows.values.firstOrNull { it.root === focused || it.episodePlay === focused } ?: return false
        val towardsAction = (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) ==
            (row.root.layoutDirection != View.LAYOUT_DIRECTION_RTL)
        return when {
            towardsAction && row.root === focused && row.episodePlay.isFocusable && row.episodePlay.isEnabled ->
                row.episodePlay.requestFocusFromTouch()
            !towardsAction && row.episodePlay === focused -> row.root.requestFocusFromTouch()
            else -> false
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            userInteracted = true
            browserState = null
        }
        return super.dispatchTouchEvent(event)
    }

    private fun configureResponsiveLayout() = with(binding) {
        wide = resources.configuration.screenWidthDp >= 600
        if (wide) {
            tmdbSeriesPresentation.gravity = android.view.Gravity.TOP
            tmdbSeriesPrimaryActions.gravity = android.view.Gravity.TOP
            tmdbSeriesFavorite.updateLayoutParams<LinearLayout.LayoutParams> { marginStart = dp(7) }
            if (resources.configuration.screenWidthDp >= 760) {
                tmdbSeriesActions.removeView(tmdbSeriesSecondaryActions)
                tmdbSeriesPrimaryActions.addView(
                    tmdbSeriesSecondaryActions,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { marginStart = dp(7) },
                )
            }
            tmdbSeriesBrowser.orientation = LinearLayout.HORIZONTAL
            tmdbSeriesSeasonsPane.updateLayoutParams<LinearLayout.LayoutParams> {
                width = dp(154)
                marginEnd = dp(13)
            }
            tmdbSeriesEpisodesPane.updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                weight = 1f
                topMargin = 0
            }
            tmdbSeriesSeasonsList.orientation = LinearLayout.VERTICAL
            tmdbSeriesSeasonsScroll.removeView(tmdbSeriesSeasonsList)
            tmdbSeriesSeasonsPane.removeView(tmdbSeriesSeasonsScroll)
            tmdbSeriesSeasonsPane.addView(
                tmdbSeriesSeasonsList,
                0,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        } else {
            for ((index, view) in listOf(tmdbSeriesSynopsis, tmdbSeriesActions).withIndex()) {
                tmdbSeriesInfo.removeView(view)
                tmdbSeriesContent.addView(view, index + 1)
            }
            tmdbSeriesPrimaryActions.orientation = LinearLayout.VERTICAL
            tmdbSeriesResumeCard.updateLayoutParams<LinearLayout.LayoutParams> {
                width = ViewGroup.LayoutParams.MATCH_PARENT
            }
            tmdbSeriesFavorite.updateLayoutParams<LinearLayout.LayoutParams> {
                width = ViewGroup.LayoutParams.MATCH_PARENT
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun load() {
        seriesRequest?.cancel()
        seasonRequest?.cancel()
        seriesGeneration++
        seasonGeneration++
        episodeDiscoveryGeneration++
        episodeDiscoveryJob?.cancel()
        episodeRows.clear()
        episodeValues.clear()
        episodeProgress.clear()
        episodeCandidates.clear()
        episodeWebPages.clear()
        searchingEpisodeKey = null
        series = null
        selectedSeason = null
        binding.tmdbSeriesContent.isVisible = false
        binding.tmdbSeriesProgress.isVisible = true
        binding.tmdbSeriesRetry.isVisible = false
        binding.tmdbSeriesStatus.isVisible = false
        binding.tmdbSeriesStatus.setText(R.string.tmdb_series_detail_loading)
        binding.tmdbSeriesFavorite.isEnabled = false
        favorite = false
        val id = intent.getIntExtra(EXTRA_SERIES_ID, 0)
        if (id <= 0) {
            showSeriesError(getString(R.string.tmdb_series_invalid_request))
            return
        }
        val current = seriesGeneration
        seriesRequest = lifecycleScope.launch {
            try {
                val loaded = loadSeries(id)
                if (current != seriesGeneration || isFinishing || isDestroyed) return@launch
                val isFavorite = loadFavorite(id)
                if (current != seriesGeneration || isFinishing || isDestroyed) return@launch
                series = loaded
                favorite = isFavorite
                binding.tmdbSeriesProgress.isVisible = false
                binding.tmdbSeriesContent.isVisible = true
                render(loaded)
                renderFavorite()
                loadArtwork(loaded, current)
                loadLastEpisode(loaded, current)
                selectInitialSeason(loaded)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == seriesGeneration) showSeriesError(detailError(failure))
            } catch (_: Exception) {
                if (current == seriesGeneration) showSeriesError(getString(R.string.tmdb_series_invalid_response))
            }
        }
    }

    private fun render(value: TmdbSeries) {
        binding.tmdbSeriesTitle.text = value.name
        if (value.originalName.isNotBlank() && value.originalName != value.name) {
            binding.tmdbSeriesOriginal.text = getString(R.string.tmdb_series_original, value.originalName)
            binding.tmdbSeriesOriginal.isVisible = true
        } else {
            binding.tmdbSeriesOriginal.isVisible = false
        }
        val metadata = listOfNotNull(
            value.firstAirDate?.take(4)?.takeIf { it.length == 4 },
            value.numberOfSeasons?.let { getString(R.string.tmdb_series_season_count, it) },
            value.rating?.takeIf { value.voteCount > 0 }?.let { getString(R.string.beswatch_series_rating, it) },
        )
        binding.tmdbSeriesMetadata.text = metadata.joinToString("  ·  ")
        binding.tmdbSeriesMetadata.isVisible = metadata.isNotEmpty()

        binding.tmdbSeriesGenres.removeAllViews()
        value.genres.take(8).forEach { name ->
            binding.tmdbSeriesGenres.addView(Chip(this).apply {
                text = name
                isClickable = false
                isFocusable = false
                isCheckable = false
                setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
                chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.app_surface)
                )
                chipStrokeColor = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.app_text_secondary)
                )
                chipStrokeWidth = resources.displayMetrics.density
                chipMinHeight = dp(21).toFloat()
                chipStartPadding = dp(6).toFloat()
                chipEndPadding = dp(6).toFloat()
                textStartPadding = 0f
                textEndPadding = 0f
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
                setEnsureMinTouchTargetSize(false)
                chipCornerRadius = dp(12).toFloat()
            })
        }
        binding.tmdbSeriesGenres.isVisible = value.genres.isNotEmpty()

        val overview = value.overview.orEmpty()
        binding.tmdbSeriesOverview.text = overview
        binding.tmdbSeriesOverview.isVisible = overview.isNotBlank()
        if (value.creators.isNotEmpty()) {
            binding.tmdbSeriesCreators.text = getString(R.string.tmdb_series_creators, value.creators.joinToString(", "))
            binding.tmdbSeriesCreators.isVisible = true
        } else {
            binding.tmdbSeriesCreators.isVisible = false
        }
        if (value.cast.isNotEmpty()) {
            binding.tmdbSeriesCast.text = getString(R.string.tmdb_series_cast, value.cast.joinToString(", "))
            binding.tmdbSeriesCast.isVisible = true
        } else {
            binding.tmdbSeriesCast.isVisible = false
        }
        binding.tmdbSeriesFavorite.isVisible = true
        binding.tmdbSeriesFavorite.isEnabled = true
        summaryOverflows = value.originalName.isNotBlank() && value.originalName != value.name ||
            value.creators.isNotEmpty() || value.cast.isNotEmpty()
        applySummary()
        if (overview.isNotBlank()) measureSummaryOverflow()
        renderSeasons(value)
    }

    private fun renderSeasons(value: TmdbSeries) {
        binding.tmdbSeriesSeasonsList.removeAllViews()
        if (value.seasons.isEmpty()) {
            binding.tmdbSeriesSeasonStatus.setText(R.string.tmdb_series_seasons_empty)
            binding.tmdbSeriesSeasonStatus.isVisible = true
            return
        }
        binding.tmdbSeriesSeasonStatus.isVisible = false
        for (season in value.seasons.sortedBy { it.seasonNumber }) {
            val button = Button(this).apply {
                id = View.generateViewId()
                styleSeasonButton()
                text = seasonDisplayLabel(season)
                contentDescription = seasonLabel(season)
                tag = season.seasonNumber
                isSelected = selectedSeasonNumber == season.seasonNumber
                setOnClickListener { selectSeason(season) }
            }
            val params = LinearLayout.LayoutParams(
                if (wide) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { if (wide) bottomMargin = dp(6) else marginEnd = dp(7) }
            binding.tmdbSeriesSeasonsList.addView(button, params)
        }
    }

    private fun seasonLabel(season: TmdbSeasonSummary): String {
        val parts = mutableListOf(if (season.seasonNumber == 0) "S0 | Specials" else "S${season.seasonNumber}")
        val name = season.name?.trim()?.takeIf {
            it.isNotBlank() &&
                it != "Specials" &&
                it != "Sezon ${season.seasonNumber}"
        }?.let {
            if (season.seasonNumber == 0 && it == SPECIAL_SEASON_MOJIBAKE) SPECIAL_SEASON_LABEL else it
        }
        if (name != null) parts += name
        season.episodeCount?.takeIf { it >= 0 }?.let { parts += it.toString() }
        return parts.joinToString(" | ")
    }

    private fun seasonDisplayLabel(season: TmdbSeasonSummary): String {
        if (season.seasonNumber == 0) {
            val special = getString(R.string.beswatch_series_season_label, 0, getString(R.string.beswatch_series_specials))
            val localized = season.name?.trim()?.takeUnless { it.isBlank() || it == "Specials" }
                ?.let { if (it == SPECIAL_SEASON_MOJIBAKE) SPECIAL_SEASON_LABEL else it }
            return listOfNotNull(special, localized).joinToString("\n")
        }
        val name = season.name?.trim()?.takeUnless { it.isBlank() || it == "Sezon ${season.seasonNumber}" }
            ?: getString(R.string.beswatch_series_season_number, season.seasonNumber)
        return getString(R.string.beswatch_series_season_label, season.seasonNumber, name)
    }

    private fun loadLastEpisode(value: TmdbSeries, current: Int) {
        lifecycleScope.launch {
            if (lastEpisode != null) {
                if (current == seriesGeneration) renderSeriesResume()
                return@launch
            }
            val stored = resumeStore.last(value.id)
            val fallback = if (stored == null) {
                library.continuingEpisodes(100)
                    .firstOrNull { it.seriesId == value.id }
                    ?.let { EpisodeRef(it.seasonNumber, it.episodeNumber) }
            } else null
            val ref = stored ?: fallback
            if (ref == null) {
                if (current == seriesGeneration) focusInitialControl(binding.tmdbSeriesFavorite)
                return@launch
            }
            val position = runCatching {
                loadEpisodeProgress(value.id, ref.seasonNumber, ref.episodeNumber)
            }.getOrDefault(0L)
            if (current != seriesGeneration || isFinishing || isDestroyed) return@launch
            lastEpisode = ref
            lastEpisodeProgress = position.coerceAtLeast(0)
            renderSeriesResume()
        }
    }

    private fun renderSeriesResume() {
        val ref = lastEpisode
        val card = binding.tmdbSeriesResumeCard
        card.isVisible = ref != null
        binding.tmdbSeriesSecondaryActions.isVisible = ref != null
        binding.tmdbSeriesFavorite.updateLayoutParams<LinearLayout.LayoutParams> {
            if (wide) marginStart = if (ref != null) dp(7) else 0
            else topMargin = if (ref != null) dp(6) else 0
        }
        if (ref == null) return

        binding.tmdbSeriesResumeTitle.text = getString(
            R.string.beswatch_series_episode_code,
            ref.seasonNumber,
            ref.episodeNumber,
        )
        binding.tmdbSeriesResumeTitle.contentDescription = getString(
            R.string.tmdb_series_resume_title,
            ref.seasonNumber,
            ref.episodeNumber,
        )
        binding.tmdbSeriesResumeProgress.isVisible = lastEpisodeProgress > 0
        if (lastEpisodeProgress > 0) {
            val position = formatProgress(lastEpisodeProgress)
            binding.tmdbSeriesResumeProgress.text = getString(R.string.beswatch_series_resume_position, position)
            binding.tmdbSeriesResumeProgress.contentDescription = getString(R.string.tmdb_series_resume_progress, position)
        }
        focusInitialControl(binding.tmdbSeriesResumeContinue)
    }

    private fun focusInitialControl(control: View) {
        if (initialControlFocused || userInteracted || browserState != null || isFinishing || isDestroyed) return
        initialControlFocused = true
        control.requestFocus()
    }

    private fun resumeLastEpisode(restart: Boolean) {
        val loaded = series ?: return
        val ref = lastEpisode ?: return
        val season = loaded.seasons.firstOrNull { it.seasonNumber == ref.seasonNumber } ?: return
        pendingAutoPlay = ref to if (restart) 0L else lastEpisodeProgress
        if (selectedSeasonNumber == ref.seasonNumber) {
            activatePendingEpisode()
        } else {
            selectSeason(season)
        }
    }

    private fun activatePendingEpisode() {
        val pending = pendingAutoPlay ?: return
        val ref = pending.first
        val key = episodeValues.entries.firstOrNull {
            it.value.seasonNumber == ref.seasonNumber && it.value.episodeNumber == ref.episodeNumber
        }?.key ?: return
        val row = episodeRows[key] ?: return
        if (episodeCandidates[key].isNullOrEmpty()) {
            discoverEpisode(episodeValues.getValue(key), row, key)
        } else {
            startEpisodePlayback(key, pending.second)
        }
    }

    private fun selectInitialSeason(value: TmdbSeries) {
        val preferred = selectedSeasonNumber?.let { number -> value.seasons.firstOrNull { it.seasonNumber == number } }
            ?: value.seasons.firstOrNull { it.seasonNumber > 0 }
            ?: value.seasons.firstOrNull()
        if (preferred == null) {
            binding.tmdbSeriesEpisodeStatus.setText(R.string.tmdb_series_seasons_empty)
            binding.tmdbSeriesEpisodeStatus.isVisible = true
            return
        }
        selectedSeason = TmdbSeriesSeason(preferred.seasonNumber)
        selectedSeasonNumber = preferred.seasonNumber
        updateSeasonSelection()
        loadSeason(selectedSeason!!)
    }

    private fun selectSeason(season: TmdbSeasonSummary) {
        if (selectedSeason?.number == season.seasonNumber) return
        selectedEpisodeKey = null
        expandedEpisodeKey = null
        selectedSeason = TmdbSeriesSeason(season.seasonNumber)
        selectedSeasonNumber = season.seasonNumber
        updateSeasonSelection()
        loadSeason(selectedSeason!!)
    }

    private fun updateSeasonSelection() {
        for (index in 0 until binding.tmdbSeriesSeasonsList.childCount) {
            val child = binding.tmdbSeriesSeasonsList.getChildAt(index) as? Button ?: continue
            child.isSelected = child.tag == selectedSeasonNumber
        }
    }

    private fun loadSeason(selected: TmdbSeriesSeason) {
        val loaded = series ?: return
        seasonRequest?.cancel()
        episodeDiscoveryJob?.cancel()
        episodeDiscoveryGeneration++
        episodeRows.clear()
        episodeValues.clear()
        episodeProgress.clear()
        episodeCandidates.clear()
        episodeWebPages.clear()
        searchingEpisodeKey = null
        val current = ++seasonGeneration
        binding.tmdbSeriesEpisodesList.removeAllViews()
        binding.tmdbSeriesEpisodeProgress.isVisible = true
        binding.tmdbSeriesEpisodeRetry.isVisible = false
        binding.tmdbSeriesEpisodeStatus.setText(R.string.tmdb_series_episode_loading)
        binding.tmdbSeriesEpisodeStatus.isVisible = true
        seasonRequest = lifecycleScope.launch {
            try {
                val season = loadSeason(loaded.id, selected.number)
                if (current != seasonGeneration || isFinishing || isDestroyed) return@launch
                if (season.seasonNumber != selected.number) {
                    showEpisodeError(getString(R.string.tmdb_series_episode_error))
                    return@launch
                }
                binding.tmdbSeriesEpisodeProgress.isVisible = false
                binding.tmdbSeriesEpisodeStatus.isVisible = season.episodes.isEmpty()
                if (season.episodes.isEmpty()) {
                    binding.tmdbSeriesEpisodeStatus.setText(R.string.tmdb_series_episode_empty)
                }
                renderEpisodes(season, current)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == seasonGeneration) showEpisodeError(detailError(failure))
            } catch (_: Exception) {
                if (current == seasonGeneration) showEpisodeError(getString(R.string.tmdb_series_episode_error))
            }
        }
    }

    private fun renderEpisodes(season: TmdbSeason, current: Int) {
        binding.tmdbSeriesEpisodesList.removeAllViews()
        for (episode in season.episodes.sortedBy { it.episodeNumber }) {
            val row = ItemTmdbEpisodeBinding.inflate(layoutInflater, binding.tmdbSeriesEpisodesList, false)
            bindEpisode(row, episode, current)
            binding.tmdbSeriesEpisodesList.addView(row.root)
        }
        updateEpisodeFocusLinks()
        restoreBrowse()
        activatePendingEpisode()
        applyPlayerReturn()
    }

    private fun bindEpisode(row: ItemTmdbEpisodeBinding, episode: TmdbEpisode, current: Int) {
        val key = episodeKey(episode)
        episodeRows[key] = row
        episodeValues[key] = episode
        row.root.id = View.generateViewId()
        if (!wide) {
            row.root.removeView(row.episodePlay)
            row.episodeInfo.addView(row.episodePlay, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(5) })
        }
        val title = episode.name?.takeIf { it.isNotBlank() }
            ?: getString(R.string.tmdb_series_episode_fallback, episode.episodeNumber)
        val code = getString(R.string.beswatch_series_episode_code, episode.seasonNumber, episode.episodeNumber)
        val runtime = episode.runtimeMinutes?.takeIf { it > 0 }?.let {
            getString(R.string.tmdb_series_episode_runtime, it)
        }
        row.episodeTitle.text = title
        row.episodeMeta.text = listOfNotNull(code, runtime).joinToString(" · ")
        row.episodeOverview.text = listOfNotNull(
            episode.overview?.takeIf { it.isNotBlank() },
            episode.airDate?.takeIf { it.isNotBlank() },
        ).joinToString("\n")
        row.root.contentDescription = listOfNotNull(code, title, runtime).joinToString(", ")
        row.root.tag = key
        renderEpisodeSelection(key, row)
        renderPlayerOutcome(key, row)
        var sourceRequested = false
        row.root.setOnClickListener {
            val previous = selectedEpisodeKey
            selectedEpisodeKey = key
            expandedEpisodeKey = key.takeUnless { it == expandedEpisodeKey }
            if (previous != key) {
                previous?.let { priorKey -> episodeRows[priorKey]?.let { renderEpisodeSelection(priorKey, it) } }
            }
            renderEpisodeSelection(key, row)
            updateEpisodeFocusLinks()
            if (!sourceRequested && row.episodeSourceStatus.visibility == View.GONE) {
                sourceRequested = true
                discoverEpisode(episode, row, key)
            }
        }
        renderEpisodePlayback(row, key)
        row.episodePlay.setOnClickListener {
            if (episodeWebPages.containsKey(key)) startEpisodeWebPlayback(key)
            else startEpisodePlayback(key)
        }
        refreshEpisodeProgress(key, episode, row)
        episode.stillUrl?.let { url ->
            lifecycleScope.launch {
                val bitmap = runCatching { loadImage(url) }.getOrNull()
                if (current == seasonGeneration && bitmap != null) row.episodeStill.setImageBitmap(bitmap)
            }
        }
    }

    private fun renderEpisodeSelection(key: String, row: ItemTmdbEpisodeBinding) {
        val expanded = expandedEpisodeKey == key
        row.root.isSelected = selectedEpisodeKey == key
        row.episodeOverview.maxLines = if (expanded) Int.MAX_VALUE else 2
        row.episodeOverview.isVisible = expanded && row.episodeOverview.text.isNotBlank()
    }

    private fun episodeKey(episode: TmdbEpisode): String =
        TmdbLibraryKey.episode(episode.seriesId, episode.seasonNumber, episode.episodeNumber)

    private fun episodeSubject(episode: TmdbEpisode): PlaybackSubject.SeriesEpisode =
        PlaybackSubject.SeriesEpisode(episode.seriesId, episode.seasonNumber, episode.episodeNumber)

    private fun refreshEpisodeProgress(key: String, episode: TmdbEpisode, row: ItemTmdbEpisodeBinding) {
        val current = seasonGeneration
        lifecycleScope.launch {
            val position = runCatching {
                loadEpisodeProgress(episode.seriesId, episode.seasonNumber, episode.episodeNumber)
            }.getOrDefault(0L)
            if (current != seasonGeneration || episodeRows[key] !== row) return@launch
            episodeProgress[key] = position.coerceAtLeast(0)
            renderEpisodePlayback(row, key)
        }
    }

    private fun renderEpisodePlayback(row: ItemTmdbEpisodeBinding, key: String) {
        val progress = episodeProgress[key] ?: 0L
        row.episodeProgress.isVisible = progress > 0
        if (progress > 0) {
            row.episodeProgress.text = getString(
                R.string.tmdb_episode_progress,
                formatProgress(progress),
            )
        }
        val candidates = episodeCandidates[key].orEmpty()
        val resolverReady = candidates.firstOrNull()?.let {
            PlaybackResolverRegistry.find(it.resolverId) != null
        } == true
        val stremioEpisode = episodeValues[key]
        val stremioReady = StremioPlaybackSupport.canPlay(
            this,
            stremioEpisode?.externalIds?.imdbId ?: series?.externalIds?.imdbId,
        )
        val ready = (candidates.isNotEmpty() && resolverReady) || episodeWebPages.containsKey(key) || stremioReady
        if (!ready && row.episodePlay.hasFocus()) row.root.requestFocus()
        row.episodePlay.isEnabled = ready
        row.episodePlay.isFocusable = ready
        row.episodePlay.isVisible = ready
        val action = if (progress > 0) R.string.tmdb_episode_continue else R.string.tmdb_series_play
        row.episodePlay.setText(action)
    }

    private fun discoverEpisode(episode: TmdbEpisode, row: ItemTmdbEpisodeBinding, key: String) {
        val loaded = series ?: return
        episodeDiscoveryJob?.cancel()
        searchingEpisodeKey?.let { episodeRows[it]?.episodeSourceStatus?.isVisible = false }
        val previous = selectedEpisodeKey
        selectedEpisodeKey = key
        if (previous != key) {
            expandedEpisodeKey = null
            previous?.let { priorKey -> episodeRows[priorKey]?.let { renderEpisodeSelection(priorKey, it) } }
        }
        renderEpisodeSelection(key, row)
        updateEpisodeFocusLinks()
        val current = ++episodeDiscoveryGeneration
        episodeCandidates.remove(key)
        renderEpisodePlayback(row, key)
        val sources = runCatching { readDiscoverySources().take(WebDiscoveryCoordinator.MAX_SOURCES) }
            .getOrElse {
                setEpisodeSource(row, EpisodeSource.ERROR)
                searchingEpisodeKey = null
                return
            }
        if (sources.isEmpty()) {
            setEpisodeSource(row, EpisodeSource.EMPTY)
            searchingEpisodeKey = null
            return
        }
        searchingEpisodeKey = key
        setEpisodeSource(row, EpisodeSource.SEARCHING)
        val subject = episodeSubject(episode)
        val request = DiscoveryRequest.episode(
            subject = subject,
            seriesTitle = loaded.name,
            seriesOriginalTitle = loaded.originalName.takeIf { it.isNotBlank() },
            firstAirYear = loaded.firstAirDate?.take(4),
            episodeTitle = episode.name,
            airDate = episode.airDate,
            imdbId = loaded.externalIds.imdbId,
        )
        val coordinator = WebDiscoveryCoordinator(
            adapters = createDiscoveryAdapters(),
            hostResolver = { resolveDiscoveryHost(it) },
            onResult = { result ->
                if (!isFinishing && !isDestroyed && current == episodeDiscoveryGeneration &&
                    result.status == WebDiscoveryStatus.FOUND
                ) {
                    searchingEpisodeKey = null
                    setEpisodeSource(row, EpisodeSource.FOUND)
                    refreshEpisodeCandidate(key, subject, result, row)
                }
            },
        )
        episodeDiscoveryJob = lifecycleScope.launch {
            val results = coordinator.discover(sources, request)
            if (current != episodeDiscoveryGeneration || isFinishing || isDestroyed || searchingEpisodeKey != key) {
                return@launch
            }
            searchingEpisodeKey = null
            val failed = results.any {
                it.status in setOf(WebDiscoveryStatus.ERROR, WebDiscoveryStatus.TIMEOUT, WebDiscoveryStatus.PERMISSION_DENIED)
            }
            setEpisodeSource(row, if (failed) EpisodeSource.ERROR else EpisodeSource.EMPTY)
        }
    }

    private fun setEpisodeSource(row: ItemTmdbEpisodeBinding, state: EpisodeSource) {
        row.episodeSourceStatus.setText(state.label)
        row.episodeSourceStatus.setTextColor(ContextCompat.getColor(this, state.color))
        row.episodeSourceStatus.isVisible = true
    }

    private enum class EpisodeSource(val label: Int, val color: Int) {
        SEARCHING(R.string.beswatch_series_source_searching, R.color.beswatch_series_source_searching),
        EMPTY(R.string.beswatch_series_source_empty, R.color.app_text_secondary),
        FOUND(R.string.beswatch_series_source_found, R.color.beswatch_series_source_found),
        ERROR(R.string.beswatch_series_source_error, R.color.app_text_secondary),
    }

    private fun refreshEpisodeCandidate(
        key: String,
        subject: PlaybackSubject.SeriesEpisode,
        result: WebDiscoveryResult,
        row: ItemTmdbEpisodeBinding,
    ) {
        val profile = com.beswatch.app.data.web.WebProviders.all.firstOrNull {
            result.sourceKey.endsWith(it.id)
        }
        val webPage = profile?.takeIf {
            it.id == com.beswatch.app.data.web.WebProviders.DIZIYOU.id &&
                com.beswatch.app.data.web.PlaybackStrategy.WEBVIEW_EMBED in it.playbackStrategies
        }?.let { it.sanitizePageUrl(result.pageUrl.orEmpty()) }
        if (webPage != null) {
            episodeWebPages[key] = webPage
            renderEpisodePlayback(row, key)
            val pending = pendingAutoPlay
            if (pending != null) {
                val target = episodeValues[key]
                if (target != null && target.seasonNumber == pending.first.seasonNumber &&
                    target.episodeNumber == pending.first.episodeNumber
                ) {
                    startEpisodeWebPlayback(key, pending.second)
                }
            }
            return
        }
        val provider = runCatching { createPlaybackCandidateProvider() }.getOrNull() ?: return
        val candidate = runCatching {
            provider.candidateFor(result.sourceKey, subject, result)
        }.getOrNull() ?: return
        if (candidate.authorization != PlaybackAuthorization.GRANTED) return
        if (candidate.capability != PlaybackCapability.DIRECT_HLS &&
            candidate.capability != PlaybackCapability.DIRECT_MP4
        ) return
        if (candidate.subject != null && candidate.subject != subject) return
        if (candidate.tmdbKey.isNotBlank() && candidate.tmdbKey != subject.libraryKey) return
        val resolver = PlaybackResolverRegistry.find(candidate.resolverId) ?: return
        val list = episodeCandidates.getOrPut(key) { mutableListOf() }
        if (list.isNotEmpty() && list.first().resolverId != resolver.id) return
        if (list.none { it.candidateId == candidate.candidateId } && list.size < 3) list += candidate
        renderEpisodePlayback(row, key)
        val pending = pendingAutoPlay
        if (pending != null) {
            val target = episodeValues[key]
            if (target != null && target.seasonNumber == pending.first.seasonNumber &&
                target.episodeNumber == pending.first.episodeNumber
            ) {
                startEpisodePlayback(key, pending.second)
            }
        }
    }

    private fun returnFromPlayer(navigation: String? = null, confirmed: Boolean? = null) {
        val key = playingEpisodeKey ?: return
        playerReturnPending = true
        pendingPlayerNavigation = navigation
        if (confirmed != null) playerOutcome = key to confirmed
        applyPlayerReturn()
    }

    private fun applyPlayerReturn() {
        if (!playerReturnPending) return
        val key = playingEpisodeKey ?: return
        val episode = episodeValues[key] ?: return
        val row = episodeRows[key] ?: return
        playerReturnPending = false
        playingEpisodeKey = null
        val navigation = pendingPlayerNavigation
        pendingPlayerNavigation = null
        renderPlayerOutcome(key, row)
        refreshEpisodeProgress(key, episode, row)
        if (navigation != null) handleEpisodeNavigation(navigation, episode)
    }

    private fun renderPlayerOutcome(key: String, row: ItemTmdbEpisodeBinding) {
        val outcome = playerOutcome?.takeIf { it.first == key }?.second
        row.episodePlayNote.isVisible = outcome != null
        if (outcome != null) {
            row.episodePlayNote.setText(if (outcome) R.string.tmdb_playback_confirmed else R.string.tmdb_playback_failed)
        }
    }

    private fun handleEpisodeNavigation(action: String, current: TmdbEpisode) {
        if (action == ArchivePlayerActivity.EPISODE_NAV_LIST) {
            focusEpisodes()
            return
        }
        val ordered = episodeValues.values.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        val index = ordered.indexOfFirst {
            it.seasonNumber == current.seasonNumber && it.episodeNumber == current.episodeNumber
        }
        val target = when (action) {
            ArchivePlayerActivity.EPISODE_NAV_NEXT -> ordered.getOrNull(index + 1)
            ArchivePlayerActivity.EPISODE_NAV_PREVIOUS -> ordered.getOrNull(index - 1)
            else -> null
        }
        if (target != null) {
            val ref = EpisodeRef(target.seasonNumber, target.episodeNumber)
            val targetKey = episodeValues.entries.firstOrNull {
                it.value.seasonNumber == ref.seasonNumber &&
                    it.value.episodeNumber == ref.episodeNumber
            }?.key
            pendingAutoPlay = ref to (targetKey?.let { episodeProgress[it] } ?: 0L)
            activatePendingEpisode()
            return
        }
        if (action == ArchivePlayerActivity.EPISODE_NAV_NEXT) {
            val nextSeason = series?.seasons?.filter { it.seasonNumber > current.seasonNumber }
                ?.minByOrNull { it.seasonNumber }
            if (nextSeason != null) {
                pendingAutoPlay = EpisodeRef(nextSeason.seasonNumber, 1) to 0L
                selectSeason(nextSeason)
                return
            }
            binding.tmdbSeriesEpisodeStatus.setText(R.string.tmdb_series_no_next_episode)
            binding.tmdbSeriesEpisodeStatus.isVisible = true
        } else if (action == ArchivePlayerActivity.EPISODE_NAV_PREVIOUS) {
            binding.tmdbSeriesEpisodeStatus.setText(R.string.tmdb_series_no_previous_episode)
            binding.tmdbSeriesEpisodeStatus.isVisible = true
        }
    }

    private fun startEpisodeWebPlayback(
        key: String,
        forcedStartPositionMs: Long? = null,
    ) {
        val loaded = series ?: return
        val episode = episodeValues[key] ?: return
        val pageUrl = episodeWebPages[key] ?: return
        val subject = episodeSubject(episode)
        resumeStore.save(loaded.id, episode.seasonNumber, episode.episodeNumber)
        val title = EpisodeTitleFormatter.format(
            loaded.name,
            episode.seasonNumber,
            episode.episodeNumber,
        )
        val token = WebPlaybackPageStore.create(
            WebPlaybackPage(
                pageUrl = pageUrl,
                providerId = com.beswatch.app.data.web.WebProviders.DIZIYOU.id,
                subject = subject,
                title = title,
                posterUrl = loaded.posterUrl,
            ),
        )
        preparePlayerLaunch(key, episode)
        val intent = Intent(this, WebPlaybackActivity::class.java)
            .putExtra(WebPlaybackActivity.EXTRA_URL, pageUrl)
            .putExtra(WebPlaybackActivity.EXTRA_PAGE_TOKEN, token)
            .putExtra(WebPlaybackActivity.EXTRA_PLAYER_ONLY, true)
            .putExtra(
                WebPlaybackActivity.EXTRA_START_POSITION_MS,
                forcedStartPositionMs ?: episodeProgress[key] ?: 0L,
            )
            .putExtra(WebPlaybackActivity.EXTRA_TITLE, title)
            .putExtra(WebPlaybackActivity.EXTRA_POSTER, loaded.posterUrl.orEmpty())
        episodeWebPlaybackResult.launch(intent)
    }

    private var stremioEpisodeJob: Job? = null

    private fun startStremioEpisodeDiscovery(
        loaded: com.beswatch.app.data.tmdb.TmdbSeries,
        episode: com.beswatch.app.data.tmdb.TmdbEpisode,
        title: String,
        startPositionMs: Long,
    ) {
        if (stremioEpisodeJob?.isActive == true) return
        binding.tmdbSeriesEpisodeStatus.setText(R.string.stremio_resolving)
        binding.tmdbSeriesEpisodeStatus.isVisible = true
        stremioEpisodeJob = lifecycleScope.launch {
            val subject = PlaybackSubject.SeriesEpisode(
                loaded.id,
                episode.seasonNumber,
                episode.episodeNumber,
            )
            val imdbId = episode.externalIds.imdbId ?: loaded.externalIds.imdbId
            val candidates = runCatching {
                StremioPlaybackSupport.candidates(this@TmdbSeriesDetailsActivity, subject, imdbId)
            }.getOrDefault(emptyList())
            if (isFinishing || isDestroyed) return@launch
            when {
                candidates.isEmpty() -> {
                    binding.tmdbSeriesEpisodeStatus.setText(R.string.stremio_no_source)
                    binding.tmdbSeriesEpisodeStatus.isVisible = true
                }
                candidates.size == 1 -> StremioPlaybackSupport.launch(
                    this@TmdbSeriesDetailsActivity,
                    candidates.single(),
                    title,
                    startPositionMs,
                )
                else -> StremioSourcePickerDialog(
                    this@TmdbSeriesDetailsActivity,
                    candidates,
                ) { selected ->
                    StremioPlaybackSupport.launch(
                        this@TmdbSeriesDetailsActivity,
                        selected,
                        title,
                        startPositionMs,
                    )
                }.show()
            }
        }
    }
    private fun startEpisodePlayback(key: String, forcedStartPositionMs: Long? = null) {
        val loaded = series ?: return
        val episode = episodeValues[key] ?: return
        val candidates = episodeCandidates[key].orEmpty().take(3)
        if (candidates.isEmpty()) {
            val imdbId = episode.externalIds.imdbId ?: loaded.externalIds.imdbId
            val title = EpisodeTitleFormatter.format(
                loaded.name,
                episode.seasonNumber,
                episode.episodeNumber,
                episode.name?.takeIf { it.isNotBlank() },
            )
            if (!StremioPlaybackSupport.canPlay(this, imdbId)) return
            startStremioEpisodeDiscovery(
                loaded,
                episode,
                title,
                forcedStartPositionMs ?: 0L,
            )
            return
        }
        val resolverId = candidates.firstOrNull()?.resolverId ?: return
        val resolver = PlaybackResolverRegistry.find(resolverId) ?: return
        val subject = episodeSubject(episode)
        resumeStore.save(loaded.id, episode.seasonNumber, episode.episodeNumber)
        val episodeName = episode.name?.takeIf { it.isNotBlank() }
        val title = EpisodeTitleFormatter.format(
            loaded.name,
            episode.seasonNumber,
            episode.episodeNumber,
            episodeName,
        )
        val sessionId = PlaybackSessionStore.create(
            candidates = candidates,
            resolverId = resolver.id,
            tmdbKey = subject.libraryKey,
            title = title,
            subject = subject,
            posterUrl = loaded.posterUrl,
            startPositionMillis = forcedStartPositionMs ?: episodeProgress[key] ?: 0L,
        )
        preparePlayerLaunch(key, episode)
        playbackResult.launch(ArchivePlayerActivity.resolvedIntent(this, sessionId, title))
    }

    private fun preparePlayerLaunch(key: String, episode: TmdbEpisode) {
        if (pendingAutoPlay?.first == EpisodeRef(episode.seasonNumber, episode.episodeNumber)) {
            pendingAutoPlay = null
        }
        playingEpisodeKey = key
        val previous = selectedEpisodeKey
        selectedEpisodeKey = key
        if (previous != key) {
            previous?.let { priorKey -> episodeRows[priorKey]?.let { renderEpisodeSelection(priorKey, it) } }
            episodeRows[key]?.let { renderEpisodeSelection(key, it) }
        }
    }

    private fun formatProgress(position: Long): String {
        val totalSeconds = position.coerceAtLeast(0) / 1000
        return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
    }

    private fun showEpisodeError(message: String) {
        binding.tmdbSeriesEpisodeProgress.isVisible = false
        binding.tmdbSeriesEpisodeStatus.text = message
        binding.tmdbSeriesEpisodeStatus.isVisible = true
        binding.tmdbSeriesEpisodeRetry.isVisible = true
        binding.tmdbSeriesEpisodesList.removeAllViews()
    }

    private fun renderFavorite() {
        binding.tmdbSeriesFavorite.setText(
            if (favorite) R.string.tmdb_favorite_remove else R.string.tmdb_favorite_add
        )
        binding.tmdbSeriesFavorite.contentDescription = getString(
            if (favorite) R.string.tmdb_favorite_remove else R.string.tmdb_favorite_add
        )
        binding.tmdbSeriesFavorite.isEnabled = !savingFavorite && series != null
    }

    private fun toggleFavorite() {
        val loaded = series ?: return
        if (savingFavorite) return
        savingFavorite = true
        renderFavorite()
        val desired = !favorite
        lifecycleScope.launch {
            try {
                val result = saveFavorite(loaded.id, loaded.name, loaded.posterUrl, desired)
                if (result.isSuccess) {
                    favorite = desired
                    binding.tmdbSeriesStatus.isVisible = false
                } else {
                    binding.tmdbSeriesStatus.setText(R.string.tmdb_details_http_error)
                    binding.tmdbSeriesStatus.isVisible = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                binding.tmdbSeriesStatus.setText(R.string.tmdb_details_http_error)
                binding.tmdbSeriesStatus.isVisible = true
            } finally {
                savingFavorite = false
                renderFavorite()
            }
        }
    }

    private fun loadArtwork(value: TmdbSeries, current: Int) {
        value.posterUrl?.let { url ->
            lifecycleScope.launch {
                val bitmap = runCatching { loadImage(url) }.getOrNull()
                if (current == seriesGeneration && bitmap != null) binding.tmdbSeriesPoster.setImageBitmap(bitmap)
            }
        }
        value.backdropUrl?.let { url ->
            lifecycleScope.launch {
                val bitmap = runCatching { loadImage(url) }.getOrNull()
                if (current == seriesGeneration && bitmap != null) {
                    binding.tmdbSeriesBackdrop.setImageBitmap(bitmap)
                    binding.tmdbSeriesBackdrop.isVisible = true
                }
            }
        }
    }

    private fun applySummary() {
        binding.tmdbSeriesOverview.maxLines = if (summaryExpanded) Int.MAX_VALUE else SUMMARY_LINES
        binding.tmdbSeriesOverview.ellipsize = if (summaryExpanded) null else TextUtils.TruncateAt.END
        binding.tmdbSeriesSummaryToggle.setText(
            if (summaryExpanded) R.string.archive_summary_collapse else R.string.archive_summary_expand
        )
        binding.tmdbSeriesSummaryToggle.isVisible = summaryOverflows
        for (detail in listOf(binding.tmdbSeriesOriginal, binding.tmdbSeriesCreators, binding.tmdbSeriesCast)) {
            detail.isVisible = summaryExpanded && detail.text.isNotBlank()
        }
    }

    private fun measureSummaryOverflow() {
        binding.tmdbSeriesOverview.doOnLayout { overview ->
            val layout = (overview as android.widget.TextView).layout ?: return@doOnLayout
            val lastLine = layout.lineCount - 1
            val truncated = lastLine >= 0 && layout.getEllipsisCount(lastLine) > 0
            if (!summaryOverflows && (layout.lineCount > SUMMARY_LINES || truncated)) {
                summaryOverflows = true
                applySummary()
            }
        }
    }

    private fun showSeriesError(message: String) {
        binding.tmdbSeriesBackdrop.isVisible = false
        binding.tmdbSeriesProgress.isVisible = false
        binding.tmdbSeriesContent.isVisible = false
        binding.tmdbSeriesStatus.text = message
        binding.tmdbSeriesStatus.isVisible = true
        binding.tmdbSeriesRetry.isVisible = true
        binding.tmdbSeriesFavorite.isVisible = false
    }

    private fun detailError(failure: TmdbCatalogException): String = when (failure) {
        TmdbCatalogException.NotConfigured -> getString(R.string.tmdb_details_not_configured)
        TmdbCatalogException.Network -> getString(R.string.tmdb_details_network_error)
        TmdbCatalogException.Timeout -> getString(R.string.tmdb_details_timeout)
        TmdbCatalogException.Authentication -> getString(R.string.tmdb_details_auth_error)
        TmdbCatalogException.NotFound -> getString(R.string.tmdb_series_not_found)
        is TmdbCatalogException.RateLimited -> getString(R.string.tmdb_details_rate_limited)
        is TmdbCatalogException.Http -> getString(R.string.tmdb_details_http_error)
        TmdbCatalogException.InvalidResponse -> getString(R.string.tmdb_series_invalid_response)
        TmdbCatalogException.InvalidRequest -> getString(R.string.tmdb_series_invalid_request)
    }

    private fun focusEpisodes() {
        val row = episodeRows[selectedEpisodeKey]?.root ?: episodeRows.values.firstOrNull()?.root ?: return
        row.requestFocus()
        val bounds = Rect()
        row.getDrawingRect(bounds)
        binding.tmdbSeriesScroll.offsetDescendantRectToMyCoords(row, bounds)
        binding.tmdbSeriesScroll.smoothScrollTo(0, bounds.top - dp(6))
    }

    private fun updateEpisodeFocusLinks() {
        if (!wide) return
        val seasonButtons = binding.tmdbSeriesSeasonsList.children.toList()
        val season = seasonButtons.firstOrNull { it.tag == selectedSeasonNumber }
        val episode = episodeRows[selectedEpisodeKey]?.root ?: episodeRows.values.firstOrNull()?.root
        for (button in seasonButtons) button.nextFocusRightId = episode?.id ?: View.NO_ID
        for (row in episodeRows.values) row.root.nextFocusLeftId = season?.id ?: View.NO_ID
    }

    private fun restoreBrowse() {
        val state = browserState ?: return
        binding.tmdbSeriesScroll.doOnLayout {
            if (browserState !== state || isFinishing || isDestroyed) return@doOnLayout
            browserState = null
            initialControlFocused = true
            val focus = state.getString(KEY_FOCUS_EPISODE)?.let { episodeRows[it]?.root }
                ?: state.getInt(KEY_FOCUS_SEASON, NO_SEASON).takeUnless { it == NO_SEASON }?.let { number ->
                    binding.tmdbSeriesSeasonsList.children.firstOrNull { it.tag == number }
                }
                ?: findViewById<View>(state.getInt(KEY_FOCUS_VIEW, View.NO_ID))
            focus?.requestFocus()
            binding.tmdbSeriesScroll.scrollTo(0, state.getInt(KEY_SCROLL))
            if (!wide) binding.tmdbSeriesSeasonsScroll.scrollTo(state.getInt(KEY_SEASONS_SCROLL), 0)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_SUMMARY, summaryExpanded)
        outState.putInt(KEY_SEASON, selectedSeasonNumber ?: NO_SEASON)
        val state = browserState ?: Bundle().apply {
            putString(KEY_SELECTED_EPISODE, selectedEpisodeKey)
            putString(KEY_EXPANDED_EPISODE, expandedEpisodeKey)
            putInt(KEY_SCROLL, binding.tmdbSeriesScroll.scrollY)
            putInt(KEY_SEASONS_SCROLL, binding.tmdbSeriesSeasonsScroll.scrollX)
            val row = episodeRows.entries.firstOrNull { it.value.root.hasFocus() }
            val season = binding.tmdbSeriesSeasonsList.children.firstOrNull { it.hasFocus() }?.tag as? Int
            when {
                row != null -> putString(KEY_FOCUS_EPISODE, row.key)
                season != null -> putInt(KEY_FOCUS_SEASON, season)
                else -> putInt(KEY_FOCUS_VIEW, currentFocus?.id ?: View.NO_ID)
            }
        }
        outState.putBundle(KEY_BROWSER, state)
        pendingAutoPlay?.let { (ref, position) ->
            outState.putInt(KEY_PENDING_SEASON, ref.seasonNumber)
            outState.putInt(KEY_PENDING_EPISODE, ref.episodeNumber)
            outState.putLong(KEY_PENDING_POSITION, position)
        }
        outState.putString(KEY_PLAYING_EPISODE, playingEpisodeKey)
        outState.putBoolean(KEY_PLAYER_RETURN_PENDING, playerReturnPending)
        outState.putString(KEY_PLAYER_NAVIGATION, pendingPlayerNavigation)
        playerOutcome?.let { (key, confirmed) ->
            outState.putString(KEY_PLAYER_OUTCOME, key)
            outState.putBoolean(KEY_PLAYER_CONFIRMED, confirmed)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        // Player writes progress only after confirmation; reloading here keeps the row accurate
        // after a normal Back/lifecycle return without creating any synthetic progress.
        for ((key, row) in episodeRows) {
            val episode = episodeValues[key] ?: continue
            refreshEpisodeProgress(key, episode, row)
        }
    }

    override fun onDestroy() {
        seriesRequest?.cancel()
        seasonRequest?.cancel()
        episodeDiscoveryJob?.cancel()
        episodeDiscoveryGeneration++
        super.onDestroy()
    }

    /**
     * A tiny activity-local season handle. It intentionally does not create a playback or progress
     * identity; the detail screen is metadata-only until 7C.
     */
    private data class TmdbSeriesSeason(val number: Int)

    private fun Button.styleSeasonButton() {
        minHeight = dp(if (wide) 36 else 45)
        minWidth = 0
        setPaddingRelative(dp(9), dp(4), dp(9), dp(4))
        background = ContextCompat.getDrawable(this@TmdbSeriesDetailsActivity, R.drawable.beswatch_series_season)
        backgroundTintList = null
        stateListAnimator = null
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        setTextColor(ContextCompat.getColor(this@TmdbSeriesDetailsActivity, R.color.app_text_primary))
        isAllCaps = false
        isFocusable = true
        gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    companion object {
        const val EXTRA_SERIES_ID = "tmdb.series.id"
        const val EXTRA_TARGET_SEASON = "tmdb.series.targetSeason"
        const val EXTRA_TARGET_EPISODE = "tmdb.series.targetEpisode"
        const val EXTRA_TARGET_POSITION = "tmdb.series.targetPosition"
        private const val SPECIAL_SEASON_MOJIBAKE = "\u00C3\u2013zel G\u00C3\u00B6sterim"
        private const val SPECIAL_SEASON_LABEL = "\u00D6zel G\u00F6sterim"
        private const val KEY_SUMMARY = "tmdb.series.summary"
        private const val KEY_SEASON = "tmdb.series.season"
        private const val NO_SEASON = Int.MIN_VALUE
        private const val SUMMARY_LINES = 2
        private const val KEY_BROWSER = "tmdb.series.browser"
        private const val KEY_SELECTED_EPISODE = "selectedEpisode"
        private const val KEY_EXPANDED_EPISODE = "expandedEpisode"
        private const val KEY_FOCUS_EPISODE = "focusEpisode"
        private const val KEY_FOCUS_SEASON = "focusSeason"
        private const val KEY_FOCUS_VIEW = "focusView"
        private const val KEY_SCROLL = "scroll"
        private const val KEY_SEASONS_SCROLL = "seasonsScroll"
        private const val KEY_PENDING_SEASON = "tmdb.series.pendingSeason"
        private const val KEY_PENDING_EPISODE = "tmdb.series.pendingEpisode"
        private const val KEY_PENDING_POSITION = "tmdb.series.pendingPosition"
        private const val KEY_PLAYING_EPISODE = "tmdb.series.playingEpisode"
        private const val KEY_PLAYER_RETURN_PENDING = "tmdb.series.playerReturnPending"
        private const val KEY_PLAYER_NAVIGATION = "tmdb.series.playerNavigation"
        private const val KEY_PLAYER_OUTCOME = "tmdb.series.playerOutcome"
        private const val KEY_PLAYER_CONFIRMED = "tmdb.series.playerConfirmed"

        fun intent(context: Context, seriesId: Int): Intent =
            Intent(context, TmdbSeriesDetailsActivity::class.java).putExtra(EXTRA_SERIES_ID, seriesId)
    }
}
