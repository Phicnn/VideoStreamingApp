package com.beswatch.app.ui.catalog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PosterGlowDrawableTest {
    @Test fun theWashIsStrongestNearTheTopRightAndFadesToNothing() {
        val bitmap = Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLACK)
        val drawable = PosterGlowDrawable(Color.MAGENTA)
        drawable.setBounds(0, 0, 200, 120)
        drawable.draw(Canvas(bitmap))
        val near = bitmap.getPixel(164, 22)
        val far = bitmap.getPixel(2, 118)
        assertTrue("corner must receive the wash", Color.red(near) > 40)
        assertTrue("far corner must stay plain", Color.red(far) < Color.red(near) / 3)
    }
}