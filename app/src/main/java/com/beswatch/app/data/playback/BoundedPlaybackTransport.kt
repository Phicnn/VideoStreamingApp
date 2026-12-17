package com.beswatch.app.data.playback

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** One bounded HTTP transport for resolved media preflight and provider JSON. */
internal class BoundedPlaybackTransport(
    private val resolve: (String) -> List<String>,
    private val openConnection: (URL) -> HttpURLConnection,
) {
    internal var scopedConnections: ScopedConnectionOpener = ::openScopedPlaybackConnection
    suspend fun fetch(
        policy: PlaybackUrlPolicy,
        initialUrl: String,
        headers: Map<String, String>,
        accept: String,
        connectTimeoutMillis: Int = 3_000,
        readTimeoutMillis: Int = 3_000,
        maxBodyBytes: Long? = null,
        byteRange: Boolean = false,
        scope: ScopedTransportPolicy? = null,
    ): Result = coroutineScope {
        val work = coroutineContext[Job]!!
        val lifetime = scope?.watch { work.cancel(CancellationException("Scoped authority invalidated")) }
        try {
        val activeHeaders = boundedHeaders(headers)
        val activeScope = scope
        var current = initialUrl
        var status = 0
        val visited = mutableSetOf<String>()
        repeat(HlsManifestPolicy.MAX_REDIRECTS + 1) { hop ->
            coroutineContext.ensureActive()
            val currentScope = activeScope
            val role = if (hop == 0) currentScope?.initialRole else ScopedRequestRole.REDIRECT
            if (currentScope != null && (!currentScope.allows(current, role) || !visited.add(current))) {
                return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
            }
            // Scoped allows() already validates the exact URI and role-specific host. Do not
            // resolve through a second/global policy or flatten the scoped redirect host set.
            if (currentScope == null && !policy.networkAllowed(current)) {
                return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
            }
            coroutineContext.ensureActive()
            val connection = try {
                if (currentScope != null) scopedConnections(currentScope, current, requireNotNull(role), resolve)
                else openConnection(URL(current))
            } catch (error: IOException) {
                coroutineContext.ensureActive()
                if (currentScope == null) throw error
                return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
            }
            val requestScope = activeScope
            val requestRole = if (hop == 0) requestScope?.initialRole else ScopedRequestRole.REDIRECT
            val authority = requestScope?.watch {
                work.cancel(CancellationException("Scoped authority invalidated"))
                runCatching { connection.disconnect() }
            }
            val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { runCatching { connection.disconnect() } }
            }
            try {
                coroutineContext.ensureActive()
                if (requestScope != null && !requestScope.allows(current, requestRole)) {
                    return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                }
                connection.requestMethod = "GET"
                connection.connectTimeout = connectTimeoutMillis
                connection.readTimeout = readTimeoutMillis
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", "BESWatch/1.0 (Android)")
                connection.setRequestProperty("Accept", accept)
                val requestHeaders = requestScope?.headers(activeHeaders, current, requestRole) ?: activeHeaders
                if (requestScope != null) {
                    // Carry only the surviving set to subsequent hops; stripped values cannot revive.
                    activeHeaders.clear()
                    activeHeaders.putAll(requestHeaders)
                }
                requestHeaders.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                if (byteRange) connection.setRequestProperty("Range", "bytes=0-0")
                coroutineContext.ensureActive()
                if (requestScope != null && !requestScope.allows(current, requestRole)) {
                    return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                }
                status = connection.responseCode
                coroutineContext.ensureActive()
                if (requestScope != null && !requestScope.allows(current, requestRole)) {
                    return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                }
                when (status) {
                    in 200..299 -> {
                        val contentType = connection.contentType.orEmpty()
                        coroutineContext.ensureActive()
                        if (requestScope != null && !requestScope.live()) {
                            return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                        }
                        if (maxBodyBytes == null) {
                            return@coroutineScope Result(Fetched(current, null, contentType), httpStatus = status)
                        }
                        if (connection.contentLengthLong > maxBodyBytes) {
                            return@coroutineScope Result(failure = Failure.RESPONSE, httpStatus = status)
                        }
                        val bytes = ByteArrayOutputStream()
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(4096)
                            while (true) {
                                coroutineContext.ensureActive()
                                if (requestScope != null && !requestScope.live()) {
                                    return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                                }
                                val count = input.read(buffer)
                                coroutineContext.ensureActive()
                                if (requestScope != null && !requestScope.live()) {
                                    return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                                }
                                if (count < 0) break
                                if (bytes.size() + count > maxBodyBytes) {
                                    return@coroutineScope Result(failure = Failure.RESPONSE, httpStatus = status)
                                }
                                bytes.write(buffer, 0, count)
                            }
                        }
                        coroutineContext.ensureActive()
                        if (requestScope != null && !requestScope.live()) {
                            return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                        }
                        return@coroutineScope Result(
                            Fetched(current, bytes.toString("UTF-8"), contentType),
                            httpStatus = status,
                        )
                    }
                    in 300..399 -> {
                        val location = connection.getHeaderField("Location")
                            ?: return@coroutineScope Result(failure = Failure.RESPONSE, httpStatus = status)
                        val next = runCatching { URI(current).resolve(location).toString() }.getOrNull()
                            ?: return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                        if (URI(current).scheme.equals("https", true) && !URI(next).scheme.equals("https", true)) {
                            return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                        }
                        // Same-origin is proven from a normalized origin for every URL form
                        // (effective port, fragment and user-info ignored). An origin that cannot
                        // be determined is never treated as equal, so legacy credentials cannot
                        // survive a cross-host redirect.
                        if (!ScopedTransportPolicy.sameRedirectOrigin(current, next)) {
                            activeHeaders.keys.removeAll {
                                it.lowercase() in SENSITIVE_REDIRECT_HEADERS ||
                                    requestScope != null && ScopedTransportPolicy.sensitive(it)
                            }
                        }
                        current = next
                    }
                    else -> return@coroutineScope Result(failure = Failure.HTTP, httpStatus = status)
                }
            } catch (error: IOException) {
                coroutineContext.ensureActive()
                if (requestScope != null) return@coroutineScope Result(failure = Failure.SECURITY, httpStatus = status)
                throw error
            } finally {
                authority?.close()
                cancellation.cancel()
                connection.disconnect()
            }
        }
        Result(failure = Failure.SECURITY, httpStatus = status)
        } finally {
            lifetime?.close()
        }
    }

    data class Fetched(val url: String, val body: String?, val contentType: String) {
        override fun toString() = "Fetched(private=[redacted])"
    }

    enum class Failure { SECURITY, HTTP, RESPONSE }

    data class Result(
        val fetched: Fetched? = null,
        val failure: Failure? = null,
        val httpStatus: Int = 0,
    )

    companion object {
        fun boundedHeaders(headers: Map<String, String>): MutableMap<String, String> {
            val result = linkedMapOf<String, String>()
            for ((key, value) in headers) {
                if (result.size >= MAX_HEADERS) break
                if (key.isBlank() || value.isBlank()) continue
                if (key.length > MAX_HEADER_NAME_LENGTH || value.length > MAX_HEADER_VALUE_LENGTH) continue
                if (key.contains('\n') || key.contains('\r') || value.contains('\n') || value.contains('\r')) continue
                result[key] = value
            }
            return result
        }

        private const val MAX_HEADERS = 10
        private const val MAX_HEADER_NAME_LENGTH = 100
        private const val MAX_HEADER_VALUE_LENGTH = 500
        private val SENSITIVE_REDIRECT_HEADERS = setOf("authorization", "cookie", "proxy-authorization")
    }
}
