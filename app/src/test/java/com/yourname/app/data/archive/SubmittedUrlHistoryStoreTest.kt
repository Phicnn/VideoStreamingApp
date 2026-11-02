package com.yourname.app.data.archive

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
