package com.yourname.app.ui.catalog

import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.tmdb.TmdbMovie
import com.yourname.app.data.tmdb.TmdbRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

/**
 * Prefers a TMDB poster for Archive-style titles and falls back to the artwork the source already
 * returned. The cache is process-wide so paging and screen switches never repeat a lookup.
 */
internal class PosterEnricher(
    private val movie: suspend (String, String?) -> TmdbMovie? = { title, date -> TmdbRepository().movie(title, date) },
    private val search: suspend (String) -> String? = { title -> TmdbRepository().posterByTitle(title) },
    private val perBatch: Int = 8,
) {
    private val cache = ConcurrentHashMap<String, String>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    suspend fun poster(title: String, date: String?): String? {
        val key = title.trim().lowercase() + "|" + date.orEmpty().take(4)
        if (title.isBlank()) return null
        cache[key]?.let { return it }
        if (key in missing) return null
        val url = runCatching {
            if (date.isNullOrBlank()) search(title) else movie(title, date)?.posterUrl
        }.getOrNull()
        if (url == null) missing += key else cache[key] = url
        return url
    }

    suspend fun enrich(items: List<HomeSourceItem>): List<HomeSourceItem> {
        val targets = items.take(perBatch).filter { it.poster != null || it.title.isNotBlank() }
        if (targets.isEmpty()) return items
        val resolved = coroutineScope {
            targets.map { item -> async { item.id to poster(item.title, item.date) } }.awaitAll()
        }.toMap()
        return items.map { item ->
            val url = resolved[item.id] ?: return@map item
            item.copy(poster = url)
        }
    }
}