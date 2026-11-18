package com.beswatch.app.ui.web

import com.beswatch.app.data.playback.PlaybackSubject
import java.util.UUID

data class WebPlaybackPage(
    val pageUrl: String,
    val providerId: String,
    val subject: PlaybackSubject,
    val title: String,
    val posterUrl: String?,
)

/** In-memory handoff only; no page URL or identity is exposed to an external intent. */
object WebPlaybackPageStore {
    private const val MAX_ENTRIES = 8
    private const val TTL_MILLIS = 60_000L
    private val entries = linkedMapOf<String, Pair<WebPlaybackPage, Long>>()

    @Synchronized
    fun create(page: WebPlaybackPage, now: Long = System.currentTimeMillis()): String {
        if (entries.size >= MAX_ENTRIES) entries.remove(entries.keys.first())
        val token = UUID.randomUUID().toString()
        entries[token] = page to (now + TTL_MILLIS)
        return token
    }

    @Synchronized
    fun get(token: String?, now: Long = System.currentTimeMillis()): WebPlaybackPage? {
        val entry = token?.let(entries::get) ?: return null
        if (now >= entry.second) {
            entries.remove(token)
            return null
        }
        return entry.first
    }
}
