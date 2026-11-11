package com.yourname.app.ui.archive

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.text.TextUtils
import android.widget.TextView
import com.google.android.material.chip.Chip
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.SourceContentIdentity
import com.yourname.app.data.catalog.SourceRegistryStore
import com.yourname.app.data.playability.CataloguePlayability
import com.yourname.app.ui.catalog.CatalogHomeActivity
import com.yourname.app.ui.SettingsActivity
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveAvailability
import com.yourname.app.data.archive.ArchiveDetails
import com.yourname.app.data.archive.ArchiveDetailsSnapshot
import com.yourname.app.data.archive.ArchiveDetailsSnapshotStore
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.ArchiveProgressStore
import com.yourname.app.data.archive.ArchiveRepository
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.data.archive.ArchiveThumbnailLoader
import com.yourname.app.data.catalog.ContentId
import com.yourname.app.data.tmdb.TmdbMovie
import com.yourname.app.data.tmdb.TmdbRepository
import com.yourname.app.databinding.ActivityArchiveDetailsBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive

open class ArchiveDetailsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityArchiveDetailsBinding
    private val repository = ArchiveRepository()
    private val progressStore by lazy { createProgressStore() }
    private var shownDetails: ArchiveDetails? = null
    private var displayedSnapshot: ArchiveDetailsSnapshot? = null
    private var refreshPending = false
    private val snapshotStore by lazy { ArchiveDetailsSnapshotStore(applicationContext) }
    private var coverIdentifier: String? = null
    private var launchingPlayer = false
    private var request: Job? = null
    private var generation = 0
    private var primaryFocus: OneShotPreDrawListener? = null
    private var inputGeneration = 0
    private var loadInputGeneration = 0
    private var retryAt = 0L
    private var favorite: Boolean? = null
    private var favoriteBusy = false
    private var favoriteRequest: Job? = null
    private var favoriteGeneration = 0
    private var pendingFavorite: Boolean? = null
    private var favoriteWrite: Deferred<Result<Unit>>? = null
    private val thumbnailLoader by lazy { ArchiveThumbnailLoader() }
    private var coverRequest: Job? = null
    private var coverGeneration = 0
    private var horizontalActions = false
    private var initialInfoWidth = 0
    private var summaryExpanded = false
    private var summaryOverflows = false
    private var summaryValue = ""
    private var detailNavigationLaunched = false
    private var settingsOpened = false
    private var sourceEvidenceInvalidated = false
    private var sourceRegistrySeen = false
    private var sourceRegistryStamp: Any? = null
    private val sourceExpiry = Handler(Looper.getMainLooper())
    private val sourcePreferences by lazy { getSharedPreferences("source_registry", MODE_PRIVATE) }
    private val sourceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        sourceEvidenceInvalidated = true
        renderSourceAvailability()
    }
    private val tmdbRepository by lazy { TmdbRepository() }
    private var tmdbRequest: Job? = null
    private var tmdbGeneration = 0
    private var tmdbMovie: TmdbMovie? = null
    private var tmdbSourceId: String? = null
    private var sourceCover: Bitmap? = null
    private var tmdbPoster: Bitmap? = null
    private var tmdbBackdrop: Bitmap? = null
    private var tmdbInterrupted = false
    private val identifier: String get() = intent.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER).orEmpty()
    private val contentId: ContentId? get() = ContentId.archiveFeatureFilm(identifier)

    protected open fun createProgressStore() = ArchiveProgressStore.get(applicationContext)
    protected open suspend fun loadArchiveDetails(): ArchiveDetails = repository.details(identifier)
    protected open suspend fun loadSnapshot(): ArchiveDetailsSnapshot? = snapshotStore.load(identifier)
    protected open suspend fun saveSnapshot(details: ArchiveDetails) = snapshotStore.save(details)
    protected open suspend fun loadCachedCover(id: String): Bitmap? = snapshotStore.loadCover(id)
    protected open suspend fun saveCachedCover(id: String, bitmap: Bitmap) = snapshotStore.saveCover(id, bitmap)
    protected open suspend fun loadFavorite(): Boolean = progressStore.isFavorite(contentId)
    protected open suspend fun loadProgress(): Long = progressStore.load(contentId)
    protected open suspend fun loadCover(identifier: String): Bitmap? = thumbnailLoader.load(identifier)
    protected open suspend fun loadTmdbDetails(details: ArchiveDetails): TmdbMovie? =
        tmdbRepository.movie(details.entry.title, details.entry.date)
    /** Read existing process evidence only: never hydrate or initiate a verification. */
    protected open fun existingSourceProofMillis(details: ArchiveDetails): Long? {
        if (!ArchiveSource.validIdentifier(identifier)) return null
        val identity = SourceContentIdentity.archiveFeatureFilm(identifier) ?: return null
        val item = HomeSourceItem(identifier, details.entry.title, null, null, identity)
        return runCatching {
            SourceRegistryStore(this).enabledSources().filter { it.provider == HomeProvider.ARCHIVE }
                .mapNotNull { CataloguePlayability.coordinator(this).freshness(it, listOf(item)).expiresInMillis }
                .minOrNull()
        }.getOrNull()
    }
    protected open suspend fun loadTmdbImage(url: String): Bitmap? =
        if (Regex("https://image\\.tmdb\\.org/t/p/w500/[A-Za-z0-9_-]{1,180}\\.(jpg|png|webp)").matches(url))
            thumbnailLoader.loadUrl(url, sameOriginOnly = true) else null
    protected open fun setFavorite(desired: Boolean): Deferred<Result<Unit>> =
        progressStore.setFavorite(identifier, desired, displayedSnapshot?.entry?.title ?: shownDetails?.entry?.title)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchiveDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configurePresentation()
        ViewCompat.setAccessibilityHeading(binding.archiveDetailTitle, true)
        binding.archiveDetailSummary.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateSummaryToggle() }
        binding.archiveInfo.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateActionLayout() }
        binding.archiveSummaryToggle.setOnClickListener {
            summaryExpanded = !summaryExpanded
            binding.archiveDetailSummary.maxLines = if (summaryExpanded) Int.MAX_VALUE else 4
            binding.archiveDetailSummary.ellipsize = if (summaryExpanded) null else TextUtils.TruncateAt.END
            updateSummaryToggle()
        }
        binding.archiveMetadata.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateMetadataLayout() }
        retryAt = savedInstanceState?.getLong("retryAt") ?: 0
        launchingPlayer = savedInstanceState?.getBoolean("launchingPlayer", false) ?: false
        binding.archiveBack.setOnClickListener { finish() }
        binding.archiveRetry.setOnClickListener { load() }
        binding.archivePlay.setOnClickListener { launchPlayer(false) }
        binding.archiveStartOver.setOnClickListener { launchPlayer(true) }
        val favoriteVisibility = if (ArchiveSource.validIdentifier(identifier)) View.VISIBLE else View.GONE
        binding.archiveFavorite.visibility = favoriteVisibility
        updateActionSpacing()
        binding.archiveFavoriteStatus.visibility = favoriteVisibility
        binding.archiveFavorite.setOnClickListener { favorite?.let { changeFavorite(!it) } }
        binding.archiveFavoriteRetry.setOnClickListener {
            pendingFavorite?.let { changeFavorite(it) } ?: refreshFavorite()
        }
        binding.archiveBack.requestFocus()
        configureTvNavigation()
        if (!launchingPlayer) load()
    }

    private fun load() {
        cancelPrimaryFocus()
        cancelTmdbWork()
        tmdbInterrupted = false
        tmdbMovie = null; tmdbSourceId = null; tmdbPoster = null; tmdbBackdrop = null
        renderTmdb()
        renderArtwork()
        loadInputGeneration = inputGeneration
        request?.cancel()
        val current = ++generation
        shownDetails = null
        hidePlaybackActions()
        if (displayedSnapshot == null) {
            binding.archiveDetailBody.visibility = View.GONE
            binding.archiveSynopsis.visibility = View.GONE
        }
        binding.archiveProgress.visibility = View.GONE
        refreshPending = false
        refreshPending = true
        binding.archiveProgress.visibility = View.VISIBLE
        binding.archiveStatus.visibility = View.VISIBLE
        binding.archiveStatus.setText(if (displayedSnapshot == null) R.string.archive_loading_details else R.string.archive_saved_details_refreshing)
        binding.archiveRetry.visibility = View.GONE
        request = lifecycleScope.launch {
            try {
                if (displayedSnapshot == null) {
                    val cached = loadSnapshot()
                    if (current != generation) return@launch
                    if (cached != null && cached.entry.identifier == identifier) {
                        showSnapshot(cached)
                        binding.archiveStatus.setText(R.string.archive_saved_details_refreshing)
                    }
                }
                // A restored cooldown blocks network work, not local descriptive information.
                if (SystemClock.elapsedRealtime() < retryAt) {
                    refreshPending = false
                    binding.archiveProgress.visibility = View.GONE
                    showRefreshFailure(getString(R.string.archive_error_rate_limit))
                    binding.archiveRetry.visibility = View.VISIBLE
                    return@launch
                }
                val (details, position) = coroutineScope {
                    val progress = async { loadProgress() }
                    loadArchiveDetails() to progress.await()
                }
                if (current != generation) return@launch
                if (details.entry.identifier != identifier) throw ArchiveFailure(com.yourname.app.data.archive.ArchiveErrorKind.PARSE)
                saveSnapshot(details)
                if (current != generation) return@launch
                refreshPending = false
                showDetails(details, position)
                startTmdbEnrichment(details)
            } catch (failure: ArchiveFailure) {
                if (current != generation) return@launch
                retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 0) * 1000
                refreshPending = false
                binding.archiveProgress.visibility = View.GONE
                showRefreshFailure(archiveError(failure))
                binding.archiveRetry.visibility = View.VISIBLE
            }
        }
    }

    private fun showRefreshFailure(message: String) {
        binding.archiveStatus.visibility = View.VISIBLE
        binding.archiveStatus.text = if (displayedSnapshot == null) message
            else getString(R.string.archive_saved_details_unavailable) + "\n" + message
    }

    private fun configurePresentation() {
        val configuration = resources.configuration
        val density = resources.displayMetrics.density
        if (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION) {
            binding.archiveTvNavigation.root.visibility = View.VISIBLE
            (binding.archiveScene.layoutParams as android.widget.FrameLayout.LayoutParams).apply {
                marginStart = (176 * density).toInt()
            }.also { binding.archiveScene.layoutParams = it }
            binding.archiveDetailsContent.setPadding((24 * density).toInt(), (16 * density).toInt(), (24 * density).toInt(), (24 * density).toInt())
            binding.archiveDetailTitle.textSize = 44f
            binding.archiveInfo.setBackgroundResource(R.drawable.archive_info_scrim)
            for (text in listOf(binding.archiveDetailDate, binding.archiveDetailRuntime, binding.archiveTmdbDirector,
                binding.archiveTmdbCast, binding.archiveWatchTime, binding.archiveDetailLicense, binding.archiveSourceAvailability)) {
                text.setTextColor(Color.rgb(229, 231, 235))
            }
            binding.archiveCover.layoutParams = LinearLayout.LayoutParams((168 * density).toInt(), (252 * density).toInt()).apply { marginEnd = (24 * density).toInt() }
        }
        val television = configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
        val sceneWidth = configuration.screenWidthDp - if (television) 176 else 0
        val coverBesideInfo = sceneWidth >= 600
        if (!coverBesideInfo) {
            binding.archivePresentation.orientation = LinearLayout.VERTICAL
            binding.archiveCover.layoutParams = LinearLayout.LayoutParams((112 * density).toInt(), (168 * density).toInt()).apply { bottomMargin = (16 * density).toInt() }
            binding.archiveInfo.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        if (configuration.fontScale > 1.2f) binding.archiveMetadata.orientation = LinearLayout.VERTICAL
        (binding.archiveDetailRuntime.layoutParams as LinearLayout.LayoutParams).apply {
            marginStart = if (configuration.fontScale > 1.2f) 0 else (16 * density).toInt()
        }.also { binding.archiveDetailRuntime.layoutParams = it }
        val gutter = binding.archiveDetailsContent.paddingLeft / density
        val available = sceneWidth - 2 * gutter - if (coverBesideInfo) (if (television) 192 else 224) else 0
        initialInfoWidth = (available * density).toInt()
        updateActionLayout()
    }

    private fun updateActionLayout() {
        val width = binding.archiveInfo.width.takeIf { it > 0 } ?: initialInfoWidth
        if (width <= 0) return
        val gap = (8 * resources.displayMetrics.density).toInt()
        val buttons = listOf(binding.archivePlay, binding.archiveStartOver, binding.archiveFavorite).filter { it.visibility == View.VISIBLE }
        val needed = (buttons.maxOfOrNull { button ->
            val label = button.paint.measureText(button.text.toString())
            kotlin.math.ceil(label + button.compoundPaddingLeft + button.compoundPaddingRight).toInt().coerceAtLeast(button.minimumWidth)
        } ?: 0) * buttons.size + gap * (buttons.size - 1).coerceAtLeast(0)
        val wide = buttons.isNotEmpty() && needed <= width
        val stacked = !wide && width < 320 * resources.displayMetrics.density * resources.configuration.fontScale
        val secondaryOrientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (horizontalActions == wide && binding.archiveSecondaryActions.orientation == secondaryOrientation &&
            binding.archivePlay.layoutParams.width == (if (wide) 0 else LinearLayout.LayoutParams.MATCH_PARENT)) return
        horizontalActions = wide
        binding.archiveActions.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        binding.archivePlay.layoutParams = LinearLayout.LayoutParams(if (wide) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT, if (wide) 1f else 0f)
        binding.archiveSecondaryActions.layoutParams = LinearLayout.LayoutParams(if (wide) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT, if (wide) 1f else 0f)
        binding.archiveSecondaryActions.orientation = secondaryOrientation
        for (button in listOf(binding.archiveStartOver, binding.archiveFavorite)) {
            button.layoutParams = LinearLayout.LayoutParams(if (stacked) LinearLayout.LayoutParams.MATCH_PARENT else 0,
                LinearLayout.LayoutParams.WRAP_CONTENT, if (stacked) 0f else 1f)
        }
        updateActionSpacing()
    }

    private fun updateActionSpacing() {
        val gap = (8 * resources.displayMetrics.density).toInt()
        val playVisible = binding.archivePlay.visibility == View.VISIBLE
        val restartVisible = binding.archiveStartOver.visibility == View.VISIBLE
        val favoriteVisible = binding.archiveFavorite.visibility == View.VISIBLE
        binding.archiveSecondaryActions.visibility = if (restartVisible || favoriteVisible) View.VISIBLE else View.GONE
        (binding.archiveSecondaryActions.layoutParams as LinearLayout.LayoutParams).apply {
            if (horizontalActions) weight = if (restartVisible && favoriteVisible) 2f else 1f
            topMargin = if (playVisible && !horizontalActions) gap else 0
            marginStart = if (playVisible && horizontalActions) gap else 0
        }.also { binding.archiveSecondaryActions.layoutParams = it }
        (binding.archiveFavorite.layoutParams as LinearLayout.LayoutParams).apply {
            val stacked = binding.archiveSecondaryActions.orientation == LinearLayout.VERTICAL
            marginStart = if (restartVisible && favoriteVisible && !stacked) gap else 0
            topMargin = if (restartVisible && favoriteVisible && stacked) gap else 0
        }.also { binding.archiveFavorite.layoutParams = it }
    }

    private fun showDetails(details: ArchiveDetails, position: Long) {
        shownDetails = details
        binding.archiveProgress.visibility = View.GONE
        showSnapshot(ArchiveDetailsSnapshot.from(details))
        val available = details.availability == ArchiveAvailability.AVAILABLE
        binding.archivePlay.visibility = if (available) View.VISIBLE else View.GONE
        binding.archivePlay.setText(if (position > 0) R.string.archive_resume else R.string.archive_play)
        binding.archivePlay.isEnabled = available && !launchingPlayer
        binding.archiveStartOver.visibility = if (available && position > 0) View.VISIBLE else View.GONE
        binding.archiveStartOver.isEnabled = available && position > 0 && !launchingPlayer
        binding.archiveRetry.visibility = if (available) View.GONE else View.VISIBLE
        binding.archiveStatus.visibility = if (available) View.GONE else View.VISIBLE
        binding.archiveStatus.setText(when (details.availability) {
            ArchiveAvailability.AVAILABLE -> R.string.archive_mp4_available
            ArchiveAvailability.NO_MP4 -> R.string.archive_no_mp4
            ArchiveAvailability.RESTRICTED -> R.string.archive_restricted
            ArchiveAvailability.OUTSIDE_COLLECTION -> R.string.archive_outside_collection
        })
        renderWatchProgress(details, position)
        updateActionSpacing()
        updateActionLayout()
        renderSourceAvailability()
        schedulePrimaryFocus()
    }

    private fun cancelPrimaryFocus() {
        primaryFocus?.removeListener()
        primaryFocus = null
    }

    private fun schedulePrimaryFocus() {
        cancelPrimaryFocus()
        val current = generation
        val input = loadInputGeneration
        // Visibility and enabled state must be settled before the first layout can accept focus.
        primaryFocus = binding.archivePlay.doOnPreDraw {
            primaryFocus = null
            val holder = window.decorView.findFocus()
            if (current == generation && input == inputGeneration &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && binding.root.isAttachedToWindow &&
                shownDetails?.availability == ArchiveAvailability.AVAILABLE && !launchingPlayer &&
                binding.archivePlay.isShown && binding.archivePlay.isEnabled && !binding.root.isInTouchMode &&
                (holder == null || holder === binding.archiveBack)) {
                binding.archivePlay.requestFocus()
            }
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        inputGeneration++
        cancelPrimaryFocus()
    }

    private fun showSnapshot(details: ArchiveDetailsSnapshot) {
        displayedSnapshot = details
        binding.archiveDetailBody.visibility = View.VISIBLE
        binding.archiveDetailTitle.text = details.entry.title
        binding.archiveDetailDate.text = details.entry.date.orEmpty()
        binding.archiveDetailDate.visibility = if (details.entry.date.isNullOrBlank()) View.GONE else View.VISIBLE
        binding.archiveDetailRuntime.text = details.runtime?.takeIf { it.isNotBlank() }?.let { getString(R.string.archive_runtime, it) }.orEmpty()
        binding.archiveDetailRuntime.visibility = if (details.runtime.isNullOrBlank()) View.GONE else View.VISIBLE
        binding.archiveMetadata.visibility = if (details.entry.date.isNullOrBlank() && details.runtime.isNullOrBlank()) View.GONE else View.VISIBLE
        updateMetadataLayout()
        binding.archiveSynopsis.visibility = if (details.summary.isNullOrBlank()) View.GONE else View.VISIBLE
        binding.archiveDetailLicense.text = details.license?.let { getString(R.string.archive_license, it) }.orEmpty()
        binding.archiveDetailLicense.visibility = if (details.license.isNullOrBlank()) View.GONE else View.VISIBLE
        renderTmdb()
    }

    private fun updateMetadataLayout() {
        val metadata = binding.archiveMetadata
        val width = metadata.width.takeIf { it > 0 } ?: initialInfoWidth
        if (width <= 0) return
        val date = binding.archiveDetailDate
        val runtime = binding.archiveDetailRuntime
        val hasDate = date.visibility == View.VISIBLE
        val hasRuntime = runtime.visibility == View.VISIBLE
        val density = resources.displayMetrics.density
        val needed = (if (hasDate) date.paint.measureText(date.text.toString()) else 0f) +
            (if (hasRuntime) runtime.paint.measureText(runtime.text.toString()) else 0f) +
            (if (hasDate && hasRuntime) 16 * density else 0f)
        val stack = resources.configuration.fontScale > 1.2f || needed > width
        metadata.orientation = if (stack) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val start = if (hasDate && !stack) (16 * density).toInt() else 0
        val top = if (hasDate && stack) (8 * density).toInt() else 0
        val params = runtime.layoutParams as LinearLayout.LayoutParams
        if (params.marginStart != start || params.topMargin != top) {
            params.marginStart = start
            params.topMargin = top
            params.resolveLayoutDirection(ViewCompat.getLayoutDirection(metadata))
            runtime.layoutParams = params
        }
    }

    private fun updateSummaryToggle() {
        val layout = binding.archiveDetailSummary.layout
        val overflow = binding.archiveSynopsis.visibility == View.VISIBLE && layout != null &&
            layout.lineCount > 0 && layout.getEllipsisCount(layout.lineCount - 1) > 0
        // During collapse the layout still describes expanded text; keep the focused control until re-layout.
        if (!summaryExpanded && !binding.archiveDetailSummary.isLayoutRequested) summaryOverflows = overflow
        binding.archiveSummaryToggle.visibility = if (summaryExpanded || summaryOverflows) View.VISIBLE else View.GONE
        binding.archiveSummaryToggle.setText(if (summaryExpanded) R.string.archive_summary_collapse else R.string.archive_summary_expand)
        binding.archiveMoreDetails.visibility = if (binding.archiveDetailLicense.visibility == View.VISIBLE ||
            binding.archiveTmdbPeople.visibility == View.VISIBLE) View.VISIBLE else View.GONE
    }

    private fun setSummary(value: String) {
        if (value != summaryValue) {
            summaryValue = value; summaryExpanded = false; summaryOverflows = false
            binding.archiveDetailSummary.maxLines = 4
            binding.archiveDetailSummary.ellipsize = TextUtils.TruncateAt.END
            binding.archiveDetailSummary.text = value
        }
        binding.archiveSynopsis.visibility = if (value.isBlank()) View.GONE else View.VISIBLE
        updateSummaryToggle()
        binding.archiveDetailSummary.doOnPreDraw { updateSummaryToggle() }
    }

    /** Shows the sources that carried this title in the current session; second tap hides them again. */
    private fun toggleSources(title: String) {
        val list = binding.archiveSourcesList
        if (list.visibility == View.VISIBLE) { list.visibility = View.GONE; return }
        val sources = com.yourname.app.data.catalog.SourceIndex.sources(title)
        list.text = if (sources.isEmpty()) getString(R.string.archive_source_unknown)
            else sources.joinToString("\n")
        list.visibility = View.VISIBLE
    }
    private fun renderSourceAvailability() {
        sourceExpiry.removeCallbacksAndMessages(null)
        val details = shownDetails
        val available = details?.availability == ArchiveAvailability.AVAILABLE && !refreshPending
        binding.archiveSourceAvailability.visibility = if (available) View.VISIBLE else View.GONE
        if (!available) return
        val remaining = if (sourceEvidenceInvalidated) null else existingSourceProofMillis(details!!)?.takeIf { it > 0 }
        binding.archiveSourceAvailability.setText(if (remaining != null) R.string.archive_source_verified else R.string.archive_source_found)
        // The row stays a single honest sentence; the source names live in the list it toggles open.
        binding.archiveSourcesList.visibility = View.GONE
        binding.archiveSourceAvailability.setOnClickListener { toggleSources(details!!.entry.title) }
        binding.archiveSourceAvailability.nextFocusDownId = R.id.archivePlay
        binding.archiveSourceAvailability.setCompoundDrawablesRelativeWithIntrinsicBounds(if (remaining != null) R.drawable.source_verified else R.drawable.action_play, 0, 0, 0)
        if (remaining != null && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
            sourceExpiry.postDelayed({ renderSourceAvailability() }, remaining)
    }

    private fun configureTvNavigation() {
        val rail = binding.archiveTvNavigation
        rail.detailsNavMovies.isSelected = true
        for ((button, destination) in listOf(rail.detailsNavHome to "home", rail.detailsNavDiscover to "discover",
            rail.detailsNavMovies to "movies", rail.detailsNavSeries to "series", rail.detailsNavMyList to "mylist",
            rail.detailsNavSources to "sources", rail.detailsNavSearch to "search")) {
            button.setOnClickListener {
                if (!detailNavigationLaunched) {
                    detailNavigationLaunched = true
                    startActivity(CatalogHomeActivity.destinationIntent(this, destination))
                    finish()
                }
            }
        }
        rail.detailsSettings.setOnClickListener {
            if (!settingsOpened) { settingsOpened = true; startActivity(Intent(this, SettingsActivity::class.java)) }
        }
    }

    private fun renderWatchProgress(details: ArchiveDetails, position: Long) {
        // Match ArchiveRepository.resolvePlayback's first-file choice; never parse free-text runtime.
        val seconds = details.videos.firstOrNull()?.lengthSeconds
        val duration = seconds?.takeIf { it.isFinite() && it > 0 && it < Long.MAX_VALUE.toDouble() / 1000 }
            ?.let { (it * 1000).toLong() } ?: 0L
        if (details.availability != ArchiveAvailability.AVAILABLE || duration <= 0 || position <= 0) {
            binding.archiveWatchProgressGroup.visibility = View.GONE
            return
        }
        val watched = position.coerceAtMost(duration)
        binding.archiveWatchProgress.progress = ((watched.toDouble() / duration) * 1000).toInt().coerceIn(0, 1000)
        binding.archiveWatchTime.text = getString(R.string.archive_watched_time,
            android.text.format.DateUtils.formatElapsedTime(watched / 1000), android.text.format.DateUtils.formatElapsedTime(duration / 1000))
        binding.archiveWatchProgressGroup.visibility = View.VISIBLE
    }

    private fun hidePlaybackActions() {
        binding.archiveSourceAvailability.visibility = View.GONE
        if (binding.archivePlay.hasFocus() || binding.archiveStartOver.hasFocus()) binding.archiveBack.requestFocus()
        binding.archivePlay.visibility = View.GONE
        binding.archiveStartOver.visibility = View.GONE
        binding.archivePlay.isEnabled = false
        binding.archiveStartOver.isEnabled = false
        binding.archiveWatchProgressGroup.visibility = View.GONE
        updateActionSpacing()
    }

    private fun launchPlayer(startOver: Boolean) {
        val action = if (startOver) binding.archiveStartOver else binding.archivePlay
        if (launchingPlayer || action.visibility != View.VISIBLE || !action.isEnabled) return
        launchingPlayer = true
        binding.archivePlay.isEnabled = false
        binding.archiveStartOver.isEnabled = false
        startActivity(ArchivePlayerActivity.intent(this, identifier, startOver, acceptedTmdb()?.id))
    }

    private fun refreshProgress() {
        val details = shownDetails ?: return
        cancelTmdbWork(restartInterrupted = true)
        cancelPrimaryFocus()
        loadInputGeneration = inputGeneration
        request?.cancel()
        val current = ++generation
        hidePlaybackActions()
        request = lifecycleScope.launch {
            val position = loadProgress()
            if (current == generation) {
                showDetails(details, position)
                if (tmdbInterrupted) startTmdbEnrichment(details)
            }
        }
    }

    private fun renderFavorite() {
        binding.archiveFavorite.setText(if (favorite == true) R.string.archive_favorite_remove else R.string.archive_favorite_add)
        binding.archiveFavorite.isSelected = favorite == true
        binding.archiveFavorite.setIconResource(if (favorite == true) R.drawable.action_bookmark_saved else R.drawable.action_bookmark)
        binding.archiveFavorite.isEnabled = favorite != null && !favoriteBusy
        updateActionLayout()
    }

    private fun refreshFavorite() {
        if (!ArchiveSource.validIdentifier(identifier)) return
        runFavoriteRequest {
            favoriteWrite?.let { pending ->
                pending.await().getOrThrow()
                favoriteWrite = null
            }
            val saved = loadFavorite()
            pendingFavorite = null
            saved
        }
    }

    private fun changeFavorite(desired: Boolean) {
        if (favoriteBusy || !ArchiveSource.validIdentifier(identifier)) return
        pendingFavorite = desired
        favoriteWrite = setFavorite(desired)
        runFavoriteRequest(showConfirmation = true) {
            favoriteWrite!!.await().getOrThrow()
            favoriteWrite = null
            pendingFavorite = null
            desired
        }
    }

    private fun runFavoriteRequest(showConfirmation: Boolean = false, operation: suspend () -> Boolean) {
        favoriteRequest?.cancel()
        val current = ++favoriteGeneration
        favoriteBusy = true
        renderFavorite()
        binding.archiveFavoriteStatus.visibility = View.VISIBLE
        binding.archiveFavoriteStatus.setText(R.string.archive_favorite_loading)
        binding.archiveFavoriteRetry.visibility = View.GONE
        favoriteRequest = lifecycleScope.launch {
            try {
                val saved = operation()
                if (current != favoriteGeneration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                favorite = saved
                favoriteBusy = false
                renderFavorite()
                binding.archiveFavoriteStatus.setText(if (saved) R.string.archive_favorite_saved else R.string.archive_favorite_not_saved)
                binding.archiveFavoriteStatus.visibility = if (showConfirmation) View.VISIBLE else View.GONE
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (current != favoriteGeneration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                favoriteWrite = null
                favoriteBusy = false
                renderFavorite()
                binding.archiveFavoriteStatus.visibility = View.VISIBLE
                binding.archiveFavoriteStatus.setText(R.string.archive_favorite_error)
                binding.archiveFavoriteRetry.visibility = View.VISIBLE
            }
        }
    }

    override fun onStop() {
        sourceExpiry.removeCallbacksAndMessages(null)
        sourcePreferences.unregisterOnSharedPreferenceChangeListener(sourceListener)
        cancelTmdbWork(restartInterrupted = true)
        cancelPrimaryFocus()
        generation++
        request?.cancel()
        coverGeneration++
        coverRequest?.cancel()
        favoriteGeneration++
        favoriteRequest?.cancel()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("retryAt", retryAt)
        outState.putBoolean("launchingPlayer", launchingPlayer)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        refreshFavorite()
        renderSourceAvailability()
        if (settingsOpened) { settingsOpened = false; if (!binding.root.isInTouchMode) binding.archiveTvNavigation.detailsSettings.requestFocus() }
        if (launchingPlayer) {
            launchingPlayer = false
            if (shownDetails == null) load() else refreshProgress()
        } else if (tmdbInterrupted) shownDetails?.let { startTmdbEnrichment(it) }
    }

    override fun onStart() {
        super.onStart()
        val stamp = sourcePreferences.all[SourceRegistryStore.DOCUMENT]
        if (sourceRegistrySeen && stamp != sourceRegistryStamp) sourceEvidenceInvalidated = true
        sourceRegistrySeen = true; sourceRegistryStamp = stamp
        sourcePreferences.registerOnSharedPreferenceChangeListener(sourceListener)
        if (refreshPending && request?.isCancelled == true) load()
        val current = ++coverGeneration
        coverRequest?.cancel()
        val id = identifier
        if (coverIdentifier != id) {
            sourceCover = null
            renderArtwork()
        }
        if (!ArchiveSource.validIdentifier(id)) return
        coverRequest = lifecycleScope.launch {
            if (coverIdentifier != id) {
                val cached = loadCachedCover(id)
                if (!isActive || current != coverGeneration || id != identifier) return@launch
                if (cached != null) {
                    showCover(cached)
                    coverIdentifier = id
                }
            }
            val bitmap = try { loadCover(id) } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { null }
            // onStart can return a cached image before Lifecycle publishes STARTED; onStop invalidates this generation.
            if (isActive && current == coverGeneration && id == identifier && bitmap != null) {
                saveCachedCover(id, bitmap)
                if (!isActive || current != coverGeneration || id != identifier) return@launch
                showCover(bitmap)
                coverIdentifier = id
            }
        }
    }

    private fun showCover(bitmap: Bitmap) {
        sourceCover = bitmap
        renderArtwork()
    }

    private fun cancelTmdbWork(restartInterrupted: Boolean = false) {
        if (restartInterrupted && tmdbRequest?.isActive == true) tmdbInterrupted = true
        tmdbGeneration++; tmdbRequest?.cancel(); tmdbRequest = null
    }

    private fun startTmdbEnrichment(details: ArchiveDetails) {
        cancelTmdbWork()
        tmdbInterrupted = false
        val version = tmdbGeneration
        val sourceVersion = generation
        val sourceId = identifier
        fun current() = version == tmdbGeneration && sourceVersion == generation && identifier == sourceId &&
            shownDetails === details && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        tmdbRequest = lifecycleScope.launch {
            try {
                val movie = acceptedTmdb() ?: loadTmdbDetails(details) ?: return@launch
                if (!isActive || !current() || !movie.matches(details.entry.title, details.entry.date)) return@launch
                tmdbMovie = movie; tmdbSourceId = sourceId
                renderTmdb()
                movie.posterUrl?.takeIf { tmdbPoster == null }?.let { url ->
                    val bitmap = loadTmdbImage(url)
                    if (!isActive || !current()) return@launch
                    tmdbPoster = bitmap; renderArtwork()
                }
                movie.backdropUrl?.takeIf { tmdbBackdrop == null }?.let { url ->
                    val bitmap = loadTmdbImage(url)
                    if (!isActive || !current()) return@launch
                    tmdbBackdrop = bitmap; renderArtwork()
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Optional enrichment never changes source status or playback eligibility. */ }
        }
    }

    private fun acceptedTmdb(): TmdbMovie? = tmdbMovie?.takeIf { movie ->
        tmdbSourceId == identifier && displayedSnapshot?.entry?.let { it.identifier == identifier && movie.matches(it.title, it.date) } == true
    }

    private fun renderTmdb() {
        val movie = acceptedTmdb()
        binding.archiveTmdbRating.visibility = if (movie?.rating != null && movie.voteCount > 0) View.VISIBLE else View.GONE
        binding.archiveTmdbRating.text = movie?.rating?.let { getString(R.string.tmdb_rating, it, movie.voteCount) }.orEmpty()
        binding.archiveTmdbGenres.removeAllViews()
        movie?.genres?.forEach { genre ->
            binding.archiveTmdbGenres.addView(Chip(this).apply {
                text = genre; isCheckable = false; isClickable = false; isFocusable = false
                setEnsureMinTouchTargetSize(false)
                setTextColor(Color.WHITE)
                chipBackgroundColor = ColorStateList.valueOf(Color.parseColor("#D9272C38"))
                chipStrokeColor = ColorStateList.valueOf(Color.parseColor("#778A93A3"))
                chipStrokeWidth = resources.displayMetrics.density
                chipCornerRadius = 16 * resources.displayMetrics.density
                maxWidth = (binding.archiveInfo.width.takeIf { it > 0 } ?: initialInfoWidth).coerceAtLeast(48)
            })
        }
        binding.archiveTmdbGenres.visibility = if (movie?.genres?.isNotEmpty() == true) View.VISIBLE else View.GONE
        binding.archiveTmdbMetadata.visibility = if (binding.archiveTmdbRating.visibility == View.VISIBLE || binding.archiveTmdbGenres.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        binding.archiveTmdbCast.text = movie?.cast?.takeIf { it.isNotEmpty() }?.let { getString(R.string.tmdb_cast, it.joinToString(", ")) }.orEmpty()
        binding.archiveTmdbDirector.text = movie?.directors?.takeIf { it.isNotEmpty() }?.let { getString(R.string.tmdb_director, it.joinToString(", ")) }.orEmpty()
        binding.archiveTmdbCast.visibility = if (binding.archiveTmdbCast.text.isNotEmpty()) View.VISIBLE else View.GONE
        binding.archiveTmdbDirector.visibility = if (binding.archiveTmdbDirector.text.isNotEmpty()) View.VISIBLE else View.GONE
        binding.archiveTmdbPeople.visibility = if (binding.archiveTmdbCast.visibility == View.VISIBLE ||
            binding.archiveTmdbDirector.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        val summary = movie?.overview?.takeIf { it.isNotBlank() } ?: displayedSnapshot?.summary.orEmpty()
        setSummary(summary)
    }

    private fun renderArtwork() {
        val accepted = acceptedTmdb() != null
        val poster = (if (accepted) tmdbPoster else null) ?: sourceCover
        val backdrop = (if (accepted) tmdbBackdrop ?: tmdbPoster else null) ?: sourceCover
        if (poster == null) binding.archiveCover.setImageResource(R.drawable.catalog_movie_art) else binding.archiveCover.setImageBitmap(poster)
        binding.archiveBackdrop.setImageBitmap(backdrop)
        binding.archiveBackdrop.visibility = if (backdrop == null) View.GONE else View.VISIBLE
    }

    override fun onDestroy() {
        generation++
        request?.cancel()
        super.onDestroy()
    }

    companion object {
        fun intent(context: Context, identifier: String) = Intent(context, ArchiveDetailsActivity::class.java)
            .putExtra(EXTRA_ARCHIVE_IDENTIFIER, identifier)
    }
}
