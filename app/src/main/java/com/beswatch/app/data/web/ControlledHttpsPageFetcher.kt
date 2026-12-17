package com.beswatch.app.data.web

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/** Fixed, safe failure reasons; [PageFetchException.message] never contains URLs, tokens or headers. */
enum class PageFetchFailure(internal val safeMessage: String) {
    INVALID_URL("Geçersiz analiz adresi."),
    HOST_NOT_ALLOWED("Sunucu izin listesinde değil."),
    UNSAFE_ADDRESS("Güvenli olmayan sunucu adresi."),
    REDIRECT_LIMIT("Yönlendirme sınırı aşıldı."),
    HTTP_ERROR("Sunucu hata durumu döndürdü."),
    UNSUPPORTED_CONTENT("Desteklenmeyen içerik türü."),
    TOO_LARGE("Yanıt boyutu sınırı aştı."),
    TIMEOUT("Analiz isteği zaman aşımına uğradı."),
    NETWORK("Analiz isteği tamamlanamadı."),
    TRUNCATED_RESPONSE("Eksik veya bozuk sunucu yanıtı."),
}

/** Body framing problem (short Content-Length/chunk data, missing chunk terminator). */
internal class TruncatedResponseException(message: String) : IOException(message)

class PageFetchException(
    val failure: PageFetchFailure,
    message: String? = null,
) : Exception(message ?: failure.safeMessage)

/** A fetched, bounded HTML document. [finalUrl] is the last URL in a validated redirect chain. */
data class FetchedPage(
    val requestedUrl: String,
    val finalUrl: String,
    val statusCode: Int,
    val contentType: String?,
    val body: String,
)

/**
 * A request already pinned to a validated [address]. The transport must connect TLS to exactly this
 * address while using [host] for SNI, Host header and HTTPS endpoint identification.
 */
data class PinnedRequest(
    val host: String,
    val port: Int,
    val address: InetAddress,
    val pathAndQuery: String,
    val connectTimeoutMillis: Int,
    val readTimeoutMillis: Int,
    val maxBytes: Int,
    /** Absolute System.nanoTime() deadline; every blocking read/handshake must respect it. */
    val deadlineNanos: Long = Long.MAX_VALUE,
)

data class AnalysisHttpResponse(
    val statusCode: Int,
    val contentType: String?,
    val location: String?,
    val body: ByteArray,
    val truncated: Boolean = false,
)

/** Injectable transport so tests use controlled servers; production uses [PinnedHttpsAnalysisTransport]. */
interface AnalysisHttpTransport {
    suspend fun get(request: PinnedRequest): AnalysisHttpResponse
}

/**
 * Pinned HTTPS transport. The TLS socket is always created on the validated [PinnedRequest.address]
 * (no hostname re-resolution), while SNI, the `Host` header and endpoint identification use
 * [PinnedRequest.host]; hostname/certificate verification therefore remains fully enforced.
 * Cancellation closes the socket. Response parsing is bounded (headers/body, Content-Length,
 * chunked, close-delimited). Redirect responses are returned to the fetcher, never followed here.
 */
class PinnedHttpsAnalysisTransport(
    private val sslSocketFactory: javax.net.ssl.SSLSocketFactory = defaultSslSocketFactory(),
) : AnalysisHttpTransport {

    override suspend fun get(request: PinnedRequest): AnalysisHttpResponse =
        suspendCancellableCoroutine { continuation ->
            val socket = Socket()
            // onCancellation fires as soon as cancellation starts, so a blocked read/handshake
            // cannot outlive the caller's cancellation.
            continuation.invokeOnCancellation { runCatching { socket.close() } }
            val worker = Thread({
                val outcome = runCatching { execute(socket, request) }
                if (continuation.isActive) {
                    outcome.fold(
                        onSuccess = { continuation.resumeWith(Result.success(it)) },
                        onFailure = { continuation.resumeWith(Result.failure(it)) },
                    )
                }
            }, "pinned-analysis-http")
            worker.isDaemon = true
            worker.start()
        }

    private fun execute(socket: Socket, request: PinnedRequest): AnalysisHttpResponse {
        try {
            socket.soTimeout = request.connectTimeoutMillis
            socket.connect(InetSocketAddress(request.address, request.port), request.connectTimeoutMillis)
            val tls = sslSocketFactory
                .createSocket(socket, request.host, request.port, true) as SSLSocket
            val parameters = tls.sslParameters
            parameters.endpointIdentificationAlgorithm = "HTTPS"
            parameters.serverNames = listOf(SNIHostName(request.host))
            tls.sslParameters = parameters
            tls.soTimeout = request.readTimeoutMillis
            tls.startHandshake()
            ensureDeadline(request)
            writeRequest(tls, request)
            val reader = DeadlineInputStream(
                delegate = tls.inputStream,
                socket = tls,
                deadlineNanos = request.deadlineNanos,
                readTimeoutMillis = request.readTimeoutMillis,
            )
            val response = parseResponse(reader, request.maxBytes)
            ensureDeadline(request)
            return response
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun ensureDeadline(request: PinnedRequest) {
        val remaining = ((request.deadlineNanos - System.nanoTime()) / 1_000_000).coerceAtLeast(0L)
        if (remaining <= 0L) throw SocketTimeoutException("analysis deadline")
    }

    /**
     * Re-evaluates the total deadline before every blocking read and caps soTimeout to the remaining
     * budget, so slow-drip bodies cannot outlive the deadline.
     */
    private class DeadlineInputStream(
        private val delegate: InputStream,
        private val socket: SSLSocket,
        private val deadlineNanos: Long,
        private val readTimeoutMillis: Int,
    ) : InputStream() {
        private fun beforeRead() {
            val remaining = ((deadlineNanos - System.nanoTime()) / 1_000_000).coerceAtLeast(0L)
            if (remaining <= 0L) throw SocketTimeoutException("analysis deadline")
            socket.soTimeout = minOf(readTimeoutMillis.toLong(), remaining).coerceAtLeast(1L).toInt()
        }

        override fun read(): Int {
            beforeRead()
            return delegate.read()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            beforeRead()
            return delegate.read(buffer, offset, length)
        }
    }

    private fun writeRequest(tls: SSLSocket, request: PinnedRequest) {
        val head = buildString {
            append("GET ").append(request.pathAndQuery).append(" HTTP/1.1\r\n")
            append("Host: ").append(request.host).append("\r\n")
            append("User-Agent: BESWatch/1.0 (Android) analysis\r\n")
            append("Accept: text/html,application/xhtml+xml\r\n")
            append("Connection: close\r\n\r\n")
        }
        tls.outputStream.write(head.toByteArray(Charsets.UTF_8))
        tls.outputStream.flush()
    }

    companion object {
        private const val MAX_HEADER_BYTES = 64 * 1024

        private fun defaultSslSocketFactory(): javax.net.ssl.SSLSocketFactory =
            SSLContext.getDefault().socketFactory

        /** Bounded HTTP/1.1 response parsing shared by production and deterministic tests. */
        internal fun parseResponse(input: InputStream, maxBytes: Int): AnalysisHttpResponse {
            val statusLine = readLine(input, MAX_HEADER_BYTES) ?: throw IOException("empty response")
            val status = statusLine.split(' ').getOrNull(1)?.toIntOrNull()
                ?: throw IOException("bad status line")
            var contentType: String? = null
            var location: String? = null
            var contentLength: Long? = null
            var chunked = false
            var headerBytes = statusLine.length
            while (true) {
                val line = readLine(input, MAX_HEADER_BYTES) ?: throw IOException("truncated headers")
                if (line.isEmpty()) break
                headerBytes += line.length + 2
                if (headerBytes > MAX_HEADER_BYTES) throw IOException("header limit")
                val separator = line.indexOf(':')
                if (separator <= 0) continue
                val name = line.substring(0, separator).trim().lowercase()
                val value = line.substring(separator + 1).trim()
                when (name) {
                    "content-type" -> contentType = value
                    "location" -> location = value
                    "content-length" -> contentLength = value.toLongOrNull()
                    "transfer-encoding" -> chunked = value.contains("chunked", ignoreCase = true)
                }
            }
            if (status !in 200..299) {
                return AnalysisHttpResponse(status, contentType, location, ByteArray(0))
            }
            val body = when {
                chunked -> readChunked(input, maxBytes)
                contentLength != null -> readFixed(input, contentLength, maxBytes)
                else -> readUntilEof(input, maxBytes)
            }
            return AnalysisHttpResponse(
                statusCode = status,
                contentType = contentType,
                location = location,
                body = body.bytes,
                truncated = body.truncated,
            )
        }

        private class Body(val bytes: ByteArray, val truncated: Boolean)

        private fun readFixed(input: InputStream, length: Long, maxBytes: Int): Body {
            val truncated = length > maxBytes
            val limit = minOf(length, maxBytes.toLong()).toInt()
            val bytes = ByteArray(limit)
            var read = 0
            while (read < limit) {
                val count = input.read(bytes, read, limit - read)
                if (count < 0) break
                read += count
            }
            if (!truncated && read < limit) {
                throw TruncatedResponseException("response ended before declared Content-Length")
            }
            return Body(bytes.copyOf(read), truncated)
        }

        private fun readUntilEof(input: InputStream, maxBytes: Int): Body {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var truncated = false
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (out.size() + count > maxBytes) {
                    out.write(buffer, 0, maxBytes - out.size())
                    truncated = true
                    break
                }
                out.write(buffer, 0, count)
            }
            return Body(out.toByteArray(), truncated)
        }

        private fun readChunked(input: InputStream, maxBytes: Int): Body {
            val out = ByteArrayOutputStream()
            while (true) {
                val sizeLine = readCrlfLine(input, MAX_HEADER_BYTES)
                if (sizeLine.isEmpty()) throw TruncatedResponseException("empty chunk size line")
                val token = sizeLine.substringBefore(';').trim()
                if (token.isEmpty() || token.any { !isHexDigit(it) }) {
                    throw TruncatedResponseException("malformed chunk size")
                }
                val size = token.toLongOrNull(16)
                    ?: throw TruncatedResponseException("chunk size overflow")
                if (size == 0L) {
                    // Last-chunk: trailers (possibly none) must be terminated by a blank CRLF line.
                    while (true) {
                        if (readCrlfLine(input, MAX_HEADER_BYTES).isEmpty()) break
                    }
                    break
                }
                // Never read a single body byte of a chunk that would exceed the total budget.
                if (size > maxBytes.toLong() - out.size().toLong()) {
                    return Body(out.toByteArray(), truncated = true)
                }
                copyBoundedStrict(input, out, size)
                if (readCrlfLine(input, MAX_HEADER_BYTES).isNotEmpty()) {
                    throw TruncatedResponseException("malformed chunk data terminator")
                }
            }
            return Body(out.toByteArray(), truncated = false)
        }

        private fun isHexDigit(value: Char): Boolean =
            value in '0'..'9' || value in 'a'..'f' || value in 'A'..'F'

        /**
         * Strict CRLF reader for chunked framing: requires exactly "\r\n" and fails closed on bare
         * LF, bare CR or EOF before the complete terminator (never a partial success).
         */
        private fun readCrlfLine(input: InputStream, limit: Int): String {
            val out = ByteArrayOutputStream()
            while (true) {
                val value = input.read()
                if (value < 0) throw TruncatedResponseException("incomplete chunk framing line")
                if (value == '\r'.code) {
                    val next = input.read()
                    if (next < 0) throw TruncatedResponseException("incomplete CRLF terminator")
                    if (next != '\n'.code) throw TruncatedResponseException("bare CR in chunk framing")
                    return out.toString(Charsets.ISO_8859_1.name())
                }
                if (value == '\n'.code) throw TruncatedResponseException("bare LF in chunk framing")
                out.write(value)
                if (out.size() > limit) throw TruncatedResponseException("chunk framing line limit")
            }
        }

        private fun copyBoundedStrict(input: InputStream, out: ByteArrayOutputStream, length: Long) {
            var remaining = length
            val buffer = ByteArray(8192)
            while (remaining > 0) {
                val count = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                if (count < 0) throw TruncatedResponseException("short chunk data")
                out.write(buffer, 0, count)
                remaining -= count
            }
        }

        private fun readLine(input: InputStream, limit: Int): String? {
            val out = ByteArrayOutputStream()
            while (true) {
                val value = input.read()
                if (value < 0) return if (out.size() == 0) null else out.toString(Charsets.ISO_8859_1.name())
                if (value == '\n'.code) break
                if (value != '\r'.code) out.write(value)
                if (out.size() > limit) throw IOException("line limit")
            }
            return out.toString(Charsets.ISO_8859_1.name())
        }
    }
}

/**
 * Analysis-only bounded HTTPS fetcher with DNS pinning. For every request and every redirect hop:
 * HTTPS only, exact host allowlist, no userinfo, parsed-[InetAddress] address validation (not text
 * prefixes), one pinned transport connection, redirect target revalidation, bounded timeouts/bytes
 * and one total deadline covering DNS + redirects + body. It never executes JavaScript, never loads
 * a WebView and is unrelated to playback verification. No Authorization/Cookie or token is read or
 * logged; errors use fixed safe messages.
 */
class ControlledHttpsPageFetcher(
    private val allowedHosts: Set<String>,
    private val transport: AnalysisHttpTransport = PinnedHttpsAnalysisTransport(),
    private val hostResolver: suspend (String) -> List<InetAddress> = { host ->
        InetAddress.getAllByName(host).toList()
    },
    private val allowedPorts: Set<Int> = setOf(-1, 443),
    private val maxRedirects: Int = 3,
    private val maxBytes: Int = 2_000_000,
    private val connectTimeoutMillis: Int = 5_000,
    private val readTimeoutMillis: Int = 10_000,
    private val totalDeadlineMillis: Long = 15_000,
    private val acceptedContentTypes: Set<String> = setOf("text/html", "application/xhtml+xml"),
) {
    private val normalizedHosts = allowedHosts.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

    suspend fun fetch(pageUrl: String): FetchedPage {
        val requested = pageUrl.trim()
        val deadlineAt = System.nanoTime() + totalDeadlineMillis * 1_000_000
        return try {
            withTimeout(totalDeadlineMillis) { fetchWithinDeadline(requested, deadlineAt) }
        } catch (timeout: TimeoutCancellationException) {
            throw PageFetchException(PageFetchFailure.TIMEOUT)
        } catch (cancelled: CancellationException) {
            if (cancelled.cause is TimeoutCancellationException) throw PageFetchException(PageFetchFailure.TIMEOUT)
            throw cancelled
        }
    }

    private suspend fun fetchWithinDeadline(requested: String, deadlineAt: Long): FetchedPage {
        var current = validateUrl(requested)
        var redirects = 0
        while (true) {
            ensureDeadline(deadlineAt)
            if (!currentCoroutineContext().isActive) throw CancellationException("cancelled")
            val uri = URI(current)
            val host = uri.host.lowercase()
            val port = if (uri.port == -1) 443 else uri.port
            val addresses = resolve(host, deadlineAt)
            ensureDeadline(deadlineAt)
            if (addresses.isEmpty() || addresses.any(::isUnsafeAddress)) {
                throw PageFetchException(PageFetchFailure.UNSAFE_ADDRESS)
            }
            val remaining = ((deadlineAt - System.nanoTime()) / 1_000_000).coerceAtLeast(1L)
            val request = PinnedRequest(
                host = host,
                port = port,
                address = addresses.first(),
                pathAndQuery = pathAndQuery(uri),
                connectTimeoutMillis = minOf(connectTimeoutMillis.toLong(), remaining).coerceAtLeast(1).toInt(),
                readTimeoutMillis = minOf(readTimeoutMillis.toLong(), remaining).coerceAtLeast(1).toInt(),
                maxBytes = maxBytes,
                deadlineNanos = deadlineAt,
            )
            val response = try {
                transport.get(request)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SocketTimeoutException) {
                throw PageFetchException(PageFetchFailure.TIMEOUT)
            } catch (_: TruncatedResponseException) {
                throw PageFetchException(PageFetchFailure.TRUNCATED_RESPONSE)
            } catch (_: Exception) {
                throw PageFetchException(PageFetchFailure.NETWORK)
            }
            ensureDeadline(deadlineAt)
            if (response.truncated || response.body.size > maxBytes) {
                throw PageFetchException(PageFetchFailure.TOO_LARGE)
            }
            val location = response.location
            if (response.statusCode in 300..399 && !location.isNullOrBlank()) {
                if (redirects >= maxRedirects) throw PageFetchException(PageFetchFailure.REDIRECT_LIMIT)
                redirects++
                current = resolveRedirect(current, location)
                continue
            }
            if (response.statusCode !in 200..299) throw PageFetchException(PageFetchFailure.HTTP_ERROR)
            val type = response.contentType?.substringBefore(';')?.trim()?.lowercase()
            if (type != null && acceptedContentTypes.none { it.equals(type, ignoreCase = true) }) {
                throw PageFetchException(PageFetchFailure.UNSUPPORTED_CONTENT)
            }
            ensureDeadline(deadlineAt)
            return FetchedPage(
                requestedUrl = requested,
                finalUrl = current,
                statusCode = response.statusCode,
                contentType = response.contentType,
                body = response.body.toString(Charsets.UTF_8),
            )
        }
    }

    /**
     * DNS is raced against the remaining total deadline on a dedicated IO job. Blocking resolution
     * cannot be preempted by the JVM, so a stuck resolver thread is abandoned (daemon IO pool,
     * bounded by the dispatcher), but the caller returns TIMEOUT promptly and never awaits it.
     */
    private suspend fun resolve(host: String, deadlineAt: Long): List<InetAddress> {
        val remaining = (deadlineAt - System.nanoTime()) / 1_000_000
        if (remaining <= 0) throw PageFetchException(PageFetchFailure.TIMEOUT)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val job = scope.async { hostResolver(host) }
        try {
            val result = try {
                withTimeoutOrNull(remaining) { job.await() }
            } catch (cancelled: CancellationException) {
                job.cancel()
                throw cancelled
            }
            if (result == null) {
                job.cancel()
                throw PageFetchException(PageFetchFailure.TIMEOUT)
            }
            return result
        } catch (cancelled: CancellationException) {
            job.cancel()
            throw cancelled
        } catch (timeout: PageFetchException) {
            throw timeout
        } catch (_: Exception) {
            throw PageFetchException(PageFetchFailure.NETWORK)
        } finally {
            scope.cancel()
        }
    }

    private fun ensureDeadline(deadlineAt: Long) {
        if (System.nanoTime() >= deadlineAt) throw PageFetchException(PageFetchFailure.TIMEOUT)
    }

    private fun validateUrl(raw: String): String {
        val uri = runCatching { URI(raw.trim()) }.getOrNull()
            ?: throw PageFetchException(PageFetchFailure.INVALID_URL)
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw PageFetchException(PageFetchFailure.INVALID_URL)
        }
        if (uri.rawUserInfo != null) throw PageFetchException(PageFetchFailure.INVALID_URL)
        val host = uri.host?.lowercase()?.removeSurrounding("[", "]")
            ?: throw PageFetchException(PageFetchFailure.INVALID_URL)
        if (host !in normalizedHosts) throw PageFetchException(PageFetchFailure.HOST_NOT_ALLOWED)
        if (uri.port !in allowedPorts) throw PageFetchException(PageFetchFailure.INVALID_URL)
        return uri.toString()
    }

    private fun resolveRedirect(current: String, location: String): String {
        val resolved = runCatching { URI(current).resolve(location.trim()).toString() }.getOrNull()
            ?: throw PageFetchException(PageFetchFailure.REDIRECT_LIMIT)
        return validateUrl(resolved)
    }

    private fun pathAndQuery(uri: URI): String =
        uri.rawPath.orEmpty().ifEmpty { "/" } + (uri.rawQuery?.let { "?$it" } ?: "")

    /** Parsed-address validation; fail-closed for malformed/ambiguous families. */
    internal fun isUnsafeAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress
        ) {
            return true
        }
        return when (address) {
            is Inet4Address -> isUnsafeIpv4(address.address)
            is Inet6Address -> isUnsafeIpv6(address.address)
            else -> true
        }
    }

    private fun isUnsafeIpv4(bytes: ByteArray): Boolean {
        if (bytes.size != 4) return true
        val a = bytes[0].toInt() and 0xff
        val b = bytes[1].toInt() and 0xff
        val c = bytes[2].toInt() and 0xff
        if (a == 0 || a == 10 || a == 127) return true
        if (a == 100 && b in 64..127) return true
        if (a == 169 && b == 254) return true
        if (a == 172 && b in 16..31) return true
        if (a == 192 && b == 168) return true
        if (a == 192 && b == 0 && c == 0) return true
        if (a == 192 && b == 0 && c == 2) return true
        if (a == 198 && (b == 18 || b == 19)) return true
        if (a == 198 && b == 51 && c == 100) return true
        if (a == 203 && b == 0 && c == 113) return true
        if (a in 224..239) return true
        return a >= 240
    }

    private fun isUnsafeIpv6(bytes: ByteArray): Boolean {
        if (bytes.size != 16) return true
        fun byte(index: Int) = bytes[index].toInt() and 0xff
        if (byte(0) == 0xfe && (byte(1) and 0xc0) == 0x80) return true // fe80::/10
        if (byte(0) == 0xfe && (byte(1) and 0xc0) == 0xc0) return true // fec0::/10 deprecated site-local
        if ((byte(0) and 0xfe) == 0xfc) return true // fc00::/7 unique-local
        if (byte(0) == 0xff) return true // multicast
        if (byte(0) == 0x20 && byte(1) == 0x01 && byte(2) == 0x0d && byte(3) == 0xb8) return true // 2001:db8::/32
        if (byte(0) == 0x20 && byte(1) == 0x01 && byte(2) == 0x00 && byte(3) == 0x00) return true // Teredo
        if (byte(0) == 0x20 && byte(1) == 0x02) return isUnsafeIpv4(bytes.copyOfRange(2, 6)) // 6to4
        if (byte(0) == 0x00 && byte(1) == 0x64 && byte(2) == 0xff && byte(3) == 0x9b &&
            bytes.copyOfRange(4, 12).all { it.toInt() == 0 }
        ) {
            return isUnsafeIpv4(bytes.copyOfRange(12, 16)) // NAT64 ::/96
        }
        if (bytes.copyOfRange(0, 12).all { it.toInt() == 0 }) return true // IPv4-compatible deprecated
        return false
    }
}
