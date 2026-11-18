package com.beswatch.app.ui.archive

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Parcelable
import android.view.View
import android.content.res.Configuration
import android.text.InputFilter
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchiveProgressStore
import com.beswatch.app.data.archive.ArchiveRepository
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.library.LibraryList
import com.beswatch.app.data.library.TmdbFavorite
import com.beswatch.app.data.library.TmdbLibraryKey
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.library.TmdbSeriesFavorite
import com.beswatch.app.ui.catalog.PosterGlow
import com.beswatch.app.ui.catalog.PosterGlowDrawable
import com.beswatch.app.databinding.ActivityArchiveMyListBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

open class ArchiveMyListActivity : AppCompatActivity() {
    private lateinit var binding: ActivityArchiveMyListBinding
    private lateinit var layout: GridLayoutManager
    private val store by lazy { ArchiveProgressStore.get(applicationContext) }
    private val tmdbLibraryStore by lazy { TmdbLibraryStore(applicationContext) }
    private var items = emptyList<ArchiveEntry>()
    private var allItems = emptyList<ArchiveEntry>()
    private var posterUrls: Map<String, String> = emptyMap()
    private var query = ""
    private var readError = false
    private var restoreRetryFocus = false
    private var request: Job? = null
    private var generation = 0
    private var busy = false
    private var launchingDetails = false
    private var glowFront: View? = null
    private var glowBack: View? = null
    private var glowTopIsFront = true
    private var glowHandler: android.os.Handler? = null
    private var glowPending: Runnable? = null
    private var selectedId: String? = null
    private var restoreFocusPending = false
    private var focusGeneration = -1
    private var layoutState: Parcelable? = null
    private val thumbnailLoader by lazy { ArchiveThumbnailLoader() }
    private val posterEnricher = com.beswatch.app.ui.catalog.PosterEnricher()
    private var imagesActive = false

    protected open suspend fun loadFavorites(): List<ArchiveEntry> = store.favorites()
    protected open val includeTmdbFavorites: Boolean get() = true
    protected open suspend fun loadMovieFavorites(): List<TmdbFavorite> = tmdbLibraryStore.favorites()
    protected open suspend fun loadSeriesFavorites(): List<TmdbSeriesFavorite> = tmdbLibraryStore.seriesFavorites()
    protected open suspend fun loadThumbnail(identifier: String): Bitmap? {
        posterUrls[identifier]?.let { url ->
            thumbnailLoader.loadUrl(url, sameOriginOnly = true)?.let { return it }
        }
        val entry = items.firstOrNull { it.identifier == identifier }
        val tmdb = entry?.let { posterEnricher.poster(it.title, it.date) }
        if (tmdb != null) thumbnailLoader.loadUrl(tmdb, sameOriginOnly = false)?.let { return it }
        return thumbnailLoader.load(identifier)
    }
    private val posterLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> restorePosterFocus() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchiveMyListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION) {
            val padding = (8 * resources.displayMetrics.density).toInt()
            binding.root.setPadding(binding.root.paddingLeft, padding, binding.root.paddingRight, padding)
        }
        ViewCompat.setAccessibilityHeading(binding.myListHeading, true)
        glowFront = findViewById(R.id.myListGlow)
        glowBack = findViewById(R.id.myListGlowBack)
        binding.root.viewTreeObserver.addOnGlobalFocusChangeListener { _, focused -> scheduleGlow(focused) }
        layout = GridLayoutManager(this, resources.getInteger(R.integer.catalog_columns))
        binding.myListItems.layoutManager = layout
        binding.myListItems.isSaveEnabled = false
        selectedId = savedInstanceState?.getString("selectedId")
        layoutState = savedInstanceState?.let { BundleCompat.getParcelable(it, "layoutState", Parcelable::class.java) }
        val focus = savedInstanceState?.getString("focus")
        restoreRetryFocus = focus == "retry"
        restoreFocusPending = selectedId != null && (focus == null || focus == "poster")
        binding.myListSearch.filters = arrayOf(InputFilter.LengthFilter(ArchiveRepository.MAX_TITLE_QUERY_LENGTH))
        binding.myListSearch.setText(savedInstanceState?.getString("query").orEmpty())
        query = ArchiveRepository.normalizeTitleQuery(binding.myListSearch.text.toString())
        val length = binding.myListSearch.length()
        binding.myListSearch.setSelection(savedInstanceState?.getInt("cursorStart", length)?.coerceIn(0, length) ?: length,
            savedInstanceState?.getInt("cursorEnd", length)?.coerceIn(0, length) ?: length)
        binding.myListSearch.doAfterTextChanged {
            val next = ArchiveRepository.normalizeTitleQuery(it.toString())
            if (next != query) {
                query = next
                selectedId = null
                layoutState = null
                restoreFocusPending = false
                layout.scrollToPositionWithOffset(0, 0)
                if (!busy && !readError) renderItems(generation)
            }
        }
        binding.myListSearchClear.setOnClickListener { binding.myListSearch.setText("") }
        binding.myListSearch.setOnEditorActionListener { _, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER || event?.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            if (action == EditorInfo.IME_ACTION_SEARCH || action == EditorInfo.IME_NULL && enter) {
                if (event == null || event.action == KeyEvent.ACTION_UP && !event.isCanceled)
                    getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(binding.myListSearch.windowToken, 0)
                true
            } else false
        }
        binding.myListSearch.setOnFocusChangeListener { _, focused -> if (focused) restoreFocusPending = false }
        binding.myListSearchClear.setOnFocusChangeListener { _, focused -> if (focused) restoreFocusPending = false }
        binding.myListBack.setOnClickListener { finish() }
        binding.myListRetry.setOnClickListener { refresh() }
        binding.root.addOnLayoutChangeListener(posterLayoutListener)
        binding.myListItems.addOnLayoutChangeListener(posterLayoutListener)
        binding.myListItems.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {
                view.addOnLayoutChangeListener(posterLayoutListener)
                restorePosterFocus()
            }
            override fun onChildViewDetachedFromWindow(view: View) { view.removeOnLayoutChangeListener(posterLayoutListener) }
        })
        binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) { restorePosterFocus() }
            override fun onViewDetachedFromWindow(view: View) = Unit
        })
        when (focus) {
            "search" -> binding.myListSearch.requestFocus()
            "clear" -> binding.myListSearchClear.requestFocus()
            else -> {
                // Cold start: the adapter does not exist until the first load, so keep restoration pending and
                // let restorePosterFocus() decide — it lands on the first poster when items arrive and falls
                // back to Back when the list is genuinely empty.
                restoreFocusPending = true
                restorePosterFocus()
                }
        }
    }

    override fun onResume() {
        super.onResume()
        imagesActive = true
        if (launchingDetails) restoreFocusPending = true
        launchingDetails = false
        refresh()
        restorePosterFocus()
    }

    private fun refresh() {
        request?.cancel()
        val current = ++generation
        if (binding.myListItems.hasFocus()) {
            restoreFocusPending = true
            layoutState = layout.onSaveInstanceState()
        }
        busy = true
        binding.myListItems.visibility = View.GONE
        updateImages()
        binding.myListProgress.visibility = View.VISIBLE
        binding.myListRetry.visibility = View.GONE
        binding.myListStatus.visibility = View.VISIBLE
        binding.myListStatus.setText(R.string.archive_my_list_loading)
        request = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            try {
                val archive = loadFavorites()
                val movies = if (includeTmdbFavorites) {
                    runCatching { loadMovieFavorites() }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val series = if (includeTmdbFavorites) {
                    runCatching { loadSeriesFavorites() }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val rows = LibraryList.merge(archive, movies, series)
                posterUrls = LibraryList.posters(rows)
                if (!isCurrent(current)) return@launch
                showItems(LibraryList.entries(rows), current)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (!isCurrent(current)) return@launch
                showError(R.string.archive_my_list_error)
            }
        }
        request?.start()
    }

    private fun showItems(saved: List<ArchiveEntry>, current: Int) {
        allItems = saved
        busy = false
        readError = false
        renderItems(current)
    }

    private fun renderItems(current: Int) {
        val saved = filterItems(allItems, query)
        items = saved
        binding.myListProgress.visibility = View.GONE
        binding.myListRetry.visibility = View.GONE
        // The heading already says "Listem"; only show a status when it adds information.
        val statusRes = when {
            allItems.isEmpty() -> R.string.archive_my_list_empty
            saved.isEmpty() -> R.string.archive_my_list_no_match
            else -> 0
        }
        binding.myListStatus.visibility = if (statusRes != 0) View.VISIBLE else View.GONE
        // Clear the text as well: a GONE view must not keep a stale message for later readers.
        binding.myListStatus.setText(if (statusRes != 0) getString(statusRes) else "")
        binding.myListItems.visibility = if (saved.isEmpty()) View.GONE else View.VISIBLE
        binding.myListItems.adapter = ArchiveMyListAdapter(saved, lifecycleScope, { loadThumbnail(it) }, { item ->
            if (!restoreFocusPending && item in items) selectedId = item.identifier
        }) { item ->
            if (!busy && !launchingDetails && item in items) {
                selectedId = item.identifier
                layoutState = layout.onSaveInstanceState()
                launchingDetails = true
                (binding.myListItems.adapter as? ArchiveMyListAdapter)?.setBusy(true)
                val movieId = TmdbLibraryStore.movieId(item.identifier)
                val seriesId = TmdbLibraryKey.seriesId(item.identifier)
                when {
                    movieId != null -> startActivity(
                        com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity.intent(this, movieId)
                    )
                    seriesId != null -> startActivity(
                        com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity.intent(this, seriesId)
                    )
                    else -> startActivity(ArchiveDetailsActivity.intent(this, item.identifier))
                }
            }
        }
        updateImages()
        focusGeneration = current
        layoutState?.let { layout.onRestoreInstanceState(it) }
        layoutState = null
        if (!restoreFocusPending) return
        val index = saved.indexOfFirst { it.identifier == selectedId }.takeIf { it >= 0 } ?: 0
        selectedId = saved.getOrNull(index)?.identifier
        if (saved.isNotEmpty()) layout.scrollToPosition(index)
        binding.myListItems.requestLayout()
        restorePosterFocus()
    }

    private fun restorePosterFocus() {
        if (!::binding.isInitialized || !restoreFocusPending || busy || !isCurrent(focusGeneration)) return
        // Input mode before attachment is provisional. Decide only when the real window/children exist.
        if (!binding.root.isAttachedToWindow || !binding.root.isLaidOut || binding.root.isInTouchMode) return
        if (items.isEmpty()) {
            val fallback = if (query.isNotEmpty()) binding.myListSearch else binding.myListBack
            if (fallback.requestFocus()) restoreFocusPending = false
            return
        }
        val recycler = binding.myListItems
        if (recycler.visibility != View.VISIBLE || recycler.isComputingLayout || recycler.isLayoutRequested) return
        val index = items.indexOfFirst { it.identifier == selectedId }
        if (index < 0) return
        val holder = recycler.findViewHolderForAdapterPosition(index) ?: return
        val poster = holder.itemView
        if (holder.bindingAdapter !== recycler.adapter || poster.tag != selectedId || !poster.isLaidOut || poster.isLayoutRequested) return
        if (poster.requestFocus()) restoreFocusPending = false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) restorePosterFocus()
    }

    private fun showError(message: Int) {
        readError = true
        busy = false
        (binding.myListItems.adapter as? ArchiveMyListAdapter)?.setBusy(false)
        binding.myListProgress.visibility = View.GONE
        // renderItems hides the status when content exists; an error must bring the explanation back.
        binding.myListStatus.visibility = View.VISIBLE
        binding.myListStatus.setText(message)
        binding.myListRetry.visibility = View.VISIBLE
        if (restoreRetryFocus) {
            binding.myListRetry.requestFocus()
            restoreRetryFocus = false
        }
        updateImages()
    }

    private fun updateImages() {
        (binding.myListItems.adapter as? ArchiveMyListAdapter)?.setImagesEnabled(
            imagesActive && !busy && binding.myListItems.visibility == View.VISIBLE)
    }

    private fun isCurrent(current: Int) = current == generation && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    override fun onUserInteraction() {
        restoreFocusPending = false
        super.onUserInteraction()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("query", binding.myListSearch.text.toString())
        outState.putInt("cursorStart", binding.myListSearch.selectionStart)
        outState.putInt("cursorEnd", binding.myListSearch.selectionEnd)
        outState.putString("focus", when {
            launchingDetails || binding.myListItems.hasFocus() -> "poster"
            binding.myListSearch.hasFocus() -> "search"
            binding.myListSearchClear.hasFocus() -> "clear"
            binding.myListRetry.hasFocus() -> "retry"
            else -> "back"
        })
        outState.putString("selectedId", selectedId)
        outState.putParcelable("layoutState", layoutState ?: layout.onSaveInstanceState())
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        imagesActive = false
        updateImages()
        generation++
        request?.cancel()
        super.onStop()
    }

    companion object {
        private const val GLOW_SETTLE_MILLIS = 450L
        private const val GLOW_FADE_MILLIS = 300
        private const val GLOW_ALPHA = 0.72f
        internal fun filterItems(items: List<ArchiveEntry>, query: String): List<ArchiveEntry> {
            val locale = Locale("tr", "TR")
            val needle = ArchiveRepository.normalizeTitleQuery(query).lowercase(locale)
            return if (needle.isEmpty()) items else items.filter {
                it.title.map { character -> if (character.isWhitespace() || character.isISOControl()) ' ' else character }
                    .joinToString("").trim().replace(Regex(" +"), " ").lowercase(locale).contains(needle)
            }
        }
        fun intent(context: Context) = Intent(context, ArchiveMyListActivity::class.java)
    }
    /** Same ambient behaviour as Home: settle first, then cross-fade the poster's colour. */
    private fun scheduleGlow(focused: View?) {
        val front = glowFront ?: return
        val back = glowBack
        glowPending?.let { glowHandler?.removeCallbacks(it) }
        val handler = glowHandler ?: android.os.Handler(android.os.Looper.getMainLooper()).also { glowHandler = it }
        val task = Runnable {
            val colour = PosterGlow.swatch(posterBitmap(focused))
            val incoming = if (glowTopIsFront) back else front
            val outgoing = if (glowTopIsFront) front else back
            if (colour == null) {
                val top = if (glowTopIsFront) front else back
                top?.let { animateAlpha(it, 0f) }
                return@Runnable
            }
            if (incoming == null) {
                front.background = PosterGlowDrawable(colour)
                animateAlpha(front, GLOW_ALPHA)
                return@Runnable
            }
            incoming.background = PosterGlowDrawable(colour)
            incoming.alpha = 0f
            animateAlpha(incoming, GLOW_ALPHA)
            outgoing?.let { animateAlpha(it, 0f) }
            glowTopIsFront = !glowTopIsFront
        }
        glowPending = task
        handler.postDelayed(task, GLOW_SETTLE_MILLIS)
    }

    private fun animateAlpha(view: View, target: Float) {
        val scale = runCatching {
            android.provider.Settings.Global.getFloat(
                contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            )
        }.getOrDefault(1f)
        view.animate().cancel()
        if (scale == 0f) view.alpha = target
        else view.animate().alpha(target).setDuration(GLOW_FADE_MILLIS.toLong()).start()
    }

    private fun posterBitmap(focused: View?): android.graphics.Bitmap? {
        val image = focused?.findViewById<android.widget.ImageView?>(R.id.myListImage) ?: return null
        val drawable = image.drawable ?: return null
        if (drawable is android.graphics.drawable.BitmapDrawable) return drawable.bitmap
        val width = image.width.takeIf { it > 0 } ?: 96
        val height = image.height.takeIf { it > 0 } ?: 96
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(android.graphics.Canvas(bitmap))
        return bitmap
    }

}
