package com.beswatch.app.data.playability

import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.AndroidAtomicRenameShadow
import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.SourceContentIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidAtomicRenameShadow::class])
class PlayabilityEvidenceStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    // Well past one 30-minute TTL so the expiry boundary stays a positive timestamp.
    private val now = 10_000_000L
    private val source = HomeSource(
        "https://example.org/list.m3u?token=SECRET",
        "https://example.org/list.m3u?token=SECRET",
        HomeProvider.M3U, revision = 4)
    private var sources = listOf(source)

    @Test fun verifiedEvidenceSurvivesAFreshProcessWithDerivedTtl() = runBlocking {
        val dir = temporary.newFolder()
        val (first, persister) = build(dir)
        first.record(record(content = "m3u:entry", ttl = 1L))
        assertTrue(persister.flush())

        val (second, restored) = build(dir)
        restored.hydrateOnce(second, now)
        val stored = second.fresh(source.key, "m3u:entry", now)
        assertNotNull(stored)
        assertEquals(PlayabilityTtl.of(HomeProvider.M3U), stored!!.ttlMillis)
        assertEquals(now, stored.checkedAtMillis)
        assertEquals(1, restored.hydrateReads)
    }

    @Test fun failedAndUnknownRecordsAreNeverPersisted() = runBlocking {
        val dir = temporary.newFolder()
        val (first, persister) = build(dir)
        first.record(record(content = "m3u:failed", state = PlayabilityState.FAILED, evidence = null))
        first.record(PlayabilityRecord(source.key, HomeProvider.M3U, "unknown",
            PlayabilityState.UNKNOWN, null, now, 0L))
        first.record(record(content = "m3u:keep"))
        assertTrue(persister.flush())

        val (second, restored) = build(dir)
        restored.hydrateOnce(second, now)
        assertEquals(1, second.size)
        assertNotNull(second.fresh(source.key, "m3u:keep", now))
        assertNull(second.get(source.key, "m3u:failed"))
    }

    @Test fun revisionAtOrBelowCurrentIsAcceptedAndHigherIsRejected() = runBlocking {
        val dir = temporary.newFolder()
        val (first, persister) = build(dir)
        first.record(record(content = "m3u:entry"))
        persister.flush()

        sources = listOf(source.copy(revision = 4))
        val (equal, equalPersister) = build(dir)
        equalPersister.hydrateOnce(equal, now)
        assertNotNull("equality is accepted", equal.fresh(source.key, "m3u:entry", now))

        sources = listOf(source.copy(revision = 5))
        val (higher, higherPersister) = build(dir)
        higherPersister.hydrateOnce(higher, now)
        assertNotNull("a newer revision keeps valid evidence", higher.fresh(source.key, "m3u:entry", now))

        sources = listOf(source.copy(revision = 3))
        val (lower, lowerPersister) = build(dir)
        lowerPersister.hydrateOnce(lower, now)
        assertNull("a revision regression rejects the record", lower.fresh(source.key, "m3u:entry", now))
        sources = listOf(source)
    }

    @Test fun providerMismatchAndUnknownDigestAreRejected() = runBlocking {
        val dir = temporary.newFolder()
        val (first, persister) = build(dir)
        first.record(record(content = "m3u:entry"))
        persister.flush()

        sources = listOf(source.copy(provider = HomeProvider.HLS))
        val (wrongProvider, wrongPersister) = build(dir)
        wrongPersister.hydrateOnce(wrongProvider, now)
        assertNull(wrongProvider.fresh(source.key, "m3u:entry", now))

        sources = listOf(HomeSource("https://other.example/list.m3u", "https://other.example/list.m3u",
            HomeProvider.M3U, revision = 4))
        val (other, otherPersister) = build(dir)
        otherPersister.hydrateOnce(other, now)
        assertEquals(0, other.size)
        sources = listOf(source)
    }

    @Test fun expiryBoundaryAndClockSkewAreHonoured() = runBlocking {
        val ttl = PlayabilityTtl.of(HomeProvider.M3U)
        assertNull("exactly one TTL old is expired", hydratedFromDocument(checkedAt = now - ttl, hydrateNow = now))
        assertNotNull("one millisecond younger is fresh", hydratedFromDocument(checkedAt = now - ttl + 1, hydrateNow = now))
        assertNull("future-dated evidence is dropped", hydratedFromDocument(checkedAt = now + 3_600_000, hydrateNow = now))
        assertNull("long-expired evidence is dropped", hydratedFromDocument(checkedAt = now - 3_600_000, hydrateNow = now))
    }

    @Test fun corruptForgedAndOversizedFilesFailClosedWithBytesPreserved() = runBlocking {
        for (body in listOf("not json at all", "{\"version\":2,\"records\":[]}",
            "{\"version\":1,\"records\":[{\"source\":\"zz\",\"revision\":0,\"provider\":\"M3U\",\"content\":\"c\",\"checkedAt\":0,\"evidence\":\"STREAM_PROBE\"}]}")) {
            val dir = temporary.newFolder()
            val file = File(dir, "evidence.json")
            file.writeText(body)
            val before = file.readBytes()
            val (store, persister) = build(dir)
            persister.hydrateOnce(store, now)
            assertEquals(0, store.size)
            assertTrue("bytes must be preserved", before.contentEquals(file.readBytes()))
        }

        val dir = temporary.newFolder()
        val file = File(dir, "evidence.json")
        file.writeBytes(ByteArray(PlayabilityEvidenceStore.MAX_BYTES + 1) { 'a'.code.toByte() })
        val before = file.readBytes()
        val (store, persister) = build(dir)
        persister.hydrateOnce(store, now)
        assertEquals(0, store.size)
        assertTrue(before.contentEquals(file.readBytes()))
    }

    @Test fun aWriteFailureKeepsPreviousBytesAndReturnsFalse() = runBlocking {
        val dir = temporary.newFolder()
        var fail = false
        val (store, persister) = build(dir, writeBody = { output, bytes ->
            if (fail) {
                output.write(bytes, 0, bytes.size / 2)
                throw IOException("simulated")
            }
            output.write(bytes)
        })
        store.record(record(content = "m3u:one"))
        assertTrue(persister.flush())
        val file = File(dir, "evidence.json")
        val before = file.readBytes()

        store.record(record(content = "m3u:two"))
        fail = true
        assertFalse(persister.flush())
        assertTrue("the previous snapshot must survive", before.contentEquals(file.readBytes()))
    }

    @Test fun aWriteFailureDoesNotDisturbVerificationDelivery() = runBlocking {
        val dir = temporary.newFolder()
        val (store, persister) = build(dir, writeBody = { _, _ -> throw IOException("simulated") })
        val item = m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film")
        val delivered = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, entry -> verifiedRecord(from, entry) },
            store = store, clock = { now }, persister = persister)
        coordinator.verifyProgressively(source, listOf(item), now) { delivered += it.id }
        assertEquals(listOf(item.id), delivered)
        assertFalse(persister.flush())
    }

    @Test fun theFileNeverContainsASourceLocatorOrSecret() = runBlocking {
        val dir = temporary.newFolder()
        val (store, persister) = build(dir)
        store.record(record(content = "m3u:entry"))
        persister.flush()
        val text = File(dir, "evidence.json").readText()
        assertFalse(text.contains("://"))
        assertFalse(text.contains("?"))
        assertFalse(text.contains("SECRET"))
        assertFalse(text.contains(source.key))
    }

    @Test fun aThousandInsertsStayWithinTheBoundedFile() = runBlocking {
        val dir = temporary.newFolder()
        val (store, persister) = build(dir)
        repeat(1_000) { index ->
            store.record(record(content = "m3u:" + UUID.randomUUID().toString().replace("-", ""),
                checkedAt = now - (index % 100)))
        }
        persister.flush()
        val file = File(dir, "evidence.json")
        val records = JSONObject(file.readText()).getJSONArray("records")
        assertTrue(records.length() <= PlayabilityEvidenceStore.MAX_RECORDS)
        assertTrue(file.length() <= PlayabilityEvidenceStore.MAX_BYTES.toLong())
    }

    @Test fun hydrateRunsOnceAndInsertsOldestFirstSoTheLruKeepsNewEvidence() = runBlocking {
        val dir = temporary.newFolder()
        val (first, persister) = build(dir)
        first.record(record(content = "m3u:old", checkedAt = now - 3_000))
        first.record(record(content = "m3u:mid", checkedAt = now - 2_000))
        first.record(record(content = "m3u:new", checkedAt = now - 1_000))
        persister.flush()

        val (second, restored) = build(dir, capacity = 2)
        restored.hydrateOnce(second, now)
        assertNull(second.get(source.key, "m3u:old"))
        assertNotNull(second.get(source.key, "m3u:mid"))
        assertNotNull(second.get(source.key, "m3u:new"))
        restored.hydrateOnce(second, now)
        assertEquals(1, restored.hydrateReads)
    }

    @Test fun disabledSourcesArePrunedOnWriteAndAnEmptyRegistryDeletesTheFile() = runBlocking {
        val dir = temporary.newFolder()
        val other = HomeSource("https://other.example/list.m3u", "https://other.example/list.m3u",
            HomeProvider.M3U, revision = 1)
        sources = listOf(source, other)
        val (first, persister) = build(dir)
        first.record(record(sourceKey = source.key, content = "m3u:a"))
        first.record(record(sourceKey = other.key, content = "m3u:b", provider = HomeProvider.M3U))
        persister.flush()

        sources = listOf(source)
        val (second, secondPersister) = build(dir)
        secondPersister.hydrateOnce(second, now)
        assertEquals(1, second.size)
        second.record(record(content = "m3u:a2"))
        secondPersister.flush()

        sources = listOf(source, other)
        val (third, thirdPersister) = build(dir)
        thirdPersister.hydrateOnce(third, now)
        assertNull(third.get(other.key, "m3u:b"))

        sources = emptyList()
        thirdPersister.flush()
        assertFalse(File(dir, "evidence.json").exists())
        sources = listOf(source)
    }

    @Test fun aUrlChangeRejectsEvidenceAndReprobesExactlyOnce() = runBlocking {
        val dir = temporary.newFolder()
        val item = m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film")
        val (first, persister) = build(dir)
        first.record(record(content = PlayabilityKey.of(source, item)))
        persister.flush()

        val changed = source.copy(key = "https://example.org/list.m3u?token=NEW",
            url = "https://example.org/list.m3u?token=NEW")
        sources = listOf(changed)
        val (second, restored) = build(dir)
        restored.hydrateOnce(second, now)
        assertNull(second.fresh(changed.key, PlayabilityKey.of(changed, item), now))

        val calls = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, entry -> calls += entry.id; verifiedRecord(from, entry) },
            store = second, clock = { now }, persister = restored)
        val delivered = mutableListOf<String>()
        coordinator.verifyProgressively(changed, listOf(item), now) { delivered += it.id }
        assertEquals(1, calls.size)
        assertEquals(listOf(item.id), delivered)
        sources = listOf(source)
    }

    @Test fun aRevisionRegressionRejectsEvidenceAndReprobesExactlyOnce() = runBlocking {
        val dir = temporary.newFolder()
        val item = m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film")
        val newer = source.copy(revision = 6)
        sources = listOf(newer)
        val (first, persister) = build(dir)
        first.record(record(sourceKey = newer.key, content = PlayabilityKey.of(newer, item)))
        persister.flush()

        val older = source.copy(revision = 5)
        sources = listOf(older)
        val (second, restored) = build(dir)
        restored.hydrateOnce(second, now)
        assertNull(second.fresh(older.key, PlayabilityKey.of(older, item), now))

        val calls = mutableListOf<String>()
        val coordinator = PlayabilityCoordinator(
            verifier = { from, entry -> calls += entry.id; verifiedRecord(from, entry) },
            store = second, clock = { now }, persister = restored)
        coordinator.verifyProgressively(older, listOf(item), now) { }
        assertEquals(1, calls.size)
        sources = listOf(source)
    }

    @Test fun bothCoordinatorEntryPointsHydrateBeforeDeciding() = runBlocking {
        val dir = temporary.newFolder()
        val item = m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film")
        val (seedStore, seedPersister) = build(dir)
        seedStore.record(record(content = PlayabilityKey.of(source, item)))
        seedPersister.flush()

        // ensureFresh: a fresh process must restore the evidence before computing the pending set.
        val (ensureStore, ensurePersister) = build(dir)
        var ensureCalls = 0
        val ensure = PlayabilityCoordinator(
            verifier = { from, entry -> ensureCalls++; verifiedRecord(from, entry) },
            store = ensureStore, clock = { now }, persister = ensurePersister)
        assertEquals(listOf(item), ensure.ensureFresh(source, listOf(item), now))
        assertEquals("ensureFresh must hydrate before deciding", 0, ensureCalls)
        assertEquals(1, ensurePersister.hydrateReads)

        // verifyProgressively: the same guarantee on the progressive entry point.
        val (progressiveStore, progressivePersister) = build(dir)
        var progressiveCalls = 0
        val progressive = PlayabilityCoordinator(
            verifier = { from, entry -> progressiveCalls++; verifiedRecord(from, entry) },
            store = progressiveStore, clock = { now }, persister = progressivePersister)
        val delivered = mutableListOf<HomeSourceItem>()
        progressive.verifyProgressively(source, listOf(item), now) { delivered += it }
        assertEquals(listOf(item), delivered)
        assertEquals("verifyProgressively must hydrate before deciding", 0, progressiveCalls)
        assertEquals(1, progressivePersister.hydrateReads)
    }

    @Test fun futureDatedEvidenceIsRejectedAndBytesPreserved() = runBlocking {
        val dir = temporary.newFolder()
        val file = File(dir, "evidence.json")
        file.writeText(document("m3u:entry" to now + 61_000))
        val before = file.readBytes()
        val (store, persister) = build(dir)
        persister.hydrateOnce(store, now)
        assertEquals("a future-dated record is never trusted", 0, store.size)
        assertTrue("bytes must be preserved", before.contentEquals(file.readBytes()))
    }

    @Test fun hydrateOrderKeepsTheNewestRecordsWhenTheFileIsUnsorted() = runBlocking {
        val dir = temporary.newFolder()
        File(dir, "evidence.json").writeText(document(
            "m3u:new" to now - 1_000,
            "m3u:mid" to now - 2_000,
            "m3u:old" to now - 3_000))
        val (store, persister) = build(dir, capacity = 2)
        persister.hydrateOnce(store, now)
        assertNotNull(store.get(source.key, "m3u:new"))
        assertNotNull(store.get(source.key, "m3u:mid"))
        assertNull(store.get(source.key, "m3u:old"))
    }

    @Test fun theByteGuardRefusesAnOversizedSnapshotAndKeepsThePreviousFile() = runBlocking {
        val dir = temporary.newFolder()
        var attempts = 0
        val (store, persister) = build(dir, writeBody = { output, bytes ->
            attempts++
            output.write(bytes)
        })
        store.record(record(content = "m3u:keep"))
        assertTrue(persister.flush())
        val file = File(dir, "evidence.json")
        val before = file.readBytes()
        val attemptsAfterFirst = attempts

        // Every key is within MAX_CONTENT_KEY, but 256 distinct multi-byte keys serialise past MAX_BYTES.
        fun heavyContent(index: Int) = "m3u:" + index.toString().padStart(3, '0') +
            "ğ".repeat(PlayabilityEvidenceStore.MAX_CONTENT_KEY - 7)
        val heavy = List(PlayabilityEvidenceStore.MAX_RECORDS) { index ->
            PlayabilityRecord(source.key, HomeProvider.M3U, heavyContent(index), PlayabilityState.VERIFIED,
                PlayabilityEvidence.STREAM_PROBE, now, PlayabilityTtl.of(HomeProvider.M3U)) to source
        }
        assertNull("the encoder must refuse the synthetic snapshot", persister.encode(heavy))

        repeat(PlayabilityEvidenceStore.MAX_RECORDS) { index ->
            store.record(record(content = heavyContent(index)))
        }
        assertFalse("an unrepresentable snapshot must be refused", persister.flush())
        assertEquals("the encoder must refuse before writing", attemptsAfterFirst, attempts)
        assertTrue("the previous file must survive", before.contentEquals(file.readBytes()))
    }

    @Test fun anOverlongContentKeyIsSkippedWithoutPoisoningTheSnapshot() = runBlocking {
        val dir = temporary.newFolder()
        val overlong = "m3u:" + "x".repeat(PlayabilityEvidenceStore.MAX_CONTENT_KEY + 1)
        val (store, persister) = build(dir)
        store.record(record(content = "m3u:valid"))
        store.record(record(content = overlong))
        assertTrue(persister.flush())

        val (restored, restoredPersister) = build(dir)
        restoredPersister.hydrateOnce(restored, now)
        assertNotNull("a valid sibling must survive", restored.fresh(source.key, "m3u:valid", now))
        assertNull(restored.get(source.key, overlong))
    }

    @Test fun theEncoderCapsTheRecordCountSoAnOversizedSnapshotStaysReadable() = runBlocking {
        val dir = temporary.newFolder()
        // Seed one more than the cap: the oldest 44 records must be dropped.
        val seeded = PlayabilityEvidenceStore.MAX_RECORDS + 44
        val (store, persister) = build(dir, capacity = seeded)
        repeat(seeded) { index ->
            store.record(record(content = "m3u:" + index.toString().padStart(4, '0'),
                checkedAt = now - seeded + index))
        }
        assertTrue(persister.flush())
        val records = JSONObject(File(dir, "evidence.json").readText()).getJSONArray("records")
        assertEquals(PlayabilityEvidenceStore.MAX_RECORDS, records.length())
        val retained = (0 until records.length())
            .map { records.getJSONObject(it).getLong("checkedAt") }
            .toSet()
        val expected = (44 until seeded).map { now - seeded + it }.toSet()
        assertEquals("exactly the newest records are retained", expected, retained)
        assertFalse("the oldest seeded record must be absent", (now - seeded) in retained)

        val (restored, restoredPersister) = build(dir, capacity = seeded)
        restoredPersister.hydrateOnce(restored, now)
        assertEquals("the capped document must still hydrate", PlayabilityEvidenceStore.MAX_RECORDS, restored.size)
        assertNotNull("the newest record must survive", restored.fresh(source.key, "m3u:" + (seeded - 1).toString().padStart(4, '0'), now))
        assertNull("the oldest seeded record must be absent", restored.get(source.key, "m3u:0000"))
    }

    @Test fun aShortWriteIsRejectedBeforeCommitAndKeepsThePreviousSnapshot() = runBlocking {
        val dir = temporary.newFolder()
        var truncate = false
        val (store, persister) = build(dir, writeBody = { output, bytes ->
            if (truncate) output.write(bytes, 0, bytes.size - 1) else output.write(bytes)
        })
        store.record(record(content = "m3u:one"))
        assertTrue(persister.flush())
        val file = File(dir, "evidence.json")
        val before = file.readBytes()

        store.record(record(content = "m3u:two"))
        truncate = true
        assertFalse(persister.flush())
        assertTrue("the previous snapshot must survive a short write", before.contentEquals(file.readBytes()))
    }

    @Test fun aTornWriteRecoversFromTheBackupFile() = runBlocking {
        val dir = temporary.newFolder()
        val (store, persister) = build(dir)
        store.record(record(content = "m3u:entry"))
        assertTrue(persister.flush())
        val file = File(dir, "evidence.json")
        val backup = File(dir, "evidence.json.bak")
        backup.delete()
        assertTrue(file.renameTo(backup))
        assertFalse(file.exists())

        val (restored, restoredPersister) = build(dir)
        restoredPersister.hydrateOnce(restored, now)
        assertNotNull("the backup must be recovered", restored.fresh(source.key, "m3u:entry", now))
    }

    /** A forged but structurally valid document, used where the write path would prune the record first. */
    private suspend fun hydratedFromDocument(checkedAt: Long, hydrateNow: Long): PlayabilityRecord? {
        val dir = temporary.newFolder()
        File(dir, "evidence.json").writeText(document("m3u:entry" to checkedAt))
        val (store, persister) = build(dir)
        persister.hydrateOnce(store, hydrateNow)
        return store.fresh(source.key, "m3u:entry", hydrateNow)
    }

    private fun document(vararg rows: Pair<String, Long>): String {
        val array = JSONArray()
        rows.forEach { (content, checkedAt) ->
            array.put(JSONObject()
                .put("source", digest(source.key))
                .put("revision", source.revision)
                .put("provider", HomeProvider.M3U.name)
                .put("content", content)
                .put("checkedAt", checkedAt)
                .put("evidence", PlayabilityEvidence.STREAM_PROBE.name))
        }
        return JSONObject().put("version", 1).put("records", array).toString()
    }

    private fun digest(key: String): String = MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun build(
        dir: File,
        capacity: Int = PlayabilityStore.DEFAULT_CAPACITY,
        writeBody: (FileOutputStream, ByteArray) -> Unit = { output, bytes -> output.write(bytes) }
    ): Pair<PlayabilityStore, PlayabilityEvidenceStore> {
        lateinit var persister: PlayabilityEvidenceStore
        val store = PlayabilityStore(capacity = capacity, onDirty = { persister.markDirty() })
        // Coalescing is production behaviour; these tests flush explicitly.
        persister = PlayabilityEvidenceStore(dir, { sources }, writeBody,
            CoroutineScope(Dispatchers.Default), 60_000L) { now }
        persister.attach(store)
        return store to persister
    }

    private fun record(
        sourceKey: String = source.key,
        content: String = "m3u:" + "a".repeat(64),
        provider: HomeProvider = HomeProvider.M3U,
        checkedAt: Long = now,
        state: PlayabilityState = PlayabilityState.VERIFIED,
        evidence: PlayabilityEvidence? = PlayabilityEvidence.STREAM_PROBE,
        ttl: Long = PlayabilityTtl.of(HomeProvider.M3U)
    ) = PlayabilityRecord(sourceKey, provider, content, state, evidence, checkedAt, ttl,
        if (state == PlayabilityState.FAILED) ArchiveErrorKind.UNAVAILABLE else null)

    private fun verifiedRecord(from: HomeSource, entry: HomeSourceItem) =
        PlayabilityRecord(from.key, from.provider, entry.id, PlayabilityState.VERIFIED,
            PlayabilityEvidence.STREAM_PROBE, now, PlayabilityTtl.of(from.provider))

    private fun m3uItem(url: String, title: String) =
        HomeSourceItem(url, title, null, url, SourceContentIdentity.pending(ContentProvider.M3U))
}
