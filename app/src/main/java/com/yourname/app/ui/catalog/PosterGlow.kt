package com.yourname.app.ui.catalog

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Extracts one calm accent from a poster so the Home background can hint at it. Greyscale or
 * near-black artwork returns null, which means "keep the plain dark background".
 */
internal object PosterGlow {
    private const val SIZE = 24
    private const val MAX_SATURATION = 0.95f
    private const val MAX_VALUE = 0.95f

    fun swatch(source: Bitmap?): Int? {
        if (source == null || source.isRecycled) return null
        val scaled = if (source.width == SIZE && source.height == SIZE) source
        else Bitmap.createScaledBitmap(source, SIZE, SIZE, false)
        val pixels = IntArray(SIZE * SIZE)
        scaled.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        if (scaled !== source) scaled.recycle()

        var red = 0; var green = 0; var blue = 0; var used = 0
        for (pixel in pixels) {
            if ((pixel ushr 24) and 0xFF < 200) continue
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            if (max < 24 || min > 235) continue      // near black / blown-out white
            if (max - min < 22) continue             // tinted greyscale has no usable hue
            red += r; green += g; blue += b; used++
        }
        if (used * 10 < pixels.size) return null
        red /= used; green /= used; blue /= used
        val hsv = FloatArray(3)
        Color.RGBToHSV(calm(red), calm(green), calm(blue), hsv)
        hsv[1] = (hsv[1] * 1.5f + 0.15f).coerceAtMost(MAX_SATURATION)
        hsv[2] = hsv[2].coerceAtMost(MAX_VALUE)
        return Color.HSVToColor(hsv)
    }

    /** Pulls the accent toward the middle so it never fights the red selection colour. */
    private fun calm(value: Int): Int = ((value * 0.85f) + 20f).toInt().coerceIn(0, 235)
}