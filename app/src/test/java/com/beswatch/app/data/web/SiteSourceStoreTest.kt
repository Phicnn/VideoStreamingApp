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
class SiteSourceStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test fun knownSitesGetReviewedCapabilitiesAndUnknownSitesStayUnsupported() {
        val fullhd = SiteSourceFactory.fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        assertEquals("fullhd", fullhd.providerId)
        assertEquals(SiteDiscoveryCapability.AUTOCOMPLETE, fullhd.discoveryCapability)
        assertEquals(setOf(PlaybackStrategy.WEBVIEW_EMBED), fullhd.playerCapabilities)
        assertTrue(fullhd.allowedHosts.contains("www.fullhdfilmizlesene.now"))

        val filmdozu = SiteSourceFactory.fromUrl("https://filmdozu.com").getOrThrow()
        assertEquals("filmdozu", filmdozu.providerId)
        assertEquals(SiteDiscoveryCapability.HTML_SEARCH, filmdozu.discoveryCapability)

        val unknown = SiteSourceFactory.fromUrl("https://example.com").getOrThrow()
        assertEquals(SiteDiscoveryCapability.UNSUPPORTED, unknown.discoveryCapability)
        assertEquals(setOf(PlaybackStrategy.UNSUPPORTED), unknown.playerCapabilities)
        assertEquals(setOf("example.com"), unknown.allowedHosts)
    }

    @Test fun siteSourcesPersistAndCanBeDisabledAndDeleted() {
        val prefs = context.getSharedPreferences("site_sources_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = SiteSourceStore(prefs)
        val fullhd = SiteSourceFactory.fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        val filmdozu = SiteSourceFactory.fromUrl("https://filmdozu.com").getOrThrow()
        assertTrue(store.upsert(fullhd).isSuccess)
        assertTrue(store.upsert(filmdozu).isSuccess)
        assertEquals(2, SiteSourceStore(prefs).read().size)

        assertTrue(store.setEnabled(fullhd.sourceId, false).isSuccess)
        assertFalse(SiteSourceStore(prefs).read().first { it.sourceId == fullhd.sourceId }.enabled)
        assertTrue(store.delete(filmdozu.sourceId).isSuccess)
        assertEquals(1, SiteSourceStore(prefs).read().size)
    }

    @Test fun contentCategoriesSurviveRestart() {
        val prefs = context.getSharedPreferences("site_categories_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = SiteSourceStore(prefs)
        val site = SiteSourceFactory.fromUrl("https://filmdozu.com").getOrThrow().copy(
            contentCategories = setOf(
                com.beswatch.app.data.catalog.ContentCategory.MOVIE,
                com.beswatch.app.data.catalog.ContentCategory.TV_SERIES,
            ),
        )
        assertTrue(store.upsert(site).isSuccess)
        assertEquals(
            setOf(
                com.beswatch.app.data.catalog.ContentCategory.MOVIE,
                com.beswatch.app.data.catalog.ContentCategory.TV_SERIES,
            ),
            SiteSourceStore(prefs).read().single().contentCategories,
        )
    }

    @Test fun changingSiteAddressIsAtomicEvenAtTheSavedSiteLimit() {
        val prefs = context.getSharedPreferences("site_address_edit_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = SiteSourceStore(prefs)
        val saved = (1..10).map { index ->
            SiteSourceFactory.fromUrl("https://source$index.example").getOrThrow()
        }
        saved.forEach { store.upsert(it).getOrThrow() }
        val replacement = SiteSourceFactory.fromUrl("https://replacement.example").getOrThrow()
        assertTrue(store.upsert(replacement).isFailure)
        assertTrue(store.upsert(replacement.copy(allowedHosts = emptySet()), replacingId = saved.first().sourceId).isFailure)
        assertEquals(saved, store.read())
        assertTrue(store.upsert(replacement, replacingId = saved.first().sourceId).isSuccess)
        assertEquals(saved.drop(1) + replacement, SiteSourceStore(prefs).read())
    }

    @Test fun strategiesRequireAProviderProfileAndDirectMediaForMedia3() {
        assertEquals(PlaybackStrategy.WEBVIEW_EMBED, PlaybackStrategies.choose(WebProviders.FULLHD))
        assertEquals(PlaybackStrategy.WEBVIEW_EMBED, PlaybackStrategies.choose(WebProviders.FILMDOZU))
        assertEquals(
            PlaybackStrategy.WEBVIEW_EMBED,
            PlaybackStrategies.choose(WebProviders.FULLHD, directMediaAvailable = true),
        )
    }
}
