package com.beswatch.app.data.web

import android.content.Context
import android.content.SharedPreferences
import com.beswatch.app.data.discovery.WebHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceHealthStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun prefs(name: String): SharedPreferences =
        context.getSharedPreferences(name, Context.MODE_PRIVATE).also { it.edit().clear().commit() }

    @Test fun roundTripsEveryHealthValueAndSurvivesStoreInstances() {
        val prefs = prefs("source_health_round_trip")
        val store = SourceHealthStore(prefs)
        assertTrue(store.read().isEmpty())
        assertNull(store.forSource("site-a"))

        assertTrue(store.record("site-a", WebHealth.REACHABLE, 1_000L).isSuccess)
        assertTrue(store.record("site-b", WebHealth.BLOCKED, 2_000L).isSuccess)
        assertTrue(store.record("site-c", WebHealth.UNREACHABLE, 3_000L).isSuccess)

        assertEquals(SourceHealthCheck(WebHealth.REACHABLE, 1_000L), store.forSource("site-a"))
        val reopened = SourceHealthStore(prefs)
        assertEquals(3, reopened.read().size)
        assertEquals(WebHealth.BLOCKED, reopened.forSource("site-b")?.health)
        assertEquals(2_000L, reopened.forSource("site-b")?.checkedAt)
        assertEquals(WebHealth.UNREACHABLE, reopened.forSource("site-c")?.health)
        assertEquals(3_000L, reopened.forSource("site-c")?.checkedAt)

        assertTrue(reopened.record("site-b", WebHealth.REACHABLE, 4_000L).isSuccess)
        assertEquals(SourceHealthCheck(WebHealth.REACHABLE, 4_000L), SourceHealthStore(prefs).forSource("site-b"))
        assertEquals(3, SourceHealthStore(prefs).read().size)
    }

    @Test fun malformedDocumentFailsClosedWithoutOverwritingRawBytes() {
        val prefs = prefs("source_health_malformed")
        val raw = "{not-json"
        prefs.edit().putString(SourceHealthStore.DOCUMENT, raw).commit()
        val store = SourceHealthStore(prefs)

        assertTrue(store.read().isEmpty())
        assertNull(store.forSource("site-a"))
        assertTrue(store.record("site-a", WebHealth.REACHABLE, 1_000L).isFailure)
        assertEquals(raw, prefs.getString(SourceHealthStore.DOCUMENT, null))
    }

    @Test fun unknownVersionFailsClosedWithoutOverwritingRawBytes() {
        val prefs = prefs("source_health_version")
        val raw = """{"version":99,"entries":[]}"""
        prefs.edit().putString(SourceHealthStore.DOCUMENT, raw).commit()
        val store = SourceHealthStore(prefs)

        assertTrue(store.read().isEmpty())
        assertTrue(store.record("site-a", WebHealth.BLOCKED, 1_000L).isFailure)
        assertEquals(raw, prefs.getString(SourceHealthStore.DOCUMENT, null))
    }

    @Test fun unreadablePreferenceTypeFailsClosedWithoutOverwrite() {
        val prefs = prefs("source_health_type")
        prefs.edit().putInt(SourceHealthStore.DOCUMENT, 7).commit()
        val store = SourceHealthStore(prefs)

        assertTrue(store.read().isEmpty())
        assertTrue(store.record("site-a", WebHealth.UNREACHABLE, 1_000L).isFailure)
        assertEquals(7, prefs.getInt(SourceHealthStore.DOCUMENT, 0))
    }

    @Test fun entryWithMalformedFieldFailsClosedWithoutOverwrite() {
        val prefs = prefs("source_health_field")
        val raw = """{"version":1,"entries":[{"key":"site-a","health":"BROKEN","checkedAt":1}]}"""
        prefs.edit().putString(SourceHealthStore.DOCUMENT, raw).commit()
        val store = SourceHealthStore(prefs)

        assertTrue(store.read().isEmpty())
        assertTrue(store.record("site-b", WebHealth.REACHABLE, 2_000L).isFailure)
        assertEquals(raw, prefs.getString(SourceHealthStore.DOCUMENT, null))
    }

    @Test fun documentStaysBoundedAndKeepsTheNewestChecks() {
        val prefs = prefs("source_health_bound")
        val store = SourceHealthStore(prefs)
        repeat(SourceHealthStore.MAX_ENTRIES + 1) { index ->
            assertTrue(store.record("site-$index", WebHealth.REACHABLE, 1_000L + index).isSuccess)
        }
        val checks = SourceHealthStore(prefs).read()
        assertEquals(SourceHealthStore.MAX_ENTRIES, checks.size)
        assertFalse(checks.containsKey("site-0"))
        assertTrue(checks.containsKey("site-${SourceHealthStore.MAX_ENTRIES}"))
    }
}
