package com.beswatch.app.ui.catalog

import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.tmdb.TmdbLookup
import com.beswatch.app.data.tmdb.TmdbRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

/**
 * Prefers a TMDB poster for Archive-style titles and falls back to the artwork the source already
 * returned. The same lookup also carries TMDB genre ids so the section chips can categorise the card.
 * The cache is process-wide: paging and screen switches never repeat a request.
 */
internal class PosterEnricher(
    private val movie: suspend (String, String?) -> TmdbLookup? = { title, date -> TmdbRepository().lookup(title, date) },
    private val search: suspend (String) -> TmdbLookup? = { title -> TmdbRepository().lookupByTitle(title) },
    private val perBatch: Int = 8,
) {
    private val cache = ConcurrentHashMap<String, TmdbLookup>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    private fun key(title: String, date: String?) = title.trim().lowercase() + "|" + date.orEmpty().take(4)

    suspend fun lookup(title: String, date: String?): TmdbLookup? {
        if (title.isBlank()) return null
        val cacheKey = key(title, date)
        cache[cacheKey]?.let { return it }
        if (cacheKey in missing) return null
        val found = try {
            if (date.isNullOrBlank()) search(title) else movie(title, date)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
        if (found == null) missing += cacheKey else cache[cacheKey] = found
        return found
    }

    suspend fun poster(title: String, date: String?): String? = lookup(title, date)?.posterUrl

    /** Genre ids already resolved for this title, or null when nothing is cached yet. */
    fun cachedIds(title: String, date: String?): List<Int>? = cache[key(title, date)]?.genreIds

    suspend fun enrich(items: List<HomeSourceItem>): List<HomeSourceItem> {
        val targets = items.take(perBatch).filter { it.title.isNotBlank() }
        if (targets.isEmpty()) return items
        val resolved = coroutineScope {
            targets.map { item -> async { item.id to lookup(item.title, item.date) } }.awaitAll()
        }.toMap()
        return items.map { item ->
            val url = resolved[item.id]?.posterUrl ?: return@map item
            item.copy(poster = url)
        }
    }
}

/** Turkish labels for the TMDB movie genres used by the section chips. */
internal object TmdbGenres {
    private val labels = mapOf(
        28 to "Aksiyon", 12 to "Macera", 16 to "Animasyon", 35 to "Komedi", 80 to "Suç",
        99 to "Belgesel", 18 to "Dram", 10751 to "Aile", 14 to "Fantastik", 36 to "Tarih",
        27 to "Korku", 10402 to "Müzik", 9648 to "Gizem", 10749 to "Romantik", 878 to "Bilim Kurgu",
        10770 to "TV Film", 53 to "Gerilim", 10752 to "Savaş", 37 to "Vahşi Batı",
    )

    fun label(id: Int): String? = labels[id]
}
