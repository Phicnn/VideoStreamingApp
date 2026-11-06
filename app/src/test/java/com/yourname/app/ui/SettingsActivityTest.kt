package com.yourname.app.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Rect
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import com.yourname.app.R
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

    private fun verifyCredits() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup().visible()
        val activity = controller.get()
        val decor = activity.window.decorView
        val config = activity.resources.configuration
        fun layout() {
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
        }
        layout()
        val back = activity.findViewById<View>(R.id.settingsBack)
        val link = activity.findViewById<TextView>(R.id.settingsTmdbWebsite)
        val notice = activity.findViewById<TextView>(R.id.settingsTmdbNotice)
        assertEquals("Ayarlar", activity.findViewById<TextView>(R.id.settingsTitle).text.toString())
        assertEquals("Hakkında", activity.findViewById<TextView>(R.id.settingsAbout).text.toString())
        assertEquals("Veri kaynakları", activity.findViewById<TextView>(R.id.settingsSources).text.toString())
        assertEquals("This product uses the TMDB API but is not endorsed or certified by TMDB.", notice.text.toString())
        val logo = activity.findViewById<android.widget.ImageView>(R.id.settingsTmdbLogo)
        assertNotNull(logo.drawable); assertEquals("TMDB", logo.contentDescription)
        assertTrue(back.width >= 48 && back.height >= 48 && link.height >= 48)
        assertTrue("Back focus request: touch=${back.isInTouchMode}, attached=${back.isAttachedToWindow}, shown=${back.isShown}, focusable=${back.isFocusable}", back.requestFocus())
        assertTrue("Back focus owner=${activity.currentFocus}", back.hasFocus())
        assertSame(link, back.focusSearch(View.FOCUS_DOWN))
        assertTrue(link.requestFocus())
        val scroll = activity.findViewById<ScrollView>(R.id.settingsScroll)
        scroll.isSmoothScrollingEnabled = false
        scroll.fullScroll(View.FOCUS_DOWN); layout()
        val visible = Rect()
        assertTrue(link.getGlobalVisibleRect(visible)); assertTrue(visible.height() >= 48)
        assertTrue(link.width <= scroll.width)
        assertEquals(0, notice.layout.getEllipsisCount(notice.layout.lineCount - 1))
        assertTrue(notice.left >= 0 && notice.right <= scroll.width)
        val website = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.themoviedb.org"))
        shadowOf(activity.packageManager).addResolveInfoForIntent(website, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = "test.browser"; name = "Browser" }
        })
        link.performClick()
        val launched = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, launched.action)
        assertEquals("https://www.themoviedb.org", launched.dataString)
        assertFalse(activity.packageManager.getActivityInfo(activity.componentName, PackageManager.GET_META_DATA).exported)
        back.performClick(); assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
