package com.beswatch.app.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.beswatch.app.data.playback.PlaybackUrlPolicy
import com.beswatch.app.data.playback.ScopedTransportPolicy
import com.beswatch.app.data.playback.ScopedRequestRole
import com.beswatch.app.data.playback.ScopedConnectionOpener
import com.beswatch.app.data.playback.openScopedPlaybackConnection
import com.beswatch.app.data.playback.ScopedSessionLifecycle
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Collections

/**
 * Media3 data source for resolved playback. Every request (manifest, variant, segment, key) is
 * re-checked against HTTPS/allowlist/private-IP policy. Redirects are followed manually so a
 * cross-host hop cannot forward Authorization/Cookie headers.
 */
@UnstableApi
class PolicyDataSourceFactory(
    private val allowedHosts: Set<String>,
    private val headers: Map<String, String>,
    private val resolveHost: (String) -> List<String> = { host ->
        java.net.InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
    },
    private val scope: ScopedTransportPolicy? = null,
) : DataSource.Factory {
    internal var scopedConnections: ScopedConnectionOpener = ::openScopedPlaybackConnection
    override fun createDataSource(): DataSource =
        PolicyDataSource(allowedHosts, headers, resolveHost, scope, scopedConnections)
}

@UnstableApi
private class PolicyDataSource(
    private val allowedHosts: Set<String>,
    private val headers: Map<String, String>,
    private val resolveHost: (String) -> List<String>,
    private val scope: ScopedTransportPolicy?,
    private val scopedConnections: ScopedConnectionOpener,
) : DataSource {
    private val policy = PlaybackUrlPolicy(allowedHosts, resolveHost)
    private var connection: HttpURLConnection? = null
    private var input: InputStream? = null
    private var uri: Uri? = null
    private var contentLength = C.LENGTH_UNSET.toLong()
    private var transferListener: TransferListener? = null
    private var currentSpec: DataSpec? = null
    private var remaining = C.LENGTH_UNSET.toLong()
    @Volatile private var resources: RequestResources? = null

    /** Invalidation only cancels IO here; Media3 transfer callbacks stay on the loader thread. */
    private class RequestResources {
        private val lock = Any()
        @Volatile var cancelled = false
            private set
        private var connection: HttpURLConnection? = null
        private var input: InputStream? = null
        fun connection(value: HttpURLConnection) {
            val rejected = synchronized(lock) {
                if (cancelled) true else { connection = value; false }
            }
            if (rejected) { value.disconnect(); throw IOException("Scoped request cancelled") }
        }
        fun input(value: InputStream) {
            val rejected = synchronized(lock) {
                if (cancelled) true else { input = value; false }
            }
            if (rejected) { value.close(); throw IOException("Scoped request cancelled") }
        }
        fun cancel() {
            val detached = synchronized(lock) {
                if (cancelled) return
                cancelled = true
                (connection to input).also { connection = null; input = null }
            }
            // Disconnect first: closing a stream must not wait behind its blocked read.
            runCatching { detached.first?.disconnect() }
            runCatching { detached.second?.close() }
        }
    }
    private var authority: ScopedSessionLifecycle? = null

    override fun addTransferListener(transferListener: TransferListener) {
        this.transferListener = transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        return try {
            openRequest(dataSpec)
        } catch (error: Exception) {
            close()
            if (scope != null) throw IOException("Scoped media request rejected")
            throw error
        }
    }

    private fun openRequest(dataSpec: DataSpec): Long {
        close()
        val request = RequestResources()
        resources = request
        authority = scope?.watch { request.cancel() }
        fun checkActive() {
            if (request.cancelled || scope != null && !scope.live()) throw IOException("Scoped authority expired")
        }
        var current = dataSpec.uri.toString()
        if (scope != null && dataSpec.httpMethod != DataSpec.HTTP_METHOD_GET) {
            throw IOException("Scoped media method rejected")
        }
        val activeHeaders = LinkedHashMap(headers)
        activeHeaders.putAll(dataSpec.httpRequestHeaders)
        val visited = mutableSetOf<String>()
        repeat(MAX_REDIRECTS + 1) { hop ->
            checkActive()
            val role = if (hop == 0) scope?.playerRole(current) else ScopedRequestRole.REDIRECT
            if (scope != null && (!scope.allows(current, role) || !visited.add(current))) {
                throw IOException("Scoped request role rejected")
            }
            if (!(if (scope == null) policy.networkAllowed(current) else policy.shapeAllowed(current))) {
                throw IOException("Playback URL rejected by policy")
            }
            checkActive()
            val target = URL(current)
            val connection = if (scope == null) target.openConnection() as HttpURLConnection
                else scopedConnections(scope, current, requireNotNull(role), resolveHost)
            try {
                request.connection(connection)
                connection.connectTimeout = CONNECT_TIMEOUT
                connection.readTimeout = READ_TIMEOUT
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("Accept-Encoding", "identity")
                val requestHeaders = scope?.headers(activeHeaders, current, role) ?: activeHeaders
                if (scope != null) {
                    activeHeaders.clear()
                    activeHeaders.putAll(requestHeaders)
                }
                requestHeaders.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                if (dataSpec.position > 0 || scope != null && dataSpec.length != C.LENGTH_UNSET.toLong()) {
                    connection.setRequestProperty(
                        "Range",
                        "bytes=${dataSpec.position}-" +
                            if (dataSpec.length == C.LENGTH_UNSET.toLong()) "" else "${dataSpec.position + dataSpec.length - 1}",
                    )
                }
                checkActive()
                val status = connection.responseCode
                checkActive()
                if (scope != null && !scope.allows(current, role)) throw IOException("Scoped authority expired")
                when (status) {
                    in 200..299 -> {
                        this.connection = connection
                        this.uri = Uri.parse(current)
                        input = connection.inputStream
                        request.input(requireNotNull(input))
                        // A server may ignore Range. Skip without buffering the media body.
                        val skip = if (scope != null && status == 200) dataSpec.position else 0
                        var skipped = 0L
                        val scratch = ByteArray(4096)
                        while (skipped < skip) {
                            checkActive()
                            val count = requireNotNull(input).read(scratch, 0, minOf(scratch.size.toLong(), skip - skipped).toInt())
                            checkActive()
                            if (count < 0) throw IOException("Scoped media position beyond response")
                            skipped += count
                        }
                        contentLength = when {
                            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                            connection.contentLengthLong >= 0 -> (connection.contentLengthLong - skip).coerceAtLeast(0)
                            else -> C.LENGTH_UNSET.toLong()
                        }
                        if (scope != null) remaining = contentLength
                        checkActive()
                        currentSpec = dataSpec
                        transferListener?.onTransferStart(this, dataSpec, true)
                        checkActive()
                        return contentLength
                    }
                    in 300..399 -> {
                        val location = connection.getHeaderField("Location") ?: throw IOException("Redirect without location")
                        val next = URI(current).resolve(location).toString()
                        if (URI(current).scheme.equals("https", true) && !URI(next).scheme.equals("https", true)) {
                            throw IOException("HTTPS downgrade rejected")
                        }
                        // Same-origin is proven from a normalized origin for every URL form
                        // (effective port, fragment and user-info ignored). An origin that cannot
                        // be determined is never treated as equal, so legacy credentials cannot
                        // survive a cross-host redirect.
                        if (!ScopedTransportPolicy.sameRedirectOrigin(current, next)) {
                            activeHeaders.keys.removeAll {
                                it.lowercase() in SENSITIVE_HEADERS ||
                                    scope != null && ScopedTransportPolicy.sensitive(it)
                            }
                        }
                        current = next
                    }
                    else -> throw IOException("Media request HTTP $status")
                }
            } finally {
                if (this.connection !== connection) connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (scope != null && length == 0) return 0
        if (scope != null && !scope.live()) {
            close()
            throw IOException("Scoped authority expired")
        }
        val stream = input ?: return C.RESULT_END_OF_INPUT
        if (scope != null && remaining == 0L) return C.RESULT_END_OF_INPUT
        val readLength = if (scope != null && remaining >= 0) minOf(length.toLong(), remaining).toInt() else length
        val count = try { stream.read(buffer, offset, readLength) } catch (error: IOException) {
            if (scope != null) {
                close()
                throw IOException("Scoped media read failed")
            }
            throw error
        }
        if (scope != null && (!scope.live() || resources?.cancelled != false)) {
            close()
            throw IOException("Scoped authority expired")
        }
        if (count == -1) {
            if (scope != null && remaining > 0) {
                close()
                throw IOException("Scoped media response truncated")
            }
            return C.RESULT_END_OF_INPUT
        }
        if (scope != null && remaining >= 0) remaining -= count
        currentSpec?.let { transferListener?.onBytesTransferred(this, it, true, count) }
        if (scope != null && (!scope.live() || resources?.cancelled != false)) {
            close()
            throw IOException("Scoped authority expired")
        }
        return count
    }

    override fun getUri(): Uri? = uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        val connection = connection ?: return Collections.emptyMap()
        return connection.headerFields
            .filterKeys { it != null }
            .mapValues { (_, value) -> value.orEmpty() }
    }

    override fun close() {
        val spec = currentSpec
        val request = resources
        val watcher = authority
        resources = null
        authority = null
        connection = null
        input = null
        uri = null
        currentSpec = null
        contentLength = C.LENGTH_UNSET.toLong()
        remaining = C.LENGTH_UNSET.toLong()
        watcher?.close()
        request?.cancel()
        spec?.let { transferListener?.onTransferEnd(this, it, true) }
    }

    private companion object {
        const val CONNECT_TIMEOUT = 8_000
        const val READ_TIMEOUT = 12_000
        const val MAX_REDIRECTS = 3
        val SENSITIVE_HEADERS = setOf("authorization", "cookie", "proxy-authorization")
    }
}
