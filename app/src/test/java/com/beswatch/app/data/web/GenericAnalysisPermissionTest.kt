package com.beswatch.app.data.web

import com.beswatch.app.BuildConfig
import com.beswatch.app.data.catalog.ContentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * POC-02B.1: the controlled generic analysis host comes from a variant buildConfigField. Debug
 * provides the exact IANA documentation host; release provides null and resolves to Disabled.
 */
class GenericAnalysisPermissionTest {

    private fun customSite(host: String) = SiteSource(
        sourceId = "site-$host",
        providerId = "custom:$host",
        siteName = host,
        baseUrl = "https://$host/",
        enabled = true,
        discoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
        playerCapabilities = setOf(PlaybackStrategy.UNSUPPORTED),
        allowedHosts = setOf(host),
        lastCheckedAt = null,
        contentCategories = setOf(ContentCategory.MOVIE),
    )

    @Test fun controlledHostPermissionFollowsTheVariantBuildConfig() {
        val host = BuildConfig.GENERIC_ANALYSIS_DEBUG_HOST
        val permission = GenericAnalysisPermissions.active()
        if (BuildConfig.DEBUG) {
            assertEquals("example.com", host)
            assertTrue(permission.isPermitted(customSite("example.com")))
        } else {
            assertNull("release must not carry a controlled host", host)
            assertFalse(permission.isPermitted(customSite("example.com")))
        }
    }

    @Test fun debugBuildPermitsOnlyTheExactControlledDocumentationHost() {
        val debug = GenericAnalysisPermissions.active(debugHost = "example.com", debugBuild = true)
        assertTrue(debug.isPermitted(customSite("example.com")))
        assertFalse("no wildcard/other host", debug.isPermitted(customSite("evil.example")))
        assertFalse("exact host only", debug.isPermitted(customSite("www.example.com")))
        assertFalse("no YTS or arbitrary host", debug.isPermitted(customSite("en.yts-official.com")))
    }

    @Test fun releaseBuildDisablesTheControlledHostAndKnownProvidersNeverUseTheGenericPath() {
        val release = GenericAnalysisPermissions.active(debugHost = "example.com", debugBuild = false)
        assertFalse(release.isPermitted(customSite("example.com")))

        val fullhd = SiteSourceFactory.fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        assertFalse(
            GenericAnalysisPermissions.active(debugHost = "example.com", debugBuild = true)
                .isPermitted(fullhd),
        )
    }
}
