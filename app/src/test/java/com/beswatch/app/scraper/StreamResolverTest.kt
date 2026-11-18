package com.beswatch.app.scraper

import android.net.Uri
import android.os.Looper
import android.webkit.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class StreamResolverTest {
    private class FakeWebView : WebView(RuntimeEnvironment.getApplication()) {
        var destroyed = false
        override fun loadUrl(url: String) {}
        override fun destroy() { destroyed = true; super.destroy() }
    }
    private class Callback : StreamResolver.StreamCallback {
        var successes = 0; var errors = 0
        override fun onStreamResolved(m3u8Url: String) { successes++ }
        override fun onError(message: String) { errors++ }
    }
    private fun request(url: String) = object : WebResourceRequest {
        override fun getUrl() = Uri.parse(url)
        override fun isForMainFrame() = true
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }
    @Test fun duplicateInterceptsCompleteExactlyOnceAndDestroyOnMain() {
        val view = FakeWebView(); val callback = Callback()
        val resolver = StreamResolver(RuntimeEnvironment.getApplication(), 1000) { view }
        resolver.resolve("https://embed.invalid/player", callback)
        val client = view.webViewClient
        client.shouldInterceptRequest(view, request("https://cdn.invalid/video.m3u8"))
        client.shouldInterceptRequest(view, request("https://cdn.invalid/duplicate.m3u8"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals(1, callback.successes); assertEquals(0, callback.errors); assertTrue(view.destroyed)
    }
    @Test fun timeoutErrorsOnceAndCancellationNeverCallsBack() {
        val first = FakeWebView(); val callback = Callback()
        val resolver = StreamResolver(RuntimeEnvironment.getApplication(), 1000) { first }
        resolver.resolve("https://embed.invalid/player", callback)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals(1, callback.errors); assertTrue(first.destroyed)
        val second = FakeWebView(); val cancelled = Callback()
        val another = StreamResolver(RuntimeEnvironment.getApplication(), 1000) { second }
        another.resolve("https://embed.invalid/player", cancelled)
        val oldClient = second.webViewClient
        another.cancel()
        oldClient.shouldInterceptRequest(second, request("https://cdn.invalid/video.m3u8"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals(0, cancelled.successes + cancelled.errors); assertTrue(second.destroyed)
    }
    @Test fun invalidUrlNeverCreatesWebViewAndMainFrameErrorFinishesOnce() {
        var creates = 0
        val view = FakeWebView(); val callback = Callback()
        val resolver = StreamResolver(RuntimeEnvironment.getApplication()) { creates++; view }
        resolver.resolve("javascript:video", callback)
        assertEquals(0, creates); assertEquals(1, callback.errors)
        resolver.resolve("https://embed.invalid/player", callback)
        view.webViewClient.onReceivedError(view, request("https://embed.invalid/player"), null)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20))
        assertEquals(2, callback.errors); assertTrue(view.destroyed)
    }
}
