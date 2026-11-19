package com.beswatch.app.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import com.beswatch.app.BuildConfig
import com.beswatch.app.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h480dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SettingsActivityTest {
    @Test fun phoneCreditsAreDiscoverableScrollableAndLinkUsesOfficialHttps() = verifyCredits()

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun tvCreditsHaveAccessibleBackAndLinkFocus() = verifyCredits()

    @Test fun narrowLargeTextCreditsRemainReadableAndReachable() {
        RuntimeEnvironment.setFontScale(1.8f)
        try { verifyCredits() } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    @Test fun noBrowserShowsFeedbackWithoutLeavingAbout() {
        val controller = Robolectric.buildActivity(AboutActivity::class.java).setup().visible()
        val activity = controller.get()
        val application = shadowOf(RuntimeEnvironment.getApplication())
        application.checkActivities(true)
        try {
            activity.findViewById<View>(R.id.aboutTmdbWebsite).performClick()
            assertEquals(activity.getString(R.string.settings_no_browser), ShadowToast.getTextOfLatestToast())
            assertNull(shadowOf(activity).nextStartedActivity)
            assertFalse(activity.isFinishing)
        } finally {
            application.checkActivities(false)
            controller.pause().stop().destroy()
        }
    }

    private fun verifyCredits() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val settingsController = Robolectric.buildActivity(SettingsActivity::class.java).setup().visible()
        val settings = settingsController.get()
        layout(settings)
        val settingsBack = settings.findViewById<View>(R.id.settingsBack)
        val aboutEntry = settings.findViewById<TextView>(R.id.settingsAbout)
        assertEquals("Ayarlar", settings.findViewById<TextView>(R.id.settingsTitle).text.toString())
        assertEquals("Hakkında", aboutEntry.text.toString())
        assertTrue(settingsBack.hasFocus())
        assertSame(aboutEntry, settingsBack.focusSearch(View.FOCUS_DOWN))
        assertTrue(aboutEntry.requestFocus())
        settings.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        settings.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        aboutEntry.performClick()
        val aboutIntent = shadowOf(settings).nextStartedActivity
        assertEquals(AboutActivity::class.java.name, aboutIntent.component?.className)
        assertNull(shadowOf(settings).nextStartedActivity)
        settingsController.pause().stop()

        val controller = Robolectric.buildActivity(AboutActivity::class.java, aboutIntent).setup().visible()
        val activity = controller.get()
        layout(activity)
        val back = activity.findViewById<View>(R.id.aboutBack)
        val link = activity.findViewById<TextView>(R.id.aboutTmdbWebsite)
        val notice = activity.findViewById<TextView>(R.id.aboutTmdbNotice)
        assertEquals("Hakkında", activity.findViewById<TextView>(R.id.aboutTitle).text.toString())
        assertEquals(activity.getString(R.string.app_name), activity.findViewById<TextView>(R.id.aboutAppName).text.toString())
        assertEquals("Sürüm ${BuildConfig.VERSION_NAME}", activity.findViewById<TextView>(R.id.aboutVersion).text.toString())
        assertEquals("Veri Kaynakları", activity.findViewById<TextView>(R.id.aboutSources).text.toString())
        assertEquals("The Movie Database (TMDB)", activity.findViewById<TextView>(R.id.aboutTmdbProvider).text.toString())
        assertEquals("This product uses the TMDB API but is not endorsed or certified by TMDB.", notice.text.toString())
        val logo = activity.findViewById<ImageView>(R.id.aboutTmdbLogo)
        assertNotNull(logo.drawable); assertEquals("TMDB", logo.contentDescription)
        assertEquals(112, logo.width)
        assertEquals(36, logo.height)
        assertTrue(back.width >= 48 && back.height >= 48 && link.height >= 48)
        assertTrue(back.hasFocus())
        assertSame(link, back.focusSearch(View.FOCUS_DOWN))
        assertTrue(link.requestFocus())
        val scroll = activity.findViewById<ScrollView>(R.id.aboutScroll)
        scroll.isSmoothScrollingEnabled = false
        scroll.fullScroll(View.FOCUS_DOWN); layout(activity)
        val visible = Rect()
        assertTrue(link.getGlobalVisibleRect(visible)); assertTrue(visible.height() >= 48)
        assertTrue(link.width <= scroll.width)
        assertEquals(0, notice.layout.getEllipsisCount(notice.layout.lineCount - 1))
        assertTrue(notice.left >= 0 && notice.right <= scroll.width)
        val website = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.themoviedb.org"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        shadowOf(activity.packageManager).addResolveInfoForIntent(website, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = "test.browser"; name = "Browser" }
        })
        link.performClick()
        val launched = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, launched.action)
        assertEquals("https://www.themoviedb.org", launched.dataString)
        assertTrue(launched.hasCategory(Intent.CATEGORY_BROWSABLE))
        assertFalse(activity.packageManager.getActivityInfo(activity.componentName, PackageManager.GET_META_DATA).exported)
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
        settingsController.restart().start().resume().visible()
        layout(settings)
        assertTrue(aboutEntry.hasFocus())
        assertFalse(settings.isFinishing)
        assertFalse(settings.packageManager.getActivityInfo(settings.componentName, PackageManager.GET_META_DATA).exported)
        settingsBack.performClick()
        assertTrue(settings.isFinishing)
        settingsController.pause().stop().destroy()
    }

    private fun layout(activity: Activity) {
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        repeat(3) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
