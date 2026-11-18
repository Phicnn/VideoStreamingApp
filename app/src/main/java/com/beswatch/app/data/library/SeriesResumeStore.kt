package com.beswatch.app.data.library

import android.content.Context
import android.content.SharedPreferences

/**
 * Last-opened series episode. This is separate from verified progress: opening an episode records
 * the identity, while only the player's confirmed position may be shown as a resume time.
 */
class SeriesResumeStore(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences("series_resume_state", Context.MODE_PRIVATE)

    fun save(seriesId: Int, seasonNumber: Int, episodeNumber: Int) {
        if (seriesId <= 0 || seasonNumber < 0 || episodeNumber < 0) return
        preferences.edit().putString(key(seriesId), "$seasonNumber:$episodeNumber").apply()
    }

    fun last(seriesId: Int): EpisodeRef? {
        if (seriesId <= 0) return null
        val raw = preferences.getString(key(seriesId), null) ?: return null
        val parts = raw.split(':')
        if (parts.size != 2) return null
        val season = parts[0].toIntOrNull() ?: return null
        val episode = parts[1].toIntOrNull() ?: return null
        if (season < 0 || episode < 0) return null
        return EpisodeRef(season, episode)
    }

    private fun key(seriesId: Int) = "last_series_$seriesId"
}
