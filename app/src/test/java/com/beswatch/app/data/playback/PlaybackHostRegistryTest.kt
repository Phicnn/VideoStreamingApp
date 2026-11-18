package com.beswatch.app.data.playback

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaybackHostRegistryTest {
    @Before fun reset() = PlaybackHostRegistry.clear()
    @After fun cleanup() = PlaybackHostRegistry.clear()

    @Test fun exactGrantedHostIsReturnedAndCaseIsNormalized() {
        assertTrue(PlaybackHostRegistry.register("resolver", setOf("Media.Example")))
        assertEquals(
            setOf("media.example"),
            PlaybackHostRegistry.authorizedHosts("resolver", setOf("MEDIA.EXAMPLE")),
        )
    }

    @Test fun aResolverCannotAddANewCdnHostAtRuntime() {
        PlaybackHostRegistry.register("resolver", setOf("media.example"))
        assertNull(
            PlaybackHostRegistry.authorizedHosts(
                "resolver",
                setOf("media.example", "new-cdn.example"),
            ),
        )
    }

    @Test fun unknownResolverAndEmptyRequestAreDenied() {
        assertNull(PlaybackHostRegistry.authorizedHosts("missing", setOf("media.example")))
        PlaybackHostRegistry.register("resolver", setOf("media.example"))
        assertNull(PlaybackHostRegistry.authorizedHosts("resolver", emptySet()))
    }

    @Test fun wildcardSchemeAndPathHostsAreRejectedAtRegistration() {
        assertFalse(PlaybackHostRegistry.register("resolver", setOf("*")))
        assertFalse(PlaybackHostRegistry.register("resolver", setOf("https://media.example")))
        assertFalse(PlaybackHostRegistry.register("resolver", setOf("media.example/path")))
        assertFalse(PlaybackHostRegistry.register("resolver", emptySet()))
    }

    @Test fun clearRemovesEveryGrant() {
        PlaybackHostRegistry.register("resolver", setOf("media.example"))
        PlaybackHostRegistry.clear()
        assertNull(PlaybackHostRegistry.authorizedHosts("resolver", setOf("media.example")))
    }
}
