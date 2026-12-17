package com.beswatch.app.data.stremio

import java.security.MessageDigest

/** Presentation only. The representative and members always retain their raw provider IDs/types. */
internal data class AnimeSeriesCard(val members: List<StremioCatalogItem>) {
    val representative: StremioCatalogItem get() = members.first()
    val presentationId: String = "anime-group:" + MessageDigest.getInstance("SHA-256")
        .digest(members.map { it.id }.sorted().joinToString("\u0000").toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

internal object AnimeSeriesGrouping {
    const val MAX_MEMBERS = 64
    const val MAX_DISCOVERED_MEMBERS = 4

    /** Roles that carry an explicit continuation direction. `parent_story` carries none. */
    private const val SEQUEL = "sequel"
    private const val PREQUEL = "prequel"
    private const val PARENT_STORY = "parent_story"

    /**
     * Roles this policy understands. Anything else (side story, spin-off, alternative, adaptation,
     * summary, full story, remake, unknown/empty) describes a different production and vetoes the
     * pair it connects.
     */
    private val continuationRoles = setOf(SEQUEL, PREQUEL, PARENT_STORY)

    /** Verified serialized main-series formats. ONA is serialized, so it is never categorically out. */
    private val serializedFormats = setOf("tv", "ona")

    fun isSerialized(value: String?) = value?.trim()?.lowercase() in serializedFormats

    fun isContinuation(relation: KitsuRelation) = relation.role in continuationRoles

    private val order = compareBy<StremioCatalogItem>(
        { Regex("^[0-9]{4}").find(it.releaseInfo.orEmpty())?.value?.toIntOrNull() ?: Int.MAX_VALUE },
        { it.id },
    )

    fun cards(
        entries: List<StremioCatalogItem>,
        evidence: Map<String, RelationEvidence>,
        discovered: List<StremioCatalogItem> = emptyList(),
        blockedMembers: Set<String> = emptySet(),
    ): List<AnimeSeriesCard> {
        val unique = entries.distinctBy { it.type to it.id }
        // A real page always wins over supporting metadata with the same exact identity.
        val combined = (unique + discovered).distinctBy { it.type to it.id }
        val discoveredIds = combined.filter { candidate -> unique.none { it.id == candidate.id } }
            .mapTo(mutableSetOf()) { it.id }
        // Same Kitsu ID with conflicting raw types is not unambiguous catalog membership.
        val eligible = combined.groupBy { it.id }.filter { (id, items) ->
            KitsuRelationClient.isKitsuId(id) && items.size == 1 &&
                items.single().type in setOf("anime", "series")
        }.mapValues { it.value.single() }

        // Verified format evidence: the provider's own declared anime type plus Kitsu's declared
        // subtype for every destination it appears as. Missing or contradictory evidence never joins.
        val declared = mutableMapOf<String, MutableSet<String>>()
        fun declare(id: String, value: String?) {
            val token = value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return
            declared.getOrPut(id) { mutableSetOf() }.add(token)
        }
        eligible.values.forEach { declare(it.id, it.animeType) }
        evidence.values.forEach { value ->
            if (value !is RelationEvidence.Complete) return@forEach
            value.relations.forEach { relation ->
                declare(relation.destination, relation.subtype)
                if (relation.movie) declare(relation.destination, "movie")
            }
        }
        val mergeable = eligible.filterValues { item ->
            val formats = declared[item.id].orEmpty()
            formats.isNotEmpty() && formats.all { it in serializedFormats }
        }

        val pairs = linkedMapOf<List<String>, MutableList<Pair<String, KitsuRelation>>>()
        for ((source, value) in evidence) {
            if (source !in mergeable || value !is RelationEvidence.Complete) continue
            for (relation in value.relations) {
                if (relation.destination !in mergeable || source == relation.destination) continue
                pairs.getOrPut(listOf(source, relation.destination).sorted()) { mutableListOf() }
                    .add(source to relation)
            }
        }
        val adjacency = mergeable.keys.associateWith { mutableSetOf<String>() }
        val directed = mergeable.keys.associateWith { mutableSetOf<String>() }
        val conflicts = mutableListOf<List<String>>()
        for ((pair, proofs) in pairs) {
            // A different production or an explicit movie flag vetoes the pair it connects.
            if (proofs.any { it.second.role !in continuationRoles || it.second.movie }) {
                conflicts += pair
                continue
            }
            val directions = proofs.mapNotNull { (from, relation) ->
                when (relation.role) {
                    SEQUEL -> from to relation.destination
                    PREQUEL -> relation.destination to from
                    else -> null
                }
            }.distinct()
            if (directions.size > 1) { conflicts += pair; continue }
            // `parent_story` alone carries no direction, so it never authorizes a merge.
            if (directions.isEmpty()) continue
            adjacency.getValue(pair[0]).add(pair[1])
            adjacency.getValue(pair[1]).add(pair[0])
            directions.forEach { (from, to) -> directed.getValue(from).add(to) }
        }
        val visited = mutableSetOf<String>()
        val grouped = mutableMapOf<String, AnimeSeriesCard>()
        for (start in mergeable.keys) {
            if (start in visited) continue
            val component = linkedSetOf<String>()
            val pending = java.util.ArrayDeque<String>().apply { add(start) }
            while (pending.isNotEmpty()) {
                val id = pending.removeFirst()
                if (!component.add(id)) continue
                pending.addAll(adjacency.getValue(id))
            }
            visited.addAll(component)
            val indegrees = component.associateWith { 0 }.toMutableMap()
            component.forEach { from -> directed.getValue(from).forEach { indegrees[it] = indegrees.getValue(it) + 1 } }
            val rootIds = indegrees.filterValues { it == 0 }.keys
            val outdegrees = component.associateWith { directed.getValue(it).size }
            // Branching continuation graphs stay separate; no independent membership source exists.
            val branching = indegrees.values.any { it > 1 } || outdegrees.values.any { it > 1 }
            // Kahn's algorithm rejects contradictory directed cycles without recursive stack risk.
            val roots = java.util.ArrayDeque(indegrees.filterValues { it == 0 }.keys)
            var processed = 0
            while (roots.isNotEmpty()) {
                val from = roots.removeFirst()
                processed++
                directed.getValue(from).forEach { to ->
                    indegrees[to] = indegrees.getValue(to) - 1
                    if (indegrees[to] == 0) roots.add(to)
                }
            }
            // A simple directed path: acyclic, connected and exactly one edge per non-root member.
            val simplePath = processed == component.size && outdegrees.values.sum() == component.size - 1
            if (component.size !in 2..MAX_MEMBERS || branching || !simplePath ||
                conflicts.any { pair -> pair.all { it in component } }) continue
            // Publish a group only when every member's evidence is a complete answer.
            if (component.any { evidence[it] !is RelationEvidence.Complete }) continue
            if (component.any { it in blockedMembers }) continue
            if (component.any { it in discoveredIds }) {
                if (component.count { it in discoveredIds } > MAX_DISCOVERED_MEMBERS) continue
                // Bounded discovery is not permission to publish a truncated chain/branch. Every
                // main-role destination must be admitted inside this complete candidate component.
                if (component.any { source ->
                    (evidence.getValue(source) as RelationEvidence.Complete).relations.any {
                        isContinuation(it) && (it.destination !in component || it.movie ||
                            it.destination == source)
                    }
                }) continue
            }
            val root = rootIds.map { mergeable.getValue(it) }.sortedWith(order).first()
            val card = AnimeSeriesCard(listOf(root) +
                component.filter { it != root.id }.map { mergeable.getValue(it) }.sortedWith(order))
            component.forEach { grouped[it] = card }
        }
        val emitted = mutableSetOf<String>()
        return unique.mapNotNull { item ->
            val card = grouped[item.id] ?: return@mapNotNull AnimeSeriesCard(listOf(item))
            card.takeIf { emitted.add(card.presentationId) }
        }
    }
}
