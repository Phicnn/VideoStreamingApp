package com.beswatch.app.data.web

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FilmSourceStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun source(
        provider: WebProviderProfile,
        url: String,
        playback: Boolean = false,
    ) = FilmSource(
        tmdbId = 157336,
        title = "Yıldızlararası",
        year = "2014",
        providerId = provider.id,
        providerName = provider.name,
        pageUrl = url,
        filmMatchVerified = true,
        playbackUserConfirmed = playback,
        playbackTechnicallyConfirmed = false,
        lastVerifiedAt = 1234L,
    )

    @Test fun multipleProvidersPersistForOneFilmAndDeleteIndependently() {
        prefs("film_sources_test_multi").edit().clear().commit()
        val store = FilmSourceStore(prefs("film_sources_test_multi"))
        val fullhd = source(WebProviders.FULLHD, "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/", true)
        val filmdozu = source(WebProviders.FILMDOZU, "https://filmdozu.com/film/yildizlararasi")
        assertTrue(store.upsert(fullhd).isSuccess)
        assertTrue(store.upsert(filmdozu).isSuccess)
        assertEquals(2, store.forMovie(157336).size)
        assertTrue(store.forMovie(577922).isEmpty())

        val reopened = FilmSourceStore(prefs("film_sources_test_multi"))
        assertEquals(2, reopened.forMovie(157336).size)
        assertEquals("157336:filmdozu", reopened.forMovie(157336).first { it.providerId == "filmdozu" }.id)

        assertTrue(reopened.delete("157336:filmdozu").isSuccess)
        assertEquals(1, FilmSourceStore(prefs("film_sources_test_multi")).forMovie(157336).size)
    }

    @Test fun providerIdentityIsNotTheUrlOrTitle() {
        prefs("film_sources_test_identity").edit().clear().commit()
        val store = FilmSourceStore(prefs("film_sources_test_identity"))
        val value = source(WebProviders.FILMDOZU, "https://filmdozu.com/film/yildizlararasi")
        assertTrue(store.upsert(value.copy(pageUrl = value.pageUrl.replace("yildizlararasi", "interstellar"))).isSuccess)
        assertEquals("157336:filmdozu", store.forMovie(157336).single().id)
    }

    @Test fun invalidProviderUrlAndUnsupportedPlaybackClaimAreRejected() {
        prefs("film_sources_test_validation").edit().clear().commit()
        val store = FilmSourceStore(prefs("film_sources_test_validation"))
        assertTrue(store.upsert(source(WebProviders.FILMDOZU, "https://evil.example/film/x")).isFailure)
        assertTrue(store.upsert(source(WebProviders.FILMDOZU, "https://filmdozu.com/film/yildizlararasi?x=1")).isFailure)
        assertTrue(
            store.upsert(source(WebProviders.FILMDOZU, "https://filmdozu.com/film/yildizlararasi", true).copy(filmMatchVerified = false)).isFailure,
        )
    }

    @Test fun providersHaveSeparatePageAndPlayerHosts() {
        assertEquals(
            "https://filmdozu.com/film/yildizlararasi",
            WebProviders.FILMDOZU.sanitizePageUrl("https://filmdozu.com/film/yildizlararasi"),
        )
        assertTrue(WebProviders.FILMDOZU.isPlayerUrl("https://vidmoly.biz/embed-x.html"))
        assertTrue(WebProviders.FULLHD.isPlayerUrl("https://rapidvid.org/vx/x"))
        assertFalse(WebProviders.FILMDOZU.isPlayerUrl("https://rapidvid.org/vx/x"))
        assertFalse(WebProviders.FULLHD.isPlayerUrl("https://vidmoly.biz/embed-x.html"))
        assertFalse(WebProviders.FILMDOZU.sanitizePageUrl("https://www.fullhdfilmizlesene.now/film/x/") != null)
    }

    @Test fun discoveredRowsDoNotSilentlyReplaceManualRows() {
        prefs("film_sources_test_origin").edit().clear().commit()
        val store = FilmSourceStore(prefs("film_sources_test_origin"))
        val manual = source(
            WebProviders.FULLHD,
            "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/",
            true,
        )
        assertTrue(store.upsert(manual).isSuccess)
        val discovered = manual.copy(
            pageUrl = "https://www.fullhdfilmizlesene.now/film/other/",
            playbackUserConfirmed = false,
            origin = FilmSourceOrigin.DISCOVERED,
            discoveryMethod = "AUTOCOMPLETE",
        )
        assertEquals(false, store.upsertDiscovered(discovered).getOrThrow())
        assertEquals(manual.pageUrl, store.forMovie(157336).single().pageUrl)
        assertEquals(FilmSourceOrigin.MANUAL, store.forMovie(157336).single().origin)

        val inserted = discovered.copy(providerId = "filmdozu", providerName = "FilmDozu", pageUrl = "https://filmdozu.com/film/yildizlararasi")
        assertEquals(true, store.upsertDiscovered(inserted).getOrThrow())
        assertEquals(2, store.forMovie(157336).size)
        assertEquals(FilmSourceOrigin.DISCOVERED, store.forMovie(157336).first { it.providerId == "filmdozu" }.origin)
    }

    @Test fun validEmptyAndExistingFilmStoresStillWrite() {
        val prefs = prefs("film_sources_test_valid_empty")
        prefs.edit().clear().commit()
        val store = FilmSourceStore(prefs)
        assertTrue(store.upsert(source(WebProviders.FULLHD, "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/")).isSuccess)
        assertTrue(
            store.upsert(
                source(WebProviders.FILMDOZU, "https://filmdozu.com/film/yildizlararasi"),
            ).isSuccess,
        )
        assertEquals(2, FilmSourceStore(prefs).forMovie(157336).size)
        assertTrue(
            store.upsert(
                source(WebProviders.FULLHD, "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/", true)
                    .copy(providerId = "unknown"),
            ).isFailure,
        )
        assertEquals(2, store.read().size)
    }

    @Test fun corruptFilmDocumentBlocksAllWritePathsAndPreservesBytes() {
        val prefs = prefs("film_sources_test_corrupt_paths")
        prefs.edit().clear().commit()
        val raw = "{broken"
        val store = FilmSourceStore(prefs)
        val fullhd = source(WebProviders.FULLHD, "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/")
        val discovered = fullhd.copy(
            playbackUserConfirmed = false,
            origin = FilmSourceOrigin.DISCOVERED,
            discoveryMethod = "AUTOCOMPLETE",
        )
        fun corrupt() {
            assertTrue(prefs.edit().putString(FilmSourceStore.DOCUMENT, raw).commit())
        }

        corrupt()
        assertTrue(store.upsert(fullhd).isFailure)
        assertEquals(raw, prefs.getString(FilmSourceStore.DOCUMENT, null))

        corrupt()
        assertTrue(store.upsertDiscovered(discovered).isFailure)
        assertEquals(raw, prefs.getString(FilmSourceStore.DOCUMENT, null))

        corrupt()
        assertTrue(store.delete(fullhd.id).isFailure)
        assertEquals(raw, prefs.getString(FilmSourceStore.DOCUMENT, null))

        corrupt()
        assertTrue(store.markPlaybackUserConfirmed(fullhd.id, 99L).isFailure)
        assertEquals(raw, prefs.getString(FilmSourceStore.DOCUMENT, null))

        corrupt()
        assertTrue(store.seedLegacy(context.resources, 99L).isFailure)
        assertEquals(raw, prefs.getString(FilmSourceStore.DOCUMENT, null))
    }

    @Test fun oversizedUnsupportedAndInvalidFilmDocumentsFailClosed() {
        val prefs = prefs("film_sources_test_bad_documents")
        prefs.edit().clear().commit()
        val store = FilmSourceStore(prefs)
        val valid = source(WebProviders.FULLHD, "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/")
        val documents = mapOf(
            "oversized" to "x".repeat(256 * 1024 + 1),
            "unsupportedVersion" to """{"version":99,"entries":[]}""",
            "entryLimit" to """{"version":3,"entries":[${List(201) { "{}" }.joinToString(",")}]}""",
            "invalidEntry" to """{"version":3,"entries":[{}]}""",
        )
        documents.forEach { (name, raw) ->
            assertTrue(prefs.edit().putString(FilmSourceStore.DOCUMENT, raw).commit())
            assertTrue(name, store.upsert(valid).isFailure)
            assertEquals(name, raw, prefs.getString(FilmSourceStore.DOCUMENT, null))
        }
    }

    @Test fun wrongFilmPreferenceTypeBlocksWritesAndIsNotOverwritten() {
        val prefs = prefs("film_sources_test_wrong_type")
        prefs.edit().clear().commit()
        assertTrue(prefs.edit().putInt(FilmSourceStore.DOCUMENT, 7).commit())
        val store = FilmSourceStore(prefs)
        assertTrue(store.upsert(source(WebProviders.FULLHD, "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/")).isFailure)
        assertEquals(7, prefs.all[FilmSourceStore.DOCUMENT])
    }

    @Test fun oldUserPlaybackFlagMigratesWithoutClaimingTechnicalObservation() {
        val prefs = prefs("film_sources_test_migration")
        prefs.edit().clear().commit()
        prefs.edit().putString(
            FilmSourceStore.DOCUMENT,
            """{"version":1,"entries":[{"tmdbId":157336,"title":"Yıldızlararası","year":"2014","providerId":"fullhd","pageUrl":"https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/","filmMatchVerified":true,"playbackVerified":true,"lastVerifiedAt":1234}]}""",
        ).commit()
        val migrated = FilmSourceStore(prefs).forMovie(157336).single()
        assertTrue(migrated.playbackUserConfirmed)
        assertFalse(migrated.playbackTechnicallyConfirmed)
    }
}
