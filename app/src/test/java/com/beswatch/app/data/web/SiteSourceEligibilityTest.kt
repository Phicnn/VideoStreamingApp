package com.beswatch.app.data.web

import com.beswatch.app.data.catalog.ContentCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class SiteSourceEligibilityTest {
    private fun site(id: String, categories: Set<ContentCategory>, enabled: Boolean = true) = SiteSource(
        sourceId = id,
        providerId = id,
        siteName = id,
        baseUrl = "https://$id.example",
        enabled = enabled,
        discoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
        playerCapabilities = setOf(PlaybackStrategy.UNSUPPORTED),
        allowedHosts = setOf("$id.example"),
        lastCheckedAt = null,
        contentCategories = categories,
    )

    @Test fun movieSearchUsesOnlyEnabledMovieSources() {
        val sites = listOf(
            site("a", setOf(ContentCategory.MOVIE)),
            site("b", setOf(ContentCategory.MOVIE, ContentCategory.TV_SERIES)),
            site("c", setOf(ContentCategory.TV_SERIES)),
            site("d", setOf(ContentCategory.VIDEO)),
            site("e", setOf(ContentCategory.MOVIE), enabled = false),
        )
        assertEquals(listOf("a", "b"), SiteSourceEligibility.forCategory(sites, ContentCategory.MOVIE).map { it.sourceId })
        assertEquals(listOf("b", "c"), SiteSourceEligibility.forCategory(sites, ContentCategory.TV_SERIES).map { it.sourceId })
        assertEquals(listOf("d"), SiteSourceEligibility.forCategory(sites, ContentCategory.VIDEO).map { it.sourceId })
    }
}
