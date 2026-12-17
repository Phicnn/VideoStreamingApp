package com.beswatch.app.ui.tmdb

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.beswatch.app.R
import com.beswatch.app.data.playback.PlaybackCandidate

/** BESWatch black/red source picker for multiple Stremio sources; D-pad friendly. */
class StremioSourcePickerDialog(
    context: android.content.Context,
    private val candidates: List<PlaybackCandidate>,
    private val onSelected: (PlaybackCandidate) -> Unit,
) : Dialog(context) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(32, 24, 32, 24)
        }
        val title = TextView(context).apply {
            text = context.getString(R.string.stremio_picker_title)
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(0, 0, 0, 12)
        }
        root.addView(title)

        val scroll = ScrollView(context)
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var firstButton: Button? = null
        for (candidate in candidates) {
            val label = candidate.label?.takeIf { it.isNotBlank() }
                ?: candidate.sourceKey.substringAfter(":", candidate.sourceKey)
            val quality = candidate.quality?.takeIf { it.isNotBlank() }
            val mime = candidate.mimeType?.takeIf { it.isNotBlank() }
            val addon = candidate.sourceKey.substringAfter(":", candidate.sourceKey)
            val lines = buildList {
                add(label)
                if (quality != null) add("Kalite: $quality")
                if (mime != null) add("Tür: $mime")
                add("Add-on: $addon")
                candidate.description?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            val button = Button(context).apply {
                text = lines.joinToString("\n")
                isAllCaps = false
                gravity = Gravity.START
                setTextColor(Color.WHITE)
                textSize = 13f
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1B1B1B"))
                    setStroke(2, Color.parseColor("#B71C1C"))
                    cornerRadius = 10f
                }
                setOnFocusChangeListener { _, focused ->
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(if (focused) "#B71C1C" else "#1B1B1B"))
                        setStroke(3, if (focused) Color.WHITE else Color.parseColor("#B71C1C"))
                        cornerRadius = 10f
                    }
                }
                setOnClickListener {
                    onSelected(candidate)
                    dismiss()
                }
            }
            list.addView(button, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 8 })
            if (firstButton == null) firstButton = button
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f,
        ))
        setContentView(root)
        window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        window?.setBackgroundDrawableResource(android.R.color.black)
        firstButton?.requestFocus()
    }
}
