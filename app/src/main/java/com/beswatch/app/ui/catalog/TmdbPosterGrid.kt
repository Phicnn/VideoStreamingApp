package com.beswatch.app.ui.catalog

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager

internal fun tmdbPosterGapDp(television: Boolean): Int = if (television) 12 else 10

internal fun tmdbPosterColumns(availablePx: Int, density: Float, television: Boolean): Int {
    val minimumCardPx = ((if (television) 132 else 124) * density).toInt()
    val gapPx = (tmdbPosterGapDp(television) * density).toInt()
    return (availablePx / (minimumCardPx + gapPx)).coerceAtLeast(1)
}

/** Consistent interior gutters with the outer card edges aligned to the viewport. */
internal fun setTmdbPosterOffsets(out: Rect, view: View, columns: Int, gap: Int, bottom: Int, rtl: Boolean) {
    val column = ((view.layoutParams as? GridLayoutManager.LayoutParams)?.spanIndex ?: 0)
        .coerceIn(0, columns - 1)
    val start = column * gap / columns
    val end = gap - (column + 1) * gap / columns
    if (rtl) out.set(end, 0, start, bottom) else out.set(start, 0, end, bottom)
}
