package com.beswatch.app.ui

import com.beswatch.app.data.catalog.ContentCategory
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.RegisteredSource
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.web.SiteSourceFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyWebSourceDeduplicatorTest {
    private fun legacy(
        url: String,
        name: String = "Legacy",
        enabled: Boolean = true,
        categories: Set<ContentCategory> = setOf(ContentCategory.TV_SERIES),
    ): RegisteredSource {
        val source = requireNotNull(HomeSources.fromUrl(url))
        return RegisteredSource(
            source = source,
            enabled = enabled,
            count = null,
            status = "WEB",
            web = WebSourceSupport.adapterless(),
            displayName = name,
            categories = categories,
        )
    }

    private fun site(url: String, enabled: Boolean = true, categories: Set<ContentCategory> = setOf(ContentCategory.MOVIE)) =
        SiteSourceFactory.fromUrl(url).getOrThrow().copy(enabled = enabled, contentCategories = categories)

    @Test fun legacyOnlyAndSiteOnlyRemainAvailable() {
        val onlyLegacy = listOf(legacy("https://legacy.example"))
        assertTrue(LegacyWebSourceDeduplicator.withoutSiteDuplicates(emptyList(), onlyLegacy).isNotEmpty())
        assertEquals(onlyLegacy, LegacyWebSourceDeduplicator.withoutSiteDuplicates(emptyList(), onlyLegacy))
        assertEquals(emptyList<RegisteredSource>(), LegacyWebSourceDeduplicator.withoutSiteDuplicates(
            listOf(site("https://only-site.example")), emptyList()))
    }

    @Test fun sameSiteAcrossStoresHidesOnlyTheLegacyRowRegardlessOfMetadata() {
        val current = site("https://www.fullhdfilmizlesene.now", enabled = false,
            categories = setOf(ContentCategory.MOVIE))
        val old = legacy("https://fullhdfilmizlesene.now", name = "Eski Site", enabled = true,
            categories = setOf(ContentCategory.TV_SERIES, ContentCategory.VIDEO))
        assertEquals(emptyList<RegisteredSource>(),
            LegacyWebSourceDeduplicator.withoutSiteDuplicates(listOf(current), listOf(old)))
    }

    @Test fun differentHostsAreNeverMerged() {
        val current = site("https://one.example")
        val other = legacy("https://two.example")
        assertEquals(listOf(other), LegacyWebSourceDeduplicator.withoutSiteDuplicates(listOf(current), listOf(other)))
    }

    @Test fun sameHostWithMeaningfulPathOrQueryIsNotMerged() {
        val current = site("https://example.com")
        val path = legacy("https://example.com/one")
        val query = legacy("https://example.com/?one=1")
        assertEquals(listOf(path, query),
            LegacyWebSourceDeduplicator.withoutSiteDuplicates(listOf(current), listOf(path, query)))
    }

    @Test fun trailingRootAndCaseAreEquivalentButWwwIsOnlyMergedWhenTheSiteAllowsIt() {
        val current = site("https://example.com")
        val root = legacy("https://EXAMPLE.com/")
        val www = legacy("https://www.example.com")
        assertEquals(listOf(www),
            LegacyWebSourceDeduplicator.withoutSiteDuplicates(listOf(current), listOf(root, www)))
    }

    @Test fun differentProviderIdsDoNotCreateAnExtraLegacyIdentity() {
        val first = site("https://example.com").copy(sourceId = "site-a", providerId = "provider-a")
        val second = site("https://example.com").copy(sourceId = "site-b", providerId = "provider-b")
        val old = legacy("https://example.com")
        assertEquals(emptyList<RegisteredSource>(),
            LegacyWebSourceDeduplicator.withoutSiteDuplicates(listOf(first, second), listOf(old)))
        assertEquals(HomeProvider.WEB, old.source.provider)
    }
}
