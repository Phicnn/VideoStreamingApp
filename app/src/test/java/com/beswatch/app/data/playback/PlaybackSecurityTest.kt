package com.beswatch.app.data.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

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

    private class RecordingConnection(
        url: URL,
        private val status: Int = 200,
        private val content: String = "",
        private val mime: String = "video/mp4",
        private val redirect: String? = null,
        private val requiredHeader: String? = null,
        private val requiredValue: String? = null,
    ) : HttpURLConnection(url) {
        val headers = linkedMapOf<String, String>()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun setRequestProperty(key: String?, value: String?) {
            if (key != null && value != null) headers[key] = value
        }
        fun header(key: String): String? = headers.entries
            .firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
        override fun getResponseCode(): Int {
            val required = requiredHeader
            if (required != null && header(required) != requiredValue) return 401
            return status
        }
        override fun getContentType(): String = mime
        override fun getInputStream() = ByteArrayInputStream(content.toByteArray())
        override fun getContentLengthLong(): Long = content.toByteArray().size.toLong()
        override fun getHeaderField(name: String?): String? =
            if (name.equals("Location", ignoreCase = true)) redirect else null
    }

    private fun playback(uri: String, mime: String, headers: Map<String, String>) = ResolvedPlayback(
        uri = uri,
        mimeType = mime,
        candidateId = "fixture",
        allowedHosts = hosts,
        headers = headers,
    )

    @Test fun headerRequiredMp4IsRejectedWithoutHeaderAndAcceptedWithResolvedHeader() = runBlocking {
        val requests = mutableListOf<RecordingConnection>()
        val client = ResolvedStreamVerifier(
            resolve = { listOf("93.184.216.34") },
            openConnection = { url ->
                RecordingConnection(url, requiredHeader = "Authorization", requiredValue = "fixture-auth")
                    .also(requests::add)
            },
        )
        val target = playback("https://media.fixture.test/movie.mp4", "video/mp4",
            mapOf("Authorization" to "fixture-auth"))

        assertEquals(PlaybackState.AUTH_REQUIRED, client.verify(target.copy(headers = emptyMap())))
        assertEquals(PlaybackState.STREAM_VERIFIED, client.verify(target))
        assertEquals("fixture-auth", requests.last().header("Authorization"))
    }

    @Test fun hlsPreflightUsesTheSameResolvedHeaderSet() = runBlocking {
        val manifest = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n" +
            "#EXTINF:4,\nhttps://media.fixture.test/seg1.ts\n"
        val requests = mutableListOf<RecordingConnection>()
        val client = ResolvedStreamVerifier(
            resolve = { listOf("93.184.216.34") },
            openConnection = { url ->
                RecordingConnection(url, content = manifest, mime = "application/vnd.apple.mpegurl",
                    requiredHeader = "Referer", requiredValue = "https://app.fixture.test").also(requests::add)
            },
        )
        val target = playback("https://media.fixture.test/master.m3u8", "application/x-mpegURL",
            mapOf("Referer" to "https://app.fixture.test"))

        assertEquals(PlaybackState.AUTH_REQUIRED, client.verify(target.copy(headers = emptyMap())))
        assertEquals(PlaybackState.STREAM_VERIFIED, client.verify(target))
        assertEquals("https://app.fixture.test", requests.last().header("Referer"))
    }

    @Test fun crossHostRedirectStripsSensitiveRequestHeaders() = runBlocking {
        val requests = mutableListOf<RecordingConnection>()
        val client = ResolvedStreamVerifier(
            resolve = { listOf("93.184.216.34") },
            openConnection = { url ->
                if (requests.isEmpty()) RecordingConnection(url, status = 302,
                    redirect = "https://cdn.fixture.test/redirect.mp4").also(requests::add)
                else RecordingConnection(url).also(requests::add)
            },
        )
        val target = playback("https://media.fixture.test/start.mp4", "video/mp4", mapOf(
            "Authorization" to "fixture-auth",
            "cookie" to "fixture-cookie",
            "Proxy-Authorization" to "fixture-proxy",
        ))

        assertEquals(PlaybackState.STREAM_VERIFIED, client.verify(target))
        assertEquals(2, requests.size)
        assertEquals("fixture-auth", requests.first().header("Authorization"))
        for (key in listOf("Authorization", "cookie", "Proxy-Authorization")) {
            assertNull("Sensitive header must not cross hosts", requests.last().header(key))
        }
    }

    @Test fun providerUserAgentOverridesTheGenericPreflightDefault() = runBlocking {
        val requests = mutableListOf<RecordingConnection>()
        val client = ResolvedStreamVerifier(
            resolve = { listOf("93.184.216.34") },
            openConnection = { url ->
                RecordingConnection(url, requiredHeader = "User-Agent", requiredValue = "fixture-ua")
                    .also(requests::add)
            },
        )
        val target = playback("https://media.fixture.test/movie.mp4", "video/mp4",
            mapOf("User-Agent" to "fixture-ua"))

        assertEquals(PlaybackState.AUTH_REQUIRED, client.verify(target.copy(headers = emptyMap())))
        assertEquals(PlaybackState.STREAM_VERIFIED, client.verify(target))
        assertEquals("fixture-ua", requests.last().header("User-Agent"))
    }
}
