package com.beswatch.app.ui

import android.graphics.Bitmap
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Parcelable
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.core.os.BundleCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import com.beswatch.app.R
import com.beswatch.app.data.archive.SubmittedUrlHistoryStore
import com.beswatch.app.data.archive.M3uCatalogRepository
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.archive.TilvidsRepository
import com.beswatch.app.data.archive.TilvidsPage
import com.beswatch.app.data.archive.TilvidsVideo
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.databinding.ActivitySourceResultsBinding
import com.beswatch.app.scraper.ContentScraper
import com.beswatch.app.scraper.ScrapedContent
import com.beswatch.app.scraper.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.net.URI

open class SourceResultsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySourceResultsBinding
    private val thumbnailLoader = ArchiveThumbnailLoader()
    private val resolver by lazy { StreamResolver(this) }
    private var request: Job? = null
    private var generation = 0
    private var candidate: ScrapedContent? = null
    private var fetching = false
    private var resolving = false
    private var scanned = false
    private var launching = false
    private var error: Int? = null
    private var playlistItems = emptyList<M3uCatalogItem>()
    private var selectedIndex = 0
    private var playlistFocusPending = false
    private var playlistState: Parcelable? = null
    private var tilvidsItems = emptyList<TilvidsVideo>()
    private var tilvidsPage = 0
    private var tilvidsMore = true
    private var selectedVideoId: String? = null
    private var pendingVideo: TilvidsVideo? = null
    private var playlistSource: HomeSource? = null
    private var retryAt = 0L
    private var forwardGesture = false
    private var restoreTilvidsPages = 1
    private val tilvidsMode get() = TilvidsRepository.supports(page)
    private lateinit var grid: GridLayoutManager
    private val playlistLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> restorePlaylistFocus() }
    private val playlistMode get() = M3uCatalogRepository.supports(page) || M3uCatalogRepository.isHls(page)
    private val page get() = intent.getStringExtra(EXTRA_PAGE).orEmpty()
    protected open suspend fun fetchPage(url: String): ScrapedContent = ContentScraper().scrapeMoviePage(url)
    protected open suspend fun loadPlaylist(url: String): List<M3uCatalogItem> = M3uCatalogRepository().load(url)
    protected open suspend fun loadTilvids(page: Int): TilvidsPage = TilvidsRepository().list(page)
    protected open suspend fun resolveTilvids(uuid: String): String = TilvidsRepository().playback(uuid)
    protected open suspend fun loadThumbnail(url: String, tilvids: Boolean): Bitmap? {
        if (tilvids && TilvidsRepository.thumbnailUrl(url) == null) return null
        return thumbnailLoader.loadUrl(url, sameOriginOnly = tilvids)
    }
    protected open fun resolve(url: String, callback: StreamResolver.StreamCallback) = resolver.resolve(url, callback)
    protected open fun cancelResolver() = resolver.cancel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySourceResultsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        grid = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        binding.sourcePlaylist.layoutManager = grid
        binding.sourcePlaylist.isSaveEnabled = false
        selectedIndex = savedInstanceState?.getInt("selectedIndex", 0)?.coerceAtLeast(0) ?: 0
        selectedVideoId = savedInstanceState?.getString("selectedVideoId")?.takeIf { TilvidsRepository.validUuid(it) }
        retryAt = savedInstanceState?.getLong("retryAt", 0) ?: 0
        restoreTilvidsPages = savedInstanceState?.getInt("tilvidsPages", 1)?.coerceIn(1, 5) ?: 1
        playlistState = savedInstanceState?.let { BundleCompat.getParcelable(it, "playlistState", Parcelable::class.java) }
        playlistFocusPending = savedInstanceState?.getBoolean("playlistFocus", false) ?: false
        binding.sourcePlaylist.addOnLayoutChangeListener(playlistLayoutListener)
        binding.sourcePlaylist.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { view.addOnLayoutChangeListener(playlistLayoutListener) }
            override fun onChildViewDetachedFromWindow(view: View) { view.removeOnLayoutChangeListener(playlistLayoutListener) }
        })
        binding.sourceMore.setOnClickListener { if (tilvidsMode && error == null) loadTilvidsNext() }
        binding.sourcePlaylist.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(view: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) forwardGesture = true
                else if (state == RecyclerView.SCROLL_STATE_IDLE) forwardGesture = false
            }
            override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
                if (tilvidsMode && dy > 0 && forwardGesture && nearTilvidsEnd() && error == null) {
                    forwardGesture = false
                    loadTilvidsNext()
                }
            }
        })
        binding.sourceAddress.text = displayAddress(page)
        binding.sourceBack.setOnClickListener { cancel(); finish() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { cancel(); finish() }
        })
        binding.sourceRetry.setOnClickListener {
            if (tilvidsMode) pendingVideo?.let { playTilvids(it) } ?: loadTilvidsNext()
            else if (playlistMode || candidate == null) fetch() else play()
        }
        binding.sourceResultCard.setOnClickListener { play() }
        binding.sourceBack.requestFocus()
    }
    override fun onResume() {
        super.onResume()
        if (SubmittedUrlHistoryStore.validUrl(page) == null) {
            scanned = true
            error = R.string.url_invalid
            render()
        } else if (!scanned && !fetching) fetch() else render()
    }
    private fun isCurrent(value: Int) = value == generation && !isFinishing && !isDestroyed && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    private fun fetch() {
        if (tilvidsMode) { loadTilvidsNext(); return }
        if (fetching || resolving || SubmittedUrlHistoryStore.validUrl(page) == null) return
        val current = ++generation
        request?.cancel()
        candidate = null
        playlistItems = emptyList()
        playlistSource = null
        fetching = true
        error = null
        render()
        request = lifecycleScope.launch {
            try {
                if (playlistMode) {
                    val hls = M3uCatalogRepository.isHls(page)
                    val source = if (hls) null else registeredSource()
                    val items = if (hls) listOf(M3uCatalogItem("HLS video", page)) else loadPlaylist(page)
                    if (!isCurrent(current)) return@launch
                    playlistSource = source
                    playlistItems = items.take(M3uCatalogRepository.MAX_ITEMS)
                    playlistItems.firstOrNull { it.posterUrl != it.videoUrl && SubmittedUrlHistoryStore.persistableCover(it.posterUrl) != null }
                        ?.posterUrl?.let { SubmittedUrlHistoryStore(this@SourceResultsActivity).rememberCover(page, it) }
                    val adapter = M3uCatalogAdapter(playlistItems, lifecycleScope, { loadThumbnail(it, false) }, { if (!playlistFocusPending) selectedIndex = it }, { playPlaylist(it) })
                    binding.sourcePlaylist.adapter = adapter
                    val restoredLayout = playlistState
                    restoredLayout?.let { grid.onRestoreInstanceState(it) }
                    playlistState = null
                    selectedIndex = selectedIndex.coerceIn(0, playlistItems.lastIndex.coerceAtLeast(0))
                    if (playlistFocusPending && restoredLayout == null) grid.scrollToPosition(selectedIndex)
                } else {
                    val found = fetchPage(page)
                    if (!isCurrent(current)) return@launch
                    val embed = safeEmbed(page, found.embedUrl)
                    candidate = embed?.let { found.copy(embedUrl = it) }
                }
                scanned = true
                fetching = false
                render()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (!isCurrent(current)) return@launch
                fetching = false
                scanned = true
                error = R.string.source_results_error
                render()
            }
        }
    }
    private fun play() {
        val found = candidate ?: return
        if (fetching || resolving || launching) return
        resolving = true
        error = null
        val current = ++generation
        render()
        resolve(found.embedUrl, object : StreamResolver.StreamCallback {
            override fun onStreamResolved(m3u8Url: String) = runOnUiThread {
                if (!isCurrent(current)) return@runOnUiThread
                val target = VideoPlayerActivity.streamIntent(this@SourceResultsActivity, m3u8Url)
                if (target == null) resolveFailed(current) else {
                    generation++
                    resolving = false
                    launching = true
                    cancelResolver()
                    render()
                    startActivity(target)
                }
            }
            override fun onError(message: String) = runOnUiThread { resolveFailed(current) }
        })
    }
    private fun resolveFailed(current: Int) {
        if (!isCurrent(current)) return
        generation++
        resolving = false
        cancelResolver()
        error = R.string.url_failed
        render()
    }
    private fun render() {
        binding.sourceProgress.visibility = if (fetching || resolving) View.VISIBLE else View.GONE
        binding.sourceRetry.visibility = if (error != null && SubmittedUrlHistoryStore.validUrl(page) != null) View.VISIBLE else View.GONE
        binding.sourcePlaylist.visibility = if (tilvidsMode && tilvidsItems.isNotEmpty() || playlistMode && playlistItems.isNotEmpty() && !fetching) View.VISIBLE else View.GONE
        binding.sourceMore.visibility = if (tilvidsMode && tilvidsMore && tilvidsPage < 5 && !fetching && !resolving && !launching && error == null) View.VISIBLE else View.GONE
        (binding.sourcePlaylist.adapter as? M3uCatalogAdapter)?.setBusy(launching || fetching)
        (binding.sourcePlaylist.adapter as? TilvidsAdapter)?.setBusy(launching || fetching || resolving)
        val imagesEnabled = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !launching &&
            binding.sourcePlaylist.visibility == View.VISIBLE
        (binding.sourcePlaylist.adapter as? M3uCatalogAdapter)?.setImagesEnabled(imagesEnabled)
        (binding.sourcePlaylist.adapter as? TilvidsAdapter)?.setImagesEnabled(imagesEnabled)
        binding.sourceResultCard.visibility = if (candidate != null) View.VISIBLE else View.GONE
        binding.sourceResultCard.isEnabled = !fetching && !resolving && !launching
        binding.sourceResultTitle.text = candidate?.title.orEmpty()
        binding.sourceResultCard.contentDescription = candidate?.title
        binding.sourceStatus.setText(when {
            error != null -> error!!
            fetching -> if (tilvidsMode) R.string.source_tilvids_loading else if (playlistMode) R.string.source_playlist_loading else R.string.source_results_loading
            resolving -> R.string.url_resolving
            tilvidsMode && tilvidsPage >= 5 -> R.string.source_tilvids_limit
            tilvidsMode && tilvidsItems.isEmpty() -> R.string.source_tilvids_empty
            tilvidsMode -> R.string.source_results_ready
            playlistMode && playlistItems.size >= M3uCatalogRepository.MAX_ITEMS -> R.string.source_playlist_limit
            playlistMode && playlistItems.isEmpty() -> R.string.source_playlist_empty
            candidate != null || playlistItems.isNotEmpty() -> R.string.source_results_ready
            else -> R.string.source_results_empty
        })
        restorePlaylistFocus()
    }
    private fun playPlaylist(index: Int) {
        if (fetching || launching || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val item = playlistItems.getOrNull(index) ?: return
        val source = playlistSource?.takeIf { it == registeredSource() }
        val target = ArchivePlayerActivity.sourceStreamIntent(this, source, HomeSources.playlistItem(item)) ?: return
        selectedIndex = index
        playlistState = grid.onSaveInstanceState()
        playlistFocusPending = true
        launching = true
        render()
        startActivity(target)
    }

    private fun registeredSource() = HomeSources.fromUrl(page)?.takeIf { it.provider != HomeProvider.WEB }?.let { selected ->
        runCatching { SourceRegistryStore(applicationContext).enabledSources().singleOrNull { it.key == selected.key } }.getOrNull()
    }
    private fun nearTilvidsEnd() = tilvidsItems.isNotEmpty() && grid.findLastVisibleItemPosition() >= tilvidsItems.size - grid.spanCount * 2
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (tilvidsMode && event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && event.action == KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0 && binding.sourcePlaylist.hasFocus() && nearTilvidsEnd() && error == null) loadTilvidsNext()
        return super.dispatchKeyEvent(event)
    }
    private fun cooldown(): Boolean {
        if (SystemClock.elapsedRealtime() >= retryAt) return false
        error = R.string.source_rate_limit
        render()
        return true
    }
    private fun providerFailure(failure: Exception) {
        if (failure is ArchiveFailure) {
            if (failure.kind == ArchiveErrorKind.RATE_LIMIT) retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 30) * 1000
            error = when (failure.kind) {
                ArchiveErrorKind.ACCESS -> R.string.source_access_error
                ArchiveErrorKind.UNAVAILABLE -> R.string.source_unavailable
                ArchiveErrorKind.RATE_LIMIT -> R.string.source_rate_limit
                else -> R.string.source_results_error
            }
        } else error = R.string.source_results_error
    }
    private fun loadTilvidsNext() {
        if (fetching || resolving || launching || !tilvidsMore || tilvidsPage >= 5 || cooldown()) return
        val current = ++generation
        val previousLayout = if (tilvidsItems.isNotEmpty()) grid.onSaveInstanceState() else playlistState
        if (binding.sourcePlaylist.hasFocus()) playlistFocusPending = true
        fetching = true
        error = null
        pendingVideo = null
        render()
        request = lifecycleScope.launch {
            try {
                // Recreate only the previously loaded page range; ordinary navigation loads one page.
                val targetPage = maxOf(tilvidsPage + 1, restoreTilvidsPages).coerceAtMost(5)
                do {
                    val result = loadTilvids(tilvidsPage)
                    if (!isCurrent(current)) return@launch
                    tilvidsItems = (tilvidsItems + result.items).distinctBy { it.uuid }.take(TilvidsRepository.MAX_ITEMS)
                    tilvidsPage++
                    tilvidsMore = result.hasMore && tilvidsPage < 5 && tilvidsItems.size < TilvidsRepository.MAX_ITEMS
                } while (tilvidsPage < targetPage && tilvidsMore)
                if (!isCurrent(current)) return@launch
                tilvidsItems.firstNotNullOfOrNull { video ->
                    video.posterUrl?.takeIf { SubmittedUrlHistoryStore.persistableCover(it) != null && TilvidsRepository.thumbnailUrl(it) != null }
                }?.let { SubmittedUrlHistoryStore(this@SourceResultsActivity).rememberCover(page, it) }
                binding.sourcePlaylist.adapter = TilvidsAdapter(tilvidsItems, lifecycleScope, { loadThumbnail(it, true) }, { index ->
                    if (!playlistFocusPending) {
                        selectedIndex = index
                        selectedVideoId = tilvidsItems.getOrNull(index)?.uuid
                    }
                }, { index -> tilvidsItems.getOrNull(index)?.let { playTilvids(it) } })
                val restored = previousLayout
                restored?.let { grid.onRestoreInstanceState(it) }
                playlistState = null
                selectedIndex = tilvidsItems.indexOfFirst { it.uuid == selectedVideoId }.takeIf { it >= 0 }
                    ?: selectedIndex.coerceIn(0, tilvidsItems.lastIndex.coerceAtLeast(0))
                selectedVideoId = tilvidsItems.getOrNull(selectedIndex)?.uuid
                if (playlistFocusPending && restored == null) grid.scrollToPosition(selectedIndex)
                fetching = false
                scanned = true
                render()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (!isCurrent(current)) return@launch
                fetching = false
                scanned = true
                providerFailure(failure)
                render()
            }
        }
    }
    private fun playTilvids(video: TilvidsVideo) {
        if (fetching || resolving || launching || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        pendingVideo = video
        selectedVideoId = video.uuid
        selectedIndex = tilvidsItems.indexOfFirst { it.uuid == video.uuid }.coerceAtLeast(0)
        if (cooldown()) return
        // Disabling the selected card during detail lookup can move window focus elsewhere.
        playlistFocusPending = true
        resolving = true
        error = null
        val current = ++generation
        render()
        request = lifecycleScope.launch {
            try {
                val source = registeredSource()
                val url = resolveTilvids(video.uuid)
                if (!isCurrent(current)) return@launch
                val item = HomeSources.tilvidsItem(video) ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                val target = ArchivePlayerActivity.sourceStreamIntent(this@SourceResultsActivity,
                    source?.takeIf { it == registeredSource() }, item, url)
                    ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                generation++
                resolving = false
                launching = true
                pendingVideo = null
                playlistFocusPending = true
                render()
                startActivity(target)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (!isCurrent(current)) return@launch
                resolving = false
                providerFailure(failure)
                render()
            }
        }
    }
    private fun restorePlaylistFocus() {
        if (!playlistFocusPending || launching || fetching || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !binding.sourcePlaylist.isAttachedToWindow || binding.sourcePlaylist.isInTouchMode) return
        val index = if (tilvidsMode) tilvidsItems.indexOfFirst { it.uuid == selectedVideoId }.takeIf { it >= 0 } ?: selectedIndex else selectedIndex
        val view = grid.findViewByPosition(index) ?: return
        if (!view.isLaidOut || view.isLayoutRequested) return
        if (view.requestFocus()) playlistFocusPending = false
    }
    override fun onUserInteraction() { playlistFocusPending = false; super.onUserInteraction() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) restorePlaylistFocus() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("selectedIndex", selectedIndex)
        outState.putString("selectedVideoId", selectedVideoId)
        outState.putLong("retryAt", retryAt)
        outState.putInt("tilvidsPages", tilvidsPage.coerceAtLeast(1))
        outState.putBoolean("playlistFocus", playlistFocusPending || binding.sourcePlaylist.hasFocus())
        outState.putParcelable("playlistState", grid.onSaveInstanceState())
        super.onSaveInstanceState(outState)
    }
    private fun cancel() {
        forwardGesture = false
        generation++
        request?.cancel()
        cancelResolver()
        fetching = false
        resolving = false
    }
    override fun onStop() {
        (binding.sourcePlaylist.adapter as? M3uCatalogAdapter)?.setImagesEnabled(false)
        (binding.sourcePlaylist.adapter as? TilvidsAdapter)?.setImagesEnabled(false)
        cancel(); launching = false; super.onStop()
    }
    override fun onDestroy() { binding.sourcePlaylist.adapter = null; cancel(); super.onDestroy() }
    companion object {
        private const val EXTRA_PAGE = "com.beswatch.app.SOURCE_PAGE"
        fun intent(context: Context, page: String) = Intent(context, SourceResultsActivity::class.java).putExtra(EXTRA_PAGE, page)
        internal fun safeEmbed(page: String, embed: String): String? = runCatching {
            if (embed.isBlank()) null else SubmittedUrlHistoryStore.validUrl(URI(page).resolve(embed.trim()).toString())
        }.getOrNull()
        internal fun displayAddress(page: String): String = runCatching {
            val valid = SubmittedUrlHistoryStore.validUrl(page) ?: return@runCatching ""
            val uri = URI(valid)
            uri.host + uri.rawPath.orEmpty().ifEmpty { "/" }
        }.getOrDefault("")
    }
}
