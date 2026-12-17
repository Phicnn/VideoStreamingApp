package com.beswatch.app.ui.stremio

import android.os.Bundle
import android.view.View
import com.beswatch.app.data.stremio.StremioCatalogDefinition
import com.beswatch.app.data.stremio.StremioCatalogItem
import com.beswatch.app.data.stremio.StremioClient
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.AnimeSeriesCard
import com.beswatch.app.data.stremio.AnimeSeriesGrouping
import com.beswatch.app.data.stremio.KitsuRelationClient
import com.beswatch.app.data.stremio.RelationEvidence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One catalog data controller shared by the main shell and the existing technical screen. */
class AnimeCatalogController(
    private val scope: CoroutineScope,
    private val clientFor: (String) -> StremioClient,
    private val initialBase: String?,
    private val enabledBases: () -> List<String>,
    initialState: Bundle? = null,
    private val compactCategory: Boolean = false,
    private val changed: () -> Unit,
) {
    private data class Restore(val id: String, val type: String, val search: String, val genre: String?)

    val entries = mutableListOf<StremioCatalogItem>()
    private val accumulated = mutableListOf<StremioCatalogItem>()
    private var cards = emptyList<AnimeSeriesCard>()
    private var knownRelations = emptyMap<String, RelationEvidence>()
    private var discovered = emptyList<StremioCatalogItem>()
    private val blockedExpansionMembers = mutableSetOf<String>()
    // Context-session caches include negative answers. No eviction/retry loop or persistence.
    private val memberCache = linkedMapOf<Pair<String, String>, StremioCatalogItem?>()
    private val expansionAttempts = mutableSetOf<Pair<String, String>>()
    private val expansionQueue = java.util.ArrayDeque<StremioCatalogItem>()
    private var expansionWorker: Job? = null
    private var metadataClient: StremioClient? = null
    private val relations = KitsuRelationClient { id ->
        (metadataClient ?: clientFor(baseUrl.orEmpty())).fetchKitsuRelations(id)
    }
    private val enrichments = mutableSetOf<Job>()
    var manifest: StremioManifest? = null
        private set
    var catalog: StremioCatalogDefinition? = null
        private set
    var catalogs: List<StremioCatalogDefinition> = emptyList()
        private set
    var baseUrl: String? = null
        private set
    var selectedId: String? = null
    var appliedSearch: String = ""
        private set
    var appliedGenre: String? = null
        private set
    var nextSkip: Int? = 0
        private set
    var loading = false
        private set
    var failed = false
        private set
    var generation = 0
        private set

    private var restore: Restore? = null
    private var pendingRestoreFocus = false
    private var pendingFocusId: String? = null
    private var request: Job? = null
    private var restorePageLoads = 0
    private var initialized = false

    val visibleCatalogs: List<StremioCatalogDefinition> get() = catalogs.filter { it.type == catalog?.type }
    val hasNext: Boolean get() = catalog != null && nextSkip != null
    val nextPageAvailable: Boolean get() = !loading && !failed && hasNext
    val hasProvider: Boolean get() = manifest != null
    val noCompatibleCatalog: Boolean get() = manifest != null && catalogs.isEmpty()
    val currentType: String? get() = catalog?.type
    val hasSearch: Boolean get() = catalog?.extra("search") != null
    val searchRequired: Boolean get() = catalog?.extra("search")?.isRequired == true
    val preview: List<StremioCatalogItem> get() = entries.take(10)
    val selectedEntry: StremioCatalogItem? get() = entries.firstOrNull { it.id == selectedId }
    val selectedKey: String? get() = selectedEntry?.let { keyFor(it.id, it.type) }

    init {
        val savedBase = initialState?.getString(BASE)?.takeIf { it.isNotBlank() }
        baseUrl = initialBase?.takeIf { it.isNotBlank() }
            ?: savedBase?.takeIf { it in enabledBases() }
            ?: enabledBases().firstOrNull()
        if (initialState != null && (savedBase == null || savedBase == baseUrl)) {
            selectedId = initialState.getString(SELECTED_ID)
            appliedSearch = initialState.getString(SEARCH).orEmpty().take(MAX_SEARCH_LENGTH)
            appliedGenre = initialState.getString(GENRE)?.takeIf { it.isNotBlank() }
            pendingRestoreFocus = selectedId?.isNotBlank() == true
            val id = initialState.getString(CATALOG_ID)
            val type = initialState.getString(CATALOG_TYPE)
            if (!id.isNullOrBlank() && !type.isNullOrBlank()) {
                restore = Restore(id, type, appliedSearch, appliedGenre)
            }
        }
    }

    fun keyFor(id: String, type: String): String = listOf(
        baseUrl.orEmpty(), catalog?.id.orEmpty(), catalog?.type.orEmpty(), type, id,
    ).joinToString("\u0000")

    fun membersFor(item: StremioCatalogItem): List<StremioCatalogItem> =
        cards.firstOrNull { it.representative == item }?.members ?: listOf(item)

    /** Raw ids of the selected logical group, so presentation changes reconcile by membership. */
    val selectedMemberIds: Set<String>
        get() = cards.firstOrNull { card -> card.members.any { it.id == selectedId } }
            ?.members?.mapTo(mutableSetOf()) { it.id }.orEmpty()

    /** Current representative of the group that contains [id], or null when it is no longer shown. */
    fun representativeFor(id: String): StremioCatalogItem? =
        cards.firstOrNull { card -> card.members.any { it.id == id } }?.representative

    fun detailsIntent(context: android.content.Context, item: StremioCatalogItem): android.content.Intent =
        AnimeDetailsActivity.intent(
            context, baseUrl.orEmpty(), item.type, item.id,
            catalog?.id, catalog?.type, appliedSearch, appliedGenre, membersFor(item),
        )

    fun supportedGenres(): List<String> = catalogs
        .filter { it.type == currentType && it.extra("search")?.isRequired != true }
        .flatMap { it.extra("genre")?.options.orEmpty() }.distinct()

    fun genreIndex(value: String?): Int? = supportedGenres().indexOf(value).takeIf { it >= 0 }?.plus(1)

    fun selectGenre(value: String?) {
        if (value != null && value !in supportedGenres()) return
        val chosen = if (value == null) catalog else catalogs.firstOrNull {
            it.type == currentType && it.extra("genre")?.options?.contains(value) == true &&
                it.extra("search")?.isRequired != true
        }
        if (chosen == null || appliedGenre == value && catalog == chosen) return
        resetForQuery()
        catalog = chosen
        appliedGenre = value
        if (!hasSearch) appliedSearch = ""
        restore = null
        nextSkip = 0
        loadNextPage()
    }

    fun selectType(type: String?) {
        if (type == currentType) return
        val chosen = catalogs.firstOrNull { it.type == type } ?: return
        if (chosen == catalog) return
        resetForQuery()
        catalog = chosen
        appliedSearch = ""
        appliedGenre = null
        restore = null
        nextSkip = 0
        loadNextPage()
    }

    fun selectCatalog(value: StremioCatalogDefinition?) {
        val chosen = catalogs.firstOrNull { it == value } ?: return
        if (chosen == catalog) return
        resetForQuery()
        catalog = chosen
        appliedSearch = ""
        appliedGenre = null
        restore = null
        nextSkip = 0
        loadNextPage()
    }

    fun selectItem(item: StremioCatalogItem) {
        prioritizeVisible(listOf(item))
        if (selectedId == item.id) {
            pendingFocusId = null
            pendingRestoreFocus = false
            return
        }
        selectedId = item.id
        pendingFocusId = null
        pendingRestoreFocus = false
        changed()
    }

    fun submit(search: String = "", genre: String? = null) {
        resetForQuery()
        appliedSearch = search.trim().take(MAX_SEARCH_LENGTH)
        appliedGenre = genre?.takeIf { catalog?.extra("genre")?.options?.contains(it) == true }
        restore = null
        nextSkip = 0
        loadNextPage()
    }

    fun start() {
        if (initialized && (manifest != null || failed)) return
        initialized = true
        loadManifest()
    }

    fun refreshBaseIfChanged() {
        if (initialBase != null) { start(); return }
        val enabled = enabledBases()
        if (baseUrl in enabled && !initialized) { start(); return }
        if (baseUrl in enabled && (loading || manifest != null)) return
        resetAll()
        baseUrl = enabled.firstOrNull()
        initialized = true
        loadManifest()
    }

    fun retry() {
        failed = false
        if (catalog != null && entries.isEmpty()) {
            nextSkip = 0
            loadNextPage()
        } else {
            resetForQuery()
            loadManifest()
        }
    }

    fun save(out: Bundle) {
        out.putString(BASE, baseUrl)
        out.putString(SELECTED_ID, selectedId)
        out.putString(CATALOG_ID, catalog?.id)
        out.putString(CATALOG_TYPE, catalog?.type)
        out.putString(SEARCH, appliedSearch)
        out.putString(GENRE, appliedGenre)
    }

    fun loadNextPage() {
        val chosen = catalog ?: return
        val base = baseUrl ?: return
        val sourceManifest = manifest ?: return
        val skip = nextSkip ?: return
        if (loading || searchRequired && appliedSearch.isBlank()) { changed(); return }
        loading = true
        failed = false
        changed()
        val issued = ++generation
        // An append invalidates publication, not the bounded in-flight lookup. Cancelling it here
        // would poison the session's negative cache just because the next raw page arrived.
        expansionQueue.clear()
        // A new raw page can close a previously unresolved component. Recompute visible candidates
        // from cached answers; failures are still not network retries.
        expansionAttempts.clear()
        request = scope.launch {
            try {
                val extras = appliedGenre?.let { mapOf("genre" to it) }
                    ?.takeIf { chosen.extra("genre") != null }.orEmpty()
                val metadata = clientFor(base).also { metadataClient = it }
                val page = metadata.fetchCatalog(base, sourceManifest, chosen, appliedSearch, skip, extras)
                if (issued != generation) return@launch
                val ids = accumulated.mapTo(mutableSetOf()) { it.type + "\u0000" + it.id }
                val added = page.items.filter { ids.add(it.type + "\u0000" + it.id) }
                accumulated.addAll(added)
                // Always publish provider data first. Enrichment is optional, not a loading gate.
                publishCards(AnimeSeriesGrouping.cards(accumulated, knownRelations, discovered, blockedExpansionMembers))
                nextSkip = nextSkipAfterResults(page, added.size, chosen.extra("skip") != null)
                loading = false
                failed = false
                if (pendingRestoreFocus && !selectedId.isNullOrBlank() && selectedEntry == null) {
                    restorePageLoads++
                    if (nextSkip != null && restorePageLoads < MAX_RESTORE_PAGE_LOADS) {
                        changed()
                        loadNextPage()
                        return@launch
                    }
                    pendingRestoreFocus = false
                    pendingFocusId = null
                } else {
                    pendingRestoreFocus = false
                    pendingFocusId = selectedId
                }
                changed()
                enrich(issued)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (issued != generation) return@launch
                loading = false
                failed = true
                changed()
            }
        }
    }

    private fun publishCards(value: List<AnimeSeriesCard>) {
        val selected = selectedId
        val previousMembers = cards.firstOrNull { card -> card.members.any { it.id == selected } }?.members.orEmpty()
        cards = value
        entries.clear()
        entries.addAll(value.map { it.representative })
        val reconciled = value.firstOrNull { card -> card.members.any { it.id == selected } }
            ?: previousMembers.firstNotNullOfOrNull { old ->
                value.firstOrNull { card -> card.members.any { it.id == old.id && it.type == old.type } }
            }
        reconciled?.let { card ->
            selectedId = card.representative.id
            if (selected != selectedId) pendingFocusId = selectedId
        }
    }

    private fun enrich(issued: Int) {
        if (issued != generation) return
        prioritizeVisible(listOfNotNull(selectedEntry) + entries.take(MAX_QUEUED_EXPANSIONS))
    }

    /** Only the initial visible window and actual attached/focused records can enqueue optional IO. */
    fun prioritizeVisible(items: List<StremioCatalogItem>) {
        if (loading || manifest == null || catalog == null) return
        for (item in items) {
            if (expansionAttempts.size >= MAX_EXPANSION_IDS) break
            val raw = accumulated.firstOrNull { it.id == item.id && it.type == item.type }
                ?: cards.firstOrNull { it.representative == item }?.members?.firstOrNull { member ->
                    accumulated.any { it.id == member.id && it.type == member.type }
                } ?: continue
            val identity = raw.type to raw.id
            if (!KitsuRelationClient.isKitsuId(raw.id) || raw.type !in setOf("anime", "series") ||
                !expansionAttempts.add(identity)) continue
            if (expansionQueue.size >= MAX_QUEUED_EXPANSIONS) {
                if (items.size != 1) {
                    expansionAttempts.remove(identity)
                    break
                }
                expansionQueue.removeLast().let { expansionAttempts.remove(it.type to it.id) }
            }
            if (items.size == 1) expansionQueue.addFirst(raw) else expansionQueue.addLast(raw)
        }
        if (expansionWorker?.isActive == true || expansionQueue.isEmpty()) return
        val base = baseUrl ?: return
        val sourceManifest = manifest ?: return
        val metadata = metadataClient ?: return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                while (expansionQueue.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    val issued = generation
                    val seed = expansionQueue.removeFirst()
                    val snapshot = accumulated.toList()
                    val evidence = linkedMapOf<String, RelationEvidence>()
                    val candidates = linkedMapOf<String, StremioCatalogItem>()
                    val completed = withTimeoutOrNull(EXPANSION_DEADLINE_MS) {
                        resolveComponent(seed, snapshot, base, sourceManifest, metadata, evidence, candidates)
                    } == true
                    if (issued != generation || snapshot != accumulated) continue
                    // Evidence is atomic per candidate. A timeout/budget failure cannot publish a
                    // partially verified group, including when an earlier page had already grouped it.
                    knownRelations = knownRelations + evidence
                    val proposed = (discovered + candidates.values).distinctBy { it.type to it.id }
                    val checked = AnimeSeriesGrouping.cards(snapshot, knownRelations, proposed)
                    val accepted = candidates.isEmpty() || checked.any { card ->
                        card.members.any { it.id == seed.id } &&
                            candidates.keys.all { id -> card.members.any { it.id == id } }
                    }
                    // Keep real evidence intact (including its edges). A rejected expanded branch
                    // must not turn into an apparently valid truncated group on the next unrelated
                    // publication merely because its supporting candidates were not admitted.
                    if (!completed || !accepted) {
                        blockedExpansionMembers.addAll(evidence.keys + seed.id)
                    } else {
                        // A later REAL page may close the failed candidate. Remove its veto only
                        // after this bounded attempt has checked every member of the entire group.
                        checked.firstOrNull { card -> card.members.any { it.id == seed.id } }
                            ?.takeIf { card -> card.members.all { it.id in evidence } }
                            ?.let { card -> blockedExpansionMembers.removeAll(card.members.map { it.id }.toSet()) }
                    }
                    val result = AnimeSeriesGrouping.cards(snapshot, knownRelations, proposed, blockedExpansionMembers)
                    val admitted = result.flatMap { it.members }.mapTo(mutableSetOf()) { it.type to it.id }
                    discovered = proposed.filter { (it.type to it.id) in admitted }
                    publishCards(result)
                    changed()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Already visible original entries remain usable.
            }
        }
        expansionWorker = job
        enrichments.add(job)
        job.invokeOnCompletion { enrichments.remove(job) }
        job.start()
    }

    /** One breadth-first attempt, with shared budgets and no publication until its graph is closed. */
    private suspend fun resolveComponent(
        seed: StremioCatalogItem,
        snapshot: List<StremioCatalogItem>,
        base: String,
        sourceManifest: StremioManifest,
        metadata: StremioClient,
        evidence: MutableMap<String, RelationEvidence>,
        candidates: MutableMap<String, StremioCatalogItem>,
    ): Boolean {
        val loaded = snapshot.groupBy { it.id }
        val pending = java.util.ArrayDeque<String>().apply { add(seed.id) }
        // Enqueue once: reciprocal edges share the same shortest distance and operation budget.
        val depths = linkedMapOf(seed.id to 0)
        fun enqueue(id: String, depth: Int) {
            if (id !in depths) {
                depths[id] = depth
                pending.addLast(id)
            }
        }
        var metaRequests = 0
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val id = pending.removeFirst()
            if (evidence.size >= MAX_RELATIONSHIP_REQUESTS) return false
            val answer = relations.relations(id)
            evidence[id] = answer
            if (answer !is RelationEvidence.Complete) return false
            for (relation in answer.relations) {
                if (!AnimeSeriesGrouping.isContinuation(relation)) continue
                if (relation.movie || !KitsuRelationClient.isKitsuId(relation.destination)) return false
                val destination = relation.destination
                val depth = depths.getValue(id) + 1
                if (destination in loaded || destination in candidates) {
                    enqueue(destination, depth)
                } else if (relation.role in setOf("prequel", "sequel")) {
                    // Providers without this declared meta capability retain the pre-expansion
                    // accumulated-only grouping contract; no alternate provider/type is tried.
                    if (!sourceManifest.permits("meta", seed.type, destination)) continue
                    if (depth > DISCOVERY_DEPTH) return false
                    if (candidates.size >= AnimeSeriesGrouping.MAX_DISCOVERED_MEMBERS) return false
                    val key = seed.type to destination
                    if (!memberCache.containsKey(key)) {
                        if (metaRequests >= MAX_METADATA_REQUESTS || memberCache.size >= MAX_EXPANSION_IDS) return false
                        metaRequests++
                        memberCache[key] = null
                        try {
                            val member = relations.memberMetadata {
                                metadata.fetchSeriesMember(base, sourceManifest, seed.type, destination)
                            }
                            currentCoroutineContext().ensureActive()
                            memberCache[key] = member
                        } catch (_: TimeoutCancellationException) {
                            // A bounded metadata timeout is a negative answer, not a worker retry.
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Negative cache: another visible seed cannot turn this into a retry loop.
                        }
                    }
                    val member = memberCache[key] ?: return false
                    candidates[destination] = member
                    enqueue(destination, depth)
                } else {
                    // An unresolved parent_story has no direction and never authorizes discovery.
                    if (id !in loaded) return false
                }
            }
        }
        // Keep the accumulated-only contract. Once support metadata participates, ALL relevant
        // endpoints must be within this attempt's depth bound, including already loaded members.
        return candidates.isEmpty() || depths.values.all { it <= DISCOVERY_DEPTH }
    }

    private fun cancelEnrichment() {
        enrichments.toList().forEach { it.cancel() }
        enrichments.clear()
        expansionQueue.clear()
        expansionWorker = null
    }

    private fun loadManifest() {
        val base = baseUrl ?: return changed()
        request?.cancel()
        cancelEnrichment()
        loading = true
        failed = false
        changed()
        val issued = ++generation
        request = scope.launch {
            try {
                val result = clientFor(base).fetchManifest(base)
                if (issued != generation) return@launch
                manifest = result
                catalogs = result.animeCatalogs
                val saved = restore
                val selected = catalogs.firstOrNull { it.id == saved?.id && it.type == saved.type }
                    ?: if (compactCategory) catalogs.firstOrNull {
                        it.extra("search")?.isRequired != true && it.extra("genre") != null && it.extra("skip") != null
                    } else null
                    ?: catalogs.firstOrNull { it.extra("search")?.isRequired != true }
                    ?: catalogs.firstOrNull()
                catalog = selected
                if (saved != null && selected != null && selected.id == saved.id && selected.type == saved.type) {
                    appliedSearch = saved.search.take(MAX_SEARCH_LENGTH)
                    appliedGenre = saved.genre?.takeIf { selected.extra("genre")?.options?.contains(it) == true }
                } else {
                    appliedSearch = if (selected?.extra("search") == null) "" else appliedSearch
                    appliedGenre = appliedGenre?.takeIf { selected?.extra("genre")?.options?.contains(it) == true }
                }
                restore = null
                loading = false
                if (catalog != null) {
                    nextSkip = 0
                    loadNextPage()
                } else changed()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (issued != generation) return@launch
                loading = false
                failed = true
                changed()
            }
        }
    }

    /** Same current opaque identity, current data/provider scope and a real attached, shown card. */
    fun requestPendingFocus(view: View, ending: Boolean) {
        val expected = pendingFocusId ?: return
        if (expected != selectedId || view.tag != expected || selectedEntry?.id != expected ||
            ending || !view.isAttachedToWindow || !view.isShown) return
        view.post {
            if (pendingFocusId == expected && selectedId == expected && view.tag == expected && !ending &&
                view.isAttachedToWindow && view.isShown) {
                view.requestFocus()
                if (pendingFocusId == expected) pendingFocusId = null
            }
        }
    }

    private fun resetForQuery() {
        request?.cancel()
        cancelEnrichment()
        generation++
        loading = false
        pendingFocusId = null
        pendingRestoreFocus = false
        entries.clear()
        accumulated.clear()
        cards = emptyList()
        knownRelations = emptyMap()
        discovered = emptyList()
        blockedExpansionMembers.clear()
        memberCache.clear()
        expansionAttempts.clear()
        changed()
    }

    private fun resetAll() {
        resetForQuery()
        manifest = null
        catalogs = emptyList()
        catalog = null
        nextSkip = 0
        selectedId = null
        appliedGenre = null
        appliedSearch = ""
        failed = false
        changed()
    }

    fun stop() {
        generation++
        request?.cancel()
        cancelEnrichment()
        pendingFocusId = null
    }

    companion object {
        const val MAX_SEARCH_LENGTH = 100
        const val MAX_RESTORE_PAGE_LOADS = 4
        const val MAX_RELATIONSHIP_REQUESTS = 8
        const val MAX_METADATA_REQUESTS = 4
        const val MAX_QUEUED_EXPANSIONS = 10
        const val EXPANSION_DEADLINE_MS = 8_000L
        const val MAX_EXPANSION_IDS = 512
        const val DISCOVERY_DEPTH = 3
        private const val BASE = "catalog.anime.base"
        private const val SELECTED_ID = "selectedId"
        private const val CATALOG_ID = "catalogId"
        private const val CATALOG_TYPE = "catalogType"
        private const val SEARCH = "appliedSearch"
        private const val GENRE = "appliedGenre"
    }
}
