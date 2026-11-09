package com.yourname.app.ui

import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.databinding.ItemArchiveMyListBinding

/** Explicit Home sizing; other users of the shared catalogue card retain their own dimensions. */
internal data class HomePosterCard(val posterWidthDp: Int) {
    fun bind(binding: ItemArchiveMyListBinding) {
        val density = binding.root.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        binding.root.apply {
            minimumHeight = 0
            minimumWidth = dp(48)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setBackgroundResource(R.drawable.home_card_background)
            layoutParams = RecyclerView.LayoutParams(dp(posterWidthDp + 8), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(12)
            }
        }
        binding.myListImage.layoutParams = binding.myListImage.layoutParams.apply {
            width = dp(posterWidthDp)
            height = dp(posterWidthDp * 3 / 2)
        }
        binding.myListTitle.apply {
            maxLines = 1
            textSize = 14f
            includeFontPadding = false
            TextViewCompat.setLineHeight(this, (18 * resources.displayMetrics.scaledDensity).toInt())
            layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { topMargin = dp(2) }
        }
    }
}
