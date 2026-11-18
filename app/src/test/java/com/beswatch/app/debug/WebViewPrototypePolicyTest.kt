package com.beswatch.app.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewPrototypePolicyTest {
    @Test fun httpsAndPlainHttpPageUrlsAreAcceptedButTopLevelNavigationNeedsTheVerifiedHosts() {
        assertEquals(
            "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/",
            WebViewPrototypePolicy.valid("https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/"),
        )
        assertEquals("http://example.com/page", WebViewPrototypePolicy.valid("http://example.com/page"))
        assertTrue(WebViewPrototypePolicy.navigationAllowed(WebViewPrototypePolicy.DEFAULT_URL))
        assertFalse(WebViewPrototypePolicy.navigationAllowed("http://example.com/page"))
        assertFalse(WebViewPrototypePolicy.navigationAllowed("https://evil.example/page"))
        assertFalse(WebViewPrototypePolicy.navigationAllowed("https://rapidvid.org.evil.example/"))
    }

    @Test fun externalOrInsecureUrlsAreSanitizedBackToTheVerifiedFilmPage() {
        listOf(
            "http://example.com/page",
            "https://evil.example/page",
            "https://user:pass@www.fullhdfilmizlesene.now/film/",
        ).forEach { raw ->
            assertEquals(WebViewPrototypePolicy.DEFAULT_URL, WebViewPrototypePolicy.sanitize(raw))
        }
        assertEquals(
            "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/",
            WebViewPrototypePolicy.sanitize("https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/"),
        )
    }

    @Test fun fileJavascriptDataAndUserInfoUrlsAreRejected() {
        listOf(
            "file:///sdcard/secret.html",
            "javascript:alert(1)",
            "data:text/html,hello",
            "content://com.example/item",
            "https://user:pass@example.com/",
            "https:///missing-host",
        ).forEach { raw ->
            assertNull(raw, WebViewPrototypePolicy.valid(raw))
            assertFalse(WebViewPrototypePolicy.navigationAllowed(raw))
        }
    }

    @Test fun blankOrInvalidInputFallsBackWithoutChangingTheDefault() {
        assertEquals(WebViewPrototypePolicy.DEFAULT_URL, WebViewPrototypePolicy.sanitize(null))
        assertEquals(WebViewPrototypePolicy.DEFAULT_URL, WebViewPrototypePolicy.sanitize("javascript:alert(1)"))
        assertEquals(WebViewPrototypePolicy.DEFAULT_URL, WebViewPrototypePolicy.sanitize("  "))
        assertTrue(WebViewPrototypePolicy.navigationAllowed(WebViewPrototypePolicy.DEFAULT_URL))
    }
}
