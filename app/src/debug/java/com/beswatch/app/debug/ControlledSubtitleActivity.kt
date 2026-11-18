package com.beswatch.app.debug

import android.app.Activity
import android.graphics.Color
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.beswatch.app.R
import com.beswatch.app.ui.web.WebVttCue
import com.beswatch.app.ui.web.WebVttParser

/**
 * Debug-only controlled VTT harness. It runs a local media timeline and overlays local VTT cues;
 * it is never part of the release client.
 */
class ControlledSubtitleActivity : Activity() {
    private lateinit var overlay: TextView
    private lateinit var button: Button
    private lateinit var player: MediaPlayer
    private var tr: List<WebVttCue> = emptyList()
    private var en: List<WebVttCue> = emptyList()
    private var language: String? = "tr"
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 200)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tr = readVtt(R.raw.controlled_tr)
        en = readVtt(R.raw.controlled_en)
        val root = FrameLayout(this)
        root.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.catalog_movie_art)
                scaleType = ImageView.ScaleType.CENTER_CROP
            },
            FrameLayout.LayoutParams(-1, -1),
        )
        val title = TextView(this).apply {
            text = "BESWatch — yerel kontrollü VTT testi"
            setTextColor(Color.WHITE)
            textSize = 18f
            setBackgroundColor(Color.argb(180, 0, 0, 0))
            setPadding(16, 8, 16, 8)
        }
        root.addView(
            title,
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = 24
            },
        )
        overlay = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(180, 0, 0, 0))
            setPadding(20, 8, 20, 8)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply { bottomMargin = 120 }
        }
        root.addView(overlay)
        button = Button(this).apply {
            text = "Altyazı: Türkçe"
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener {
                language = when (language) {
                    "tr" -> "en"
                    "en" -> null
                    else -> "tr"
                }
                button.text = "Altyazı: " + when (language) {
                    "tr" -> "Türkçe"
                    "en" -> "English"
                    else -> "Kapalı"
                }
                render()
            }
        }
        root.addView(
            button,
            FrameLayout.LayoutParams(360, 56, Gravity.TOP or Gravity.START).apply {
                leftMargin = 24
                topMargin = 24
            },
        )
        setContentView(root)
        button.requestFocus()
        player = MediaPlayer.create(this, R.raw.controlled_audio).apply {
            isLooping = true
            setOnPreparedListener { start() }
        }
        player.start()
        handler.post(tick)
    }

    override fun onResume() {
        super.onResume()
        if (!player.isPlaying) player.start()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        player.release()
        super.onDestroy()
    }

    private fun render() {
        val cues = if (language == "tr") tr else en
        val cue = language?.let { WebVttParser.activeAt(cues, player.currentPosition.toLong()) }
        if (cue == null) {
            overlay.visibility = View.GONE
        } else {
            overlay.text = cue.text
            overlay.visibility = View.VISIBLE
            android.util.Log.i("ControlledVtt", "visible=${cue.text} position=${player.currentPosition}")
        }
    }

    private fun readVtt(id: Int): List<WebVttCue> =
        resources.openRawResource(id).bufferedReader(Charsets.UTF_8).use {
            WebVttParser.parse(it.readText())
        }
}
