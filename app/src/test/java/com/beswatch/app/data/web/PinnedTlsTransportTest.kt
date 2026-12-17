package com.beswatch.app.data.web

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * POC-02B.1 deterministic pinning proof: the transport's TCP connection goes to the pinned
 * [PinnedRequest.address], while the TLS layer receives the original host for SNI, Host header and
 * HTTPS endpoint identification. A recording SSL socket factory captures those inputs; no real TLS
 * handshake or network host is involved (device real-HTTPS remains BLOCKED/NOT RUN).
 */
class PinnedTlsTransportTest {

    private class Recorder {
        var host: String? = null
        var port: Int = 0
        var parameters: SSLParameters? = null
        var requestText: String = ""
    }

    @Test fun transportConnectsToThePinnedAddressAndKeepsSniHostAndEndpointVerification() = runBlocking {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val recorder = Recorder()
        val factory = RecordingSslSocketFactory(
            response = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 5\r\n\r\nhello",
            recorder = recorder,
        )
        val transport = PinnedHttpsAnalysisTransport(factory)
        val pinned = PinnedRequest(
            host = "localhost",
            port = listener.localPort,
            address = InetAddress.getByName("127.0.0.1"),
            pathAndQuery = "/page?q=1",
            connectTimeoutMillis = 5_000,
            readTimeoutMillis = 5_000,
            maxBytes = 1_000,
        )
        try {
            val accepted = async(Dispatchers.IO) { listener.accept() }
            val response = transport.get(pinned)
            val peer = accepted.await()

            assertEquals(200, response.statusCode)
            assertEquals("hello", response.body.toString(Charsets.UTF_8))
            assertEquals("127.0.0.1", peer.inetAddress.hostAddress)
            assertEquals("localhost", recorder.host)
            assertEquals(listener.localPort, recorder.port)
            val parameters = requireNotNull(recorder.parameters)
            assertEquals("HTTPS", parameters.endpointIdentificationAlgorithm)
            assertEquals(
                "localhost",
                (parameters.serverNames.single() as SNIHostName).asciiName,
            )
            assertTrue(recorder.requestText.startsWith("GET /page?q=1 HTTP/1.1\r\n"))
            assertTrue(recorder.requestText.contains("Host: localhost\r\n"))
            peer.close()
        } finally {
            listener.close()
        }
    }

    private class RecordingSslSocketFactory(
        private val response: String,
        private val recorder: Recorder,
    ) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = emptyArray()
        override fun getSupportedCipherSuites(): Array<String> = emptyArray()

        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket {
            recorder.host = host
            recorder.port = port
            return RecordingSslSocket(s, response, recorder)
        }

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

    private class RecordingSslSocket(
        private val delegate: Socket,
        private val response: String,
        private val recorder: Recorder,
    ) : SSLSocket() {
        private var parameters = SSLParameters()
        private val request = ByteArrayOutputStream()

        override fun getInputStream() = ByteArrayInputStream(response.toByteArray(Charsets.UTF_8))
        override fun getOutputStream(): OutputStream = object : OutputStream() {
            override fun write(b: Int) = request.write(b)
            override fun write(b: ByteArray, off: Int, len: Int) = request.write(b, off, len)
            override fun flush() {
                recorder.requestText = request.toString(Charsets.UTF_8.name())
            }
        }

        override fun close() {
            delegate.close()
        }

        override fun getSSLParameters(): SSLParameters = parameters
        override fun setSSLParameters(parameters: SSLParameters) {
            this.parameters = parameters
            recorder.parameters = parameters
        }

        override fun startHandshake() = Unit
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
