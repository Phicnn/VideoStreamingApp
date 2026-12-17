package com.beswatch.app.data.web

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * Deterministic security matrix for the pinned analysis fetcher. The transport is injected and
 * records the exact [PinnedRequest] (host + validated address), which is the fetcher-level pinning
 * proof; the real TLS peer/SNI proof lives in [PinnedTlsTransportTest]. No public host is contacted.
 */
class ControlledHttpsPageFetcherTest {

    private val requests = mutableListOf<PinnedRequest>()

    private fun addr(value: String): InetAddress = InetAddress.getByName(value)

    private fun fetcher(
        response: suspend (PinnedRequest) -> AnalysisHttpResponse,
        resolver: suspend (String) -> List<InetAddress> = { listOf(addr("93.184.216.34")) },
        host: String = "fixture.example",
        maxRedirects: Int = 3,
        maxBytes: Int = 1_000,
        totalDeadlineMillis: Long = 15_000,
    ) = ControlledHttpsPageFetcher(
        allowedHosts = setOf(host),
        transport = object : AnalysisHttpTransport {
            override suspend fun get(request: PinnedRequest): AnalysisHttpResponse {
                requests += request
                return response(request)
            }
        },
        hostResolver = resolver,
        maxRedirects = maxRedirects,
        maxBytes = maxBytes,
        totalDeadlineMillis = totalDeadlineMillis,
    )

    private fun bodyResponse(body: String, contentType: String? = "text/html; charset=utf-8") =
        AnalysisHttpResponse(200, contentType, null, body.toByteArray())

    private fun failureOf(block: suspend () -> FetchedPage): PageFetchFailure = runBlocking {
        try {
            block()
            error("Beklenen hata oluşmadı")
        } catch (failure: PageFetchException) {
            failure.failure
        }
    }

    /** The request carries the original host for SNI/Host and the exact validated address. */
    @Test fun fetcherPinsTheValidatedAddressAndOriginalHost() = runBlocking {
        val page = fetcher({ bodyResponse("<html><h1>Film</h1></html>") })
            .fetch("https://fixture.example/film/a/?x=1")

        assertTrue(page.body.contains("Film"))
        assertEquals("https://fixture.example/film/a/?x=1", page.finalUrl)
        val request = requests.single()
        assertEquals("fixture.example", request.host)
        assertEquals(443, request.port)
        assertEquals(addr("93.184.216.34"), request.address)
        assertEquals("/film/a/?x=1", request.pathAndQuery)
    }

    @Test fun redirectsAreFollowedPerHopAndRevalidated() = runBlocking {
        val page = fetcher({ request ->
            if (request.pathAndQuery.startsWith("/go")) {
                AnalysisHttpResponse(302, "text/html", "/page", ByteArray(0))
            } else {
                bodyResponse("<html>page</html>")
            }
        }).fetch("https://fixture.example/go")

        assertEquals("https://fixture.example/page", page.finalUrl)
        assertEquals(listOf("/go", "/page"), requests.map { it.pathAndQuery })
        assertEquals(2, requests.size)
    }

    @Test fun everyRedirectHopRevalidatesTheResolvedAddress() {
        var hop = 0
        val failure = failureOf {
            fetcher(
                { request ->
                    if (request.pathAndQuery == "/go") {
                        AnalysisHttpResponse(302, "text/html", "/private", ByteArray(0))
                    } else {
                        bodyResponse("<html>private</html>")
                    }
                },
                resolver = {
                    hop++
                    if (hop == 1) listOf(addr("93.184.216.34")) else listOf(addr("10.0.0.7"))
                },
            ).fetch("https://fixture.example/go")
        }
        assertEquals(PageFetchFailure.UNSAFE_ADDRESS, failure)
        assertEquals("only the first hop may reach the transport", 1, requests.size)
    }

    @Test fun onlyHttpsAllowlistedDefaultPortShapedUrlsAreAccepted() {
        val stub = fetcher({ bodyResponse("<html></html>") })
        assertEquals(PageFetchFailure.INVALID_URL, failureOf { stub.fetch("http://fixture.example/page") })
        assertEquals(
            PageFetchFailure.INVALID_URL,
            failureOf { stub.fetch("https://user:pass@fixture.example/page") },
        )
        assertEquals(
            PageFetchFailure.INVALID_URL,
            failureOf { stub.fetch("https://fixture.example:8443/page") },
        )
        assertEquals(PageFetchFailure.HOST_NOT_ALLOWED, failureOf { stub.fetch("https://evil.example/page") })
    }

    @Test fun unsafeResolvedAddressIsRejectedBeforeTheTransportRuns() {
        for (address in listOf("10.0.0.1", "127.0.0.1", "169.254.1.1", "100.64.0.1", "::1")) {
            requests.clear()
            val failure = failureOf {
                fetcher({ bodyResponse("<html></html>") }, { listOf(addr(address)) })
                    .fetch("https://fixture.example/page")
            }
            assertEquals("$address must be rejected", PageFetchFailure.UNSAFE_ADDRESS, failure)
            assertTrue("$address must not reach the transport", requests.isEmpty())
        }
    }

    @Test fun malformedOrEmptyResolutionFailsClosed() {
        assertEquals(
            PageFetchFailure.UNSAFE_ADDRESS,
            failureOf { fetcher({ bodyResponse("<html></html>") }, { emptyList() }).fetch("https://fixture.example/page") },
        )
        assertEquals(
            PageFetchFailure.NETWORK,
            failureOf {
                fetcher({ bodyResponse("<html></html>") }, { error("dns down") })
                    .fetch("https://fixture.example/page")
            },
        )
    }

    @Test fun contentTypeSizeAndHttpErrorsAreBounded() {
        assertEquals(
            PageFetchFailure.UNSUPPORTED_CONTENT,
            failureOf { fetcher({ bodyResponse("text", "text/plain") }).fetch("https://fixture.example/plain") },
        )
        assertEquals(
            PageFetchFailure.TOO_LARGE,
            failureOf {
                fetcher({
                    AnalysisHttpResponse(200, "text/html", null, "x".repeat(4096).toByteArray(), truncated = true)
                }).fetch("https://fixture.example/big")
            },
        )
        assertEquals(
            PageFetchFailure.HTTP_ERROR,
            failureOf {
                fetcher({ AnalysisHttpResponse(500, "text/html", null, ByteArray(0)) })
                    .fetch("https://fixture.example/missing")
            },
        )
    }

    @Test fun redirectCapDisallowedHostAndDowngradeAreRejected() {
        assertEquals(
            PageFetchFailure.REDIRECT_LIMIT,
            failureOf {
                fetcher({ AnalysisHttpResponse(302, "text/html", "/next", ByteArray(0)) }, maxRedirects = 2)
                    .fetch("https://fixture.example/start")
            },
        )
        assertEquals(
            PageFetchFailure.HOST_NOT_ALLOWED,
            failureOf {
                fetcher({ AnalysisHttpResponse(302, "text/html", "https://evil.example/page", ByteArray(0)) })
                    .fetch("https://fixture.example/evil")
            },
        )
        assertEquals(
            PageFetchFailure.INVALID_URL,
            failureOf {
                fetcher({ AnalysisHttpResponse(302, "text/html", "http://fixture.example/page", ByteArray(0)) })
                    .fetch("https://fixture.example/downgrade")
            },
        )
    }

    @Test fun singleTotalDeadlineCoversSlowTransportAndDns() {
        val slowTransport = failureOf {
            fetcher(
                { delay(2_000); bodyResponse("<html></html>") },
                totalDeadlineMillis = 300,
            ).fetch("https://fixture.example/slow")
        }
        assertEquals(PageFetchFailure.TIMEOUT, slowTransport)

        val slowDns = failureOf {
            fetcher(
                { bodyResponse("<html></html>") },
                resolver = { delay(2_000); listOf(addr("93.184.216.34")) },
                totalDeadlineMillis = 300,
            ).fetch("https://fixture.example/slow-dns")
        }
        assertEquals(PageFetchFailure.TIMEOUT, slowDns)
    }

    @Test fun redirectChainConsumesTheSingleTotalDeadline() {
        val failure = failureOf {
            fetcher(
                {
                    delay(80)
                    AnalysisHttpResponse(302, "text/html", "/next", ByteArray(0))
                },
                maxRedirects = 10,
                totalDeadlineMillis = 250,
            ).fetch("https://fixture.example/start")
        }
        assertEquals(PageFetchFailure.TIMEOUT, failure)
        assertTrue("no response may be returned after the deadline", failure == PageFetchFailure.TIMEOUT)
    }

    @Test fun blockingDnsCannotDelayTimeoutBeyondTheDeadline() {
        val started = System.nanoTime()
        val failure = failureOf {
            fetcher(
                { bodyResponse("<html></html>") },
                resolver = { Thread.sleep(2_000); listOf(addr("93.184.216.34")) },
                totalDeadlineMillis = 150,
            ).fetch("https://fixture.example/page")
        }
        val elapsedMillis = (System.nanoTime() - started) / 1_000_000
        assertEquals(PageFetchFailure.TIMEOUT, failure)
        assertTrue("TIMEOUT was delayed by blocked DNS: ${elapsedMillis}ms", elapsedMillis < 500)
        assertTrue("blocked DNS result must not reach the transport", requests.isEmpty())
    }

    @Test fun transportThatIgnoresDeadlineCannotReturnSuccess() {
        val failure = failureOf {
            fetcher(
                { delay(400); bodyResponse("<html>late</html>") },
                totalDeadlineMillis = 150,
            ).fetch("https://fixture.example/late")
        }
        assertEquals(PageFetchFailure.TIMEOUT, failure)
    }

    @Test fun transportTimeoutMapsToTimeout() {
        val failing = fetcher({ throw SocketTimeoutException("stub timeout") })
        assertEquals(PageFetchFailure.TIMEOUT, failureOf { failing.fetch("https://fixture.example/page") })
    }

    @Test fun failureMessagesAreFixedAndNeverContainAddressDetails() {
        val cases = listOf(
            fetcher({ bodyResponse("<html></html>") }, host = "fixture.example") to "http://fixture.example/page",
            fetcher({ bodyResponse("<html></html>") }) to "https://evil.example/page?token=secret",
        )
        for ((subject, url) in cases) {
            val failure = runBlocking {
                try {
                    subject.fetch(url)
                    error("expected failure")
                } catch (failure: PageFetchException) {
                    failure
                }
            }
            assertEquals(failure.failure.safeMessage, failure.message)
            assertFalse(failure.message.orEmpty().contains("http", ignoreCase = true))
            assertFalse(failure.message.orEmpty().contains("token"))
            assertFalse(failure.message.orEmpty().contains("secret"))
        }
    }

    @Test fun ipv4Ipv6CgnatReservedAndEmbeddedFamiliesAreRejected() {
        val unsafeText = listOf(
            "10.0.0.1", "172.16.5.4", "172.31.255.255", "192.168.1.1", "127.0.0.1", "0.0.0.0",
            "169.254.1.1", "100.64.0.1", "100.127.255.255", "224.0.0.1", "239.255.255.255",
            "240.0.0.1", "255.255.255.255", "192.0.0.1", "192.0.2.1", "198.18.0.1",
            "198.51.100.1", "203.0.113.1", "::1", "::", "0:0:0:0:0:0:0:1", "fc00::1",
            "fd12:3456::1", "fe80::1", "fec0::1", "ff02::1", "2001:db8::1",
            "2002:0a00:0001::1", "64:ff9b::a00:1", "::ffff:10.0.0.1", "::ffff:127.0.0.1",
        )
        for (text in unsafeText) {
            requests.clear()
            val failure = failureOf {
                fetcher({ bodyResponse("<html></html>") }, { listOf(addr(text)) })
                    .fetch("https://fixture.example/page")
            }
            assertEquals("$text must be rejected", PageFetchFailure.UNSAFE_ADDRESS, failure)
            assertTrue("$text must not reach the transport", requests.isEmpty())
        }
    }

    @Test fun publicParsedAddressFamiliesAreAccepted() = runBlocking {
        val safe = listOf("8.8.8.8", "1.1.1.1", "100.128.0.1", "172.32.0.1", "192.169.0.1",
            "2001:4860:4860::8888", "::ffff:8.8.8.8",
            "2002:0808:0808::1", // 6to4 embedding public 8.8.8.8: accepted after embedded-IPv4 check
            "64:ff9b::808:808") // NAT64 embedding public 8.8.8.8: accepted after embedded-IPv4 check
        for (text in safe) {
            requests.clear()
            val page = fetcher({ bodyResponse("<html>ok</html>") }, { listOf(addr(text)) })
                .fetch("https://fixture.example/page")
            assertEquals(200, page.statusCode)
            assertEquals("$text must be the pinned peer", addr(text), requests.single().address)
        }
    }

    private class TrackingInputStream(bytes: ByteArray) : ByteArrayInputStream(bytes) {
        var consumed = 0
        override fun read(): Int {
            val value = super.read()
            if (value >= 0) consumed++
            return value
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val count = super.read(buffer, offset, length)
            if (count > 0) consumed += count
            return count
        }
    }

    private fun chunkedHeader() = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n"

    @Test fun malformedOrOverflowChunkSizesAreRejected() {
        fun expect(raw: String, expectedMessage: String? = null) {
            val failure = runCatching {
                PinnedHttpsAnalysisTransport.parseResponse(ByteArrayInputStream(raw.toByteArray()), 1_000)
            }.exceptionOrNull()
            assertTrue("expected TruncatedResponseException for '${raw.takeLast(24)}'", failure is TruncatedResponseException)
            if (expectedMessage != null) assertEquals(expectedMessage, failure?.message)
        }
        for (token in listOf("-1", "+1", "0x5", "zz", " 5x")) {
            expect(chunkedHeader() + "$token\r\nhello\r\n0\r\n\r\n", "malformed chunk size")
        }
        expect(chunkedHeader() + "\r\n", "empty chunk size line")
        expect(chunkedHeader() + "FFFFFFFFFFFFFFFF\r\n", "chunk size overflow")
    }

    @Test fun oversizedChunkReturnsTruncatedWithoutReadingItsBody() {
        val raw = chunkedHeader() + "5\r\nhello\r\n7FFFFFFFFFFFFFFF\r\n" + "x".repeat(100)
        val stream = TrackingInputStream(raw.toByteArray())
        val response = PinnedHttpsAnalysisTransport.parseResponse(stream, 1_000)
        assertTrue(response.truncated)
        assertEquals("hello", response.body.toString(Charsets.UTF_8))
        val expectedConsumed = raw.indexOf("7FFFFFFFFFFFFFFF") + "7FFFFFFFFFFFFFFF\r\n".length
        assertEquals("offending chunk body must not be read", expectedConsumed, stream.consumed)
    }

    @Test fun exactBudgetSucceedsAndOneByteOverBudgetTruncatesWithoutBodyRead() {
        val chunked = chunkedHeader() + "5\r\nhello\r\n0\r\n\r\n"
        val exact = PinnedHttpsAnalysisTransport.parseResponse(
            ByteArrayInputStream(chunked.toByteArray()),
            maxBytes = 5,
        )
        assertFalse(exact.truncated)
        assertEquals("hello", exact.body.toString(Charsets.UTF_8))

        val stream = TrackingInputStream(chunked.toByteArray())
        val over = PinnedHttpsAnalysisTransport.parseResponse(stream, maxBytes = 4)
        assertTrue(over.truncated)
        assertTrue(over.body.isEmpty())
        val afterSizeLine = chunkedHeader().length + "5\r\n".length
        assertEquals("violating chunk body must not be read", afterSizeLine, stream.consumed)
    }

    @Test fun multipleChunksCannotExceedTotalBudget() {
        val raw = chunkedHeader() + "5\r\nhello\r\n5\r\nworld\r\n0\r\n\r\n"
        val stream = TrackingInputStream(raw.toByteArray())
        val response = PinnedHttpsAnalysisTransport.parseResponse(stream, maxBytes = 7)
        assertTrue(response.truncated)
        assertEquals("hello", response.body.toString(Charsets.UTF_8))
        val secondSizeLineEnd = raw.indexOf("5\r\nworld") + "5\r\n".length
        assertEquals("second chunk body must not be read", secondSizeLineEnd, stream.consumed)
    }

    @Test fun truncatedOrMalformedBodiesFailClosed() {
        fun expectTruncated(raw: String) {
            val failure = runCatching {
                PinnedHttpsAnalysisTransport.parseResponse(ByteArrayInputStream(raw.toByteArray()), 1_000)
            }.exceptionOrNull()
            assertTrue(
                "expected truncated/malformed failure for: ${raw.take(60)}",
                failure is TruncatedResponseException,
            )
        }
        expectTruncated("HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nshort")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhel")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhelloXX\r\n0\r\n\r\n")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n")
        // Strict CRLF framing: bare LF, bare CR and partial terminators must fail closed.
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\nhello\r\n0\r\n\r\n")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\n0\r\n\r\n")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n")
        expectTruncated("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0")
    }

    @Test fun completeFixedAndChunkedBodiesStillSucceedWithStrictFraming() {
        fun parse(raw: String) = PinnedHttpsAnalysisTransport.parseResponse(
            ByteArrayInputStream(raw.toByteArray()),
            1_000,
        )
        val fixed = parse("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nhello")
        assertEquals("hello", fixed.body.toString(Charsets.UTF_8))
        val chunked = parse("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n")
        assertEquals("hello", chunked.body.toString(Charsets.UTF_8))
        val withTrailer = parse(
            "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n0\r\nX-Trailer: y\r\n\r\n",
        )
        assertEquals("abc", withTrailer.body.toString(Charsets.UTF_8))
    }

    @Test fun truncatedResponseMapsToFixedSafeFailure() {
        val failing = fetcher({ throw TruncatedResponseException("short declared body") })
        val failure = runBlocking {
            try {
                failing.fetch("https://fixture.example/page")
                error("expected truncated failure")
            } catch (failure: PageFetchException) {
                failure
            }
        }
        assertEquals(PageFetchFailure.TRUNCATED_RESPONSE, failure.failure)
        assertEquals(PageFetchFailure.TRUNCATED_RESPONSE.safeMessage, failure.message)
        assertFalse(failure.message.orEmpty().contains("short declared body"))
    }

    @Test fun teredoAndIpv4CompatiblePolicyIsExplicitlyFailClosed() = runBlocking {
        val teredo = addr("2001:0000:4136:e378:8000:63bf:3fff:fdd2")
        val compatiblePrivate = addr("::192.168.1.1")
        val compatiblePublic = addr("::8.8.8.8")
        assertTrue(
            "IPv4-compatible must actually parse as IPv6",
            compatiblePrivate is java.net.Inet6Address,
        )
        for (address in listOf(teredo, compatiblePrivate, compatiblePublic)) {
            requests.clear()
            val failure = failureOf {
                fetcher({ bodyResponse("<html>ok</html>") }, { listOf(address) })
                    .fetch("https://fixture.example/page")
            }
            assertEquals("$address must be rejected", PageFetchFailure.UNSAFE_ADDRESS, failure)
            assertTrue("$address must not reach the transport", requests.isEmpty())
        }
    }

    @Test fun responseParserHandlesLengthChunkedAndEofBoundedBodies() {
        fun response(raw: String, maxBytes: Int = 1_000) =
            PinnedHttpsAnalysisTransport.parseResponse(ByteArrayInputStream(raw.toByteArray()), maxBytes)

        val fixed = response(
            "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 5\r\n\r\nhello",
        )
        assertEquals("hello", fixed.body.toString(Charsets.UTF_8))
        assertFalse(fixed.truncated)

        val chunked = response(
            "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n",
        )
        assertEquals("hello", chunked.body.toString(Charsets.UTF_8))

        val eof = response("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\nabcdef")
        assertEquals("abcdef", eof.body.toString(Charsets.UTF_8))

        val oversized = response("HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\n" + "x".repeat(100), maxBytes = 10)
        assertTrue(oversized.truncated)
        assertEquals(10, oversized.body.size)

        val redirect = response("HTTP/1.1 302 Found\r\nLocation: /next\r\nContent-Length: 0\r\n\r\n")
        assertEquals(302, redirect.statusCode)
        assertEquals("/next", redirect.location)
    }
}
