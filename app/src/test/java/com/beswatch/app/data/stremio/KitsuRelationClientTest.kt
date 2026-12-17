package com.beswatch.app.data.stremio

import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KitsuRelationClientTest {
    @Test fun typedAnimeDestinationsOnlyAndExactPublicEndpointUseExistingMetadataTransport() = runBlocking {
        val urls = mutableListOf<URL>()
        var connection: JsonConnection? = null
        val metadata = StremioClient({ listOf("93.184.216.34") }) { url ->
            urls += url
            JsonConnection(url, PAYLOAD).also { connection = it }
        }
        val client = KitsuRelationClient(metadata::fetchKitsuRelations)
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            client.relations("kitsu:50024"),
        )
        assertEquals(client.relations("kitsu:50024"), client.relations("kitsu:50024"))
        assertEquals(1, urls.size)
        assertEquals("https://kitsu.io/api/edge/anime/50024/media-relationships?include=destination", urls.single().toString())
        assertTrue(connection!!.disconnected)
        assertEquals("application/vnd.api+json", connection!!.accept)
    }

    @Test fun malformedMissingDuplicateOrPaginatedEvidenceIsIncomplete() {
        val malformed = listOf("{}", """{"data":[null]}""",
            PAYLOAD.replace("\"role\":\"prequel\"", "\"role\":5"),
            PAYLOAD.replaceFirst("\"id\":\"13209\",\"type\":\"anime\"", "\"id\":\"99\",\"type\":\"anime\""),
            PAYLOAD.replace("\"included\":[", "\"included\":[{\"type\":\"anime\",\"id\":\"13209\"},"),
            PAYLOAD.dropLast(1) + ""","links":{"next":"https://kitsu.io/next"}}""",
            PAYLOAD.replace("\"canonicalTitle\":\"Black Clover\"", "\"canonicalTitle\":null"))
        malformed.forEach {
            assertEquals(it, RelationEvidence.Incomplete, KitsuRelationClient.parse(JSONObject(it)))
        }
    }

    // COR-05 — Complete(empty) is distinguishable from Failed/Incomplete/paginated.
    @Test fun cor05CompleteEmptyIsDistinctFromFailedIncompleteAndPaginated() = runBlocking {
        assertEquals(RelationEvidence.Complete(emptyList<KitsuRelation>()),
            KitsuRelationClient.parse(JSONObject("""{"data":[]}""")))
        val oversized = """{"data":[""" + (1..129).joinToString(",") {
            """{"attributes":{"role":"sequel"},"relationships":{"destination":{"data":{"id":"$it","type":"anime"}}}}"""
        } + """],"included":[]}"""
        val paginated = PAYLOAD.dropLast(1) + ""","links":{"next":"https://kitsu.io/next"}}"""
        for (incomplete in listOf(paginated, oversized)) {
            assertEquals(RelationEvidence.Incomplete, KitsuRelationClient.parse(JSONObject(incomplete)))
        }
        val failed = KitsuRelationClient { error("fixture") }
        assertEquals(RelationEvidence.Failed, failed.relations("kitsu:1"))
    }

    @Test fun invalidIdsAndSessionBudgetNeverIssueUnboundedRequests() = runBlocking {
        var calls = 0
        val client = KitsuRelationClient { calls++; JSONObject("""{"data":[]}""") }
        listOf("kitsu:../1", "kitsu:0", "kitsu:01", "imdb:1", "kitsu:1?x", "kitsu:12345678901").forEach {
            assertEquals(RelationEvidence.Failed, client.relations(it))
        }
        assertEquals(0, calls)
        (1..520).forEach { client.relations("kitsu:$it") }
        assertEquals(512, calls)
        client.relations("kitsu:1")
        assertEquals(512, calls)
    }

    @Test fun sharedInflightRequestsAreFetchedOnceWithThreeOperationCap() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var active = 0; var maxActive = 0; var calls = 0
        val client = KitsuRelationClient {
            calls++; active++; maxActive = maxOf(maxActive, active)
            if (active == 3) started.complete(Unit)
            release.await()
            active--
            JSONObject("""{"data":[]}""")
        }
        val workers = (1..9).map { async { client.relations("kitsu:$it") } }
        val duplicate = async { client.relations("kitsu:1") }
        started.await()
        assertEquals(3, calls)
        release.complete(Unit)
        workers.awaitAll(); duplicate.await()
        assertEquals(9, calls)
        assertEquals(3, maxActive)
    }

    @Test fun aseProviderMetadataAndRelationsShareTheSameThreePermitsAndCancelQueuedIo() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var active = 0
        var peak = 0
        var calls = 0
        suspend fun operation() {
            calls++
            active++
            peak = maxOf(peak, active)
            if (active == 3) started.complete(Unit)
            try { release.await() } finally { active-- }
        }
        val client = KitsuRelationClient { operation(); JSONObject("""{"data":[]}""") }
        val workers = (1..6).map { id -> launch {
            if (id % 2 == 0) client.memberMetadata { operation() } else client.relations("kitsu:$id")
        } }
        started.await()
        assertEquals(3, calls)
        workers.forEach { it.cancel() }
        workers.joinAll()
        assertEquals(3, calls)
        assertEquals(0, active)
        assertEquals(KitsuRelationClient.MAX_CONCURRENCY, peak)
    }

    // COR-B1-05 — genuine failure/incomplete keep their bounded negative caching; cancellation does not.
    @Test fun corB105GenuineFailureAndIncompleteStayCachedWhileCancellationIsNotCached() = runBlocking {
        var failures = 0
        val failed = KitsuRelationClient { failures++; error("fixture") }
        repeat(2) { assertEquals(RelationEvidence.Failed, failed.relations("kitsu:1")) }
        assertEquals(1, failures)
        var incompletes = 0
        val incomplete = KitsuRelationClient {
            incompletes++
            JSONObject("""{"data":[],"links":{"next":"https://kitsu.io/api/next"}}""")
        }
        repeat(2) { assertEquals(RelationEvidence.Incomplete, incomplete.relations("kitsu:2")) }
        assertEquals(1, incompletes)
        val started = CompletableDeferred<Unit>()
        var cancelledCalls = 0
        val client = KitsuRelationClient {
            if (cancelledCalls++ == 0) {
                started.complete(Unit)
                awaitCancellation()
            }
            JSONObject("""{"data":[]}""")
        }
        val job = launch { client.relations("kitsu:3") }
        started.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        // Cancellation is not a cached answer: the next request performs its own discovery.
        assertEquals(RelationEvidence.Complete(emptyList<KitsuRelation>()), client.relations("kitsu:3"))
        assertEquals(2, cancelledCalls)
    }

    // COR-B1-01 — a cancelled owner must not leave reusable terminal evidence for its id.
    @Test fun corB101CancelledOwnerAllowsLaterSameIdDiscovery() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val firstGate = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val client = KitsuRelationClient {
            if (calls.incrementAndGet() == 1) {
                firstStarted.complete(Unit)
                firstGate.await()
            }
            JSONObject(PAYLOAD)
        }
        val obsolete = launch { client.relations("kitsu:50024") }
        firstStarted.await()
        obsolete.cancelAndJoin()
        assertTrue(obsolete.isCancelled)
        // The cancelled owner must not answer the next legitimate request from a cached failure.
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            client.relations("kitsu:50024"),
        )
        assertEquals(2, calls.get())
    }

    // COR-B1-02 — waiters terminate with a terminal answer and never inherit the abandoned failure.
    @Test fun corB102WaitersTerminateSafelyWithoutReusingTheAbandonedFailure() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val client = KitsuRelationClient {
            if (calls.incrementAndGet() == 1) {
                started.complete(Unit)
                gate.await()
            }
            JSONObject(PAYLOAD)
        }
        val owner = launch { client.relations("kitsu:50024") }
        started.await()
        val waiter = async { client.relations("kitsu:50024") }
        owner.cancelAndJoin()
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            withTimeout(5_000) { waiter.await() },
        )
        assertEquals(2, calls.get())
    }

    // COR-B1-01 — an external deadline (the aggregate expansion budget) is cancellation, not evidence.
    @Test fun corB101ExternalDeadlineCancellationIsNotCachedAsFailure() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val client = KitsuRelationClient {
            if (calls.incrementAndGet() == 1) gate.await()
            JSONObject(PAYLOAD)
        }
        withTimeoutOrNull(50) { client.relations("kitsu:50024") }
        assertEquals("The first request must have been issued and abandoned", 1, calls.get())
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            client.relations("kitsu:50024"),
        )
        assertEquals(2, calls.get())
    }

    // COR-B1-03 — the obsolete cleanup is identity-conditional: a newer same-id entry survives.
    @Test fun corB103ObsoleteCleanupCannotRemoveOrOverwriteANewerSameIdEntry() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val client = KitsuRelationClient {
            if (calls.incrementAndGet() == 1) {
                started.complete(Unit)
                gate.await()
            }
            JSONObject(PAYLOAD)
        }
        val obsolete = launch { client.relations("kitsu:50024") }
        started.await()
        // Unconfined resumes inline inside the abandoned entry's completion, so the replacement
        // entry is created while the obsolete cleanup is still inside its critical section.
        val inline = async(Dispatchers.Unconfined) { client.relations("kitsu:50024") }
        obsolete.cancelAndJoin()
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            withTimeout(5_000) { inline.await() },
        )
        assertEquals(2, calls.get())
        // The replacement entry survives the obsolete cleanup and stays reusable.
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            client.relations("kitsu:50024"),
        )
        assertEquals(2, calls.get())
    }

    // COR-B1-04 — cancelling a waiting consumer must not destroy the owner's shared request.
    @Test fun corB104CancellingAWaitingConsumerKeepsTheOwnersSharedRequestValid() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val client = KitsuRelationClient {
            calls.incrementAndGet()
            started.complete(Unit)
            gate.await()
            JSONObject(PAYLOAD)
        }
        val owner = async { client.relations("kitsu:50024") }
        started.await()
        val waiting = CompletableDeferred<Unit>()
        val waiter = launch {
            waiting.complete(Unit)
            client.relations("kitsu:50024")
        }
        waiting.await()
        waiter.cancelAndJoin()
        gate.complete(Unit)
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            withTimeout(5_000) { owner.await() },
        )
        assertEquals(1, calls.get())
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            client.relations("kitsu:50024"),
        )
        assertEquals(1, calls.get())
    }

    @Test fun metadataHttpMimeSizeAndPrivateDnsErrorsAreFailedEvidence() = runBlocking {
        for ((status, mime, oversized) in listOf(Triple(503, "application/json", false),
            Triple(200, "text/html", false), Triple(200, "application/json", true))) {
            val metadata = StremioClient({ listOf("93.184.216.34") }) {
                JsonConnection(it, PAYLOAD, status, mime, oversized)
            }
            assertEquals(RelationEvidence.Failed,
                KitsuRelationClient(metadata::fetchKitsuRelations).relations("kitsu:1"))
        }
        var opens = 0
        val metadata = StremioClient({ listOf("127.0.0.1") }) { opens++; JsonConnection(it, PAYLOAD) }
        assertEquals(RelationEvidence.Failed,
            KitsuRelationClient(metadata::fetchKitsuRelations).relations("kitsu:1"))
        assertEquals(0, opens)
    }

    private class JsonConnection(
        url: URL, val body: String, val status: Int = 200,
        val mime: String = "application/vnd.api+json", val oversized: Boolean = false,
    ) : HttpURLConnection(url) {
        var disconnected = false
        var accept: String? = null
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun setRequestProperty(key: String?, value: String?) { if (key == "Accept") accept = value }
        override fun getResponseCode() = status
        override fun getContentType() = mime
        override fun getContentLengthLong() = if (oversized) 1_048_577L else body.toByteArray().size.toLong()
        override fun getInputStream() = ByteArrayInputStream(body.toByteArray())
    }

    companion object {
        const val PAYLOAD = """{"data":[
            {"attributes":{"role":"prequel"},"relationships":{"destination":{"data":{"id":"13209","type":"anime"}}}},
            {"attributes":{"role":"adaptation"},"relationships":{"destination":{"data":{"id":"27527","type":"manga"}}}}
            ],"included":[
            {"id":"13209","type":"anime","attributes":{"canonicalTitle":"Black Clover","subtype":"TV"}},
            {"id":"27527","type":"manga","attributes":{"canonicalTitle":"Black Clover"}}]}"""
    }
}
