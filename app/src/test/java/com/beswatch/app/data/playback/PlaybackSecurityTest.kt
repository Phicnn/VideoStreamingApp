package com.beswatch.app.data.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSecurityTest {
    private val hosts = setOf("media.fixture.test", "cdn.fixture.test")
    private val base = "https://media.fixture.test/movie/master.m3u8"

    private fun master(segment: String = "https://media.fixture.test/movie/seg1.ts") =
        """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=800000
        $segment
        """.trimIndent()

    @Test fun httpsMasterAndAes128KeyOnAllowedHostsAreAccepted() {
        val result = HlsManifestPolicy.validate(
            """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-KEY:METHOD=AES-128,URI="https://cdn.fixture.test/key.bin"
            #EXTINF:4,
            https://cdn.fixture.test/seg1.ts
            """.trimIndent(),
            base,
            hosts,
        )
        assertNotNull(result)
        assertEquals(HlsManifestPolicy.Encryption.AES_128, result!!.encryption)
        assertTrue(result.references.contains("https://cdn.fixture.test/seg1.ts"))
        assertTrue(result.references.contains("https://cdn.fixture.test/key.bin"))
    }

    @Test fun httpPrivateAndUnlistedReferencesAreRejected() {
        assertNull(HlsManifestPolicy.validate(master("http://media.fixture.test/seg1.ts"), base, hosts))
        assertNull(HlsManifestPolicy.validate(master("https://127.0.0.1/seg1.ts"), base, hosts))
        assertNull(HlsManifestPolicy.validate(master("https://evil.fixture.test/seg1.ts"), base, hosts))
    }

    @Test fun drmAndUnknownEncryptionAreRejected() {
        val template = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-KEY:METHOD=%s,URI="https://cdn.fixture.test/key"
            #EXTINF:4,
            https://media.fixture.test/seg1.ts
        """.trimIndent()
        assertNull(HlsManifestPolicy.validate(template.format("SAMPLE-AES"), base, hosts))
        assertNull(HlsManifestPolicy.validate(template.format("SAMPLE-AES-CTR"), base, hosts))
        assertNull(HlsManifestPolicy.validate(template.format("UNKNOWN"), base, hosts))
        assertTrue(HlsManifestPolicy.drmProtected(template.format("SAMPLE-AES")))
        assertFalse(HlsManifestPolicy.drmProtected(template.format("AES-128")))
    }

    @Test fun missingKeyUriAndRemoteKeyAreRejected() {
        val noKey = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-KEY:METHOD=AES-128
            #EXTINF:4,
            https://media.fixture.test/seg1.ts
        """.trimIndent()
        assertNull(HlsManifestPolicy.validate(noKey, base, hosts))
        val remoteKey = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-KEY:METHOD=AES-128,URI="https://evil.fixture.test/key"
            #EXTINF:4,
            https://media.fixture.test/seg1.ts
        """.trimIndent()
        assertNull(HlsManifestPolicy.validate(remoteKey, base, hosts))
    }

    @Test fun urlPolicyRejectsHttpPrivateAndUnlistedHosts() {
        val policy = PlaybackUrlPolicy(hosts) { listOf("93.184.216.34") }
        assertTrue(policy.shapeAllowed("https://media.fixture.test/movie.m3u8"))
        assertFalse(policy.shapeAllowed("http://media.fixture.test/movie.m3u8"))
        assertFalse(policy.shapeAllowed("https://127.0.0.1/movie.m3u8"))
        assertFalse(policy.shapeAllowed("https://evil.fixture.test/movie.m3u8"))
        val private = PlaybackUrlPolicy(hosts) { listOf("10.0.0.7") }
        assertFalse(private.networkAllowed("https://media.fixture.test/movie.m3u8"))
    }
}
