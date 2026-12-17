package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Deterministic adapter hooks: disconnect/cancellation calls, NOT real socket cancellation proof. */
class ScopedTransportCancellationTest {
    private val wall = 10_000L
    private val url = "https://media.fixture.test/video.mp4"
    private val lease = ScopedAuthorityLease("lease", "nonce",
        AnimeEpisodeIdentity("https://provider.fixture.test", "anime", "meta", "video"),
        "revision", "digest", "https://provider.fixture.test", setOf("media.fixture.test"),
        expiresAtMillis = wall + 1000)

    @Before fun setup() { PlaybackHostRegistry.clear(); assertTrue(PlaybackHostRegistry.registerScope(lease, wall) { 100 }) }
    @After fun cleanup() = PlaybackHostRegistry.clear()
    private fun revoke() { PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce, wall) }
    private fun scope(target: String = url, role: ScopedRequestRole = ScopedRequestRole.MEDIA) =
        requireNotNull(ScopedTransportPolicy.create(lease, target, role) { wall })

    private class Connection(
        url: URL, val preparing: () -> Unit = {}, val responding: () -> Unit = {}, val reading: () -> Unit = {},
        val disconnecting: () -> Unit = {},
        val describing: () -> Unit = {},
    ) : HttpsURLConnection(url) {
        var disconnected = false
        var responses = 0
        var reads = 0
        override fun connect() = Unit
        override fun disconnect() { disconnected = true; disconnecting() }
        override fun usingProxy() = false
        override fun setRequestProperty(key: String, value: String) {
            if (key == "Connection") preparing()
        }
        override fun getResponseCode(): Int { responses++; responding(); return 200 }
        override fun getContentType(): String { describing(); return "application/json" }
        override fun getContentLengthLong() = 2L
        override fun getInputStream() = object : InputStream() {
            override fun read(): Int = error("Use bounded buffer read")
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                reads++
                reading()
                if (reads > 1) return -1
                buffer[offset] = '{'.code.toByte(); buffer[offset + 1] = '}'.code.toByte()
                return 2
            }
        }
        override fun getCipherSuite() = "fixture-not-TLS"
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates(): Array<Certificate> = emptyArray()
    }

    private fun cancelled(block: suspend () -> Unit) {
        try { runBlocking { block() }; fail("Stale work must be cancelled, not published") }
        catch (_: CancellationException) {}
    }

    private suspend fun fetch(transport: BoundedPlaybackTransport, scope: ScopedTransportPolicy?, target: String = url) =
        transport.fetch(PlaybackUrlPolicy(setOf("media.fixture.test", "provider.fixture.test")) {
            listOf("93.184.216.34")
        }, target, emptyMap(), "application/json", maxBodyBytes = 32, scope = scope)

    @Test fun revokeDuringDnsPreparationPreventsConnectionCreation() {
        val scope = scope()
        var opens = 0
        val transport = fixtureBoundedTransport({ revoke(); listOf("93.184.216.34") }) {
            opens++; Connection(it)
        }
        cancelled { fetch(transport, scope) }
        assertEquals(0, opens)
    }

    @Test fun revokeWhileFactoryReturnsClosesLateConnectionWithoutResponse() {
        val scope = scope()
        val connection = Connection(URL(url))
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { revoke(); connection }
        cancelled { fetch(transport, scope) }
        assertTrue(connection.disconnected); assertEquals(0, connection.responses)
    }

    @Test fun revokeDuringConnectionPreparationPreventsHttpRequest() {
        val scope = scope()
        val connection = Connection(URL(url), preparing = ::revoke)
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { connection }
        cancelled { fetch(transport, scope) }
        assertTrue(connection.disconnected); assertEquals(0, connection.responses)
    }

    @Test fun revokeDuringResponseHandlingClosesConnectionAndDropsResponse() {
        val scope = scope()
        val connection = Connection(URL(url), responding = ::revoke)
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { connection }
        cancelled { fetch(transport, scope) }
        assertTrue(connection.disconnected); assertEquals(0, connection.reads)
    }

    @Test fun revokeDuringBodyReadCannotPublishAlreadyReturnedBytes() {
        val scope = scope()
        val connection = Connection(URL(url), reading = ::revoke)
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { connection }
        cancelled { fetch(transport, scope) }
        assertTrue(connection.disconnected); assertEquals(1, connection.reads)
    }

    @Test fun explicitDiscoveryScopeIsRetainedThroughResponseReading() {
        val endpoint = "https://provider.fixture.test/stream/anime/video.json"
        val scope = scope(endpoint, ScopedRequestRole.DISCOVERY)
        val connection = Connection(URL(endpoint), reading = ::revoke)
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { connection }
        cancelled { fetch(transport, scope, endpoint) }
        assertTrue(connection.disconnected); assertEquals(1, connection.reads)
    }

    @Test fun callerCancellationPreventsPublicationEvenWhenResponseGetterReturnsSuccess() {
        val scope = scope()
        lateinit var connection: Connection
        cancelled {
            val caller = kotlin.coroutines.coroutineContext
            connection = Connection(URL(url), responding = { caller.cancel() })
            val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { connection }
            fetch(transport, scope)
        }
        assertTrue(connection.disconnected)
    }

    @Test fun concurrentRevokeDisconnectsBlockedResponseGetterWithoutWaitingForItsThread() {
        val scope = scope()
        val entered = CountDownLatch(1)
        val disconnected = CountDownLatch(1)
        val outcome = AtomicReference<Throwable>()
        val connection = Connection(URL(url), responding = {
            entered.countDown()
            check(disconnected.await(5, TimeUnit.SECONDS)) { "Cancellation did not disconnect blocked fixture" }
        }, disconnecting = { disconnected.countDown() })
        val worker = Thread {
            try {
                runBlocking {
                    fetch(fixtureBoundedTransport({ listOf("93.184.216.34") }) { connection }, scope)
                }
                outcome.set(AssertionError("Cancelled response published"))
            } catch (error: Throwable) { outcome.set(error) }
        }
        worker.start()
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            revoke()
            worker.join(5000)
            assertFalse("Blocked fixture did not finish", worker.isAlive)
            assertTrue(outcome.get() is CancellationException)
            assertTrue(connection.disconnected)
        } finally { disconnected.countDown(); worker.join(5000) }
    }

    @Test fun revokeDuringResponseMetadataCannotPublishPreflightSuccess() {
        val scope = scope()
        val connection = Connection(URL(url), describing = ::revoke)
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { connection }
        cancelled {
            transport.fetch(PlaybackUrlPolicy(lease.mediaHosts) { listOf("93.184.216.34") },
                url, emptyMap(), "video/*", scope = scope)
        }
        assertTrue(connection.disconnected)
    }
}
