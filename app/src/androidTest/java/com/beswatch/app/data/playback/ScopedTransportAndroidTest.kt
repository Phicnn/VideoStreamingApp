package com.beswatch.app.data.playback

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.Protocol
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.UnknownHostException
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

/**
 * ATV-01…10 on the Android runtime.
 *
 * The ACTUAL production scoped transport runs unchanged: [ScopedTransportPolicy],
 * [ScopedAuthorityLease], [PlaybackHostRegistry], [ScopedPlaybackDns],
 * [BoundPlaybackSocketFactory], [isolatedScopedClient], [openScopedPlaybackConnection] and
 * [ScopedOkHttpConnection]. Test-supplied parts are the same controlled fixtures the JVM D/E
 * suite uses: a literal-address [Dns] and the approved address/port binding handed to the
 * production socket factory. Production [ScopedPlaybackDns]/[PublicPlaybackAddress] still reject
 * loopback, private, link-local and mixed answers, and that is asserted here separately (ATV-10).
 *
 * The PKCS12 certificate/trust material lives ONLY in the androidTest assets
 * (`scoped-tls-fixture.p12`, password `scoped-fixture`, SANs media.fixture.test/localhost); it is
 * never installed into the device trust store and no production trust policy is touched.
 */
@RunWith(AndroidJUnit4::class)
class ScopedTransportAndroidTest {

    private val loopback: InetAddress = InetAddress.getByName("127.0.0.1")
    private val alternate: InetAddress = InetAddress.getByName("127.0.0.2")

    @After
    fun tearDown() {
        PlaybackHostRegistry.clear()
    }

    /**
     * ATV-01/ATV-03: the real production connection object rejects a revoked authority in
     * `init`/`checkAuthority` BEFORE the DNS callback or any socket exists.
     */
    @Test(timeout = 30_000)
    fun atv01ProductionConnectionRejectsRevokedAuthorityBeforeDnsOrConnect() {
        val lease = lease("atv01")
        assertTrue(PlaybackHostRegistry.registerScope(lease))
        val scope = requireNotNull(ScopedTransportPolicy.create(lease, TARGET, ScopedRequestRole.MEDIA))
        assertTrue(PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce))
        var resolutions = 0
        val error = expectIo {
            openScopedPlaybackConnection(scope, TARGET, ScopedRequestRole.MEDIA) {
                resolutions++
                listOf("93.184.216.34")
            }
        }
        assertEquals("revocation must be rejected before the resolution callback", 0, resolutions)
        assertNull("production errors must not chain a private cause", error.cause)
        assertFalse("production error text must stay redacted", error.toString().contains("fixture.test"))
        log("atv01 revoked-authority rejected before DNS/connect: resolutions=0 cause=null error=${error.javaClass.simpleName}")
    }

    /** ATV-02/ATV-03: a real controlled TCP listener receives the request; the alternate one does not. */
    @Test(timeout = 30_000)
    fun atv02ApprovedLoopbackIsConnectedAndAlternateListenerObservesNothing() {
        Harness(loopback).use { approved ->
            Harness(alternate, approved.port).use { forbidden ->
                val sockets = BoundPlaybackSocketFactory(setOf(loopback), approved.port) { true }
                val client = isolatedScopedClient(dnsFor("logical.fixture.test", loopback), sockets).build()
                try {
                    client.newCall(
                        Request.Builder().url("http://logical.fixture.test:${approved.port}/media").build(),
                    ).execute().use {
                        assertEquals(200, it.code)
                        assertEquals("controlled", it.body!!.string())
                    }
                    assertEquals(loopback.hostAddress, approved.acceptedAddress.get()?.hostAddress)
                    assertEquals(1, approved.accepts.get())
                    assertEquals(1, approved.hits.get())
                    assertEquals("logical.fixture.test:${approved.port}", approved.headers.get()["host"])
                    assertEquals("alternate listener must never be connected", 0, forbidden.accepts.get())
                    assertNull(forbidden.active.get())
                    log(
                        "atv02 real TCP approved_hits=${approved.hits.get()} peer=" +
                            "${approved.acceptedAddress.get()?.hostAddress} alternate_accepts=0",
                    )
                } finally {
                    dispose(client, sockets)
                }
            }
        }
    }

    /**
     * ATV-03/ATV-04: the production socket guard rejects an alternate address, an unresolved
     * target and a wrong port before `Socket.connect`, and the alternate listener observes none.
     */
    @Test(timeout = 30_000)
    fun atv03GuardRejectsAlternateUnresolvedAndWrongPortBeforeConnect() {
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
                        val error = expectIo { socket.connect(target, 1_000) }
                        assertTrue(
                            "guard must reject before connect, got ${error.message}",
                            error.message.orEmpty().contains("before connect"),
                        )
                        assertFalse(socket.isConnected)
                        assertTrue(socket.isClosed)
                    }
                    assertEquals(0, approved.accepts.get())
                    assertEquals(0, forbidden.accepts.get())
                    assertNull(approved.active.get())
                    assertNull(forbidden.active.get())
                    log("atv03 pre-connect guard: alternate/unresolved/wrong-port rejected, accepts=0/0")
                } finally {
                    sockets.cancel()
                }
            }
        }
    }

    /** ATV-04: a changed DNS answer outside the captured address set never reaches the listener. */
    @Test(timeout = 30_000)
    fun atv04ChangedDnsAnswerOutsideValidatedSetRejectedBeforeConnect() {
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
                    val error = expectIo {
                        client.newCall(
                            Request.Builder().url("http://logical.fixture.test:${approved.port}/").build(),
                        ).execute().close()
                    }
                    assertTrue(error.message.orEmpty().contains("before connect"))
                    assertEquals(1, lookups)
                    assertEquals(0, forbidden.accepts.get())
                    assertEquals(0, approved.accepts.get())
                    log("atv04 changed DNS answer rejected before connect: lookups=1 accepts=0/0")
                } finally {
                    dispose(client, sockets)
                }
            }
        }
    }

    /** ATV-05: real Android TLS validates the committed test certificate and the logical host. */
    @Test(timeout = 60_000)
    fun atv05RealTlsValidatesCertificateLogicalHostAndHostHeader() {
        val tls = tlsMaterial()
        Harness(loopback, tls = tls.context).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            val client = isolatedScopedClient(dnsFor("media.fixture.test", loopback), sockets)
                .sslSocketFactory(tls.context.socketFactory, tls.trust)
                .build()
            try {
                client.newCall(
                    Request.Builder().url("https://media.fixture.test:${server.port}/private").build(),
                ).execute().use {
                    assertEquals(200, it.code)
                    assertEquals("controlled", it.body!!.string())
                }
                assertEquals(loopback.hostAddress, server.acceptedAddress.get()?.hostAddress)
                assertEquals("media.fixture.test:${server.port}", server.headers.get()["host"])
                // SNI is recorded where the Android TLS stack exposes it; the Host header and the
                // certificate/hostname validation above are the enforced assertions.
                server.sni.get()?.let { assertEquals("media.fixture.test", it) }
                log(
                    "atv05 real TLS ok: code=200 host=${server.headers.get()["host"]} " +
                        "sni=${server.sni.get() ?: "not-exposed"} peer=${server.acceptedAddress.get()?.hostAddress}",
                )
            } finally {
                dispose(client, sockets)
            }
        }
    }

    /** ATV-06: a real hostname mismatch fails closed with a TLS error and no HTTP request. */
    @Test(timeout = 60_000)
    fun atv06RealTlsHostnameMismatchFailsClosedWithoutHttp() {
        val tls = tlsMaterial()
        Harness(loopback, tls = tls.context).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            val client = isolatedScopedClient(dnsFor("wrong.fixture.test", loopback), sockets)
                .sslSocketFactory(tls.context.socketFactory, tls.trust)
                .build()
            try {
                val error = expectIo {
                    client.newCall(
                        Request.Builder().url("https://wrong.fixture.test:${server.port}/").build(),
                    ).execute().close()
                }
                assertTrue(
                    "hostname mismatch must surface as a TLS error, got $error",
                    error is SSLException || error.cause is SSLException,
                )
                assertEquals("no HTTP request may be transmitted", 0, server.hits.get())
                assertEquals("the TCP/TLS handshake itself was attempted", 1, server.accepts.get())
                log("atv06 hostname mismatch: tls_error=true http_hits=0 accepts=1")
            } finally {
                dispose(client, sockets)
            }
        }
    }

    /** ATV-06: the platform trust store does not trust the test certificate, with no HTTP fallback. */
    @Test(timeout = 60_000)
    fun atv06RealTlsUntrustedCertificateFailsClosedWithoutHttp() {
        val tls = tlsMaterial()
        Harness(loopback, tls = tls.context).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            // No custom sslSocketFactory: the real platform TrustManager must reject the fixture.
            val client = isolatedScopedClient(dnsFor("media.fixture.test", loopback), sockets).build()
            try {
                val error = expectIo {
                    client.newCall(
                        Request.Builder().url("https://media.fixture.test:${server.port}/").build(),
                    ).execute().close()
                }
                assertTrue(
                    "untrusted certificate must surface as a TLS error, got $error",
                    error is SSLException || error.cause is SSLException,
                )
                assertEquals("no HTTP request may be transmitted", 0, server.hits.get())
                log("atv06 untrusted certificate: tls_error=true http_hits=0")
            } finally {
                dispose(client, sockets)
            }
        }
    }

    /**
     * ATV-07: the production redirect-origin gate and scoped credential filter run on ART, and a
     * real 302 is not followed (no second/alternate connection, no implicit credential forwarding).
     */
    @Test(timeout = 30_000)
    fun atv07RedirectDestinationIsNotFollowedAndCredentialsAreNotForwarded() {
        assertFalse(ScopedTransportPolicy.sameRedirectOrigin(
            "https://media.fixture.test/a", "https://alternate.fixture.test/a"))
        assertFalse(ScopedTransportPolicy.sameRedirectOrigin(
            "https://media.fixture.test/a", "http://media.fixture.test/a"))
        assertTrue(ScopedTransportPolicy.sameRedirectOrigin(
            "https://media.fixture.test/a", "https://media.fixture.test:443/b#fragment"))

        val lease = lease("atv07", redirect = setOf("redirect.fixture.test"))
        assertTrue(PlaybackHostRegistry.registerScope(lease))
        val scope = requireNotNull(ScopedTransportPolicy.create(lease, TARGET, ScopedRequestRole.MEDIA))
        val filtered = scope.headers(
            linkedMapOf(
                "Authorization" to "synthetic-secret",
                "Cookie" to "synthetic-cookie",
                "Referer" to "https://media.fixture.test/page",
                "User-Agent" to "atv-fixture",
            ),
            "https://redirect.fixture.test/next", ScopedRequestRole.REDIRECT,
        )
        assertFalse("Authorization must not cross to a redirect origin", filtered.containsKey("Authorization"))
        assertFalse("Cookie must not cross to a redirect origin", filtered.containsKey("Cookie"))
        assertFalse("Referer must not cross to a redirect origin", filtered.containsKey("Referer"))
        assertEquals("atv-fixture", filtered["User-Agent"])

        Harness(loopback, status = 302, location = "https://redirect.fixture.test/next").use { approved ->
            Harness(alternate, approved.port).use { forbidden ->
                val sockets = BoundPlaybackSocketFactory(setOf(loopback), approved.port) { true }
                val client = isolatedScopedClient(dnsFor("logical.fixture.test", loopback), sockets).build()
                try {
                    client.newCall(
                        Request.Builder().url("http://logical.fixture.test:${approved.port}/start").build(),
                    ).execute().use {
                        assertEquals(302, it.code)
                        assertEquals("https://redirect.fixture.test/next", it.header("Location"))
                        it.body!!.string()
                    }
                    assertEquals("redirect must not be followed by the isolated client", 1, approved.hits.get())
                    assertEquals(0, forbidden.accepts.get())
                    assertNull(approved.headers.get()["authorization"])
                    assertNull(approved.headers.get()["cookie"])
                    log("atv07 redirect: same_origin_gate=true credentials_stripped=true followed=false hits=1")
                } finally {
                    dispose(client, sockets)
                }
            }
        }
    }

    /** ATV-08: cancellation interrupts a genuinely blocked TLS-less read and closes the sockets. */
    @Test(timeout = 60_000)
    fun atv08CancellationInterruptsBlockedReadAndCleansUp() {
        Harness(loopback, blockResponse = true).use { server ->
            val sockets = BoundPlaybackSocketFactory(setOf(loopback), server.port) { true }
            val client = isolatedScopedClient(dnsFor("logical.fixture.test", loopback), sockets)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
            val call = client.newCall(
                Request.Builder().url("http://logical.fixture.test:${server.port}/blocked").build(),
            )
            val outcome = AtomicReference<Throwable>()
            val done = CountDownLatch(1)
            val worker = Thread {
                try {
                    call.execute().close()
                    outcome.set(AssertionError("cancelled call published a response"))
                } catch (error: Throwable) {
                    outcome.set(error)
                } finally {
                    done.countDown()
                }
            }
            worker.isDaemon = true
            worker.name = "atv08-blocked-read"
            try {
                worker.start()
                assertTrue(
                    "controlled request must reach the listener",
                    server.requestReceived.await(5, TimeUnit.SECONDS),
                )
                call.cancel()
                sockets.cancel()
                assertTrue(
                    "blocked read must terminate instead of waiting for the 30s read timeout",
                    done.await(5, TimeUnit.SECONDS),
                )
                assertTrue("call must report cancellation", call.isCanceled())
                assertTrue(
                    "cancellation must surface as IOException, got ${outcome.get()}",
                    outcome.get() is IOException,
                )
                val afterCancel = expectIo { sockets.createSocket() }
                assertTrue(afterCancel.message.orEmpty().contains("closed"))
                log("atv08 cancellation: interrupted=true isCanceled=${call.isCanceled()} cleanup=closed")
            } finally {
                dispose(client, sockets)
                server.release.countDown()
                worker.join(5_000)
            }
            assertFalse("blocked worker thread leaked", worker.isAlive)
        }
    }

    /** ATV-09: isolated client context (pools/dispatchers/ambient routing) is preserved. */
    @Test(timeout = 30_000)
    fun atv09IsolatedClientContextSharesNoPoolAndDisablesAmbientRouting() {
        val public = InetAddress.getByName("93.184.216.34")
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
            assertEquals(listOf(Protocol.HTTP_1_1), first.protocols)
            assertNotSame(first.connectionPool, second.connectionPool)
            assertNotSame(first.dispatcher, second.dispatcher)
            log("atv09 isolation: no ambient routing/cookies/auth/redirects, distinct pool+dispatcher")
        } finally {
            dispose(first, a)
            dispose(second, b)
        }
    }

    /** ATV-10: production policy still fails closed on loopback/private answers; TLS material is test-only. */
    @Test(timeout = 30_000)
    fun atv10ProductionPolicyFailsClosedAndTlsMaterialIsTestOnly() {
        assertTrue(
            expectIo { ScopedPlaybackDns("media.fixture.test") { listOf("127.0.0.1") } }
                is UnknownHostException,
        )
        assertTrue(
            expectIo { ScopedPlaybackDns("media.fixture.test") { listOf("93.184.216.34", "127.0.0.1") } }
                is UnknownHostException,
        )
        assertTrue(
            expectIo { ScopedPlaybackDns("media.fixture.test") { listOf("::1") } } is UnknownHostException,
        )
        assertNull(PublicPlaybackAddress.answers(listOf("127.0.0.1")))
        assertNull(PublicPlaybackAddress.answers(listOf("10.0.0.1")))
        assertNull(PublicPlaybackAddress.answers(listOf("169.254.1.1")))

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.context.assets.open(ASSET).use { assertTrue(it.read() >= 0) }
        val inTargetApk = runCatching {
            instrumentation.targetContext.assets.open(ASSET).use { it.read() }
        }
        assertTrue(
            "production APK must not ship the test TLS material",
            inTargetApk.exceptionOrNull() is IOException,
        )
        log("atv10 fail-closed policy intact; TLS asset present in test APK only")
    }

    private fun lease(
        id: String,
        redirect: Set<String> = emptySet(),
    ): ScopedAuthorityLease = ScopedAuthorityLease(
        id = id,
        ownerNonce = "$id-nonce",
        identity = AnimeEpisodeIdentity("https://provider.fixture.test", "anime", "meta", "video"),
        sourceRevision = "revision",
        configurationDigest = "digest",
        discoveryOrigin = "https://provider.fixture.test",
        mediaHosts = setOf("media.fixture.test"),
        redirectHosts = redirect,
        expiresAtMillis = System.currentTimeMillis() + 60_000,
    )

    private fun dnsFor(expectedHost: String, address: InetAddress): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            assertEquals(expectedHost, hostname)
            return listOf(address)
        }
    }

    private fun expectIo(block: () -> Unit): IOException {
        try {
            block()
        } catch (error: IOException) {
            return error
        }
        fail("Expected an IOException")
        throw AssertionError("unreachable")
    }

    private fun dispose(client: okhttp3.OkHttpClient, sockets: BoundPlaybackSocketFactory) {
        sockets.cancel()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }

    private fun log(message: String) {
        Log.i(TAG, message)
    }

    private data class TlsMaterial(val context: SSLContext, val trust: X509TrustManager)

    private fun tlsMaterial(): TlsMaterial {
        val store = KeyStore.getInstance("PKCS12")
        InstrumentationRegistry.getInstrumentation().context.assets.open(ASSET).use { stream ->
            store.load(stream, FIXTURE_PASSWORD.toCharArray())
        }
        assertEquals("scoped-fixture", store.aliases().toList().single())
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(store, FIXTURE_PASSWORD.toCharArray()) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(store) }
            .trustManagers.filterIsInstance<X509TrustManager>().single()
        val context = SSLContext.getInstance("TLS").apply {
            init(keys.keyManagers, arrayOf(trust), null)
        }
        return TlsMaterial(context, trust)
    }

    /** Controlled local HTTP/1.1 or TLS listener. No external endpoint and no production allowance. */
    private class Harness(
        address: InetAddress,
        port: Int = 0,
        tls: SSLContext? = null,
        private val status: Int = 200,
        private val location: String? = null,
        private val blockResponse: Boolean = false,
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
        val active = AtomicReference<Socket>()
        private val thread = Thread {
            try {
                val socket = listener.accept()
                active.set(socket)
                accepts.incrementAndGet()
                acceptedAddress.set(socket.localAddress)
                socket.use {
                    it.soTimeout = 5_000
                    if (it is SSLSocket) {
                        it.startHandshake()
                        runCatching {
                            val session = it.session as ExtendedSSLSession
                            (session.requestedServerNames.firstOrNull() as? SNIHostName)?.asciiName
                        }.getOrNull()?.let(sni::set)
                    }
                    val reader = it.inputStream.bufferedReader()
                    val request = reader.readLine()
                    if (request.isNullOrBlank()) return@use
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
                        buildString {
                            append("HTTP/1.1 $status Controlled\r\n")
                            append("Content-Length: 10\r\n")
                            location?.let { append("Location: $it\r\n") }
                            append("\r\ncontrolled")
                        }.toByteArray(),
                    )
                    it.outputStream.flush()
                }
            } catch (_: IOException) {
                // Negative TLS/cancel tests intentionally close the connection.
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }.apply {
            isDaemon = true
            name = "scoped-atv-controlled"
            start()
        }

        override fun close() {
            release.countDown()
            runCatching { listener.close() }
            active.get()?.let { runCatching { it.close() } }
            thread.join(5_000)
            assertFalse("controlled endpoint thread leaked", thread.isAlive)
        }
    }

    private companion object {
        const val TAG = "ScopedTransportATV"
        const val ASSET = "scoped-tls-fixture.p12"
        const val FIXTURE_PASSWORD = "scoped-fixture"
        const val TARGET = "https://media.fixture.test/video.mp4"
    }
}
