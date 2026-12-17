package com.beswatch.app.ui.tmdb

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.text.TextUtils
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import androidx.appcompat.app.AlertDialog
import com.beswatch.app.BuildConfig
import com.beswatch.app.R
import com.beswatch.app.data.discovery.ArchiveDiscoveryCandidate
import com.beswatch.app.data.discovery.ArchiveDiscoveryMovie
import com.beswatch.app.data.discovery.ArchiveDiscoveryResult
import com.beswatch.app.data.discovery.ArchiveDiscoveryState
import com.beswatch.app.data.discovery.ArchiveMatchBand
import com.beswatch.app.data.discovery.ArchiveMovieDiscovery
import com.beswatch.app.data.discovery.FilmDiscoveryService
import com.beswatch.app.data.web.SiteSourceStore
import com.beswatch.app.data.web.FilmSource
import com.beswatch.app.data.web.FilmSourceContract
import com.beswatch.app.data.web.FilmSourceOrigin
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.WebProviders
import com.beswatch.app.ui.web.WebPlaybackActivity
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
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackCandidateProvider
import com.beswatch.app.data.playback.PlaybackCandidateProviders
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackState
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.stremio.StremioPlaybackSupport
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import com.beswatch.app.data.tmdb.TmdbCatalogException
import com.beswatch.app.data.tmdb.TmdbCatalogRepository
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.data.web.VerifiedWebPage
import com.beswatch.app.data.web.WebPageCatalog
import com.beswatch.app.databinding.ActivityTmdbMovieDetailsBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.net.InetAddress

/**
 * TMDb-native film details. Metadata is deliberately independent from Archive/source identity;
 * Play stays disabled until Phase 3.2/3.3 source integration.
 */
open class TmdbMovieDetailsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTmdbMovieDetailsBinding
    private val repository by lazy { createRepository() }
    private val library by lazy { createLibraryStore() }
    private val imageLoader by lazy { ArchiveThumbnailLoader() }

    private var request: Job? = null
    private var generation = 0
    private var movie: TmdbMovie? = null
    private var favorite = false
    private var savingFavorite = false
    private var summaryExpanded = false
    private var summaryOverflows = false
    private var movieProgressMs = 0L
    private var pendingStartPositionMs = 0L
    private var playbackAvailable = false
    private var movieRuntimeMinutes: Int? = null
    private var discoveryJob: Job? = null
    private var discoveryGeneration = 0
    private var discoverySources: List<WebDiscoverySource> = emptyList()
    private val discoveryResults = LinkedHashMap<String, WebDiscoveryResult>()
    private var archiveJob: Job? = null
    private var archiveGeneration = 0
    private var archiveAmbiguous = false
    private val archiveDiscovery by lazy { createArchiveMovieDiscovery() }
    private var playbackCandidate: PlaybackCandidate? = null
    private val isTelevision: Boolean
        get() = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION
    private val playbackResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val confirmed = result.data?.getStringExtra(ArchivePlayerActivity.RESULT_PLAYBACK_STATE) ==
            PlaybackState.PLAYBACK_CONFIRMED.name
        binding.tmdbDetailsPlayNote.text = if (confirmed) {
            getString(R.string.tmdb_playback_confirmed)
        } else {
            getString(R.string.tmdb_playback_failed)
        }
        binding.tmdbDetailsPlayNote.isVisible = true
    }
    private val sourceManageResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        movie?.let { applyDynamicSourceState(it) }
    }
    private val sourceSelectionResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = result.data?.getStringExtra(FilmSourceContract.RESULT_SOURCE_ID)
        val selected = id?.let { FilmSourceStore(this).findById(it) }
        if (selected != null) {
            openFilmSource(selected, allowUnconfirmed = isTelevision)
        } else {
            movie?.let { applyDynamicSourceState(it) }
        }
    }

    private val movieId: Int get() = intent.getIntExtra(EXTRA_TMDB_ID, 0)

    protected open fun createRepository(): TmdbCatalogRepository = TmdbCatalogRepository()
    protected open fun createLibraryStore(): TmdbLibraryStore = TmdbLibraryStore(this)
    protected open suspend fun loadMovie(id: Int): TmdbMovie = repository.movie(id)
    protected open suspend fun loadFavorite(id: Int): Boolean = library.isFavorite(id)
    protected open suspend fun loadMovieProgress(id: Int): Long = library.loadMovieProgress(id)
    protected open suspend fun saveFavorite(
        id: Int,
        title: String,
        posterUrl: String?,
        favorite: Boolean,
    ): Result<Unit> = library.setFavorite(id, title, posterUrl, favorite)
    protected open suspend fun loadImage(url: String): Bitmap? =
        imageLoader.loadUrl(url, sameOriginOnly = true)

    /** No production site adapter is authorized yet; tests may inject fixture adapters. */
    protected open fun createDiscoveryAdapters(): List<WebDiscoveryAdapter> = emptyList()

    /** Archive discovery is independent from Web discovery; tests may inject a fixture source. */
    protected open fun createArchiveMovieDiscovery(): ArchiveMovieDiscovery =
        ArchiveMovieDiscovery(enabled = { archiveSourceEnabled() })

    protected open fun archiveSourceEnabled(): Boolean = runCatching {
        SourceRegistryStore(this).read().any {
            it.enabled && it.source.provider == HomeProvider.ARCHIVE
        }
    }.getOrDefault(false)

    protected open fun archiveDiscoveryMovie(value: TmdbMovie): ArchiveDiscoveryMovie =
        ArchiveDiscoveryMovie(
            tmdbId = value.id,
            title = value.title,
            originalTitle = value.originalTitle,
            year = value.year.toIntOrNull()?.takeIf { it in 1000..9999 },
        )

    /** Production is null; tests may inject an authorized fixture provider. */
    protected open fun createPlaybackCandidateProvider(): PlaybackCandidateProvider? =
        PlaybackCandidateProviders.production()

    /**
     * Exact TMDb id + title/original title + year must match a reviewed page entry. Main resources
     * contain no entries; the debug overlay supplies the verified page list.
     */
    protected open fun verifiedWebPage(movie: TmdbMovie): VerifiedWebPage? =
        WebPageCatalog.find(resources, movie)

    protected open fun openDirectWebPlayback(page: VerifiedWebPage, startPositionMs: Long = 0L) {
        if (verifiedWebPage(movie ?: return) == null) return
        val intent = Intent(this, WebPlaybackActivity::class.java)
            .putExtra(WebPlaybackActivity.EXTRA_TMDB_ID, page.tmdbId)
            .putExtra(WebPlaybackActivity.EXTRA_URL, page.pageUrl)
            .putExtra(WebPlaybackActivity.EXTRA_PLAYER_ONLY, true)
            .putExtra(WebPlaybackActivity.EXTRA_START_POSITION_MS, startPositionMs.coerceAtLeast(0))
            .putExtra(WebPlaybackActivity.EXTRA_TITLE, movie?.title.orEmpty())
            .putExtra(WebPlaybackActivity.EXTRA_POSTER, movie?.posterUrl.orEmpty())
        startActivity(intent)
    }

    /** TV may try a discovered match without a separate manual confirmation; mobile keeps the gate. */
    private fun handleDynamicPlay(startPositionMs: Long = 0L): Boolean {
        val value = movie ?: return false
        pendingStartPositionMs = startPositionMs.coerceAtLeast(0)
        val sources = FilmSourceStore(this).forMovie(value.id)
        if (sources.isEmpty()) return false
        val playable = sources.filter(::playableSource)
        if (playable.isEmpty()) {
            binding.tmdbDetailsPlayNote.setText(R.string.tmdb_sources_pending)
            binding.tmdbDetailsPlayNote.isVisible = true
            return true
        }
        if (playable.size > 1) {
            if (isTelevision) {
                showTvSourcePicker(playable, pendingStartPositionMs)
            } else {
                showProductionSourcePicker(playable)
            }
        } else {
            openFilmSource(
                playable.single(),
                allowUnconfirmed = isTelevision,
                startPositionMs = pendingStartPositionMs,
            )
        }
        return true
    }

    private fun playableSource(source: FilmSource): Boolean {
        if (!source.filmMatchVerified) return false
        if (isTelevision) {
            if (!tvProviderEligible(source)) return false
            return tvSourceUsable(source)
        }
        return source.playbackUserConfirmed
    }

    /** MANUAL rows stay available; DISCOVERED rows follow their general site's enabled state. */
    private fun tvProviderEligible(source: FilmSource): Boolean =
        source.origin != FilmSourceOrigin.DISCOVERED ||
            SiteSourceStore(this).allowsDiscoveredProvider(source.providerId)

    private fun tvSourceUsable(source: FilmSource): Boolean {
        if (!source.filmMatchVerified) return false
        val profile = WebProviders.byId(source.providerId) ?: return false
        if (profile.sanitizePageUrl(source.pageUrl) == null) return false
        return profile.playbackStrategies.any {
            it == com.beswatch.app.data.web.PlaybackStrategy.WEBVIEW_EMBED
        }
    }

    private fun tvSourcesFor(value: TmdbMovie): List<FilmSource> =
        FilmSourceStore(this).forMovie(value.id)
            .filter(::playableSource)
            .sortedWith(
                compareByDescending<FilmSource> { it.playbackUserConfirmed }
                    .thenByDescending { it.playbackTechnicallyConfirmed }
                    .thenBy { it.providerName },
            )

    private fun showTvSourcePicker(sources: List<FilmSource>, startPositionMs: Long) {
        val value = movie ?: return
        TvSourcePickerDialog(
            context = this,
            movieTitle = value.title,
            movieYear = value.year,
            sources = sources,
            onWatch = { source ->
                openFilmSource(
                    source,
                    allowUnconfirmed = true,
                    startPositionMs = startPositionMs,
                )
            },
            onRetry = { discoverFilmSources() },
            onDismissAction = { restoreDiscoveryFocus() },
        ).show()
    }

    private fun restoreDiscoveryFocus() {
        if (isFinishing || isDestroyed) return
        binding.tmdbDetailsDiscoverSources.postDelayed({
            if (!isFinishing && !isDestroyed) {
                binding.tmdbDetailsDiscoverSources.requestFocusFromTouch()
            }
        }, 180L)
    }

    private fun showProductionSourcePicker(sources: List<FilmSource>) {
        val labels = sources.map { it.providerName }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.tmdb_sources_select_title)
            .setItems(labels) { _, which -> openFilmSource(sources[which]) }
            .setNegativeButton(R.string.archive_back, null)
            .show()
    }

    private fun applyDynamicSourceState(value: TmdbMovie): Boolean {
        val sources = FilmSourceStore(this).forMovie(value.id)
        if (sources.isEmpty()) {
            if (verifiedWebPage(value) == null) {
                playbackAvailable = false
                applyActionState()
                binding.tmdbDetailsPlayNote.setText(R.string.tmdb_play_unavailable_note)
                binding.tmdbDetailsPlayNote.isVisible = true
            }
            return false
        }
        val playable = sources.count(::playableSource)
        playbackAvailable = playable > 0
        applyActionState()
        binding.tmdbDetailsPlayNote.setText(
            if (playable == 0) {
                R.string.tmdb_sources_pending
            } else if (playable > 1) {
                R.string.tmdb_sources_multiple
            } else {
                R.string.tmdb_movie_play_ready
            },
        )
        binding.tmdbDetailsPlayNote.isVisible = true
        return true
    }

    private fun openFilmSource(
        source: FilmSource,
        allowUnconfirmed: Boolean = false,
        startPositionMs: Long = pendingStartPositionMs,
    ) {
        // Re-read the stored row so a deleted or edited source can never be launched from a stale card.
        val stored = FilmSourceStore(this).findById(source.id) ?: return
        if (stored.tmdbId != source.tmdbId ||
            stored.providerId != source.providerId ||
            stored.pageUrl != source.pageUrl ||
            !stored.filmMatchVerified
        ) {
            return
        }
        if (!stored.playbackUserConfirmed && !(allowUnconfirmed && isTelevision)) return
        if (isTelevision && !tvProviderEligible(stored)) return
        if (!tvSourceUsable(stored)) return
        val profile = WebProviders.byId(stored.providerId) ?: return
        val url = profile.sanitizePageUrl(stored.pageUrl) ?: return
        val intent = Intent(this, WebPlaybackActivity::class.java)
            .putExtra(WebPlaybackActivity.EXTRA_SOURCE_ID, stored.id)
            .putExtra(WebPlaybackActivity.EXTRA_PROVIDER_ID, stored.providerId)
            .putExtra(WebPlaybackActivity.EXTRA_TMDB_ID, stored.tmdbId)
            .putExtra(WebPlaybackActivity.EXTRA_URL, url)
            .putExtra(WebPlaybackActivity.EXTRA_PLAYER_ONLY, true)
            .putExtra(WebPlaybackActivity.EXTRA_START_POSITION_MS, startPositionMs.coerceAtLeast(0))
            .putExtra(WebPlaybackActivity.EXTRA_TITLE, movie?.title.orEmpty())
            .putExtra(WebPlaybackActivity.EXTRA_POSTER, movie?.posterUrl.orEmpty())
        if (allowUnconfirmed) {
            intent.putExtra(WebPlaybackActivity.EXTRA_ALLOW_UNCONFIRMED, true)
        }
        startActivity(intent)
    }

    private fun manageFilmSources() {
        val value = movie ?: return
        if (!BuildConfig.DEBUG) return
        val intent = Intent(FilmSourceContract.ACTION_MANAGE)
            .setPackage(packageName)
            .putExtra(FilmSourceContract.EXTRA_TMDB_ID, value.id)
            .putExtra(FilmSourceContract.EXTRA_TITLE, value.title)
            .putExtra(FilmSourceContract.EXTRA_ORIGINAL_TITLE, value.originalTitle)
            .putExtra(FilmSourceContract.EXTRA_YEAR, value.year)
            .putExtra(FilmSourceContract.EXTRA_MODE, FilmSourceContract.MODE_MANAGE)
        if (intent.resolveActivity(packageManager) != null) sourceManageResult.launch(intent)
    }

    private fun launchSourceSelector(value: TmdbMovie) {
        val intent = Intent(FilmSourceContract.ACTION_SELECT)
            .setPackage(packageName)
            .putExtra(FilmSourceContract.EXTRA_TMDB_ID, value.id)
            .putExtra(FilmSourceContract.EXTRA_TITLE, value.title)
            .putExtra(FilmSourceContract.EXTRA_ORIGINAL_TITLE, value.originalTitle)
            .putExtra(FilmSourceContract.EXTRA_YEAR, value.year)
            .putExtra(FilmSourceContract.EXTRA_MODE, FilmSourceContract.MODE_SELECT)
        if (intent.resolveActivity(packageManager) != null) sourceSelectionResult.launch(intent)
    }

    private fun discoverFilmSources() {
        val value = movie ?: return
        val sites = SiteSourceStore(this).enabled()
        if (sites.isEmpty()) {
            if (isTelevision) {
                showTvNoSourceDialog(getString(R.string.ui071_source_no_sites))
            } else {
                binding.tmdbDetailsPlayNote.setText(R.string.tmdb_sources_no_sites)
                binding.tmdbDetailsPlayNote.isVisible = true
            }
            return
        }
        binding.tmdbDetailsDiscoverSources.isEnabled = false
        binding.tmdbDetailsPlayNote.setText(R.string.tmdb_sources_discovering)
        binding.tmdbDetailsPlayNote.isVisible = true
        lifecycleScope.launch {
            val discovery = withContext(Dispatchers.IO) {
                runCatching {
                    val service = FilmDiscoveryService()
                    val found = service.discover(sites, value)
                    service.persistFounds(found, value, FilmSourceStore(this@TmdbMovieDetailsActivity))
                }
            }
            if (isFinishing || isDestroyed) return@launch
            binding.tmdbDetailsDiscoverSources.isEnabled = true
            if (discovery.isFailure) {
                val message = getString(R.string.ui071_source_search_failed)
                binding.tmdbDetailsPlayNote.text = message
                binding.tmdbDetailsPlayNote.isVisible = true
                if (isTelevision) {
                    showTvNoSourceDialog(message)
                }
                return@launch
            }
            val outcomes = discovery.getOrThrow()
            applyDynamicSourceState(value)
            if (isTelevision) {
                val candidates = tvSourcesFor(value)
                if (candidates.isNotEmpty()) {
                    binding.tmdbDetailsPlayNote.text = getString(
                        R.string.ui071_source_count,
                        candidates.size,
                    )
                    binding.tmdbDetailsPlayNote.isVisible = true
                    showTvSourcePicker(
                        candidates,
                        startPositionMs = if (movieProgressMs >= 5_000) movieProgressMs else 0L,
                    )
                } else {
                    val message = tvNoSourceMessage(outcomes)
                    binding.tmdbDetailsPlayNote.text = message
                    binding.tmdbDetailsPlayNote.isVisible = true
                    showTvNoSourceDialog(message)
                }
                return@launch
            }
            val found = outcomes.count { it.status == WebDiscoveryStatus.FOUND }
            val added = outcomes.count {
                it.status == WebDiscoveryStatus.FOUND && it.message?.contains("eklendi") == true
            }
            val message = when {
                found > 0 -> buildString {
                    if (added > 0) append(added).append(" kaynak otomatik eklendi.")
                    else append(found).append(" film sayfası bulundu; mevcut manuel kayıtlar korundu.")
                    outcomes.filter { it.status != WebDiscoveryStatus.FOUND }.take(2).forEach {
                        append(" · ").append(it.site.siteName).append(": ").append(it.status.name)
                    }
                }
                outcomes.all { it.status == WebDiscoveryStatus.UNSUPPORTED } ->
                    "DISCOVERY_UNSUPPORTED — kayıtlı siteler için doğrulanmış arama adaptörü yok."
                outcomes.any { it.status == WebDiscoveryStatus.TIMEOUT } ->
                    "Keşif zaman aşımına uğradı (15 sn)."
                else -> outcomes.joinToString(" · ") { "${it.site.siteName}: ${it.status.name}" }
            }
            binding.tmdbDetailsPlayNote.text = message
            binding.tmdbDetailsPlayNote.isVisible = true
            Log.i("TmdbMovieDetails", "source discovery ${outcomes.joinToString { "${it.site.siteName}:${it.status.name}:${it.pageUrl ?: "-"}" }}")
            if (outcomes.isNotEmpty()) {
                androidx.appcompat.app.AlertDialog.Builder(this@TmdbMovieDetailsActivity)
                    .setTitle("Kaynak Keşfi")
                    .setMessage(outcomes.joinToString("\n\n") {
                        "${it.site.siteName}\n${it.status.name}\n${it.pageUrl ?: it.message.orEmpty()}"
                    })
                    .setPositiveButton("Tamam", null)
                    .show()
            }
        }
    }

    private fun tvNoSourceMessage(outcomes: List<com.beswatch.app.data.discovery.FilmDiscoveryOutcome>): String =
        when {
            outcomes.isEmpty() -> getString(R.string.ui071_source_empty_message)
            outcomes.all { it.status == WebDiscoveryStatus.UNSUPPORTED } ->
                getString(R.string.ui071_source_no_supported_search)
            outcomes.any { it.status == WebDiscoveryStatus.TIMEOUT } ->
                getString(R.string.ui071_source_timeout)
            else -> getString(R.string.ui071_source_empty_message)
        }

    private fun showTvNoSourceDialog(message: String) {
        val value = movie ?: return
        TvSourcePickerDialog(
            context = this,
            movieTitle = value.title,
            movieYear = value.year,
            sources = emptyList(),
            onWatch = {},
            onRetry = { discoverFilmSources() },
            onDismissAction = { restoreDiscoveryFocus() },
            emptyMessage = message,
        ).show()
    }

    protected open suspend fun resolveDiscoveryHost(host: String): List<String> =
        withContext(Dispatchers.IO) { InetAddress.getAllByName(host).mapNotNull { it.hostAddress } }

    protected open fun readDiscoverySources(): List<WebDiscoverySource> =
        SourceRegistryStore(this).read()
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTmdbMovieDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configureResponsiveLayout()
        summaryExpanded = savedInstanceState?.getBoolean(KEY_SUMMARY_EXPANDED, false) ?: false
        binding.tmdbDetailsBack.setOnClickListener { finish() }
        binding.tmdbDetailsRetry.setOnClickListener { load() }
        binding.tmdbDetailsFavorite.setOnClickListener { toggleFavorite() }
        binding.tmdbDetailsManageSources.isVisible = BuildConfig.DEBUG
        binding.tmdbDetailsManageSources.setOnClickListener { manageFilmSources() }
        binding.tmdbDetailsDiscoverSources.isVisible = true
        binding.tmdbDetailsDiscoverSources.isFocusableInTouchMode = true
        binding.tmdbDetailsDiscoverSources.setOnClickListener { discoverFilmSources() }
        binding.tmdbDetailsPlay.setOnClickListener {
            if (handleDynamicPlay()) return@setOnClickListener
            val directPage = movie?.let(::verifiedWebPage)
            if (directPage != null) openDirectWebPlayback(directPage) else startResolvedPlayback()
        }
        binding.tmdbDetailsContinue.setOnClickListener {
            pendingStartPositionMs = movieProgressMs
            if (handleDynamicPlay(pendingStartPositionMs)) return@setOnClickListener
            val directPage = movie?.let(::verifiedWebPage)
            if (directPage != null) openDirectWebPlayback(directPage, pendingStartPositionMs)
        }
        binding.tmdbDetailsRestart.setOnClickListener {
            pendingStartPositionMs = 0L
            if (handleDynamicPlay(0L)) return@setOnClickListener
            val directPage = movie?.let(::verifiedWebPage)
            if (directPage != null) openDirectWebPlayback(directPage, 0)
        }
        binding.tmdbDiscoveryRetry.setOnClickListener {
            movie?.let { startDiscovery(it) }
        }
        binding.tmdbArchiveRetry.setOnClickListener {
            movie?.let {
                archiveDiscovery.invalidateCache(it.id)
                startArchiveDiscovery(it)
            }
        }
        binding.tmdbDetailsSummaryToggle.setOnClickListener {
            summaryExpanded = !summaryExpanded
            applySummary()
        }
        binding.tmdbDetailsBack.requestFocus()
        binding.tmdbDetailsBack.post {
            if (!isFinishing && !isDestroyed) binding.tmdbDetailsBack.requestFocus()
        }
        load()
    }

    private fun configureResponsiveLayout() {
        val configuration = resources.configuration
        val wide = configuration.screenWidthDp >= 600
        val density = resources.displayMetrics.density
        val presentation = binding.tmdbDetailsPresentation
        val poster = binding.tmdbDetailsPoster
        if (wide) {
            presentation.orientation = LinearLayout.HORIZONTAL
            poster.layoutParams = LinearLayout.LayoutParams(
                (200 * density).toInt(),
                (300 * density).toInt(),
            ).apply { marginEnd = (24 * density).toInt() }
            binding.tmdbDetailsInfo.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f,
            )
            binding.tmdbDetailsTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 32f)
        } else {
            presentation.orientation = LinearLayout.VERTICAL
            poster.layoutParams = LinearLayout.LayoutParams(
                (112 * density).toInt(),
                (168 * density).toInt(),
            ).apply { bottomMargin = (16 * density).toInt() }
            binding.tmdbDetailsInfo.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            binding.tmdbDetailsTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 26f)
        }
        val stackMetadata = !wide || configuration.fontScale > 1.2f
        binding.tmdbDetailsMetadata.orientation =
            if (stackMetadata) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        for (view in listOf(binding.tmdbDetailsRuntime, binding.tmdbDetailsRating)) {
            val params = view.layoutParams as LinearLayout.LayoutParams
            params.marginStart = if (stackMetadata) 0 else (16 * density).toInt()
            params.topMargin = if (stackMetadata) (4 * density).toInt() else 0
            view.layoutParams = params
        }
        val actions = binding.tmdbDetailsActions
        val secondary = binding.tmdbDetailsSecondaryRow
        val sourceActions = binding.tmdbDetailsSourceRow
        actions.orientation = LinearLayout.VERTICAL
        if (wide) {
            secondary.orientation = LinearLayout.HORIZONTAL
            sourceActions.orientation = LinearLayout.HORIZONTAL
            binding.tmdbDetailsRestart.layoutParams = LinearLayout.LayoutParams(
                0,
                (46 * density).toInt(),
                1f,
            ).apply { marginEnd = (8 * density).toInt() }
            binding.tmdbDetailsFavorite.layoutParams = LinearLayout.LayoutParams(
                0,
                (46 * density).toInt(),
                1f,
            )
            binding.tmdbDetailsDiscoverSources.layoutParams = LinearLayout.LayoutParams(
                0,
                (42 * density).toInt(),
                1f,
            ).apply { marginEnd = (8 * density).toInt() }
            binding.tmdbDetailsManageSources.layoutParams = LinearLayout.LayoutParams(
                0,
                (42 * density).toInt(),
                1f,
            )
        } else {
            secondary.orientation = LinearLayout.VERTICAL
            sourceActions.orientation = LinearLayout.VERTICAL
            binding.tmdbDetailsRestart.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (46 * density).toInt(),
            )
            binding.tmdbDetailsFavorite.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (46 * density).toInt(),
            ).apply { topMargin = (8 * density).toInt() }
            binding.tmdbDetailsDiscoverSources.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (42 * density).toInt(),
            )
            binding.tmdbDetailsManageSources.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (42 * density).toInt(),
            ).apply { topMargin = (8 * density).toInt() }
        }
    }

    private fun load() {
        request?.cancel()
        discoveryJob?.cancel()
        discoveryGeneration++
        discoverySources = emptyList()
        discoveryResults.clear()
        archiveJob?.cancel()
        archiveGeneration++
        archiveAmbiguous = false
        binding.tmdbArchiveRows.removeAllViews()
        binding.tmdbArchiveStatus.isVisible = false
        binding.tmdbArchiveRetry.isVisible = false
        playbackCandidate = null
        playbackAvailable = false
        movieRuntimeMinutes = null
        movieProgressMs = 0L
        applyActionState()
        binding.tmdbDetailsPlayNote.setText(R.string.tmdb_play_unavailable_note)
        binding.tmdbDetailsPlayNote.isVisible = true
        binding.tmdbDiscoveryRows.removeAllViews()
        binding.tmdbDiscoveryRetry.isVisible = false
        binding.tmdbDiscoveryStatus.isVisible = false
        val current = ++generation
        movie = null
        binding.tmdbDetailsBackdrop.isVisible = false
        binding.tmdbDetailsContent.isVisible = false
        binding.tmdbDetailsRetry.isVisible = false
        binding.tmdbDetailsStatus.isVisible = false
        binding.tmdbDetailsProgress.isVisible = true
        binding.tmdbDetailsStatus.setText(R.string.tmdb_details_loading)
        binding.tmdbDetailsStatus.isVisible = true

        val id = movieId
        if (id <= 0) {
            showError(getString(R.string.tmdb_details_invalid_request))
            return
        }
        request = lifecycleScope.launch {
            try {
                val loaded = loadMovie(id)
                if (current != generation) return@launch
                val isFavorite = loadFavorite(id)
                if (current != generation) return@launch
                movie = loaded
                favorite = isFavorite
                movieProgressMs = 0L
                movieRuntimeMinutes = loaded.runtimeMinutes
                binding.tmdbDetailsProgress.isVisible = false
                binding.tmdbDetailsStatus.isVisible = false
                binding.tmdbDetailsContent.isVisible = true
                render(loaded)
                applyActionState()
                renderFavorite()
                loadArtwork(loaded, current)
                startDiscovery(loaded)
                startArchiveDiscovery(loaded)
                lifecycleScope.launch {
                    val progress = runCatching { loadMovieProgress(id) }.getOrDefault(0L)
                    if (current != generation || isFinishing || isDestroyed) return@launch
                    movieProgressMs = progress.coerceAtLeast(0)
                    renderMovieProgress()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: TmdbCatalogException) {
                if (current == generation) showError(detailError(failure))
            } catch (_: Exception) {
                if (current == generation) showError(getString(R.string.tmdb_details_invalid_response))
            }
        }
    }

    private fun render(value: TmdbMovie) {
        binding.tmdbDetailsTitle.text = value.title
        if (value.originalTitle.isNotBlank() && value.originalTitle != value.title) {
            binding.tmdbDetailsOriginal.text = getString(R.string.tmdb_original_title, value.originalTitle)
            binding.tmdbDetailsOriginal.isVisible = true
        } else {
            binding.tmdbDetailsOriginal.isVisible = false
        }
        if (value.year.isNotBlank()) {
            binding.tmdbDetailsYear.text = getString(R.string.tmdb_year, value.year)
            binding.tmdbDetailsYear.isVisible = true
        } else {
            binding.tmdbDetailsYear.isVisible = false
        }
        val runtime = value.runtimeMinutes?.takeIf { it > 0 }
        if (runtime != null) {
            binding.tmdbDetailsRuntime.text = getString(
                R.string.tmdb_runtime,
                formatRuntime(runtime),
            )
            binding.tmdbDetailsRuntime.isVisible = true
        } else {
            binding.tmdbDetailsRuntime.isVisible = false
        }
        if (value.rating != null && value.voteCount > 0) {
            binding.tmdbDetailsRating.text = getString(R.string.tmdb_rating, value.rating, value.voteCount)
            binding.tmdbDetailsRating.isVisible = true
        } else {
            binding.tmdbDetailsRating.isVisible = false
        }

        binding.tmdbDetailsGenres.removeAllViews()
        value.genres.take(8).forEach { name ->
            binding.tmdbDetailsGenres.addView(Chip(this).apply {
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
        binding.tmdbDetailsGenres.isVisible = value.genres.isNotEmpty()

        val overview = value.overview.orEmpty()
        binding.tmdbDetailsOverview.text = overview
        binding.tmdbDetailsOverview.isVisible = overview.isNotBlank()
        summaryOverflows = false
        binding.tmdbDetailsSummaryToggle.isVisible = false
        applySummary()
        if (overview.isNotBlank()) measureSummaryOverflow()

        if (value.directors.isNotEmpty()) {
            binding.tmdbDetailsDirector.text = getString(R.string.tmdb_director, value.directors.joinToString(", "))
            binding.tmdbDetailsDirector.isVisible = true
        } else {
            binding.tmdbDetailsDirector.isVisible = false
        }
        if (value.cast.isNotEmpty()) {
            binding.tmdbDetailsCast.text = getString(R.string.tmdb_cast, value.cast.joinToString(", "))
            binding.tmdbDetailsCast.isVisible = true
        } else {
            binding.tmdbDetailsCast.isVisible = false
        }
        binding.tmdbDetailsFavorite.isVisible = true
        binding.tmdbDetailsFavorite.isEnabled = true
        applyActionState()
    }

    private fun formatRuntime(minutes: Int): String {
        val hours = minutes / 60
        val remainder = minutes % 60
        return when {
            hours > 0 && remainder > 0 -> getString(R.string.tmdb_runtime_hours_minutes, hours, remainder)
            hours > 0 -> getString(R.string.tmdb_runtime_hours, hours)
            else -> getString(R.string.tmdb_runtime_minutes, minutes)
        }
    }

    private fun applySummary() {
        binding.tmdbDetailsOverview.maxLines = if (summaryExpanded) Int.MAX_VALUE else SUMMARY_LINES
        binding.tmdbDetailsOverview.ellipsize = if (summaryExpanded) null else TextUtils.TruncateAt.END
        binding.tmdbDetailsSummaryToggle.setText(
            if (summaryExpanded) R.string.archive_summary_collapse else R.string.archive_summary_expand
        )
        binding.tmdbDetailsSummaryToggle.isVisible = summaryOverflows
    }

    private fun measureSummaryOverflow() {
        binding.tmdbDetailsOverview.post {
            if (isFinishing || isDestroyed || movie == null) return@post
            binding.tmdbDetailsOverview.maxLines = SUMMARY_LINES
            val layout = binding.tmdbDetailsOverview.layout
            val textLength = binding.tmdbDetailsOverview.text.length
            summaryOverflows = textLength > SUMMARY_FALLBACK_CHARS || (layout != null &&
                (layout.lineCount > SUMMARY_LINES || layout.getEllipsisCount(SUMMARY_LINES - 1) > 0))
            applySummary()
        }
    }

    private fun renderMovieProgress() {
        val hasProgress = movieProgressMs >= 5_000
        binding.tmdbDetailsProgressBlock.isVisible = hasProgress
        if (hasProgress) {
            binding.tmdbDetailsProgressLabel.text = getString(
                R.string.tmdb_movie_progress_label,
                formatPosition(movieProgressMs),
            )
            val durationMs = movieRuntimeMinutes
                ?.takeIf { it > 0 }
                ?.toLong()
                ?.times(60_000L)
            if (durationMs != null && durationMs > 0) {
                binding.tmdbDetailsProgressBar.isVisible = true
                binding.tmdbDetailsProgressBar.max = 1_000
                binding.tmdbDetailsProgressBar.progress =
                    ((movieProgressMs.toDouble() / durationMs) * 1_000)
                        .toInt()
                        .coerceIn(0, 1_000)
            } else {
                binding.tmdbDetailsProgressBar.isVisible = false
            }
        }
        applyActionState()
    }

    /**
     * Keeps the three action slots consistent for every movie state:
     * primary (Play or Continue), secondary (Restart/Favorite), then source actions.
     */
    private fun applyActionState() {
        val hasProgress = movieProgressMs >= 5_000
        val hasSource = playbackAvailable || StremioPlaybackSupport.canPlay(this, movie?.imdbId)
        binding.tmdbDetailsProgressBlock.isVisible = hasProgress
        binding.tmdbDetailsPlay.isVisible = !hasProgress
        binding.tmdbDetailsContinue.isVisible = hasProgress
        binding.tmdbDetailsRestart.isVisible = hasProgress
        binding.tmdbDetailsPlay.isEnabled = !hasProgress && hasSource
        binding.tmdbDetailsContinue.isEnabled = hasProgress && hasSource
        binding.tmdbDetailsRestart.isEnabled = hasProgress && hasSource
        binding.tmdbDetailsPlay.alpha = if (hasSource) 1f else 0.45f
        binding.tmdbDetailsContinue.alpha = if (hasSource) 1f else 0.45f
        binding.tmdbDetailsRestart.alpha = if (hasSource) 1f else 0.45f
    }

    private fun formatPosition(positionMs: Long): String {
        val total = (positionMs / 1000).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) "%d:%02d:%02d".format(java.util.Locale.ROOT, hours, minutes, seconds)
        else "%d:%02d".format(java.util.Locale.ROOT, minutes, seconds)
    }

    private fun renderFavorite() {
        binding.tmdbDetailsFavorite.setText(
            if (favorite) R.string.tmdb_favorite_remove else R.string.tmdb_favorite_add
        )
        binding.tmdbDetailsFavorite.contentDescription = getString(
            if (favorite) R.string.tmdb_favorite_remove else R.string.tmdb_favorite_add
        )
        binding.tmdbDetailsFavorite.isEnabled = !savingFavorite && movie != null
    }

    private fun toggleFavorite() {
        val loaded = movie ?: return
        if (savingFavorite) return
        savingFavorite = true
        renderFavorite()
        val desired = !favorite
        lifecycleScope.launch {
            try {
                val result = saveFavorite(loaded.id, loaded.title, loaded.posterUrl, desired)
                if (result.isSuccess) {
                    favorite = desired
                    binding.tmdbDetailsStatus.isVisible = false
                } else {
                    binding.tmdbDetailsStatus.setText(R.string.tmdb_details_http_error)
                    binding.tmdbDetailsStatus.isVisible = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                binding.tmdbDetailsStatus.setText(R.string.tmdb_details_http_error)
                binding.tmdbDetailsStatus.isVisible = true
            } finally {
                savingFavorite = false
                renderFavorite()
            }
        }
    }

    private fun loadArtwork(value: TmdbMovie, current: Int) {
        lifecycleScope.launch {
            value.posterUrl?.let { url ->
                val bitmap = runCatching { loadImage(url) }.getOrNull()
                if (current == generation && bitmap != null) {
                    binding.tmdbDetailsPoster.setImageBitmap(bitmap)
                }
            }
        }
        lifecycleScope.launch {
            value.backdropUrl?.let { url ->
                val bitmap = runCatching { loadImage(url) }.getOrNull()
                if (current == generation && bitmap != null) {
                    binding.tmdbDetailsBackdrop.setImageBitmap(bitmap)
                    binding.tmdbDetailsBackdrop.isVisible = true
                }
            }
        }
    }

    private fun startDiscovery(movie: TmdbMovie) {
        discoveryJob?.cancel()
        val current = ++discoveryGeneration
        discoveryResults.clear()
        playbackCandidate = null
        playbackAvailable = false
        applyActionState()
        binding.tmdbDetailsPlayNote.setText(R.string.tmdb_play_unavailable_note)
        binding.tmdbDetailsPlayNote.isVisible = true
        binding.tmdbDiscoveryRows.removeAllViews()
        binding.tmdbDiscoveryRetry.isVisible = false
        val directPage = verifiedWebPage(movie)
        if (BuildConfig.DEBUG) {
            FilmSourceStore(this).seedLegacy(resources, System.currentTimeMillis())
        }
        if (applyDynamicSourceState(movie)) return
        if (directPage != null) {
            binding.tmdbDiscoveryStatus.isVisible = false
            playbackAvailable = true
            applyActionState()
            binding.tmdbDetailsPlayNote.setText(R.string.tmdb_movie_play_ready)
            binding.tmdbDetailsPlayNote.isVisible = true
            return
        }
        val sources = runCatching { readDiscoverySources() }.getOrDefault(emptyList())
            .take(WebDiscoveryCoordinator.MAX_SOURCES)
        discoverySources = sources
        if (sources.isEmpty()) {
            binding.tmdbDiscoveryStatus.setText(R.string.tmdb_source_discovery_empty)
            binding.tmdbDiscoveryStatus.isVisible = true
            return
        }
        binding.tmdbDiscoveryStatus.setText(R.string.tmdb_source_discovery_pending)
        binding.tmdbDiscoveryStatus.isVisible = true
        for (source in sources) addDiscoveryRow(source)
        val request = DiscoveryRequest(
            title = movie.title,
            originalTitle = movie.originalTitle.takeIf { it.isNotBlank() && it != movie.title },
            year = movie.year.takeIf { it.isNotBlank() },
            imdbId = movie.imdbId,
        )
        val coordinator = WebDiscoveryCoordinator(
            adapters = createDiscoveryAdapters(),
            hostResolver = { resolveDiscoveryHost(it) },
            onResult = { result ->
                if (!isFinishing && !isDestroyed && current == discoveryGeneration) {
                    discoveryResults[result.sourceKey] = result
                    updateDiscoveryRow(result)
                    updateDiscoverySummary(current)
                    if (result.status == WebDiscoveryStatus.FOUND) refreshPlaybackAvailability(result)
                }
            },
        )
        discoveryJob = lifecycleScope.launch {
            coordinator.discover(sources, request)
            if (current == discoveryGeneration && !isFinishing && !isDestroyed) {
                updateDiscoverySummary(current)
            }
        }
    }

    private fun refreshPlaybackAvailability(result: WebDiscoveryResult) {
        val provider = runCatching { createPlaybackCandidateProvider() }.getOrNull() ?: return
        val movieValue = movie ?: return
        val candidate = runCatching {
            provider.candidateFor(result.sourceKey, PlaybackSubject.Movie(movieValue.id), result)
        }.getOrNull() ?: return
        if (candidate.authorization != com.beswatch.app.data.playback.PlaybackAuthorization.GRANTED) return
        if (candidate.capability != com.beswatch.app.data.playback.PlaybackCapability.DIRECT_HLS &&
            candidate.capability != com.beswatch.app.data.playback.PlaybackCapability.DIRECT_MP4
        ) return
        if (PlaybackResolverRegistry.find(candidate.resolverId) == null) return
        playbackCandidate = candidate
        playbackAvailable = true
        applyActionState()
        binding.tmdbDetailsPlayNote.setText(R.string.tmdb_playback_ready)
        binding.tmdbDetailsPlayNote.isVisible = true
    }

    private var stremioMovieJob: Job? = null

    private fun startStremioMovieDiscovery(movieValue: com.beswatch.app.data.tmdb.TmdbMovie) {
        if (stremioMovieJob?.isActive == true) return
        binding.tmdbDetailsPlayNote.setText(R.string.stremio_resolving)
        binding.tmdbDetailsPlayNote.isVisible = true
        stremioMovieJob = lifecycleScope.launch {
            val candidates = runCatching {
                StremioPlaybackSupport.candidates(
                    this@TmdbMovieDetailsActivity,
                    PlaybackSubject.Movie(movieValue.id),
                    movieValue.imdbId,
                )
            }.getOrDefault(emptyList())
            if (isFinishing || isDestroyed) return@launch
            when {
                candidates.isEmpty() -> {
                    binding.tmdbDetailsPlayNote.setText(R.string.stremio_no_source)
                    binding.tmdbDetailsPlayNote.isVisible = true
                }
                candidates.size == 1 -> StremioPlaybackSupport.launch(
                    this@TmdbMovieDetailsActivity,
                    candidates.single(),
                    movieValue.title,
                    pendingStartPositionMs,
                )
                else -> StremioSourcePickerDialog(
                    this@TmdbMovieDetailsActivity,
                    candidates,
                ) { selected ->
                    StremioPlaybackSupport.launch(
                        this@TmdbMovieDetailsActivity,
                        selected,
                        movieValue.title,
                        pendingStartPositionMs,
                    )
                }.show()
            }
        }
    }
    private fun startResolvedPlayback() {
        val movieValue = movie ?: return
        if (playbackCandidate == null) {
            if (!StremioPlaybackSupport.canPlay(this, movieValue.imdbId)) return
            startStremioMovieDiscovery(movieValue)
            return
        }
        val candidate = playbackCandidate ?: return
        val resolver = PlaybackResolverRegistry.find(candidate.resolverId) ?: return
        val sessionId = PlaybackSessionStore.create(
            candidates = listOf(candidate),
            resolverId = resolver.id,
            tmdbKey = "tmdb:movie:${movieValue.id}",
            title = movieValue.title,
            subject = PlaybackSubject.Movie(movieValue.id),
        )
        playbackResult.launch(
            ArchivePlayerActivity.resolvedIntent(this, sessionId, movieValue.title),
        )
    }

    private fun addDiscoveryRow(source: WebDiscoverySource) {
        val row = TextView(this).apply {
            text = "${source.label}\n${getString(R.string.tmdb_source_discovery_pending)}"
            textSize = 14f
            setPadding(0, 8, 0, 8)
            setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            contentDescription = "${source.label}: ${getString(R.string.tmdb_source_discovery_pending)}"
        }
        row.tag = source.key
        binding.tmdbDiscoveryRows.addView(row)
    }

    private fun updateDiscoveryRow(result: WebDiscoveryResult) {
        val row = binding.tmdbDiscoveryRows.findViewWithTag<TextView>(result.sourceKey) ?: return
        val status = when (result.status) {
            WebDiscoveryStatus.FOUND -> R.string.tmdb_source_discovery_found
            WebDiscoveryStatus.NOT_FOUND -> R.string.tmdb_source_discovery_not_found
            WebDiscoveryStatus.UNSUPPORTED -> R.string.tmdb_source_discovery_unsupported
            WebDiscoveryStatus.PERMISSION_DENIED -> R.string.tmdb_source_discovery_permission
            WebDiscoveryStatus.ERROR -> R.string.tmdb_source_discovery_error
            WebDiscoveryStatus.TIMEOUT -> R.string.tmdb_source_discovery_timeout
        }
        val statusText = getString(status)
        row.text = "${result.sourceLabel}\n$statusText"
        row.contentDescription = "${result.sourceLabel}: $statusText"
        row.setTextColor(
            ContextCompat.getColor(
                this,
                if (result.status == WebDiscoveryStatus.FOUND) R.color.app_text_primary else R.color.app_text_secondary,
            )
        )
    }

    private fun updateDiscoverySummary(current: Int) {
        if (current != discoveryGeneration) return
        val complete = discoveryResults.size == discoverySources.size
        binding.tmdbDiscoveryStatus.isVisible = !complete
        if (!complete) {
            binding.tmdbDiscoveryStatus.setText(R.string.tmdb_source_discovery_pending)
        }
        binding.tmdbDiscoveryRetry.isVisible = complete
    }

    private fun startArchiveDiscovery(value: TmdbMovie) {
        archiveJob?.cancel()
        val current = ++archiveGeneration
        binding.tmdbArchiveRows.removeAllViews()
        binding.tmdbArchiveRetry.isVisible = false
        binding.tmdbArchiveStatus.setText(R.string.tmdb_archive_searching)
        binding.tmdbArchiveStatus.isVisible = true
        archiveJob = lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { archiveDiscovery.discover(archiveDiscoveryMovie(value)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ArchiveDiscoveryResult(ArchiveDiscoveryState.ERROR)
            }
            if (current != archiveGeneration || isFinishing || isDestroyed) return@launch
            renderArchiveDiscovery(result)
        }
    }

    private fun renderArchiveDiscovery(result: ArchiveDiscoveryResult) {
        archiveAmbiguous = result.state == ArchiveDiscoveryState.AMBIGUOUS_MATCH
        binding.tmdbArchiveRows.removeAllViews()
        binding.tmdbArchiveStatus.text = archiveStatusText(result.state)
        binding.tmdbArchiveStatus.isVisible = true
        result.candidates.forEach { candidate -> addArchiveRow(candidate, actionable = candidate.actionable) }
        result.rejected.forEach { candidate -> addArchiveRow(candidate, actionable = false) }
        result.notes.forEach { note ->
            binding.tmdbArchiveRows.addView(TextView(this).apply {
                text = note
                textSize = 13f
                setPadding(0, 4, 0, 4)
                setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
                isFocusable = false
            })
        }
        binding.tmdbArchiveRetry.isVisible = result.state != ArchiveDiscoveryState.SEARCHING
    }

    private fun archiveStatusText(state: ArchiveDiscoveryState): String = getString(
        when (state) {
            ArchiveDiscoveryState.SEARCHING -> R.string.tmdb_archive_searching
            ArchiveDiscoveryState.FILM_FOUND -> R.string.tmdb_archive_film_found
            ArchiveDiscoveryState.MEDIA_UNRESOLVED -> R.string.tmdb_archive_media_unresolved
            ArchiveDiscoveryState.NO_MATCH -> R.string.tmdb_archive_no_match
            ArchiveDiscoveryState.AMBIGUOUS_MATCH -> R.string.tmdb_archive_ambiguous
            ArchiveDiscoveryState.TIMEOUT -> R.string.tmdb_archive_timeout
            ArchiveDiscoveryState.ERROR -> R.string.tmdb_archive_error
            ArchiveDiscoveryState.UNAVAILABLE -> R.string.tmdb_archive_unavailable
            ArchiveDiscoveryState.PLAYER_FOUND -> R.string.tmdb_archive_film_found
        },
    )

    private fun addArchiveRow(candidate: ArchiveDiscoveryCandidate, actionable: Boolean) {
        val label = when {
            candidate.yearMismatch -> R.string.tmdb_archive_row_year_mismatch
            candidate.playable && actionable && candidate.band == ArchiveMatchBand.STRONG &&
                !archiveAmbiguous -> R.string.tmdb_archive_row_strong
            candidate.playable && actionable -> R.string.tmdb_archive_row_confirm
            candidate.playable -> R.string.tmdb_archive_row_list_only
            // Only a fetched detail may claim "no media"; otherwise it is simply not a match.
            candidate.detailsFetched -> R.string.tmdb_archive_row_unresolved
            else -> R.string.tmdb_archive_row_rejected
        }
        val text = getString(label, candidate.title, candidate.year?.toString() ?: "?")
        val row = TextView(this).apply {
            this.text = text
            textSize = 14f
            setPadding(0, 8, 0, 8)
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            contentDescription = text
            isFocusable = true
            isFocusableInTouchMode = true
            if (actionable && candidate.playable) {
                isClickable = true
                setOnClickListener { openArchiveCandidate(candidate) }
            } else {
                isClickable = false
            }
        }
        binding.tmdbArchiveRows.addView(row)
    }

    /** Only an explicit user tap opens the existing Archive player; nothing starts automatically. */
    private fun openArchiveCandidate(candidate: ArchiveDiscoveryCandidate) {
        val value = movie ?: return
        if (!archiveAmbiguous && candidate.band == ArchiveMatchBand.STRONG) {
            startActivity(ArchivePlayerActivity.intent(this, candidate.identifier, false, value.id))
            return
        }
        // Confirmation-band and AMBIGUOUS candidates always require an explicit confirmation.
        if (!candidate.playable) return
        AlertDialog.Builder(this)
            .setTitle(R.string.tmdb_archive_confirm_title)
            .setMessage(getString(R.string.tmdb_archive_confirm_message, candidate.title))
            .setNegativeButton(R.string.archive_back, null)
            .setPositiveButton(R.string.tmdb_archive_open) { _, _ ->
                if (isFinishing || isDestroyed) return@setPositiveButton
                startActivity(ArchivePlayerActivity.intent(this, candidate.identifier, false, value.id))
            }
            .show()
    }

    private fun showError(message: String) {
        binding.tmdbDetailsBackdrop.isVisible = false
        binding.tmdbDetailsProgress.isVisible = false
        binding.tmdbDetailsContent.isVisible = false
        binding.tmdbDetailsStatus.text = message
        binding.tmdbDetailsStatus.isVisible = true
        binding.tmdbDetailsRetry.isVisible = true
        binding.tmdbDetailsFavorite.isVisible = false
    }

    private fun detailError(failure: TmdbCatalogException): String = when (failure) {
        TmdbCatalogException.NotConfigured -> getString(R.string.tmdb_details_not_configured)
        TmdbCatalogException.Network -> getString(R.string.tmdb_details_network_error)
        TmdbCatalogException.Timeout -> getString(R.string.tmdb_details_timeout)
        TmdbCatalogException.Authentication -> getString(R.string.tmdb_details_auth_error)
        TmdbCatalogException.NotFound -> getString(R.string.tmdb_details_not_found)
        is TmdbCatalogException.RateLimited -> getString(R.string.tmdb_details_rate_limited)
        is TmdbCatalogException.Http -> getString(R.string.tmdb_details_http_error)
        TmdbCatalogException.InvalidResponse -> getString(R.string.tmdb_details_invalid_response)
        TmdbCatalogException.InvalidRequest -> getString(R.string.tmdb_details_invalid_request)
    }

    override fun onDestroy() {
        discoveryJob?.cancel()
        discoveryGeneration++
        archiveJob?.cancel()
        archiveGeneration++
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_SUMMARY_EXPANDED, summaryExpanded)
        super.onSaveInstanceState(outState)
    }

    companion object {
        const val EXTRA_TMDB_ID = "tmdb.movie.id"
        const val ACTION_WEB_PROTOTYPE = "com.beswatch.app.action.WEB_PROTOTYPE"
        const val EXTRA_WEB_PROTOTYPE_TMDB_ID = "webview.tmdbId"
        const val EXTRA_WEB_PROTOTYPE_SOURCE_ID = "webview.sourceId"
        const val EXTRA_WEB_PROTOTYPE_PROVIDER_ID = "webview.providerId"
        const val EXTRA_WEB_PROTOTYPE_URL = "webview.url"
        const val EXTRA_WEB_PROTOTYPE_PLAYER_ONLY = "webview.playerOnly"
        const val EXTRA_WEB_PROTOTYPE_START_MS = "webview.startPositionMs"
        const val EXTRA_WEB_PROTOTYPE_TITLE = "webview.title"
        const val EXTRA_WEB_PROTOTYPE_POSTER = "webview.poster"
        private const val KEY_SUMMARY_EXPANDED = "tmdb.details.summaryExpanded"
        private const val SUMMARY_LINES = 2
        private const val SUMMARY_FALLBACK_CHARS = 120

        fun intent(context: Context, movieId: Int): Intent =
            Intent(context, TmdbMovieDetailsActivity::class.java).putExtra(EXTRA_TMDB_ID, movieId)
    }
}
