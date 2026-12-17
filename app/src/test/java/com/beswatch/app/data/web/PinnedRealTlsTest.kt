package com.beswatch.app.data.web

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import javax.net.ssl.SSLException

/**
 * Local real-TLS proof with a controlled loopback server and committed self-signed test certificate.
 * JSSE is pinned to SunJSSE so Conscrypt's Java7ExtendedSSLSession cannot break SNI observation.
 * Strict, no retries/sleeps: valid hostname must return exactly 200 + body + recorded peer + SNI
 * Observed("localhost"); mismatch must fail with a real TLS SSLException while the pinned peer
 * stays 127.0.0.1. This is a local fixture only, not TV/Pixel proof.
 */
class PinnedRealTlsTest {

    @Test fun validHostnameSucceedsAndMismatchedHostnameFailsTlsVerification() = runBlocking {
        val server = LocalHttpsAnalysisServer()
        try {
            assertSunJssE(server)
            val transport = PinnedHttpsAnalysisTransport(server.clientSslContext.socketFactory)
            val pinned = PinnedRequest(
                host = "localhost",
                port = server.port,
                address = InetAddress.getByName("127.0.0.1"),
                pathAndQuery = "/page",
                connectTimeoutMillis = 10_000,
                readTimeoutMillis = 10_000,
                maxBytes = 1_000_000,
                deadlineNanos = System.nanoTime() + 30_000_000_000,
            )
            val response = try {
                transport.get(pinned)
            } catch (failure: Exception) {
                throw AssertionError(
                    "valid hostname TLS failed: $failure; exchangeError=${server.lastError.get()}\n" +
                        server.lastErrorTrace.get(),
                    failure,
                )
            }
            assertEquals(200, response.statusCode)
            assertTrue(response.body.toString(Charsets.UTF_8).contains("pinned"))
            assertEquals("127.0.0.1", server.lastPeer.get())
            assertNull("no exchange error on a valid exchange", server.lastError.get())
            when (val sni = server.sniObservation.get()) {
                is SniObservation.Observed -> assertEquals("localhost", sni.host)
                is SniObservation.NotObserved -> throw AssertionError(
                    "SNI not observed; cause=${sni.cause}\n${sni.trace}",
                    sni.cause,
                )
                null -> throw AssertionError("SNI observation missing")
            }
            println(
                "TLS-EVIDENCE serverProvider=${server.serverProviderName} " +
                    "clientProvider=${server.clientProviderName} " +
                    "sessionClass=${server.lastSessionClass.get()} " +
                    "sni=${server.lastSni.get()} peer=${server.lastPeer.get()}",
            )

            val mismatch = runCatching {
                transport.get(pinned.copy(host = "other.localhost"))
            }.exceptionOrNull()
            assertTrue(
                "mismatched cert/hostname must fail with a TLS verification error, got $mismatch",
                mismatch is SSLException || mismatch?.cause is SSLException,
            )
            assertEquals("127.0.0.1", server.lastPeer.get())
        } finally {
            server.close()
        }
    }

    private fun assertSunJssE(server: LocalHttpsAnalysisServer) {
        assertEquals("SunJSSE", server.serverProviderName)
        assertEquals("SunJSSE", server.clientProviderName)
    }
}

