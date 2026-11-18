package com.beswatch.app.data.archive

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubmittedUrlHistoryStoreTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val preferences get() = context.getSharedPreferences("submitted_url_history", Context.MODE_PRIVATE)
    @Test fun sourceCoversSurviveRestartPruneOnEvictionAndDeleteNeverResurrectsSource() {
        val store = SubmittedUrlHistoryStore(context)
        val first = "https://list.invalid/one.m3u"
        store.add(first).getOrThrow()
        store.rememberCover(first, "https://images.invalid/one.jpg").getOrThrow()
        store.rememberCover(first, "https://images.invalid/later.jpg").getOrThrow()
        assertEquals(mapOf(first to "https://images.invalid/one.jpg"), SubmittedUrlHistoryStore(context).covers())
        for (index in 1..10) store.add("https://list.invalid/$index.m3u").getOrThrow()
        assertFalse(first in store.read()); assertTrue(store.covers().isEmpty())
        assertFalse(preferences.getString("covers", "")!!.contains("one.jpg"))
        store.rememberCover(first, "https://images.invalid/late.jpg").getOrThrow()
        assertFalse(first in store.read()); assertTrue(store.covers().isEmpty())
        val source = store.read().first()
        store.rememberCover(source, "https://images.invalid/second.jpg").getOrThrow()
        store.remove(source).getOrThrow()
        assertTrue(store.covers().isEmpty())
        assertFalse(preferences.getString("covers", "")!!.contains("second.jpg"))
    }
    @Test fun malformedOrTokenizedCoverMetadataNeverBreaksSourceReadOrDeletion() {
        val store = SubmittedUrlHistoryStore(context)
        val source = "https://tilvids.com/"
        store.add(source).getOrThrow()
        for (poster in listOf("https://tilvids.com/a.jpg?token=secret", "https://tilvids.com/a.jpg#secret", "https://user@tilvids.com/a.jpg", "file:///image", "https://evil.invalid/a.jpg"))
            assertTrue(store.rememberCover(source, poster).isFailure)
        assertTrue(store.covers().isEmpty())
        for (bad in listOf("broken", "[]", "{bad")) {
            preferences.edit().putString("covers", bad).commit()
            assertEquals(listOf(source), store.read()); assertTrue(store.covers().isEmpty())
        }
        preferences.edit().putInt("covers", 7).commit()
        assertTrue(store.covers().isEmpty())
        store.remove(source).getOrThrow()
        assertTrue(store.read().isEmpty())
    }
    @Test fun failedOptionalCoverCommitIsReportedWithoutChangingSourceList() {
        val fake = SourceWritePreferences(preferences)
        val store = SubmittedUrlHistoryStore(fake)
        store.add("https://list.invalid/catalog.m3u").getOrThrow()
        fake.fail = true
        assertTrue(store.rememberCover("https://list.invalid/catalog.m3u", "https://images.invalid/art.jpg").isFailure)
        assertEquals(listOf("https://list.invalid/catalog.m3u"), store.read())
    }
    @Test fun acceptsQueryFragmentAndRejectsMalformedCredentialsAndNonHttp() {
        assertEquals("https://film.invalid/page?id=42#player", SubmittedUrlHistoryStore.validUrl(" https://film.invalid/page?id=42#player "))
        for (url in listOf("javascript:alert(1)", "file:///film", "https://user:secret@film.invalid", "https:///film", "https://film.invalid/a b", "https://film.invalid:0/"))
            assertNull(url, SubmittedUrlHistoryStore.validUrl(url))
    }
    @Test fun boundedDeduplicatedSubmittedUrlsSurviveStoreRecreation() {
        val store = SubmittedUrlHistoryStore(context)
        for (i in 1..15) store.add("https://film.invalid/page?id=$i#video").getOrThrow()
        store.add("https://film.invalid/page?id=8#video").getOrThrow()
        val restored = SubmittedUrlHistoryStore(context).read()
        assertEquals(10, restored.size)
        assertEquals("https://film.invalid/page?id=8#video", restored.first())
        assertEquals(10, restored.distinct().size)
        assertFalse(restored.contains("https://film.invalid/page?id=1#video"))
    }
    @Test fun deleteOnlyChangesHistoryAndMalformedDataRaisesReadError() {
        val other = context.getSharedPreferences("archive_source", Context.MODE_PRIVATE)
        other.edit().putString("last_source", ArchiveSource.CANONICAL_URL).commit()
        val snapshot = other.all.toMap()
        val store = SubmittedUrlHistoryStore(context)
        store.add("https://film.invalid/a").getOrThrow(); store.remove("https://film.invalid/a").getOrThrow()
        assertTrue(store.read().isEmpty()); assertEquals(snapshot, other.all)
        preferences.edit().putInt("pages", 4).commit()
        assertTrue(runCatching { store.read() }.isFailure)
        assertTrue(store.add("https://film.invalid/b").isFailure)
    }
    @Test fun failedCommitsSurfaceWithoutClaimingSuccess() {
        val fake = SourceWritePreferences(preferences)
        val store = SubmittedUrlHistoryStore(fake)
        fake.fail = true
        assertTrue(store.add("https://film.invalid/a").isFailure)
        assertTrue(store.remove("https://film.invalid/a").isFailure)
    }
}
