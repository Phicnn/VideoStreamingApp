package com.yourname.app.ui.archive

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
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
    protected open fun setFavorite(desired: Boolean): Deferred<Result<Unit>> =
        progressStore.setFavorite(identifier, desired, displayedSnapshot?.entry?.title ?: shownDetails?.entry?.title)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchiveDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configurePresentation()
        ViewCompat.setAccessibilityHeading(binding.archiveDetailTitle, true)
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
        if (!launchingPlayer) load()
    }

    private fun load() {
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
        binding.archiveStatus.text = if (displayedSnapshot == null) message
            else getString(R.string.archive_saved_details_unavailable) + "\n" + message
    }

    private fun configurePresentation() {
        val configuration = resources.configuration
        val density = resources.displayMetrics.density
        if (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION) {
            (binding.archivePresentation.parent as View).setPadding((40 * density).toInt(), (8 * density).toInt(), (40 * density).toInt(), (8 * density).toInt())
        }
        val coverBesideInfo = configuration.screenWidthDp >= 600
        if (!coverBesideInfo) {
            binding.archivePresentation.removeView(binding.archiveCover)
            binding.archiveHeader.addView(binding.archiveCover, 0, LinearLayout.LayoutParams((96 * density).toInt(), (140 * density).toInt()).apply { marginEnd = (12 * density).toInt() })
            binding.archiveDetailBody.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val gutter = (binding.archivePresentation.parent as View).paddingLeft / density
        val available = configuration.screenWidthDp - 2 * gutter - if (coverBesideInfo) 236 else 0
        val wide = available >= 520 * configuration.fontScale
        horizontalActions = wide
        binding.archiveActions.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        binding.archivePlay.layoutParams = LinearLayout.LayoutParams(if (wide) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT, if (wide) 1f else 0f)
        binding.archiveSecondaryActions.layoutParams = LinearLayout.LayoutParams(if (wide) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT, if (wide) 1f else 0f)
    }

    private fun updateActionSpacing() {
        val gap = (8 * resources.displayMetrics.density).toInt()
        val playVisible = binding.archivePlay.visibility == View.VISIBLE
        val restartVisible = binding.archiveStartOver.visibility == View.VISIBLE
        val favoriteVisible = binding.archiveFavorite.visibility == View.VISIBLE
        binding.archiveSecondaryActions.visibility = if (restartVisible || favoriteVisible) View.VISIBLE else View.GONE
        (binding.archiveSecondaryActions.layoutParams as LinearLayout.LayoutParams).apply {
            topMargin = if (playVisible && !horizontalActions) gap else 0
            marginStart = if (playVisible && horizontalActions) gap else 0
        }.also { binding.archiveSecondaryActions.layoutParams = it }
        (binding.archiveFavorite.layoutParams as LinearLayout.LayoutParams).apply {
            marginStart = if (restartVisible && favoriteVisible) gap else 0
        }.also { binding.archiveFavorite.layoutParams = it }
    }

    private fun showDetails(details: ArchiveDetails, position: Long) {
        shownDetails = details
        binding.archiveProgress.visibility = View.GONE
        showSnapshot(ArchiveDetailsSnapshot.from(details))
        val available = details.availability == ArchiveAvailability.AVAILABLE
        binding.archivePlay.visibility = if (available) View.VISIBLE else View.GONE
        // A remote user must land on the primary action, not on Back. Skip when someone else already owns
        // focus (touch mode, TalkBack, or a return from the player).
        val holder = window.decorView.findFocus()
        if (available && !binding.root.isInTouchMode && (holder == null || holder === binding.archiveBack)) {
            binding.archivePlay.requestFocus()
        }
        binding.archivePlay.setText(if (position > 0) R.string.archive_resume else R.string.archive_play)
        binding.archivePlay.isEnabled = available && !launchingPlayer
        binding.archiveStartOver.visibility = if (available && position > 0) View.VISIBLE else View.GONE
        binding.archiveStartOver.isEnabled = available && position > 0 && !launchingPlayer
        binding.archiveRetry.visibility = if (available) View.GONE else View.VISIBLE
        binding.archiveStatus.setText(when (details.availability) {
            ArchiveAvailability.AVAILABLE -> R.string.archive_mp4_available
            ArchiveAvailability.NO_MP4 -> R.string.archive_no_mp4
            ArchiveAvailability.RESTRICTED -> R.string.archive_restricted
            ArchiveAvailability.OUTSIDE_COLLECTION -> R.string.archive_outside_collection
        })
        updateActionSpacing()
    }

    private fun showSnapshot(details: ArchiveDetailsSnapshot) {
        displayedSnapshot = details
        binding.archiveDetailBody.visibility = View.VISIBLE
        binding.archiveSynopsis.visibility = View.VISIBLE
        binding.archiveDetailTitle.text = details.entry.title
        binding.archiveDetailDate.text = details.entry.date ?: getString(R.string.archive_date_unknown)
        binding.archiveDetailRuntime.text = details.runtime?.let { getString(R.string.archive_runtime, it) }
            ?: getString(R.string.archive_runtime_unknown)
        binding.archiveDetailSummary.text = details.summary ?: getString(R.string.archive_summary_unknown)
        binding.archiveDetailLicense.text = details.license?.let { getString(R.string.archive_license, it) }.orEmpty()
        binding.archiveDetailLicense.visibility = if (details.license == null) View.GONE else View.VISIBLE
    }

    private fun hidePlaybackActions() {
        if (binding.archivePlay.hasFocus() || binding.archiveStartOver.hasFocus()) binding.archiveBack.requestFocus()
        binding.archivePlay.visibility = View.GONE
        binding.archiveStartOver.visibility = View.GONE
        binding.archivePlay.isEnabled = false
        binding.archiveStartOver.isEnabled = false
        updateActionSpacing()
    }

    private fun launchPlayer(startOver: Boolean) {
        val action = if (startOver) binding.archiveStartOver else binding.archivePlay
        if (launchingPlayer || action.visibility != View.VISIBLE || !action.isEnabled) return
        launchingPlayer = true
        binding.archivePlay.isEnabled = false
        binding.archiveStartOver.isEnabled = false
        startActivity(ArchivePlayerActivity.intent(this, identifier, startOver))
    }

    private fun refreshProgress() {
        val details = shownDetails ?: return
        request?.cancel()
        val current = ++generation
        hidePlaybackActions()
        request = lifecycleScope.launch {
            val position = loadProgress()
            if (current == generation) showDetails(details, position)
        }
    }

    private fun renderFavorite() {
        binding.archiveFavorite.setText(if (favorite == true) R.string.archive_favorite_remove else R.string.archive_favorite_add)
        binding.archiveFavorite.isSelected = favorite == true
        binding.archiveFavorite.isEnabled = favorite != null && !favoriteBusy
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
        runFavoriteRequest {
            favoriteWrite!!.await().getOrThrow()
            favoriteWrite = null
            pendingFavorite = null
            desired
        }
    }

    private fun runFavoriteRequest(operation: suspend () -> Boolean) {
        favoriteRequest?.cancel()
        val current = ++favoriteGeneration
        favoriteBusy = true
        renderFavorite()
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
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (current != favoriteGeneration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                favoriteWrite = null
                favoriteBusy = false
                renderFavorite()
                binding.archiveFavoriteStatus.setText(R.string.archive_favorite_error)
                binding.archiveFavoriteRetry.visibility = View.VISIBLE
            }
        }
    }

    override fun onStop() {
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
        if (launchingPlayer) {
            launchingPlayer = false
            if (shownDetails == null) load() else refreshProgress()
        }
    }

    override fun onStart() {
        super.onStart()
        if (refreshPending && request?.isCancelled == true) load()
        val current = ++coverGeneration
        coverRequest?.cancel()
        val id = identifier
        if (coverIdentifier != id) binding.archiveCover.setImageResource(R.drawable.catalog_movie_art)
        if (!ArchiveSource.validIdentifier(id)) return
        coverRequest = lifecycleScope.launch {
            if (coverIdentifier != id) {
                val cached = loadCachedCover(id)
                if (!isActive || current != coverGeneration || id != identifier) return@launch
                if (cached != null) {
                    binding.archiveCover.setImageBitmap(cached)
                    coverIdentifier = id
                }
            }
            val bitmap = try { loadCover(id) } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { null }
            // onStart can return a cached image before Lifecycle publishes STARTED; onStop invalidates this generation.
            if (isActive && current == coverGeneration && id == identifier && bitmap != null) {
                saveCachedCover(id, bitmap)
                if (!isActive || current != coverGeneration || id != identifier) return@launch
                binding.archiveCover.setImageBitmap(bitmap)
                coverIdentifier = id
            }
        }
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
