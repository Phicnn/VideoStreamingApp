package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** C-level bounded/streaming contract, not a socket or TLS claim. */
class ScopedBoundedTransportTest {
    private val start = "https://media.fixture.test/media.mp4"
    private lateinit var lease: ScopedAuthorityLease
    private var current = true
    private val requests = mutableListOf<Connection>()
    private var resolutions = 0
    private var legacy = 0
    private var response: (URL) -> Connection = { Connection(it) }

    @Before fun setup() {
        PlaybackHostRegistry.clear()
        current = true
        lease = ScopedAuthorityLease("bounded-lease", "bounded-nonce",
            AnimeEpisodeIdentity("https://provider.fixture.test", "anime", "meta", "video"),
            "revision", "digest", "https://provider.fixture.test", setOf("media.fixture.test"),
            setOf("redirect.fixture.test"), expiresAtMillis = System.currentTimeMillis() + 60_000)
        assertTrue(PlaybackHostRegistry.registerScope(lease))
    }
    @After fun cleanup() = PlaybackHostRegistry.clear()

    private fun scope() = requireNotNull(ScopedTransportPolicy.createForAuthority(
        lease, start, ScopedRequestRole.MEDIA, System::currentTimeMillis,
    ) { current })

    private suspend fun fetch(limit: Long? = 8, range: Boolean = false): BoundedPlaybackTransport.Result {
        val transport = BoundedPlaybackTransport({ resolutions++; listOf("93.184.216.34") }) {
            legacy++
            error("No scoped-to-legacy fallback")
        }
        transport.scopedConnections = { scope, target, role, resolve ->
            assertTrue(scope.allows(target, role))
            ScopedPlaybackDns(URI(target).host, resolve)
            response(URL(target)).also(requests::add)
        }
        return transport.fetch(PlaybackUrlPolicy(lease.allHosts()) { error("No second DNS resolution") },
            start, mapOf("Authorization" to "synthetic-bounded-secret"), "application/json",
            connectTimeoutMillis = 1234, readTimeoutMillis = 2345, maxBodyBytes = limit,
            byteRange = range, scope = scope())
    }

    @Test fun declaredOversizeMetadataRejectedBeforeBodyRead() = runBlocking {
        response = { Connection(it, body = ByteArray(9), declaredLength = 9) }
        assertEquals(BoundedPlaybackTransport.Failure.RESPONSE, fetch().failure)
        assertEquals(0, requests.single().streams)
        assertTrue(requests.single().disconnected)
    }

    @Test fun unknownLengthMetadataCannotExceedCap() = runBlocking {
        response = { Connection(it, body = ByteArray(9), declaredLength = -1) }
        assertEquals(BoundedPlaybackTransport.Failure.RESPONSE, fetch().failure)
        assertEquals(1, requests.single().streams)
        assertTrue(requests.single().disconnected)
    }

    @Test fun exactMetadataBoundaryAndTimeoutsArePreserved() = runBlocking {
        response = { Connection(it, body = "12345678".toByteArray()) }
        val result = fetch()
        assertEquals("12345678", result.fetched!!.body)
        assertEquals(200, result.httpStatus)
        assertEquals(1234, requests.single().connectTimeout)
        assertEquals(2345, requests.single().readTimeout)
        assertEquals(1, resolutions)
        assertEquals(0, legacy)
        assertTrue(requests.single().disconnected)
    }

    @Test fun mediaPreflightDoesNotBufferOrApplyMetadataCap() = runBlocking {
        response = { Connection(it, declaredLength = 50_000_000) }
        assertNotNull(fetch(null, range = true).fetched)
        assertEquals("bytes=0-0", requests.single().sent["Range"])
        assertEquals(0, requests.single().streams)
    }

    @Test fun redirectRevalidatesAndResolvesExactlyOncePerHopAndStripsCredentials() = runBlocking {
        response = { Connection(it, status = if (requests.isEmpty()) 302 else 200,
            location = "https://redirect.fixture.test/result") }
        assertNotNull(fetch().fetched)
        assertEquals(2, requests.size)
        assertEquals(2, resolutions)
        assertEquals(0, legacy)
        assertEquals("synthetic-bounded-secret", requests.first().sent["Authorization"])
        assertNull(requests.last().sent["Authorization"])
        assertTrue(requests.all { it.disconnected })
    }

    /** Legacy (unscoped) fetch: one configured hop, then a successful target. */
    private suspend fun legacyFetch(
        from: String,
        location: String,
        headers: Map<String, String> = mapOf(
            "Authorization" to "synthetic-legacy-secret",
            "Cookie" to "synthetic-legacy-cookie",
            "Proxy-Authorization" to "synthetic-legacy-proxy",
        ),
        allowedHosts: Set<String> = setOf("media.fixture.test", "cdn.fixture.test"),
    ): Pair<BoundedPlaybackTransport.Result, List<Connection>> {
        val requests = mutableListOf<Connection>()
        val transport = BoundedPlaybackTransport({ listOf("93.184.216.34") }) { url ->
            val first = requests.isEmpty()
            Connection(url, status = if (first) 302 else 200, location = if (first) location else null)
                .also(requests::add)
        }
        val result = transport.fetch(
            PlaybackUrlPolicy(allowedHosts) { listOf("93.184.216.34") }, from, headers, "video/*",
        )
        return result to requests
    }

    @Test fun legacyNonDefaultPortCrossHostRedirectStripsCredentials() = runBlocking {
        val (result, requests) = legacyFetch(
            "https://media.fixture.test:8443/media.mp4", "https://cdn.fixture.test:8443/result",
        )
        assertNotNull(result.fetched)
        assertEquals(2, requests.size)
        assertEquals("synthetic-legacy-secret", requests.first().sent["Authorization"])
        for (name in listOf("Authorization", "Cookie", "Proxy-Authorization")) {
            assertNull("$name must not survive a legacy cross-host redirect on a non-default port",
                requests.last().sent[name])
        }
    }

    @Test fun legacyFragmentCrossHostRedirectStripsCredentials() = runBlocking {
        val (result, requests) = legacyFetch(
            "https://media.fixture.test/media.mp4#synthetic-fragment",
            "https://cdn.fixture.test/result#synthetic-fragment",
        )
        assertNotNull(result.fetched)
        assertEquals(2, requests.size)
        assertEquals("synthetic-legacy-secret", requests.first().sent["Authorization"])
        for (name in listOf("Authorization", "Cookie", "Proxy-Authorization")) {
            assertNull("$name must not survive a legacy cross-host redirect with fragments",
                requests.last().sent[name])
        }
    }

    @Test fun legacyUppercaseTrailingDotCrossHostRedirectStripsCredentials() = runBlocking {
        val (result, requests) = legacyFetch(
            "https://MEDIA.FIXTURE.TEST./media.mp4", "https://CDN.FIXTURE.TEST./result",
            allowedHosts = setOf("media.fixture.test.", "cdn.fixture.test."),
        )
        assertNotNull(result.fetched)
        assertEquals(2, requests.size)
        assertEquals("synthetic-legacy-secret", requests.first().sent["Authorization"])
        for (name in listOf("Authorization", "Cookie", "Proxy-Authorization")) {
            assertNull("$name must not survive a legacy cross-host redirect with uppercase/trailing-dot hosts",
                requests.last().sent[name])
        }
    }

    @Test fun legacySameOriginRedirectWithPortKeepsCredentials() = runBlocking {
        val (result, requests) = legacyFetch(
            "https://media.fixture.test:8443/media.mp4", "https://MEDIA.FIXTURE.TEST:8443/result",
        )
        assertNotNull(result.fetched)
        assertEquals(2, requests.size)
        assertEquals("synthetic-legacy-secret", requests.last().sent["Authorization"])
        assertEquals("synthetic-legacy-cookie", requests.last().sent["Cookie"])
        assertEquals("synthetic-legacy-proxy", requests.last().sent["Proxy-Authorization"])
    }

    @Test fun sourceRevisionDriftBeforeResponsePublicationRejectsWithoutFallback() = runBlocking {
        response = { Connection(it, responding = { current = false }) }
        val result = fetch()
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, result.failure)
        assertNull(result.fetched)
        assertEquals(0, legacy)
        assertTrue(requests.single().disconnected)
    }

    @Test fun sourceRevisionDriftBeforeRequestStartRejectsBeforeDns() = runBlocking {
        val scope = scope()
        current = false
        assertFalse(scope.live())
        val transport = BoundedPlaybackTransport({ resolutions++; listOf("93.184.216.34") }) {
            legacy++; error("No fallback")
        }
        val result = transport.fetch(PlaybackUrlPolicy(lease.mediaHosts), start, emptyMap(), "video/*", scope = scope)
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, result.failure)
        assertEquals(0, resolutions)
        assertEquals(0, legacy)
    }

    @Test fun httpFailureRetainsStatusAndDoesNotPublishBody() = runBlocking {
        response = { Connection(it, status = 403) }
        val result = fetch()
        assertEquals(403, result.httpStatus)
        assertEquals(BoundedPlaybackTransport.Failure.HTTP, result.failure)
        assertEquals(0, requests.single().streams)
        assertTrue(requests.single().disconnected)
    }

    private class Connection(
        url: URL, private val body: ByteArray = "{}".toByteArray(),
        private val status: Int = 200, private val declaredLength: Long = body.size.toLong(),
        private val location: String? = null, private val responding: () -> Unit = {},
    ) : HttpURLConnection(url) {
        var streams = 0
        var disconnected = false
        val sent = linkedMapOf<String, String>()
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun setRequestProperty(name: String, value: String) { sent[name] = value }
        override fun getResponseCode(): Int { responding(); return status }
        override fun getContentLengthLong() = declaredLength
        override fun getContentType() = "application/json"
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getInputStream() = ByteArrayInputStream(body).also { streams++ }
    }
}
