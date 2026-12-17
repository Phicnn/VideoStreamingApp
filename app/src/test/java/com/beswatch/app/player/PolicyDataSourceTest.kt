package com.beswatch.app.player

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.net.URLStreamHandlerFactory
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.ScopedAuthorityLease
import com.beswatch.app.data.playback.ScopedTransportPolicy
import com.beswatch.app.data.playback.ScopedRequestRole
import com.beswatch.app.data.playback.fixtureScopedConnections
import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import javax.net.ssl.HttpsURLConnection
import java.security.cert.Certificate

@UnstableApi
@RunWith(RobolectricTestRunner::class)
class PolicyDataSourceTest {
    private val hosts = setOf("media.fixture.test", "cdn.fixture.test", "edge.fixture.test")
    private val start = "https://media.fixture.test/start.mp4"

    private fun fixtureFactory(
        hosts: Set<String>, headers: Map<String, String>, resolve: (String) -> List<String>,
        scope: ScopedTransportPolicy,
    ) = PolicyDataSourceFactory(hosts, headers, resolve, scope).also {
        it.scopedConnections = fixtureScopedConnections { url ->
            responder?.invoke(url) ?: throw IOException("Fixture not configured")
        }
    }

    companion object {
        private var responder: ((URL) -> HttpURLConnection)? = null
        private var originalFactory: URLStreamHandlerFactory? = null
        private var originalHttpsHandler: URLStreamHandler? = null
        private var originalHttpHandler: URLStreamHandler? = null

        // Test transport only. The real PolicyDataSource.open() still performs every policy,
        // connection, redirect, read and close operation; no real network is permitted.
        @Suppress("UNCHECKED_CAST")
        private fun handlers(): MutableMap<String, URLStreamHandler> {
            val field = URL::class.java.getDeclaredField("handlers")
            field.isAccessible = true
            return field.get(null) as MutableMap<String, URLStreamHandler>
        }

        @JvmStatic @BeforeClass
        fun installIsolatedTransport() {
            synchronized(URL::class.java) {
                val factoryField = URL::class.java.getDeclaredField("factory")
                factoryField.isAccessible = true
                originalFactory = factoryField.get(null) as? URLStreamHandlerFactory
                val handlers = handlers()
                originalHttpsHandler = handlers["https"]
                originalHttpHandler = handlers["http"]
                factoryField.set(null, URLStreamHandlerFactory { protocol ->
                    if (protocol != "https" && protocol != "http") originalFactory?.createURLStreamHandler(protocol)
                    else object : URLStreamHandler() {
                        override fun openConnection(url: URL): URLConnection =
                            responder?.invoke(url) ?: throw IOException("Network disabled in isolated fixture")
                    }
                })
                handlers.remove("https")
                handlers.remove("http")
            }
        }

        @JvmStatic @AfterClass
        fun restoreTransport() {
            synchronized(URL::class.java) {
                val factoryField = URL::class.java.getDeclaredField("factory")
                factoryField.isAccessible = true
                factoryField.set(null, originalFactory)
                val handlers = handlers()
                originalHttpsHandler?.let { handlers["https"] = it } ?: handlers.remove("https")
                originalHttpHandler?.let { handlers["http"] = it } ?: handlers.remove("http")
            }
        }
    }

    private class RecordingConnection(
        url: URL,
        private val status: Int = 200,
        private val location: String? = null,
        private val body: ByteArray = byteArrayOf(1, 2, 3),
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
        fun headerKeySet(): Set<String> = headers.keys
        override fun getResponseCode(): Int = status
        override fun getHeaderField(name: String?): String? =
            if (name.equals("Location", ignoreCase = true)) location else null
        override fun getInputStream() = ByteArrayInputStream(body)
        override fun getContentLengthLong(): Long = body.size.toLong()
    }

    private fun runRequests(
        headers: Map<String, String>,
        startUrl: String = start,
        routes: (URL, Int) -> RecordingConnection,
        resolve: (String) -> List<String> = { listOf("93.184.216.34") },
        allowedHosts: Set<String> = hosts,
    ): List<RecordingConnection> {
        val requests = mutableListOf<RecordingConnection>()
        responder = { url ->
            val connection = routes(url, requests.size)
            requests += connection
            connection
        }
        try {
            val dataSource = PolicyDataSourceFactory(allowedHosts, headers, resolve).createDataSource()
            // This is the real factory -> private PolicyDataSource -> open/read/close path.
            dataSource.open(DataSpec.Builder().setUri(startUrl).build())
            val buffer = ByteArray(16)
            assertEquals(3, dataSource.read(buffer, 0, buffer.size))
            dataSource.close()
        } finally {
            responder = null
        }
        return requests
    }

    private fun redirectThenSuccess(destination: String) = { url: URL, _: Int ->
        if (url.toString() == start) RecordingConnection(url, 302, destination)
        else RecordingConnection(url)
    }

    @Test fun test01CrossHostStripsEverySensitiveHeaderCaseVariation() {
        val headers = linkedMapOf(
            "Authorization" to "fixture-auth-1",
            "authorization" to "fixture-auth-2",
            "AUTHORIZATION" to "fixture-auth-3",
            "Cookie" to "fixture-cookie-1",
            "cookie" to "fixture-cookie-2",
            "COOKIE" to "fixture-cookie-3",
            "Proxy-Authorization" to "fixture-proxy-1",
            "proxy-authorization" to "fixture-proxy-2",
            "PROXY-AUTHORIZATION" to "fixture-proxy-3",
            "User-Agent" to "fixture-ua",
        )
        val requests = runRequests(headers, routes = redirectThenSuccess("https://cdn.fixture.test/movie.mp4"))
        assertEquals(2, requests.size)
        assertEquals(headers.keys + setOf("Accept-Encoding"), requests.first().headerKeySet())
        assertEquals("identity", requests.first().header("Accept-Encoding"))
        val stripped = headers.keys.filter { it.equals("User-Agent", true).not() }
        for (name in stripped) {
            assertNull("Cross-host connection must not contain $name", requests.last().headers[name])
        }
        assertEquals("fixture-ua", requests.last().header("User-Agent"))
    }

    @Test fun test02FirstAuthorizedConnectionSendsRequiredHeaders() {
        val requests = runRequests(mapOf("Authorization" to "fixture-auth", "Referer" to "https://app.fixture.test/player"),
            routes = { url, _ -> RecordingConnection(url) })
        assertEquals(1, requests.size)
        assertEquals("fixture-auth", requests.single().header("Authorization"))
        assertEquals("https://app.fixture.test/player", requests.single().header("Referer"))
    }

    @Test fun test03SameHostRedirectKeepsSensitiveHeaders() {
        val requests = runRequests(mapOf("Authorization" to "fixture-auth", "Cookie" to "fixture-cookie"),
            routes = redirectThenSuccess("https://media.fixture.test/next.mp4"))
        assertEquals(2, requests.size)
        assertEquals("fixture-auth", requests.last().header("Authorization"))
        assertEquals("fixture-cookie", requests.last().header("Cookie"))
        assertTrue(requests.last().url.toString().endsWith("/next.mp4"))
    }

    @Test fun test04CrossHostTargetConnectionHasNoSensitiveHeaders() {
        val requests = runRequests(mapOf(
            "Authorization" to "fixture-auth",
            "Cookie" to "fixture-cookie",
            "Proxy-Authorization" to "fixture-proxy",
        ), routes = redirectThenSuccess("https://cdn.fixture.test/target.mp4"))
        assertEquals("fixture-auth", requests.first().header("Authorization"))
        assertEquals("fixture-cookie", requests.first().header("Cookie"))
        assertEquals("fixture-proxy", requests.first().header("Proxy-Authorization"))
        for (name in listOf("authorization", "cookie", "proxy-authorization")) {
            assertNull(requests.last().header(name))
        }
    }

    @Test fun test05NonSensitiveProviderHeadersSurviveCrossHostRedirect() {
        val requests = runRequests(mapOf(
            "Authorization" to "fixture-auth",
            "User-Agent" to "fixture-ua",
            "Referer" to "https://app.fixture.test/player",
            "X-Provider-Mode" to "fixture-mode",
        ), routes = redirectThenSuccess("https://cdn.fixture.test/target.mp4"))
        assertEquals("fixture-ua", requests.last().header("User-Agent"))
        assertEquals("https://app.fixture.test/player", requests.last().header("Referer"))
        assertEquals("fixture-mode", requests.last().header("X-Provider-Mode"))
        assertNull(requests.last().header("Authorization"))
    }

    @Test fun test06SensitiveHeadersAreNotReintroducedAcrossMultipleRedirects() {
        val requests = runRequests(mapOf(
            "Authorization" to "fixture-auth",
            "Cookie" to "fixture-cookie",
            "Proxy-Authorization" to "fixture-proxy",
            "User-Agent" to "fixture-ua",
        ), routes = { url, index ->
            when (index) {
                0 -> RecordingConnection(url, 302, "https://cdn.fixture.test/first.mp4")
                1 -> RecordingConnection(url, 302, "/second.mp4")
                2 -> RecordingConnection(url, 302, "https://edge.fixture.test/final.mp4")
                else -> RecordingConnection(url)
            }
        })
        assertEquals(4, requests.size)
        assertEquals("fixture-auth", requests.first().header("Authorization"))
        requests.drop(1).forEach { request ->
            assertNull(request.header("Authorization"))
            assertNull(request.header("Cookie"))
            assertNull(request.header("Proxy-Authorization"))
            assertEquals("fixture-ua", request.header("User-Agent"))
        }
    }

    @Test fun test07SecurityPoliciesRemainClosed() {
        val denied = assertThrowsIOException {
            runRequests(mapOf("Authorization" to "fixture-auth"), "https://evil.fixture.test/start.mp4", routes = { url, _ -> RecordingConnection(url) })
        }
        assertTrue(denied.message.orEmpty().contains("policy"))

        val downgraded = assertThrowsIOException {
            runRequests(mapOf("Authorization" to "fixture-auth"), routes = redirectThenSuccess("http://media.fixture.test/downgrade.mp4"))
        }
        assertTrue(downgraded.message.orEmpty().contains("HTTPS downgrade"))

        val privateHost = assertThrowsIOException {
            runRequests(emptyMap(), resolve = { listOf("10.0.0.7") }, routes = { url, _ -> RecordingConnection(url) })
        }
        assertTrue(privateHost.message.orEmpty().contains("policy"))

        val chain = assertThrowsIOException {
            runRequests(emptyMap(), routes = { url, _ -> RecordingConnection(url, 302, "/next.mp4") })
        }
        assertTrue(chain.message.orEmpty().contains("Too many redirects"))
    }

    @Test fun test16LegacyCrossHostRedirectWithNonDefaultPortStripsSensitiveHeaders() {
        val from = "https://media.fixture.test:8443/start.mp4"
        val requests = runRequests(
            mapOf(
                "Authorization" to "synthetic-auth-16",
                "Cookie" to "synthetic-cookie-16",
                "Proxy-Authorization" to "synthetic-proxy-16",
                "User-Agent" to "fixture-ua",
            ),
            startUrl = from,
            routes = { url, index ->
                if (index == 0) RecordingConnection(url, 302, "https://cdn.fixture.test:8443/movie.mp4")
                else RecordingConnection(url)
            },
        )
        assertEquals(2, requests.size)
        assertEquals(from, requests.first().url.toString())
        assertEquals("synthetic-auth-16", requests.first().header("Authorization"))
        for (name in listOf("Authorization", "Cookie", "Proxy-Authorization")) {
            assertNull("$name must not survive a cross-host redirect with a non-default port",
                requests.last().header(name))
        }
        assertEquals("fixture-ua", requests.last().header("User-Agent"))
    }

    @Test fun test17LegacyCrossHostRedirectWithFragmentsStripsSensitiveHeaders() {
        val from = "$start#synthetic-fragment"
        val requests = runRequests(
            mapOf(
                "Authorization" to "synthetic-auth-17",
                "Cookie" to "synthetic-cookie-17",
                "Proxy-Authorization" to "synthetic-proxy-17",
                "User-Agent" to "fixture-ua",
            ),
            startUrl = from,
            routes = { url, index ->
                if (index == 0) RecordingConnection(url, 302, "https://cdn.fixture.test/movie.mp4#synthetic-fragment")
                else RecordingConnection(url)
            },
        )
        assertEquals(2, requests.size)
        assertEquals(from, requests.first().url.toString())
        assertEquals("synthetic-auth-17", requests.first().header("Authorization"))
        for (name in listOf("Authorization", "Cookie", "Proxy-Authorization")) {
            assertNull("$name must not survive a cross-host redirect with fragments",
                requests.last().header(name))
        }
        assertEquals("fixture-ua", requests.last().header("User-Agent"))
    }

    @Test fun test18LegacyCrossHostRedirectWithUppercaseTrailingDotHostsStripsSensitiveHeaders() {
        val from = "https://MEDIA.FIXTURE.TEST./start.mp4"
        val requests = runRequests(
            mapOf(
                "Authorization" to "synthetic-auth-18",
                "Cookie" to "synthetic-cookie-18",
                "Proxy-Authorization" to "synthetic-proxy-18",
                "User-Agent" to "fixture-ua",
            ),
            startUrl = from,
            allowedHosts = hosts + setOf("media.fixture.test.", "cdn.fixture.test."),
            routes = { url, index ->
                if (index == 0) RecordingConnection(url, 302, "https://CDN.FIXTURE.TEST./movie.mp4")
                else RecordingConnection(url)
            },
        )
        assertEquals(2, requests.size)
        assertEquals(from, requests.first().url.toString())
        assertEquals("synthetic-auth-18", requests.first().header("Authorization"))
        for (name in listOf("Authorization", "Cookie", "Proxy-Authorization")) {
            assertNull("$name must not survive a cross-host redirect with uppercase/trailing-dot hosts",
                requests.last().header(name))
        }
        assertEquals("fixture-ua", requests.last().header("User-Agent"))
    }

    @Test fun test19LegacySameOriginRedirectWithPortKeepsSensitiveHeaders() {
        val from = "https://media.fixture.test:8443/start.mp4"
        val requests = runRequests(
            mapOf("Authorization" to "synthetic-auth-19", "Cookie" to "synthetic-cookie-19"),
            startUrl = from,
            routes = { url, index ->
                if (index == 0) RecordingConnection(url, 302, "https://MEDIA.FIXTURE.TEST:8443/next.mp4")
                else RecordingConnection(url)
            },
        )
        assertEquals(2, requests.size)
        assertEquals("synthetic-auth-19", requests.last().header("Authorization"))
        assertEquals("synthetic-cookie-19", requests.last().header("Cookie"))
        assertTrue(requests.last().url.toString().endsWith("/next.mp4"))
    }

    @Test fun test20ScopedRedirectWithFragmentOrNonDefaultPortIsStillRejectedBeforeConnect() =
        withScope { lease, scope ->
            for (location in listOf(
                "https://cdn.fixture.test/final.mp4#synthetic-fragment",
                "https://cdn.fixture.test:8443/final.mp4",
            )) {
                var connections = 0
                responder = { url -> connections++; ScopedConnection(url, location) }
                val dataSource = fixtureFactory(lease.allHosts(),
                    mapOf("Authorization" to "synthetic-scoped-20"),
                    { listOf("93.184.216.34") }, scope).createDataSource()
                val error = assertThrowsIOException { dataSource.open(DataSpec.Builder().setUri(start).build()) }
                assertEquals("Scoped media request rejected", error.message)
                assertNull(error.cause)
                assertEquals("Scoped redirect must stop before the $location connection", 1, connections)
            }
        }

    private class ScopedConnection(
        url: URL, private val location: String? = null,
        private val responding: () -> Unit = {}, private val reading: () -> Unit = {},
        private val status: Int = 200, private val declaredLength: Long = 3,
    ) : HttpsURLConnection(url) {
        val sent = linkedMapOf<String, String>()
        var disconnected = false
        var disconnects = 0
        var responses = 0
        override fun connect() = Unit
        override fun disconnect() { disconnected = true; disconnects++ }
        override fun usingProxy() = false
        override fun setRequestProperty(key: String, value: String) { sent[key] = value }
        override fun getResponseCode(): Int { responses++; responding(); return if (location == null) status else 302 }
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getContentLengthLong() = declaredLength
        override fun getHeaderFields(): Map<String, List<String>> =
            mapOf("Content-Length" to listOf(declaredLength.toString()), "X-Fixture" to listOf("controlled"))
        override fun getInputStream() = object : ByteArrayInputStream(byteArrayOf(1, 2, 3)) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                reading()
                return super.read(buffer, offset, length)
            }
        }
        override fun getCipherSuite() = "fixture-not-TLS"
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates(): Array<Certificate> = emptyArray()
    }

    private fun scopedLease(redirectHosts: Set<String> = setOf("cdn.fixture.test")) = ScopedAuthorityLease(
        "lease", "nonce", AnimeEpisodeIdentity("https://provider.fixture.test", "anime", "meta", "video"),
        "revision", "digest", "https://provider.fixture.test", setOf("media.fixture.test"),
        redirectHosts, setOf("segment.fixture.test"), setOf("key.fixture.test"), Long.MAX_VALUE,
    )

    private fun withScope(
        redirectHosts: Set<String> = setOf("cdn.fixture.test"),
        block: (ScopedAuthorityLease, ScopedTransportPolicy) -> Unit,
    ) {
        PlaybackHostRegistry.clear()
        val lease = scopedLease(redirectHosts)
        assertTrue(PlaybackHostRegistry.registerScope(lease))
        val scope = requireNotNull(ScopedTransportPolicy.create(lease, start, ScopedRequestRole.MEDIA))
        try { block(lease, scope) } finally {
            responder = null
            PlaybackHostRegistry.clear()
        }
    }

    @Test fun test08ScopedMedia3RedirectStripsDataSpecAndBaselineSecrets() = withScope { lease, scope ->
        val requests = mutableListOf<ScopedConnection>()
        responder = { url -> ScopedConnection(url,
            if (requests.isEmpty()) "https://cdn.fixture.test/final.mp4" else null,
        ).also(requests::add) }
        val dataSource = fixtureFactory(lease.allHosts(),
            mapOf("Authorization" to "fixture-secret", "X-Provider-Token" to "fixture-secret"),
            { listOf("93.184.216.34") }, scope,
        ).createDataSource()
        try {
            dataSource.open(DataSpec.Builder().setUri(start)
                .setHttpRequestHeaders(mapOf("Cookie" to "fixture-secret")).build())
            assertEquals(2, requests.size)
            assertEquals("fixture-secret", requests.first().sent["Authorization"])
            assertNull("Unclassified scoped credentials fail closed before the first request",
                requests.first().sent["X-Provider-Token"])
            for (name in listOf("Authorization", "Cookie", "X-Provider-Token")) {
                assertNull(requests.last().sent[name])
            }
            assertEquals(3, dataSource.read(ByteArray(3), 0, 3))
        } finally { dataSource.close() }
        assertTrue(requests.all { it.disconnected })
    }

    @Test fun test09Media3DoesNotInferChildRoleOrUseFlattenedHostGrant() = withScope { lease, scope ->
        var connections = 0
        responder = { connections++; ScopedConnection(it) }
        val dataSource = fixtureFactory(lease.allHosts(), emptyMap(),
            { listOf("93.184.216.34") }, scope).createDataSource()
        for (host in listOf("segment", "key", "media")) {
            val error = assertThrowsIOException {
                dataSource.open(DataSpec.Builder().setUri("https://$host.fixture.test/child.ts?token=secret").build())
            }
            assertEquals("Scoped media request rejected", error.message)
            assertNull(error.cause)
        }
        assertEquals(0, connections)
    }

    @Test fun test10ScopedRevocationStopsReadsAndClosesConnection() = withScope { lease, scope ->
        val connections = mutableListOf<ScopedConnection>()
        responder = { ScopedConnection(it).also(connections::add) }
        val dataSource = fixtureFactory(lease.allHosts(), emptyMap(),
            { listOf("93.184.216.34") }, scope).createDataSource()
        dataSource.open(DataSpec.Builder().setUri(start).build())
        assertTrue(PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce))
        assertThrowsIOException { dataSource.read(ByteArray(3), 0, 3) }
        assertTrue(connections.single().disconnected)
        assertNull(dataSource.uri)
    }

    @Test fun test11ScopedUnauthorizedRedirectStopsBeforeTargetConnection() = withScope { lease, scope ->
        var connections = 0
        responder = { connections++; ScopedConnection(it, "https://key.fixture.test/resource") }
        val dataSource = fixtureFactory(lease.allHosts(), emptyMap(),
            { listOf("93.184.216.34") }, scope).createDataSource()
        assertThrowsIOException { dataSource.open(DataSpec.Builder().setUri(start).build()) }
        assertEquals(1, connections)
    }

    @Test fun test12RevokeDuringConnectionCreationDisconnectsLateConnectionBeforeResponse() = withScope { lease, scope ->
        val connection = ScopedConnection(URL(start))
        responder = { PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce); connection }
        val dataSource = fixtureFactory(lease.allHosts(), emptyMap(),
            { listOf("93.184.216.34") }, scope).createDataSource()
        assertThrowsIOException { dataSource.open(DataSpec.Builder().setUri(start).build()) }
        assertTrue(connection.disconnected)
        assertEquals(0, connection.responses)
        assertNull(dataSource.uri)
    }

    @Test fun test13RevokeDuringMedia3ReadDropsBytesAndClosesActiveConnection() = withScope { lease, scope ->
        val connection = ScopedConnection(URL(start), reading = {
            PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce)
        })
        responder = { connection }
        val dataSource = fixtureFactory(lease.allHosts(), emptyMap(),
            { listOf("93.184.216.34") }, scope).createDataSource()
        dataSource.open(DataSpec.Builder().setUri(start).build())
        assertThrowsIOException { dataSource.read(ByteArray(3), 0, 3) }
        assertTrue(connection.disconnected)
        assertNull(dataSource.uri)
    }

    @Test fun test14RevokeDuringMedia3ResponseDisconnectsBeforeStreamPublication() = withScope { lease, scope ->
        val connection = ScopedConnection(URL(start), responding = {
            PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce)
        })
        responder = { connection }
        val dataSource = fixtureFactory(lease.allHosts(), emptyMap(),
            { listOf("93.184.216.34") }, scope).createDataSource()
        assertThrowsIOException { dataSource.open(DataSpec.Builder().setUri(start).build()) }
        assertTrue(connection.disconnected)
        assertNull(dataSource.uri)
    }

    @Test fun test15CloseDetachesObserverAndIsIdempotentAgainstLaterRevocation() = withScope { lease, scope ->
        val connection = ScopedConnection(URL(start))
        responder = { connection }
        val dataSource = fixtureFactory(lease.allHosts(), emptyMap(),
            { listOf("93.184.216.34") }, scope).createDataSource()
        dataSource.open(DataSpec.Builder().setUri(start).build())
        dataSource.close()
        val disconnects = connection.disconnects
        dataSource.close()
        PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce)
        assertEquals(disconnects, connection.disconnects)
        assertEquals(1, disconnects)
    }

    @Test fun tsg23ScopedMedia3RefererStaysInitialAcrossSameOriginCrossOriginAndReturnHops() =
        withScope(setOf("media.fixture.test", "cdn.fixture.test")) { lease, scope ->
            val destinations = listOf(
                "https://media.fixture.test/next.mp4",
                "https://cdn.fixture.test/next.mp4",
                "https://media.fixture.test/final.mp4",
            )
            val requests = mutableListOf<ScopedConnection>()
            responder = { url ->
                ScopedConnection(url, destinations.getOrNull(requests.size)).also(requests::add)
            }
            val referer = "https://provider.fixture.test/private?token=synthetic-tsg23-secret"
            val dataSource = fixtureFactory(
                lease.allHosts(), mapOf("User-Agent" to "fixture"),
                { listOf("93.184.216.34") }, scope,
            ).createDataSource()
            try {
                dataSource.open(DataSpec.Builder().setUri(start)
                    .setHttpRequestHeaders(mapOf("rEfErEr" to referer)).build())
                assertEquals(4, requests.size)
                assertTrue("Initial trusted context retains Referer", requests.first().sent["rEfErEr"] == referer)
                requests.drop(1).forEach {
                    assertNull(it.sent["rEfErEr"])
                    assertEquals("fixture", it.sent["User-Agent"])
                }
                assertEquals(3, dataSource.read(ByteArray(3), 0, 3))
            } finally { dataSource.close() }
            assertTrue(requests.all { it.disconnected })
        }

    @Test fun stScopedRangeAtZeroAndExplicitLengthLimitReadsWithoutBuffering() = withScope { lease, scope ->
        var reads = 0
        val connection = ScopedConnection(URL(start), reading = { reads++ }, declaredLength = 50_000_000)
        responder = { connection }
        val source = fixtureFactory(lease.allHosts(), emptyMap(), { listOf("93.184.216.34") }, scope).createDataSource()
        try {
            assertEquals(2, source.open(DataSpec.Builder().setUri(start).setLength(2).build()))
            assertEquals("bytes=0-1", connection.sent["Range"])
            assertEquals(0, reads)
            assertEquals(listOf("controlled"), source.responseHeaders["X-Fixture"])
            assertEquals(0, source.read(ByteArray(3), 0, 0))
            assertEquals(0, reads)
            assertEquals(2, source.read(ByteArray(3), 0, 3))
            assertEquals(-1, source.read(ByteArray(3), 0, 3))
            assertEquals(1, reads)
        } finally { source.close(); source.close() }
    }

    @Test fun stScopedIgnoredRangeSkipsPositionAndSubtractsContentLength() = withScope { lease, scope ->
        val connection = ScopedConnection(URL(start))
        responder = { connection }
        val source = fixtureFactory(lease.allHosts(), emptyMap(), { listOf("93.184.216.34") }, scope).createDataSource()
        try {
            assertEquals(2, source.open(DataSpec.Builder().setUri(start).setPosition(1).build()))
            assertEquals("bytes=1-", connection.sent["Range"])
            val buffer = ByteArray(8)
            assertEquals(2, source.read(buffer, 0, 8))
            assertEquals(2, buffer[0].toInt())
            assertEquals(3, buffer[1].toInt())
            assertEquals(-1, source.read(buffer, 0, 8))
        } finally { source.close() }
    }

    @Test fun stScopedPartialResponseDoesNotSkipRangeTwice() = withScope { lease, scope ->
        val connection = ScopedConnection(URL(start), status = 206)
        responder = { connection }
        val source = fixtureFactory(lease.allHosts(), emptyMap(), { listOf("93.184.216.34") }, scope).createDataSource()
        try {
            assertEquals(3, source.open(DataSpec.Builder().setUri(start).setPosition(100).build()))
            assertEquals("bytes=100-", connection.sent["Range"])
            assertEquals(3, source.read(ByteArray(8), 0, 8))
        } finally { source.close() }
    }

    @Test fun stScopedUnknownLengthStreamsAndKnownTruncationRejects() = withScope { lease, scope ->
        for (length in listOf(-1L, 10L)) {
            val connection = ScopedConnection(URL(start), declaredLength = length)
            responder = { connection }
            val source = fixtureFactory(lease.allHosts(), emptyMap(), { listOf("93.184.216.34") }, scope).createDataSource()
            try {
                assertEquals(length, source.open(DataSpec.Builder().setUri(start).build()))
                assertEquals(3, source.read(ByteArray(8), 0, 8))
                if (length == -1L) assertEquals(-1, source.read(ByteArray(8), 0, 8))
                else assertThrowsIOException { source.read(ByteArray(8), 0, 8) }
            } finally { source.close() }
        }
    }

    @Test fun stScopedHttpFailureCleansUpWithoutPublishingStream() = withScope { lease, scope ->
        val connection = ScopedConnection(URL(start), status = 403)
        responder = { connection }
        val source = fixtureFactory(lease.allHosts(), emptyMap(), { listOf("93.184.216.34") }, scope).createDataSource()
        assertThrowsIOException { source.open(DataSpec.Builder().setUri(start).build()) }
        assertTrue(connection.disconnected)
        assertNull(source.uri)
    }

    private fun assertThrowsIOException(block: () -> Unit): IOException {
        try {
            block()
            fail("Expected IOException")
        } catch (error: IOException) {
            return error
        }
        throw AssertionError("unreachable")
    }
}
