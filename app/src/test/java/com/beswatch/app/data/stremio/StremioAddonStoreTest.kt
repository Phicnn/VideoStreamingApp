package com.beswatch.app.data.stremio

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Collections
import java.util.concurrent.CountDownLatch
import com.beswatch.app.data.catalog.AndroidAtomicRenameShadow
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidAtomicRenameShadow::class])
class StremioAddonStoreTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun corruptDocumentRejectsAddWithoutChangingOriginal() {
        val preferences = prefs("corrupt")
        val original = "{not-json"
        preferences.edit().putString(KEY, original).commit()
        val store = StremioAddonStore(preferences)

        assertEquals(emptyList<StremioAddon>(), store.read())
        assertFalse(store.addOrReplace(addon("https://one.example")))
        assertEquals(original, preferences.getString(KEY, null))
    }

    @Test
    fun nonStringDocumentRejectsWriteWithoutChangingOriginal() {
        val preferences = prefs("non-string")
        preferences.edit().putInt(KEY, 42).commit()
        val store = StremioAddonStore(preferences)

        assertEquals(emptyList<StremioAddon>(), store.read())
        assertFalse(store.addOrReplace(addon("https://one.example")))
        assertEquals(42, preferences.all[KEY])
    }

    @Test
    fun partiallyCorruptDocumentRejectsStrictWriteAndTolerantReadSkipsInvalidEntry() {
        val preferences = prefs("partially-corrupt")
        val original = JSONArray()
            .put(addonJson("https://valid.example", "valid"))
            .put(JSONObject().put("url", "not-a-url"))
            .toString()
        preferences.edit().putString(KEY, original).commit()
        val store = StremioAddonStore(preferences)

        assertEquals(listOf("valid"), store.read().map { it.id })
        assertFalse(store.addOrReplace(addon("https://new.example")))
        assertEquals(original, preferences.getString(KEY, null))
    }

    @Test
    fun oversizedDocumentRejectsWriteWithoutChangingOriginal() {
        val preferences = prefs("oversized")
        val original = JSONArray()
            .put(addonJson("https://large.example", "large", "x".repeat(256 * 1024)))
            .toString()
        preferences.edit().putString(KEY, original).commit()
        val store = StremioAddonStore(preferences)

        assertTrue(original.toByteArray(Charsets.UTF_8).size > 256 * 1024)
        assertFalse(store.addOrReplace(addon("https://new.example")))
        assertEquals(original, preferences.getString(KEY, null))
    }

    @Test
    fun healthyAddReplaceToggleAndRemovePreservesOtherRows() {
        val store = StremioAddonStore(prefs("healthy"))
        val first = addon("https://one.example", "one")
        val second = addon("https://two.example", "two")

        assertTrue(store.addOrReplace(first))
        assertTrue(store.addOrReplace(second))
        assertTrue(store.addOrReplace(first.copy(name = "Replacement", version = "2.0")))
        assertEquals(2, store.read().size)
        assertEquals("Replacement", store.read().single { it.id == "one" }.name)
        assertEquals("2.0", store.read().single { it.id == "one" }.version)

        assertTrue(store.setEnabled(first.url, false))
        assertFalse(store.read().single { it.id == "one" }.enabled)
        assertTrue(store.read().single { it.id == "two" }.enabled)
        assertTrue(store.setEnabled(first.url, true))
        assertTrue(store.read().single { it.id == "one" }.enabled)

        assertTrue(store.remove(first.url))
        assertEquals(listOf("two"), store.read().map { it.id })
    }

    @Test
    fun concurrentInstancesDoNotLostUpdates() {
        val preferences = prefs("concurrent")
        val stores = listOf(StremioAddonStore(preferences), StremioAddonStore(preferences))
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<Boolean>())
        val threads = stores.mapIndexed { index, store ->
            Thread {
                ready.countDown()
                start.await()
                results.add(store.addOrReplace(addon("https://addon-$index.example", "addon-$index")))
            }
        }

        threads.forEach(Thread::start)
        ready.await()
        start.countDown()
        threads.forEach(Thread::join)

        assertEquals(2, results.size)
        assertTrue(results.all { it })
        assertEquals(setOf("addon-0", "addon-1"), StremioAddonStore(preferences).read().map { it.id }.toSet())
    }

    @Test
    fun absentDocumentAllowsFirstWriteWhileCorruptDocumentRejectsIt() {
        val absent = StremioAddonStore(prefs("absent"))
        assertEquals(emptyList<StremioAddon>(), absent.read())
        assertTrue(absent.addOrReplace(addon("https://first.example", "first")))
        assertEquals(listOf("first"), absent.read().map { it.id })

        val corruptPreferences = prefs("absent-corrupt")
        corruptPreferences.edit().putString(KEY, "[{broken").commit()
        val corrupt = StremioAddonStore(corruptPreferences)
        assertEquals(emptyList<StremioAddon>(), corrupt.read())
        assertFalse(corrupt.addOrReplace(addon("https://first.example", "first")))
        assertEquals("[{broken", corruptPreferences.getString(KEY, null))
    }

    @Test
    fun everyWriteOperationRejectsCorruptJsonObjectAndInvalidEntryShapes() {
        val documents = listOf(
            "{not-json",
            "{\"oops\":1}",
            JSONArray().put(addonJson("https://valid.example", "valid"))
                .put(JSONObject().put("url", "not-a-url"))
                .toString(),
        )
        documents.forEachIndexed { index, original ->
            val preferences = prefs("all-writes-corrupt-$index")
            preferences.edit().putString(KEY, original).commit()
            val store = StremioAddonStore(preferences)

            assertFalse("add must fail for document $index", store.addOrReplace(addon("https://new.example")))
            assertFalse("setEnabled must fail for document $index", store.setEnabled("https://valid.example", false))
            assertFalse("remove must fail for document $index", store.remove("https://valid.example"))
            assertEquals(
                "document $index must stay byte-identical",
                original,
                preferences.getString(KEY, null),
            )
        }
    }

    @Test
    fun nonStringDocumentRejectsEveryWriteOperation() {
        val preferences = prefs("non-string-all-writes")
        preferences.edit().putInt(KEY, 42).commit()
        val store = StremioAddonStore(preferences)

        assertFalse(store.addOrReplace(addon("https://new.example")))
        assertFalse(store.setEnabled("https://valid.example", false))
        assertFalse(store.remove("https://valid.example"))
        assertEquals(42, preferences.all[KEY])
    }

    @Test
    fun writeThatWouldGrowDocumentOverByteCeilingIsRejected() {
        val preferences = prefs("growing-oversized")
        val store = StremioAddonStore(preferences)
        val nearCeiling = addon("https://near.example", "near").copy(name = "a".repeat(200 * 1024))
        assertTrue(store.addOrReplace(nearCeiling))
        val original = preferences.getString(KEY, null)!!

        val tooLarge = addon("https://too-large.example", "too-large").copy(name = "b".repeat(100 * 1024))
        assertFalse(store.addOrReplace(tooLarge))
        assertEquals(original, preferences.getString(KEY, null))
        assertEquals(listOf("near"), store.read().map { it.id })
    }

    @Test
    fun readStaysTolerantWithoutRepairingOrRewritingTheDocument() {
        val preferences = prefs("no-repair")
        val original = JSONArray()
            .put(addonJson("https://valid.example", "valid"))
            .put(JSONObject().put("url", "not-a-url"))
            .toString()
        preferences.edit().putString(KEY, original).commit()
        val store = StremioAddonStore(preferences)

        assertEquals(listOf("valid"), store.read().map { it.id })
        assertEquals(listOf("valid"), store.read().map { it.id })
        assertEquals(original, preferences.getString(KEY, null))
    }

    @Test
    fun manyConcurrentAddsAcrossTwoInstancesLoseNoUpdate() {
        val preferences = prefs("concurrent-many")
        val stores = listOf(StremioAddonStore(preferences), StremioAddonStore(preferences))
        val writers = 16
        val ready = CountDownLatch(writers)
        val start = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<Boolean>())
        val threads = (0 until writers).map { index ->
            Thread {
                ready.countDown()
                start.await()
                results.add(
                    stores[index % stores.size].addOrReplace(
                        addon("https://concurrent-$index.example", "concurrent-$index"),
                    ),
                )
            }
        }

        threads.forEach(Thread::start)
        ready.await()
        start.countDown()
        threads.forEach(Thread::join)

        assertEquals(writers, results.size)
        assertTrue(results.all { it })
        assertEquals(
            (0 until writers).map { "concurrent-$it" }.toSet(),
            StremioAddonStore(preferences).read().map { it.id }.toSet(),
        )
    }

    @Test
    fun successfulCrossInstanceMutationInvalidatesOnlyMatchingNamespace() {
        val f = AuthorizationFixture()
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        val unrelated = "unrelated-store-fixture"
        assertTrue(com.beswatch.app.data.playback.PlaybackHostRegistry.register(unrelated, setOf("legacy.fixture.test")))
        val generation = ProviderAuthorizationInvalidation.generation(f.addon.url)
        assertTrue(StremioAddonStore(f.preferences).setEnabled(f.addon.url, false))
        assertEquals(generation + 1, ProviderAuthorizationInvalidation.generation(f.addon.url))
        org.junit.Assert.assertNull(com.beswatch.app.data.playback.PlaybackHostRegistry.scopedLease(
            accepted.lease.id, accepted.lease.ownerNonce, f.now,
        ))
        assertEquals(setOf("legacy.fixture.test"),
            com.beswatch.app.data.playback.PlaybackHostRegistry.authorizedHosts(unrelated, setOf("legacy.fixture.test")))
    }

    @Test
    fun failedCommitDoesNotInvalidateOrNotifyOrModifyRegistry() {
        val f = AuthorizationFixture()
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        val before = f.preferences.getString(KEY, null)
        val generation = ProviderAuthorizationInvalidation.generation(f.addon.url)
        val failing = object : SharedPreferences by f.preferences {
            override fun edit(): SharedPreferences.Editor {
                val delegate = f.preferences.edit()
                return object : SharedPreferences.Editor by delegate {
                    override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                        delegate.putString(key, value)
                        return this
                    }
                    override fun commit() = false
                }
            }
        }
        val store = StremioAddonStore(failing)
        var notifications = 0
        store.onOwnerScopeInvalidated { notifications++ }
        assertFalse(store.addOrReplace(f.addon.copy(version = "2")))
        assertFalse(store.setEnabled(f.addon.url, false))
        assertFalse(store.remove(f.addon.url))
        assertEquals(0, notifications)
        assertEquals(before, f.preferences.getString(KEY, null))
        assertEquals(generation, ProviderAuthorizationInvalidation.generation(f.addon.url))
        org.junit.Assert.assertNotNull(f.evidence())
        org.junit.Assert.assertNotNull(com.beswatch.app.data.playback.PlaybackHostRegistry.scopedLease(
            accepted.lease.id, accepted.lease.ownerNonce, f.now,
        ))
    }

    @Test
    fun noOpWritesDoNotIncrementProcessWideGeneration() {
        val f = AuthorizationFixture()
        val generation = ProviderAuthorizationInvalidation.generation(f.addon.url)
        assertTrue(StremioAddonStore(f.preferences).addOrReplace(f.addon))
        assertTrue(StremioAddonStore(f.preferences).setEnabled(f.addon.url, true))
        assertTrue(StremioAddonStore(f.preferences).remove("https://absent.fixture.test"))
        assertEquals(generation, ProviderAuthorizationInvalidation.generation(f.addon.url))
    }

    private fun prefs(name: String): SharedPreferences =
        context.getSharedPreferences("stremio_addon_store_test_$name", Context.MODE_PRIVATE)
            .also { it.edit().clear().commit() }

    private fun addon(url: String, id: String = "test") = StremioAddon(
        url = url,
        id = id,
        name = id,
        version = "1.0",
        types = listOf("movie"),
        resources = listOf("subtitles"),
        idPrefixes = listOf("tt"),
    )

    private fun addonJson(url: String, id: String, name: String = id): JSONObject = JSONObject()
        .put("url", url)
        .put("id", id)
        .put("name", name)
        .put("version", "1.0")
        .put("types", JSONArray(listOf("movie")))
        .put("resources", JSONArray(listOf("subtitles")))
        .put("idPrefixes", JSONArray(listOf("tt")))
        .put("enabled", true)

    companion object {
        private const val KEY = "addons_json"
    }
}
