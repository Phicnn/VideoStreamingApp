package com.beswatch.app.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WebSourceSupportTest {
    @Test fun savingAcceptsOnlyValidHttpsWithoutCredentials() {
        assertNotNull(WebSourcePolicy.validHttpsUrl("https://example.org/film/one"))
        assertNull(WebSourcePolicy.validHttpsUrl("http://example.org/film/one"))
        assertNull(WebSourcePolicy.validHttpsUrl("https://user:secret@example.org/film"))
        assertNull(WebSourcePolicy.validHttpsUrl("https:///missing-host"))
    }

    @Test fun schemeLessHostsGainHttpsWhileExplicitAndInvalidInputStayUnchanged() {
        assertEquals("https://ornek.com", WebSourcePolicy.normalizeUserUrl("ornek.com"))
        assertEquals("https://ornek.com", WebSourcePolicy.normalizeUserUrl("  ornek.com  "))
        assertEquals("https://www.diziyou.one/path", WebSourcePolicy.normalizeUserUrl("www.diziyou.one/path"))
        assertEquals("https://ornek.com:8443/film", WebSourcePolicy.normalizeUserUrl("ornek.com:8443/film"))
        assertNotNull(WebSourcePolicy.validHttpsUrl(WebSourcePolicy.normalizeUserUrl("ornek.com")))

        assertEquals("https://example.org/film/one", WebSourcePolicy.normalizeUserUrl("https://example.org/film/one"))
        assertEquals("http://example.org/film/one", WebSourcePolicy.normalizeUserUrl("http://example.org/film/one"))
        assertNull(WebSourcePolicy.validHttpsUrl(WebSourcePolicy.normalizeUserUrl("http://example.org/film/one")))
        assertEquals("ftp://example.org/film", WebSourcePolicy.normalizeUserUrl("ftp://example.org/film"))
        assertNull(WebSourcePolicy.validHttpsUrl(WebSourcePolicy.normalizeUserUrl("ftp://example.org/film")))

        assertEquals("invalid", WebSourcePolicy.normalizeUserUrl("invalid"))
        assertEquals("invalid/path", WebSourcePolicy.normalizeUserUrl("invalid/path"))
        assertEquals("example org", WebSourcePolicy.normalizeUserUrl("example org"))
        assertEquals("", WebSourcePolicy.normalizeUserUrl("   "))
        assertNull(WebSourcePolicy.validHttpsUrl(WebSourcePolicy.normalizeUserUrl("invalid")))
    }

    @Test fun automaticWorkRejectsPrivateAndInsecureHosts() {
        assertFalse(WebSourcePolicy.automaticHostAllowed("http://example.org/movie"))
        assertFalse(WebSourcePolicy.automaticHostAllowed("https://127.0.0.1/movie"))
        assertFalse(WebSourcePolicy.automaticHostAllowed("https://10.0.0.5/movie"))
        assertFalse(WebSourcePolicy.automaticHostAllowed("https://192.168.1.4/movie"))
        assertFalse(WebSourcePolicy.automaticHostAllowed("https://172.20.0.1/movie"))
        assertFalse(WebSourcePolicy.automaticHostAllowed("https://[::1]/movie"))
        assertFalse(WebSourcePolicy.automaticHostAllowed("https://printer.local/movie"))
        assertFalse(WebSourcePolicy.automaticHostAllowed("https://user:secret@example.org/movie"))
        assertEquals(true, WebSourcePolicy.automaticHostAllowed("https://example.org/movie"))
    }

    @Test fun adapterlessWebSupportMakesNoPlaybackOrAutoSearchClaim() {
        val support = WebSourceSupport.adapterless()
        assertNull(support.adapterId)
        assertEquals(WebAutoSearch.UNSUPPORTED, support.autoSearch)
        assertEquals(WebReachability.UNKNOWN, support.reachability)
        assertEquals(WebPermission.UNKNOWN, support.permission)
        assertEquals(WebPlaybackCapability.UNVERIFIED, support.playback)
        assertFalse(support.canAutoSearch)
    }
}
