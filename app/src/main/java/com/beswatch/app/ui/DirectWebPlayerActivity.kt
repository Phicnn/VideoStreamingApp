package com.beswatch.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import com.beswatch.app.R
import com.beswatch.app.databinding.ActivityDirectWebPlayerBinding
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI
import java.util.Locale

/**
 * DIRECT-PLAY-001: plays a user-supplied HTTPS page or direct media URL.
 *
 * `VideoPlayerActivity` remains the Media3 path for .mp4/.m3u8; this activity is the WebView path
 * for ordinary HTTPS pages. It never bypasses DRM/CAPTCHA and never injects native interfaces:
 * control is best-effort over the page's own same-origin <video> element, otherwise a safe virtual
 * cursor is offered. No file/content access, no mixed content, no JavaScript URLs.
 */
open class DirectWebPlayerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDirectWebPlayerBinding
    private val handler = Handler(Looper.getMainLooper())
    private var videoAccessible = false
    private var cursorMode = false
    private var cursorX = 0f
    private var cursorY = 0f
    private var cursorStep = 1f
    private var immersive = true
    private var fullscreenHost: View? = null
    private var media3Url: String? = null
    private var webFullscreen = false
    private var transferPending = false
    private var mediaOnlyMode = false
    private var videoShadow = false
    private var videoMse = false
    private var autoTransferAttempted = false
    private var lastPositionMs = 0L
    private var lastDurationMs = 0L
    private var lastCursorDirection = 0
    private var lastCursorTime = 0L
    private var cursorBoost = 1f
    private var cursorRepeat = 0
    private var inputModeOverride: Boolean? = null
    private var mode = Mode.WEB
    private var webViewPreferred = false
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var cursorTouchHeld = false
    private val statusHideRunnable = Runnable {
        binding.directStatus.isVisible = false
        binding.directCursorHint.isVisible = false
    }
    private val cursorLongPressRunnable = Runnable {
        if (effectiveCursorMode() && !binding.directControls.isVisible) {
            cursorTouchHeld = true
            sendCursorTouch(MotionEvent.ACTION_DOWN)
        }
    }

    private val playerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        transferPending = false
        webViewPreferred = true
        if (isFinishing || isDestroyed) return@registerForActivityResult
        showControls()
        binding.directStatus.setText(R.string.direct_web_returned)
        refreshVideoState()
    }

    private val statePoller = object : Runnable {
        override fun run() {
            if (!videoAccessible || isFinishing || isDestroyed) return
            refreshVideoState()
            handler.postDelayed(this, 750L)
        }
    }

    private val hideControlsRunnable = Runnable { hideControls() }
    private val cursorProbeRunnable = object : Runnable {
        override fun run() {
            if (!cursorMode || isFinishing || isDestroyed) return
            probeVideo()
            if (cursorMode) handler.postDelayed(this, 1_500L)
        }
    }

    private fun pageUrl(): String? = DirectWebPlayerActivity.validHttpsUrl(
        intent.getStringExtra(EXTRA_URL).orEmpty(),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDirectWebPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val url = pageUrl()
        if (url == null) {
            Toast.makeText(this, R.string.direct_web_https_only, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        cursorStep = 32f * resources.displayMetrics.density
        configureWebView()
        bindControls()
        showControls()
        applyImmersive(true)
        binding.directStatus.setText(R.string.direct_web_loading)
        binding.directWebView.loadUrl(url)
        binding.directWebView.requestFocus()
    }

    private fun bindControls() {
        binding.directPlayPause.setOnClickListener {
            if (videoAccessible) togglePlayback()
            else showCursorHint()
        }
        binding.directBack10.setOnClickListener {
            if (videoAccessible) seekBy(-10_000L) else showCursorHint()
        }
        binding.directForward10.setOnClickListener {
            if (videoAccessible) seekBy(10_000L) else showCursorHint()
        }
        binding.directFullscreen.setOnClickListener { toggleWebFullscreen() }
        binding.directMedia3.setOnClickListener { openInMedia3(lastPositionMs) }
        binding.directWatchWebView.setOnClickListener { manualWebView() }
        binding.directBack.setOnClickListener { exitOrFinish() }
        binding.directModeToggle.setOnClickListener { toggleInputMode() }
        binding.directKeyboard.setOnClickListener { showKeyboard() }
        for (button in listOf(
            binding.directBack10,
            binding.directPlayPause,
            binding.directForward10,
            binding.directFullscreen,
            binding.directMedia3,
            binding.directWatchWebView,
            binding.directModeToggle,
            binding.directKeyboard,
            binding.directBack,
        )) {
            button.setOnFocusChangeListener { _, focused -> if (focused) cancelControlsAutoHide() }
        }
        updateControlAvailability(false)
        updateModeButton()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val webView = binding.directWebView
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
                val target = request?.url?.toString().orEmpty()
                return !target.startsWith("https://", ignoreCase = true)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                val target = url.orEmpty()
                if (!target.startsWith("https://", ignoreCase = true)) {
                    binding.directStatus.setText(R.string.direct_web_https_only)
                    view?.stopLoading()
                } else {
                    binding.directStatus.setText(R.string.direct_web_loading)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (isFinishing || isDestroyed) return
                probeVideo()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame != true) return
                binding.directStatus.text = getString(
                    R.string.direct_web_loading_failed,
                    error?.errorCode ?: 0,
                )
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                request?.deny()
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (fullscreenHost != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                val host = FrameLayout(this@DirectWebPlayerActivity).apply {
                    setBackgroundColor(Color.BLACK)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
                host.addView(view)
                fullscreenHost = host
                customViewCallback = callback
                // Behind the app's overlay children so the cursor/panel stay above the video surface.
                (binding.root as ViewGroup).addView(host, 0)
                binding.directWebView.isVisible = false
                applyImmersive(true)
            }

            override fun onHideCustomView() {
                exitProviderFullscreen()
            }
        }
    }

    /** Closes provider/WebChrome custom view first; returns true when a custom view was active. */
    private fun exitProviderFullscreen(): Boolean {
        val host = fullscreenHost
        val callback = customViewCallback
        if (host == null && callback == null) return false
        fullscreenHost = null
        customViewCallback = null
        runCatching { callback?.onCustomViewHidden() }
        if (host != null) runCatching { (binding.root as ViewGroup).removeView(host) }
        binding.directWebView.isVisible = true
        binding.directWebView.requestFocus()
        showControls()
        return true
    }

    override fun onBackPressed() {
        when {
            exitProviderFullscreen() -> Unit
            webFullscreen -> exitWebFullscreen()
            binding.directControls.isVisible -> hideControls()
            binding.directWebView.canGoBack() -> binding.directWebView.goBack()
            else -> super.onBackPressed()
        }
    }

    private fun probeVideo() {
        binding.directWebView.evaluateJavascript(PROBE_SCRIPT) { result ->
            handleProbeResult(decodeJavascriptString(result))
        }
    }

    private fun handleProbeResult(decoded: String?) {
        if (decoded == null || decoded == "none") {
            enterCursorMode()
            return
        }
        val state = runCatching { JSONObject(decoded) }.getOrNull()
        if (state == null) {
            enterCursorMode()
            return
        }
        val media = state.optString("m").takeIf { it.startsWith("https://") }
        media3Url = media
        val hasVideo = state.optBoolean("hasVideo", true)
        if (!hasVideo) {
            if (media != null) enterMediaOnlyMode() else enterCursorMode()
            return
        }
        videoAccessible = true
        cursorMode = false
        mediaOnlyMode = false
        handler.removeCallbacks(cursorProbeRunnable)
        binding.directCursor.isVisible = false
        binding.directCursorHint.isVisible = false
        updateStatusFromState(decoded)
        handler.removeCallbacks(statePoller)
        handler.post(statePoller)
    }

    private fun refreshVideoState() {
        binding.directWebView.evaluateJavascript(PROBE_SCRIPT) { result ->
            handleProbeResult(decodeJavascriptString(result))
        }
    }

    private fun enterMediaOnlyMode() {
        videoAccessible = false
        cursorMode = false
        mediaOnlyMode = true
        handler.removeCallbacks(statePoller)
        handler.removeCallbacks(cursorProbeRunnable)
        binding.directCursor.isVisible = false
        binding.directCursorHint.isVisible = true
        binding.directCursorHint.setText(R.string.direct_web_media3_only)
        binding.directStatus.setText(R.string.direct_web_media3_only)
        updateControlAvailability(false)
        binding.directMedia3.isVisible = !media3Url.isNullOrEmpty()
        binding.directMedia3.isEnabled = binding.directMedia3.isVisible
        showControls()
    }

    private fun updateStatusFromState(raw: String) {
        val state = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val paused = state.optBoolean("paused", true)
        val position = state.optDouble("t", 0.0).coerceAtLeast(0.0)
        val duration = state.optDouble("d", 0.0).coerceAtLeast(0.0)
        val ready = state.optInt("ready", 0)
        videoShadow = state.optBoolean("shadow", false)
        videoMse = state.optBoolean("mse", false)
        media3Url = state.optString("m").takeIf { it.startsWith("https://") }
        lastPositionMs = (position * 1000.0).toLong().coerceAtLeast(0L)
        lastDurationMs = (duration * 1000.0).toLong().coerceAtLeast(0L)
        android.util.Log.i(
            "DirectWebPlayer",
            "video paused=$paused pos=${position.toInt()} duration=${duration.toInt()} ready=$ready media3=${media3Url != null}",
        )
        val label = getString(if (paused) R.string.direct_web_paused else R.string.direct_web_playing)
        val timeText = if (duration > 0.0) {
            "${formatMs(position * 1000.0)} / ${formatMs(duration * 1000.0)}"
        } else {
            "${formatMs(position * 1000.0)} · ${getString(R.string.direct_web_duration_unknown)}"
        }
        binding.directTime.text = timeText
        binding.directProgress.progress = if (duration > 0.0) {
            ((position / duration) * 1000.0).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        binding.directStatus.text = " "
        updateControlAvailability(true)
        if (!autoTransferAttempted && !transferPending && !webViewPreferred &&
            !media3Url.isNullOrEmpty() && duration > 0.0 && ready >= 1
        ) {
            autoTransferAttempted = true
            val startMs = if (position > 0.0 && position.isFinite() && position < duration) {
                (position * 1000.0).toLong()
            } else {
                0L
            }
            openInMedia3(startMs)
        }
    }

    private fun updateControlAvailability(hasVideo: Boolean) {
        val enabled = hasVideo || videoAccessible
        binding.directPlayPause.isEnabled = enabled
        binding.directBack10.isEnabled = enabled
        binding.directForward10.isEnabled = enabled
        binding.directFullscreen.isEnabled = enabled
        binding.directMedia3.isVisible = !media3Url.isNullOrEmpty()
        binding.directMedia3.isEnabled = binding.directMedia3.isVisible
        binding.directWatchWebView.isVisible = !media3Url.isNullOrEmpty()
        binding.directWatchWebView.isEnabled = binding.directWatchWebView.isVisible
        binding.directTime.isVisible = enabled
        binding.directProgress.isVisible = enabled
        if (!enabled) {
            binding.directTime.text = ""
            binding.directProgress.progress = 0
        }
    }

    /** DIRECT-PLAY-002 A: hand the page's own direct HTTPS media URL to the existing Media3 player. */
    private fun openInMedia3(startPositionMs: Long = 0L) {
        val url = media3Url ?: run {
            binding.directStatus.setText(R.string.direct_web_cursor_hint)
            return
        }
        val intent = VideoPlayerActivity.streamIntent(this, url, startPositionMs) ?: run {
            binding.directStatus.setText(R.string.direct_web_no_video)
            return
        }
        // Pause the page's own video before handing over; never play both at once.
        binding.directWebView.evaluateJavascript(PAUSE_SCRIPT) { _ -> }
        transferPending = true
        binding.directStatus.setText(R.string.direct_web_media3_status)
        playerLauncher.launch(intent)
    }

    private fun manualWebView() {
        autoTransferAttempted = true
        webViewPreferred = true
        binding.directStatus.setText(R.string.direct_web_watch_webview)
        showControls()
        binding.directWebView.requestFocus()
    }

    private fun toggleWebFullscreen() {
        if (!videoAccessible) {
            showCursorHint()
            return
        }
        // CSS fullscreen is only safe for normal same-origin HTML5. Shadow-DOM/MSE players go
        // through the video element's native fullscreen API; otherwise do not claim success.
        if (videoShadow || videoMse) {
            binding.directWebView.evaluateJavascript(NATIVE_FULLSCREEN_SCRIPT) { result ->
                val code = decodeJavascriptString(result)
                if (code == "1") {
                    binding.directStatus.setText(R.string.direct_web_fullscreen)
                } else {
                    binding.directStatus.setText(R.string.direct_web_cursor_hint)
                }
            }
            return
        }
        val entering = !webFullscreen
        binding.directWebView.evaluateJavascript(if (entering) ENTER_FULLSCREEN_SCRIPT else EXIT_FULLSCREEN_SCRIPT) { result ->
            val ok = decodeJavascriptString(result) == "1"
            if (!ok) return@evaluateJavascript
            webFullscreen = entering
            applyImmersive(entering || immersive)
            binding.directFullscreen.setText(
                if (entering) R.string.direct_web_exit_fullscreen else R.string.direct_web_fullscreen,
            )
            showControls()
        }
    }

    private fun exitWebFullscreen(): Boolean {
        if (!webFullscreen) return false
        binding.directWebView.evaluateJavascript(EXIT_FULLSCREEN_SCRIPT) { _ -> }
        webFullscreen = false
        binding.directFullscreen.setText(R.string.direct_web_fullscreen)
        applyImmersive(false)
        return true
    }

    private fun exitOrFinish() {
        when {
            exitWebFullscreen() -> Unit
            binding.directWebView.canGoBack() -> binding.directWebView.goBack()
            else -> finish()
        }
    }
    private fun enterCursorMode() {
        if (cursorMode) return
        videoAccessible = false
        cursorMode = true
        mediaOnlyMode = false
        handler.removeCallbacks(statePoller)
        binding.directCursorHint.isVisible = true
        binding.directCursor.isVisible = true
        if (cursorX == 0f && cursorY == 0f) {
            cursorX = binding.directWebView.width / 2f
            cursorY = binding.directWebView.height / 2f
            moveCursorTo(cursorX, cursorY)
        }
        showTransientHint(getString(R.string.direct_web_cursor_mode))
        binding.directCursorHint.isVisible = true
        handler.removeCallbacks(statusHideRunnable)
        handler.postDelayed(statusHideRunnable, 3_000L)
        updateControlAvailability(false)
        handler.removeCallbacks(cursorProbeRunnable)
        handler.postDelayed(cursorProbeRunnable, 1_500L)
        showControls()
    }

    private fun showCursorHint() {
        binding.directCursorHint.isVisible = true
        showTransientHint(getString(R.string.direct_web_cursor_hint))
        handler.removeCallbacks(statusHideRunnable)
        handler.postDelayed(statusHideRunnable, 3_000L)
    }

    private fun moveCursorTo(x: Float, y: Float) {
        val maxX = binding.directWebView.width.coerceAtLeast(1).toFloat()
        val maxY = binding.directWebView.height.coerceAtLeast(1).toFloat()
        cursorX = x.coerceIn(0f, maxX)
        cursorY = y.coerceIn(0f, maxY)
        binding.directCursor.x = cursorX - binding.directCursor.width / 2f
        binding.directCursor.y = cursorY - binding.directCursor.height / 2f
    }

    private fun moveCursor(dx: Float, dy: Float) = moveCursorTo(cursorX + dx, cursorY + dy)

    /** Dispatches a real touch at the virtual cursor; pages without a synthetic API still receive it. */
    private fun tapAtCursor() {
        sendCursorTouch(MotionEvent.ACTION_DOWN)
        sendCursorTouch(MotionEvent.ACTION_UP)
        handler.postDelayed({ focusInputIfActive() }, 250L)
    }

    private fun sendCursorTouch(action: Int) {
        val target: View = fullscreenHost ?: binding.directWebView
        target.requestFocus()
        val rootLoc = IntArray(2)
        val targetLoc = IntArray(2)
        (binding.root as View).getLocationOnScreen(rootLoc)
        target.getLocationOnScreen(targetLoc)
        val x = cursorX + rootLoc[0] - targetLoc[0]
        val y = cursorY + rootLoc[1] - targetLoc[1]
        val now = android.os.SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now + 40L, action, x, y, 0)
        target.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun focusInputIfActive() {
        val width = binding.directWebView.width.coerceAtLeast(1).toFloat()
        val height = binding.directWebView.height.coerceAtLeast(1).toFloat()
        val xr = (cursorX / width).coerceIn(0f, 1f)
        val yr = (cursorY / height).coerceIn(0f, 1f)
        binding.directWebView.evaluateJavascript(
            "(function(){try{var e=document.elementFromPoint(innerWidth*$xr,innerHeight*$yr);" +
                "if(!e)return '0';var t=(e.tagName||'').toLowerCase();" +
                "if(t==='input'||t==='textarea'||e.isContentEditable){" +
                "try{e.focus();}catch(x){}return '1';}return '0';}catch(x){return '0';}})()",
        ) { result ->
            if (decodeJavascriptString(result) == "1") showKeyboard()
        }
    }

    private fun showKeyboard() {
        binding.directWebView.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.showSoftInput(binding.directWebView, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        binding.directStatus.setText(R.string.direct_web_keyboard)
    }

    private fun effectiveCursorMode(): Boolean = mode == Mode.CURSOR

    private fun toggleInputMode() {
        mode = when (mode) {
            Mode.WEB -> Mode.VIDEO
            Mode.VIDEO -> Mode.CURSOR
            Mode.CURSOR -> Mode.WEB
        }
        when (mode) {
            Mode.CURSOR -> {
                cursorMode = true
                binding.directCursor.isVisible = true
                showTransientHint(getString(R.string.direct_web_mode_cursor))
            }
            Mode.VIDEO -> {
                binding.directCursor.isVisible = false
                binding.directCursorHint.isVisible = false
                showTransientHint(getString(R.string.direct_web_mode_video))
            }
            Mode.WEB -> {
                binding.directCursor.isVisible = false
                binding.directCursorHint.isVisible = false
                showTransientHint(getString(R.string.direct_web_mode_web))
            }
        }
        updateModeButton()
        showControls()
    }

    private fun updateModeButton() {
        binding.directModeToggle.setText(
            when (mode) {
                Mode.WEB -> R.string.direct_web_mode_web
                Mode.VIDEO -> R.string.direct_web_mode_video
                Mode.CURSOR -> R.string.direct_web_mode_cursor
            },
        )
    }

    private fun showTransientHint(text: String) {
        binding.directStatus.isVisible = true
        binding.directStatus.text = text
        handler.removeCallbacks(statusHideRunnable)
        handler.postDelayed(statusHideRunnable, 3_000L)
    }

    private enum class Mode { WEB, VIDEO, CURSOR }

    private fun scrollPage(direction: Int) {
        binding.directWebView.evaluateJavascript(
            "window.scrollBy(0,($direction)*Math.max(200,window.innerHeight*0.8));",
            null,
        )
    }

    private fun togglePlayback() {
        binding.directWebView.evaluateJavascript(TOGGLE_SCRIPT) { _ ->
            handler.postDelayed({ refreshVideoState() }, 150L)
        }
    }

    private fun seekBy(deltaMs: Long) {
        binding.directWebView.evaluateJavascript("(function(){try{$PICK_VIDEO_JS if(!v||!isFinite(v.duration))return '0';v.currentTime=Math.min(Math.max(0,v.currentTime+($deltaMs/1000.0)),v.duration);return '1';}catch(e){return '0';}})()") { _ ->
            handler.postDelayed({ refreshVideoState() }, 150L)
        }
    }

    private fun showControls() {
        binding.directControls.isVisible = true
        binding.directPlayPause.requestFocus()
        scheduleControlsAutoHide()
    }

    private fun hideControls() {
        cancelControlsAutoHide()
        binding.directControls.isVisible = false
        binding.directWebView.requestFocus()
    }

    private fun scheduleControlsAutoHide() {
        cancelControlsAutoHide()
        handler.postDelayed(hideControlsRunnable, 5_000L)
    }

    private fun cancelControlsAutoHide() = handler.removeCallbacks(hideControlsRunnable)

    private fun applyImmersive(enabled: Boolean) {
        immersive = enabled
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        binding.directFullscreen.setText(
            if (enabled) R.string.direct_web_exit_fullscreen else R.string.direct_web_fullscreen,
        )
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (mode == Mode.WEB && !binding.directControls.isVisible && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                    scrollPage(-1); return true
                }
                KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    scrollPage(1); return true
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    showControls(); return true
                }
                else -> return super.dispatchKeyEvent(event)
            }
        }
        if (mode == Mode.CURSOR &&
            (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER) &&
            !binding.directControls.isVisible
        ) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    handler.postDelayed(cursorLongPressRunnable, 550L)
                    return true
                }
                KeyEvent.ACTION_UP -> {
                    handler.removeCallbacks(cursorLongPressRunnable)
                    if (cursorTouchHeld) {
                        cursorTouchHeld = false
                        sendCursorTouch(MotionEvent.ACTION_UP)
                    } else {
                        tapAtCursor()
                    }
                    return true
                }
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN && handleDirectKey(event.keyCode)) return true
        return super.dispatchKeyEvent(event)
    }

    /** Short press moves 32dp; holding/repeating grows 64dp -> 96dp -> 3x96dp. */
    private fun acceleratedCursorStep(): Float {
        val now = android.os.SystemClock.uptimeMillis()
        cursorRepeat = if (now - lastCursorTime < 700L) cursorRepeat + 1 else 1
        lastCursorTime = now
        val dp = when (cursorRepeat) {
            1 -> 32f
            2 -> 64f
            3 -> 96f
            else -> 288f
        }
        return dp * resources.displayMetrics.density
    }

    private fun handleDirectKey(keyCode: Int): Boolean {
        val controlsVisible = binding.directControls.isVisible
        val focusedControl = currentFocus is Button
        return when (keyCode) {
            KeyEvent.KEYCODE_BACK -> when {
                fullscreenHost != null || customViewCallback != null -> {
                    exitProviderFullscreen(); true
                }
                webFullscreen -> {
                    exitWebFullscreen(); true
                }
                controlsVisible -> {
                    hideControls(); true
                }
                immersive -> {
                    applyImmersive(false); true
                }
                binding.directWebView.canGoBack() -> {
                    binding.directWebView.goBack(); true
                }
                else -> false
            }
            KeyEvent.KEYCODE_DPAD_UP -> when {
                controlsVisible -> {
                    hideControls(); true
                }
                mode == Mode.CURSOR -> {
                    val step = acceleratedCursorStep()
                    moveCursor(0f, -step); true
                }
                !videoAccessible -> true
                else -> false
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> when {
                controlsVisible -> false
                mode == Mode.CURSOR -> {
                    val step = acceleratedCursorStep()
                    moveCursor(0f, step); true
                }
                else -> {
                    showControls(); true
                }
            }
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                scrollPage(-1); true
            }
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                scrollPage(1); true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (controlsVisible) hideControls() else showControls(); true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (controlsVisible) return false
                if (mode == Mode.CURSOR) {
                    val direction = if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
                    val step = acceleratedCursorStep()
                    moveCursor(direction * step, 0f)
                    true
                } else if (mode == Mode.VIDEO && videoAccessible) {
                    seekBy(if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 10_000L else -10_000L)
                    true
                } else {
                    false
                }
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (controlsVisible && focusedControl) return false
                when {
                    effectiveCursorMode() -> {
                        tapAtCursor(); true
                    }
                    mode == Mode.VIDEO && videoAccessible -> {
                        togglePlayback(); true
                    }
                    else -> false
                }
            }
            else -> false
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { binding.directWebView.stopLoading() }
        runCatching {
            binding.directWebView.loadUrl("about:blank")
            binding.directWebView.destroy()
        }
        super.onDestroy()
    }

    private fun decodeJavascriptString(result: String?): String? {
        if (result == null || result == "null") return null
        return runCatching {
            val value = JSONTokener(result).nextValue()
            when (value) {
                is String -> value
                is JSONObject -> value.toString()
                else -> result.trim('"')
            }
        }.getOrNull()
    }

    private fun formatMs(valueMs: Double): String {
        val total = (valueMs / 1000.0).toLong().coerceAtLeast(0L)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }

    companion object {
        private const val EXTRA_URL = "com.beswatch.app.DIRECT_WEB_URL"
        private const val PICK_VIDEO_JS =
            "var v=(function(){" +
                "function score(c){var s=0;" +
                "if(isFinite(c.duration)&&c.duration>0)s+=4;" +
                "if(c.readyState>=2)s+=2;" +
                "if(c.offsetWidth>0&&c.offsetHeight>0)s+=1;" +
                "if(!c.paused)s+=1;return s;}" +
                "function best(root,depth){var out=null,bs=-1;" +
                "var vs=root.querySelectorAll('video');" +
                "for(var i=0;i<vs.length;i++){var c=vs[i],s=score(c);if(s>bs){bs=s;out=c;}}" +
                "if(depth<6){var all=root.querySelectorAll('*');" +
                "for(var j=0;j<all.length;j++){var el=all[j];" +
                "try{if(el.shadowRoot){var r=best(el.shadowRoot,depth+1);if(r){var rs=score(r);if(rs>bs){bs=rs;out=r;}}}}catch(e){}" +
                "try{if(el.tagName==='IFRAME'&&el.contentDocument){var f=best(el.contentDocument,depth+1);if(f){var fs=score(f);if(fs>bs){bs=fs;out=f;}}}}catch(e){}}}" +
                "return out;}" +
                "return best(document,0);})();"
        private const val MEDIA3_CANDIDATE_JS =
            "var m='';try{var cand=[];" +
                "if(v){if(v.currentSrc)cand.push(v.currentSrc);" +
                "var ss=v.querySelectorAll('source[src]');" +
                "for(var i=0;i<ss.length;i++){cand.push(ss[i].getAttribute('src'));}}" +
                "var metas=document.querySelectorAll('meta');" +
                "for(var k=0;k<metas.length;k++){" +
                "var pr=(metas[k].getAttribute('property')||'').toLowerCase();" +
                "var nm=(metas[k].getAttribute('name')||'').toLowerCase();" +
                "if(pr==='og:video'||pr==='og:video:url'||nm==='twitter:player:stream'){cand.push(metas[k].getAttribute('content')||'');}}" +
                "for(var j=0;j<cand.length;j++){try{var u=new URL(cand[j],location.href);" +
                "if(u.protocol==='https:'&&u.origin===location.origin&&/\\.(mp4|m3u8)$/i.test(u.pathname)){m=u.href;break;}}catch(e){}}}" +
                "catch(e){m='';}"
        private const val PROBE_SCRIPT =
            "(function(){try{$PICK_VIDEO_JS $MEDIA3_CANDIDATE_JS " +
                "if(!v){return m?JSON.stringify({hasVideo:false,m:m}):'none';}" +
                "try{v.scrollIntoView({block:'center',inline:'center'});}catch(e){}" +
                "try{v.controls=true;}catch(e){}" +
                "try{v.focus();}catch(e){}" +
                "return JSON.stringify({hasVideo:true,paused:!!v.paused,t:v.currentTime||0," +
                "d:isFinite(v.duration)?v.duration:0,ready:v.readyState||0,m:m," +
                "shadow:!!(v.getRootNode&&v.getRootNode()!==document)," +
                "mse:((v.currentSrc||'').indexOf('blob:')===0)});" +
                "}catch(e){return 'none';}})()"
        private const val TOGGLE_SCRIPT =
            "(function(){try{$PICK_VIDEO_JS if(!v)return '0';" +
                "if(v.paused){v.play().catch(function(){});}else{v.pause();}return '1';}" +
                "catch(e){return '0';}})()"
        private const val PAUSE_SCRIPT =
            "(function(){try{$PICK_VIDEO_JS if(!v)return '0';v.pause();return '1';}" +
                "catch(e){return '0';}})()"
        private const val NATIVE_FULLSCREEN_SCRIPT =
            "(function(){try{$PICK_VIDEO_JS if(!v)return '0';" +
                "if(typeof v.requestFullscreen==='function'){v.requestFullscreen().catch(function(){});return '1';}" +
                "if(typeof v.webkitEnterFullscreen==='function'){v.webkitEnterFullscreen();return '1';}" +
                "return '2';}catch(e){return '0';}})()"
        private const val ENTER_FULLSCREEN_SCRIPT =
            "(function(){try{$PICK_VIDEO_JS if(!v)return '0';" +
                "if(window.__dshFs&&window.__dshFs.on)return '1';" +
                "var st=document.createElement('style');st.id='dsh-fs-style';" +
                "st.textContent='html,body{margin:0!important;padding:0!important;overflow:hidden!important;background:#000!important;}';" +
                "document.documentElement.appendChild(st);" +
                "var vCss=v.style.cssText;" +
                "v.style.setProperty('position','fixed','important');" +
                "v.style.setProperty('top','0','important');v.style.setProperty('left','0','important');" +
                "v.style.setProperty('width','100vw','important');v.style.setProperty('height','100vh','important');" +
                "v.style.setProperty('object-fit','contain','important');" +
                "v.style.setProperty('background','#000','important');" +
                "v.style.setProperty('z-index','2147483647','important');" +
                "var saved=[];var all=document.querySelectorAll('body *');" +
                "for(var i=0;i<all.length;i++){var el=all[i];" +
                "if(el===v||v.contains(el)||el.contains(v)||el.id==='dsh-fs-style')continue;" +
                "saved.push([el,el.style.visibility]);el.style.setProperty('visibility','hidden','important');}" +
                "window.__dshFs={on:true,v:v,saved:saved,vCss:vCss,st:st};return '1';}catch(e){return '0';}})()"
        private const val EXIT_FULLSCREEN_SCRIPT =
            "(function(){try{var f=window.__dshFs;if(!f||!f.on)return '0';" +
                "var v=f.v;v.style.cssText=f.vCss;" +
                "for(var i=0;i<f.saved.length;i++){try{f.saved[i][0].style.visibility=f.saved[i][1]||'';}catch(e){}}" +
                "if(f.st&&f.st.parentNode)f.st.parentNode.removeChild(f.st);" +
                "window.__dshFs=null;return '1';}catch(e){return '0';}})()"
        fun validHttpsUrl(raw: String): String? = runCatching {
            val text = raw.trim()
            require(text.length in 1..8192)
            val uri = URI(text)
            require(uri.scheme.equals("https", ignoreCase = true))
            require(!uri.host.isNullOrBlank())
            require(uri.rawUserInfo == null)
            require(uri.port == -1 || uri.port == 443)
            text
        }.getOrNull()

        fun isDirectMediaUrl(raw: String): Boolean = runCatching {
            URI(raw.trim()).path.orEmpty().lowercase(Locale.ROOT).let { path ->
                path.endsWith(".mp4") || path.endsWith(".m3u8")
            }
        }.getOrDefault(false)

        fun intent(context: Context, url: String): Intent? = validHttpsUrl(url)?.let {
            Intent(context, DirectWebPlayerActivity::class.java).putExtra(EXTRA_URL, it)
        }
    }
}
