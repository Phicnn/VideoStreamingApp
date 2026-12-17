package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.ExtendedSSLSession
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** D/E: real controlled sockets. Loopback Dns is defined ONLY here, not in production policy. */
class ScopedOkHttpTransportTest {
    private val loopback = InetAddress.getByName("127.0.0.1")
    private val alternate = InetAddress.getByName("127.0.0.2")
    private val public = InetAddress.getByName("93.184.216.34")
    private val harnessDns = object : Dns {
        override fun lookup(hostname: String) = listOf(loopback)
    }

    @After fun cleanup() = PlaybackHostRegistry.clear()

    private fun io(block: () -> Unit): IOException {
        try { block(); fail("Expected rejection") } catch (error: IOException) { return error }
        error("unreachable")
    }

    @Test fun st01ProductionDnsResolvesExactlyOnceAndCachesOnlyValidatedWholeSet() {
        var calls = 0
        val dns = ScopedPlaybackDns("media.fixture.test") {
            calls++
            if (calls == 1) listOf("93.184.216.34", "2606:4700:4700::1111") else listOf("127.0.0.1")
        }
        repeat(3) { assertEquals(2, dns.lookup("media.fixture.test").size) }
        assertEquals(1, calls)
        io { dns.lookup("alternate.fixture.test") }
        assertEquals(1, calls)
    }

    @Test fun st02WholeSetRejectsMixedMalformedEmptyAndProhibitedIpv4Ipv6() {
        for (answers in listOf(
            emptyList(), listOf("93.184.216.34", "127.0.0.1"),
            listOf("93.184.216.34", "::1"), listOf("10.0.0.1"), listOf("169.254.169.254"),
            listOf("100.64.0.1"), listOf("192.0.2.1"), listOf("2001:db8::1"),
            listOf("::ffff:127.0.0.1"), listOf("fe80::1"), listOf("fc00::1"),
            listOf("1.2.3"), listOf("hostname.fixture.test"), listOf("93.184.216.34", "bad"),
        )) {
            io { ScopedPlaybackDns("fixture.test") { answers } }
        }
    }

    @Test fun st03ClientDisablesAmbientRoutingAndFollowupsAndHasIndependentPools() {
        val a = BoundPlaybackSocketFactory(setOf(public), 443) { true }
        val b = BoundPlaybackSocketFactory(setOf(public), 443) { true }
        val dns = ScopedPlaybackDns("fixture.test") { listOf("93.184.216.34") }
        val first = isolatedScopedClient(dns, a).build()
        val second = isolatedScopedClient(dns, b).build()
        try {
            assertFalse(first.retryOnConnectionFailure)
            assertFalse(first.followRedirects)
            assertFalse(first.followSslRedirects)
            assertEquals(Proxy.NO_PROXY, first.proxy)
            assertSame(CookieJar.NO_COOKIES, first.cookieJar)
            assertSame(Authenticator.NONE, first.authenticator)
            assertSame(Authenticator.NONE, first.proxyAuthenticator)
            assertNull(first.cache)
            assertNotSame(first.connectionPool, second.connectionPool)
            assertNotSame(first.dispatcher, second.dispatcher)
        } finally { dispose(first, a); dispose(second, b) }
    }

    @Test fun st04InvalidAuthorityRejectsBeforeDnsAndNeverUsesLegacyConnection() {
        val lease = register()
        val scope = requireNotNull(ScopedTransportPolicy.create(lease, TARGET, ScopedRequestRole.MEDIA))
        PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce)
        var resolutions = 0
        val error = io {
            openScopedPlaybackConnection(scope, TARGET, ScopedRequestRole.MEDIA) { resolutions++; listOf("93.184.216.34") }
        }
        assertEquals(0, resolutions)
        assertNull(error.cause)
        assertFalse(error.toString().contains("fixture.test"))
    }

    @Test fun st05RevocationDuringSingleDnsResolutionPreventsSocketCreation() {
        val lease = register()
        val scope = requireNotNull(ScopedTransportPolicy.create(lease, TARGET, ScopedRequestRole.MEDIA))
        var resolutions = 0
        io {
            openScopedPlaybackConnection(scope, TARGET, ScopedRequestRole.MEDIA) {
                resolutions++
                PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce)
                listOf("93.184.216.34")
            }
        }
        assertEquals(1, resolutions)
    }

    @Test fun st06RealSocketUsesOnlyApprovedAddressAndNeverTheAlternate() {
        Harness(loopback).use { approved ->
            Harness(alternate, approved.port).use { forbidden ->
                val sockets = BoundPlaybackSocketFactory(setOf(loopback), approved.port) { true }
                // Test-only allowance: production ScopedPlaybackDns STILL rejects both addresses.
                val client = isolatedScopedClient(harnessDns, sockets).build()
                try {
                    client.newCall(Request.Builder().url("http://logical.fixture.test:${approved.port}/media").build())
                        .execute().use {
                            assertEquals(200, it.code)
                            assertEquals("controlled", it.body!!.string())
                    }
                    assertEquals(loopback, approved.acceptedAddress.get())
                    assertEquals(1, approved.hits.get())
                    assertEquals(0, forbidden.accepts.get())
                    assertEquals("logical.fixture.test:${approved.port}", approved.headers.get()["host"])
                } finally { dispose(client, sockets) }
            }
        }
    }

    @Test fun st07RealSocketGuardRejectsAlternateUnresolvedAndWrongPortBeforeConnect() {
        Harness(loopback).use { approved ->
            Harness(alternate, approved.port).use { forbidden ->
                val sockets = BoundPlaybackSocketFactory(setOf(loopback), approved.port) { true }
                try {
                    for (target in listOf(
                        InetSocketAddress(alternate, approved.port),
                        InetSocketAddress.createUnresolved("logical.fixture.test", approved.port),
                        InetSocketAddress(loopback, approved.port + 1),
                    )) {
                        val socket = sockets.createSocket()
                        val error = io { socket.connect(target, 1000) }
                        assertTrue(error.message.orEmpty().contains("before connect"))
                        assertFalse(socket.isConnected)
                        assertTrue(socket.isClosed)
                    }
                    // A synchronous OS connection attempt would already have reached listen backlog.
                    forbidden.assertNoPendingConnection()
                    approved.assertNoPendingConnection()
                    assertEquals(0, approved.accepts.get())
                    assertEquals(0, forbidden.accepts.get())
                } finally { sockets.cancel() }
            }
        }
    }

    @Test fun st08MixedProhibitedAnswersNeverReachControlledListeningSocket() {
        Harness(loopback).use { server ->
            io {
                ScopedPlaybackDns("logical.fixture.test") { listOf("93.184.216.34", "127.0.0.1") }
            }
            server.assertNoPendingConnection()
            assertEquals(0, server.accepts.get())
        }
    }

    @Test fun st08RealSocketRejectsDnsSelectionOutsideCapturedSet() {
        Harness(loopback).use { approved ->
            Harness(alternate, approved.port).use { forbidden ->
                val sockets = BoundPlaybackSocketFactory(setOf(loopback), approved.port) { true }
                var lookups = 0
                val rebindingDns = object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        lookups++
                        return listOf(alternate)
                    }
                }
                val client = isolatedScopedClient(rebindingDns, sockets).build()
                try {
                    val error = io {
                        client.newCall(Request.Builder().url("http://logical.fixture.test:${approved.port}/").build())
                            .execute().close()
                    }
                    assertTrue(error.message.orEmpty().contains("before connect"))
                    assertEquals(1, lookups)
                    assertEquals(0, forbidden.accepts.get())
                    assertEquals(0, approved.accepts.get())
                } finally { dispose(client, sockets) }
            }
        }
    }

    @Test fun st09ActualTlsPreservesHostnameCertificateSniAndLogicalHost() {
        val tls = tls()
        Harness(loopback, tls = tls.context).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            // Trust ONLY the existing synthetic certificate, never a trust-all verifier.
            val client = isolatedScopedClient(harnessDns, sockets)
                .sslSocketFactory(tls.context.socketFactory, tls.trust)
                .build()
            try {
                client.newCall(Request.Builder().url("https://media.fixture.test:${server.port}/private").build())
                    .execute().use {
                        assertEquals(200, it.code)
                        assertEquals("controlled", it.body!!.string())
                    }
                assertEquals("media.fixture.test", server.sni.get())
                assertEquals("media.fixture.test:${server.port}", server.headers.get()["host"])
                assertEquals(loopback, server.acceptedAddress.get())
            } finally { dispose(client, sockets) }
        }
    }

    @Test fun st10ActualTlsRejectsHostnameMismatchWithoutHttpOrInsecureFallback() {
        val tls = tls()
        Harness(loopback, tls = tls.context).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            val client = isolatedScopedClient(harnessDns, sockets)
                .sslSocketFactory(tls.context.socketFactory, tls.trust).build()
            try {
                val error = io {
                    client.newCall(Request.Builder().url("https://wrong.fixture.test:${server.port}/").build())
                        .execute().close()
                }
                assertTrue(error is SSLException)
                assertEquals(0, server.hits.get())
                assertEquals(1, server.accepts.get())
            } finally { dispose(client, sockets) }
        }
    }

    @Test fun st11ActualTlsRejectsUntrustedCertificateWithoutHttp() {
        val tls = tls()
        Harness(loopback, tls = tls.context).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            val client = isolatedScopedClient(harnessDns, sockets).build()
            try {
                val error = io {
                    client.newCall(Request.Builder().url("https://localhost:${server.port}/").build()).execute().close()
                }
                assertTrue(error is SSLException)
                assertEquals(0, server.hits.get())
            } finally { dispose(client, sockets) }
        }
    }

    @Test fun st12ActualSocketCancellationInterruptsBlockedResponseRead() {
        Harness(loopback, blockResponse = true).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            val client = isolatedScopedClient(harnessDns, sockets).readTimeout(30, TimeUnit.SECONDS).build()
            val call = client.newCall(Request.Builder().url("http://logical.fixture.test:${server.port}/").build())
            val outcome = AtomicReference<Throwable>()
            val done = CountDownLatch(1)
            val worker = Thread {
                try { call.execute().close(); outcome.set(AssertionError("Cancelled result published")) }
                catch (error: Throwable) { outcome.set(error) }
                finally { done.countDown() }
            }
            try {
                worker.start()
                assertTrue(server.requestReceived.await(5, TimeUnit.SECONDS))
                call.cancel()
                sockets.cancel()
                assertTrue("Socket read must terminate, not wait for 30s timeout", done.await(5, TimeUnit.SECONDS))
                assertTrue(call.isCanceled())
                assertTrue(outcome.get() is IOException)
            } finally { dispose(client, sockets); server.release.countDown(); worker.join(5000) }
        }
    }

    @Test fun st13ActualHttpDoesNotFollowRedirectOrAuthenticateOrImportAmbientCookies() {
        val previous = java.net.CookieHandler.getDefault()
        java.net.CookieHandler.setDefault(java.net.CookieManager().apply {
            cookieStore.add(java.net.URI("http://logical.fixture.test"), java.net.HttpCookie("ambient", "synthetic"))
        })
        try {
            for (status in listOf(302, 401, 407, 503)) {
                Harness(loopback, status = status).use { server ->
                    val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
                    val client = isolatedScopedClient(harnessDns, sockets).build()
                    try {
                        val call = client.newCall(Request.Builder().url("http://logical.fixture.test:${server.port}/").build())
                        if (status == 407) {
                            assertTrue(io { call.execute().close() } is java.net.ProtocolException)
                        } else {
                            call.execute().use {
                                assertEquals(status, it.code)
                                if (status == 503) assertEquals("0", it.header("Retry-After"))
                                it.body!!.string()
                            }
                        }
                        assertEquals(1, server.hits.get())
                        assertNull(server.headers.get()["cookie"])
                        assertNull(server.headers.get()["authorization"])
                        assertEquals(0, client.connectionPool.idleConnectionCount())
                    } finally { dispose(client, sockets) }
                }
            }
        } finally { java.net.CookieHandler.setDefault(previous) }
    }

    @Test fun st14ClosedOrRevokedSocketFactoryCannotCreateOrConnect() {
        var live = true
        val sockets = BoundPlaybackSocketFactory(setOf(loopback), 443) { live }
        val socket = sockets.createSocket()
        live = false
        io { socket.connect(InetSocketAddress(loopback, 443), 100) }
        assertFalse(socket.isConnected)
        sockets.cancel()
        sockets.cancel()
        io { sockets.createSocket() }
    }

    @Test fun st15ScopedRoutingNeverInvokesLegacyFactoryForInvalidDns() = kotlinx.coroutines.runBlocking {
        val lease = register()
        val scope = requireNotNull(ScopedTransportPolicy.create(lease, TARGET, ScopedRequestRole.MEDIA))
        var legacy = 0
        var dns = 0
        val transport = BoundedPlaybackTransport({ dns++; listOf("127.0.0.1") }) {
            legacy++; error("Scoped operation must never fall back")
        }
        val result = transport.fetch(PlaybackUrlPolicy(lease.mediaHosts) { error("No second resolution") },
            TARGET, emptyMap(), "video/*", scope = scope)
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, result.failure)
        assertEquals(1, dns)
        assertEquals(0, legacy)
    }

    private fun register(): ScopedAuthorityLease {
        PlaybackHostRegistry.clear()
        val lease = ScopedAuthorityLease("st-lease", "st-nonce",
            AnimeEpisodeIdentity("https://provider.fixture.test", "anime", "meta", "video"),
            "revision", "digest", "https://provider.fixture.test", setOf("media.fixture.test"),
            expiresAtMillis = System.currentTimeMillis() + 60_000)
        assertTrue(PlaybackHostRegistry.registerScope(lease))
        return lease
    }

    private fun dispose(client: OkHttpClient, sockets: BoundPlaybackSocketFactory) {
        sockets.cancel()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }

    private data class Tls(val context: SSLContext, val trust: X509TrustManager)
    private fun tls(): Tls {
        val store = KeyStore.getInstance("PKCS12")
        java.util.Base64.getDecoder().decode(SCOPED_TLS_FIXTURE).inputStream().use {
            store.load(it, "scoped-fixture".toCharArray())
        }
        val keys = KeyManagerFactory.getInstance("SunX509", "SunJSSE").apply { init(store, "scoped-fixture".toCharArray()) }
        val trust = TrustManagerFactory.getInstance("SunX509", "SunJSSE").apply { init(store) }
            .trustManagers.filterIsInstance<X509TrustManager>().single()
        return Tls(SSLContext.getInstance("TLS", "SunJSSE").apply {
            init(keys.keyManagers, arrayOf(trust), null)
        }, trust)
    }

    /** MockWebServer-style local HTTP/1.1 harness. No external endpoint or production allowance. */
    private class Harness(
        address: InetAddress, port: Int = 0, tls: SSLContext? = null,
        private val status: Int = 200, private val blockResponse: Boolean = false,
    ) : Closeable {
        private val listener = (tls?.serverSocketFactory?.createServerSocket() ?: ServerSocket()).apply {
            reuseAddress = true
            bind(InetSocketAddress(address, port))
        }
        val port = listener.localPort
        val accepts = AtomicInteger()
        val hits = AtomicInteger()
        val acceptedAddress = AtomicReference<InetAddress>()
        val headers = AtomicReference<Map<String, String>>(emptyMap())
        val sni = AtomicReference<String>()
        val requestReceived = CountDownLatch(1)
        val release = CountDownLatch(1)
        private val active = AtomicReference<Socket>()
        private val thread = Thread {
            try {
                val socket = listener.accept()
                active.set(socket)
                accepts.incrementAndGet()
                acceptedAddress.set(socket.localAddress)
                socket.use {
                    it.soTimeout = 5000
                    if (it is SSLSocket) {
                        it.startHandshake()
                        val session = it.session as ExtendedSSLSession
                        sni.set((session.requestedServerNames.firstOrNull() as? SNIHostName)?.asciiName)
                    }
                    val reader = it.inputStream.bufferedReader()
                    val request = reader.readLine()
                    if (request.isNullOrBlank()) return@Thread
                    val received = linkedMapOf<String, String>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        received[line.substringBefore(':').lowercase()] = line.substringAfter(':').trim()
                    }
                    headers.set(received)
                    hits.incrementAndGet()
                    requestReceived.countDown()
                    if (blockResponse) release.await(10, TimeUnit.SECONDS)
                    it.outputStream.write(
                        ("HTTP/1.1 $status Controlled\r\nContent-Length: 10\r\n" +
                            "Location: /other\r\nWWW-Authenticate: Basic realm=\"fixture\"\r\n" +
                            "Proxy-Authenticate: Basic realm=\"fixture\"\r\n" +
                            (if (status == 503) "Retry-After: 0\r\n" else "") +
                            "\r\ncontrolled").toByteArray(),
                    )
                    it.outputStream.flush()
                }
            } catch (_: IOException) { /* Negative TLS/cancel tests intentionally close the socket. */ }
        }.apply { isDaemon = true; name = "scoped-controlled-socket"; start() }

        fun assertNoPendingConnection() {
            // An accept worker is already waiting; no sleeps or speculative polling.
            assertEquals(0, accepts.get())
            assertNull(active.get())
        }
        override fun close() {
            release.countDown()
            listener.close()
            active.get()?.let { runCatching { it.close() } }
            thread.join(5000)
            assertFalse("Controlled endpoint thread leaked", thread.isAlive)
        }
    }

    private companion object { const val TARGET = "https://media.fixture.test/video.mp4" }
}
