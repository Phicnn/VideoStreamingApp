package com.yourname.app.data.playability

import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.catalog.HomeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayabilityStoreTest {
    @Test fun boundedCapacityEvictsTheLeastRecentlyUsedRecord() {
        val store = PlayabilityStore(capacity = 2)
        store.record(verified("s", "a"))
        store.record(verified("s", "b"))
        assertNotNull(store.get("s", "a"))
        store.record(verified("s", "c"))
        assertNull(store.get("s", "b"))
        assertNotNull(store.get("s", "a"))
        assertEquals(2, store.size)
    }

    @Test fun pruneRemovesExpiredAndUnknownButKeepsSessionKnownFailures() {
        val store = PlayabilityStore()
        store.record(verified("s", "fresh", checkedAt = NOW, ttl = 1_000))
        store.record(verified("s", "edge", checkedAt = NOW - 1_000, ttl = 1_000))
        store.record(verified("s", "stale", checkedAt = NOW - 5_000, ttl = 1_000))
        store.record(verified("s", "failed", state = PlayabilityState.FAILED))
        store.record(PlayabilityRecord("s", HomeProvider.M3U, "unknown", PlayabilityState.UNKNOWN, null, NOW, 1_000))

        assertEquals(3, store.prune(NOW))
        assertNotNull(store.get("s", "fresh"))
        assertNull(store.get("s", "edge"))
        assertNull(store.get("s", "stale"))
        // A flush must not erase "known dead in this session"; it is still never evidence.
        assertNotNull(store.get("s", "failed"))
        assertFalse(store.get("s", "failed")!!.isFresh(NOW))
        assertNull(store.fresh("s", "failed", NOW))
        assertNull(store.get("s", "unknown"))
        assertEquals(2, store.size)
        assertTrue(store.isFresh("s", "fresh", NOW))
    }

    @Test fun removeSourceOnlyClearsThatSource() {
        val store = PlayabilityStore()
        store.record(verified("one", "a"))
        store.record(verified("one", "b"))
        store.record(verified("two", "a"))

        assertEquals(2, store.removeSource("one"))
        assertEquals(0, store.removeSource("one"))
        assertNull(store.get("one", "a"))
        assertNotNull(store.get("two", "a"))
        assertEquals(1, store.size)
    }

    @Test fun freshnessGateHidesExpiredAndFailedEvidence() {
        val store = PlayabilityStore()
        store.record(verified("s", "ok", checkedAt = NOW, ttl = 1_000))
        store.record(verified("s", "bad", state = PlayabilityState.FAILED))
        store.record(verified("s", "old", checkedAt = NOW - 2_000, ttl = 1_000))

        assertTrue(store.isFresh("s", "ok", NOW + 999))
        assertFalse(store.isFresh("s", "ok", NOW + 1_000))
        assertFalse(store.isFresh("s", "bad", NOW))
        assertFalse(store.isFresh("s", "old", NOW))
        assertFalse(store.isFresh("s", "missing", NOW))

        assertNotNull(store.fresh("s", "ok", NOW))
        assertNull(store.fresh("s", "ok", NOW + 1_000))
        assertNull(store.fresh("s", "bad", NOW))
        // The raw record remains readable for diagnostics but can never be fresh after expiry.
        assertNotNull(store.get("s", "ok"))
        assertFalse(store.get("s", "ok")!!.isFresh(NOW + 1_000))
    }

    @Test fun concurrentRecordAndReadStaysBoundedAndConsistent() = runBlocking {
        val store = PlayabilityStore(capacity = 64)
        (0 until 2_000).map { index ->
            async(Dispatchers.Default) {
                val source = "source-" + (index % 4)
                val content = "content-" + (index % 100)
                store.record(verified(source, content, checkedAt = NOW, ttl = 1_000))
                store.record(verified(source, content, checkedAt = NOW, ttl = 1_000))
                store.get(source, content)
                store.isFresh(source, content, NOW)
            }
        }.awaitAll()
        assertEquals(64, store.size)
        assertTrue(store.prune(NOW) == 0)
        assertEquals(64, store.removeSource("source-0") + store.removeSource("source-1") +
            store.removeSource("source-2") + store.removeSource("source-3"))
        assertEquals(0, store.size)
    }

    private fun verified(
        source: String,
        content: String,
        state: PlayabilityState = PlayabilityState.VERIFIED,
        checkedAt: Long = NOW,
        ttl: Long = 1_000
    ) = PlayabilityRecord(source, HomeProvider.M3U, content, state,
        if (state == PlayabilityState.VERIFIED) PlayabilityEvidence.STREAM_PROBE else null, checkedAt, ttl,
        if (state == PlayabilityState.FAILED) ArchiveErrorKind.UNAVAILABLE else null)

    private companion object {
        const val NOW = 10_000L
    }
}
