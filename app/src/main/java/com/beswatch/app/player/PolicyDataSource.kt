package com.beswatch.app.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.beswatch.app.data.playback.PlaybackUrlPolicy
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
) : DataSource.Factory {
    override fun createDataSource(): DataSource = PolicyDataSource(allowedHosts, headers, resolveHost)
}

@UnstableApi
private class PolicyDataSource(
    private val allowedHosts: Set<String>,
    private val headers: Map<String, String>,
    resolveHost: (String) -> List<String>,
) : DataSource {
    private val policy = PlaybackUrlPolicy(allowedHosts, resolveHost)
    private var connection: HttpURLConnection? = null
    private var input: InputStream? = null
    private var uri: Uri? = null
    private var contentLength = C.LENGTH_UNSET.toLong()
    private var transferListener: TransferListener? = null
    private var currentSpec: DataSpec? = null

    override fun addTransferListener(transferListener: TransferListener) {
        this.transferListener = transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        close()
        var current = dataSpec.uri.toString()
        var activeHeaders = LinkedHashMap(headers)
        activeHeaders.putAll(dataSpec.httpRequestHeaders)
        repeat(MAX_REDIRECTS + 1) {
            if (!policy.networkAllowed(current)) throw IOException("Playback URL rejected by policy")
            val target = URL(current)
            val connection = target.openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            activeHeaders.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (dataSpec.position > 0) {
                connection.setRequestProperty(
                    "Range",
                    "bytes=${dataSpec.position}-" +
                        if (dataSpec.length == C.LENGTH_UNSET.toLong()) "" else "${dataSpec.position + dataSpec.length - 1}",
                )
            }
            try {
                when (val status = connection.responseCode) {
                    in 200..299 -> {
                        this.connection = connection
                        this.uri = Uri.parse(current)
                        input = connection.inputStream
                        contentLength = when {
                            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                            connection.contentLengthLong >= 0 -> connection.contentLengthLong
                            else -> C.LENGTH_UNSET.toLong()
                        }
                        transferListener?.onTransferStart(this, dataSpec, true)
                        currentSpec = dataSpec
                        return contentLength
                    }
                    in 300..399 -> {
                        val location = connection.getHeaderField("Location") ?: throw IOException("Redirect without location")
                        val next = URI(current).resolve(location).toString()
                        if (URI(current).scheme.equals("https", true) && !URI(next).scheme.equals("https", true)) {
                            throw IOException("HTTPS downgrade rejected")
                        }
                        if (URI(current).host != URI(next).host) {
                            activeHeaders.keys.removeAll(SENSITIVE_HEADERS)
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
        val stream = input ?: return C.RESULT_END_OF_INPUT
        val count = stream.read(buffer, offset, length)
        if (count == -1) return C.RESULT_END_OF_INPUT
        currentSpec?.let { transferListener?.onBytesTransferred(this, it, true, count) }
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
        currentSpec?.let { transferListener?.onTransferEnd(this, it, true) }
        input?.runCatching { close() }
        connection?.disconnect()
        connection = null
        input = null
        uri = null
        currentSpec = null
        contentLength = C.LENGTH_UNSET.toLong()
    }

    private companion object {
        const val CONNECT_TIMEOUT = 8_000
        const val READ_TIMEOUT = 12_000
        const val MAX_REDIRECTS = 3
        val SENSITIVE_HEADERS = setOf("authorization", "cookie", "proxy-authorization")
    }
}
