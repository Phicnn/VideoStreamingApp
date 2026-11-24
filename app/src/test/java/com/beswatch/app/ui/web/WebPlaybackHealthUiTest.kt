package com.beswatch.app.ui.web

import android.app.Activity
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Button
import android.widget.TextView
import androidx.core.view.descendants
import com.beswatch.app.R
import com.beswatch.app.data.playback.PlaybackSubject
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * QA-05 wiring: probe data drives the loading overlay and the single-attempt "Yeniden Dene"
 * button, and a retry reloads only the already-validated page URL.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class WebPlaybackHealthUiTest {
    private val pageUrl = "https://www.fullhdfilmizlesene.now/film/qa-05-health/"

    @Test fun initialPageLoadShowsBufferingAndLoadsOnlyTheValidatedPage() {
        val (controller, activity) = launch()
        assertTrue("loading indicator must appear before the first probe", loading(activity).isShown)
        assertFalse(retry(activity).isShown)
        assertEquals(pageUrl, webView(activity).url)
        controller.pause().stop().destroy()
    }

    @Test fun stalledProbesShowLoadingAndRetryAndFocusRetryWhenThePlayerOwnedFocus() {
        val (controller, activity) = launch()
        showPlayer(activity)
        layout(activity)
        probe(activity, t = 100.0)
        assertFalse(retry(activity).isShown)

        repeat(3) { probe(activity, t = 100.0) }

        assertEquals(WebPlaybackHealthState.STALLED, healthState(activity))
        assertTrue(loading(activity).isShown)
        assertTrue(retry(activity).isShown)
        // Robolectric cannot give the WebView real view focus, so the null-focus fallback proves
        // the auto-focus branch that fires while nothing else owns focus on the player surface.
        assertTrue("retry must take focus when it appears on the player surface", retry(activity).hasFocus())
        controller.pause().stop().destroy()
    }

    @Test fun progressProbeHidesBothIndicatorAndRetryAndReturnsFocusToThePlayer() {
        val (controller, activity) = launch()
        showPlayer(activity)
        layout(activity)
        probe(activity, t = 100.0)
        repeat(3) { probe(activity, t = 100.0) }
        assertTrue(retry(activity).hasFocus())

        probe(activity, t = 102.0)

        assertEquals(WebPlaybackHealthState.OK, healthState(activity))
        assertFalse(loading(activity).isShown)
        assertFalse(retry(activity).isShown)
        assertFalse("retry must release focus when hidden", retry(activity).hasFocus())
        assertEquals("focus must return to the player when retry disappears", 1, activity.playerFocusRestores)
        controller.pause().stop().destroy()
    }

    @Test fun retryReloadsTheValidatedPageOnceAndResumesNearTheObservedPosition() {
        val (controller, activity) = launch()
        showPlayer(activity)
        layout(activity)
        probe(activity, t = 100.0)
        repeat(3) { probe(activity, t = 100.0) }
        val retryView = retry(activity)
        assertTrue(retryView.hasFocus())

        retryView.performClick()

        assertEquals("retry must reload only the validated page", listOf(pageUrl), activity.retryLoads)
        assertFalse("retry must be hidden during the single attempt", retryView.isShown)
        assertEquals(WebPlaybackHealthState.BUFFERING, healthState(activity))
        assertEquals(100_000L, ReflectionHelpers.getField<Any?>(activity, "retryStartPositionMs"))
        assertFalse(ReflectionHelpers.getField<Boolean>(activity, "resumeApplied"))

        // A second click/attempt while the first one is in flight must be ignored.
        retryView.performClick()
        activity.retryPlayback()
        assertEquals(1, activity.retryLoads.size)
        controller.pause().stop().destroy()
    }

    @Test fun readyStateTwoNetworkLossShowsLoadingThenRetryAfterTheWindow() {
        val (controller, activity) = launch()
        showPlayer(activity)
        layout(activity)
        probe(activity, t = 100.0, s = 4)
        assertEquals(WebPlaybackHealthState.OK, healthState(activity))

        probe(activity, t = 100.0, s = 2)
        assertEquals(WebPlaybackHealthState.BUFFERING, healthState(activity))
        assertTrue(loading(activity).isShown)
        assertFalse("a single buffering probe must not offer retry yet", retry(activity).isShown)

        probe(activity, t = 100.0, s = 2)
        assertEquals(WebPlaybackHealthState.BUFFERING, healthState(activity))
        assertFalse(retry(activity).isShown)

        probe(activity, t = 100.0, s = 2)
        assertEquals("network loss below readyState 3 must eventually stall", WebPlaybackHealthState.STALLED, healthState(activity))
        assertTrue(loading(activity).isShown)
        assertTrue(retry(activity).isShown)

        probe(activity, t = 102.0, s = 4)
        assertEquals(WebPlaybackHealthState.OK, healthState(activity))
        assertFalse(loading(activity).isShown)
        assertFalse(retry(activity).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun dpadCenterEnterAndSpaceAllClickAFocusedRetry() {
        for (keyCode in listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE)) {
            val (controller, activity) = launch()
            showPlayer(activity)
            layout(activity)
            probe(activity, t = 100.0)
            repeat(3) { probe(activity, t = 100.0) }
            assertTrue("retry must be focused for key $keyCode", retry(activity).hasFocus())

            assertTrue(activity.dispatchKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0)))
            assertEquals("key $keyCode must start exactly one retry", 1, activity.retryLoads.size)
            controller.pause().stop().destroy()
        }
    }

    @Test fun errorProbeKeepsTheErrorSurfaceAndOffersFocusedRetryForTheValidatedPage() {
        val (controller, activity) = launch()
        showPlayer(activity)
        layout(activity)
        probe(activity, t = 100.0, e = 2)
        assertEquals(WebPlaybackHealthState.ERROR, healthState(activity))
        assertFalse(loading(activity).isShown)
        assertTrue("the media probe error must show the error message", errorText(activity).isShown)
        assertEquals(
            activity.getString(R.string.web_player_load_failed, 2),
            errorText(activity).text.toString(),
        )
        assertTrue(retry(activity).isShown)
        assertTrue("retry must take D-pad focus on ERROR", retry(activity).hasFocus())
        assertTrue("no auto-retry may be attempted", activity.retryLoads.isEmpty())
        assertFalse("the failed surface must not stay interactive", webView(activity).isShown)

        // A later non-error probe must not silently clear the manual-retry state.
        probe(activity, t = 200.0, e = 0)
        assertEquals(WebPlaybackHealthState.ERROR, healthState(activity))
        assertTrue(errorText(activity).isShown)
        assertTrue(retry(activity).isShown)
        assertTrue(activity.retryLoads.isEmpty())

        retry(activity).performClick()
        assertEquals("retry must reload only the validated page", listOf(pageUrl), activity.retryLoads)
        controller.pause().stop().destroy()
    }

    @Test fun unverifiedPageShowsTheErrorWithoutAnyRetryTarget() {
        val controller = Robolectric.buildActivity(RecordingActivity::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertEquals(WebPlaybackHealthState.ERROR, healthState(activity))
        assertTrue(errorText(activity).isShown)
        assertEquals(activity.getString(R.string.web_player_unverified), errorText(activity).text.toString())
        assertFalse("no validated page means no retry target", retry(activity).isShown)
        assertFalse(loading(activity).isShown)
        controller.pause().stop().destroy()
    }

    private fun launch(): Pair<ActivityController<RecordingActivity>, RecordingActivity> {
        val token = WebPlaybackPageStore.create(
            WebPlaybackPage(pageUrl, "fullhd", PlaybackSubject.Movie(157336), "QA-05 Film", null),
        )
        val intent = Intent(RuntimeEnvironment.getApplication(), RecordingActivity::class.java).apply {
            putExtra(WebPlaybackActivity.EXTRA_PAGE_TOKEN, token)
            putExtra(WebPlaybackActivity.EXTRA_URL, pageUrl)
            putExtra(WebPlaybackActivity.EXTRA_TMDB_ID, 157336)
            putExtra(WebPlaybackActivity.EXTRA_START_POSITION_MS, 0L)
        }
        val controller = Robolectric.buildActivity(RecordingActivity::class.java, intent).setup().visible()
        layout(controller.get())
        return controller to controller.get()
    }

    private fun showPlayer(activity: Activity) {
        val view = webView(activity)
        view.webViewClient.onPageFinished(view, "https://rapidvid.org/embed/qa-05")
    }

    private fun probe(activity: Activity, t: Double, s: Int = 4, paused: Boolean = false, e: Int = 0) {
        val payload = JSONObject()
            .put("t", t)
            .put("d", 3600.0)
            .put("p", paused)
            .put("s", s)
            .put("e", e)
            .toString()
        ReflectionHelpers.callInstanceMethod<Unit>(
            activity, "handleMediaProbe",
            ClassParameter.from(String::class.java, JSONObject.quote(payload)),
        )
    }

    private fun webView(activity: Activity): WebView = ReflectionHelpers.getField(activity, "webView")

    private fun healthState(activity: Activity): WebPlaybackHealthState =
        ReflectionHelpers.getField<WebPlaybackHealth>(activity, "health").state

    private fun loading(activity: Activity): View = (activity.window.decorView as ViewGroup).descendants
        .filterIsInstance<TextView>()
        .first { it.text?.toString() == activity.getString(R.string.web_player_loading) }

    private fun retry(activity: Activity): View = (activity.window.decorView as ViewGroup).descendants
        .filterIsInstance<Button>()
        .first { it.text?.toString() == activity.getString(R.string.web_player_retry) }

    private fun errorText(activity: Activity): TextView =
        ReflectionHelpers.getField(activity, "errorView")

    private fun layout(activity: Activity) {
        val decor = activity.window.decorView
        val root = ReflectionHelpers.callInstanceMethod<Any>(decor, "getViewRootImpl")
        org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowViewRootImpl>(root)
            .callWindowFocusChanged(true)
        val config = activity.resources.configuration
        repeat(4) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    class RecordingActivity : WebPlaybackActivity() {
        val retryLoads = mutableListOf<String>()
        var playerFocusRestores = 0

        override fun executeRetryLoad(url: String) {
            retryLoads += url
        }

        override fun restorePlayerFocus() {
            playerFocusRestores++
        }
    }
}
