package com.beswatch.app.ui.catalog

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.Parcelable
import android.view.View
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import com.beswatch.app.data.archive.ArchiveSource
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.beswatch.app.R
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.ContentKind
import com.beswatch.app.ui.UnifiedSourcesActivity
import com.beswatch.app.ui.M3uCatalogAdapter
import com.beswatch.app.ui.HomePosterCard
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogMovie
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbCatalogRepository
import com.beswatch.app.data.tmdb.TmdbCatalogSeries
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import com.beswatch.app.data.tmdb.TmdbTvRepository
import com.beswatch.app.data.library.LibraryList
import com.beswatch.app.data.library.SeriesContinuePicker
import com.beswatch.app.data.library.SeriesResumeStore
import com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity
import com.beswatch.app.ui.tmdb.TmdbSearchActivity
import com.beswatch.app.ui.tmdb.TmdbListActivity
import com.beswatch.app.ui.tmdb.TmdbSeriesListActivity
import com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity
import kotlinx.coroutines.launch
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchiveProgressStore
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.library.TmdbFavorite
import com.beswatch.app.data.library.TmdbLibraryKey
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.library.TmdbSeriesFavorite
import com.beswatch.app.databinding.ActivityCatalogHomeBinding
import com.beswatch.app.databinding.CatalogHomeContentBinding
import com.beswatch.app.ui.MainActivity
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import com.beswatch.app.ui.archive.ArchiveMyListAdapter
import android.util.Log
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import kotlin.math.abs

open class CatalogHomeActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCatalogHomeBinding
    private lateinit var content: CatalogHomeContentBinding
    private var headerSettingsPadding = Rect()
    private val settingsEntry: View get() = binding.catalogRailSettings ?: content.catalogSettings
    private lateinit var grid: GridLayoutManager
    private var glowFront: View? = null
    private var glowHandler: android.os.Handler? = null
    private var glowPending: Runnable? = null
    private var glowColour: Int? = null
    private var glowBack: View? = null
    private var glowTopIsFront = true

    private val sectionCoordinator by lazy { createPlayabilityCoordinator() }
    private val sectionCatalogue by lazy {
        VerifiedCatalogue(
            sources = { runCatching { readHomeSources() }.getOrDefault(emptyList()) },
            load = { source -> loadHomeSource(source) },
            coordinator = sectionCoordinator,
            pageLoader = { source, page -> loadHomeSourcePage(source, page) },
        )
    }
    private var sectionRows = emptyList<VerifiedCatalogue.Row>()
    private var sectionJob: kotlinx.coroutines.Job? = null
    private var sectionLoadAttempted = false
    private var sectionLoading = false
    private var genreFilterId: Int?
        get() = sectionStates.getValue(activeSection).genreId
        set(value) { sectionStates.getValue(activeSection).genreId = value }
    private var genreJob: kotlinx.coroutines.Job? = null
    private lateinit var genreControls: CatalogGenreControls
    private var restoreGenreDrawer = false
    private var restoreGenreDrawerFocus: String? = null
    private var pendingDiscoverSelection = false
    private var catalogueSources = emptyList<com.beswatch.app.data.catalog.HomeSource>()
    private var moreJob: Job? = null
    private var moreLoading = false
    private val sectionExpiry = android.os.Handler(android.os.Looper.getMainLooper())
    private lateinit var navigation: Map<CatalogSection, View>
    private lateinit var categoryBack: OnBackPressedCallback
    private val sourceRegistry by lazy { createRegistryStore() }
    private val sectionStates = CatalogSection.values().associateWith { CatalogSectionState() }.apply {
        getValue(CatalogSection.HOME).focusTarget = FEATURE_FOCUS
    }
    private var activeSection = CatalogSection.HOME
    private var renderGeneration = 0
    private var layoutReady = false
    private var archiveLaunchInProgress = false
    private var continueLaunchInProgress = false
    private var continueItems = emptyList<ContinueCard>()
    private var continueRequest: Job? = null
    private var continueGeneration = 0
    private var continueFocusPending = false
    private lateinit var continueLayout: LinearLayoutManager
    private val thumbnailLoader by lazy { ArchiveThumbnailLoader() }
    private var continueImagesActive = false
    private var pendingHide: Deferred<Result<Unit>>? = null
    private var hideIdentifier: String? = null
    private var hideIndex = 0
    private var continueError = false
    private var myListOpen = false
    private var embeddedMyListItems: List<com.beswatch.app.data.archive.ArchiveEntry> = emptyList()
    private var embeddedMyListLoaded = false
    private var embeddedMyListJob: Job? = null
    private var embeddedMyListFocusEpoch: Int? = null
    private var embeddedDetailsLaunch = false
    private var discoverSection = CatalogSection.DISCOVER
    private var searchLaunchInProgress = false
    private var settingsLaunchInProgress = false
    private var demoLaunchInProgress = false
    private var sourcesLaunchInProgress = false
    private var favoritesItems = emptyList<ArchiveEntry>()
    private var favoritesPosters: Map<String, String> = emptyMap()
    private var favoritesRequest: Job? = null
    private var favoritesGeneration = 0
    private var homeFocusPending = false
    private var homeScrollPosition = 0
    private var movieRailState: Parcelable? = null
    private var seriesRailState: Parcelable? = null
    private var seriesPopularRailState: Parcelable? = null
    private var favoritesRailState: Parcelable? = null
    private var focusEpoch = 0
    private lateinit var sourceShelves: HomeSourceShelves
    /** Test seam: legacy fixtures opt out; production always enables TMDb rails. */
    protected open val tmdbHomeEnabled: Boolean get() = true
    private val tmdbRepository by lazy { createTmdbRepository() }
    private val tmdbTvRepository by lazy { createTmdbTvRepository() }
    private var tmdbHomeAttempted = false
    private var popularJob: Job? = null
    private var trendingJob: Job? = null
    private var seriesPopularJob: Job? = null
    private var popularItems: List<TmdbCatalogMovie> = emptyList()
    private var trendingItems: List<TmdbCatalogMovie> = emptyList()
    private var seriesPopularItems: List<TmdbCatalogSeries> = emptyList()
    private var popularLoading = false
    private var trendingLoading = false
    private var seriesPopularLoading = false
    private var popularError: TmdbCatalogException? = null
    private var trendingError: TmdbCatalogException? = null
    private var seriesPopularError: TmdbCatalogException? = null
    private var popularGeneration = 0
    private var trendingGeneration = 0
    private var seriesPopularGeneration = 0
    private var tmdbSeriesItems: List<TmdbCatalogSeries> = emptyList()
    private var tmdbSeriesPage = 0
    private var tmdbSeriesHasMore = false
    private var tmdbSeriesLoading = false
    private var tmdbSeriesError: TmdbCatalogException? = null
    private var tmdbSeriesAttempted = false
    private var tmdbSeriesJob: Job? = null
    private var tmdbSeriesGeneration = 0
    private val tmdbSectionStates = mutableMapOf<CatalogSection, TmdbGridState>()
    private var tmdbSectionJob: Job? = null
    private var tmdbSectionGeneration = 0
    private val tmdbLibraryStore by lazy { createTmdbLibraryStore() }
    private val seriesResumeStore by lazy { SeriesResumeStore(this) }
    private var embeddedTmdbPosters: Map<String, String?> = emptyMap()
    protected open fun createRegistryStore() = SourceRegistryStore(this)
    protected open fun createTmdbRepository(): TmdbCatalogRepository = TmdbCatalogRepository()
    protected open fun createTmdbTvRepository(): TmdbTvRepository = TmdbTvRepository()
    protected open fun createTmdbLibraryStore(): TmdbLibraryStore = TmdbLibraryStore(this)
    protected open suspend fun loadTmdbPopular(): TmdbCatalogPage = tmdbRepository.popular(1)
    protected open suspend fun loadTmdbTrending(): TmdbCatalogPage = tmdbRepository.trending(1)
    protected open suspend fun loadTmdbSeriesPopular(): TmdbSeriesPage = tmdbTvRepository.popular(1)
    protected open suspend fun loadTmdbSeriesSectionPage(page: Int): TmdbSeriesPage =
        tmdbTvRepository.popular(page)
    internal open suspend fun loadTmdbSectionPage(section: CatalogSection, page: Int): TmdbCatalogPage =
        if (section == CatalogSection.MOVIES) tmdbRepository.discover(page) else tmdbRepository.trending(page)
    protected open suspend fun loadHomeTmdbFavorites(): List<TmdbFavorite> = tmdbLibraryStore.favorites()
    protected open suspend fun loadHomeTmdbSeriesFavorites(): List<TmdbSeriesFavorite> =
        tmdbLibraryStore.seriesFavorites()
    protected open fun readHomeSources() = sourceRegistry.enabledSources()
    protected open fun createCatalogIndexStore(): com.beswatch.app.data.catalog.CatalogIndexStore? =
        com.beswatch.app.data.catalog.CatalogIndexStore(this) { readHomeSources() }
    private val posterEnricher = PosterEnricher(
        movie = { title, date -> lookupCatalogueMetadata(title, date) },
        search = { title -> lookupCatalogueMetadata(title, null) },
    )
    protected open suspend fun lookupCatalogueMetadata(title: String, date: String?): com.beswatch.app.data.tmdb.TmdbLookup? =
        if (date.isNullOrBlank()) com.beswatch.app.data.tmdb.TmdbRepository().lookupByTitle(title)
        else com.beswatch.app.data.tmdb.TmdbRepository().lookup(title, date)

    private val posterSection: Boolean get() = activeSection != CatalogSection.HOME
    private val television: Boolean get() = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK ==
        android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
    private val compactDiscover: Boolean get() = activeSection == CatalogSection.DISCOVER && television && resources.configuration.screenHeightDp <= 600

    protected open suspend fun loadHomeSource(source: com.beswatch.app.data.catalog.HomeSource) =
        posterEnricher.enrich(com.beswatch.app.data.catalog.HomeSources.load(source))
    protected open suspend fun loadHomeSourcePage(source: com.beswatch.app.data.catalog.HomeSource, page: Int) =
        posterEnricher.enrich(com.beswatch.app.data.catalog.HomeSources.loadPage(source, page))
    // Catalogue cards are revealed progressively, so each probe only needs a short budget; the
    // verifier's DEFAULT envelope stays available for background or later phases. The coordinator
    // (and its store) is process-scoped so a recreated activity reuses fresh evidence.
    protected open fun createPlayabilityCoordinator() =
        com.beswatch.app.data.playability.CataloguePlayability.coordinator(applicationContext)
    protected open suspend fun resolveHomeTilvids(uuid: String) = com.beswatch.app.data.archive.TilvidsRepository().playback(uuid)
    protected open suspend fun loadHomeSourceThumbnail(url: String, tilvids: Boolean): Bitmap? {
        if (tilvids && com.beswatch.app.data.archive.TilvidsRepository.thumbnailUrl(url) == null) return null
        return thumbnailLoader.loadUrl(url, sameOriginOnly = tilvids)
    }

    protected open suspend fun loadContinueItems(): List<ArchiveEntry> = ArchiveProgressStore.get(this).continuing()
    protected open fun hideContinueItem(identifier: String): Deferred<Result<Unit>> = ArchiveProgressStore.get(this).hide(identifier)
    protected open suspend fun loadContinueThumbnail(identifier: String): Bitmap? {
        val entry = continueItems.firstOrNull { it.identifier == identifier }
        entry?.posterUrl?.takeIf { it.isNotBlank() }?.let { poster ->
            thumbnailLoader.loadUrl(poster, sameOriginOnly = false)?.let { return it }
        }
        if (entry?.source != null) return null
        val tmdb = entry?.let { posterEnricher.poster(it.title, it.date) }
        if (tmdb != null) thumbnailLoader.loadUrl(tmdb, sameOriginOnly = false)?.let { return it }
        return thumbnailLoader.load(identifier)
    }
    protected open suspend fun loadHomeFavorites(): List<ArchiveEntry> = ArchiveProgressStore.get(this).favorites().take(10)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCatalogHomeBinding.inflate(layoutInflater)
        content = binding.catalogContent
        headerSettingsPadding = Rect(content.catalogSettings.paddingLeft, content.catalogSettings.paddingTop,
            content.catalogSettings.paddingRight, content.catalogSettings.paddingBottom)
        setContentView(binding.root)
        genreControls = CatalogGenreControls(this, content.catalogGenreScroll, content.catalogGenreChips, content.catalogGenreOverflow,
            { applyGenre(it) }, { focusVisibleGridCard() })
        restoreGenreDrawer = savedInstanceState?.getBoolean("catalog.genreDrawer") ?: false
        restoreGenreDrawerFocus = savedInstanceState?.getString("catalog.genreDrawerFocus")
        if (binding.catalogRailSettings != null) content.catalogSettings.visibility = View.GONE
        glowFront = findViewById(R.id.catalogGlow)
        glowBack = findViewById(R.id.catalogGlowBack)
        if (binding.catalogRailMovies != null) {
            content.catalogBrand.setText(R.string.filmhub_tv_brand)

        }
        settingsLaunchInProgress = savedInstanceState?.getBoolean("catalog.settingsLaunch", false) ?: false
        settingsEntry.setOnClickListener {
            if (activeSection == CatalogSection.DISCOVER && settingsEntry === content.catalogSettings) openSearch(DISCOVER_SEARCH_FOCUS)
            else openSettings()
        }
        if (settingsEntry !== content.catalogSettings) content.catalogSettings.setOnClickListener { openSearch(DISCOVER_SEARCH_FOCUS) }

        refreshArchiveAction()
        ViewCompat.setAccessibilityHeading(content.catalogBrand, true)
        ViewCompat.setAccessibilityHeading(content.catalogHeading, true)
        restoreSections(savedInstanceState)
        continueLaunchInProgress = savedInstanceState?.getBoolean(CONTINUE_LAUNCH, false) ?: false
        continueLayout = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        content.catalogContinueRail.layoutManager = continueLayout
        content.catalogContinueRail.isSaveEnabled = false
        content.catalogContinueRetry.setOnClickListener {
            hideIdentifier?.let { hideContinue(it) } ?: refreshContinueItems()
        }
        content.catalogContinueRail.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> tryRestoreContinueFocus() }
        content.catalogContinueRail.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { view.post { tryRestoreContinueFocus() } }
            override fun onChildViewDetachedFromWindow(view: View) {}
        })
        ViewCompat.setAccessibilityHeading(content.catalogContinueHeading, true)
        navigation = mapOf(
            CatalogSection.HOME to binding.catalogNavHome,
            CatalogSection.DISCOVER to binding.catalogNavDiscover,
            CatalogSection.MOVIES to (binding.catalogRailMovies ?: content.catalogNavMovies),
            CatalogSection.TMDB_SERIES to (binding.catalogRailSeries ?: content.catalogSeriesShortcut)
        )
        navigation.forEach { (section, button) ->
            button.setOnClickListener {
                if (section == CatalogSection.TMDB_SERIES && !tmdbHomeEnabled) {
                    navigateTo(CatalogSection.SERIES, button.hasFocus())
                } else {
                    navigateTo(section, button.hasFocus())
                }
            }
        }
        content.catalogNavMovies.setOnClickListener { selectKind(CatalogSection.MOVIES) }
        content.catalogNavSeries.setOnClickListener { selectKind(CatalogSection.SERIES) }
        content.catalogSeriesShortcut.isVisible = tmdbHomeEnabled && binding.catalogRailSeries == null &&
            activeSection == CatalogSection.HOME
        binding.catalogNavDiscover.setOnClickListener { navigateTo(CatalogSection.DISCOVER, binding.catalogNavDiscover.hasFocus()) }
        content.catalogFilterAll.setOnClickListener { selectKind(CatalogSection.DISCOVER) }
        binding.catalogNavMyList.setOnClickListener {
            openMyListSection(binding.catalogRail != null && binding.catalogNavMyList.hasFocus())
        }
        content.catalogFavoritesAll.setOnClickListener { openMyListSection() }
        content.catalogDiscoverAll.setOnClickListener { navigateTo(CatalogSection.DISCOVER) }
        content.catalogLegacy.setOnClickListener { openSources(LEGACY_FOCUS) }
        binding.catalogNavSources.setOnClickListener { showSourceManagement(SOURCES_NAV_FOCUS) }
        content.catalogFavoritesRetry.setOnClickListener { refreshHomeFavorites() }
        binding.catalogNavSearch.setOnClickListener { openSearch(SEARCH_FOCUS) }
        content.catalogArchive.setOnClickListener {
            if (!archiveLaunchInProgress) {
                captureSectionState()
                sectionStates.getValue(activeSection).focusTarget = SOURCE_FOCUS
                archiveLaunchInProgress = true
                content.catalogArchive.isEnabled = false
                val saved = runCatching { sourceRegistry.read().any { it.source.provider == HomeProvider.ARCHIVE } }.getOrDefault(false)
                startActivity(if (saved) ArchiveCatalogActivity.intent(this) else UnifiedSourcesActivity.intent(this))
            }
        }
        grid = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        content.catalogGrid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return
                val last = grid.findLastVisibleItemPosition()
                val total = grid.itemCount
                // Prefetch the next verified batch just before the reader reaches the end.
                if (total > 0 && last >= total - 4) loadMoreCatalogue()
            }
        })
        content.catalogGrid.layoutManager = grid
        content.catalogGrid.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                val density = resources.displayMetrics.density
                outRect.bottom = ((if (posterSection) 20 else 10) * density).roundToInt()
                if (posterSection) {
                    outRect.left = (8 * density).roundToInt()
                    outRect.right = outRect.left
                }
            }
        })
        // Each section owns its layout and selection instead of sharing RecyclerView hierarchy state.
        content.catalogGrid.isSaveEnabled = false
        content.catalogMore.setOnClickListener { loadMoreCatalogue() }
        content.catalogSectionRetry.setOnClickListener {
            if (activeSection == CatalogSection.TMDB_SERIES) {
                loadTmdbSeriesSection(1)
            } else if (tmdbHomeEnabled && isTmdbSection(activeSection)) {
                loadTmdbSection(activeSection, 1)
            }
        }
        configureShowcase()
        // Home is content-first: source management lives in the rail, not under the shelves.
        // Home is content-first: no source card either; the rail owns source management.
        content.catalogFeature.visibility = View.GONE
        content.catalogFooterTitle.visibility = View.GONE
        content.catalogFooterRow.visibility = View.GONE
        content.catalogFooterOrigin.visibility = View.GONE
        setupCollapsibleRail()
        sourceShelves = HomeSourceShelves(this, content.catalogSourceShelves, { readHomeSources() }, { loadHomeSource(it) },
            { url, tilvids -> loadHomeSourceThumbnail(url, tilvids) }, { resolveHomeTilvids(it) }, { target ->
                if (!homeFocusPending) sectionStates.getValue(CatalogSection.HOME).focusTarget = target
            }, { intent, target ->
                if (!demoLaunchInProgress && activeSection == CatalogSection.HOME) {
                    captureSectionState()
                    sectionStates.getValue(CatalogSection.HOME).focusTarget = target
                    demoLaunchInProgress = true
                    startActivity(intent)
                }
            }, savedInstanceState, createCatalogIndexStore(), createPlayabilityCoordinator())
        categoryBack = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                // navigateTo sees the open list, so it also re-renders Home instead of early-returning.
                navigateTo(CatalogSection.HOME)
                if (binding.catalogRail != null) binding.catalogNavMyList.requestFocus()
            }
        }
        onBackPressedDispatcher.addCallback(this, categoryBack)
        renderSection()
        loadCatalogue()
        loadTmdbHomeIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        continueImagesActive = true
        val returningFromArchive = archiveLaunchInProgress
        val returningFromSearch = searchLaunchInProgress
        searchLaunchInProgress = false
        val returningFromSources = sourcesLaunchInProgress
        sourcesLaunchInProgress = false
        content.catalogLegacy.isEnabled = true
        binding.catalogNavSources.isEnabled = true
        if (demoLaunchInProgress) homeFocusPending = activeSection == CatalogSection.HOME
        val pendingHomeFocusTarget = if (homeFocusPending) {
            sectionStates.getValue(CatalogSection.HOME).focusTarget
        } else {
            null
        }
        demoLaunchInProgress = false
        embeddedDetailsLaunch = false
        binding.catalogNavMyList.isEnabled = true
        archiveLaunchInProgress = false
        content.catalogArchive.isEnabled = true
        refreshArchiveAction()
        if (returningFromArchive && !content.catalogArchive.isInTouchMode) content.catalogArchive.requestFocus()
        if (returningFromSources && !binding.root.isInTouchMode) {
            restoreFocus(sectionStates.getValue(activeSection).focusTarget, 0, false)
        }
        if (returningFromSearch && !binding.root.isInTouchMode) {
            homeFocusPending = false; continueFocusPending = false
            if (sectionStates.getValue(activeSection).focusTarget == DISCOVER_SEARCH_FOCUS) content.catalogSettings.requestFocus()
            else binding.catalogNavSearch.requestFocus()
        }
        if (continueLaunchInProgress) continueFocusPending = true
        continueLaunchInProgress = false
        refreshContinueItems()
        refreshHomeFavorites()
        sourceShelves.resume()
        updateContinueImages()
        if (settingsLaunchInProgress) {
            settingsLaunchInProgress = false
            homeFocusPending = false; continueFocusPending = false
            if (!binding.root.isInTouchMode) {
                settingsEntry.requestFocus()
                // The catalogue refresh that follows resume must not steal this focus back to a rail.
                binding.root.post { if (!binding.root.isInTouchMode && !settingsLaunchInProgress) settingsEntry.requestFocus() }
            }
        }
        consumeDestination()
        val enabled = runCatching { readHomeSources() }.getOrDefault(emptyList())
        if (enabled != catalogueSources) {
            sectionJob?.cancel()
            moreJob?.cancel()
            moreLoading = false
            sectionCatalogue.clear()
            sectionLoadAttempted = false
        }
        if (!sectionLoadAttempted) loadCatalogue()
        else {
            captureSectionState()
            if (pendingHomeFocusTarget != null) {
                sectionStates.getValue(CatalogSection.HOME).focusTarget = pendingHomeFocusTarget
            }
            renderSection(preserveGridPosition = true)
        }
        if (homeFocusPending) {
            val target = pendingHomeFocusTarget
                ?: sectionStates.getValue(CatalogSection.HOME).focusTarget
            if (target.startsWith(POPULAR_FOCUS) || target.startsWith(MOVIE_FOCUS)) {
                binding.root.post { tryRestoreHomeFocus() }
            }
        }
        if (restoreGenreDrawer && activeSection != CatalogSection.HOME) {
            binding.root.doOnNextLayout {
                if (restoreGenreDrawer && activeSection != CatalogSection.HOME &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    genreControls.show(restoreGenreDrawerFocus)
                    if (genreControls.isOpen) restoreGenreDrawer = false
                }
            }
            binding.root.requestLayout()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun consumeDestination() {
        val destination = intent.getStringExtra(DESTINATION) ?: return
        intent.removeExtra(DESTINATION)
        when (destination) {
            "home", "discover", "movies", "series" -> {
                val section = CatalogSection.fromKey(destination)
                navigateTo(section, true)
                navButton(section)?.requestFocus()
            }
            "mylist" -> binding.catalogNavMyList.performClick()
            "sources" -> binding.catalogNavSources.performClick()
            "search" -> binding.catalogNavSearch.performClick()
        }
    }

    private val archiveProgressStore by lazy { com.beswatch.app.data.archive.ArchiveProgressStore.get(this) }
    private val sourceProgressStore by lazy { com.beswatch.app.data.catalog.SourceProgressStore.get(this) }

    private fun refreshContinueItems() {
        continueRequest?.cancel()
        val current = ++continueGeneration
        continueRequest = lifecycleScope.launch {
            try {
                pendingHide?.await()?.getOrThrow()
                val archive = loadContinueItems().map { ContinueCard(it.identifier, it.title, it.date) }
                val sourceCards = sourceProgressStore.continuing().map { ContinueCard(it.ref.focusKey, it.title, source = it) }
                val movieCards = if (tmdbHomeEnabled) tmdbLibraryStore.continuingMovies(8).map { progress ->
                    ContinueCard(
                        identifier = TmdbLibraryKey.movie(progress.movieId),
                        title = "${progress.title} · ${formatPosition(progress.position)}",
                        tmdbMovieId = progress.movieId,
                        posterUrl = progress.posterUrl,
                        verifiedPositionMs = progress.position,
                    )
                } else emptyList()
                val episodeCards = if (tmdbHomeEnabled) {
                    SeriesContinuePicker.latestPerSeries(
                        tmdbLibraryStore.continuingEpisodes(16),
                        seriesResumeStore::last,
                    )
                        .take(8)
                        .map { progress ->
                            ContinueCard(
                                identifier = TmdbLibraryKey.episode(
                                    progress.seriesId,
                                    progress.seasonNumber,
                                    progress.episodeNumber,
                                ),
                                title = "${progress.title.replace(Regex("\\s*[·ÂÃ].*$"), "").trim()} · " +
                                    "S${progress.seasonNumber}E${progress.episodeNumber}",
                                tmdbSeriesId = progress.seriesId,
                                seasonNumber = progress.seasonNumber,
                                episodeNumber = progress.episodeNumber,
                                posterUrl = progress.posterUrl,
                                verifiedPositionMs = progress.position,
                            )
                        }
                } else emptyList()
                val items = movieCards + episodeCards + sourceCards + archive
                Log.i("ContinueWatch", "movie=${movieCards.size} episode=${episodeCards.size} source=${sourceCards.size} archive=${archive.size}")
                if (current != continueGeneration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                if (pendingHide != null) {
                    val state = sectionStates.getValue(CatalogSection.HOME)
                    if (state.focusTarget == CONTINUE_FOCUS + hideIdentifier + ":remove") {
                        state.focusTarget = items.getOrNull(hideIndex.coerceAtMost((items.size - 1).coerceAtLeast(0)))?.let { CONTINUE_FOCUS + it.identifier + ":remove" } ?: SOURCE_FOCUS
                        continueFocusPending = true
                    }
                }
                pendingHide = null
                hideIdentifier = null
                continueError = false
                content.catalogContinueRetry.visibility = View.GONE
                (content.catalogContinueRail.adapter as? ArchiveContinueAdapter)?.setBusy(false)
                showContinueItems(items)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (current != continueGeneration) return@launch
                pendingHide = null
                continueError = true
                (content.catalogContinueRail.adapter as? ArchiveContinueAdapter)?.setBusy(false)
                content.catalogContinueRetry.visibility = if (activeSection == CatalogSection.HOME) View.VISIBLE else View.GONE
            }
        }
    }

    /** Listem opens inside the catalogue, so the TV rail never disappears while browsing it. */
    private fun openMyListSection(keepNavigationFocus: Boolean = false) {
        captureSectionState()
        embeddedMyListFocusEpoch = if (keepNavigationFocus) null else focusEpoch
        myListOpen = true
        embeddedMyListLoaded = false
        content.catalogHomeScroll.visibility = View.GONE
        content.catalogDiscover.visibility = View.GONE
        content.catalogMyList.visibility = View.VISIBLE
        navigation.forEach { (_, button) -> button.isSelected = false }
        binding.catalogNavMyList.isSelected = true
        content.catalogGenreHeader.visibility = View.GONE
        content.catalogContentsHeader.visibility = View.GONE
        categoryBack.isEnabled = true
        loadEmbeddedMyList()
    }

    private fun loadEmbeddedMyList() {
        if (embeddedMyListLoaded) { showEmbeddedMyList(); return }
        content.catalogMyListProgress.visibility = View.VISIBLE
        content.catalogMyListEmpty.visibility = View.GONE
        embeddedMyListJob?.cancel()
        embeddedMyListJob = lifecycleScope.launch {
            val rows = runCatching { loadHomeLibraryRows() }.getOrDefault(emptyList())
            if (!myListOpen) return@launch
            embeddedTmdbPosters = LibraryList.posters(rows)
            embeddedMyListItems = LibraryList.entries(rows)
            embeddedMyListLoaded = true
            content.catalogMyListProgress.visibility = View.GONE
            showEmbeddedMyList()
        }
    }

    /** My List covers keep the same TMDB-first order as the rest of the catalogue. */
    protected open suspend fun loadEmbeddedMyListThumbnail(identifier: String): android.graphics.Bitmap? {
        embeddedTmdbPosters[identifier]?.let { url ->
            thumbnailLoader.loadUrl(url, sameOriginOnly = true)?.let { return it }
        }
        val entry = embeddedMyListItems.firstOrNull { it.identifier == identifier }
        val tmdb = entry?.takeUnless {
            TmdbLibraryStore.movieId(it.identifier) != null ||
                TmdbLibraryKey.seriesId(it.identifier) != null
        }?.let { posterEnricher.poster(it.title, it.date) }
        if (tmdb != null) thumbnailLoader.loadUrl(tmdb, sameOriginOnly = false)?.let { return it }
        return thumbnailLoader.load(identifier)
    }

    private fun showEmbeddedMyList() {
        val items = embeddedMyListItems
        content.catalogMyListEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        val grid = content.catalogMyListGrid
        grid.layoutManager = GridLayoutManager(this, if (television) 4 else resources.getInteger(R.integer.catalog_columns))
        grid.isSaveEnabled = false
        grid.adapter = ArchiveMyListAdapter(items, lifecycleScope, { loadEmbeddedMyListThumbnail(it) }, {}, horizontal = false,
            homePoster = if (television) HomePosterCard(196) else null,
            validThumbnailKey = { identifier ->
                com.beswatch.app.data.archive.ArchiveSource.validIdentifier(identifier) ||
                    TmdbLibraryStore.movieId(identifier) != null ||
                    TmdbLibraryKey.seriesId(identifier) != null
            }) { item ->
            if (!embeddedDetailsLaunch && myListOpen) {
                embeddedDetailsLaunch = true
                openLibraryItem(item.identifier)
            }
        }
        (grid.adapter as? ArchiveMyListAdapter)?.setImagesEnabled(true)
        val epoch = embeddedMyListFocusEpoch
        grid.post {
            if (myListOpen && epoch != null && epoch == focusEpoch && grid.findFocus() == null) {
                (grid.findViewHolderForAdapterPosition(0)?.itemView ?: grid).requestFocus()
            }
        }
    }

    private fun openSources(target: String) {
        if (sourcesLaunchInProgress) return
        captureSectionState()
        sectionStates.getValue(activeSection).focusTarget = target
        sourcesLaunchInProgress = true
        content.catalogLegacy.isEnabled = false
        binding.catalogNavSources.isEnabled = false
        startActivity(Intent(this, MainActivity::class.java))
    }

    // TV rail: an icon strip while the user is browsing content, expanding with labels while focused.
    private var railExpanded = true
    private var railExpandedWidth = 0
    private val railLabels = LinkedHashMap<View, CharSequence>()

    /** Waits for focus to settle before sampling the poster, so fast D-pad scrolling never repaints. */
    /** Waits for focus to settle before sampling the poster, so fast D-pad scrolling never repaints. */
    /** Uses the bitmap the card already shows; vector placeholders are rasterised as-is. */
    private fun posterBitmap(focused: View?): android.graphics.Bitmap? {
        val image = focused?.findViewById<android.widget.ImageView?>(R.id.myListImage)
            ?: focused?.findViewById(R.id.continueThumbnail) ?: return null
        val drawable = image.drawable ?: return null
        if (drawable is android.graphics.drawable.BitmapDrawable) return drawable.bitmap
        // A continuing card always has a real thumbnail on the way; its placeholder must not tint
        // the background, or a black-and-white poster would glow in the placeholder colour.
        if (focused?.findViewById<View?>(R.id.continueRemove) != null) return null
        val width = image.width.takeIf { it > 0 } ?: 96
        val height = image.height.takeIf { it > 0 } ?: 96
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(android.graphics.Canvas(bitmap))
        return bitmap
    }

    private fun scheduleGlow(focused: View?) {
        val glow = glowFront ?: return
        // Sections (KeÅŸfet/Filmler/Diziler) use the same wash, sampled from their grid card.
        val rail = binding.catalogRail
        if (focused != null && rail != null && isInsideRail(rail, focused)) return   // keep the last glow
        glowPending?.let { glowHandler?.removeCallbacks(it) }
        val handler = glowHandler ?: android.os.Handler(android.os.Looper.getMainLooper()).also { glowHandler = it }
        val task = Runnable {
            val colour = PosterGlow.swatch(posterBitmap(focused))
            glowColour = colour
            fadeGlow(colour)
        }
        glowPending = task
        handler.postDelayed(task, GLOW_SETTLE_MILLIS)
    }

    /** Cross-fades the new wash over the previous one; both layers only ever animate their alpha. */
    private fun fadeGlow(colour: Int?) {
        val front = glowFront ?: return
        val back = glowBack
        if (colour == null) {
            val top = if (glowTopIsFront) front else back
            top?.let { animateGlowAlpha(it, 0f) }
            glowColour = null
            return
        }
        glowColour = colour
        if (back == null) {
            front.background = PosterGlowDrawable(colour)
            front.visibility = View.VISIBLE
            animateGlowAlpha(front, GLOW_ALPHA)
            return
        }
        val incoming = if (glowTopIsFront) back else front
        val outgoing = if (glowTopIsFront) front else back
        incoming.background = PosterGlowDrawable(colour)
        incoming.visibility = View.VISIBLE
        incoming.alpha = 0f
        animateGlowAlpha(incoming, GLOW_ALPHA)
        animateGlowAlpha(outgoing, 0f)
        glowTopIsFront = !glowTopIsFront
    }

    private fun animateGlowAlpha(view: View, target: Float) {
        val scale = runCatching {
            android.provider.Settings.Global.getFloat(
                contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            )
        }.getOrDefault(1f)
        view.animate().cancel()
        if (scale == 0f) view.alpha = target
        else view.animate().alpha(target).setDuration(GLOW_FADE_MILLIS.toLong()).start()
    }

    private fun setupCollapsibleRail() {
        val rail = binding.catalogRail ?: return
        railExpandedWidth = rail.layoutParams.width
        val buttons = listOfNotNull(
            binding.catalogNavHome, binding.catalogNavDiscover, binding.catalogRailMovies,
            binding.catalogRailSeries, binding.catalogNavMyList, binding.catalogNavSources,
            binding.catalogNavSearch,
        )
        buttons.forEach { button ->
            val label = button.contentDescription?.takeIf { it.isNotBlank() }
                ?: (button as? android.widget.TextView)?.text?.toString().orEmpty()
            railLabels[button] = label
            if (button.contentDescription.isNullOrBlank()) button.contentDescription = label
            button.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) setRailExpanded(true) }
        }
        binding.root.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            setRailExpanded(newFocus != null && isInsideRail(rail, newFocus))
            scheduleGlow(newFocus)
        }
        setRailExpanded(false)
    }

    private fun isInsideRail(rail: View, focused: View): Boolean {
        var current: View? = focused
        while (current != null) {
            if (current === rail) return true
            current = current.parent as? View
        }
        return false
    }

    private fun setRailExpanded(expanded: Boolean) {
        val rail = binding.catalogRail ?: return
        if (railExpanded == expanded && rail.layoutParams.width != 0) return
        railExpanded = expanded
        val width = if (expanded) railExpandedWidth else (64 * resources.displayMetrics.density).toInt()
        rail.layoutParams = rail.layoutParams.apply { this.width = width }
        (rail.getChildAt(0) as? android.widget.TextView)?.let { brand ->
            val showCompactBrand = !(activeSection == CatalogSection.HOME && !expanded)
            brand.visibility = if (showCompactBrand) View.VISIBLE else View.GONE
            brand.maxLines = if (expanded) 1 else 2
            brand.textSize = if (expanded) 24f else 12f
            brand.text = if (expanded) getText(R.string.filmhub_tv_brand) else compactRailBrand()
        }
        railLabels.forEach { (view, label) -> (view as? android.widget.TextView)?.text = if (expanded) label else "" }
        rail.requestLayout()
        applyBrandHeaderVisibility()
    }

    /** Two-line full wordmark keeps one BESWatch mark visible while the TV rail is icon-only. */
    private fun compactRailBrand(): CharSequence = android.text.SpannableString("BES\nWatch").apply {
        setSpan(
            android.text.style.ForegroundColorSpan(getColor(R.color.app_text_primary)),
            0, 3, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        setSpan(
            android.text.style.ForegroundColorSpan(getColor(R.color.beswatch_turquoise)),
            4, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
    }

    /** Exactly one wordmark: expanded rail or non-Home rail, or the phone content header. */
    private fun applyBrandHeaderVisibility() {
        if (!::content.isInitialized) return
        val rail = binding.catalogRail
        val railExists = rail != null
        val hideContentBrand = railExists && (activeSection != CatalogSection.HOME || railExpanded)
        content.catalogBrandHeader.visibility = if (hideContentBrand) View.GONE else View.VISIBLE
        (rail?.getChildAt(0) as? android.widget.TextView)?.let { brand ->
            val showRailBrand = railExists && (activeSection != CatalogSection.HOME || railExpanded)
            brand.visibility = if (showRailBrand) View.VISIBLE else View.GONE
            if (showRailBrand) {
                brand.maxLines = if (railExpanded) 1 else 2
                brand.textSize = if (railExpanded) 24f else 12f
                brand.text = if (railExpanded) getText(R.string.filmhub_tv_brand) else compactRailBrand()
            }
        }
    }
    private fun configureShowcase() {
        content.catalogHomeEmpty.visibility = View.GONE
        content.catalogFeatureTitle.setText(R.string.home_sources_feature_title)
        content.catalogFeatureMetadata.setText(R.string.home_sources_origin)
        content.catalogFeatureDetails.setText(R.string.catalog_nav_sources)
        content.catalogFeatureDetails.contentDescription = getString(R.string.catalog_nav_sources)
        content.catalogFeatureDetails.setOnClickListener { openSources(FEATURE_FOCUS) }
        if (!tmdbHomeEnabled) {
            content.catalogMovieRail.visibility = View.GONE
            content.catalogPopularHeader.visibility = View.GONE
            content.catalogPopularRail.visibility = View.GONE
            content.catalogPopularStatus.visibility = View.GONE
            content.catalogPopularRetry.visibility = View.GONE
            content.catalogSeriesPopularHeader.visibility = View.GONE
            content.catalogSeriesPopularStatus.visibility = View.GONE
            content.catalogSeriesPopularRetry.visibility = View.GONE
            content.catalogSeriesPopularRail.visibility = View.GONE
            content.catalogDiscoverAll.isEnabled = true
            content.catalogDiscoverAll.alpha = 1f
        } else {
            content.catalogPopularHeader.visibility = View.VISIBLE
            content.catalogPopularAll.isEnabled = true
            content.catalogPopularAll.alpha = 1f
            content.catalogPopularAll.setOnClickListener { openTmdbList(TmdbListActivity.MODE_POPULAR) }
            content.catalogDiscoverAll.isEnabled = true
            content.catalogDiscoverAll.alpha = 1f
            content.catalogDiscoverAll.setOnClickListener { openTmdbList(TmdbListActivity.MODE_TRENDING) }
            content.catalogPopularRetry.setOnClickListener { loadPopular() }
            content.catalogDiscoverRetry.setOnClickListener { loadTrending() }
            content.catalogSeriesPopularAll.setOnClickListener { openSeriesList() }
            content.catalogSeriesPopularRetry.setOnClickListener { loadSeriesPopular() }
            for (rail in listOf(content.catalogPopularRail, content.catalogMovieRail, content.catalogSeriesPopularRail)) {
                rail.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> tryRestoreHomeFocus() }
                rail.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                    override fun onChildViewAttachedToWindow(view: View) { view.post { tryRestoreHomeFocus() } }
                    override fun onChildViewDetachedFromWindow(view: View) {}
                })
            }
        }
        content.catalogSeriesRail.visibility = View.GONE
        content.catalogFavoritesRail.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        content.catalogFavoritesRail.isSaveEnabled = false
        for (rail in listOf(content.catalogSeriesRail, content.catalogFavoritesRail)) {
            rail.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> tryRestoreHomeFocus() }
            rail.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) { view.post { tryRestoreHomeFocus() } }
                override fun onChildViewDetachedFromWindow(view: View) {}
            })
        }
        content.catalogMovieRail.layoutManager?.onRestoreInstanceState(movieRailState)
        content.catalogSeriesRail.layoutManager?.onRestoreInstanceState(seriesRailState)
        content.catalogSeriesPopularRail.layoutManager?.onRestoreInstanceState(seriesPopularRailState)
        content.catalogFavoritesRail.layoutManager?.onRestoreInstanceState(favoritesRailState)
    }

    /** Routes a verified row the way Home does, after re-checking the registry and the evidence TTL. */
    private fun openVerified(row: VerifiedCatalogue.Row, target: String) {
        if (demoLaunchInProgress || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val fresh = runCatching { row.source in readHomeSources() }.getOrDefault(false) &&
            row.item in sectionCoordinator.freshness(row.source, listOf(row.item), listOf(row.item)).items
        if (!fresh) { renderSection(); return }
        captureSectionState()
        sectionStates.getValue(activeSection).focusTarget = target
        demoLaunchInProgress = true
        when {
            row.source.provider == HomeProvider.ARCHIVE -> {
                val identifier = row.item.identity.legacyArchiveAlias
                    ?.let { com.beswatch.app.data.catalog.ContentId.fromLegacyArchiveAlias(it) }?.archiveIdentifier
                if (identifier == null) { demoLaunchInProgress = false; renderSection(); return }
                startActivity(com.beswatch.app.ui.archive.ArchiveDetailsActivity.intent(this, identifier))
            }
            row.item.playbackUrl != null -> {
                val playerIntent = ArchivePlayerActivity.sourceStreamIntent(this, row.source, row.item)
                if (playerIntent != null) startActivity(playerIntent) else { demoLaunchInProgress = false; renderSection() }
            }
            row.source.provider == HomeProvider.TILVIDS -> {
                val ref = com.beswatch.app.data.catalog.SourceResumeRef.forItem(row.source, row.item)
                if (ref != null) startActivity(ArchivePlayerActivity.sourceResumeIntent(this, ref, row.item.title))
                else { demoLaunchInProgress = false; renderSection() }
            }
            else -> { demoLaunchInProgress = false; renderSection() }
        }
    }

    private fun refreshHomeFavorites() {
        favoritesRequest?.cancel()
        val current = ++favoritesGeneration
        content.catalogFavoritesRetry.visibility = View.GONE
        if (favoritesItems.isEmpty()) content.catalogFavoritesEmpty.visibility = View.GONE
        favoritesRequest = lifecycleScope.launch {
            try {
                val rows = loadHomeLibraryRows()
                val items = LibraryList.entries(rows).take(10)
                if (current != favoritesGeneration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                favoritesPosters = LibraryList.posters(rows)
                if (content.catalogFavoritesRail.hasFocus()) { captureSectionState(); homeFocusPending = true }
                if (items != favoritesItems || content.catalogFavoritesRail.adapter == null) {
                    favoritesItems = items
                    content.catalogFavoritesRail.adapter = ArchiveMyListAdapter(items, lifecycleScope, { loadHomeFavoriteThumbnail(it) }, { item ->
                        if (!homeFocusPending && activeSection == CatalogSection.HOME) sectionStates.getValue(CatalogSection.HOME).focusTarget = FAVORITES_FOCUS + item.identifier
                    }, horizontal = true, homePoster = HomePosterCard(if (resources.configuration.screenHeightDp < 600) 64 else 72)) { item ->
                        if (!demoLaunchInProgress && activeSection == CatalogSection.HOME && item in favoritesItems) {
                            captureSectionState()
                            sectionStates.getValue(CatalogSection.HOME).focusTarget = FAVORITES_FOCUS + item.identifier
                            demoLaunchInProgress = true
                            openLibraryItem(item.identifier)
                        }
                    }
                    content.catalogFavoritesRail.layoutManager?.onRestoreInstanceState(favoritesRailState)
                }
                content.catalogFavoritesRail.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
                content.catalogFavoritesEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
                updateContinueImages()
                tryRestoreHomeFocus()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (current == favoritesGeneration) {
                    content.catalogFavoritesEmpty.visibility = View.GONE
                    content.catalogFavoritesRetry.visibility = View.VISIBLE
                }
            }
        }
    }

    /** Home preview and both full-list surfaces use exactly this merge and ordering. */
    private suspend fun loadHomeLibraryRows(): List<com.beswatch.app.data.library.LibraryListRow> {
        // Archive failures must surface as Retry; TMDb reads are additive and fail soft.
        val archive = loadHomeFavorites()
        val movies = if (tmdbHomeEnabled) {
            runCatching { loadHomeTmdbFavorites() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val series = if (tmdbHomeEnabled) {
            runCatching { loadHomeTmdbSeriesFavorites() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return LibraryList.merge(archive, movies, series)
    }

    private suspend fun loadHomeFavoriteThumbnail(identifier: String): Bitmap? {
        favoritesPosters[identifier]?.let { url ->
            thumbnailLoader.loadUrl(url, sameOriginOnly = true)?.let { return it }
        }
        return loadContinueThumbnail(identifier)
    }

    private fun openLibraryItem(identifier: String) {
        val movieId = TmdbLibraryStore.movieId(identifier)
        val seriesId = TmdbLibraryKey.seriesId(identifier)
        when {
            movieId != null -> startActivity(TmdbMovieDetailsActivity.intent(this, movieId))
            seriesId != null -> startActivity(TmdbSeriesDetailsActivity.intent(this, seriesId))
            else -> startActivity(ArchiveDetailsActivity.intent(this, identifier))
        }
    }

    private fun tryRestoreHomeFocus() {
        if (!homeFocusPending || activeSection != CatalogSection.HOME || binding.root.isInTouchMode ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val target = sectionStates.getValue(CatalogSection.HOME).focusTarget
        if (target.startsWith(SERIES_FOCUS)) {
            if (focusHomeDefault()) homeFocusPending = false
            return
        }
        if (target == FEATURE_FOCUS) {
            if (focusHomeDefault()) homeFocusPending = false
            return
        }
        if (target.startsWith("real:")) { sourceShelves.requestFocus(target); homeFocusPending = false; return }
        val (rail, prefix, ids) = when {
            target.startsWith(POPULAR_FOCUS) -> Triple(
                content.catalogPopularRail,
                POPULAR_FOCUS,
                if (tmdbHomeEnabled) popularItems.map { it.id.toString() } else emptyList()
            )
            target.startsWith(MOVIE_FOCUS) -> Triple(
                content.catalogMovieRail,
                MOVIE_FOCUS,
                if (tmdbHomeEnabled) trendingItems.map { it.id.toString() }
                else sectionCatalogue.freshRows().take(12).map { it.token }
            )
            target.startsWith(SERIES_POPULAR_FOCUS) -> Triple(
                content.catalogSeriesPopularRail,
                SERIES_POPULAR_FOCUS,
                seriesPopularItems.map { it.id.toString() },
            )
            target.startsWith(SERIES_FOCUS) -> Triple(content.catalogSeriesRail, SERIES_FOCUS, sectionRows.map { it.token })
            target.startsWith(FAVORITES_FOCUS) -> Triple(content.catalogFavoritesRail, FAVORITES_FOCUS, favoritesItems.map { it.identifier })
            else -> return
        }
        val index = ids.indexOf(target.removePrefix(prefix))
        if (index < 0) {
            if (target.startsWith(FAVORITES_FOCUS) && favoritesRequest?.isActive == true) return
            if (content.catalogFavoritesAll.requestFocus()) homeFocusPending = false
            return
        }
        val manager = rail.layoutManager as LinearLayoutManager
        val card = manager.findViewByPosition(index)
        if (card != null && card.isLaidOut && !card.isLayoutRequested) {
            if (card.requestFocus()) homeFocusPending = false
        } else {
            manager.scrollToPositionWithOffset(index, 0)
            rail.requestLayout()
        }
    }

    private fun hideContinue(identifier: String) {
        if (pendingHide != null || continueLaunchInProgress || activeSection != CatalogSection.HOME) return
        hideIdentifier = identifier
        hideIndex = continueItems.indexOfFirst { it.identifier == identifier }.coerceAtLeast(0)
        val item = continueItems.firstOrNull { it.identifier == identifier }
        val source = item?.source
        pendingHide = when {
            item?.tmdbMovieId != null -> lifecycleScope.async {
                tmdbLibraryStore.clearMovieProgress(requireNotNull(item.tmdbMovieId))
            }
            item?.tmdbSeriesId != null && item.seasonNumber != null && item.episodeNumber != null ->
                lifecycleScope.async {
                    tmdbLibraryStore.saveEpisodeProgress(
                        item.tmdbSeriesId,
                        item.seasonNumber,
                        item.episodeNumber,
                        0,
                        item.title,
                        item.posterUrl,
                    )
                }
            source != null -> sourceProgressStore.hide(source.ref)
            else -> hideContinueItem(identifier)
        }
        (content.catalogContinueRail.adapter as? ArchiveContinueAdapter)?.setBusy(true)
        refreshContinueItems()
    }

    private fun formatPosition(positionMs: Long): String {
        val total = (positionMs / 1000).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, seconds)
        else "%d:%02d".format(Locale.ROOT, minutes, seconds)
    }

    private fun showContinueItems(items: List<ContinueCard>) {
        if (content.catalogContinueRail.hasFocus() && !continueFocusPending) {
            captureSectionState()
            continueFocusPending = true
        }
        if (continueItems != items || content.catalogContinueRail.adapter == null) {
            continueItems = items
            content.catalogContinueRail.adapter = ArchiveContinueAdapter(items, lifecycleScope, { loadContinueThumbnail(it) }, { item ->
                if (activeSection == CatalogSection.HOME && !continueFocusPending && item in continueItems) {
                    sectionStates.getValue(CatalogSection.HOME).focusTarget = CONTINUE_FOCUS + item.identifier
                }
            }, { hideContinue(it.identifier) }, { item ->
                if (!continueFocusPending) sectionStates.getValue(CatalogSection.HOME).focusTarget = CONTINUE_FOCUS + item.identifier + ":remove"
            }, fractionOf = { entry -> entry.source?.fraction ?: archiveProgressStore.fractionOf(entry.identifier) }) { item ->
                if (activeSection == CatalogSection.HOME && pendingHide == null && !continueLaunchInProgress && item in continueItems) {
                    captureSectionState()
                    sectionStates.getValue(CatalogSection.HOME).focusTarget = CONTINUE_FOCUS + item.identifier
                    continueLaunchInProgress = true
                    when {
                        item.tmdbMovieId != null -> startActivity(
                            TmdbMovieDetailsActivity.intent(this, item.tmdbMovieId),
                        )
                        item.tmdbSeriesId != null -> startActivity(
                            com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity.intent(
                                this,
                                item.tmdbSeriesId,
                            )
                                .putExtra(
                                    com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity.EXTRA_TARGET_SEASON,
                                    item.seasonNumber,
                                )
                                .putExtra(
                                    com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity.EXTRA_TARGET_EPISODE,
                                    item.episodeNumber,
                                )
                                .putExtra(
                                    com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity.EXTRA_TARGET_POSITION,
                                    item.verifiedPositionMs,
                                ),
                        )
                        else -> {
                            val ref = item.source?.ref
                            startActivity(
                                if (ref != null) ArchivePlayerActivity.sourceResumeIntent(this, ref, item.title)
                                else ArchivePlayerActivity.intent(this, item.identifier),
                            )
                        }
                    }
                }
            }
        }
        content.catalogContinueSection.visibility = if (activeSection == CatalogSection.HOME && items.isNotEmpty()) View.VISIBLE else View.GONE
        // Fractions change while the player is open; rebind so the bars are current on return.
        content.catalogContinueRail.adapter?.notifyDataSetChanged()
        updateContinueImages()
        if (activeSection == CatalogSection.HOME) restoreContinueFocus()
    }

    private fun updateContinueImages() {
        (content.catalogContinueRail.adapter as? ArchiveContinueAdapter)?.setImagesEnabled(
            continueImagesActive && activeSection == CatalogSection.HOME && continueItems.isNotEmpty())
        (content.catalogFavoritesRail.adapter as? ArchiveMyListAdapter)?.setImagesEnabled(
            continueImagesActive && activeSection == CatalogSection.HOME && favoritesItems.isNotEmpty())
        if (tmdbHomeEnabled) {
            (content.catalogPopularRail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(
                continueImagesActive && activeSection == CatalogSection.HOME && popularItems.isNotEmpty())
            (content.catalogMovieRail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(
                continueImagesActive && activeSection == CatalogSection.HOME && trendingItems.isNotEmpty())
            (content.catalogSeriesPopularRail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(
                continueImagesActive && activeSection == CatalogSection.HOME && seriesPopularItems.isNotEmpty())
        }
    }

    private fun restoreContinueFocus() {
        if (!continueFocusPending && !content.catalogContinueRail.hasFocus()) return
        val state = sectionStates.getValue(CatalogSection.HOME)
        val target = state.focusTarget
        if (target == SOURCE_FOCUS) { tryRestoreContinueFocus(); return }
        if (!target.startsWith(CONTINUE_FOCUS) || content.catalogContinueRail.isInTouchMode) return
        val index = continueItems.indexOfFirst { it.identifier == target.removePrefix(CONTINUE_FOCUS).removeSuffix(":remove") }
        if (index < 0) {
            // The initial load may still be pending after recreation.
            if (content.catalogContinueRail.adapter == null) return
            continueFocusPending = false
            state.focusTarget = SOURCE_FOCUS
            content.catalogArchive.requestFocus()
            return
        }
        val current = continueGeneration
        content.catalogContinueRail.doOnNextLayout {
            if (current == continueGeneration && activeSection == CatalogSection.HOME &&
                state.focusTarget == target && continueFocusPending) {
                tryRestoreContinueFocus()
            }
        }
        continueLayout.scrollToPositionWithOffset(index, 0)
        content.catalogContinueRail.requestLayout()
    }

    private fun tryRestoreContinueFocus() {
        if (!continueFocusPending || activeSection != CatalogSection.HOME || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !content.catalogContinueRail.isAttachedToWindow || content.catalogContinueRail.isInTouchMode) return
        val target = sectionStates.getValue(CatalogSection.HOME).focusTarget
        if (target == SOURCE_FOCUS) {
            if (content.catalogArchive.requestFocus()) continueFocusPending = false
            return
        }
        val index = continueItems.indexOfFirst { CONTINUE_FOCUS + it.identifier == target.removeSuffix(":remove") }
        val card = continueLayout.findViewByPosition(index) ?: return
        if (!card.isLaidOut || card.isLayoutRequested) return
        val action = if (target.endsWith(":remove")) card.findViewById<View>(R.id.continueRemove) else card
        if (action.requestFocus()) continueFocusPending = false
    }

    override fun onUserInteraction() {
        pendingDiscoverSelection = false
        continueFocusPending = false
        homeFocusPending = false
        focusEpoch++
        sourceShelves.userInteraction()
        super.onUserInteraction()
    }

    /** Focuses a rail's first card even when the rail is scrolled away from it. */
    private fun focusFirstCard(rail: androidx.recyclerview.widget.RecyclerView): Boolean {
        val touch = binding.root.isInTouchMode
        fun focus(view: View?): Boolean = when {
            view == null -> false
            touch -> view.requestFocusFromTouch()
            else -> view.requestFocus()
        }
        if (focus(rail.findViewHolderForAdapterPosition(0)?.itemView)) return true
        rail.scrollToPosition(0)
        rail.post { focus(rail.findViewHolderForAdapterPosition(0)?.itemView) }
        return true
    }
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) pendingDiscoverSelection = false
        if (event.action == KeyEvent.ACTION_DOWN && activeSection == CatalogSection.DISCOVER && handleDiscoverDpad(event.keyCode)) return true
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_UP &&
            activeSection != CatalogSection.HOME && content.catalogGrid.hasFocus()) {
            val focused = content.catalogGrid.findFocus()?.let { content.catalogGrid.findContainingItemView(it) }
            val position = focused?.let { content.catalogGrid.getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
            if (position in 0 until grid.spanCount) {
                val key = CatalogGenreControls.PREFIX + (genreFilterId?.toString() ?: "all")
                if (genreControls.focus(key)) return true
            }
        }
        // Inside "Ä°zlemeye devam et", Left moves card-to-card: landing on the remove X first feels wrong.
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT &&
            activeSection == CatalogSection.HOME
        ) {
            val rail = content.catalogContinueRail
            val focused = binding.root.findFocus()
            val adapter = rail.adapter
            if (focused != null && adapter != null) {
                val position = (0 until adapter.itemCount).firstOrNull { index ->
                    rail.findViewHolderForAdapterPosition(index)?.itemView?.let { card ->
                        card === focused || card.hasFocus()
                    } == true
                }
                if (position != null) {
                    // Inside a card the X is its own focus stop; Left returns to the card root first.
                    val target = if (position > 0) position - 1 else position
                    val view = rail.findViewHolderForAdapterPosition(target)?.itemView
                    if (view != null && view !== focused) { view.requestFocus(); return true }
                }
            }
        }
        // The "show all" buttons sit at the end of their row: Right from the last card reaches them,
        // Left returns to the last card.
        if (event.action == KeyEvent.ACTION_DOWN && activeSection == CatalogSection.HOME) {
            val focused = binding.root.findFocus()
            fun lastCard(rail: androidx.recyclerview.widget.RecyclerView): View? {
                val count = rail.adapter?.itemCount ?: 0
                if (count == 0) return null
                return rail.findViewHolderForAdapterPosition(count - 1)?.itemView
            }
            fun isFocused(view: View?) = view != null && (view === focused || view.hasFocus())
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (isFocused(lastCard(content.catalogMovieRail)) || (focused != null && !content.catalogMovieRail.canScrollHorizontally(1) && content.catalogMovieRail.hasFocus())) { if (content.catalogDiscoverAll.requestFocus()) return true }
                if (isFocused(lastCard(content.catalogSeriesPopularRail)) && content.catalogSeriesPopularAll.requestFocus()) return true
                if (isFocused(lastCard(content.catalogFavoritesRail)) && content.catalogFavoritesAll.requestFocus()) return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (focused === content.catalogDiscoverAll && lastCard(content.catalogMovieRail)?.requestFocus() == true) return true
                if (focused === content.catalogSeriesPopularAll && lastCard(content.catalogSeriesPopularRail)?.requestFocus() == true) return true
                if (focused === content.catalogFavoritesAll && lastCard(content.catalogFavoritesRail)?.requestFocus() == true) return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (focused === content.catalogSeriesPopularAll) { focusFirstCard(content.catalogSeriesPopularRail); return true }
                if (focused === content.catalogDiscoverAll) { focusFirstCard(content.catalogMovieRail); return true }
                if (focused === content.catalogFavoritesAll) { focusFirstCard(content.catalogFavoritesRail); return true }
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (focused === content.catalogSeriesPopularAll) { focusFirstCard(content.catalogPopularRail); return true }
                if (focused === content.catalogDiscoverAll) { focusFirstCard(content.catalogSeriesPopularRail); return true }
                if (focused === content.catalogFavoritesAll) { focusFirstCard(content.catalogMovieRail); return true }
            }
        }

        // Up mirrors Down: leave the "show all" buttons out of the vertical path between rows.
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_UP &&
            activeSection == CatalogSection.HOME
        ) {
            val focused = binding.root.findFocus()
            val rails = listOf(content.catalogContinueRail, content.catalogPopularRail, content.catalogSeriesPopularRail, content.catalogMovieRail, content.catalogFavoritesRail)
                .filter { it.visibility == View.VISIBLE && (it.adapter?.itemCount ?: 0) > 0 }
            val current = rails.indexOfFirst { rail ->
                (0 until (rail.adapter?.itemCount ?: 0)).any { index ->
                    rail.findViewHolderForAdapterPosition(index)?.itemView?.let { card ->
                        card === focused || card.hasFocus()
                    } == true
                }
            }
            if (current > 0) {
                focusFirstCard(rails[current - 1])
                return true
            }
        }
        // Going down enters the next rail at its first card, not at whichever card happens to sit below.
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
            activeSection == CatalogSection.HOME
        ) {
            val focused = binding.root.findFocus()
            val rails = listOf(content.catalogContinueRail, content.catalogPopularRail, content.catalogSeriesPopularRail, content.catalogMovieRail, content.catalogFavoritesRail)
                .filter { it.visibility == View.VISIBLE && (it.adapter?.itemCount ?: 0) > 0 }
            val current = rails.indexOfFirst { rail ->
                (0 until (rail.adapter?.itemCount ?: 0)).any { index ->
                    rail.findViewHolderForAdapterPosition(index)?.itemView?.let { card ->
                        card === focused || card.hasFocus()
                    } == true
                }
            }
            if (current in 0 until rails.lastIndex) {
                val next = rails[current + 1]
                focusFirstCard(next)
                return true
            }
        }
        val rail = binding.catalogRail
        // Down from a genre chip always enters the grid, on every section that shows the genre row.
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
            activeSection != CatalogSection.HOME && genreControls.focusKey() != null
        ) {
            if (focusVisibleGridCard()) return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && rail != null) {
            val direction = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
                KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
                else -> null
            }
            if (direction != null) {
                val focused = binding.root.findFocus()
                if (focused == null) { focusHomeDefault(); return true }
                if (!isInsideRail(rail, focused)) {
                    val next = focused.focusSearch(direction)
                    if (direction == View.FOCUS_LEFT && (next == null || isInsideRail(rail, next))) {
                        navigation.getValue(activeSection).requestFocus()
                        return true
                    }
                    if (next != null && isInsideRail(rail, next)) return true
                }
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN && activeSection == CatalogSection.HOME &&
            (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)) {
            // Consumed keys do not reach Activity.onUserInteraction through super.dispatchKeyEvent.
            if (event.repeatCount == 0 && sourceShelves.focusedRail() != null) sourceShelves.userInteraction()
            // Repeats follow the same ownership rules; otherwise a held direction falls through to focus search.
            if (handleHomeDpad(event.keyCode)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleDiscoverDpad(code: Int): Boolean {
        val focused = binding.root.findFocus()
        val typeButtons = listOf(content.catalogFilterAll, content.catalogNavMovies, content.catalogNavSeries)
        fun focusGenre(): Boolean = genreControls.focus(CatalogGenreControls.PREFIX + (genreFilterId?.toString() ?: "all")) ||
            genreControls.focus(CatalogGenreControls.MORE)
        if (focused === content.catalogSettings && code == KeyEvent.KEYCODE_DPAD_DOWN) return discoverKindButton().requestFocus()
        if (focused in typeButtons) {
            val index = typeButtons.indexOf(focused)
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                typeButtons.getOrNull(index + 1)?.requestFocus()
                return true
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && index > 0) return typeButtons[index - 1].requestFocus()
            if (code == KeyEvent.KEYCODE_DPAD_UP) return content.catalogSettings.requestFocus()
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) return focusGenre()
        }
        if (genreControls.focusKey() != null && code == KeyEvent.KEYCODE_DPAD_UP) {
            return discoverKindButton().requestFocus()
        }
        val rail = binding.catalogRail
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT && rail != null && focused != null && isInsideRail(rail, focused) && sectionRows.isNotEmpty()) {
            val state = sectionStates.getValue(CatalogSection.DISCOVER)
            val selected = sectionRows.indexOfFirst { it.token == state.selectedId }.coerceAtLeast(0)
            val card = grid.findViewByPosition(selected)
            if (card != null && card.requestFocus()) { state.focusTarget = GRID_FOCUS; return true }
        }
        return false
    }

    /** Owns Home D-pad traversal: each rail moves card to card instead of letting focus search jump between nested lists. */
    private fun handleHomeDpad(keyCode: Int): Boolean {
        val rail = focusedHomeRail()
        if (rail == null) {
            val focused = binding.root.findFocus()
            val navigationRail = binding.catalogRail
            val insideNavigation = focused != null && navigationRail != null && isInsideRail(navigationRail, focused)
            if (insideNavigation) return false
            if (content.catalogFeatureDetails.hasFocus()) {
                return keyCode == KeyEvent.KEYCODE_DPAD_DOWN && claimHomeFocusDown(null)
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && content.catalogMore.hasFocus()) {
                // A touch-focused More arrow has nothing below it in focus-search terms, so the
                // framework would wrap to the navigation rail. Keep the key in the content.
                if (focusFirstCard(content.catalogFavoritesRail)) return true
                return true
            }
            // A cold launch can leave the window without any focused node: claim the key so framework
            // search cannot pick the navigation rail. Focused headers, actions and navigation keep
            // their existing framework traversal.
            return focused == null && focusHomeDefault()
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (rail === content.catalogContinueRail) moveContinueFocus(right = false) else moveRailFocus(rail, right = false)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (rail === content.catalogContinueRail) moveContinueFocus(right = true) else moveRailFocus(rail, right = true)
            KeyEvent.KEYCODE_DPAD_UP -> moveHomeFocusVertically(rail, down = false) || focusHomeDefault()
            KeyEvent.KEYCODE_DPAD_DOWN -> claimHomeFocusDown(rail)
            else -> false
        }
    }

    /** DOWN stays owned even at the last Home row so it cannot wrap to the CTA or drop into navigation. */
    private fun claimHomeFocusDown(rail: RecyclerView?): Boolean {
        moveHomeFocusVertically(rail, down = true)
        return true
    }

    /** Defined Home target so a key this handler owns is never handed back to framework focus search. */
    private fun focusHomeDefault(): Boolean {
        if (activeSection != CatalogSection.HOME) return content.catalogFilterAll.requestFocus()
        for (rail in listOf(content.catalogContinueRail, content.catalogPopularRail, content.catalogSeriesPopularRail, content.catalogMovieRail, content.catalogFavoritesRail)) {
            if (!rail.isShown) continue
            val first = rail.findViewHolderForAdapterPosition(0)?.itemView
            if (first != null && first.requestFocus()) return true
            if ((rail.adapter?.itemCount ?: 0) > 0 && rail.requestFocus()) return true
        }
        // Nothing verified yet: park on a button but keep the pending flag so the rows claim focus later.
        content.catalogFavoritesAll.requestFocus()
        return false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::binding.isInitialized && binding.catalogRail != null && binding.root.findFocus() == null && focusEpoch == 0 &&
            !binding.root.isInTouchMode && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            focusHomeDefault()
        }
    }

    private fun focusedHomeRail(): RecyclerView? {
        if (content.catalogContinueRail.hasFocus()) return content.catalogContinueRail
        for (rail in listOf(content.catalogFavoritesRail, content.catalogSeriesPopularRail, content.catalogPopularRail, content.catalogMovieRail, content.catalogSeriesRail)) {
            if (rail.hasFocus()) return rail
        }
        return if (::sourceShelves.isInitialized) sourceShelves.focusedRail() else null
    }

    /** Continue cards own an extra Remove action; keep its two-stop card/action walk and stop at the last action. */
    private fun moveContinueFocus(right: Boolean): Boolean {
        val tag = content.catalogContinueRail.findFocus()?.tag as? String ?: return false
        val index = continueItems.indexOfFirst { it.identifier == tag.removeSuffix(":remove") }
        if (index < 0) return false
        val remove = tag.endsWith(":remove")
        val nextIndex = index + if (right && remove) 1 else if (!right && !remove) -1 else 0
        if (nextIndex !in continueItems.indices) return right
        sectionStates.getValue(CatalogSection.HOME).focusTarget = CONTINUE_FOCUS + continueItems[nextIndex].identifier + if (right) {
            if (remove) "" else ":remove"
        } else { if (remove) "" else ":remove" }
        continueFocusPending = true
        tryRestoreContinueFocus()
        if (continueFocusPending) restoreContinueFocus()
        return true
    }

    private fun moveRailFocus(rail: RecyclerView, right: Boolean): Boolean {
        val focused = rail.findFocus() ?: return false
        val card = rail.findContainingItemView(focused) ?: return false
        val index = rail.getChildAdapterPosition(card)
        val count = rail.adapter?.itemCount ?: 0
        if (index == RecyclerView.NO_POSITION) return false
        val target = index + if (right) 1 else -1
        // At the end stay put; at the first card let the framework move back out to navigation.
        if (target !in 0 until count) return right
        val holder = rail.findViewHolderForAdapterPosition(target)
        if (holder != null && holder.itemView.isLaidOut && holder.itemView.requestFocus()) return true
        (rail.layoutManager as? LinearLayoutManager)?.scrollToPosition(target)
        rail.doOnNextLayout { rail.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() }
        rail.requestLayout()
        return true
    }

    /** Moves to the closest focusable row above/below the focused rail (or the feature CTA), revealing clipped rows. */
    private fun moveHomeFocusVertically(rail: RecyclerView?, down: Boolean): Boolean {
        val contentRoot = content.catalogHomeScroll.getChildAt(0) as? ViewGroup ?: return false
        val focused = rail?.findFocus() ?: contentRoot.findFocus() ?: return false
        val origin = Rect()
        if (!focused.getGlobalVisibleRect(origin)) return false
        val viewport = Rect()
        if (!contentRoot.getGlobalVisibleRect(viewport)) return false
        var best: View? = null
        var bestVertical = Int.MAX_VALUE
        var bestHorizontal = Int.MAX_VALUE
        fun consider(view: View) {
            if (view === focused || !view.isFocusable || !view.isShown || view.visibility != View.VISIBLE) return
            if (rail != null && (view === rail || insideRail(rail, view))) return
            if (view is RecyclerView) return
            val visible = Rect()
            if (!view.getGlobalVisibleRect(visible) || !Rect.intersects(visible, viewport)) return
            val vertical = if (down) visible.centerY() - origin.centerY() else origin.centerY() - visible.centerY()
            if (vertical <= 0) return
            val horizontal = abs(visible.centerX() - origin.centerX())
            if (vertical < bestVertical || (vertical == bestVertical && horizontal < bestHorizontal)) {
                best = view; bestVertical = vertical; bestHorizontal = horizontal
            }
        }
        fun visit(view: View) {
            if (view.visibility != View.VISIBLE) return
            if (view is ViewGroup) for (index in 0 until view.childCount) visit(view.getChildAt(index))
            consider(view)
        }
        visit(contentRoot)
        if (best?.requestFocus() == true) return true
        // The next row can be laid out but clipped by the scroll view: reveal it instead of declining.
        val target = nearestHomeRow(contentRoot, focused, rail, down) ?: return false
        val rectangle = Rect(0, 0, target.width, target.height)
        contentRoot.offsetDescendantRectToMyCoords(target, rectangle)
        content.catalogHomeScroll.requestChildRectangleOnScreen(contentRoot, rectangle, true)
        return target.requestFocus()
    }

    /** Nearest laid-out Home target in [down] direction, including rows the scroll view currently clips. */
    private fun nearestHomeRow(contentRoot: ViewGroup, focused: View, rail: RecyclerView?, down: Boolean): View? {
        val origin = Rect(0, 0, focused.width, focused.height)
        contentRoot.offsetDescendantRectToMyCoords(focused, origin)
        var best: View? = null
        var bestDistance = Int.MAX_VALUE
        fun consider(view: View) {
            if (view === focused || !view.isFocusable || !view.isShown || view.visibility != View.VISIBLE) return
            if (rail != null && (view === rail || insideRail(rail, view))) return
            if (view is RecyclerView || view.width == 0 || view.height == 0) return
            val rect = Rect(0, 0, view.width, view.height)
            contentRoot.offsetDescendantRectToMyCoords(view, rect)
            val distance = if (down) rect.top - origin.bottom else origin.top - rect.bottom
            if (distance < 0) return
            if (distance < bestDistance) {
                best = view; bestDistance = distance
            }
        }
        fun visit(view: View) {
            if (view.visibility != View.VISIBLE) return
            if (view is ViewGroup) for (index in 0 until view.childCount) visit(view.getChildAt(index))
            consider(view)
        }
        visit(contentRoot)
        return best
    }

    private fun insideRail(rail: RecyclerView, view: View): Boolean {
        var parent = view.parent
        while (parent != null) {
            if (parent === rail) return true
            parent = (parent as? View)?.parent
        }
        return false
    }

    private fun refreshArchiveAction() {
        val saved = runCatching { sourceRegistry.read().any { it.source.provider == HomeProvider.ARCHIVE } }.getOrDefault(false)
        val label = getString(if (saved) R.string.catalog_archive_open else R.string.catalog_archive_add)
        val description = getString(if (saved) R.string.catalog_archive_open_description else R.string.catalog_archive_add_description)
        if (content.catalogArchive.text.toString() != label) content.catalogArchive.text = label
        if (content.catalogArchive.contentDescription?.toString() != description) content.catalogArchive.contentDescription = description
    }

    private fun showSourceManagement(target: String = SOURCES_NAV_FOCUS) {
        if (sourcesLaunchInProgress) return
        captureSectionState()
        sectionStates.getValue(activeSection).focusTarget = target
        sourcesLaunchInProgress = true
        startActivity(UnifiedSourcesActivity.intent(this))
    }
    private fun navigateTo(section: CatalogSection, keepNavigationFocus: Boolean = false) {
        val closingMyList = myListOpen
        if (myListOpen) {
            myListOpen = false
            content.catalogMyList.visibility = View.GONE
        }
        pendingDiscoverSelection = false
        if (section != activeSection) { genreJob?.cancel(); genreControls.dismiss(restoreFocus = false) }
        // Focusing navigation, or activating the current destination, must not reset its grid.
        if (section == activeSection) {
            if (closingMyList) renderSection()
            return
        }
        captureSectionState()
        activeSection = section
        if (section != CatalogSection.HOME) discoverSection = section
        if (keepNavigationFocus) sectionStates.getValue(section).focusTarget = NAV_FOCUS + section.key
        renderSection()
        if (keepNavigationFocus || (section == CatalogSection.SERIES && sectionRows.isEmpty())) {
            setRailExpanded(true)
            navButton(section)?.requestFocus()
        }
    }

    private fun openSettings() {
        if (!settingsLaunchInProgress) {
            settingsLaunchInProgress = true
            startActivity(Intent(this, com.beswatch.app.ui.SettingsActivity::class.java))
        }
    }

    private fun openTmdbList(mode: String) {
        if (!tmdbHomeEnabled) return
        startActivity(TmdbListActivity.intent(this, mode))
    }

    private fun navButton(section: CatalogSection): View? =
        navigation[section] ?: if (section == CatalogSection.SERIES) navigation[CatalogSection.TMDB_SERIES] else null

    private fun openSearch(target: String) {
        if (searchLaunchInProgress) return
        pendingDiscoverSelection = false
        captureSectionState()
        sectionStates.getValue(activeSection).focusTarget = target
        searchLaunchInProgress = true
        // Product search is TMDb-first. Source search remains available from the Sources screen.
        startActivity(TmdbSearchActivity.intent(this))
    }

    private fun selectKind(section: CatalogSection) {
        if (activeSection == CatalogSection.DISCOVER) {
            applyDiscoverFilters(section.kind, genreFilterId, DISCOVER_KIND_FOCUS + section.key)
        } else navigateTo(section, true)
    }

    private fun applyDiscoverFilters(kind: ContentKind?, genre: Int?, focus: String) {
        pendingDiscoverSelection = false
        captureSectionState()
        sectionStates.getValue(CatalogSection.DISCOVER).apply {
            this.kind = kind
            genreId = genre
            selectedId = null
            layoutState = null
            focusTarget = focus
        }
        content.catalogGrid.scrollToPosition(0)
        renderSection()
    }

    private fun discoverKindButton(): View = when (sectionStates.getValue(CatalogSection.DISCOVER).kind) {
        ContentKind.MOVIE -> content.catalogNavMovies
        ContentKind.SERIES -> content.catalogNavSeries
        else -> content.catalogFilterAll
    }

    /** Honest empty copy per section: no sources, no verified rows yet, or genuinely no classified series. */
    private fun sectionEmptyText(section: CatalogSection, rows: List<VerifiedCatalogue.Row>): String = when {
        rows.isNotEmpty() -> ""
        runCatching { readHomeSources() }.getOrDefault(emptyList()).isEmpty() -> getString(R.string.home_sources_empty)
        section == CatalogSection.SERIES || section == CatalogSection.DISCOVER && sectionStates.getValue(section).kind == ContentKind.SERIES -> getString(R.string.catalog_no_series)
        genreFilterId != null -> getString(R.string.catalog_genre_empty)
        else -> getString(R.string.catalog_no_verified)
    }
    /** Re-renders when the nearest verified row expires, so an expired card never stays clickable. */
    private fun scheduleSectionExpiry() {
        sectionExpiry.removeCallbacksAndMessages(null)
        val remaining = sectionCatalogue.expiresInMillis() ?: return
        sectionExpiry.postDelayed({
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                captureSectionState()
                renderSection(preserveGridPosition = true)
            }
        }, remaining + 250)
    }
    /** TMDB genres of the loaded rows become chips above the grid; unknown rows stay in "TÃ¼mÃ¼". */
    /** Fills in genres for the rows the first TMDB batch did not cover, then refreshes the chips. */
    private fun resolveRemainingGenres(allRows: List<VerifiedCatalogue.Row>, home: Boolean) {
        genreJob?.cancel()
        if (home || allRows.isEmpty()) return
        genreJob = lifecycleScope.launch {
            // Complete the current render before a synchronous cache hit can update its controls.
            kotlinx.coroutines.yield()
            var resolved = 0
            for (row in allRows) {
                if (posterEnricher.cachedIds(row.item.title, row.item.date) != null) continue
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                posterEnricher.lookup(row.item.title, row.item.date)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                resolved++
                if (resolved % 6 == 0) renderGenreChips(allRows, false)
            }
            if (resolved > 0) {
                renderGenreChips(allRows, false)
                if (genreFilterId != null) {
                    captureSectionState()
                    renderSection(preserveGridPosition = true, resolveGenres = false)
                }
            }
        }
    }

    private fun renderGenreChips(allRows: List<VerifiedCatalogue.Row>, home: Boolean) {
        val counts = LinkedHashMap<Int, Int>()
        for (row in allRows) {
            posterEnricher.cachedIds(row.item.title, row.item.date)?.distinct()?.forEach { id ->
                if (TmdbGenres.label(id) != null) counts[id] = (counts[id] ?: 0) + 1
            }
        }
        val choices = mutableListOf(CatalogGenreControls.Choice(null, getString(R.string.catalog_genre_all)))
        counts.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .forEach { (id, _) -> choices += CatalogGenreControls.Choice(id, TmdbGenres.label(id)!!) }
        if (allRows.any { posterEnricher.cachedIds(it.item.title, it.item.date).isNullOrEmpty() }) {
            choices += CatalogGenreControls.Choice(OTHER_GENRE, getString(R.string.catalog_genre_other))
        }
        // A restored or now-empty filter remains a visible user choice, without adding catalogue rows.
        genreFilterId?.takeIf { selected -> choices.none { it.id == selected } }?.let { selected ->
            val label = if (selected == OTHER_GENRE) getString(R.string.catalog_genre_other) else TmdbGenres.label(selected)
            if (label != null) choices += CatalogGenreControls.Choice(selected, label)
        }
        genreControls.render(choices, genreFilterId, !home, compact = posterSection,
            pinned = activeSection == CatalogSection.DISCOVER ||
                (television && !home && resources.configuration.screenHeightDp <= 600))
    }

    private fun applyGenre(id: Int?) {
        pendingDiscoverSelection = false
        captureSectionState()
        val state = sectionStates.getValue(activeSection)
        state.focusTarget = if (genreControls.isOpen) CatalogGenreControls.MORE
            else genreControls.focusKey() ?: CatalogGenreControls.PREFIX + (id?.toString() ?: "all")
        genreFilterId = id
        state.selectedId = null
        state.layoutState = null
        content.catalogGrid.scrollToPosition(0)
        renderSection(preserveGridPosition = false)
    }

    /** Moves focus into the grid; false lets a chip Down fall through to the normal focus search. */
    private fun focusVisibleGridCard(): Boolean {
        if (sectionRows.isEmpty()) return false
        val position = grid.findFirstCompletelyVisibleItemPosition().takeIf { it >= 0 }
            ?: grid.findFirstVisibleItemPosition().coerceAtLeast(0)
        if (grid.findViewByPosition(position)?.requestFocus() == true) return true
        // Right after a filter change the card may not be laid out yet; the list itself is a safe stop.
        return content.catalogGrid.requestFocus()
    }
    private fun renderSection(preserveGridPosition: Boolean = false, resolveGenres: Boolean = true) {
        val first = if (preserveGridPosition) grid.findFirstVisibleItemPosition() else RecyclerView.NO_POSITION
        val top = grid.findViewByPosition(first)?.top
        val section = activeSection
        val generation = ++renderGeneration
        val epoch = focusEpoch
        layoutReady = false
        val state = sectionStates.getValue(section)
        val home = section == CatalogSection.HOME
        content.catalogSeriesShortcut.isVisible = tmdbHomeEnabled && binding.catalogRailSeries == null && home
        if (section == CatalogSection.TMDB_SERIES) {
            renderTmdbSeriesSection(state, preserveGridPosition)
            return
        }
        if (tmdbHomeEnabled && isTmdbSection(section)) {
            renderTmdbSection(section, state, preserveGridPosition)
            return
        }
        grid.spanCount = if (television && posterSection) 6 else resources.getInteger(R.integer.catalog_columns)
        val discover = section == CatalogSection.DISCOVER
        val tvPosters = television && posterSection && !discover
        content.catalogBrand.visibility = View.VISIBLE
        content.catalogNotice.visibility = if (tvPosters) View.GONE else View.VISIBLE
        content.catalogSectionFilters.visibility = if (tvPosters) View.GONE else View.VISIBLE
        content.catalogHeading.textSize = if (compactDiscover) 18f else if (tvPosters) 32f else if (discover && television) 28f else 20f
        content.catalogHeading.layoutParams = (content.catalogHeading.layoutParams as LinearLayout.LayoutParams).apply {
            topMargin = ((if (compactDiscover) 2 else if (tvPosters) 16 else if (discover) 8 else 0) * resources.displayMetrics.density).toInt()
            bottomMargin = ((if (compactDiscover) 4 else if (tvPosters || discover) 12 else 0) * resources.displayMetrics.density).toInt()
        }
        content.catalogGenreScroll.layoutParams = (content.catalogGenreScroll.layoutParams as LinearLayout.LayoutParams).apply {
            bottomMargin = ((if (discover || (television && posterSection && resources.configuration.screenHeightDp <= 600)) 0
                else if (posterSection) 20 else 8) * resources.displayMetrics.density).toInt()
        }
        renderDiscoverChrome(discover)
        // Source-by-source shelves are gone from Home; the KeÅŸfet grid is the single browse surface.
        if (::sourceShelves.isInitialized) sourceShelves.setVisible(false)
        content.catalogSourceShelves.visibility = View.GONE
        renderDiscoverRow()
        content.catalogHomeScroll.visibility = if (home && !myListOpen) View.VISIBLE else View.GONE
        content.catalogDiscover.visibility = if (home || myListOpen) View.GONE else View.VISIBLE
        content.catalogMyList.visibility = if (myListOpen) View.VISIBLE else View.GONE
        continueFocusPending = section == CatalogSection.HOME && state.focusTarget.startsWith(CONTINUE_FOCUS)
        content.catalogContinueSection.visibility = if (section == CatalogSection.HOME && continueItems.isNotEmpty()) View.VISIBLE else View.GONE
        content.catalogContinueRetry.visibility = if (section == CatalogSection.HOME && continueError) View.VISIBLE else View.GONE
        updateContinueImages()
        val allRows = if (home) emptyList() else sectionCatalogue.freshRows()
            .filter { section.accepts(it.item) }
            .filter { !discover || state.kind == null || state.kind == it.item.identity.kind }
        val rows = allRows.filter { row ->
            genreFilterId == null ||
                if (genreFilterId == OTHER_GENRE) posterEnricher.cachedIds(row.item.title, row.item.date).isNullOrEmpty()
                else posterEnricher.cachedIds(row.item.title, row.item.date)?.contains(genreFilterId) == true
        }
        sectionRows = rows
        renderGenreChips(allRows, home)
        if (resolveGenres) resolveRemainingGenres(allRows, home)
        val selectedPosition = rows.indexOfFirst { it.token == state.selectedId }.takeIf { it >= 0 } ?: 0
        if (rows.isNotEmpty()) state.selectedId = rows[selectedPosition].token
        else if (!pendingDiscoverSelection) state.selectedId = null
        navigation.forEach { (destination, button) -> button.isSelected = !myListOpen && destination == section }
        if (section == CatalogSection.SERIES) {
            navigation[CatalogSection.TMDB_SERIES]?.isSelected = !myListOpen
        }
        binding.catalogNavMyList.isSelected = myListOpen
        binding.catalogNavDiscover.isSelected = !myListOpen &&
            (if (binding.catalogRailMovies != null) section == CatalogSection.DISCOVER else !home)
        content.catalogFilterAll.isSelected = discover && state.kind == null
        content.catalogNavMovies.isSelected = section == CatalogSection.MOVIES || discover && state.kind == ContentKind.MOVIE
        content.catalogNavSeries.isSelected = section == CatalogSection.SERIES || discover && state.kind == ContentKind.SERIES
        content.catalogHeading.setText(section.titleResource())
        content.catalogEmpty.setText(sectionEmptyText(section, rows))
        categoryBack.isEnabled = section != CatalogSection.HOME || myListOpen
        content.catalogGrid.adapter = M3uCatalogAdapter(
            rows.map { M3uCatalogItem(it.item.title, it.item.playbackUrl.orEmpty(), it.item.poster) },
            lifecycleScope,
            { url -> loadHomeSourceThumbnail(url, false) },
            { index -> if (activeSection == section && renderGeneration == generation && !pendingDiscoverSelection) state.selectedId = rows.getOrNull(index)?.token },
            { index ->
                if (activeSection == section && renderGeneration == generation) {
                    pendingDiscoverSelection = false
                    rows.getOrNull(index)?.let { row ->
                        state.selectedId = row.token
                        captureSectionState()
                        state.focusTarget = GRID_FOCUS
                        openVerified(row, GRID_FOCUS)
                    }
                }
            },
            itemWidthDp = if (posterSection) null else 132,
            imageHeightDp = if (posterSection) null else 80,
            posterGrid = posterSection,
            compactPosterCaption = discover,
        )
        // Artwork loading is off by default (Home enables it explicitly); enable it for the visible grid.
        (content.catalogGrid.adapter as? M3uCatalogAdapter)?.setImagesEnabled(!home)
        updateCatalogueLoading()
        content.catalogGrid.visibility = if (home || rows.isEmpty()) View.GONE else View.VISIBLE
        scheduleSectionExpiry()
        if (!home && first != RecyclerView.NO_POSITION && top != null) {
            grid.scrollToPositionWithOffset(first, top - content.catalogGrid.paddingTop)
        } else if (!home && state.widthDp == resources.configuration.screenWidthDp && state.columns == grid.spanCount && state.layoutState != null) {
            grid.onRestoreInstanceState(state.layoutState)
        } else if (!home && rows.isNotEmpty()) {
            grid.scrollToPositionWithOffset(selectedPosition, 0)
        }
        val focusTarget = state.focusTarget
        if (home || rows.isEmpty() || focusTarget != GRID_FOCUS) {
            restoreFocus(focusTarget, selectedPosition, rows.isEmpty())
        }
        // Run after child layout and framework hierarchy restoration; obsolete renders cannot steal focus.
        binding.root.doOnNextLayout {
            if (renderGeneration == generation && activeSection == section && epoch == focusEpoch) {
                layoutReady = true
                if (home) content.catalogHomeScroll.scrollTo(0, homeScrollPosition)
                // A header/card activation after scheduling owns the latest logical focus target.
                restoreFocus(state.focusTarget, selectedPosition, rows.isEmpty())
            }
        }
        applyBrandHeaderVisibility()
        binding.root.requestLayout()
    }

    private fun isTmdbSection(section: CatalogSection): Boolean =
        section == CatalogSection.MOVIES || section == CatalogSection.DISCOVER

    private fun renderTmdbSection(section: CatalogSection, state: CatalogSectionState, preserveGridPosition: Boolean) {
        val tmdb = tmdbSectionStates.getOrPut(section) { TmdbGridState() }
        if (!tmdb.attempted && !tmdb.loading) {
            loadTmdbSection(section, 1)
            return
        }
        val first = if (preserveGridPosition) grid.findFirstVisibleItemPosition() else RecyclerView.NO_POSITION
        val top = grid.findViewByPosition(first)?.top
        val epoch = focusEpoch
        val generation = renderGeneration
        grid.spanCount = if (television) 6 else resources.getInteger(R.integer.catalog_columns)
        content.catalogBrand.visibility = View.VISIBLE
        content.catalogNotice.visibility = View.GONE
        content.catalogSectionFilters.visibility = View.GONE
        content.catalogGenreHeader.visibility = View.GONE
        content.catalogGenreScroll.visibility = View.GONE
        content.catalogContentsHeader.visibility = View.GONE
        if (::sourceShelves.isInitialized) sourceShelves.setVisible(false)
        content.catalogSourceShelves.visibility = View.GONE
        content.catalogHomeScroll.visibility = View.GONE
        content.catalogDiscover.visibility = View.VISIBLE
        content.catalogMyList.visibility = View.GONE
        content.catalogHeading.setText(section.titleResource())
        content.catalogHeading.textSize = if (television) 28f else 20f
        categoryBack.isEnabled = true
        navigation.forEach { (destination, button) -> button.isSelected = destination == section }
        binding.catalogNavMyList.isSelected = false
        binding.catalogNavDiscover.isSelected = section == CatalogSection.DISCOVER
        content.catalogNavMovies.isSelected = section == CatalogSection.MOVIES
        content.catalogNavSeries.isSelected = false
        content.catalogFilterAll.isSelected = false

        val visibleItems = tmdb.items
        content.catalogLoading.visibility =
            if (tmdb.loading && visibleItems.isEmpty()) View.VISIBLE else View.GONE
        content.catalogEmpty.visibility =
            if (!tmdb.loading && visibleItems.isEmpty()) View.VISIBLE else View.GONE
        content.catalogEmpty.text = tmdb.error?.let(::tmdbHomeError) ?: getString(R.string.catalog_empty)
        content.catalogSectionRetry.visibility =
            if (tmdb.error != null && !tmdb.loading) View.VISIBLE else View.GONE
        content.catalogMore.visibility =
            if (!tmdb.loading && tmdb.hasMore && visibleItems.isNotEmpty()) View.VISIBLE else View.GONE
        content.catalogMoreLoading.visibility =
            if (tmdb.loading && visibleItems.isNotEmpty()) View.VISIBLE else View.GONE
        content.catalogGrid.visibility = if (visibleItems.isEmpty()) View.GONE else View.VISIBLE

        if (content.catalogGrid.tag != visibleItems) {
            content.catalogGrid.adapter = M3uCatalogAdapter(
                visibleItems.map { M3uCatalogItem(it.title, "", it.posterUrl) },
                lifecycleScope,
                { url -> loadTmdbHomeThumbnail(url) },
                { index ->
                    if (activeSection == section && renderGeneration == generation) {
                        visibleItems.getOrNull(index)?.let { state.selectedId = it.id.toString() }
                    }
                },
                { index ->
                    if (activeSection == section && renderGeneration == generation) {
                        visibleItems.getOrNull(index)?.let { movie ->
                            state.selectedId = movie.id.toString()
                            state.focusTarget = GRID_FOCUS
                            captureSectionState()
                            state.focusTarget = GRID_FOCUS
                            demoLaunchInProgress = true
                            startActivity(TmdbMovieDetailsActivity.intent(this, movie.id))
                        }
                    }
                },
                posterGrid = true,
            )
            content.catalogGrid.tag = visibleItems
        }
        (content.catalogGrid.adapter as? M3uCatalogAdapter)?.setImagesEnabled(true)
        val selectedPosition = visibleItems.indexOfFirst { it.id.toString() == state.selectedId }
            .takeIf { it >= 0 } ?: 0
        if (!tmdb.loading && visibleItems.isNotEmpty()) {
            state.selectedId = visibleItems[selectedPosition].id.toString()
        }
        if (preserveGridPosition && first != RecyclerView.NO_POSITION && top != null) {
            grid.scrollToPositionWithOffset(first, top - content.catalogGrid.paddingTop)
        } else if (state.widthDp == resources.configuration.screenWidthDp &&
            state.columns == grid.spanCount && state.layoutState != null) {
            grid.onRestoreInstanceState(state.layoutState)
        } else {
            grid.scrollToPositionWithOffset(selectedPosition, 0)
        }
        binding.root.doOnNextLayout {
            if (activeSection == section && renderGeneration == generation && focusEpoch == epoch &&
                !tmdb.loading && visibleItems.isNotEmpty()) {
                layoutReady = true
                val card = content.catalogGrid.findViewHolderForAdapterPosition(selectedPosition)?.itemView
                if (card != null) card.requestFocus()
                else content.catalogGrid.requestFocus()
            }
        }
        applyBrandHeaderVisibility()
        binding.root.requestLayout()
    }

    private fun renderTmdbSeriesSection(
        state: CatalogSectionState,
        preserveGridPosition: Boolean,
    ) {
        val section = CatalogSection.TMDB_SERIES
        if (!tmdbSeriesAttempted && !tmdbSeriesLoading) {
            loadTmdbSeriesSection(1)
            return
        }
        val first = if (preserveGridPosition) grid.findFirstVisibleItemPosition() else RecyclerView.NO_POSITION
        val top = grid.findViewByPosition(first)?.top
        val epoch = focusEpoch
        val generation = renderGeneration
        grid.spanCount = if (television) 6 else resources.getInteger(R.integer.catalog_columns)
        content.catalogBrand.visibility = View.VISIBLE
        content.catalogNotice.visibility = View.GONE
        content.catalogSectionFilters.visibility = View.GONE
        content.catalogGenreHeader.visibility = View.GONE
        content.catalogGenreScroll.visibility = View.GONE
        content.catalogContentsHeader.visibility = View.GONE
        content.catalogSeriesShortcut.visibility = View.GONE
        if (::sourceShelves.isInitialized) sourceShelves.setVisible(false)
        content.catalogSourceShelves.visibility = View.GONE
        content.catalogHomeScroll.visibility = View.GONE
        content.catalogDiscover.visibility = View.VISIBLE
        content.catalogMyList.visibility = View.GONE
        content.catalogHeading.setText(R.string.tmdb_series_title)
        content.catalogHeading.textSize = if (television) 28f else 20f
        categoryBack.isEnabled = true
        navigation.forEach { (destination, button) -> button.isSelected = destination == section }
        binding.catalogNavMyList.isSelected = false
        binding.catalogNavDiscover.isSelected = false
        content.catalogNavMovies.isSelected = false
        content.catalogNavSeries.isSelected = false
        content.catalogFilterAll.isSelected = false

        val visibleItems = tmdbSeriesItems
        content.catalogLoading.visibility =
            if (tmdbSeriesLoading && visibleItems.isEmpty()) View.VISIBLE else View.GONE
        content.catalogEmpty.visibility =
            if (!tmdbSeriesLoading && visibleItems.isEmpty()) View.VISIBLE else View.GONE
        content.catalogEmpty.text = tmdbSeriesError?.let(::tmdbSeriesHomeError)
            ?: getString(R.string.tmdb_home_series_empty)
        content.catalogSectionRetry.visibility =
            if (tmdbSeriesError != null && !tmdbSeriesLoading) View.VISIBLE else View.GONE
        content.catalogMore.visibility =
            if (!tmdbSeriesLoading && tmdbSeriesHasMore && visibleItems.isNotEmpty()) View.VISIBLE else View.GONE
        content.catalogMoreLoading.visibility =
            if (tmdbSeriesLoading && visibleItems.isNotEmpty()) View.VISIBLE else View.GONE
        content.catalogGrid.visibility = if (visibleItems.isEmpty()) View.GONE else View.VISIBLE

        // Rebuild every series render: the shared grid may still hold another section's adapter
        // while its tag looks current (Home -> Diziler re-entry previously rendered an empty grid).
        content.catalogGrid.tag = null
        if (content.catalogGrid.tag != visibleItems) {
            content.catalogGrid.adapter = M3uCatalogAdapter(
                visibleItems.map { M3uCatalogItem(it.name, "", it.posterUrl) },
                lifecycleScope,
                { url -> loadTmdbHomeThumbnail(url) },
                { index ->
                    if (activeSection == section && renderGeneration == generation) {
                        visibleItems.getOrNull(index)?.let { state.selectedId = it.id.toString() }
                    }
                },
                { index ->
                    if (activeSection == section && renderGeneration == generation) {
                        visibleItems.getOrNull(index)?.let { series ->
                            state.selectedId = series.id.toString()
                            state.focusTarget = GRID_FOCUS
                            captureSectionState()
                            state.focusTarget = GRID_FOCUS
                            demoLaunchInProgress = true
                            startActivity(TmdbSeriesDetailsActivity.intent(this, series.id))
                        }
                    }
                },
                posterGrid = true,
            )
            content.catalogGrid.tag = visibleItems
        }
        (content.catalogGrid.adapter as? M3uCatalogAdapter)?.setImagesEnabled(true)
        val selectedPosition = visibleItems.indexOfFirst { it.id.toString() == state.selectedId }
            .takeIf { it >= 0 } ?: 0
        if (!tmdbSeriesLoading && visibleItems.isNotEmpty()) {
            state.selectedId = visibleItems[selectedPosition].id.toString()
        }
        if (preserveGridPosition && first != RecyclerView.NO_POSITION && top != null) {
            grid.scrollToPositionWithOffset(first, top - content.catalogGrid.paddingTop)
        } else if (state.widthDp == resources.configuration.screenWidthDp &&
            state.columns == grid.spanCount && state.layoutState != null
        ) {
            grid.onRestoreInstanceState(state.layoutState)
        } else {
            grid.scrollToPositionWithOffset(selectedPosition, 0)
        }
        applyBrandHeaderVisibility()
        binding.root.doOnNextLayout {
            if (activeSection == section && renderGeneration == generation && focusEpoch == epoch &&
                !tmdbSeriesLoading && visibleItems.isNotEmpty()
            ) {
                layoutReady = true
                val card = content.catalogGrid.findViewHolderForAdapterPosition(selectedPosition)?.itemView
                if (card != null) card.requestFocus() else content.catalogGrid.requestFocus()
            }
        }
        binding.root.requestLayout()
    }

    private fun loadTmdbSeriesSection(page: Int, append: Boolean = false) {
        if (tmdbSeriesLoading) return
        tmdbSeriesJob?.cancel()
        val current = ++tmdbSeriesGeneration
        tmdbSeriesAttempted = true
        tmdbSeriesLoading = true
        tmdbSeriesError = null
        if (!append) {
            tmdbSeriesItems = emptyList()
            tmdbSeriesPage = 0
            tmdbSeriesHasMore = false
        }
        if (activeSection == CatalogSection.TMDB_SERIES) renderSection(preserveGridPosition = true)
        tmdbSeriesJob = lifecycleScope.launch {
            try {
                val result = loadTmdbSeriesSectionPage(page)
                if (current != tmdbSeriesGeneration) return@launch
                tmdbSeriesItems = if (append) {
                    (tmdbSeriesItems + result.items).distinctBy { it.id }
                } else {
                    result.items
                }
                tmdbSeriesPage = result.page
                tmdbSeriesHasMore = result.hasMore
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == tmdbSeriesGeneration) tmdbSeriesError = failure
            } catch (_: Exception) {
                if (current == tmdbSeriesGeneration) tmdbSeriesError = TmdbCatalogException.InvalidResponse
            } finally {
                if (current == tmdbSeriesGeneration) {
                    tmdbSeriesLoading = false
                    if (!isFinishing && !isDestroyed && activeSection == CatalogSection.TMDB_SERIES) {
                        renderSection(preserveGridPosition = true)
                    }
                }
            }
        }
    }

    private fun tmdbSeriesHomeError(failure: TmdbCatalogException): String =
        if (failure == TmdbCatalogException.NotFound) getString(R.string.tmdb_home_series_empty)
        else tmdbHomeError(failure)

    private fun loadTmdbSection(section: CatalogSection, page: Int, append: Boolean = false) {
        val state = tmdbSectionStates.getOrPut(section) { TmdbGridState() }
        if (state.loading) return
        tmdbSectionJob?.cancel()
        tmdbSectionStates.values.filter { it !== state }.forEach { it.loading = false }
        val current = ++tmdbSectionGeneration
        state.attempted = true
        state.loading = true
        state.error = null
        if (!append) {
            state.items = emptyList()
            state.page = 0
            state.hasMore = false
        }
        if (activeSection == section) renderSection(preserveGridPosition = true)
        tmdbSectionJob = lifecycleScope.launch {
            try {
                val result = loadTmdbSectionPage(section, page)
                if (current != tmdbSectionGeneration) return@launch
                state.items = if (append) {
                    (state.items + result.items).distinctBy { it.id }
                } else {
                    result.items
                }
                state.page = result.page
                state.hasMore = result.hasMore
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == tmdbSectionGeneration) state.error = failure
            } catch (_: Exception) {
                if (current == tmdbSectionGeneration) state.error = TmdbCatalogException.InvalidResponse
            } finally {
                if (current == tmdbSectionGeneration) {
                    state.loading = false
                    if (!isFinishing && !isDestroyed && activeSection == section) {
                        renderSection(preserveGridPosition = true)
                    }
                }
            }
        }
    }

    private fun renderDiscoverChrome(discover: Boolean) {        val compact = compactDiscover ||
            (television && activeSection != CatalogSection.HOME && resources.configuration.screenHeightDp <= 600)
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        content.root.setPadding(content.root.paddingLeft, dp(if (compact) 4 else 8), content.root.paddingRight, dp(if (compact) 4 else 8))
        content.catalogBrandHeader.layoutParams = content.catalogBrandHeader.layoutParams.apply { height = dp(if (compact) 28 else 48) }
        // KeÅŸfet and the Filmler/Diziler pages share the same genre hierarchy.
        val genreChrome = activeSection != CatalogSection.HOME
        content.catalogGenreHeader.visibility = if (genreChrome) View.VISIBLE else View.GONE
        content.catalogContentsHeader.visibility = if (genreChrome) View.VISIBLE else View.GONE
        content.catalogGenreLabel.textSize = if (compact) 12f else 14f
        content.catalogContentsLabel.textSize = if (compact) 14f else 16f
        content.catalogGenreHeader.layoutParams = (content.catalogGenreHeader.layoutParams as LinearLayout.LayoutParams).apply {
            height = dp(if (compact) 24 else 48)
            topMargin = dp(if (compact) 4 else 12)
        }
        content.catalogContentsHeader.layoutParams = (content.catalogContentsHeader.layoutParams as LinearLayout.LayoutParams).apply {
            height = dp(if (compact) 20 else 48)
            topMargin = dp(if (compact) 4 else 12)
            bottomMargin = dp(16)
        }
        content.catalogSectionFilters.layoutParams = content.catalogSectionFilters.layoutParams.apply { height = dp(if (compact) 32 else 48) }
        content.catalogMore.layoutParams = content.catalogMore.layoutParams.apply {
            height = dp(if (compact) 32 else 48)
            width = height
        }
        content.catalogMore.setPadding(dp(if (compact) 6 else 12), dp(if (compact) 6 else 12), dp(if (compact) 6 else 12), dp(if (compact) 6 else 12))
        content.catalogMoreLoading.layoutParams = content.catalogMoreLoading.layoutParams.apply { height = dp(if (compact) 32 else 48) }
        content.catalogBrand.textSize = if (discover) 18f else 24f
        val brand = getString(R.string.catalog_brand)
        content.catalogBrand.text = android.text.SpannableString(brand).apply {
            setSpan(
                android.text.style.ForegroundColorSpan(getColor(R.color.app_text_primary)),
                0,
                minOf(3, length),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            setSpan(
                android.text.style.ForegroundColorSpan(getColor(R.color.beswatch_turquoise)),
                minOf(3, length),
                length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        content.catalogSettings.apply {
            layoutParams = layoutParams.apply { width = dp(if (compact) 28 else 48); height = width }
            if (compact) setPadding(dp(4), dp(4), dp(4), dp(4))
            else setPadding(headerSettingsPadding.left, headerSettingsPadding.top, headerSettingsPadding.right, headerSettingsPadding.bottom)
            visibility = if (discover || binding.catalogRailSettings == null) View.VISIBLE else View.GONE
            setImageResource(if (discover) android.R.drawable.ic_menu_search else R.drawable.settings_gear)
            setBackgroundResource(if (discover) R.drawable.catalog_genre_option else R.drawable.catalog_card_background)
            contentDescription = getString(if (discover) R.string.catalog_nav_search else R.string.settings_title)
        }
        listOf(content.catalogFilterAll, content.catalogNavMovies, content.catalogNavSeries).forEachIndexed { index, button ->
            button.setBackgroundResource(if (discover) R.drawable.catalog_discover_segment else R.drawable.catalog_navigation_background)
            if (compact) button.setPadding(button.paddingLeft, 0, button.paddingRight, 0)
            button.layoutParams = (button.layoutParams as LinearLayout.LayoutParams).apply {
                height = dp(if (compact) 32 else 48)
                marginStart = if (discover && index > 0) (8 * resources.displayMetrics.density).toInt() else 0
            }
        }
        if (discover) {
            val kind = when (sectionStates.getValue(CatalogSection.DISCOVER).kind) {
                ContentKind.MOVIE -> getString(R.string.catalog_nav_movies)
                ContentKind.SERIES -> getString(R.string.catalog_nav_series)
                else -> getString(R.string.catalog_genre_all)
            }
            val genre = when (val id = genreFilterId) {
                null -> getString(R.string.catalog_genre_all)
                OTHER_GENRE -> getString(R.string.catalog_genre_other)
                else -> TmdbGenres.label(id) ?: getString(R.string.catalog_genre_other)
            }
            content.catalogFilterSummary.text = getString(R.string.catalog_filter_summary, kind, genre)
        }
    }

    // Home's single browse row: currently verified content, independent of which source it came from.
    /**
     * Six posters fill the row width, but short screens keep the compact size so the Home fold still
     * contains the rows below.
     */
    private fun homePosterWidthDp(): Int {
        val widthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()
        val heightDp = (resources.displayMetrics.heightPixels / resources.displayMetrics.density).toInt()
        if (heightDp < 500) return 96
        val available = widthDp - 64 - 24
        return ((available / 6) - 20).coerceIn(96, 200)
    }
    private fun renderDiscoverRow() {
        if (tmdbHomeEnabled) {
            renderTrendingRail()
            return
        }
        renderLegacyDiscoverRow()
    }

    private fun loadTmdbHomeIfNeeded() {
        if (!tmdbHomeEnabled || tmdbHomeAttempted) return
        tmdbHomeAttempted = true
        loadPopular()
        loadTrending()
        loadSeriesPopular()
    }

    private fun loadPopular() {
        if (!tmdbHomeEnabled) return
        popularJob?.cancel()
        val current = ++popularGeneration
        popularLoading = true
        popularError = null
        renderPopularRail()
        popularJob = lifecycleScope.launch {
            try {
                val page = loadTmdbPopular()
                if (current == popularGeneration) popularItems = page.items
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == popularGeneration) popularError = failure
            } catch (_: Exception) {
                if (current == popularGeneration) popularError = TmdbCatalogException.InvalidResponse
            } finally {
                if (current == popularGeneration) {
                    popularLoading = false
                    if (!isFinishing && !isDestroyed) {
                        renderPopularRail()
                        if (popularItems.isNotEmpty()) tryRestoreHomeFocus()
                    }
                }
            }
        }
    }

    private fun loadTrending() {
        if (!tmdbHomeEnabled) return
        trendingJob?.cancel()
        val current = ++trendingGeneration
        trendingLoading = true
        trendingError = null
        renderTrendingRail()
        trendingJob = lifecycleScope.launch {
            try {
                val page = loadTmdbTrending()
                if (current == trendingGeneration) trendingItems = page.items
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == trendingGeneration) trendingError = failure
            } catch (_: Exception) {
                if (current == trendingGeneration) trendingError = TmdbCatalogException.InvalidResponse
            } finally {
                if (current == trendingGeneration) {
                    trendingLoading = false
                    if (!isFinishing && !isDestroyed) {
                        renderTrendingRail()
                        if (trendingItems.isNotEmpty()) tryRestoreHomeFocus()
                    }
                }
            }
        }
    }

    private fun renderPopularRail() {
        if (!tmdbHomeEnabled) return
        val header = content.catalogPopularHeader
        val status = content.catalogPopularStatus
        val retry = content.catalogPopularRetry
        val rail = content.catalogPopularRail
        header.visibility = View.VISIBLE
        when {
            popularLoading -> {
                status.setText(R.string.tmdb_home_loading)
                status.visibility = View.VISIBLE
                retry.visibility = View.GONE
                rail.visibility = View.GONE
            }
            popularError != null -> {
                status.text = tmdbHomeError(popularError!!)
                status.visibility = View.VISIBLE
                retry.visibility = View.VISIBLE
                rail.visibility = View.GONE
            }
            popularItems.isEmpty() -> {
                status.setText(R.string.tmdb_home_empty)
                status.visibility = View.VISIBLE
                retry.visibility = View.GONE
                rail.visibility = View.GONE
            }
            else -> {
                status.visibility = View.GONE
                retry.visibility = View.GONE
                rail.visibility = View.VISIBLE
                bindTmdbRail(rail, popularItems, POPULAR_FOCUS)
            }
        }
    }

    private fun renderTrendingRail() {
        if (!tmdbHomeEnabled) return
        val header = content.catalogDiscoverHeader
        val status = content.catalogDiscoverStatus
        val retry = content.catalogDiscoverRetry
        val rail = content.catalogMovieRail
        header.visibility = View.VISIBLE
        when {
            trendingLoading -> {
                status.setText(R.string.tmdb_home_loading)
                status.visibility = View.VISIBLE
                retry.visibility = View.GONE
                rail.visibility = View.GONE
            }
            trendingError != null -> {
                status.text = tmdbHomeError(trendingError!!)
                status.visibility = View.VISIBLE
                retry.visibility = View.VISIBLE
                rail.visibility = View.GONE
            }
            trendingItems.isEmpty() -> {
                status.setText(R.string.tmdb_home_empty)
                status.visibility = View.VISIBLE
                retry.visibility = View.GONE
                rail.visibility = View.GONE
            }
            else -> {
                status.visibility = View.GONE
                retry.visibility = View.GONE
                rail.visibility = View.VISIBLE
                bindTmdbRail(rail, trendingItems, MOVIE_FOCUS)
            }
        }
    }

    private fun loadSeriesPopular() {
        if (!tmdbHomeEnabled) return
        seriesPopularJob?.cancel()
        val current = ++seriesPopularGeneration
        seriesPopularLoading = true
        seriesPopularError = null
        renderSeriesPopularRail()
        seriesPopularJob = lifecycleScope.launch {
            try {
                val page = loadTmdbSeriesPopular()
                if (current == seriesPopularGeneration) seriesPopularItems = page.items
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == seriesPopularGeneration) seriesPopularError = failure
            } catch (_: Exception) {
                if (current == seriesPopularGeneration) {
                    seriesPopularError = TmdbCatalogException.InvalidResponse
                }
            } finally {
                if (current == seriesPopularGeneration) {
                    seriesPopularLoading = false
                    if (!isFinishing && !isDestroyed) {
                        renderSeriesPopularRail()
                        if (seriesPopularItems.isNotEmpty()) tryRestoreHomeFocus()
                    }
                }
            }
        }
    }

    private fun renderSeriesPopularRail() {
        if (!tmdbHomeEnabled) return
        val header = content.catalogSeriesPopularHeader
        val status = content.catalogSeriesPopularStatus
        val retry = content.catalogSeriesPopularRetry
        val rail = content.catalogSeriesPopularRail
        val all = content.catalogSeriesPopularAll
        header.visibility = View.VISIBLE
        all.isEnabled = seriesPopularItems.isNotEmpty() && !seriesPopularLoading
        all.alpha = if (all.isEnabled) 1f else 0.5f
        when {
            seriesPopularLoading -> {
                status.setText(R.string.tmdb_home_series_loading)
                status.visibility = View.VISIBLE
                retry.visibility = View.GONE
                rail.visibility = View.GONE
            }
            seriesPopularError != null -> {
                status.text = tmdbSeriesHomeError(seriesPopularError!!)
                status.visibility = View.VISIBLE
                retry.visibility = View.VISIBLE
                rail.visibility = View.GONE
            }
            seriesPopularItems.isEmpty() -> {
                status.setText(R.string.tmdb_home_series_empty)
                status.visibility = View.VISIBLE
                retry.visibility = View.GONE
                rail.visibility = View.GONE
            }
            else -> {
                status.visibility = View.GONE
                retry.visibility = View.GONE
                rail.visibility = View.VISIBLE
                bindTmdbSeriesRail(rail, seriesPopularItems, SERIES_POPULAR_FOCUS)
            }
        }
    }

    private fun bindTmdbSeriesRail(
        rail: RecyclerView,
        items: List<TmdbCatalogSeries>,
        focusPrefix: String,
    ) {
        rail.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        rail.isFocusable = false
        if (rail.tag != items) {
            rail.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            rail.adapter = M3uCatalogAdapter(
                items.map { M3uCatalogItem(it.name, "", it.posterUrl) },
                lifecycleScope,
                { url -> loadTmdbHomeThumbnail(url) },
                { index ->
                    if (activeSection == CatalogSection.HOME && !homeFocusPending) {
                        items.getOrNull(index)?.let {
                            sectionStates.getValue(CatalogSection.HOME).focusTarget = focusPrefix + it.id
                        }
                    }
                },
                { index -> items.getOrNull(index)?.let { openHomeSeries(it, focusPrefix) } },
                homePoster = HomePosterCard(homePosterWidthDp()),
            )
            rail.tag = items
        }
        (rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(
            continueImagesActive && activeSection == CatalogSection.HOME
        )
    }

    private fun openHomeSeries(series: TmdbCatalogSeries, focusPrefix: String) {
        if (demoLaunchInProgress || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        captureSectionState()
        sectionStates.getValue(CatalogSection.HOME).focusTarget = focusPrefix + series.id
        demoLaunchInProgress = true
        startActivity(TmdbSeriesDetailsActivity.intent(this, series.id))
    }

    private fun openSeriesList() {
        if (!tmdbHomeEnabled) return
        startActivity(
            TmdbSeriesListActivity.intent(this, TmdbSeriesListActivity.Mode.POPULAR)
        )
    }

    private fun bindTmdbRail(
        rail: RecyclerView,
        items: List<TmdbCatalogMovie>,
        focusPrefix: String,
    ) {
        // Let the card children own D-pad focus instead of parking on the RecyclerView itself.
        rail.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        rail.isFocusable = false
        if (rail.tag != items) {
            rail.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            rail.adapter = M3uCatalogAdapter(
                items.map { M3uCatalogItem(it.title, "", it.posterUrl) },
                lifecycleScope,
                { url -> loadTmdbHomeThumbnail(url) },
                { index ->
                    if (activeSection == CatalogSection.HOME && !homeFocusPending) {
                        items.getOrNull(index)?.let {
                            sectionStates.getValue(CatalogSection.HOME).focusTarget = focusPrefix + it.id
                        }
                    }
                },
                { index -> items.getOrNull(index)?.let { openTmdbMovie(it, focusPrefix) } },
                homePoster = HomePosterCard(homePosterWidthDp()),
            )
            rail.tag = items
        }
        (rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(
            continueImagesActive && activeSection == CatalogSection.HOME
        )
    }

    private suspend fun loadTmdbHomeThumbnail(url: String): Bitmap? =
        if (url.startsWith("https://image.tmdb.org/t/p/")) {
            thumbnailLoader.loadUrl(url, sameOriginOnly = true)
        } else {
            null
        }

    private fun openTmdbMovie(movie: TmdbCatalogMovie, focusPrefix: String) {
        if (demoLaunchInProgress || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        captureSectionState()
        sectionStates.getValue(CatalogSection.HOME).focusTarget = focusPrefix + movie.id
        demoLaunchInProgress = true
        startActivity(TmdbMovieDetailsActivity.intent(this, movie.id))
    }

    private fun tmdbHomeError(failure: TmdbCatalogException): String = when (failure) {
        TmdbCatalogException.NotConfigured -> getString(R.string.tmdb_details_not_configured)
        TmdbCatalogException.Network -> getString(R.string.tmdb_details_network_error)
        TmdbCatalogException.Timeout -> getString(R.string.tmdb_details_timeout)
        TmdbCatalogException.Authentication -> getString(R.string.tmdb_details_auth_error)
        TmdbCatalogException.NotFound -> getString(R.string.tmdb_home_empty)
        is TmdbCatalogException.RateLimited -> getString(R.string.tmdb_details_rate_limited)
        is TmdbCatalogException.Http -> getString(R.string.tmdb_details_http_error)
        TmdbCatalogException.InvalidResponse -> getString(R.string.tmdb_details_invalid_response)
        TmdbCatalogException.InvalidRequest -> getString(R.string.tmdb_details_invalid_request)
    }

    private fun renderLegacyDiscoverRow() {
        val rail = content.catalogMovieRail
        val title = content.catalogDiscoverTitle
        val rows = sectionCatalogue.freshRows().take(12)
        content.catalogDiscoverHeader.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        title.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        rail.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        if (rows.isEmpty()) return
        rail.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rail.adapter = M3uCatalogAdapter(
            rows.map { M3uCatalogItem(it.item.title, it.item.playbackUrl.orEmpty(), it.item.poster) },
            lifecycleScope,
            { url -> loadHomeSourceThumbnail(url, false) },
            { index ->
                if (activeSection == CatalogSection.HOME && !homeFocusPending) {
                    rows.getOrNull(index)?.let { sectionStates.getValue(CatalogSection.HOME).focusTarget = MOVIE_FOCUS + it.token }
                }
            },
            { index -> rows.getOrNull(index)?.let { openVerified(it, "real:discover") } },
            homePoster = HomePosterCard(homePosterWidthDp()),
        )
        (rail.adapter as? M3uCatalogAdapter)?.setImagesEnabled(true)
    }

    private fun updateCatalogueLoading() {
        val loading = activeSection != CatalogSection.HOME && sectionLoading &&
            sectionCatalogue.all().isEmpty() && runCatching { readHomeSources().isNotEmpty() }.getOrDefault(false)
        content.catalogLoading.visibility = if (loading) View.VISIBLE else View.GONE
        content.catalogEmpty.visibility = if (activeSection != CatalogSection.HOME && sectionRows.isEmpty() && !loading) View.VISIBLE else View.GONE
        content.catalogMore.visibility = if (activeSection != CatalogSection.HOME && !moreLoading && sectionRows.isNotEmpty() && sectionCatalogue.hasMore()) View.VISIBLE else View.GONE
        content.catalogMore.isEnabled = !moreLoading
        content.catalogMoreLoading.visibility = if (activeSection != CatalogSection.HOME && moreLoading) View.VISIBLE else View.GONE
        content.catalogSectionRetry.visibility = View.GONE
    }

    private fun loadCatalogue() {
        if (sectionLoadAttempted) return
        sectionLoadAttempted = true
        catalogueSources = runCatching { readHomeSources() }.getOrDefault(emptyList())
        sectionLoading = true
        renderSection(preserveGridPosition = true)
        sectionJob = lifecycleScope.launch {
            try {
                sectionCatalogue.refresh()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Completed failure uses the honest unverified empty state. */ }
            sectionLoading = false
            if (!isFinishing && !isDestroyed) {
                captureSectionState()
                renderSection(preserveGridPosition = true)
            }
        }
    }

    private fun loadMoreCatalogue() {
        if (activeSection == CatalogSection.HOME) return
        if (activeSection == CatalogSection.TMDB_SERIES) {
            if (!tmdbSeriesLoading && tmdbSeriesHasMore &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            ) {
                loadTmdbSeriesSection(tmdbSeriesPage + 1, append = true)
            }
            return
        }
        if (tmdbHomeEnabled && isTmdbSection(activeSection)) {
            val state = tmdbSectionStates.getOrPut(activeSection) { TmdbGridState() }
            if (!state.loading && state.hasMore && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                loadTmdbSection(activeSection, state.page + 1, append = true)
            }
            return
        }
        if (sectionLoading || moreLoading || !sectionCatalogue.hasMore() ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        moreLoading = true
        updateCatalogueLoading()
        moreJob = lifecycleScope.launch {
            try {
                sectionCatalogue.loadMore()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Keep the verified rows and allow another explicit attempt. */ }
            moreLoading = false
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                captureSectionState()
                renderSection(preserveGridPosition = true)
            }
        }
    }
    private fun restoreFocus(target: String, selectedPosition: Int, empty: Boolean) {
        if (myListOpen || binding.root.isInTouchMode || genreControls.isOpen) return
        if (activeSection == CatalogSection.DISCOVER && target == GRID_FOCUS && !empty) {
            if (grid.findViewByPosition(selectedPosition)?.requestFocus() == true) { pendingDiscoverSelection = false; return }
        }
        if (pendingDiscoverSelection && empty) return
        if (target.startsWith(CatalogGenreControls.PREFIX) && genreControls.focus(target)) return
        if (activeSection == CatalogSection.DISCOVER) {
            val control = when (target) {
                DISCOVER_SEARCH_FOCUS -> content.catalogSettings
                DISCOVER_KIND_FOCUS + "discover" -> content.catalogFilterAll
                DISCOVER_KIND_FOCUS + "movies" -> content.catalogNavMovies
                DISCOVER_KIND_FOCUS + "series" -> content.catalogNavSeries
                else -> null
            }
            if (control?.requestFocus() == true) return
        }
        // Explicit rail navigation keeps ownership even while the destination has no grid rows.
        if (target.startsWith(NAV_FOCUS)) {
            val destination = navButton(CatalogSection.fromKey(target.removePrefix(NAV_FOCUS)))
            val rail = binding.catalogRail
            if (rail != null && destination != null && isInsideRail(rail, destination) && destination.requestFocus()) return
        }
        // An empty section has nothing to focus in the grid; content focus falls back to its filters.
        if (empty && activeSection != CatalogSection.HOME) {
            if (activeSection == CatalogSection.DISCOVER) discoverKindButton().requestFocus()
            else if (television && posterSection) genreControls.focus(CatalogGenreControls.PREFIX + "all")
            else content.catalogFilterAll.requestFocus()
            return
        }
        when {
            target == DISCOVER_ALL_FOCUS -> content.catalogDiscoverAll.requestFocus()
            target == MORE_FOCUS && content.catalogMore.visibility == View.VISIBLE -> content.catalogMore.requestFocus()
            target.startsWith("real:") || target == FEATURE_FOCUS || target.startsWith(POPULAR_FOCUS) || target.startsWith(MOVIE_FOCUS) || target.startsWith(SERIES_POPULAR_FOCUS) || target.startsWith(SERIES_FOCUS) || target.startsWith(FAVORITES_FOCUS) -> {
                homeFocusPending = true
                tryRestoreHomeFocus()
            }
            target == FAVORITES_ALL_FOCUS -> content.catalogFavoritesAll.requestFocus()
            target == SOURCES_NAV_FOCUS -> binding.catalogNavSources.requestFocus()
            target == SEARCH_FOCUS -> binding.catalogNavSearch.requestFocus()
            target == MY_LIST_FOCUS -> if (!binding.catalogNavMyList.isInTouchMode) binding.catalogNavMyList.requestFocus()
            target.startsWith(CONTINUE_FOCUS) -> restoreContinueFocus()
            target.startsWith(NAV_FOCUS) -> navButton(CatalogSection.fromKey(target.removePrefix(NAV_FOCUS)))?.requestFocus()
            target == SOURCE_FOCUS -> if (activeSection == CatalogSection.HOME) content.catalogArchive.requestFocus() else binding.catalogNavSources.requestFocus()
            target == "source-management" -> binding.catalogNavSources.requestFocus()
            // An empty section explains itself through its filters, so land there instead of on a nav rail.
            target == LEGACY_FOCUS || empty -> if (activeSection == CatalogSection.HOME) content.catalogLegacy.requestFocus() else content.catalogFilterAll.requestFocus()
            activeSection == CatalogSection.HOME -> { homeFocusPending = true; tryRestoreHomeFocus() }
            // Land on a card when one is laid out; otherwise hold focus in the section (filter row) instead of
            // letting it fall through to the frame's Back button until the grid lays out.
            else -> (grid.findViewByPosition(selectedPosition) ?: grid.findViewByPosition(0))?.requestFocus()
                ?: content.catalogFilterAll.requestFocus()
        }
    }

    private fun captureSectionState() {
        val state = sectionStates.getValue(activeSection)
        if (pendingDiscoverSelection && activeSection == CatalogSection.DISCOVER) return
        if (activeSection == CatalogSection.HOME) {
            homeScrollPosition = content.catalogHomeScroll.scrollY
            movieRailState = content.catalogMovieRail.layoutManager?.onSaveInstanceState()
            seriesRailState = content.catalogSeriesRail.layoutManager?.onSaveInstanceState()
            seriesPopularRailState = content.catalogSeriesPopularRail.layoutManager?.onSaveInstanceState()
            favoritesRailState = content.catalogFavoritesRail.layoutManager?.onSaveInstanceState()
        }
        // A rapid destination change can happen before the previous adapter has laid out.
        if (layoutReady && activeSection != CatalogSection.HOME) {
            state.layoutState = grid.onSaveInstanceState()
            state.widthDp = resources.configuration.screenWidthDp
            state.columns = grid.spanCount
        }
        val focusedNavigation = navigation.entries.firstOrNull { it.value.hasFocus() }?.key
        state.focusTarget = when {
            demoLaunchInProgress -> state.focusTarget
            activeSection == CatalogSection.DISCOVER && content.catalogSettings.hasFocus() -> DISCOVER_SEARCH_FOCUS
            activeSection == CatalogSection.DISCOVER && content.catalogFilterAll.hasFocus() -> DISCOVER_KIND_FOCUS + "discover"
            activeSection == CatalogSection.DISCOVER && content.catalogNavMovies.hasFocus() -> DISCOVER_KIND_FOCUS + "movies"
            activeSection == CatalogSection.DISCOVER && content.catalogNavSeries.hasFocus() -> DISCOVER_KIND_FOCUS + "series"
            genreControls.isOpen -> CatalogGenreControls.MORE
            genreControls.focusKey() != null -> genreControls.focusKey()!!
            sourceShelves.focusedToken() != null -> sourceShelves.focusedToken()!!
            sourcesLaunchInProgress -> state.focusTarget
            binding.catalogNavSources.hasFocus() -> SOURCES_NAV_FOCUS
            content.catalogFavoritesAll.hasFocus() -> FAVORITES_ALL_FOCUS
            content.catalogDiscoverAll.hasFocus() -> DISCOVER_ALL_FOCUS
            binding.catalogNavMyList.hasFocus() -> MY_LIST_FOCUS
            continueLaunchInProgress -> state.focusTarget
            content.catalogContinueRail.hasFocus() -> CONTINUE_FOCUS + (content.catalogContinueRail.findFocus()?.tag as? String
                ?: state.focusTarget.removePrefix(CONTINUE_FOCUS))
            content.catalogPopularRail.hasFocus() -> {
                val focused = content.catalogPopularRail.findFocus()
                val card = focused?.let { content.catalogPopularRail.findContainingItemView(it) }
                val index = card?.let { content.catalogPopularRail.getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
                popularItems.getOrNull(index)?.let { POPULAR_FOCUS + it.id } ?: state.focusTarget
            }
            content.catalogMovieRail.hasFocus() -> {
                val focused = content.catalogMovieRail.findFocus()
                val card = focused?.let { content.catalogMovieRail.findContainingItemView(it) }
                val index = card?.let { content.catalogMovieRail.getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
                if (tmdbHomeEnabled) {
                    trendingItems.getOrNull(index)?.let { MOVIE_FOCUS + it.id } ?: state.focusTarget
                } else {
                    sectionCatalogue.freshRows().take(12).getOrNull(index)?.let { MOVIE_FOCUS + it.token } ?: state.focusTarget
                }
            }
            content.catalogSeriesPopularRail.hasFocus() -> {
                val focused = content.catalogSeriesPopularRail.findFocus()
                val card = focused?.let { content.catalogSeriesPopularRail.findContainingItemView(it) }
                val index = card?.let { content.catalogSeriesPopularRail.getChildAdapterPosition(it) }
                    ?: RecyclerView.NO_POSITION
                seriesPopularItems.getOrNull(index)?.let { SERIES_POPULAR_FOCUS + it.id } ?: state.focusTarget
            }
            content.catalogSeriesRail.hasFocus() -> SERIES_FOCUS + (content.catalogSeriesRail.findFocus()?.tag as? String).orEmpty()
            content.catalogFavoritesRail.hasFocus() -> FAVORITES_FOCUS + (content.catalogFavoritesRail.findFocus()?.tag as? String).orEmpty()
            content.catalogFeatureDetails.hasFocus() -> FEATURE_FOCUS
            binding.catalogNavSearch.hasFocus() -> SEARCH_FOCUS
            archiveLaunchInProgress -> SOURCE_FOCUS
            focusedNavigation != null -> NAV_FOCUS + focusedNavigation.key
            content.catalogArchive.hasFocus() -> SOURCE_FOCUS

            content.catalogLegacy.hasFocus() -> LEGACY_FOCUS
            content.catalogGrid.hasFocus() -> GRID_FOCUS
            content.catalogMore.hasFocus() -> MORE_FOCUS
            else -> state.focusTarget
        }
    }

    private fun restoreSections(savedInstanceState: Bundle?) {
        activeSection = CatalogSection.fromKey(savedInstanceState?.getString(ACTIVE_SECTION))
        discoverSection = if (activeSection != CatalogSection.HOME) activeSection else
            CatalogSection.fromKey(savedInstanceState?.getString("catalog.discoverSection")).takeIf { it != CatalogSection.HOME } ?: CatalogSection.DISCOVER
        homeScrollPosition = savedInstanceState?.getInt("catalog.homeScroll") ?: 0
        movieRailState = savedInstanceState?.let { BundleCompat.getParcelable(it, "catalog.movieRail", Parcelable::class.java) }
        seriesRailState = savedInstanceState?.let { BundleCompat.getParcelable(it, "catalog.seriesRail", Parcelable::class.java) }
        seriesPopularRailState = savedInstanceState?.let {
            BundleCompat.getParcelable(it, "catalog.seriesPopularRail", Parcelable::class.java)
        }
        favoritesRailState = savedInstanceState?.let { BundleCompat.getParcelable(it, "catalog.favoritesRail", Parcelable::class.java) }
        val savedSections = savedInstanceState?.getBundle(SECTIONS) ?: return
        sectionStates.forEach { (section, state) ->
            savedSections.getBundle(section.key)?.let { saved ->
                state.selectedId = saved.getString(SELECTED_ID)
                state.layoutState = BundleCompat.getParcelable(saved, GRID_STATE, Parcelable::class.java)
                state.widthDp = saved.getInt(WIDTH)
                state.columns = saved.getInt(COLUMNS)
                state.focusTarget = saved.getString(FOCUS_TARGET) ?: GRID_FOCUS
                state.genreId = if (saved.containsKey("catalog.genreId")) saved.getInt("catalog.genreId") else null
                state.kind = ContentKind.values().firstOrNull { it.name == saved.getString("catalog.kind") }
                    ?.takeIf { it == ContentKind.MOVIE || it == ContentKind.SERIES }
            }
        }
        val discover = sectionStates.getValue(CatalogSection.DISCOVER)
        if (discover.focusTarget.startsWith("discover:") && discover.focusTarget !in setOf(
                DISCOVER_SEARCH_FOCUS, DISCOVER_KIND_FOCUS + "discover",
                DISCOVER_KIND_FOCUS + "movies", DISCOVER_KIND_FOCUS + "series")) {
            val kind = when (discover.kind) {
                ContentKind.MOVIE -> "movies"
                ContentKind.SERIES -> "series"
                else -> "discover"
            }
            discover.focusTarget = DISCOVER_KIND_FOCUS + kind
        }
        val home = sectionStates.getValue(CatalogSection.HOME)
        pendingDiscoverSelection = activeSection == CatalogSection.DISCOVER &&
            sectionStates.getValue(activeSection).focusTarget == GRID_FOCUS && sectionStates.getValue(activeSection).selectedId != null
        if (home.focusTarget == GRID_FOCUS) {
          // Home no longer renders a demo grid, so a restored grid target falls back to the feature card.
          home.focusTarget = FEATURE_FOCUS
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        captureSectionState()
        sourceShelves.save(outState)
        outState.putString(ACTIVE_SECTION, activeSection.key)
        outState.putString("catalog.discoverSection", discoverSection.key)
        outState.putInt("catalog.homeScroll", homeScrollPosition)
        outState.putParcelable("catalog.movieRail", movieRailState)
        outState.putParcelable("catalog.seriesRail", seriesRailState)
        outState.putParcelable("catalog.seriesPopularRail", seriesPopularRailState)
        outState.putParcelable("catalog.favoritesRail", favoritesRailState)
        outState.putBoolean(CONTINUE_LAUNCH, continueLaunchInProgress)
        outState.putBoolean("catalog.settingsLaunch", settingsLaunchInProgress)
        outState.putBoolean("catalog.genreDrawer", genreControls.isOpen)
        outState.putString("catalog.genreDrawerFocus", genreControls.dialogFocus)
        outState.putBundle(SECTIONS, Bundle().apply {
            sectionStates.forEach { (section, state) ->
                putBundle(section.key, Bundle().apply {
                    putString(SELECTED_ID, state.selectedId)
                    putParcelable(GRID_STATE, state.layoutState)
                    putInt(WIDTH, state.widthDp)
                    putInt(COLUMNS, state.columns)
                    putString(FOCUS_TARGET, state.focusTarget)
                    state.genreId?.let { putInt("catalog.genreId", it) }
                    state.kind?.let { putString("catalog.kind", it.name) }
                })
            }
        })
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        genreJob?.cancel()
        genreControls.dismiss(restoreFocus = false)
        moreJob?.cancel()
        moreLoading = false
        if (sectionLoading) {
            sectionJob?.cancel()
            sectionLoading = false
            sectionLoadAttempted = false
        }
        sectionExpiry.removeCallbacksAndMessages(null)
        (content.catalogGrid.adapter as? M3uCatalogAdapter)?.setImagesEnabled(false)
        sourceShelves.stop()
        continueImagesActive = false
        updateContinueImages()
        continueGeneration++
        continueRequest?.cancel()
        favoritesGeneration++
        favoritesRequest?.cancel()
        super.onStop()
    }

    private fun CatalogSection.titleResource() = when (this) {
        CatalogSection.HOME -> R.string.catalog_nav_home
        CatalogSection.DISCOVER -> R.string.catalog_nav_discover
        CatalogSection.MOVIES -> R.string.catalog_nav_movies
        CatalogSection.SERIES -> R.string.catalog_nav_series
        CatalogSection.TMDB_SERIES -> R.string.tmdb_series_title
    }

    private fun CatalogSection.emptyResource() = when (this) {
        CatalogSection.HOME -> R.string.catalog_empty
        CatalogSection.DISCOVER -> R.string.catalog_empty
        CatalogSection.MOVIES -> R.string.catalog_empty_movies
        CatalogSection.SERIES -> R.string.catalog_empty_series
        CatalogSection.TMDB_SERIES -> R.string.tmdb_home_series_empty
    }

    companion object {
        private const val OTHER_GENRE = -1
        private const val GLOW_SETTLE_MILLIS = 450L
        private const val GLOW_FADE_MILLIS = 300
        private const val GLOW_ALPHA = 0.72f
        private const val DISCOVER_ALL_FOCUS = "discover.all"
        private const val MORE_FOCUS = "catalog.more"
        private const val DESTINATION = "catalog.destination"
        fun destinationIntent(context: android.content.Context, destination: String): Intent =
            Intent(context, CatalogHomeActivity::class.java).putExtra(DESTINATION, destination)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        private const val ACTIVE_SECTION = "catalog.activeSection"
        private const val SECTIONS = "catalog.sections"
        private const val SELECTED_ID = "catalog.selectedId"
        private const val GRID_STATE = "catalog.gridState"
        private const val WIDTH = "catalog.width"
        private const val COLUMNS = "catalog.columns"
        private const val FOCUS_TARGET = "catalog.focusTarget"
        private const val GRID_FOCUS = "grid"
        private const val LEGACY_FOCUS = "legacy"
        private const val SOURCE_FOCUS = "source"
        private const val NAV_FOCUS = "nav:"
        private const val CONTINUE_FOCUS = "continue:"
        private const val CONTINUE_LAUNCH = "catalog.continueLaunch"
        private const val MY_LIST_FOCUS = "myList"
        private const val FEATURE_FOCUS = "feature"
        private const val MOVIE_FOCUS = "movie:"
    private const val POPULAR_FOCUS = "popular:"
        private const val SERIES_POPULAR_FOCUS = "seriesPopular:"
        private const val SERIES_FOCUS = "series:"
        private const val FAVORITES_FOCUS = "favorites:"
        private const val FAVORITES_ALL_FOCUS = "favoritesAll"
        private const val SOURCES_NAV_FOCUS = "sourcesNav"
        private const val SEARCH_FOCUS = "search"
        private const val DISCOVER_SEARCH_FOCUS = "discover:search"
        private const val DISCOVER_KIND_FOCUS = "discover:kind:"
    }
}

private data class TmdbGridState(
    var items: List<TmdbCatalogMovie> = emptyList(),
    var page: Int = 0,
    var hasMore: Boolean = false,
    var loading: Boolean = false,
    var error: TmdbCatalogException? = null,
    var attempted: Boolean = false,
)
