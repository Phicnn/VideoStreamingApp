package com.yourname.app.scraper

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

class StreamResolver(private val context: Context) {

    interface StreamCallback {
        fun onStreamResolved(m3u8Url: String)
        fun onError(message: String)
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun resolve(embedUrl: String, callback: StreamCallback) {
        val webView = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url.toString()
                if (url.contains(".m3u8")) {
                    callback.onStreamResolved(url)
                    webView.post { webView.destroy() }
                }
                return super.shouldInterceptRequest(view, request)
            }
        }

        webView.loadUrl(embedUrl)
    }
}
