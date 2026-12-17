package com.beswatch.app.data.stremio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONObject

internal data class KitsuRelation(
    val destination: String,
    val role: String,
    val movie: Boolean = false,
    /** Kitsu's own declared format for the destination, when the payload carries it. */
    val subtype: String? = null,
)

/**
 * Typed relation evidence. [Complete] is the only successful answer, including a genuinely empty
 * one. [Failed] covers timeout/IO/HTTP/parse failure and [Incomplete] covers paginated, oversized or
 * truncated payloads. Neither failure state may ever authorize grouping.
 */
internal sealed interface RelationEvidence {
    data class Complete(val relations: List<KitsuRelation>) : RelationEvidence
    object Failed : RelationEvidence
    object Incomplete : RelationEvidence
}

/**
 * One catalog-session cache, including failures. No recursive traversal, pagination or persistence.
 * At most three IO operations and 512 distinct IDs per session; exhausted budgets leave cards alone.
 *
 * Cancellation is not evidence: a cancelled owner withdraws its own in-flight entry before its
 * waiters observe a terminal answer, so a later legitimate request for the same id performs its own
 * discovery. Genuine timeout/IO/parse failures and incomplete payloads keep their bounded negative
 * caching.
 */
internal class KitsuRelationClient(
    private val fetch: suspend (String) -> JSONObject,
) {
    private val permits = Semaphore(MAX_CONCURRENCY)
    private val cache = linkedMapOf<String, CompletableDeferred<RelationEvidence>>()

    /** Provider metadata shares the relationship IO cap; it must never create a second semaphore. */
    suspend fun <T> memberMetadata(fetch: suspend () -> T): T = permits.withPermit {
        withTimeout(REQUEST_TIMEOUT_MS) { fetch() }
    }

    suspend fun relations(id: String): RelationEvidence {
        // A non-Kitsu id has no obtainable evidence; it is never a successful empty answer.
        if (!isKitsuId(id)) return RelationEvidence.Failed
        var abandonedRetries = 0
        while (true) {
            val result: CompletableDeferred<RelationEvidence>
            val owner: Boolean
            synchronized(cache) {
                val existing = cache[id]
                if (existing != null) {
                    result = existing
                    owner = false
                } else {
                    if (cache.size >= MAX_IDS) return RelationEvidence.Failed
                    result = CompletableDeferred()
                    cache[id] = result
                    owner = true
                }
            }
            if (owner) return awaitOwned(id, result)
            val value = result.await()
            // A terminal answer is reusable only while it is still this session's entry for the id.
            // An abandoned (cancelled-owner) entry is withdrawn before it is completed, so its
            // failure must never be inherited as evidence: retry once against the replacement.
            if (value is RelationEvidence.Complete || abandonedRetries >= MAX_ABANDONED_RETRIES) return value
            if (synchronized(cache) { cache[id] === result }) return value
            abandonedRetries++
        }
    }

    private suspend fun awaitOwned(
        id: String,
        result: CompletableDeferred<RelationEvidence>,
    ): RelationEvidence {
        try {
            val value = permits.withPermit {
                // Includes parsing. The transport has its own disconnect-on-cancel boundary.
                withTimeout(REQUEST_TIMEOUT_MS) { parse(fetch(id)) }
            }
            result.complete(value)
            return value
        } catch (timeout: TimeoutCancellationException) {
            // The client's own bounded timeout (or the transport's) is a genuine negative answer and
            // keeps its existing cache entry. An external deadline that merely surfaces as a timeout
            // cancelled this owner instead, so it is withdrawn rather than cached as evidence.
            if (!currentCoroutineContext().isActive) {
                abandon(id, result)
                throw timeout
            }
            result.complete(RelationEvidence.Failed)
            return RelationEvidence.Failed
        } catch (cancelled: CancellationException) {
            // Cancellation stays cancellation: it is never a successful empty answer or a silent
            // failure. Only this owner's entry is withdrawn, and only while it is still the entry
            // stored for the id, so an obsolete coroutine can never remove or overwrite a newer one.
            abandon(id, result)
            throw cancelled
        } catch (_: Exception) {
            result.complete(RelationEvidence.Failed)
            return RelationEvidence.Failed
        }
    }

    /**
     * Withdraws this owner's in-flight entry, then releases its waiters with a terminal answer.
     * Removal precedes completion so a waiter that resumes inline cannot observe a failure that is
     * still cached. Only the cache mutation holds the lock: an inline waiter may become the next
     * owner and suspend in its own fetch, which must never keep the cache monitor held.
     */
    private fun abandon(id: String, result: CompletableDeferred<RelationEvidence>) {
        synchronized(cache) { if (cache[id] === result) cache.remove(id) }
        result.complete(RelationEvidence.Failed)
    }

    suspend fun enrich(ids: List<String>): Map<String, RelationEvidence> = coroutineScope {
        // Three workers, not one coroutine per catalog entry.
        ids.distinct().filter(::isKitsuId).take(MAX_IDS).chunked((ids.size / 3 + 1).coerceAtLeast(1))
            .map { chunk -> async { chunk.associateWith { relations(it) } } }
            .flatMap { it.await().entries }.associate { it.toPair() }
    }

    companion object {
        const val MAX_IDS = 512
        const val MAX_CONCURRENCY = 3
        const val REQUEST_TIMEOUT_MS = 4_000L
        private const val MAX_ABANDONED_RETRIES = 1
        private const val MAX_PAGE_ITEMS = 128
        private val ID = Regex("kitsu:[1-9][0-9]{0,9}")
        fun isKitsuId(id: String) = ID.matches(id)

        /** Incomplete/ambiguous pages cannot be positive evidence. Never follow arbitrary links. */
        fun parse(json: JSONObject): RelationEvidence {
            if (json.optJSONObject("links")?.opt("next").let { it != null && it != JSONObject.NULL }) {
                return RelationEvidence.Incomplete
            }
            val data = json.optJSONArray("data") ?: return RelationEvidence.Incomplete
            if (data.length() > MAX_PAGE_ITEMS) return RelationEvidence.Incomplete
            // A structurally valid empty page is a real answer, not a failure.
            if (data.length() == 0) return RelationEvidence.Complete(emptyList())
            val included = json.optJSONArray("included") ?: return RelationEvidence.Incomplete
            if (included.length() > MAX_PAGE_ITEMS) return RelationEvidence.Incomplete
            val resources = mutableMapOf<String, JSONObject>()
            for (i in 0 until included.length()) {
                val resource = included.optJSONObject(i) ?: return RelationEvidence.Incomplete
                val type = resource.opt("type") as? String ?: return RelationEvidence.Incomplete
                val id = resource.opt("id") as? String ?: return RelationEvidence.Incomplete
                if (resources.put("$type:$id", resource) != null) return RelationEvidence.Incomplete
            }
            val result = mutableListOf<KitsuRelation>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: return RelationEvidence.Incomplete
                val role = item.optJSONObject("attributes")?.opt("role") as? String
                    ?: return RelationEvidence.Incomplete
                val destination = item.optJSONObject("relationships")?.optJSONObject("destination")
                    ?.optJSONObject("data") ?: return RelationEvidence.Incomplete
                val type = destination.opt("type") as? String ?: return RelationEvidence.Incomplete
                val id = destination.opt("id") as? String ?: return RelationEvidence.Incomplete
                val resource = resources["$type:$id"] ?: return RelationEvidence.Incomplete
                if (type != "anime") continue
                if (!isKitsuId("kitsu:$id")) return RelationEvidence.Incomplete
                val attributes = resource.optJSONObject("attributes") ?: return RelationEvidence.Incomplete
                if ((attributes.opt("canonicalTitle") as? String).isNullOrBlank()) {
                    return RelationEvidence.Incomplete
                }
                val subtype = attributes.opt("subtype") as? String
                result += KitsuRelation("kitsu:$id", role, subtype.equals("movie", true), subtype)
            }
            return RelationEvidence.Complete(result.distinct())
        }
    }
}
