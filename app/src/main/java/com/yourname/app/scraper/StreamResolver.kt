package com.yourname.app.scraper

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.*
import com.yourname.app.data.archive.SubmittedUrlHistoryStore

class StreamResolver(private val context: Context, private val timeoutMillis: Long = 15000,
    private val createWebView: () -> WebView = { WebView(context) }) {
    interface StreamCallback {
        fun onStreamResolved(m3u8Url: String)
        fun onError(message: String)
    }
    private val handler = Handler(Looper.getMainLooper())
    private var generation = 0
    private var view: WebView? = null
    private var timeout: Runnable? = null
    private fun main(action: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) action() else handler.post(action) }
    fun cancel() = main { clear() }
    private fun clear() {
        generation++
        timeout?.let { handler.removeCallbacks(it) }; timeout = null
        view?.apply { stopLoading(); webViewClient = WebViewClient(); destroy() }; view = null
    }
    @SuppressLint("SetJavaScriptEnabled")
    fun resolve(embedUrl: String, callback: StreamCallback) = main {
        clear()
        val current = generation
        fun finish(url: String?) = main {
            if (current == generation) {
                clear()
                if (url == null) callback.onError("Video unavailable") else callback.onStreamResolved(url)
            }
        }
        if (SubmittedUrlHistoryStore.validUrl(embedUrl) == null) { finish(null); return@main }
        try {
            val webView = createWebView()
            view = webView
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.loadsImagesAutomatically = false
            webView.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val candidate = request?.url?.toString()
                    if (candidate != null && candidate.contains(".m3u8") && SubmittedUrlHistoryStore.validUrl(candidate) != null) finish(candidate)
                    return null
                }
                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) finish(null)
                }
                override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, response: WebResourceResponse?) {
                    if (request?.isForMainFrame == true && (response?.statusCode ?: 0) >= 400) finish(null)
                }
            }
            timeout = Runnable { finish(null) }.also { handler.postDelayed(it, timeoutMillis) }
            webView.loadUrl(embedUrl)
        } catch (_: Exception) { finish(null) }
    }
}
