package com.yourname.app.ui.catalog

import com.yourname.app.data.catalog.HomeSource
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.HomeSources
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.data.playability.PlayabilityCoordinator
import com.yourname.app.data.playability.PlayabilityKey
import java.security.MessageDigest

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
) {
    /** A verified row plus the provenance the UI needs to label and route it. */
    data class Row(val source: HomeSource, val item: HomeSourceItem, val token: String)

    private var loaded: List<Row> = emptyList()
    private var expiryAt: Long? = null
    private var inFlight = false

    fun all(): List<Row> = loaded

    /** Rows still verified at this instant; expired evidence is dropped rather than shown as inert. */
    fun freshRows(): List<Row> {
        if (loaded.isEmpty()) return emptyList()
        val fresh = loaded.filter { row ->
            row.item in coordinator.freshness(row.source, listOf(row.item), listOf(row.item)).items
        }
        if (fresh.size != loaded.size) loaded = fresh
        return fresh
    }

    /** Milliseconds until the next row expires, or null when nothing is held. */
    fun expiresInMillis(): Long? = expiryAt?.let { (it - now()).coerceAtLeast(0) }

    fun clear() {
        loaded = emptyList()
        expiryAt = null
    }

    /**
     * Loads and verifies every enabled source once. Concurrent callers share the same pass: the flag is
     * checked and set on the caller's thread, which is the main thread everywhere this is used.
     */
    suspend fun refresh() {
        if (inFlight) return
        inFlight = true
        try {
            val collected = mutableListOf<Row>()
            for (source in sources()) {
                val items = runCatching { load(source) }.getOrNull() ?: continue
                val limit = if (source.provider in listOf(HomeProvider.ARCHIVE, HomeProvider.TILVIDS))
                    HomeSources.VERIFY_WINDOW else HomeSources.MAX_SHELF_ITEMS
                val window = items.distinctBy { it.id }.take(limit)
                if (window.isEmpty()) continue
                val keys = PlayabilityKey.keys(source, window)
                val verified = mutableListOf<HomeSourceItem>()
                coordinator.verifyProgressively(
                    source, window,
                    deadlineMillis = deadlineMillis,
                    probeStartIndex = 0,
                    onRateLimited = { false },
                ) { item -> verified += item }
                window.forEachIndexed { index, item ->
                    if (item in verified) {
                        collected += Row(source, item, token(source, keys[index]))
                com.yourname.app.data.catalog.SourceIndex.remember(source, item.title)
                    }
                }
            }
            loaded = collected
            expiryAt = collected.mapNotNull { row ->
                coordinator.freshness(row.source, listOf(row.item), listOf(row.item)).expiresInMillis
            }.minOrNull()?.let { now() + it }
        } finally {
            inFlight = false
        }
    }

    private fun token(source: HomeSource, key: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest((source.key + "\n" + source.revision + "\n" + key).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
