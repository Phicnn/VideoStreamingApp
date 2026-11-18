package com.beswatch.app.ui.catalog

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PosterGlowTest {
    private fun bitmap(color: Int) = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    @Test fun solidColourPosterYieldsAColour() {
        val swatch = PosterGlow.swatch(bitmap(Color.rgb(30, 80, 190)))
        assertNotNull(swatch)
        val blue = swatch!! and 0xFF
        val red = (swatch shr 16) and 0xFF
        assertTrue("blue must dominate: r=$red b=$blue", blue > red)
    }

    @Test fun greyPosterFallsBackToThePlainBackground() {
        assertNull(PosterGlow.swatch(bitmap(Color.rgb(120, 120, 120))))
    }

    @Test fun blackAndWhitePostersDoNotProduceAGlow() {
        assertNull(PosterGlow.swatch(bitmap(Color.BLACK)))
        assertNull(PosterGlow.swatch(bitmap(Color.WHITE)))
        assertNull(PosterGlow.swatch(null))
    }

    @Test fun theAccentStaysCalm() {
        val swatch = PosterGlow.swatch(bitmap(Color.rgb(255, 0, 0)))!!
        assertTrue("red channel must be clamped", ((swatch shr 16) and 0xFF) <= 235)
    }

    @Test fun theAccentNeverBecomesAFullSaturatedColour() {
        val swatch = PosterGlow.swatch(bitmap(Color.rgb(20, 60, 240)))!!
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(swatch, hsv)
        assertTrue("saturation clamped: ${hsv[1]}", hsv[1] <= 0.96f)
    }}
