package com.beswatch.app.ui.web

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import com.beswatch.app.BuildConfig
import com.beswatch.app.R
import com.beswatch.app.data.library.EpisodeTitleFormatter
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.library.SeriesResumeStore
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.WebPageCatalog
import com.beswatch.app.data.web.WebProviderProfile
import com.beswatch.app.data.web.WebProviders
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Manual media keys reuse the existing page video bridge: the same play/pause/toggle and ±10 s
 * scripts the D-pad path already runs. No MediaSession or new bridge is introduced.
 */
internal enum class WebPlayerCommand(val script: String) {
    PLAY("(function(){var v=document.querySelector('video');if(v){v.play();}})()"),
    PAUSE("(function(){var v=document.querySelector('video');if(v){v.pause();}})()"),
    TOGGLE("(function(){var v=document.querySelector('video');if(v){if(v.paused){v.play();}else{v.pause();}}})()"),
    SEEK_BACKWARD("(function(){var v=document.querySelector('video');if(v){v.currentTime=Math.max(0,v.currentTime-10);}})()"),
    SEEK_FORWARD("(function(){var v=document.querySelector('video');if(v){v.currentTime=v.currentTime+10;}})()"),
}

/** Pure keyboard mapping; key-up and held-key repeats are consumed without replaying the command. */
internal object WebPlaybackKeyMapper {
    private val mediaKeys = setOf(
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_MEDIA_REWIND,
    )

    fun isMediaKey(keyCode: Int): Boolean = keyCode in mediaKeys

    fun commandFor(keyCode: Int, action: Int, repeatCount: Int): WebPlayerCommand? {
        if (action != KeyEvent.ACTION_DOWN || repeatCount != 0) return null
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> WebPlayerCommand.PLAY
            KeyEvent.KEYCODE_MEDIA_PAUSE -> WebPlayerCommand.PAUSE
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> WebPlayerCommand.TOGGLE
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> WebPlayerCommand.SEEK_FORWARD
            KeyEvent.KEYCODE_MEDIA_REWIND -> WebPlayerCommand.SEEK_BACKWARD
            else -> null
        }
    }
}

/**
 * Production player-only WebView.
 *
 * The page is validated against a stored, user-confirmed FilmSource (or the reviewed legacy page
 * catalog); arbitrary URLs, providers and hosts are rejected. The provider-owned iframe URL is
 * read from the parent DOM only, never from a cross-origin frame or a hidden media URL.
 */
open class WebPlaybackActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var webView: WebView
    private lateinit var errorView: TextView
    private var customView: View? = null
    private var fullscreenHost: FrameLayout? = null
    private var loadedPageUrl: String? = null
    private var embedStarted = false
    private var embedAttempts = 0
    private var activeProvider: WebProviderProfile = WebProviders.FULLHD
    private var playbackSubject: PlaybackSubject? = null
    private var nextEpisodeButton: Button? = null
    private var subtitleButton: Button? = null
    private var subtitleOverlay: TextView? = null
    private var loadingOverlay: TextView? = null
    private var retryButton: Button? = null
    private var retryInFlight = false
    private var retryStartPositionMs: Long? = null
    private val health = WebPlaybackHealth()
    private var trCues: List<WebVttCue> = emptyList()
    private var enCues: List<WebVttCue> = emptyList()
    private var subtitleLanguage: String? = null
    private var subtitleLoadStarted = false
    private var lastObservedPositionMs = 0L
    private val mediaProbeHandler = Handler(Looper.getMainLooper())
    private var mediaProbeRunning = false
    private var resumeApplied = false
    private var lastProgressSave = 0L

    private val startPositionMs: Long
        get() = intent.getLongExtra(EXTRA_START_POSITION_MS, 0L).coerceAtLeast(0L)

    /** A retry resumes from where the stall was observed; otherwise the original intent applies. */
    private val requestedStartPositionMs: Long
        get() = retryStartPositionMs ?: startPositionMs
    private val hasStartPositionRequest: Boolean
        get() = retryStartPositionMs != null || intent.hasExtra(EXTRA_START_POSITION_MS)
    private val tmdbId: Int
        get() = intent.getIntExtra(EXTRA_TMDB_ID, 0)
    private val mediaTitle: String
        get() = intent.getStringExtra(EXTRA_TITLE).orEmpty()
    private val mediaPoster: String?
        get() = intent.getStringExtra(EXTRA_POSTER)?.takeIf { it.isNotBlank() }

    private val mediaProbe = object : Runnable {
        override fun run() {
            if (!mediaProbeRunning) return
            webView.evaluateJavascript(PROBE_SCRIPT) { result ->
                Log.i(TAG, "media probe $result")
                handleMediaProbe(result)
            }
            mediaProbeHandler.postDelayed(this, 2_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        errorView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        root.addView(webView)
        subtitleOverlay = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(180, 0, 0, 0))
            setPadding(20, 8, 20, 8)
            maxLines = 3
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply { bottomMargin = (150 * resources.displayMetrics.density).toInt() }
        }
        root.addView(subtitleOverlay)
        val density = resources.displayMetrics.density
        loadingOverlay = TextView(this).apply {
            text = getString(R.string.web_player_loading)
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(180, 0, 0, 0))
            setPadding((20 * density).toInt(), (8 * density).toInt(), (20 * density).toInt(), (8 * density).toInt())
            maxLines = 1
            isFocusable = false
            isClickable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
        }
        root.addView(loadingOverlay)
        root.addView(errorView)
        retryButton = Button(this).apply {
            text = getString(R.string.web_player_retry)
            contentDescription = text
            isFocusable = true
            isFocusableInTouchMode = true
            setTextColor(Color.WHITE)
            textSize = 14f
            minWidth = 0
            minHeight = 0
            setPadding((24 * density).toInt(), 0, (24 * density).toInt(), 0)
            setBackgroundResource(R.drawable.catalog_card_background)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (56 * density).toInt(),
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply { bottomMargin = (120 * density).toInt() }
            setOnClickListener { retryPlayback() }
        }
        root.addView(retryButton)
        setContentView(root)
        applyHealthUi()
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
        CookieManager.getInstance().setAcceptCookie(true)
        configureWebView()
        webView.requestFocus()
        webView.visibility = View.INVISIBLE
        validateAndLoad()
    }

    private fun validateAndLoad() {
        val token = intent.getStringExtra(EXTRA_PAGE_TOKEN)
        val page = WebPlaybackPageStore.get(token)
        if (page != null) {
            activeProvider = WebProviders.byId(page.providerId) ?: run {
                showError(getString(R.string.web_player_unverified)); return
            }
            val expected = activeProvider.sanitizePageUrl(page.pageUrl)
            val suppliedPage = intent.getStringExtra(EXTRA_URL)
            if (expected == null || suppliedPage != expected ||
                activeProvider.playbackStrategies.none { it == com.beswatch.app.data.web.PlaybackStrategy.WEBVIEW_EMBED }
            ) {
                showError(getString(R.string.web_player_unverified)); return
            }
            playbackSubject = page.subject
            if (page.subject is PlaybackSubject.SeriesEpisode) {
                SeriesResumeStore(this).save(
                    page.subject.seriesId,
                    page.subject.seasonNumber,
                    page.subject.episodeNumber,
                )
                installSeriesControls()
            }
            loadPage(expected)
            return
        }
        if (tmdbId <= 0) {
            showError(getString(R.string.web_player_unverified)); return
        }
        val supplied = intent.getStringExtra(EXTRA_URL)
        val sourceId = intent.getStringExtra(EXTRA_SOURCE_ID)
        val source = sourceId?.let { FilmSourceStore(this).findById(it) }
        val allowUnconfirmed = intent.getBooleanExtra(EXTRA_ALLOW_UNCONFIRMED, false) &&
            (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK) ==
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
        val expectedUrl: String?
        if (source != null) {
            if (source.tmdbId != tmdbId || !source.filmMatchVerified ||
                (!source.playbackUserConfirmed && !allowUnconfirmed)
            ) {
                showError(getString(R.string.web_player_unverified)); return
            }
            activeProvider = WebProviders.byId(source.providerId) ?: run {
                showError(getString(R.string.web_player_unverified)); return
            }
            expectedUrl = activeProvider.sanitizePageUrl(source.pageUrl)
        } else {
            val page = WebPageCatalog.findByTmdbId(resources, tmdbId) ?: run {
                showError(getString(R.string.web_player_unverified)); return
            }
            activeProvider = WebProviders.FULLHD
            expectedUrl = page.pageUrl
        }
        if (expectedUrl == null || supplied != expectedUrl ||
            activeProvider.sanitizePageUrl(expectedUrl) == null
        ) {
            showError(getString(R.string.web_player_unverified)); return
        }
        playbackSubject = PlaybackSubject.Movie(tmdbId)
        loadPage(expectedUrl)
    }

    private fun configureWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setGeolocationEnabled(false)
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val target = request?.url?.toString() ?: return true
                return !WebPlaybackPolicy.navigationAllowed(target, activeProvider)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                val target = url.orEmpty()
                if ((target.startsWith("http://") || target.startsWith("https://")) &&
                    !WebPlaybackPolicy.navigationAllowed(target, activeProvider)
                ) {
                    showError(getString(R.string.web_player_redirect_blocked))
                    view?.stopLoading()
                    return
                }
                Log.i(TAG, "page started $target")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val target = url.orEmpty()
                Log.i(TAG, "page finished $target")
                if (activeProvider.isPlayerUrl(target)) {
                    showPlayer()
                } else if (!embedStarted) {
                    extractPlayerEmbed()
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame != true) return
                showError(getString(R.string.web_player_load_failed, error?.errorCode ?: 0))
                Log.i(TAG, "main frame error ${error?.errorCode} ${request.url}")
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: android.webkit.WebResourceResponse?,
            ) {
                if (request?.isForMainFrame != true) return
                Log.i(TAG, "main frame HTTP ${errorResponse?.statusCode} ${request.url}")
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: android.webkit.ConsoleMessage?): Boolean {
                Log.i(TAG, "console ${message?.message()}")
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden(); return
                }
                customView = view
                val host = FrameLayout(this@WebPlaybackActivity).apply {
                    setBackgroundColor(Color.BLACK)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
                host.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER,
                    ),
                )
                fullscreenHost = host
                (window.decorView as ViewGroup).addView(host)
                webView.visibility = View.INVISIBLE
                hideSystemBars()
            }

            override fun onHideCustomView() = hideCustomView()

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.deny()
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?,
            ) {
                callback?.invoke(origin, false, false)
            }
        }
    }

    private fun loadPage(url: String) {
        errorView.visibility = View.GONE
        loadedPageUrl = url
        embedStarted = false
        embedAttempts = 0
        webView.visibility = View.INVISIBLE
        webView.loadUrl(url)
    }

    /**
     * Only the public iframe src/data-src from the provider page is read. Cross-origin frame DOM,
     * media URLs, tokens and cookies remain untouched.
     */
    private fun extractPlayerEmbed() {
        if (embedStarted) return
        webView.evaluateJavascript(
            """
            (function () {
              var selected = document.querySelector('${activeProvider.playerFrameSelector}');
              var frames = Array.from(document.querySelectorAll('iframe'));
              if (selected && frames.indexOf(selected) < 0) frames.unshift(selected);
              return JSON.stringify({
                title: document.title,
                frames: frames.map(function (frame) {
                  var value = frame.getAttribute('data-src') || frame.src || '';
                  return value === 'about:blank' ? '' : value;
                }).filter(function (value) { return value; })
              });
            })()
            """.trimIndent(),
        ) { value ->
            if (embedStarted) return@evaluateJavascript
            val payload = runCatching {
                val inner = JSONTokener(value ?: "{}").nextValue() as? String ?: return@runCatching null
                JSONObject(inner)
            }.getOrNull()
            val array = payload?.optJSONArray("frames") ?: JSONArray()
            val candidates = (0 until array.length()).mapNotNull {
                array.optString(it).takeIf(String::isNotBlank)
            }
            val candidate = candidates.firstOrNull {
                activeProvider.isPlayerUrl(it) &&
                    WebPlaybackPolicy.navigationAllowed(it, activeProvider)
            }.orEmpty()
            if (candidate.isNotEmpty()) {
                embedStarted = true
                webView.loadUrl(
                    candidate,
                    mapOf("Referer" to (loadedPageUrl ?: "")),
                )
            } else if (++embedAttempts < 10) {
                webView.postDelayed({ extractPlayerEmbed() }, 500)
            } else {
                showError(getString(R.string.web_player_embed_not_found))
            }
        }
    }

    private fun installSeriesControls() {
        if (nextEpisodeButton != null) return
        val density = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(210, 18, 18, 18))
        }
        fun control(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            contentDescription = label
            isFocusable = true
            isFocusableInTouchMode = true
            setTextColor(Color.WHITE)
            textSize = 12f
            minWidth = 0
            minHeight = 0
            setPadding((18 * density).toInt(), 0, (18 * density).toInt(), 0)
            setBackgroundResource(R.drawable.catalog_card_background)
            setOnClickListener { action() }
            row.addView(this)
        }
        subtitleButton = control(getString(R.string.web_player_subtitle)) { cycleSubtitle() }
        nextEpisodeButton = control(getString(R.string.web_player_next_episode)) {
            finishForNextEpisode()
        }
        root.addView(
            row,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                (56 * density).toInt(),
                Gravity.BOTTOM or Gravity.END,
            ).apply {
                rightMargin = (24 * density).toInt()
                bottomMargin = (88 * density).toInt()
            },
        )
    }

    private fun finishForNextEpisode() {
        saveProgress(lastObservedPositionMs)
        setResult(
            RESULT_OK,
            android.content.Intent().putExtra(RESULT_NAV, NAV_NEXT),
        )
        finish()
    }

    private fun progressTitle(): String? {
        val title = mediaTitle.takeIf { it.isNotBlank() } ?: return null
        return if (playbackSubject is PlaybackSubject.SeriesEpisode) {
            EpisodeTitleFormatter.baseTitle(title).takeIf { it.isNotBlank() }
        } else {
            title
        }
    }

    private fun saveProgress(position: Long) {
        val subject = playbackSubject ?: return
        if (position <= 0) return
        val title = progressTitle()
        Thread {
            val store = TmdbLibraryStore(this@WebPlaybackActivity)
            runBlocking {
                when (subject) {
                    is PlaybackSubject.Movie -> store.saveMovieProgress(
                        subject.tmdbId,
                        position,
                        title,
                        mediaPoster,
                    )
                    is PlaybackSubject.SeriesEpisode -> store.saveEpisodeProgress(
                        subject.seriesId,
                        subject.seasonNumber,
                        subject.episodeNumber,
                        position,
                        title,
                        mediaPoster,
                    )
                }
            }
            Log.i(TAG, "progress save ${subject.libraryKey} positionMs=$position")
        }.start()
    }

    private fun showPlayer() {
        webView.visibility = View.VISIBLE
        errorView.visibility = View.GONE
        webView.requestFocus()
        hideSystemBars()
        retryInFlight = false
        health.reset()
        applyHealthUi()
        if (playbackSubject is PlaybackSubject.SeriesEpisode) loadSubtitlesIfNeeded()
        if (!mediaProbeRunning) {
            mediaProbeRunning = true
            mediaProbeHandler.postDelayed(mediaProbe, 2_000)
        }
    }

    private fun loadSubtitlesIfNeeded() {
        if (subtitleLoadStarted) return
        subtitleLoadStarted = true
        Log.i(TAG, "subtitle load start subject=$playbackSubject")
        webView.evaluateJavascript(
            """(function(){var h=document.documentElement.innerHTML;var t=/trUrl\s*:\s*'([^']+)'/.exec(h);var e=/enUrl\s*:\s*'([^']+)'/.exec(h);return JSON.stringify({tr:t?t[1]:'',en:e?e[1]:''});})()""",
        ) { value ->
            Log.i(TAG, "subtitle url payload length=${value?.length ?: -1}")
            val payload = runCatching {
                val inner = JSONTokener(value ?: "{}").nextValue() as? String ?: return@runCatching null
                JSONObject(inner)
            }.getOrNull() ?: return@evaluateJavascript
            val tr = validateSubtitleUrl(payload.optString("tr"))
            val en = validateSubtitleUrl(payload.optString("en"))
            if (tr == null && en == null) {
                Log.i(TAG, "no provider subtitle URLs")
                return@evaluateJavascript
            }
            Thread {
                val trCues = tr?.let(::downloadCues).orEmpty()
                val enCues = en?.let(::downloadCues).orEmpty()
                runOnUiThread {
                    this.trCues = trCues
                    this.enCues = enCues
                    Log.i(TAG, "subtitle cues tr=${trCues.size} en=${enCues.size}")
                    disableProviderTextTracks()
                }
            }.start()
        }
    }

    private fun validateSubtitleUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val uri = runCatching { java.net.URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true)) return null
        if (uri.host?.lowercase() != "storage.diziyou.one") return null
        if (!uri.path.orEmpty().startsWith("/subtitles/")) return null
        if (!uri.path.orEmpty().endsWith(".vtt")) return null
        return uri.toString()
    }

    private fun downloadCues(url: String): List<WebVttCue> = runCatching {
        val connection = java.net.URI(url).toURL().openConnection() as java.net.HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 BESWatch")
            if (connection.responseCode !in 200..299) return emptyList()
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                WebVttParser.parse(reader.readText())
            }
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(emptyList())

    private fun cycleSubtitle() {
        if (trCues.isEmpty() && enCues.isEmpty()) {
            loadSubtitlesIfNeeded()
            return
        }
        subtitleLanguage = when (subtitleLanguage) {
            null -> "tr"
            "tr" -> "en"
            else -> null
        }
        val label = when (subtitleLanguage) {
            "tr" -> getString(R.string.web_player_subtitle_turkish)
            "en" -> getString(R.string.web_player_subtitle_english)
            else -> getString(R.string.web_player_subtitle_off)
        }
        subtitleButton?.text = getString(R.string.web_player_subtitle_active, label)
        disableProviderTextTracks()
        renderSubtitleAt(lastObservedPositionMs / 1000.0)
        Log.i(TAG, "subtitle selected=${subtitleLanguage ?: "off"}")
    }

    private fun disableProviderTextTracks() {
        webView.evaluateJavascript(
            "(function(){var p=window.videojs&&(videojs.getPlayer?videojs.getPlayer('diziyou'):null);" +
                "var l=p?p.textTracks():document.querySelector('video').textTracks;" +
                "if(l){for(var i=0;i<l.length;i++){if(l[i].kind==='subtitles'||l[i].kind==='captions')l[i].mode='disabled';}};return true;})()",
        ) { }
    }

    private fun renderSubtitleAt(seconds: Double) {
        val view = subtitleOverlay ?: return
        val language = subtitleLanguage
        if (language == null) {
            view.visibility = View.GONE
            return
        }
        val cues = if (language == "tr") trCues else enCues
        val cue = WebVttParser.activeAt(cues, (seconds * 1000).toLong())
        if (cue == null) {
            view.visibility = View.GONE
        } else {
            view.text = cue.text
            view.visibility = View.VISIBLE
            Log.i(TAG, "subtitle visible lang=$language cue=${cue.startMillis}-${cue.endMillis} text=${cue.text}")
        }
    }

    private fun handleMediaProbe(raw: String?) {
        val decoded = runCatching {
            val inner = JSONTokener(raw ?: "null").nextValue() as? String ?: return
            JSONObject(inner)
        }.getOrNull() ?: return
        val time = decoded.optDouble("t", 0.0)
        val duration = decoded.optDouble("d", 0.0)
        val paused = decoded.optBoolean("p", true)
        val ready = decoded.optInt("s", 0)
        // A confirmed ERROR is cleared only by the manual retry, never by a later probe.
        if (health.state == WebPlaybackHealthState.ERROR) return
        val errorCode = decoded.optInt("e", 0)
        health.update(
            paused = paused,
            readyState = ready,
            timeMs = (time * 1000).toLong(),
            errorCode = errorCode,
        )
        if (errorCode != 0) {
            showError(getString(R.string.web_player_load_failed, errorCode))
            return
        }
        applyHealthUi()
        if (duration <= 60.0 || ready < 1) return
        lastObservedPositionMs = (time * 1000).toLong()
        renderSubtitleAt(time)
        if (subtitleLanguage == null) disableProviderTextTracks()
        val requestedStart = requestedStartPositionMs
        val hasStartRequest = hasStartPositionRequest
        if (!resumeApplied && hasStartRequest && duration * 1000 > requestedStart + 5_000) {
            resumeApplied = true
            val seconds = requestedStart / 1000.0
            webView.evaluateJavascript(
                "(function(){var v=document.querySelector('video');if(v){v.currentTime=$seconds;v.play();return v.currentTime;}})()",
            ) { Log.i(TAG, "resume seek to ${requestedStart}ms result=$it") }
        }
        if (time <= 5.0) return
        if (hasStartRequest && requestedStart > 5_000 &&
            time * 1000 + 3_000 < requestedStart
        ) {
            return
        }
        if (hasStartRequest && requestedStart < 5_000 && time > 30.0) {
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (!paused && now - lastProgressSave >= 5_000) {
            lastProgressSave = now
            saveProgress((time * 1000).toLong())
        }
    }

    /** Reflects the current pure health state onto the transient overlay and the retry action. */
    private fun applyHealthUi() {
        val state = health.state
        loadingOverlay?.visibility =
            if (state == WebPlaybackHealthState.BUFFERING || state == WebPlaybackHealthState.STALLED) {
                View.VISIBLE
            } else {
                View.GONE
            }
        val retry = retryButton ?: return
        val shouldShow =
            (state == WebPlaybackHealthState.STALLED || state == WebPlaybackHealthState.ERROR) &&
                loadedPageUrl != null && !retryInFlight
        retry.isEnabled = !retryInFlight
        if (retry.isVisible == shouldShow) return
        val hadFocus = retry.hasFocus()
        retry.isVisible = shouldShow
        if (shouldShow) {
            val focus = currentFocus
            if (state == WebPlaybackHealthState.ERROR) {
                // The player surface is hidden on ERROR; the retry action is the only D-pad target.
                retry.requestFocus()
            } else if (webView.hasFocus() || (focus == null && webView.visibility == View.VISIBLE)) {
                // STALLED keeps the normal play controls untouched: only take focus from the surface.
                retry.requestFocus()
            }
        } else if (hadFocus) {
            restorePlayerFocus()
        }
    }

    /** Returns focus to the player surface when the retry action disappears. */
    internal open fun restorePlayerFocus() {
        webView.requestFocus()
    }

    /** Exactly one manual attempt: reloads only the already-validated page URL and its embed. */
    internal fun retryPlayback() {
        if (retryInFlight) return
        val url = loadedPageUrl ?: return
        retryInFlight = true
        retryStartPositionMs = lastObservedPositionMs.takeIf { it > 0L }
        resumeApplied = false
        health.reset()
        applyHealthUi()
        executeRetryLoad(url)
    }

    /** Test seam for the validated-page retry load; production delegates to [loadPage]. */
    internal open fun executeRetryLoad(url: String) {
        loadPage(url)
    }

    private fun showError(message: String) {
        webView.visibility = View.INVISIBLE
        errorView.text = message
        errorView.visibility = View.VISIBLE
        retryInFlight = false
        health.reset(WebPlaybackHealthState.ERROR)
        applyHealthUi()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun hideCustomView() {
        val host = fullscreenHost ?: return
        (window.decorView as ViewGroup).removeView(host)
        fullscreenHost = null
        customView = null
        webView.visibility = View.VISIBLE
        hideSystemBars()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (WebPlaybackKeyMapper.isMediaKey(event.keyCode)) {
            WebPlaybackKeyMapper.commandFor(event.keyCode, event.action, event.repeatCount)
                ?.let(::executePlayerCommand)
            return true
        }
        val next = nextEpisodeButton
        val subtitle = subtitleButton
        val focused = currentFocus
        val retry = retryButton
        if (retry != null && retry.isShown && (focused === retry || retry.hasFocus())) {
            if (event.action == KeyEvent.ACTION_DOWN &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    event.keyCode == KeyEvent.KEYCODE_ENTER ||
                    event.keyCode == KeyEvent.KEYCODE_SPACE)
            ) {
                retryPlayback()
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)
            ) {
                // Keep focus on the only actionable control while the player is stalled/failed.
                return true
            }
        }
        if (focused === next || focused === subtitle) {
            if (event.action == KeyEvent.ACTION_DOWN &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    event.keyCode == KeyEvent.KEYCODE_ENTER ||
                    event.keyCode == KeyEvent.KEYCODE_SPACE)
            ) {
                focused?.performClick()
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                webView.requestFocus()
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
            ) {
                if (focused === next) subtitle?.requestFocus() else next?.requestFocus()
                return true
            }
        }
        if (next != null && event.action == KeyEvent.ACTION_DOWN &&
            event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && webView.hasFocus()
        ) {
            (subtitle ?: next).requestFocus()
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && webView.visibility == View.VISIBLE &&
            errorView.visibility != View.VISIBLE
        ) {
            val script = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE ->
                    WebPlayerCommand.TOGGLE.script
                KeyEvent.KEYCODE_DPAD_LEFT -> WebPlayerCommand.SEEK_BACKWARD.script
                KeyEvent.KEYCODE_DPAD_RIGHT -> WebPlayerCommand.SEEK_FORWARD.script
                else -> null
            }
            if (script != null) {
                webView.evaluateJavascript(script) { Log.i(TAG, "key ${event.keyCode} -> $it") }
                return true
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            if (customView != null) hideCustomView()
            saveProgress(lastObservedPositionMs)
            finish()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Runs one mapped bridge command; media keys stay inert until the player surface is visible. */
    internal open fun executePlayerCommand(command: WebPlayerCommand) {
        if (webView.visibility != View.VISIBLE || errorView.visibility == View.VISIBLE) return
        webView.evaluateJavascript(command.script) { Log.i(TAG, "media ${command.name} -> $it") }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (customView != null) hideCustomView()
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onDestroy() {
        mediaProbeRunning = false
        mediaProbeHandler.removeCallbacks(mediaProbe)
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TMDB_ID = "webview.tmdbId"
        const val EXTRA_URL = "webview.url"
        const val EXTRA_SOURCE_ID = "webview.sourceId"
        const val EXTRA_PROVIDER_ID = "webview.providerId"
        const val EXTRA_PLAYER_ONLY = "webview.playerOnly"
        const val EXTRA_START_POSITION_MS = "webview.startPositionMs"
        const val EXTRA_TITLE = "webview.title"
        const val EXTRA_POSTER = "webview.poster"
        const val EXTRA_PAGE_TOKEN = "webview.pageToken"
        const val EXTRA_ALLOW_UNCONFIRMED = "webview.allowUnconfirmed"
        const val RESULT_NAV = "web.playback.nav"
        const val NAV_NEXT = "next"
        const val TAG = "BESWatchWebPlayer"
        private const val PROBE_SCRIPT =
            """(function(){var v=document.querySelector('video');if(!v)return 'none';return JSON.stringify({t:v.currentTime||0,d:v.duration||0,p:v.paused,s:v.readyState,e:v.error?v.error.code:0,src:(v.currentSrc||'').slice(0,80),tt:Array.from(v.textTracks||[]).map(function(t){return {l:t.label,g:t.language,m:t.mode,k:t.kind};}),at:Array.from(v.audioTracks||[]).map(function(a){return {l:a.label,g:a.language,e:a.enabled};})});})()"""
    }
}
