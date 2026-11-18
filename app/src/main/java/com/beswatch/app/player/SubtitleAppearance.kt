package com.beswatch.app.player

import android.content.Context
import android.graphics.Color
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat

/** Three-step subtitle size; scaled by the player height and clamped so text never dominates. */
internal enum class SubtitleFontSize(val fraction: Float) {
    SMALL(0.025f),
    MEDIUM(0.032f),
    LARGE(0.040f),
}

internal enum class SubtitleBackground(val color: Int) {
    BLACK(Color.BLACK),
    TRANSPARENT(Color.TRANSPARENT),
}

/** Persistent subtitle appearance; the player applies it to the live SubtitleView immediately. */
internal class SubtitlePreferences(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var fontSize: SubtitleFontSize
        get() = enumValue(prefs.getString(KEY_SIZE, null), SubtitleFontSize.MEDIUM)
        set(value) { prefs.edit().putString(KEY_SIZE, value.name).apply() }

    var background: SubtitleBackground
        get() = enumValue(prefs.getString(KEY_BACKGROUND, null), SubtitleBackground.BLACK)
        set(value) { prefs.edit().putString(KEY_BACKGROUND, value.name).apply() }

    companion object {
        private const val FILE = "player_subtitle_settings"
        private const val KEY_SIZE = "font_size"
        private const val KEY_BACKGROUND = "background"

        private inline fun <reified T : Enum<T>> enumValue(name: String?, fallback: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: fallback

        @androidx.annotation.OptIn(UnstableApi::class)
        internal fun styleFor(size: SubtitleFontSize, background: SubtitleBackground) = CaptionStyleCompat(
            Color.WHITE,
            background.color,
            Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_NONE,
            Color.TRANSPARENT,
            null,
        )

        /**
         * Player-height-relative size with device-density clamps: 14 dp minimum, 44 dp maximum.
         * Keeps subtitle text readable without covering the frame or overflowing narrow phones.
         */
        internal fun textSizePx(playerHeightPx: Int, density: Float, size: SubtitleFontSize): Float =
            (playerHeightPx.coerceAtLeast(1) * size.fraction).coerceIn(14f * density, 44f * density)
    }
}

/** Bridge between the player popup and the Activity that owns the SubtitleView and preferences. */
internal interface SubtitleUiActions {
    val fontSize: SubtitleFontSize
    val background: SubtitleBackground
    fun setFontSize(value: SubtitleFontSize)
    fun setBackground(value: SubtitleBackground)

    /** Release name of the downloaded external subtitle for the current video, if selected. */
    fun selectedExternalLabel(): String?

    /** Media3 track id of the downloaded external subtitle, or null when none is merged. */
    fun externalTrackId(): String?

    /** Removes the downloaded/track override so "Kapalı"/"Otomatik" cannot resurrect it later. */
    fun clearExternalSubtitle()
}
