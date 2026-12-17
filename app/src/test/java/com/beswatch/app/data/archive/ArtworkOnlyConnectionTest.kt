package com.beswatch.app.data.archive

import com.beswatch.app.data.playback.isolatedScopedClient
import com.beswatch.app.data.playback.SCOPED_TLS_FIXTURE
import okhttp3.Dns
import org.junit.Assert.*
import org.junit.Test
import java.io.Closeable
import java.io.IOException
import java.net.CookieHandler
import java.net.CookieManager
import java.net.HttpCookie
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.*

/** Real local JSSE/socket fixtures only. Production URL/DNS admission has NO loopback exception. */
class ArtworkOnlyConnectionTest {
    private val loopback = InetAddress.getByName("127.0.0.1")

    @Test fun productionAdmissionRejectsPrivateMixedAndMalformedAnswersWithoutOpeningSocket() {
        var resolutions = 0
        for (raw in listOf("https://user@cdn.fixture.test/f", "http://cdn.fixture.test/f", "https://127.1/f")) {
            assertTrue(runCatching {
                openArtworkConnection(URI(raw), { true }) { resolutions++; listOf("8.8.8.8") }
            }.isFailure)
        }
        assertEquals(0, resolutions)
        for (answers in listOf(emptyList(), listOf("127.0.0.1"), listOf("8.8.8.8", "10.0.0.1"),
            listOf("::1"), listOf("192.0.2.1"), listOf("not-an-address"))) {
            assertTrue(runCatching {
                openArtworkConnection(URI("https://cdn.fixture.test/f"), { true }) { resolutions++; answers }
            }.exceptionOrNull() is IOException)
        }
        assertEquals(6, resolutions)
        assertTrue(runCatching { openArtworkConnection(URI("https://127.0.0.1/f"), { true }) {
            error("Numeric literal must not invoke DNS")
        } }.exceptionOrNull() is IOException)
    }

    @Test fun admittedResolutionIsCapturedOnceAndInvalidationDuringDnsRejectsBeforeSocket() {
        var calls = 0
        val c = openArtworkConnection(URI("https://cdn.fixture.test/f"), { true }) {
            calls++; listOf("8.8.8.8", "2606:4700:4700::1111")
        }
        assertEquals(1, calls)
        c.disconnect()
        var live = true
        assertTrue(runCatching {
            openArtworkConnection(URI("https://cdn.fixture.test/f"), { live }) {
                live = false; listOf("8.8.8.8")
            }
        }.exceptionOrNull() is IOException)
    }

    @Test fun realTlsUsesCapturedPeerNormalHostnameSniAndOnlyNonSensitiveHeaders() {
        val previous = CookieHandler.getDefault()
        CookieHandler.setDefault(CookieManager().apply {
            cookieStore.add(URI("https://media.fixture.test"), HttpCookie("ambient-account", "synthetic-secret"))
        })
        try {
            Server().use { server ->
                val c = connection(server, path = "/frame?Signature=a%2Bb+z&x=%2f")
                try {
                    for (header in listOf("Authorization", "Proxy-Authorization", "Cookie", "X-Api-Key", "Referer", "X-Provider-Secret")) {
                        assertTrue(runCatching { c.setRequestProperty(header, "synthetic-secret") }.isFailure)
                        assertTrue(runCatching { c.addRequestProperty(header, "synthetic-secret") }.isFailure)
                    }
                    assertEquals(200, c.responseCode)
                    assertEquals("fixture", c.inputStream.bufferedReader().readText())
                    assertEquals("media.fixture.test", server.sni.get())
                    assertEquals(loopback, server.peer.get())
                    assertEquals("GET /frame?Signature=a%2Bb+z&x=%2f HTTP/1.1", server.request.get())
                    val headers = server.headers.get()
                    assertEquals("media.fixture.test:${server.port}", headers["host"])
                    assertEquals("image/jpeg, image/png", headers["accept"])
                    assertEquals("BESWatch/1.0 (Android)", headers["user-agent"])
                    assertEquals("identity", headers["accept-encoding"])
                    assertTrue(headers.keys.all { it in setOf("host", "connection", "accept", "user-agent", "accept-encoding") })
                    assertFalse(headers.values.any { it.contains("synthetic-secret") })
                } finally { c.disconnect() }
            }
        } finally { CookieHandler.setDefault(previous) }
    }

    @Test fun actualTlsRejectsWrongHostnameAndUntrustedCertificateWithNoHttpOrFallback() {
        for (trusted in listOf(true, false)) {
            Server().use { server ->
                val c = connection(server, host = if (trusted) "wrong.fixture.test" else "media.fixture.test", trusted = trusted)
                try {
                    val error = runCatching { c.responseCode }.exceptionOrNull()
                    assertTrue(error is IOException)
                    assertNull(error!!.cause)
                    assertFalse(error.toString().contains("fixture.test"))
                    assertEquals(0, server.hits.get())
                } finally { c.disconnect() }
            }
        }
    }

    @Test fun differentDnsSelectionCannotBypassCapturedSocketTargets() {
        Server().use { server ->
            val c = ArtworkOnlyConnection(URI("https://media.fixture.test:${server.port}/frame"), setOf(loopback), { true }) { _, sockets ->
                isolatedScopedClient(object : Dns {
                    override fun lookup(hostname: String) = listOf(InetAddress.getByName("127.0.0.2"))
                }, sockets)
                    .sslSocketFactory(server.context.socketFactory, server.trust)
            }.apply { connectTimeout = 1000; readTimeout = 1000 }
            try {
                assertTrue(runCatching { c.responseCode }.exceptionOrNull() is IOException)
                assertEquals(0, server.accepts.get())
            } finally { c.disconnect() }
        }
    }

    @Test fun disconnectedOrInvalidatedConnectionCannotOpenOrPublish() {
        Server().use { server ->
            var live = true
            val c = connection(server, live = { live })
            live = false
            try {
                assertTrue(runCatching { c.responseCode }.isFailure)
                assertEquals(0, server.accepts.get())
                c.disconnect()
                live = true
                assertTrue(runCatching { c.responseCode }.isFailure)
                assertEquals(0, server.accepts.get())
            } finally { c.disconnect() }
        }
    }

    @Test fun disconnectInterruptsActualBlockedBodyRead() {
        Server(blockBody = true).use { server ->
            val c = connection(server)
            val done = CountDownLatch(1)
            val error = AtomicReference<Throwable>()
            val worker = Thread {
                try { c.inputStream.read(); error.set(AssertionError("Unexpected completed body")) }
                catch (e: Throwable) { error.set(e) }
                finally { done.countDown() }
            }
            try {
                worker.start()
                assertTrue(server.received.await(5, TimeUnit.SECONDS))
                c.disconnect()
                assertTrue(done.await(5, TimeUnit.SECONDS))
                assertTrue(error.get() is IOException)
            } finally { c.disconnect(); server.release.countDown(); worker.join(5000) }
        }
    }

    private fun connection(server: Server, host: String = "media.fixture.test", path: String = "/frame",
                           trusted: Boolean = true, live: () -> Boolean = { true }) =
        ArtworkOnlyConnection(URI("https://$host:${server.port}$path"), setOf(loopback), live) { dns, sockets ->
            isolatedScopedClient(dns, sockets).apply {
                if (trusted) sslSocketFactory(server.context.socketFactory, server.trust)
            }
        }.apply { connectTimeout = 5000; readTimeout = 5000 }

    private class Server(private val blockBody: Boolean = false) : Closeable {
        val context: SSLContext
        val trust: X509TrustManager
        private val listener: SSLServerSocket
        val accepts = AtomicInteger()
        val hits = AtomicInteger()
        val request = AtomicReference<String>()
        val headers = AtomicReference<Map<String, String>>()
        val sni = AtomicReference<String>()
        val peer = AtomicReference<InetAddress>()
        val received = CountDownLatch(1)
        val release = CountDownLatch(1)
        private val worker: Thread
        val port get() = listener.localPort

        init {
            val store = KeyStore.getInstance("PKCS12")
            java.util.Base64.getDecoder().decode(SCOPED_TLS_FIXTURE).inputStream().use {
                store.load(it, "scoped-fixture".toCharArray())
            }
            val keys = KeyManagerFactory.getInstance("SunX509", "SunJSSE").apply { init(store, "scoped-fixture".toCharArray()) }
            trust = TrustManagerFactory.getInstance("SunX509", "SunJSSE").apply { init(store) }
                .trustManagers.filterIsInstance<X509TrustManager>().single()
            context = SSLContext.getInstance("TLS", "SunJSSE").apply { init(keys.keyManagers, arrayOf(trust), null) }
            listener = context.serverSocketFactory.createServerSocket() as SSLServerSocket
            listener.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
            worker = Thread {
                try {
                    (listener.accept() as SSLSocket).use { socket ->
                        accepts.incrementAndGet()
                        socket.soTimeout = 5000
                        socket.startHandshake()
                        peer.set(socket.inetAddress)
                        sni.set(((socket.session as ExtendedSSLSession).requestedServerNames.firstOrNull() as? SNIHostName)?.asciiName)
                        val reader = socket.inputStream.bufferedReader()
                        request.set(reader.readLine() ?: return@use)
                        val fields = mutableMapOf<String, String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            fields[line.substringBefore(':').lowercase()] = line.substringAfter(':').trim()
                        }
                        headers.set(fields)
                        hits.incrementAndGet()
                        socket.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: 7\r\nConnection: close\r\n\r\n".toByteArray())
                        socket.outputStream.flush()
                        received.countDown()
                        if (blockBody) release.await(6, TimeUnit.SECONDS)
                        else {
                            socket.outputStream.write("fixture".toByteArray())
                            socket.outputStream.flush()
                        }
                    }
                } catch (_: Exception) { /* Expected TLS rejection/closed fixture listener. */ }
            }.apply { isDaemon = true; start() }
        }

        override fun close() {
            release.countDown()
            listener.close()
            worker.join(7000)
        }
    }
}
