package com.beswatch.app.debug

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.Gravity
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
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.WebPageCatalog
import com.beswatch.app.data.web.WebProviderProfile
import com.beswatch.app.data.web.WebProviders
import com.beswatch.app.data.library.TmdbLibraryStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONTokener

/**
 * Debug-only player prototype.
 *
 * Default mode is a full-screen, chrome-free player: the fullhdfilm page is loaded invisibly only
 * to obtain its provider-owned iframe URL, then that embed is loaded directly. It does not crop the
 * site, overlay a fake fullscreen layer, read cross-origin frame DOM, extract a media URL, or inject
 * cookies. Debug tools are available only with EXTRA_DEBUG_TOOLS.
 */
class WebViewPrototypeActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var webView: WebView
    private lateinit var errorView: TextView
    private var debugStatus: TextView? = null
    private var customView: View? = null
    private var fullscreenHost: FrameLayout? = null
    private var loadedPageUrl: String? = null
    private var embedStarted = false
    private var embedAttempts = 0
    private var activeProvider: WebProviderProfile = WebProviders.FULLHD
    private val mediaProbeHandler = Handler(Looper.getMainLooper())
    private var mediaProbeRunning = false
    private var resumeApplied = false
    private var lastProgressSave = 0L
    private val startPositionMs: Long
        get() = intent.getLongExtra(EXTRA_START_POSITION_MS, 0L).coerceAtLeast(0L)
    private val tmdbId: Int
        get() = intent.getIntExtra(EXTRA_TMDB_ID, 0)
    private val mediaTitle: String
        get() = intent.getStringExtra(EXTRA_TITLE).orEmpty()
    private val mediaPoster: String?
        get() = intent.getStringExtra(EXTRA_POSTER)?.takeIf { it.isNotBlank() }
    private val mediaProbe = object : Runnable {
        override fun run() {
            if (!mediaProbeRunning) return
            webView.evaluateJavascript(
                """(function(){var v=document.querySelector('video');if(!v)return 'none';return JSON.stringify({t:v.currentTime||0,d:v.duration||0,p:v.paused,s:v.readyState,e:v.error?v.error.code:0,src:(v.currentSrc||'').slice(0,80)});})()""",
            ) { result ->
                Log.i(TAG, "media probe $result")
                handleMediaProbe(result)
            }
            mediaProbeHandler.postDelayed(this, 2_000)
        }
    }

    private fun handleMediaProbe(raw: String?) {
        val decoded = runCatching {
            val inner = JSONTokener(raw ?: "null").nextValue() as? String ?: return
            org.json.JSONObject(inner)
        }.getOrNull() ?: return
        val time = decoded.optDouble("t", 0.0)
        val duration = decoded.optDouble("d", 0.0)
        val paused = decoded.optBoolean("p", true)
        val ready = decoded.optInt("s", 0)
        val actualPlayback = duration > 60.0 && time > 5.0 && ready >= 1
        if (!actualPlayback) return
        val hasStartRequest = intent.hasExtra(EXTRA_START_POSITION_MS)
        if (!resumeApplied && hasStartRequest && duration * 1000 > startPositionMs + 5_000) {
            resumeApplied = true
            val seconds = startPositionMs / 1000.0
            webView.evaluateJavascript(
                "(function(){var v=document.querySelector('video');if(v){v.currentTime=$seconds;v.play();return v.currentTime;}})()",
            ) { Log.i(TAG, "resume seek to ${startPositionMs}ms result=$it") }
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (!paused && now - lastProgressSave >= 5_000 && tmdbId > 0) {
            lastProgressSave = now
            val position = (time * 1000).toLong()
            Thread {
                runBlocking {
                    TmdbLibraryStore(this@WebViewPrototypeActivity).saveMovieProgress(
                        tmdbId,
                        position,
                        mediaTitle.takeIf { it.isNotBlank() },
                        mediaPoster,
                    )
                }
                Log.i(TAG, "movie progress save id=$tmdbId positionMs=$position durationMs=${(duration * 1000).toLong()}")
            }.start()
        }
    }

    private val playerOnly: Boolean
        get() = intent.getBooleanExtra(EXTRA_PLAYER_ONLY, true)
    private val debugTools: Boolean
        get() = intent.getBooleanExtra(EXTRA_DEBUG_TOOLS, false)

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
        root.addView(errorView)
        setContentView(root)

        if (debugTools) buildDebugTools()
        WebView.setWebContentsDebuggingEnabled(true)
        CookieManager.getInstance().setAcceptCookie(true)
        configureWebView()
        webView.requestFocus()
        if (playerOnly) webView.visibility = View.INVISIBLE
        val requestedId = intent.getIntExtra(EXTRA_TMDB_ID, 0)
        val supplied = intent.getStringExtra(EXTRA_URL)
        val sourceId = intent.getStringExtra(EXTRA_SOURCE_ID)
        val source = sourceId?.let { FilmSourceStore(this).findById(it) }
        val legacy = WebPageCatalog.findByTmdbId(resources, requestedId)
        val expectedUrl: String?
        if (source != null) {
            if (!source.filmMatchVerified) {
                showError("Kaynağın film eşleşmesi doğrulanmamış.")
                return
            }
            activeProvider = WebProviders.byId(source.providerId) ?: run {
                showError("Bilinmeyen sağlayıcı.")
                return
            }
            expectedUrl = source.pageUrl
        } else {
            activeProvider = WebProviders.byId(intent.getStringExtra(EXTRA_PROVIDER_ID))
                ?: WebProviders.FULLHD
            expectedUrl = legacy?.pageUrl
        }
        if (expectedUrl == null || supplied != expectedUrl ||
            activeProvider.sanitizePageUrl(expectedUrl) == null
        ) {
            showError("Doğrulanmamış oynatıcı bağlantısı.")
            return
        }
        loadPage(expectedUrl)
    }

    private fun buildDebugTools() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(235, 0, 0, 0))
            setPadding(16, 12, 16, 8)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP,
            )
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val label = TextView(this).apply {
            text = "BESWatch WebView debug"
            setTextColor(Color.WHITE)
            textSize = 13f
            contentDescription = "Prototype URL"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        top.addView(label)
        top.addView(Button(this).apply {
            text = "Teşhis"
            contentDescription = "Teşhis"
            setOnClickListener { diagnose() }
        })
        panel.addView(top)
        debugStatus = TextView(this).apply {
            text = "Durum: yükleniyor"
            setTextColor(Color.LTGRAY)
            textSize = 12f
            maxLines = 6
            contentDescription = "Prototype status"
        }
        panel.addView(debugStatus)
        root.addView(panel)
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
            mediaPlaybackRequiresUserGesture = true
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
                return !WebViewPrototypePolicy.navigationAllowed(target, activeProvider)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                val target = url.orEmpty()
                if ((target.startsWith("http://") || target.startsWith("https://")) &&
                    !WebViewPrototypePolicy.navigationAllowed(target, activeProvider)
                ) {
                    showError("Güvenilmeyen yönlendirme engellendi.")
                    view?.stopLoading()
                    return
                }
                debugStatus?.text = "Durum: yükleniyor\n$target"
                Log.i(TAG, "page started $target")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val target = url.orEmpty()
                debugStatus?.text = "Durum: sayfa yüklendi\n$target"
                Log.i(TAG, "page finished $target")
                if (!playerOnly) return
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
                showError("Oynatıcı yüklenemedi (${error?.errorCode}).")
                Log.i(TAG, "main frame error ${error?.errorCode} ${request.url}")
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: android.webkit.WebResourceResponse?,
            ) {
                if (request?.isForMainFrame != true) return
                debugStatus?.text = "HTTP ${errorResponse?.statusCode}\n${request.url}"
                Log.i(TAG, "main frame HTTP ${errorResponse?.statusCode} ${request.url}")
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (!playerOnly && newProgress < 100) {
                    debugStatus?.text = "Durum: yükleniyor %$newProgress"
                }
            }

            override fun onConsoleMessage(message: android.webkit.ConsoleMessage?): Boolean {
                Log.i(TAG, "console ${message?.messageLevel()} ${message?.message()}")
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                val host = FrameLayout(this@WebViewPrototypeActivity).apply {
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
                debugStatus?.text = "Durum: tam ekran video"
            }

            override fun onHideCustomView() {
                hideCustomView()
            }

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
        if (playerOnly) webView.visibility = View.INVISIBLE
        debugStatus?.text = "Durum: kaynak sayfa yükleniyor\n$url"
        webView.loadUrl(url)
    }

    /**
     * Provider-owned iframe only. We read the public src/data-src attribute from the parent DOM;
     * we never read the iframe document or extract a media URL.
     */
    private fun extractPlayerEmbed() {
        if (!playerOnly || embedStarted) return
        val selector = activeProvider.playerFrameSelector
        webView.evaluateJavascript(
            """
            (function () {
              var selected = document.querySelector('$selector');
              var frames = Array.from(document.querySelectorAll('iframe'));
              console.log('BESDOM ' + document.title + ' url=' + location.href + ' iframes=' + frames.length);
              if (selected && frames.indexOf(selected) < 0) frames.unshift(selected);
              return JSON.stringify({
                title: document.title,
                iframeCount: frames.length,
                hasVideoFrame: !!selected,
                bodyLength: document.body ? document.body.innerHTML.length : 0,
                text: document.body ? document.body.innerText.slice(0, 160) : '',
                frames: frames.map(function (frame) {
                  var value = frame.getAttribute('data-src') || frame.src || '';
                  return value === 'about:blank' ? '' : value;
                }).filter(function (value) { return value; })
              });
            })()
            """.trimIndent(),
        ) { value ->
            if (embedStarted) return@evaluateJavascript
            Log.i(TAG, "embed raw=$value")
            val payload = runCatching {
                val inner = JSONTokener(value ?: "{}").nextValue() as? String ?: return@runCatching null
                org.json.JSONObject(inner)
            }.getOrNull()
            Log.i(TAG, "embed diagnostic=$payload")
            val array = payload?.optJSONArray("frames") ?: JSONArray()
            val candidates = (0 until array.length()).mapNotNull {
                array.optString(it).takeIf(String::isNotBlank)
            }
            Log.i(TAG, "embed candidates=$candidates")
            val candidate = candidates.firstOrNull {
                activeProvider.isPlayerUrl(it) &&
                    WebViewPrototypePolicy.navigationAllowed(it, activeProvider)
            }.orEmpty()
            if (candidate.isNotEmpty()) {
                embedStarted = true
                debugStatus?.text = "Durum: sağlayıcı oynatıcısı yükleniyor"
                webView.loadUrl(
                    candidate,
                    mapOf("Referer" to (loadedPageUrl ?: WebViewPrototypePolicy.DEFAULT_URL)),
                )
            } else if (++embedAttempts < 10) {
                webView.postDelayed({ extractPlayerEmbed() }, 500)
            } else {
                showError("Sağlayıcı oynatıcı adresi bulunamadı.")
            }
        }
    }

    private fun showPlayer() {
        webView.visibility = View.VISIBLE
        errorView.visibility = View.GONE
        webView.requestFocus()
        hideSystemBars()
        debugStatus?.text = "Durum: yalnız oynatıcı görünümü"
        if (!mediaProbeRunning) {
            mediaProbeRunning = true
            mediaProbeHandler.postDelayed(mediaProbe, 2_000)
        }
    }

    private fun showError(message: String) {
        webView.visibility = View.INVISIBLE
        errorView.text = message
        errorView.visibility = View.VISIBLE
        debugStatus?.text = "Hata: $message"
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
        debugStatus?.text = "Durum: tam ekran kapandı"
    }

    private fun diagnose() {
        webView.evaluateJavascript(
            """
            (function(){
              function origin(u){ try { return new URL(u).origin; } catch(e) { return ''; } }
              function rect(el){ var r=el.getBoundingClientRect(); return {x:Math.round(r.x),y:Math.round(r.y),w:Math.round(r.width),h:Math.round(r.height)}; }
              var frames = Array.from(document.querySelectorAll('iframe')).map(function(f){
                return { origin: origin(f.src || ''), dataOrigin: origin(f.getAttribute('data-src') || ''), rect: rect(f) };
              });
              return JSON.stringify({
                url: location.href,
                title: document.title,
                iframes: frames,
                playerOnly: $playerOnly
              });
            })()
            """.trimIndent(),
        ) { result ->
            debugStatus?.text = "Teşhis:\n$result"
            Log.i(TAG, "diagnostics $result")
        }
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    private fun stopMediaProbe() {
        mediaProbeRunning = false
        mediaProbeHandler.removeCallbacks(mediaProbe)
    }

    /**
     * The embedded player/WebView may consume the Back key before onBackPressed. Capture it at the
     * activity dispatch boundary so Back always returns to the same TMDb detail and tears down media.
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && webView.visibility == View.VISIBLE && errorView.visibility != View.VISIBLE) {
            val script = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE ->
                    "(function(){var v=document.querySelector('video');if(v){if(v.paused){v.play();}else{v.pause();}}})()"
                KeyEvent.KEYCODE_DPAD_LEFT -> "(function(){var v=document.querySelector('video');if(v){v.currentTime=Math.max(0,v.currentTime-10);}})()"
                KeyEvent.KEYCODE_DPAD_RIGHT -> "(function(){var v=document.querySelector('video');if(v){v.currentTime=v.currentTime+10;}})()"
                else -> null
            }
            if (script != null) {
                webView.evaluateJavascript(script) { Log.i(TAG, "key ${event.keyCode} -> $it") }
                return true
            }
        }
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK &&
            event.action == android.view.KeyEvent.ACTION_UP
        ) {
            if (customView != null) hideCustomView()
            finish()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (customView != null) hideCustomView()
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onDestroy() {
        stopMediaProbe()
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
        const val EXTRA_DEBUG_TOOLS = "webview.debugTools"
        const val EXTRA_START_POSITION_MS = "webview.startPositionMs"
        const val EXTRA_TITLE = "webview.title"
        const val EXTRA_POSTER = "webview.poster"
        private const val TAG = "WebViewPrototype"
    }
}
