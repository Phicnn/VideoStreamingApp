package com.beswatch.app.player

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SubtitlePreferencesTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun defaultsAreMediumAndBlackAndSurviveReopen() {
        context.getSharedPreferences("player_subtitle_settings", Context.MODE_PRIVATE).edit().clear().commit()
        val prefs = SubtitlePreferences(context)
        assertEquals(SubtitleFontSize.MEDIUM, prefs.fontSize)
        assertEquals(SubtitleBackground.BLACK, prefs.background)

        prefs.fontSize = SubtitleFontSize.LARGE
        prefs.background = SubtitleBackground.TRANSPARENT

        val reopened = SubtitlePreferences(context)
        assertEquals(SubtitleFontSize.LARGE, reopened.fontSize)
        assertEquals(SubtitleBackground.TRANSPARENT, reopened.background)
    }

    @Test fun unknownStoredValuesFallBackToDefaults() {
        context.getSharedPreferences("player_subtitle_settings", Context.MODE_PRIVATE).edit()
            .putString("font_size", "HUGE").putString("background", "BLUR").commit()
        val prefs = SubtitlePreferences(context)
        assertEquals(SubtitleFontSize.MEDIUM, prefs.fontSize)
        assertEquals(SubtitleBackground.BLACK, prefs.background)
    }

    @Test fun textSizeIsOrderedAndClampedForSmallAndHugeSurfaces() {
        val density = 1.33f
        val small = SubtitlePreferences.textSizePx(720, density, SubtitleFontSize.SMALL)
        val medium = SubtitlePreferences.textSizePx(720, density, SubtitleFontSize.MEDIUM)
        val large = SubtitlePreferences.textSizePx(720, density, SubtitleFontSize.LARGE)
        assertTrue(small < medium && medium < large)
        assertEquals(14f * density, SubtitlePreferences.textSizePx(1, density, SubtitleFontSize.SMALL), 0.01f)
        assertEquals(44f * density, SubtitlePreferences.textSizePx(100_000, density, SubtitleFontSize.LARGE), 0.01f)
        // Medium on a 720p TV stays well below the old 36 px (0.050 fraction).
        assertTrue(medium < 30f)
    }
}
