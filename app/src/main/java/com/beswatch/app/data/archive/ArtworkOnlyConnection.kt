package com.beswatch.app.data.archive

import com.beswatch.app.data.playback.BoundPlaybackSocketFactory
import com.beswatch.app.data.playback.isolatedScopedClient
import okhttp3.Call
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Resolve once BEFORE constructing a socket. Every answer must satisfy the artwork-only policy. */
internal fun openArtworkConnection(
    uri: URI, live: () -> Boolean,
    resolve: (String) -> List<String> = { host -> InetAddress.getAllByName(host).mapNotNull { it.hostAddress } },
): HttpURLConnection {
    if (!live() || EpisodeArtworkPolicy.publicUrl(uri.toString()) == null) throw IOException("Artwork rejected")
    val host = uri.host.removeSurrounding("[", "]")
    val literal = ArtworkPublicAddress.parse(host)
    val addresses = ArtworkPublicAddress.answers(
        if (literal != null) listOf(host) else resolve(host),
    ) ?: throw UnknownHostException("Artwork DNS rejected")
    if (!live()) throw IOException("Artwork invalidated")
    return ArtworkOnlyConnection(uri, addresses, live)
}

/**
 * Artwork compatibility adapter into the shared loader's bounded HTTP loop, NOT another loader.
 * Reuses isolated sockets/client primitives only: no playback scope, lease, resolver or authority.
 * The internal constructor consumes an already admitted address set (also used by local fixtures).
 */
internal class ArtworkOnlyConnection(
    uri: URI,
    private val addresses: Set<InetAddress>,
    private val live: () -> Boolean,
    private val clientBuilder: (Dns, BoundPlaybackSocketFactory) -> OkHttpClient.Builder = ::isolatedScopedClient,
) : HttpURLConnection(uri.toURL()) {
    private val lock = Any()
    private var closed = false
    private var started = false
    private var call: Call? = null
    private var response: Response? = null
    private var client: OkHttpClient? = null
    private val host = uri.host.removeSurrounding("[", "]")
    private val sockets = BoundPlaybackSocketFactory(addresses, if (uri.port == -1) 443 else uri.port, live)
    private val dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (!hostname.equals(host, true)) throw UnknownHostException("Artwork hostname rejected")
            return addresses.toList()
        }
    }

    // The caller cannot add credentials, including through addRequestProperty. Headers are built
    // from scratch below on EVERY hop; the Java CookieHandler/Authenticator are never consulted.
    override fun setRequestProperty(key: String, value: String) {
        if (key !in setOf("Accept", "User-Agent")) throw IOException("Artwork header rejected")
    }
    override fun addRequestProperty(key: String, value: String) = setRequestProperty(key, value)

    private fun execute(): Response {
        if (!live()) throw IOException("Artwork invalidated")
        synchronized(lock) {
            if (closed) throw IOException("Artwork closed")
            response?.let { return it }
            if (started) throw IOException("Artwork already started")
            started = true
        }
        try {
            val engine = clientBuilder(dns, sockets)
                .connectTimeout(connectTimeout.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(readTimeout.toLong(), TimeUnit.MILLISECONDS)
                .writeTimeout(readTimeout.toLong(), TimeUnit.MILLISECONDS)
                .callTimeout(12_000, TimeUnit.MILLISECONDS)
                .addNetworkInterceptor { chain ->
                    val socket = chain.connection()?.socket()
                    if (!live() || socket?.inetAddress !in addresses ||
                        socket?.port != (if (url.port == -1) 443 else url.port)) throw IOException("Artwork peer rejected")
                    chain.proceed(chain.request())
                }.build()
            val pending = engine.newCall(Request.Builder().url(url).get()
                .header("Accept", "image/jpeg, image/png")
                .header("User-Agent", "BESWatch/1.0 (Android)")
                .header("Accept-Encoding", "identity").build())
            synchronized(lock) {
                if (closed) {
                    pending.cancel()
                    engine.connectionPool.evictAll()
                    engine.dispatcher.executorService.shutdown()
                    throw IOException("Artwork closed")
                }
                client = engine
                call = pending
            }
            if (!live()) throw IOException("Artwork invalidated")
            val result = pending.execute()
            synchronized(lock) {
                if (closed || !live()) {
                    result.close()
                    throw IOException("Artwork invalidated")
                }
                response = result
                connected = true
            }
            return result
        } catch (_: Exception) {
            disconnect()
            // Never chain OkHttp exceptions containing signed URLs or provider configuration.
            throw IOException("Artwork transport failed")
        }
    }

    override fun connect() { execute() }
    override fun usingProxy() = false
    override fun getResponseCode() = execute().code
    override fun getContentLengthLong() = execute().body?.contentLength() ?: -1L
    override fun getContentType(): String? = execute().header("Content-Type")
    override fun getHeaderField(name: String?): String? = name?.let { execute().header(it) }
    override fun getInputStream() = execute().body?.byteStream() ?: throw IOException("Artwork body missing")

    override fun disconnect() {
        val old = synchronized(lock) {
            if (closed) return
            closed = true
            Triple(call, response, client).also { call = null; response = null; client = null }
        }
        old.first?.cancel()
        sockets.cancel()
        runCatching { old.second?.close() }
        old.third?.connectionPool?.evictAll()
        old.third?.dispatcher?.executorService?.shutdown()
    }

    override fun toString() = "ArtworkOnlyConnection([redacted])"
}
