package com.beswatch.app.ui.catalog

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** Soft radial wash anchored to the top-right corner of the content area. */
internal class PosterGlowDrawable(private val colour: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        val radius = maxOf(bounds.width() * 0.72f, 1f)
        paint.shader = RadialGradient(
            bounds.width() * 0.80f, bounds.height() * 0.16f, radius,
            intArrayOf(colour or 0xFF000000.toInt(), colour and 0x00FFFFFF or 0x55000000, 0x00000000),
            floatArrayOf(0f, 0.60f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(bounds, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}