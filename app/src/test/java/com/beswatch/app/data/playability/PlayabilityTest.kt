package com.beswatch.app.data.playability

import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.HomeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayabilityTest {
    @Test fun verifiedIsFreshAtTtlMinusOneAndExpiredAtExactlyTtl() {
        val record = record(checkedAt = START, ttl = TTL)
        assertTrue(record.isFresh(START))
        assertTrue(record.isFresh(START + TTL - 1))
        assertFalse(record.isFresh(START + TTL))
        assertFalse(record.isFresh(START + TTL + 1))
    }

    @Test fun clockSkewAndNonRealTimestampsAreNeverFresh() {
        val record = record(checkedAt = START, ttl = Long.MAX_VALUE)
        assertFalse(record.isFresh(START - 1))
        assertFalse(record.copy(checkedAtMillis = -1L).isFresh(START))
        // Long.MAX_VALUE TTL must not overflow into a fresh result far in the future.
        assertFalse(record(ttl = TTL).isFresh(Long.MAX_VALUE))
    }

    @Test fun failedUnknownAndEvidencelessRecordsAreNeverFresh() {
        for (state in listOf(PlayabilityState.FAILED, PlayabilityState.UNKNOWN)) {
            val record = record(state = state, evidence = null, checkedAt = START, ttl = Long.MAX_VALUE)
            assertFalse(state.name, record.isFresh(START))
            assertFalse(state.name, record.isFresh(START + 1))
        }
        // Verification without probe evidence is invalid by construction: metadata alone cannot pass.
        assertFalse(record(state = PlayabilityState.VERIFIED, evidence = null).isFresh(START))
        assertFalse(record(ttl = 0L).isFresh(START))
    }

    @Test fun ttlPolicyIsPerProviderAndCoversEveryPlayableProvider() {
        val values = HomeProvider.values().associateWith { PlayabilityTtl.of(it) }
        assertTrue(values.filterKeys { it != HomeProvider.WEB }.values.all { it > 0 })
        assertEquals(0L, values.getValue(HomeProvider.WEB))
        assertEquals(values.getValue(HomeProvider.ARCHIVE), values.values.maxOrNull())
        assertTrue(values.getValue(HomeProvider.ARCHIVE) > values.getValue(HomeProvider.HLS))
        assertTrue(values.getValue(HomeProvider.ARCHIVE) > values.getValue(HomeProvider.M3U))
    }

    private fun record(
        state: PlayabilityState = PlayabilityState.VERIFIED,
        evidence: PlayabilityEvidence? = PlayabilityEvidence.STREAM_PROBE,
        checkedAt: Long = START,
        ttl: Long = TTL
    ) = PlayabilityRecord("source", HomeProvider.M3U, "content", state, evidence, checkedAt, ttl,
        if (state == PlayabilityState.FAILED) ArchiveErrorKind.UNAVAILABLE else null)

    private companion object {
        const val START = 1_000L
        const val TTL = 1_000L
    }
}
