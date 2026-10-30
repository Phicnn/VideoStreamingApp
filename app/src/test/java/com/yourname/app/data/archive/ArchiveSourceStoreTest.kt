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
class ArchiveSourceStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val preferences get() = context.getSharedPreferences("archive_source", Context.MODE_PRIVATE)

    @Test fun supportedLegacyFormsReadAsCanonicalWithoutRewritingPreferences() {
        for (url in listOf("archive.org", "www.archive.org/details/feature_films", "http://archive.org:80/",
            " HTTPS://WWW.ARCHIVE.ORG:443/details/feature_films/ ", ArchiveSource.CANONICAL_URL)) {
            assertEquals(url, ArchiveSourceMatch.SUPPORTED, ArchiveSource.classify(url))
            preferences.edit().clear().putString("last_source", url).commit()
            assertEquals(ArchiveSource.CANONICAL_URL, SavedArchiveSourceStore(context).getSavedUrl())
            assertEquals(url, preferences.getString("last_source", null))
        }
    }

    @Test fun unsafeArchiveFormsCannotSelectProviderOrBecomeSavedSource() {
        for (url in listOf("https://archive.org.example.invalid/", "https://user@archive.org/",
            "https://archive.org:8443/", "https://archive.org/details/other", "https://archive.org/?q=film",
            "https://archive.org/#film", "ftp://archive.org/", "https://archive.org/%broken")) {
            assertEquals(url, ArchiveSourceMatch.INVALID_ARCHIVE, ArchiveSource.classify(url))
            preferences.edit().clear().putString("last_source", url).commit()
            assertNull(url, SavedArchiveSourceStore(context).getSavedUrl())
            assertEquals(url, preferences.getString("last_source", null))
        }
        assertEquals(ArchiveSourceMatch.OTHER, ArchiveSource.classify("https://example.org/film"))
    }

    @Test fun absentWrongTypeAndOversizedPreferencesAreIgnoredWithoutWrites() {
        preferences.edit().clear().commit()
        val store = SavedArchiveSourceStore(context)
        assertNull(store.getSavedUrl())
        assertTrue(preferences.all.isEmpty())
        for (value in listOf<Any>(12, true, setOf("archive.org"), "", "x".repeat(2049))) {
            val editor = preferences.edit().clear()
            when (value) {
                is Int -> editor.putInt("last_source", value)
                is Boolean -> editor.putBoolean("last_source", value)
                is Set<*> -> editor.putStringSet("last_source", setOf("archive.org"))
                is String -> editor.putString("last_source", value)
            }
            editor.commit()
            assertNull(store.getSavedUrl())
            assertEquals(mapOf("last_source" to value), preferences.all)
        }
    }

    @Test fun saveUsesCompatiblePreferenceKeyAndOnlyCanonicalDestination() {
        preferences.edit().clear().putInt("unrelated", 7).putString("last_source", "https://example.org").commit()
        SavedArchiveSourceStore(context).save()
        assertEquals(ArchiveSource.CANONICAL_URL, preferences.getString("last_source", null))
        assertEquals(7, preferences.getInt("unrelated", 0))
        assertEquals(ArchiveSource.CANONICAL_URL, SavedArchiveSourceStore(context).getSavedUrl())
    }
}
