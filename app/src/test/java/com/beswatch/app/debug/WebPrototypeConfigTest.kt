package com.beswatch.app.debug

import com.beswatch.app.data.web.WebPageCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebPrototypeConfigTest {
    @Test fun debugOverlayContainsOnlyTheVerifiedInterstellarEntry() {
        val resources = RuntimeEnvironment.getApplication().resources
        val pages = WebPageCatalog.fromResources(resources)
        assertEquals(1, pages.size)
        val page = pages.single()
        assertEquals(157336, page.tmdbId)
        assertEquals("Yıldızlararası", page.title)
        assertEquals("2014", page.year)
        assertEquals(
            "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/",
            page.pageUrl,
        )
    }

    @Test fun configuredPageIsAcceptedByTheWebViewNavigationPolicy() {
        val page = WebPageCatalog.fromResources(RuntimeEnvironment.getApplication().resources).single()
        assertTrue(WebViewPrototypePolicy.navigationAllowed(page.pageUrl))
    }
}
