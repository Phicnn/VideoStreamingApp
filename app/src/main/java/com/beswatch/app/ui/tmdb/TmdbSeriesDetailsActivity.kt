package com.beswatch.app.ui.tmdb

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.text.TextUtils
import androidx.activity.result.contract.ActivityResultContracts
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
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
import com.beswatch.app.data.library.TmdbSeriesFavorite
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCandidateProvider
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackCapability
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackState
import com.beswatch.app.data.playback.PlaybackSubject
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

/**
 * Cinematic TMDb series detail. 7C adds typed episode discovery and authorized resolved playback
 * while keeping metadata visible when no source/candidate exists. Production has no authorized
 * adapter/provider/resolver, so Play stays disabled there by construction.
 */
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
            handleEpisodeNavigation("next")
            return@registerForActivityResult
        }
        val key = selectedEpisodeKey ?: return@registerForActivityResult
        val episode = episodeValues[key] ?: return@registerForActivityResult
        episodeRows[key]?.let { refreshEpisodeProgress(key, episode, it) }
    }
    private val playbackResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val navigation = result.data?.getStringExtra(ArchivePlayerActivity.RESULT_EPISODE_NAV)
        if (navigation != null) {
            handleEpisodeNavigation(navigation)
            return@registerForActivityResult
        }
        val confirmed = result.data?.getStringExtra(ArchivePlayerActivity.RESULT_PLAYBACK_STATE) ==
            PlaybackState.PLAYBACK_CONFIRMED.name
        val key = selectedEpisodeKey
        if (key != null) {
            val row = episodeRows[key]
            val episode = episodeValues[key]
            if (row != null && episode != null) {
                row.episodePlayNote.setText(
                    if (confirmed) R.string.tmdb_playback_confirmed else R.string.tmdb_playback_failed
                )
                row.episodePlayNote.isVisible = true
                refreshEpisodeProgress(key, episode, row)
            }
        }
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
        binding.tmdbSeriesBack.isFocusable = false
        configureResponsiveLayout()
        summaryExpanded = savedInstanceState?.getBoolean(KEY_SUMMARY, false) ?: false
        selectedSeasonNumber = savedInstanceState?.getInt(KEY_SEASON, NO_SEASON)
            ?.takeUnless { it == NO_SEASON }
        val targetSeason = intent.getIntExtra(EXTRA_TARGET_SEASON, -1)
        val targetEpisode = intent.getIntExtra(EXTRA_TARGET_EPISODE, -1)
        val targetPosition = intent.getLongExtra(EXTRA_TARGET_POSITION, 0L).coerceAtLeast(0L)
        if (targetSeason >= 0 && targetEpisode >= 0) {
            selectedSeasonNumber = targetSeason
            lastEpisode = EpisodeRef(targetSeason, targetEpisode)
            lastEpisodeProgress = targetPosition
            pendingAutoPlay = lastEpisode!! to targetPosition
        }
        binding.tmdbSeriesBack.setOnClickListener { finish() }
        binding.tmdbSeriesRetry.setOnClickListener { load() }
        binding.tmdbSeriesEpisodeRetry.setOnClickListener { selectedSeason?.let { loadSeason(it) } }
        binding.tmdbSeriesFavorite.setOnClickListener { toggleFavorite() }
        binding.tmdbSeriesResumeContinue.setOnClickListener { resumeLastEpisode(restart = false) }
        binding.tmdbSeriesResumeRestart.setOnClickListener { resumeLastEpisode(restart = true) }
        binding.tmdbSeriesResumeEpisodes.setOnClickListener {
            binding.tmdbSeriesEpisodesList.requestFocus()
            binding.tmdbSeriesScroll.smoothScrollTo(0, binding.tmdbSeriesEpisodesList.top)
        }
        binding.tmdbSeriesSummaryToggle.setOnClickListener {
            summaryExpanded = !summaryExpanded
            applySummary()
        }
        load()
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN &&
            (event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                event.keyCode == android.view.KeyEvent.KEYCODE_ENTER) &&
            currentFocus == null &&
            lastEpisode != null &&
            binding.tmdbSeriesResumeCard.isVisible
        ) {
            resumeLastEpisode(restart = false)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun configureResponsiveLayout() {
        val configuration = resources.configuration
        val wide = configuration.screenWidthDp >= 600
        val density = resources.displayMetrics.density
        if (wide) {
            binding.tmdbSeriesPresentation.orientation = LinearLayout.HORIZONTAL
            binding.tmdbSeriesPoster.layoutParams = LinearLayout.LayoutParams(
                (200 * density).toInt(),
                (300 * density).toInt(),
            ).apply { marginEnd = (24 * density).toInt() }
            binding.tmdbSeriesInfo.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f,
            )
            binding.tmdbSeriesTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 32f)
        } else {
            binding.tmdbSeriesPresentation.orientation = LinearLayout.VERTICAL
            binding.tmdbSeriesPoster.layoutParams = LinearLayout.LayoutParams(
                (112 * density).toInt(),
                (168 * density).toInt(),
            ).apply { bottomMargin = (16 * density).toInt() }
            binding.tmdbSeriesInfo.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            binding.tmdbSeriesTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 26f)
        }
    }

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
        selectedEpisodeKey = null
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
        val metadata = mutableListOf<String>()
        value.firstAirDate?.take(4)?.takeIf { it.length == 4 }?.let {
            metadata += getString(R.string.tmdb_series_first_air, it)
        }
        value.rating?.takeIf { value.voteCount > 0 }?.let {
            metadata += getString(R.string.tmdb_rating, it, value.voteCount)
        }
        value.status?.takeIf { it.isNotBlank() }?.let { metadata += it }
        value.numberOfSeasons?.let { metadata += getString(R.string.tmdb_series_season_count, it) }
        value.numberOfEpisodes?.let { metadata += getString(R.string.tmdb_series_episode_count, it) }
        binding.tmdbSeriesMetadata.text = metadata.joinToString(" | ")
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
                chipCornerRadius = 12f * resources.displayMetrics.density
            })
        }
        binding.tmdbSeriesGenres.isVisible = value.genres.isNotEmpty()

        val overview = value.overview.orEmpty()
        binding.tmdbSeriesOverview.text = overview
        binding.tmdbSeriesOverview.isVisible = overview.isNotBlank()
        summaryOverflows = false
        binding.tmdbSeriesSummaryToggle.isVisible = false
        applySummary()
        if (overview.isNotBlank()) measureSummaryOverflow()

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
        if (!initialControlFocused && lastEpisode == null) {
            initialControlFocused = true
            binding.tmdbSeriesFavorite.requestFocus()
        }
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
                styleButton()
                text = seasonLabel(season)
                contentDescription = text
                tag = season.seasonNumber
                isSelected = selectedSeasonNumber == season.seasonNumber
                setOnClickListener { selectSeason(season) }
            }
            binding.tmdbSeriesSeasonsList.addView(button)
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
            val ref = stored ?: fallback ?: return@launch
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
        if (ref == null) {
            card.isVisible = false
            return
        }
        card.isVisible = true
        binding.tmdbSeriesResumeTitle.text = getString(
            R.string.tmdb_series_resume_title,
            ref.seasonNumber,
            ref.episodeNumber,
        )
        binding.tmdbSeriesResumeProgress.text = if (lastEpisodeProgress > 0) {
            getString(R.string.tmdb_series_resume_progress, formatProgress(lastEpisodeProgress))
        } else {
            getString(R.string.tmdb_series_resume_unverified)
        }
        if (!initialControlFocused) {
            initialControlFocused = true
        }
        binding.tmdbSeriesResumeContinue.isFocusableInTouchMode = true
        binding.tmdbSeriesResumeContinue.requestFocus()
        binding.tmdbSeriesResumeContinue.post {
            if (!isFinishing && !isDestroyed) {
                binding.tmdbSeriesResumeContinue.requestFocus()
                binding.tmdbSeriesResumeContinue.requestFocusFromTouch()
            }
        }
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
            pendingAutoPlay = null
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
        selectedSeason = TmdbSeriesSeason(season.seasonNumber)
        selectedSeasonNumber = season.seasonNumber
        updateSeasonSelection()
        loadSeason(selectedSeason!!)
    }

    private fun updateSeasonSelection() {
        for (index in 0 until binding.tmdbSeriesSeasonsList.childCount) {
            val child = binding.tmdbSeriesSeasonsList.getChildAt(index) as? Button ?: continue
            child.isSelected = child.tag == selectedSeasonNumber
            child.alpha = if (child.isSelected) 1f else 0.72f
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
        selectedEpisodeKey = null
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
        activatePendingEpisode()
    }

    private fun bindEpisode(row: ItemTmdbEpisodeBinding, episode: TmdbEpisode, current: Int) {
        val key = episodeKey(episode)
        episodeRows[key] = row
        episodeValues[key] = episode
        val fallback = getString(R.string.tmdb_series_episode_fallback, episode.episodeNumber)
        val rawName = episode.name?.takeIf { it.isNotBlank() } ?: fallback
        val displayTitle = when {
            rawName == fallback -> rawName
            rawName.startsWith("${episode.episodeNumber}.") -> rawName
            else -> "${episode.episodeNumber}. $rawName"
        }
        row.episodeTitle.text = displayTitle
        val meta = mutableListOf<String>()
        episode.airDate?.takeIf { it.isNotBlank() }?.let { meta += it }
        episode.runtimeMinutes?.takeIf { it > 0 }?.let {
            meta += getString(R.string.tmdb_series_episode_runtime, it)
        }
        row.episodeMeta.text = meta.joinToString(" | ")
        row.episodeMeta.isVisible = meta.isNotEmpty()
        row.episodeOverview.text = episode.overview.orEmpty()
        row.episodeOverview.isVisible = !episode.overview.isNullOrBlank()
        row.episodeProgress.isVisible = false
        row.episodeSourceStatus.isVisible = false
        var expanded = false
        var discoveryStarted = false
        row.root.contentDescription = displayTitle
        row.root.setOnClickListener {
            expanded = !expanded
            row.episodeOverview.maxLines = if (expanded) Int.MAX_VALUE else 2
            row.episodeOverview.ellipsize = if (expanded) null else TextUtils.TruncateAt.END
            row.root.isSelected = expanded
            if (!discoveryStarted) {
                discoveryStarted = true
                discoverEpisode(episode, row, key)
            }
        }
        row.root.tag = key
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
        val ready = (candidates.isNotEmpty() && resolverReady) || episodeWebPages.containsKey(key)
        row.episodePlay.isEnabled = ready
        row.episodePlay.isFocusable = ready
        row.episodePlay.alpha = if (ready) 1f else 0.45f
        row.episodePlay.isVisible = true
        row.episodePlay.setText(
            if (progress > 0 && ready) R.string.tmdb_episode_continue else R.string.tmdb_series_play
        )
        row.episodePlay.contentDescription = if (ready) {
            getString(if (progress > 0) R.string.tmdb_episode_continue else R.string.tmdb_series_play)
        } else {
            getString(R.string.tmdb_series_play_unavailable)
        }
        row.episodePlayNote.setText(
            if (ready) R.string.tmdb_playback_ready else R.string.tmdb_series_play_unavailable
        )
        row.episodePlayNote.isVisible = true
    }

    private fun discoverEpisode(episode: TmdbEpisode, row: ItemTmdbEpisodeBinding, key: String) {
        val loaded = series ?: return
        episodeDiscoveryJob?.cancel()
        selectedEpisodeKey = key
        val current = ++episodeDiscoveryGeneration
        episodeCandidates.remove(key)
        renderEpisodePlayback(row, key)
        row.episodeSourceStatus.isVisible = true
        row.episodeSourceStatus.setText(R.string.tmdb_source_discovery_pending)
        val sources = runCatching { readDiscoverySources() }.getOrDefault(emptyList())
            .take(WebDiscoveryCoordinator.MAX_SOURCES)
        if (sources.isEmpty()) {
            row.episodeSourceStatus.setText(R.string.tmdb_source_discovery_empty)
            return
        }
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
                if (!isFinishing && !isDestroyed && current == episodeDiscoveryGeneration) {
                    row.episodeSourceStatus.isVisible = true
                    row.episodeSourceStatus.text = "${result.sourceLabel}: ${episodeDiscoveryStatus(result)}"
                    if (result.status == WebDiscoveryStatus.FOUND) {
                        refreshEpisodeCandidate(key, subject, result, row)
                    }
                }
            },
        )
        episodeDiscoveryJob = lifecycleScope.launch {
            coordinator.discover(sources, request)
        }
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
                    pendingAutoPlay = null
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
                pendingAutoPlay = null
            }
        }
    }

    private fun handleEpisodeNavigation(action: String) {
        val currentKey = selectedEpisodeKey ?: return
        val current = episodeValues[currentKey] ?: return
        if (action == ArchivePlayerActivity.EPISODE_NAV_LIST) {
            binding.tmdbSeriesScroll.smoothScrollTo(0, binding.tmdbSeriesEpisodesList.top)
            binding.tmdbSeriesEpisodesList.requestFocus()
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
        selectedEpisodeKey = key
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

    private fun startEpisodePlayback(key: String, forcedStartPositionMs: Long? = null) {
        val loaded = series ?: return
        val episode = episodeValues[key] ?: return
        val candidates = episodeCandidates[key].orEmpty().take(3)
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
        selectedEpisodeKey = key
        playbackResult.launch(ArchivePlayerActivity.resolvedIntent(this, sessionId, title))
    }

    private fun episodeDiscoveryStatus(result: WebDiscoveryResult): String = getString(
        when (result.status) {
            WebDiscoveryStatus.FOUND -> R.string.tmdb_episode_discovery_found
            WebDiscoveryStatus.NOT_FOUND -> R.string.tmdb_episode_discovery_not_found
            WebDiscoveryStatus.UNSUPPORTED -> R.string.tmdb_source_discovery_unsupported
            WebDiscoveryStatus.PERMISSION_DENIED -> R.string.tmdb_source_discovery_permission
            WebDiscoveryStatus.ERROR -> R.string.tmdb_source_discovery_error
            WebDiscoveryStatus.TIMEOUT -> R.string.tmdb_source_discovery_timeout
        }
    )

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
    }

    private fun measureSummaryOverflow() {
        binding.tmdbSeriesOverview.post {
            if (isFinishing || isDestroyed || series == null) return@post
            binding.tmdbSeriesOverview.maxLines = SUMMARY_LINES
            val layout = binding.tmdbSeriesOverview.layout
            val textLength = binding.tmdbSeriesOverview.text.length
            summaryOverflows = textLength > SUMMARY_FALLBACK_CHARS || (layout != null &&
                (layout.lineCount > SUMMARY_LINES || layout.getEllipsisCount(SUMMARY_LINES - 1) > 0))
            applySummary()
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_SUMMARY, summaryExpanded)
        outState.putInt(KEY_SEASON, selectedSeasonNumber ?: NO_SEASON)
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

    private fun Button.styleButton() {
        minHeight = (48 * resources.displayMetrics.density).toInt()
        minWidth = 0
        setPadding(
            (16 * resources.displayMetrics.density).toInt(),
            0,
            (16 * resources.displayMetrics.density).toInt(),
            0,
        )
        background = ContextCompat.getDrawable(this@TmdbSeriesDetailsActivity, R.drawable.catalog_card_background)
        setTextColor(ContextCompat.getColor(this@TmdbSeriesDetailsActivity, R.color.app_text_primary))
        isAllCaps = false
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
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
        private const val SUMMARY_LINES = 4
        private const val SUMMARY_FALLBACK_CHARS = 320

        fun intent(context: Context, seriesId: Int): Intent =
            Intent(context, TmdbSeriesDetailsActivity::class.java).putExtra(EXTRA_SERIES_ID, seriesId)
    }
}





