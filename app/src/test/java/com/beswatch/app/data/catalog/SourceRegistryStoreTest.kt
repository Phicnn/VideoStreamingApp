package com.beswatch.app.data.catalog

import android.content.Context
import android.content.SharedPreferences
import com.beswatch.app.data.archive.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceRegistryStoreTest {
    private lateinit var prefs: SharedPreferences
    private fun source(index: Int = 0) = HomeSources.fromUrl("https://example.org/$index.m3u")!!
    private fun store(legacy: Boolean = false) = SourceRegistryStore(prefs) { legacy }
    @Before fun reset() { prefs = RuntimeEnvironment.getApplication().getSharedPreferences("registry-tests", Context.MODE_PRIVATE); prefs.edit().clear().commit() }
    @Test fun restartDedupCapAndRawIdentityPersist() {
        val store = store(); store.read()
        val encoded = HomeSources.fromUrl("https://example.org/a%2Fb.m3u?x=a%26b")!!
        val decoded = HomeSources.fromUrl("https://example.org/a/b.m3u?x=a&b")!!
        store.confirm(encoded, 12).getOrThrow(); store.confirm(decoded, 0).getOrThrow()
        assertTrue(store.confirm(encoded, 1).isFailure)
        (0..7).forEach { store.confirm(source(it), it).getOrThrow() }
        assertTrue(store.confirm(source(9), 9).isFailure)
        val restarted = store().read()
        assertEquals(10, restarted.size); assertEquals(listOf(encoded.url, decoded.url), restarted.take(2).map { it.source.url })
        assertEquals("EMPTY", restarted[1].status)
    }
    @Test fun webSourcePersistsWithoutCatalogueCountAndCanBeDisabledRemoved() {
        val store = store(); store.read()
        val web = HomeSources.fromUrl("https://example.org/movie-page")!!
        assertEquals(HomeProvider.WEB, web.provider)
        store.confirmWeb(web).getOrThrow()

        val restarted = store().read().single()
        assertEquals(HomeProvider.WEB, restarted.source.provider)
        assertNull(restarted.count)
        assertEquals("WEB", restarted.status)
        assertEquals(WebAutoSearch.UNSUPPORTED, restarted.web?.autoSearch)
        assertEquals(WebPermission.UNKNOWN, restarted.web?.permission)
        assertEquals(WebPlaybackCapability.UNVERIFIED, restarted.web?.playback)
        assertTrue(store().confirmWeb(web).isFailure)

        store.setEnabled(web.key, false).getOrThrow()
        assertTrue(store().enabledSources().none { it.key == web.key })
        store.remove(web.key).getOrThrow()
        assertTrue(store().read().isEmpty())
    }
    @Test fun displayNameAndCategoriesPersistButNullLiteralIsSanitized() {
        val store = store()
        store.confirm(source(0), 4).getOrThrow()
        store.setPresentation(
            source(0).key,
            "Benim M3U Listem",
            setOf(ContentCategory.MOVIE, ContentCategory.VIDEO),
        ).getOrThrow()
        val restarted = store().read().single()
        assertEquals("Benim M3U Listem", restarted.displayName)
        assertEquals(setOf(ContentCategory.MOVIE, ContentCategory.VIDEO), restarted.categories)

        store.setPresentation(source(0).key, "null", restarted.categories).getOrThrow()
        assertNull(store().read().single().displayName)
        assertEquals(setOf(ContentCategory.MOVIE, ContentCategory.VIDEO), store().read().single().categories)
    }

    @Test fun webSourceUsesTheSameTenSourceCap() {
        val store = store(); store.read()
        repeat(HomeSources.MAX_SOURCES) { store.confirm(source(it), 1).getOrThrow() }
        val web = HomeSources.fromUrl("https://example.org/one-more")!!
        assertTrue(store.confirmWeb(web).isFailure)
        assertEquals(HomeSources.MAX_SOURCES, store.read().size)
    }

    @Test fun historyNeverImportsAndLegacyArchiveImportsOnlyOnceEvenAfterDeletion() {
        val app = RuntimeEnvironment.getApplication()
        SubmittedUrlHistoryStore(app).add(ArchiveSource.CANONICAL_URL).getOrThrow()
        SubmittedUrlHistoryStore(app).add("https://tilvids.com/").getOrThrow()
        assertTrue(store().read().isEmpty())
        assertTrue(store(true).read().isEmpty())
        prefs.edit().clear().commit()
        val imported = store(true).read().single()
        assertEquals(HomeProvider.ARCHIVE, imported.source.provider); assertEquals("LEGACY", imported.status)
        store(true).remove(imported.source.key).getOrThrow()
        assertTrue(store(true).read().isEmpty())
        assertEquals(2, SubmittedUrlHistoryStore(app).read().size)
    }
    @Test fun disabledRowsRemainAndOnlyEnabledFeedHome() {
        val store = store(); store.confirm(source(0), 1).getOrThrow(); store.confirm(source(1), 1).getOrThrow()
        store.setEnabled(source(0).key, false).getOrThrow()
        assertEquals(2, store().read().size)
        assertEquals(listOf(source(1).key), store().enabledSources().map { it.key })
        store.setEnabled(source(0).key, true).getOrThrow()
        assertEquals(2, store.enabledSources().size)
    }
    @Test fun refreshChangesOnlySelectedRevisionAndStaleRemoveReAddCannotWrite() {
        val store = store(); store.confirm(source(0), 1).getOrThrow(); store.confirm(source(1), 2).getOrThrow()
        val original = store.read()
        store.analyzed(original[0].source.key, original[0].source.revision, 8).getOrThrow()
        assertEquals(original[1], store.read()[1]); assertEquals(8, store.read()[0].count)
        val removed = store.read()[0]
        store.remove(removed.source.key).getOrThrow(); store.confirm(removed.source, 4).getOrThrow()
        val readded = store.read().last()
        assertTrue(readded.source.revision > removed.source.revision)
        assertTrue(store.analyzed(removed.source.key, removed.source.revision, 99).isFailure)
        assertEquals(4, store.read().last().count)
        store.analyzed(readded.source.key, readded.source.revision, null, "NETWORK").getOrThrow()
        assertEquals(4, store.read().last().count); assertEquals("NETWORK", store.read().last().status)
    }
    @Test fun failedCommitRollsBackEvenPreferenceMemoryPublicationAndNeverReportsSuccess() {
        val good = store(); good.confirm(source(0), 4).getOrThrow()
        val original = prefs.getString(SourceRegistryStore.DOCUMENT, null)
        val failed = SourceRegistryStore(FailingRegistryPreferences(prefs)) { false }
        assertTrue(failed.remove(source(0).key).isFailure)
        assertEquals(original, prefs.getString(SourceRegistryStore.DOCUMENT, null))
        assertEquals(4, store().read().single().count)
        assertTrue(failed.confirm(source(1), 1).isFailure)
        assertEquals(original, prefs.getString(SourceRegistryStore.DOCUMENT, null))
    }
    @Test fun unknownVersionCorruptionAndWrongPreferenceTypeAreNotOverwritten() {
        for (raw in listOf("{broken", "{\"version\":2}", "{\"version\":1,\"legacyArchiveImported\":false,\"entries\":[]}")) {
            prefs.edit().putString(SourceRegistryStore.DOCUMENT, raw).commit()
            assertTrue(runCatching { store(true).read() }.isFailure)
            assertTrue(store(true).confirm(source(), 1).isFailure)
            assertEquals(raw, prefs.getString(SourceRegistryStore.DOCUMENT, null))
        }
        prefs.edit().putInt(SourceRegistryStore.DOCUMENT, 5).commit()
        assertTrue(store().remove("archive").isFailure)
        assertEquals(5, prefs.all[SourceRegistryStore.DOCUMENT])
    }
    @Test fun failedInitialMigrationDoesNotCreateTombstoneOrSilentlyLoseArchive() {
        val failed = SourceRegistryStore(FailingRegistryPreferences(prefs)) { true }
        assertTrue(runCatching { failed.read() }.isFailure)
        assertFalse(prefs.contains(SourceRegistryStore.DOCUMENT))
        assertEquals(HomeProvider.ARCHIVE, store(true).read().single().source.provider)
    }
}

internal class FailingRegistryPreferences(private val delegate: SharedPreferences) : SharedPreferences by delegate {
    override fun edit(): SharedPreferences.Editor {
        val editor = delegate.edit()
        return object : SharedPreferences.Editor by editor {
            override fun putString(key: String?, value: String?): SharedPreferences.Editor { editor.putString(key, value); return this }
            override fun remove(key: String?): SharedPreferences.Editor { editor.remove(key); return this }
            // Models Android's memory update despite a failed disk commit. Rollback also updates memory.
            override fun commit(): Boolean { editor.commit(); return false }
        }
    }
}
