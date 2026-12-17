package com.beswatch.app.data.web

import java.io.Closeable
import java.net.InetAddress
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.ExtendedSSLSession
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory

/** SNI observation is isolated from the HTTP exchange; failures are recorded, never fatal. */
sealed class SniObservation {
    data class Observed(val host: String) : SniObservation()
    data class NotObserved(val cause: Throwable?, val trace: String) : SniObservation()
}

/**
 * Controlled loopback HTTPS server for the local real-TLS proof.
 *
 * JSSE providers are pinned explicitly to `SunJSSE` so a globally installed Conscrypt
 * `OpenSSLProvider` (Robolectric 4.12.2 + mockable android.jar) cannot turn the session into
 * `Java7ExtendedSSLSession`, whose inherited plural `requestedServerNames()` throws
 * `UnsupportedOperationException` on JDK 17. SNI observation has its own try/catch and can never
 * abort the HTTP exchange: after a successful handshake the server always attempts a 200 response.
 */
class LocalHttpsAnalysisServer(
    private val body: String = "<html>pinned</html>",
) : Closeable {

    private val serverSocket: SSLServerSocket
    private val acceptThread: Thread
    private val trustContext: SSLContext

    val serverProviderName: String
    val clientProviderName: String
    val lastSni = AtomicReference<String?>(null)
    val lastPeer = AtomicReference<String?>(null)
    val lastSessionClass = AtomicReference<String?>(null)
    val lastError = AtomicReference<Throwable?>(null)
    val lastErrorTrace = AtomicReference<String?>(null)
    val sniObservation = AtomicReference<SniObservation?>(null)
    val hits = AtomicInteger()
    val port: Int

    val clientSslContext: SSLContext get() = trustContext

    init {
        val keyStoreStream = LocalHttpsAnalysisServer::class.java
            .getResourceAsStream("/poc02b/keystore.p12") ?: error("Missing test keystore")
        val keyStore = KeyStore.getInstance("PKCS12").apply {
            keyStoreStream.use { load(it, PASSWORD.toCharArray()) }
        }
        val keyManagers = KeyManagerFactory.getInstance("SunX509", "SunJSSE").run {
            init(keyStore, PASSWORD.toCharArray())
            keyManagers
        }
        val trustManagers = TrustManagerFactory.getInstance("SunX509", "SunJSSE").run {
            init(keyStore)
            trustManagers
        }
        val serverContext = SSLContext.getInstance("TLS", "SunJSSE").apply {
            init(keyManagers, null, null)
        }
        trustContext = SSLContext.getInstance("TLS", "SunJSSE").apply {
            init(null, trustManagers, null)
        }
        serverProviderName = serverContext.provider.name
        clientProviderName = trustContext.provider.name
        serverSocket = serverContext.serverSocketFactory
            .createServerSocket(0, 20, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        port = serverSocket.localPort
        acceptThread = Thread(::acceptLoop, "poc02b-real-tls-server").apply {
            isDaemon = true
            start()
        }
    }

    private fun acceptLoop() {
        while (!serverSocket.isClosed) {
            val socket = try {
                serverSocket.accept() as SSLSocket
            } catch (_: Exception) {
                return
            }
            handle(socket)
        }
    }

    private fun handle(socket: SSLSocket) {
        socket.use { ssl ->
            try {
                ssl.soTimeout = 30_000
                ssl.startHandshake()
            } catch (failure: Throwable) {
                recordExchangeError(failure)
                return@use
            }
            lastPeer.set(ssl.inetAddress.hostAddress)
            val session = runCatching { ssl.session }.getOrNull()
            lastSessionClass.set(session?.javaClass?.name)
            if (session != null) observeSni(session) else {
                sniObservation.set(SniObservation.NotObserved(null, "session unavailable after handshake"))
            }
            try {
                val reader = ssl.inputStream.bufferedReader()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }
                hits.incrementAndGet()
                val bytes = body.toByteArray(Charsets.UTF_8)
                ssl.outputStream.write(
                    ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                        "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray(),
                )
                ssl.outputStream.write(bytes)
                ssl.outputStream.flush()
                runCatching { ssl.shutdownOutput() }
            } catch (failure: Throwable) {
                recordExchangeError(failure)
            }
        }
    }

    /** SNI observation never affects the exchange; its failure is recorded as evidence. */
    private fun observeSni(session: SSLSession) {
        try {
            val names = (session as? ExtendedSSLSession)?.requestedServerNames
            val host = (names?.firstOrNull() as? SNIHostName)?.asciiName
            lastSni.set(host)
            sniObservation.set(
                if (host != null) {
                    SniObservation.Observed(host)
                } else {
                    SniObservation.NotObserved(null, "session exposed no SNI host name")
                },
            )
        } catch (failure: Throwable) {
            sniObservation.set(SniObservation.NotObserved(failure, failure.stackTraceToString()))
        }
    }

    private fun recordExchangeError(failure: Throwable) {
        lastError.set(failure)
        lastErrorTrace.set(failure.stackTraceToString())
    }

    fun url(host: String = "localhost"): String = "https://$host:$port/page"

    override fun close() {
        runCatching { serverSocket.close() }
        acceptThread.interrupt()
    }

    private companion object {
        private const val PASSWORD = "poc02bpass"
    }
}
