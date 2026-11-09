package com.yourname.app.ui.catalog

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
import com.yourname.app.data.archive.ArchiveSource
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.yourname.app.R
import com.yourname.app.data.catalog.SourceRegistryStore
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.ui.SourceManagementActivity
import com.yourname.app.ui.M3uCatalogAdapter
import com.yourname.app.ui.HomePosterCard
import com.yourname.app.data.archive.M3uCatalogItem
import kotlinx.coroutines.launch
import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.data.archive.ArchiveProgressStore
import com.yourname.app.data.archive.ArchiveThumbnailLoader
import com.yourname.app.databinding.ActivityCatalogHomeBinding
import com.yourname.app.databinding.CatalogHomeContentBinding
import com.yourname.app.ui.MainActivity
import com.yourname.app.ui.archive.ArchiveCatalogActivity
import com.yourname.app.ui.archive.ArchivePlayerActivity
import com.yourname.app.ui.archive.ArchiveMyListActivity
import com.yourname.app.ui.archive.ArchiveDetailsActivity
import com.yourname.app.ui.archive.ArchiveMyListAdapter
import kotlinx.coroutines.Job
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch
import kotlin.math.abs

open class CatalogHomeActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCatalogHomeBinding
    private lateinit var content: CatalogHomeContentBinding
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
    private var genreFilterId: Int? = null
    private var genreJob: kotlinx.coroutines.Job? = null
    private var catalogueSources = emptyList<com.yourname.app.data.catalog.HomeSource>()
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
    private var continueItems = emptyList<ArchiveEntry>()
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
    private var myListLaunchInProgress = false
    private var discoverSection = CatalogSection.DISCOVER
    private var searchQuery = ""
    private var searchLaunchInProgress = false
    private var settingsLaunchInProgress = false
    private var demoLaunchInProgress = false
    private var sourcesLaunchInProgress = false
    private var favoritesItems = emptyList<ArchiveEntry>()
    private var favoritesRequest: Job? = null
    private var favoritesGeneration = 0
    private var homeFocusPending = false
    private var homeScrollPosition = 0
    private var movieRailState: Parcelable? = null
    private var seriesRailState: Parcelable? = null
    private var favoritesRailState: Parcelable? = null
    private var focusEpoch = 0
    private lateinit var sourceShelves: HomeSourceShelves
    protected open fun createRegistryStore() = SourceRegistryStore(this)
    protected open fun readHomeSources() = sourceRegistry.enabledSources()
    protected open fun createCatalogIndexStore(): com.yourname.app.data.catalog.CatalogIndexStore? =
        com.yourname.app.data.catalog.CatalogIndexStore(this) { readHomeSources() }
    private val posterEnricher = PosterEnricher()

    protected open suspend fun loadHomeSource(source: com.yourname.app.data.catalog.HomeSource) =
        posterEnricher.enrich(com.yourname.app.data.catalog.HomeSources.load(source))
    protected open suspend fun loadHomeSourcePage(source: com.yourname.app.data.catalog.HomeSource, page: Int) =
        posterEnricher.enrich(com.yourname.app.data.catalog.HomeSources.loadPage(source, page))
    // Catalogue cards are revealed progressively, so each probe only needs a short budget; the
    // verifier's DEFAULT envelope stays available for background or later phases. The coordinator
    // (and its store) is process-scoped so a recreated activity reuses fresh evidence.
    protected open fun createPlayabilityCoordinator() =
        com.yourname.app.data.playability.CataloguePlayability.coordinator(applicationContext)
    protected open suspend fun resolveHomeTilvids(uuid: String) = com.yourname.app.data.archive.TilvidsRepository().playback(uuid)
    protected open suspend fun loadHomeSourceThumbnail(url: String, tilvids: Boolean): Bitmap? {
        if (tilvids && com.yourname.app.data.archive.TilvidsRepository.thumbnailUrl(url) == null) return null
        return thumbnailLoader.loadUrl(url, sameOriginOnly = tilvids)
    }

    protected open suspend fun loadContinueItems(): List<ArchiveEntry> = ArchiveProgressStore.get(this).continuing()
    protected open fun hideContinueItem(identifier: String): Deferred<Result<Unit>> = ArchiveProgressStore.get(this).hide(identifier)
    protected open suspend fun loadContinueThumbnail(identifier: String): Bitmap? {
        val entry = continueItems.firstOrNull { it.identifier == identifier }
        val tmdb = entry?.let { posterEnricher.poster(it.title, it.date) }
        if (tmdb != null) thumbnailLoader.loadUrl(tmdb, sameOriginOnly = false)?.let { return it }
        return thumbnailLoader.load(identifier)
    }
    protected open suspend fun loadHomeFavorites(): List<ArchiveEntry> = ArchiveProgressStore.get(this).favorites().take(10)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCatalogHomeBinding.inflate(layoutInflater)
        content = binding.catalogContent
        setContentView(binding.root)
        if (binding.catalogRailSettings != null) content.catalogSettings.visibility = View.GONE
        glowFront = findViewById(R.id.catalogGlow)
        glowBack = findViewById(R.id.catalogGlowBack)
        if (binding.catalogRailMovies != null) {
            content.catalogBrand.setText(R.string.filmhub_tv_brand)

        }
        settingsLaunchInProgress = savedInstanceState?.getBoolean("catalog.settingsLaunch", false) ?: false
        settingsEntry.setOnClickListener {
            if (!settingsLaunchInProgress) {
                settingsLaunchInProgress = true
                startActivity(Intent(this, com.yourname.app.ui.SettingsActivity::class.java))
            }
        }

        refreshArchiveAction()
        ViewCompat.setAccessibilityHeading(content.catalogBrand, true)
        ViewCompat.setAccessibilityHeading(content.catalogHeading, true)
        restoreSections(savedInstanceState)
        continueLaunchInProgress = savedInstanceState?.getBoolean(CONTINUE_LAUNCH, false) ?: false
        myListLaunchInProgress = savedInstanceState?.getBoolean(MY_LIST_LAUNCH, false) ?: false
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
            CatalogSection.SERIES to (binding.catalogRailSeries ?: content.catalogNavSeries)
        )
        navigation.forEach { (section, button) ->
            button.setOnClickListener { navigateTo(section, button.hasFocus()) }
        }
        content.catalogNavMovies.setOnClickListener { navigateTo(CatalogSection.MOVIES, true) }
        content.catalogNavSeries.setOnClickListener { navigateTo(CatalogSection.SERIES, true) }
        binding.catalogNavDiscover.setOnClickListener { navigateTo(if (binding.catalogRailMovies != null) CatalogSection.DISCOVER else discoverSection, binding.catalogNavDiscover.hasFocus()) }
        content.catalogFilterAll.setOnClickListener { navigateTo(CatalogSection.DISCOVER, true) }
        binding.catalogNavMyList.setOnClickListener { openMyList(MY_LIST_FOCUS) }
        content.catalogFavoritesAll.setOnClickListener { openMyList(FAVORITES_ALL_FOCUS) }
        content.catalogDiscoverAll.setOnClickListener { navigateTo(CatalogSection.DISCOVER) }
        content.catalogLegacy.setOnClickListener { openSources(LEGACY_FOCUS) }
        binding.catalogNavSources.setOnClickListener { showSourceManagement(SOURCES_NAV_FOCUS) }
        content.catalogFavoritesRetry.setOnClickListener { refreshHomeFavorites() }
        content.catalogQuery.setText(searchQuery)
        content.catalogQuery.doAfterTextChanged {
            val query = it?.toString().orEmpty().take(240)
            if (query != searchQuery) {
                captureSectionState()
                searchQuery = query
                sectionStates.getValue(activeSection).focusTarget = SEARCH_FOCUS
                renderSection()
            }
        }
        binding.catalogNavSearch.setOnClickListener {
            if (!searchLaunchInProgress) {
                captureSectionState()
                sectionStates.getValue(activeSection).focusTarget = SEARCH_FOCUS
                searchLaunchInProgress = true
                startActivity(SourceSearchActivity.intent(this))
            }
        }
        content.catalogArchive.setOnClickListener {
            if (!archiveLaunchInProgress) {
                captureSectionState()
                sectionStates.getValue(activeSection).focusTarget = SOURCE_FOCUS
                archiveLaunchInProgress = true
                content.catalogArchive.isEnabled = false
                val saved = runCatching { sourceRegistry.read().any { it.source.provider == HomeProvider.ARCHIVE } }.getOrDefault(false)
                startActivity(if (saved) ArchiveCatalogActivity.intent(this) else SourceManagementActivity.intent(this, ArchiveSource.CANONICAL_URL))
            }
        }
        grid = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        content.catalogGrid.layoutManager = grid
        content.catalogGrid.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                outRect.bottom = (10 * resources.displayMetrics.density).roundToInt()
            }
        })
        // Each section owns its layout and selection instead of sharing RecyclerView hierarchy state.
        content.catalogGrid.isSaveEnabled = false
        content.catalogMore.setOnClickListener { loadMoreCatalogue() }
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
            override fun handleOnBackPressed() { navigateTo(CatalogSection.HOME) }
        }
        onBackPressedDispatcher.addCallback(this, categoryBack)
        renderSection()
        loadCatalogue()
    }

    override fun onResume() {
        super.onResume()
        continueImagesActive = true
        val returningFromArchive = archiveLaunchInProgress
        val returningFromMyList = myListLaunchInProgress
        val returningFromSearch = searchLaunchInProgress
        searchLaunchInProgress = false
        val returningFromSources = sourcesLaunchInProgress
        sourcesLaunchInProgress = false
        content.catalogLegacy.isEnabled = true
        binding.catalogNavSources.isEnabled = true
        if (demoLaunchInProgress) homeFocusPending = activeSection == CatalogSection.HOME
        demoLaunchInProgress = false
        myListLaunchInProgress = false
        binding.catalogNavMyList.isEnabled = true
        archiveLaunchInProgress = false
        content.catalogArchive.isEnabled = true
        refreshArchiveAction()
        if (returningFromArchive && !content.catalogArchive.isInTouchMode) content.catalogArchive.requestFocus()
        if ((returningFromMyList || returningFromSources) && !binding.root.isInTouchMode) {
            restoreFocus(sectionStates.getValue(activeSection).focusTarget, 0, false)
        }
        if (returningFromSearch && !binding.root.isInTouchMode) {
            homeFocusPending = false; continueFocusPending = false
            binding.catalogNavSearch.requestFocus()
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
            renderSection(preserveGridPosition = true)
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
                navigation[section]?.requestFocus()
            }
            "mylist" -> binding.catalogNavMyList.performClick()
            "sources" -> binding.catalogNavSources.performClick()
            "search" -> binding.catalogNavSearch.performClick()
        }
    }

    private val archiveProgressStore by lazy { com.yourname.app.data.archive.ArchiveProgressStore.get(this) }

    private fun refreshContinueItems() {
        continueRequest?.cancel()
        val current = ++continueGeneration
        continueRequest = lifecycleScope.launch {
            try {
                pendingHide?.await()?.getOrThrow()
                val items = loadContinueItems()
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

    private fun openMyList(target: String) {
        if (myListLaunchInProgress) return
        captureSectionState()
        sectionStates.getValue(activeSection).focusTarget = target
        myListLaunchInProgress = true
        binding.catalogNavMyList.isEnabled = false
        startActivity(ArchiveMyListActivity.intent(this))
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
        // Sections (Keşfet/Filmler/Diziler) use the same wash, sampled from their grid card.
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
        (rail.getChildAt(0) as? android.widget.TextView)?.visibility =
            if (expanded) View.VISIBLE else View.GONE
        railLabels.forEach { (view, label) -> (view as? android.widget.TextView)?.text = if (expanded) label else "" }
        rail.requestLayout()
    }
    private fun configureShowcase() {
        content.catalogHomeEmpty.visibility = View.GONE
        content.catalogFeatureTitle.setText(R.string.home_sources_feature_title)
        content.catalogFeatureMetadata.setText(R.string.home_sources_origin)
        content.catalogFeatureDetails.setText(R.string.catalog_nav_sources)
        content.catalogFeatureDetails.contentDescription = getString(R.string.catalog_nav_sources)
        content.catalogFeatureDetails.setOnClickListener { openSources(FEATURE_FOCUS) }
        content.catalogMovieRail.visibility = View.GONE
        content.catalogSeriesRail.visibility = View.GONE
        content.catalogFavoritesRail.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        content.catalogFavoritesRail.isSaveEnabled = false
        for (rail in listOf(content.catalogMovieRail, content.catalogSeriesRail, content.catalogFavoritesRail)) {
            rail.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> tryRestoreHomeFocus() }
            rail.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) { view.post { tryRestoreHomeFocus() } }
                override fun onChildViewDetachedFromWindow(view: View) {}
            })
        }
        content.catalogMovieRail.layoutManager?.onRestoreInstanceState(movieRailState)
        content.catalogSeriesRail.layoutManager?.onRestoreInstanceState(seriesRailState)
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
                    ?.let { com.yourname.app.data.catalog.ContentId.fromLegacyArchiveAlias(it) }?.archiveIdentifier
                if (identifier == null) { demoLaunchInProgress = false; renderSection(); return }
                startActivity(com.yourname.app.ui.archive.ArchiveDetailsActivity.intent(this, identifier))
            }
            row.item.playbackUrl != null -> startActivity(
                com.yourname.app.ui.archive.ArchivePlayerActivity.streamIntent(this, row.item.playbackUrl!!, row.item.title)!!)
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
                val items = loadHomeFavorites().take(10)
                if (current != favoritesGeneration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                if (content.catalogFavoritesRail.hasFocus()) { captureSectionState(); homeFocusPending = true }
                if (items != favoritesItems || content.catalogFavoritesRail.adapter == null) {
                    favoritesItems = items
                    content.catalogFavoritesRail.adapter = ArchiveMyListAdapter(items, lifecycleScope, { loadContinueThumbnail(it) }, { item ->
                        if (!homeFocusPending && activeSection == CatalogSection.HOME) sectionStates.getValue(CatalogSection.HOME).focusTarget = FAVORITES_FOCUS + item.identifier
                    }, horizontal = true, homePoster = HomePosterCard(if (resources.configuration.screenHeightDp < 600) 64 else 72)) { item ->
                        if (!demoLaunchInProgress && activeSection == CatalogSection.HOME && item in favoritesItems) {
                            captureSectionState()
                            sectionStates.getValue(CatalogSection.HOME).focusTarget = FAVORITES_FOCUS + item.identifier
                            demoLaunchInProgress = true
                            startActivity(ArchiveDetailsActivity.intent(this@CatalogHomeActivity, item.identifier))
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
            target.startsWith(MOVIE_FOCUS) -> Triple(content.catalogMovieRail, MOVIE_FOCUS, sectionCatalogue.freshRows().take(12).map { it.token })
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
        pendingHide = hideContinueItem(identifier)
        (content.catalogContinueRail.adapter as? ArchiveContinueAdapter)?.setBusy(true)
        refreshContinueItems()
    }

    private fun showContinueItems(items: List<ArchiveEntry>) {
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
            }, fractionOf = { entry -> archiveProgressStore.fractionOf(entry.identifier) }) { item ->
                if (activeSection == CatalogSection.HOME && pendingHide == null && !continueLaunchInProgress && item in continueItems) {
                    captureSectionState()
                    sectionStates.getValue(CatalogSection.HOME).focusTarget = CONTINUE_FOCUS + item.identifier
                    continueLaunchInProgress = true
                    startActivity(ArchivePlayerActivity.intent(this, item.identifier))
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
        continueFocusPending = false
        homeFocusPending = false
        focusEpoch++
        sourceShelves.userInteraction()
        super.onUserInteraction()
    }

    /** Focuses a rail's first card even when the rail is scrolled away from it. */
    private fun focusFirstCard(rail: androidx.recyclerview.widget.RecyclerView): Boolean {
        rail.findViewHolderForAdapterPosition(0)?.itemView?.let { if (it.requestFocus()) return true }
        rail.scrollToPosition(0)
        rail.post { rail.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
        return true
    }
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Inside "İzlemeye devam et", Left moves card-to-card: landing on the remove X first feels wrong.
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
                if (isFocused(lastCard(content.catalogFavoritesRail)) && content.catalogFavoritesAll.requestFocus()) return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (focused === content.catalogDiscoverAll && lastCard(content.catalogMovieRail)?.requestFocus() == true) return true
                if (focused === content.catalogFavoritesAll && lastCard(content.catalogFavoritesRail)?.requestFocus() == true) return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (focused === content.catalogDiscoverAll) { focusFirstCard(content.catalogMovieRail); return true }
                if (focused === content.catalogFavoritesAll) { focusFirstCard(content.catalogFavoritesRail); return true }
            }
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (focused === content.catalogDiscoverAll) { focusFirstCard(content.catalogContinueRail); return true }
                if (focused === content.catalogFavoritesAll) { focusFirstCard(content.catalogMovieRail); return true }
            }
        }

        // Up mirrors Down: leave the "show all" buttons out of the vertical path between rows.
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_UP &&
            activeSection == CatalogSection.HOME
        ) {
            val focused = binding.root.findFocus()
            val rails = listOf(content.catalogContinueRail, content.catalogMovieRail, content.catalogFavoritesRail)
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
            val rails = listOf(content.catalogContinueRail, content.catalogMovieRail, content.catalogFavoritesRail)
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

    /** Owns Home D-pad traversal: each rail moves card to card instead of letting focus search jump between nested lists. */
    private fun handleHomeDpad(keyCode: Int): Boolean {
        val rail = focusedHomeRail()
        if (rail == null) {
            if (content.catalogFeatureDetails.hasFocus()) {
                return keyCode == KeyEvent.KEYCODE_DPAD_DOWN && claimHomeFocusDown(null)
            }
            // A cold launch can leave the window without any focused node: claim the key so framework
            // search cannot pick the navigation rail. Focused headers, actions and navigation keep
            // their existing framework traversal.
            return binding.root.findFocus() == null && focusHomeDefault()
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
        for (rail in listOf(content.catalogContinueRail, content.catalogMovieRail, content.catalogFavoritesRail)) {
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
        for (rail in listOf(content.catalogFavoritesRail, content.catalogMovieRail, content.catalogSeriesRail)) {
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
        startActivity(SourceManagementActivity.intent(this))
    }
    private fun navigateTo(section: CatalogSection, keepNavigationFocus: Boolean = false) {
        if (section != activeSection) { genreFilterId = null; genreJob?.cancel() }
        // Focusing navigation, or activating the current destination, must not reset its grid.
        if (section == activeSection) return
        captureSectionState()
        activeSection = section
        if (section != CatalogSection.HOME) discoverSection = section
        if (keepNavigationFocus) sectionStates.getValue(section).focusTarget = NAV_FOCUS + section.key
        renderSection()
    }

    /** Honest empty copy per section: no sources, no verified rows yet, or genuinely no classified series. */
    private fun sectionEmptyText(section: CatalogSection, rows: List<VerifiedCatalogue.Row>): String = when {
        rows.isNotEmpty() -> ""
        runCatching { readHomeSources() }.getOrDefault(emptyList()).isEmpty() -> getString(R.string.home_sources_empty)
        section == CatalogSection.SERIES -> getString(R.string.catalog_no_series)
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
    /** TMDB genres of the loaded rows become chips above the grid; unknown rows stay in "Tümü". */
    /** Fills in genres for the rows the first TMDB batch did not cover, then refreshes the chips. */
    private fun resolveRemainingGenres(allRows: List<VerifiedCatalogue.Row>, home: Boolean) {
        genreJob?.cancel()
        if (home || allRows.isEmpty()) return
        genreJob = lifecycleScope.launch {
            var resolved = 0
            for (row in allRows) {
                if (posterEnricher.cachedIds(row.item.title, row.item.date) != null) continue
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                posterEnricher.lookup(row.item.title, row.item.date)
                resolved++
                if (resolved % 6 == 0) renderGenreChips(allRows, false)
            }
            if (resolved > 0) {
                renderGenreChips(allRows, false)
                if (genreFilterId == OTHER_GENRE) renderSection(preserveGridPosition = true)
            }
        }
    }

    private fun renderGenreChips(allRows: List<VerifiedCatalogue.Row>, home: Boolean) {
        val scroll = content.catalogGenreScroll
        if (home) { scroll.visibility = View.GONE; return }
        val counts = LinkedHashMap<Int, Int>()
        for (row in allRows) {
            posterEnricher.cachedIds(row.item.title, row.item.date)?.forEach { id ->
                counts[id] = (counts[id] ?: 0) + 1
            }
        }
        val available = counts.entries.sortedByDescending { it.value }.take(8)
        if (available.isEmpty()) {
            scroll.visibility = View.GONE
            if (genreFilterId != null) genreFilterId = null
            return
        }
        scroll.visibility = View.VISIBLE
        val chips = content.catalogGenreChips
        chips.removeAllViews()
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        fun addChip(label: String, id: Int?) {
            val chip = Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 14f
                minHeight = dp(40)
                minimumHeight = dp(40)
                setPadding(dp(14), 0, dp(14), 0)
                setBackgroundResource(R.drawable.catalog_card_background)
                setTextColor(getColor(if (genreFilterId == id) R.color.app_primary else R.color.app_text_primary))
                isSelected = genreFilterId == id
                contentDescription = label
                setOnClickListener {
                    if (genreFilterId != id) {
                        genreFilterId = id
                        captureSectionState()
                        renderSection(preserveGridPosition = false)
                    }
                }
            }
            chips.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(40),
            ).apply { marginEnd = dp(8) })
        }
        addChip("Tümü", null)
        available.forEach { (id, _) -> TmdbGenres.label(id)?.let { addChip(it, id) } }
        if (allRows.any { posterEnricher.cachedIds(it.item.title, it.item.date).isNullOrEmpty() }) addChip("Diğer", OTHER_GENRE)
    }
    private fun renderSection(preserveGridPosition: Boolean = false) {
        val first = if (preserveGridPosition) grid.findFirstVisibleItemPosition() else RecyclerView.NO_POSITION
        val top = grid.findViewByPosition(first)?.top
        val section = activeSection
        val generation = ++renderGeneration
        val epoch = focusEpoch
        layoutReady = false
        val state = sectionStates.getValue(section)
        val home = section == CatalogSection.HOME
        // Source-by-source shelves are gone from Home; the Keşfet grid is the single browse surface.
        if (::sourceShelves.isInitialized) sourceShelves.setVisible(false)
        content.catalogSourceShelves.visibility = View.GONE
        renderDiscoverRow()
        content.catalogHomeScroll.visibility = if (home) View.VISIBLE else View.GONE
        content.catalogDiscover.visibility = if (home) View.GONE else View.VISIBLE
        continueFocusPending = section == CatalogSection.HOME && state.focusTarget.startsWith(CONTINUE_FOCUS)
        content.catalogContinueSection.visibility = if (section == CatalogSection.HOME && continueItems.isNotEmpty()) View.VISIBLE else View.GONE
        content.catalogContinueRetry.visibility = if (section == CatalogSection.HOME && continueError) View.VISIBLE else View.GONE
        updateContinueImages()
        val allRows = if (home) emptyList() else sectionCatalogue.freshRows()
            .filter { section.accepts(it.item) }
            .filter { searchQuery.isBlank() || SourceSearchActivity.matchesTitle(it.item.title, searchQuery) }
        val rows = allRows.filter { row ->
            genreFilterId == null ||
                if (genreFilterId == OTHER_GENRE) posterEnricher.cachedIds(row.item.title, row.item.date).isNullOrEmpty()
                else posterEnricher.cachedIds(row.item.title, row.item.date)?.contains(genreFilterId) == true
        }
        sectionRows = rows
        renderGenreChips(allRows, home)
        resolveRemainingGenres(allRows, home)
        val selectedPosition = rows.indexOfFirst { it.token == state.selectedId }.takeIf { it >= 0 } ?: 0
        state.selectedId = rows.getOrNull(selectedPosition)?.token
        navigation.forEach { (destination, button) -> button.isSelected = destination == section }
        binding.catalogNavDiscover.isSelected = if (binding.catalogRailMovies != null) section == CatalogSection.DISCOVER else !home
        content.catalogFilterAll.isSelected = section == CatalogSection.DISCOVER
        content.catalogNavMovies.isSelected = section == CatalogSection.MOVIES
        content.catalogNavSeries.isSelected = section == CatalogSection.SERIES
        content.catalogHeading.setText(section.titleResource())
        content.catalogEmpty.setText(sectionEmptyText(section, rows))
        categoryBack.isEnabled = section != CatalogSection.HOME
        content.catalogGrid.adapter = M3uCatalogAdapter(
            rows.map { M3uCatalogItem(it.item.title, it.item.playbackUrl.orEmpty(), it.item.poster) },
            lifecycleScope,
            { url -> loadHomeSourceThumbnail(url, false) },
            { index -> if (activeSection == section && renderGeneration == generation) state.selectedId = rows.getOrNull(index)?.token },
            { index ->
                if (activeSection == section && renderGeneration == generation) {
                    rows.getOrNull(index)?.let { row ->
                        state.selectedId = row.token
                        captureSectionState()
                        state.focusTarget = GRID_FOCUS
                        openVerified(row, GRID_FOCUS)
                    }
                }
            },
            itemWidthDp = 132, imageHeightDp = 80,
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
        binding.root.requestLayout()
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
        content.catalogMore.visibility = if (activeSection != CatalogSection.HOME && sectionRows.isNotEmpty() && sectionCatalogue.hasMore()) View.VISIBLE else View.GONE
        content.catalogMore.isEnabled = !moreLoading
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
        if (sectionLoading || moreLoading || activeSection == CatalogSection.HOME || !sectionCatalogue.hasMore() ||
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
        if (binding.root.isInTouchMode) return
        // An empty section has nothing to focus in the grid; its filter row is the only useful target.
        if (empty && activeSection != CatalogSection.HOME) { content.catalogFilterAll.requestFocus(); return }
        when {
            target == DISCOVER_ALL_FOCUS -> content.catalogDiscoverAll.requestFocus()
            target == MORE_FOCUS && content.catalogMore.visibility == View.VISIBLE -> content.catalogMore.requestFocus()
            target.startsWith("real:") || target == FEATURE_FOCUS || target.startsWith(MOVIE_FOCUS) || target.startsWith(SERIES_FOCUS) || target.startsWith(FAVORITES_FOCUS) -> {
                homeFocusPending = true
                tryRestoreHomeFocus()
            }
            target == FAVORITES_ALL_FOCUS -> content.catalogFavoritesAll.requestFocus()
            target == SOURCES_NAV_FOCUS -> binding.catalogNavSources.requestFocus()
            target == SEARCH_FOCUS -> if (activeSection == CatalogSection.HOME) binding.catalogNavSearch.requestFocus() else content.catalogQuery.requestFocus()
            target == MY_LIST_FOCUS -> if (!binding.catalogNavMyList.isInTouchMode) binding.catalogNavMyList.requestFocus()
            target.startsWith(CONTINUE_FOCUS) -> restoreContinueFocus()
            target.startsWith(NAV_FOCUS) -> navigation[CatalogSection.fromKey(target.removePrefix(NAV_FOCUS))]?.requestFocus()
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
        if (activeSection == CatalogSection.HOME) {
            homeScrollPosition = content.catalogHomeScroll.scrollY
            movieRailState = content.catalogMovieRail.layoutManager?.onSaveInstanceState()
            seriesRailState = content.catalogSeriesRail.layoutManager?.onSaveInstanceState()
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
            sourceShelves.focusedToken() != null -> sourceShelves.focusedToken()!!
            sourcesLaunchInProgress || myListLaunchInProgress -> state.focusTarget
            binding.catalogNavSources.hasFocus() -> SOURCES_NAV_FOCUS
            content.catalogFavoritesAll.hasFocus() -> FAVORITES_ALL_FOCUS
            content.catalogDiscoverAll.hasFocus() -> DISCOVER_ALL_FOCUS
            binding.catalogNavMyList.hasFocus() -> MY_LIST_FOCUS
            continueLaunchInProgress -> state.focusTarget
            content.catalogContinueRail.hasFocus() -> CONTINUE_FOCUS + (content.catalogContinueRail.findFocus()?.tag as? String
                ?: state.focusTarget.removePrefix(CONTINUE_FOCUS))
            content.catalogMovieRail.hasFocus() -> {
                val focused = content.catalogMovieRail.findFocus()
                val card = focused?.let { content.catalogMovieRail.findContainingItemView(it) }
                val index = card?.let { content.catalogMovieRail.getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
                sectionCatalogue.freshRows().take(12).getOrNull(index)?.let { MOVIE_FOCUS + it.token } ?: state.focusTarget
            }
            content.catalogSeriesRail.hasFocus() -> SERIES_FOCUS + (content.catalogSeriesRail.findFocus()?.tag as? String).orEmpty()
            content.catalogFavoritesRail.hasFocus() -> FAVORITES_FOCUS + (content.catalogFavoritesRail.findFocus()?.tag as? String).orEmpty()
            content.catalogFeatureDetails.hasFocus() -> FEATURE_FOCUS
            content.catalogQuery.hasFocus() || binding.catalogNavSearch.hasFocus() -> SEARCH_FOCUS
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
        searchQuery = savedInstanceState?.getString("catalog.query").orEmpty()
        homeScrollPosition = savedInstanceState?.getInt("catalog.homeScroll") ?: 0
        movieRailState = savedInstanceState?.let { BundleCompat.getParcelable(it, "catalog.movieRail", Parcelable::class.java) }
        seriesRailState = savedInstanceState?.let { BundleCompat.getParcelable(it, "catalog.seriesRail", Parcelable::class.java) }
        favoritesRailState = savedInstanceState?.let { BundleCompat.getParcelable(it, "catalog.favoritesRail", Parcelable::class.java) }
        val savedSections = savedInstanceState?.getBundle(SECTIONS) ?: return
        sectionStates.forEach { (section, state) ->
            savedSections.getBundle(section.key)?.let { saved ->
                state.selectedId = saved.getString(SELECTED_ID)
                state.layoutState = BundleCompat.getParcelable(saved, GRID_STATE, Parcelable::class.java)
                state.widthDp = saved.getInt(WIDTH)
                state.columns = saved.getInt(COLUMNS)
                state.focusTarget = saved.getString(FOCUS_TARGET) ?: GRID_FOCUS
            }
        }
        val home = sectionStates.getValue(CatalogSection.HOME)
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
        outState.putString("catalog.query", searchQuery)
        outState.putInt("catalog.homeScroll", homeScrollPosition)
        outState.putParcelable("catalog.movieRail", movieRailState)
        outState.putParcelable("catalog.seriesRail", seriesRailState)
        outState.putParcelable("catalog.favoritesRail", favoritesRailState)
        outState.putBoolean(CONTINUE_LAUNCH, continueLaunchInProgress)
        outState.putBoolean(MY_LIST_LAUNCH, myListLaunchInProgress)
        outState.putBoolean("catalog.settingsLaunch", settingsLaunchInProgress)
        outState.putBundle(SECTIONS, Bundle().apply {
            sectionStates.forEach { (section, state) ->
                putBundle(section.key, Bundle().apply {
                    putString(SELECTED_ID, state.selectedId)
                    putParcelable(GRID_STATE, state.layoutState)
                    putInt(WIDTH, state.widthDp)
                    putInt(COLUMNS, state.columns)
                    putString(FOCUS_TARGET, state.focusTarget)
                })
            }
        })
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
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
    }

    private fun CatalogSection.emptyResource() = when (this) {
        CatalogSection.HOME -> R.string.catalog_empty
        CatalogSection.DISCOVER -> R.string.catalog_empty
        CatalogSection.MOVIES -> R.string.catalog_empty_movies
        CatalogSection.SERIES -> R.string.catalog_empty_series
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
        private const val MY_LIST_LAUNCH = "catalog.myListLaunch"
        private const val FEATURE_FOCUS = "feature"
        private const val MOVIE_FOCUS = "movie:"
        private const val SERIES_FOCUS = "series:"
        private const val FAVORITES_FOCUS = "favorites:"
        private const val FAVORITES_ALL_FOCUS = "favoritesAll"
        private const val SOURCES_NAV_FOCUS = "sourcesNav"
        private const val SEARCH_FOCUS = "search"
    }
}
