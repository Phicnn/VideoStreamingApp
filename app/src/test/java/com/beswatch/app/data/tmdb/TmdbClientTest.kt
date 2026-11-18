package com.beswatch.app.data.tmdb

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.InputStream
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TmdbClientTest {
    @Test fun rateLimitRedirectAndHttpFailureNeverRetryOrExposeRequest() = runBlocking {
        for (status in listOf(302, 401, 403, 429, 503)) {
            var opened = 0
            lateinit var connection: TmdbConnection
            val client = TmdbClient("fixture-token", "fixture-key", { url ->
                opened++; TmdbConnection(url, status = status).also { connection = it }
            })
            val error = runCatching { client.get("search/movie", emptyMap()) }.exceptionOrNull() as TmdbRequestFailure
            assertEquals(if (status == 429) TmdbFailure.RATE_LIMIT else TmdbFailure.HTTP, error.kind)
            assertEquals(1, opened); assertFalse(connection.instanceFollowRedirects); assertTrue(connection.disconnected)
            assertFalse(error.toString().contains("fixture")); assertFalse(error.toString().contains("http")); assertNull(error.cause)
        }
    }

    @Test fun malformedOversizedAndNetworkResponsesAreSanitized() = runBlocking {
        for (body in listOf("broken JSON", "x".repeat(1024 * 1024 + 1))) {
            var read = false
            val client = TmdbClient("", "fixture-key", { url -> object : TmdbConnection(url, body) {
                override fun getInputStream(): InputStream { read = true; return super.getInputStream() }
            } })
            val error = runCatching { client.get("search/movie", emptyMap()) }.exceptionOrNull() as TmdbRequestFailure
            assertEquals(TmdbFailure.INVALID_RESPONSE, error.kind)
            if (body.length > 1024 * 1024) assertFalse(read)
        }
        val client = TmdbClient("", "fixture-key", { throw java.io.IOException("request contains api_key=fixture-key") })
        val error = runCatching { client.get("search/movie", emptyMap()) }.exceptionOrNull() as TmdbRequestFailure
        assertEquals(TmdbFailure.NETWORK, error.kind)
        assertFalse(error.toString().contains("api_key")); assertNull(error.cause)
    }

    @Test fun unknownContentLengthIsStillBoundedDuringRead() = runBlocking {
        val client = TmdbClient("fixture-token", "", { url -> object : TmdbConnection(url, "x".repeat(1024 * 1024 + 1)) {
            override fun getContentLengthLong() = -1L
        } })
        val error = runCatching { client.get("search/movie", emptyMap()) }.exceptionOrNull() as TmdbRequestFailure
        assertEquals(TmdbFailure.INVALID_RESPONSE, error.kind)
    }

    @Test fun cancellationDisconnectsAndPropagatesWhileOwnDeadlineIsSanitized() = runBlocking {
        for (deadline in listOf(false, true)) {
            val entered = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            lateinit var connection: TmdbConnection
            val client = TmdbClient("fixture-token", "", { url -> object : TmdbConnection(url) {
                override fun getInputStream(): InputStream = object : InputStream() {
                    override fun read(): Int { entered.complete(Unit); release.await(3, TimeUnit.SECONDS); return -1 }
                    override fun read(bytes: ByteArray, offset: Int, length: Int) = read()
                }
                override fun disconnect() { super.disconnect(); release.countDown() }
            }.also { connection = it } }, deadlineMillis = if (deadline) 100 else 5000)
            val task = async(Dispatchers.Default) { runCatching { client.get("search/movie", emptyMap()) } }
            withTimeout(2000) { entered.await() }
            if (deadline) {
                val error = withTimeout(2000) { task.await() }.exceptionOrNull() as TmdbRequestFailure
                assertEquals(TmdbFailure.TIMEOUT, error.kind)
            } else {
                task.cancelAndJoin(); assertTrue(task.isCancelled)
            }
            assertTrue(connection.disconnected)
        }
    }

    @Test fun invalidPathsAndHeaderControlsNeverOpenConnections() = runBlocking {
        var opened = 0
        val client = TmdbClient("bad\r\ntoken", "", { opened++; TmdbConnection(it) })
        assertFalse(client.configured)
        assertTrue(runCatching { client.get("search/movie", emptyMap()) }.isFailure)
        val valid = TmdbClient("fixture-token", "", { opened++; TmdbConnection(it) })
        assertTrue(runCatching { valid.get("../private", emptyMap()) }.isFailure)
        assertEquals(0, opened)
    }
}
