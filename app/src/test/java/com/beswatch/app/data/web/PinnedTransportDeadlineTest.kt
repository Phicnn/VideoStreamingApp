package com.beswatch.app.data.web

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * POC-02B.1 deadline/cancellation proof over a real pinned TCP connection with a deterministic
 * plain-TCP TLS layer (recording factory). Proves: slow-drip bodies cannot outlive the total
 * deadline (per-read deadline checks), and cancellation closes a blocked read socket promptly.
 * Real-certificate TLS verification/device networking remains BLOCKED/NOT RUN (no controlled host).
 */
class PinnedTransportDeadlineTest {

    @Test fun slowDripBodyCannotOutliveTheTotalDeadline() = runBlocking {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val server = Thread {
            runCatching {
                listener.accept().use { socket ->
                    val reader = socket.inputStream.bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val out = socket.outputStream
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 200\r\n\r\n".toByteArray())
                    out.flush()
                    repeat(200) {
                        out.write('x'.code)
                        out.flush()
                        Thread.sleep(20)
                    }
                }
            }
        }.apply { isDaemon = true; start() }
        try {
            val transport = PinnedHttpsAnalysisTransport(PlainTcpSslSocketFactory())
            val started = System.nanoTime()
            val pinned = PinnedRequest(
                host = "localhost",
                port = listener.localPort,
                address = InetAddress.getByName("127.0.0.1"),
                pathAndQuery = "/drip",
                connectTimeoutMillis = 5_000,
                readTimeoutMillis = 5_000,
                maxBytes = 1_000,
                deadlineNanos = System.nanoTime() + 300_000_000,
            )
            try {
                transport.get(pinned)
                fail("slow-drip body must not succeed after the total deadline")
            } catch (_: SocketTimeoutException) {
                // expected: deadline enforced per read
            }
            val elapsedMillis = (System.nanoTime() - started) / 1_000_000
            assertTrue("deadline exceeded by too much: ${elapsedMillis}ms", elapsedMillis < 3_000)
        } finally {
            listener.close()
            server.interrupt()
        }
    }

    @Test fun cancellationClosesASocketBlockedInRead() = runBlocking {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val accepted = CountDownLatch(1)
        val peerSawClose = AtomicBoolean(false)
        val server = Thread {
            runCatching {
                listener.accept().use { socket ->
                    accepted.countDown()
                    // Never respond: the client must cancel and close this blocked read. Drain the
                    // request bytes first so only an actual close ends the read loop.
                    socket.soTimeout = 5_000
                    val closed = try {
                        val buffer = ByteArray(256)
                        while (socket.inputStream.read(buffer) >= 0) {
                            // discard request bytes
                        }
                        true
                    } catch (_: SocketTimeoutException) {
                        false
                    } catch (_: Exception) {
                        true // reset/close is also an observed close
                    }
                    peerSawClose.set(closed)
                }
            }
        }.apply { isDaemon = true; start() }
        try {
            val transport = PinnedHttpsAnalysisTransport(PlainTcpSslSocketFactory())
            val pinned = PinnedRequest(
                host = "localhost",
                port = listener.localPort,
                address = InetAddress.getByName("127.0.0.1"),
                pathAndQuery = "/hang",
                connectTimeoutMillis = 5_000,
                readTimeoutMillis = 60_000,
                maxBytes = 1_000,
                deadlineNanos = System.nanoTime() + 60_000_000_000,
            )
            val request = async(Dispatchers.IO) { runCatching { transport.get(pinned) } }
            assertTrue("server never accepted", accepted.await(5, TimeUnit.SECONDS))
            delay(100)
            withTimeout(3_000) { request.cancelAndJoin() }
            assertTrue("cancelled request should not return a success", request.isCancelled || request.getCompleted().isFailure)
            val deadline = System.currentTimeMillis() + 3_000
            while (System.currentTimeMillis() < deadline && !peerSawClose.get()) delay(50)
            assertTrue("cancellation must close the socket", peerSawClose.get())
        } finally {
            listener.close()
            server.interrupt()
        }
    }

    @Test fun slowChunkedBodyCannotOutliveTheTotalDeadline() = runBlocking {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val server = Thread {
            runCatching {
                listener.accept().use { socket ->
                    val reader = socket.inputStream.bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val out = socket.outputStream
                    out.write(
                        "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nTransfer-Encoding: chunked\r\n\r\n"
                            .toByteArray(),
                    )
                    out.write("5\r\nhello\r\n".toByteArray())
                    out.flush()
                    Thread.sleep(2_000) // next chunk never arrives within the deadline
                }
            }
        }.apply { isDaemon = true; start() }
        try {
            val transport = PinnedHttpsAnalysisTransport(PlainTcpSslSocketFactory())
            val started = System.nanoTime()
            val pinned = PinnedRequest(
                host = "localhost",
                port = listener.localPort,
                address = InetAddress.getByName("127.0.0.1"),
                pathAndQuery = "/chunked",
                connectTimeoutMillis = 5_000,
                readTimeoutMillis = 5_000,
                maxBytes = 1_000,
                deadlineNanos = System.nanoTime() + 300_000_000,
            )
            try {
                transport.get(pinned)
                fail("slow chunked body must not succeed after the total deadline")
            } catch (_: SocketTimeoutException) {
                // expected: per-read deadline enforcement
            }
            val elapsedMillis = (System.nanoTime() - started) / 1_000_000
            assertTrue("chunked body exceeded deadline by too much: ${elapsedMillis}ms", elapsedMillis < 2_000)
        } finally {
            listener.close()
            server.interrupt()
        }
    }

    @Test fun cancellationDuringTlsHandshakeIsPromptAndClosesTheSocket() = runBlocking {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val accepted = CountDownLatch(1)
        val peerSawClose = AtomicBoolean(false)
        val server = Thread {
            runCatching {
                listener.accept().use { socket ->
                    accepted.countDown()
                    socket.soTimeout = 5_000
                    val closed = try {
                        val buffer = ByteArray(256)
                        while (socket.inputStream.read(buffer) >= 0) {
                            // drain
                        }
                        true
                    } catch (_: SocketTimeoutException) {
                        false
                    } catch (_: Exception) {
                        true
                    }
                    peerSawClose.set(closed)
                }
            }
        }.apply { isDaemon = true; start() }
        try {
            val transport = PinnedHttpsAnalysisTransport(HandshakeBlockingSslSocketFactory())
            val pinned = PinnedRequest(
                host = "localhost",
                port = listener.localPort,
                address = InetAddress.getByName("127.0.0.1"),
                pathAndQuery = "/handshake",
                connectTimeoutMillis = 5_000,
                readTimeoutMillis = 60_000,
                maxBytes = 1_000,
                deadlineNanos = System.nanoTime() + 60_000_000_000,
            )
            val request = async(Dispatchers.IO) { runCatching { transport.get(pinned) } }
            assertTrue("server never accepted", accepted.await(5, TimeUnit.SECONDS))
            delay(100)
            withTimeout(2_000) { request.cancelAndJoin() }
            val deadline = System.currentTimeMillis() + 2_000
            while (System.currentTimeMillis() < deadline && !peerSawClose.get()) delay(50)
            assertTrue("cancellation must close the socket during handshake", peerSawClose.get())
        } finally {
            listener.close()
            server.interrupt()
        }
    }

    private class HandshakeBlockingSslSocketFactory : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = emptyArray()
        override fun getSupportedCipherSuites(): Array<String> = emptyArray()
        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
            HandshakeBlockingSslSocket(s)
        override fun createSocket(host: String?, port: Int): Socket = error("unused")
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            error("unused")
        override fun createSocket(host: InetAddress?, port: Int): Socket = error("unused")
        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int,
        ): Socket = error("unused")
    }

    private class HandshakeBlockingSslSocket(private val delegate: Socket) : SSLSocket() {
        private var parameters = SSLParameters()
        override fun getInputStream(): InputStream = delegate.inputStream
        override fun getOutputStream(): OutputStream = delegate.outputStream
        override fun close() = delegate.close()
        override fun getSSLParameters(): SSLParameters = parameters
        override fun setSSLParameters(parameters: SSLParameters) {
            this.parameters = parameters
        }
        override fun startHandshake() {
            Thread.sleep(1_500)
        }

        override fun setSoTimeout(timeout: Int) {
            delegate.soTimeout = timeout
        }

        override fun getSoTimeout(): Int = delegate.soTimeout

        override fun getSession(): SSLSession = throw UnsupportedOperationException("not used")
        override fun getSupportedCipherSuites(): Array<String> = emptyArray()
        override fun getEnabledCipherSuites(): Array<String> = emptyArray()
        override fun setEnabledCipherSuites(suites: Array<out String>?) = Unit
        override fun getSupportedProtocols(): Array<String> = emptyArray()
        override fun getEnabledProtocols(): Array<String> = emptyArray()
        override fun setEnabledProtocols(protocols: Array<out String>?) = Unit
        override fun addHandshakeCompletedListener(listener: HandshakeCompletedListener?) = Unit
        override fun removeHandshakeCompletedListener(listener: HandshakeCompletedListener?) = Unit
        override fun setUseClientMode(mode: Boolean) = Unit
        override fun getUseClientMode(): Boolean = true
        override fun setNeedClientAuth(need: Boolean) = Unit
        override fun getNeedClientAuth(): Boolean = false
        override fun setWantClientAuth(want: Boolean) = Unit
        override fun getWantClientAuth(): Boolean = false
        override fun setEnableSessionCreation(flag: Boolean) = Unit
        override fun getEnableSessionCreation(): Boolean = true
    }

    private class PlainTcpSslSocketFactory : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = emptyArray()
        override fun getSupportedCipherSuites(): Array<String> = emptyArray()
        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
            PlainTcpSslSocket(s)
        override fun createSocket(host: String?, port: Int): Socket = error("unused")
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            error("unused")
        override fun createSocket(host: InetAddress?, port: Int): Socket = error("unused")
        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int,
        ): Socket = error("unused")
    }

    private class PlainTcpSslSocket(private val delegate: Socket) : SSLSocket() {
        private var parameters = SSLParameters()
        override fun getInputStream(): InputStream = delegate.inputStream
        override fun getOutputStream(): OutputStream = delegate.outputStream
        override fun close() = delegate.close()
        override fun getSSLParameters(): SSLParameters = parameters
        override fun setSSLParameters(parameters: SSLParameters) {
            this.parameters = parameters
        }
        override fun startHandshake() = Unit

        override fun setSoTimeout(timeout: Int) {
            delegate.soTimeout = timeout
        }

        override fun getSoTimeout(): Int = delegate.soTimeout

        override fun getSession(): SSLSession = throw UnsupportedOperationException("not used")
        override fun getSupportedCipherSuites(): Array<String> = emptyArray()
        override fun getEnabledCipherSuites(): Array<String> = emptyArray()
        override fun setEnabledCipherSuites(suites: Array<out String>?) = Unit
        override fun getSupportedProtocols(): Array<String> = emptyArray()
        override fun getEnabledProtocols(): Array<String> = emptyArray()
        override fun setEnabledProtocols(protocols: Array<out String>?) = Unit
        override fun addHandshakeCompletedListener(listener: HandshakeCompletedListener?) = Unit
        override fun removeHandshakeCompletedListener(listener: HandshakeCompletedListener?) = Unit
        override fun setUseClientMode(mode: Boolean) = Unit
        override fun getUseClientMode(): Boolean = true
        override fun setNeedClientAuth(need: Boolean) = Unit
        override fun getNeedClientAuth(): Boolean = false
        override fun setWantClientAuth(want: Boolean) = Unit
        override fun getWantClientAuth(): Boolean = false
        override fun setEnableSessionCreation(flag: Boolean) = Unit
        override fun getEnableSessionCreation(): Boolean = true
    }
}

