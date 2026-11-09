package com.yourname.app.ui.catalog

import com.yourname.app.data.catalog.HomeSource
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.HomeSources
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.data.catalog.SourceIndex
import com.yourname.app.data.playability.PlayabilityCoordinator
import com.yourname.app.data.playability.PlayabilityKey
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * One bounded, activity-scoped list of **currently verified playable** items across the enabled sources.
 *
 * The Keşfet / Filmler / Diziler filters all read this single list, so switching filters never re-loads a
 * source and never runs a second verification pass. The window policy, probe deadline and key derivation
 * are exactly the ones Home uses, so the same item cannot be "verified" twice with different rules.
 *
 * Nothing here is metadata evidence: a row exists only because the verifier returned VERIFIED for it, and
 * [freshRows] re-checks that at read time so an expired row is never handed to the UI.
 */
internal class VerifiedCatalogue(
    private val sources: () -> List<HomeSource>,
    private val load: suspend (HomeSource) -> List<HomeSourceItem>,
    private val coordinator: PlayabilityCoordinator,
    private val deadlineMillis: Long = HomeSources.VERIFY_DEADLINE_MILLIS,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val batchSize: Int = 10,
    private val pageLoader: suspend (HomeSource, Int) -> List<HomeSourceItem> = { _, _ -> emptyList() },
) {
    /** A verified row plus the provenance the UI needs to label and route it. */
    data class Row(val source: HomeSource, val item: HomeSourceItem, val token: String)

    private var loaded: List<Row> = emptyList()
    private var expiryAt: Long? = null
    private var inFlight = false
    private val sourceOrder = LinkedHashMap<String, HomeSource>()
    private val pendingItems = LinkedHashMap<String, List<HomeSourceItem>>()
    private val cursors = HashMap<String, Int>()
    private val pages = HashMap<String, Int>()
    private val exhausted = HashSet<String>()

    fun all(): List<Row> = loaded

    /** True while a source still has loaded items that were not verified yet. */
    fun hasMore(): Boolean = sourceOrder.keys.any { key ->
        (cursors[key] ?: 0) < (pendingItems[key]?.size ?: 0) || key !in exhausted
    }

    /** Rows still verified at this instant; expired evidence is dropped rather than shown as inert. */
    fun freshRows(): List<Row> {
        if (loaded.isEmpty()) return emptyList()
        val fresh = loaded.filter { row ->
            row.item in coordinator.freshness(row.source, listOf(row.item), listOf(row.item)).items
        }
        if (fresh.size != loaded.size) loaded = fresh
        expiryAt = fresh.mapNotNull { row ->
            coordinator.freshness(row.source, listOf(row.item), listOf(row.item)).expiresInMillis
        }.minOrNull()?.let { now() + it }
        return fresh
    }

    /** Milliseconds until the next row expires, or null when nothing is held. */
    fun expiresInMillis(): Long? = expiryAt?.let { (it - now()).coerceAtLeast(0) }

    fun clear() {
        loaded = emptyList()
        expiryAt = null
        sourceOrder.clear()
        pendingItems.clear()
        cursors.clear()
        pages.clear()
        exhausted.clear()
    }

    /**
     * Loads every enabled source once and verifies the first [batchSize] items of each. Later batches are
     * requested by [loadMore], so the surface can grow 10 -> 20 -> 30 without re-reading a source.
     */
    /** Forgets sources that left the registry without re-fetching the ones that remain. */
    fun drop(keys: Set<String>) {
        if (keys.isEmpty()) return
        loaded = loaded.filterNot { it.source.key in keys }
        for (key in keys) {
            sourceOrder.remove(key); pendingItems.remove(key); cursors.remove(key)
            pages.remove(key); exhausted.remove(key)
        }
    }
    /** Refreshes every source, or only [only] keys when a single source changed. */
    suspend fun refresh(only: Set<String>? = null) {
        if (inFlight) return
            val targets = if (only == null) sources() else sources().filter { it.key in only }
        inFlight = true
        try {
            if (only == null) clear() else {
                loaded = loaded.filterNot { it.source.key in only }
                for (key in only) {
                    sourceOrder.remove(key); pendingItems.remove(key); cursors.remove(key)
                    pages.remove(key); exhausted.remove(key)
                }
            }
            for (source in targets) {
                val items = try { load(source) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { continue }
                currentCoroutineContext().ensureActive()
                val window = items.distinctBy { it.id }.take(HomeSources.MAX_SHELF_ITEMS)
                if (window.isEmpty()) continue
                sourceOrder[source.key] = source
                pendingItems[source.key] = window
                cursors[source.key] = 0
                pages[source.key] = 1
            }
            verifyNext(batchSize)
        } finally {
            inFlight = false
        }
    }

    /** Verifies the next [batchSize] items of every source; false when nothing is left. */
    suspend fun loadMore(): Boolean {
        if (inFlight || !hasMore()) return false
        inFlight = true
        try {
            val before = loaded.size
            verifyNext(batchSize)
            if (loaded.size == before) fetchNextPage()
            if (loaded.size == before && hasMore()) verifyNext(batchSize)
            return loaded.size > before
        } finally {
            inFlight = false
        }
    }

    /** Asks each source whose loaded window is used up for its next page; an empty page means exhausted. */
    private suspend fun fetchNextPage() {
        for ((key, source) in sourceOrder) {
            if (key in exhausted) continue
            val items = pendingItems[key] ?: continue
            if ((cursors[key] ?: 0) < items.size) continue
            val next = (pages[key] ?: 1) + 1
            val more = pageLoader(source, next)
            currentCoroutineContext().ensureActive()
            if (more.isEmpty()) { exhausted += key; continue }
            pages[key] = next
            val known = items.mapTo(HashSet()) { it.id }
            val unique = more.distinctBy { it.id }.filter { it.id !in known }
            pendingItems[key] = items + unique
        }
    }


    private suspend fun verifyNext(size: Int) {
        val added = mutableListOf<Row>()
        for ((key, source) in sourceOrder) {
            val items = pendingItems[key] ?: continue
            val from = cursors[key] ?: 0
            if (from >= items.size) continue
            val slice = items.subList(from, minOf(items.size, from + size))
            if (slice.isEmpty()) continue
            val keys = PlayabilityKey.keys(source, slice)
            val verified = mutableListOf<HomeSourceItem>()
            coordinator.verifyProgressively(
                source, slice,
                deadlineMillis = deadlineMillis,
                probeStartIndex = 0,
                onRateLimited = { false },
            ) { item -> verified += item }
            currentCoroutineContext().ensureActive()
            slice.forEachIndexed { index, item ->
                if (item in verified) {
                    added += Row(source, item, token(source, keys[index]))
                    SourceIndex.remember(source, item.title)
                }
            }
            cursors[key] = from + slice.size
        }
        if (added.isEmpty()) return
        loaded = loaded + added
        expiryAt = loaded.mapNotNull { row ->
            coordinator.freshness(row.source, listOf(row.item), listOf(row.item)).expiresInMillis
        }.minOrNull()?.let { now() + it }
    }


    private fun token(source: HomeSource, key: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest((source.key + "\n" + source.revision + "\n" + key).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
