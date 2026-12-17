package com.beswatch.app.data.playback

import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/**
 * One resolution per hop, including literal-IP URLs (which OkHttp does not pass to Dns.lookup).
 * Never consult Dns.SYSTEM again. Reject the WHOLE answer set before a socket can be created.
 */
internal class ScopedPlaybackDns(host: String, resolve: (String) -> List<String>) : Dns {
    private val host = host.removeSurrounding("[", "]")
    val addresses: Set<InetAddress> = try {
        PublicPlaybackAddress.answers(resolve(this.host)) ?: throw UnknownHostException("Scoped DNS rejected")
    } catch (_: Exception) {
        throw UnknownHostException("Scoped DNS rejected")
    }

    override fun lookup(hostname: String): List<InetAddress> {
        if (!hostname.equals(host, true)) throw UnknownHostException("Scoped hostname rejected")
        return addresses.toList()
    }
}

/** No TLS substitution: these are plain TCP sockets, layered by OkHttp's platform TLS engine. */
internal class BoundPlaybackSocketFactory(
    private val addresses: Set<InetAddress>,
    private val port: Int,
    private val live: () -> Boolean,
) : SocketFactory() {
    private val lock = Any()
    private var closed = false
    private val sockets = mutableListOf<Socket>()

    override fun createSocket(): Socket = synchronized(lock) {
        if (closed) throw IOException("Scoped transport closed")
        object : Socket() {
            override fun connect(endpoint: SocketAddress?) = connect(endpoint, 0)
            override fun connect(endpoint: SocketAddress?, timeout: Int) {
                val target = endpoint as? InetSocketAddress
                if (target == null || target.isUnresolved || target.address !in addresses ||
                    target.port != this@BoundPlaybackSocketFactory.port || !live() || synchronized(lock) { closed }
                ) {
                    close()
                    throw IOException("Scoped destination rejected before connect")
                }
                try {
                    super.connect(target, timeout)
                    if (inetAddress !in addresses || this.port != this@BoundPlaybackSocketFactory.port || !live()) {
                        throw IOException("Scoped peer rejected")
                    }
                } catch (error: IOException) {
                    close()
                    throw error
                }
            }
        }.also(sockets::add)
    }

    fun cancel() {
        val detached = synchronized(lock) {
            if (closed) return
            closed = true
            sockets.toList().also { sockets.clear() }
        }
        detached.forEach { runCatching { it.close() } }
    }

    private fun unsupported(): Nothing = throw IOException("Unbound scoped socket rejected")
    override fun createSocket(host: String, port: Int): Socket = unsupported()
    override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress, port: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket = unsupported()
}

private class ScopedFollowupState {
    var originalHeaders: Headers? = null
}

/** A fresh builder, dispatcher and zero-idle pool for EVERY hop, never a shared/global client. */
internal fun isolatedScopedClient(dns: Dns, sockets: BoundPlaybackSocketFactory): OkHttpClient.Builder =
    OkHttpClient.Builder()
        .dns(dns)
        .socketFactory(sockets)
        .connectionPool(ConnectionPool(0, 1, TimeUnit.NANOSECONDS))
        .protocols(listOf(Protocol.HTTP_1_1))
        .retryOnConnectionFailure(false)
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .authenticator(Authenticator.NONE)
        .proxyAuthenticator(Authenticator.NONE)
        .cache(null)
        // OkHttp 4.12 retries 503 + Retry-After: 0 even with retryOnConnectionFailure(false).
        // Block that internal follow-up, then restore the exact wire headers outside its retry
        // interceptor. State is request-local, never shared across calls or authorities.
        .addInterceptor { chain ->
            val state = ScopedFollowupState()
            val request = chain.request().newBuilder().tag(ScopedFollowupState::class.java, state).build()
            val response = chain.proceed(request)
            state.originalHeaders?.let { response.newBuilder().headers(it).build() } ?: response
        }
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (response.code == 503 && response.header("Retry-After")?.toLongOrNull() == 0L) {
                val state = requireNotNull(chain.request().tag(ScopedFollowupState::class.java))
                state.originalHeaders = response.headers
                response.newBuilder().header("Retry-After", "1").build()
            } else response
        }

internal typealias ScopedConnectionOpener =
    (ScopedTransportPolicy, String, ScopedRequestRole, (String) -> List<String>) -> HttpURLConnection

internal fun openScopedPlaybackConnection(
    scope: ScopedTransportPolicy, url: String, role: ScopedRequestRole, resolve: (String) -> List<String>,
): HttpURLConnection = ScopedOkHttpConnection(scope, url, role, resolve)

/**
 * Narrow compatibility boundary for the existing bounded and Media3 open/read/close loops.
 * This is NOT URL.openConnection: it owns only a scoped OkHttp Call. No implicit redirects,
 * authenticators, cookies, proxy selection, retries or fallback to the legacy engine.
 */
internal class ScopedOkHttpConnection(
    private val scope: ScopedTransportPolicy,
    rawUrl: String,
    private val role: ScopedRequestRole,
    resolve: (String) -> List<String>,
) : HttpURLConnection(URL(rawUrl)) {
    private val lock = Any()
    private var closed = false
    private var started = false
    private var call: Call? = null
    private var response: Response? = null
    private var client: OkHttpClient? = null
    private val fields = linkedMapOf<String, String>()
    private val dns: ScopedPlaybackDns
    private val sockets: BoundPlaybackSocketFactory

    init {
        checkAuthority()
        dns = ScopedPlaybackDns(URI(rawUrl).host, resolve)
        checkAuthority()
        sockets = BoundPlaybackSocketFactory(dns.addresses, 443) { scope.allows(rawUrl, role) }
    }

    private fun checkAuthority() {
        if (!scope.allows(url.toString(), role)) throw IOException("Scoped authority rejected")
    }

    override fun setRequestProperty(key: String, value: String) = synchronized(lock) {
        check(!started && !closed) { "Scoped request already started" }
        fields[key] = value
    }

    private fun execute(): Response {
        checkAuthority()
        synchronized(lock) {
            if (closed) throw IOException("Scoped request cancelled")
            response?.let { return it }
            if (started) throw IOException("Scoped request already started")
            started = true
        }
        try {
            val builder = isolatedScopedClient(dns, sockets)
                .connectTimeout(connectTimeout.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(readTimeout.toLong(), TimeUnit.MILLISECONDS)
                .writeTimeout(readTimeout.toLong(), TimeUnit.MILLISECONDS)
                .addNetworkInterceptor { chain ->
                    checkAuthority()
                    val peer = chain.connection()?.socket()?.inetAddress
                    if (peer !in dns.addresses) throw IOException("Scoped peer rejected")
                    chain.proceed(chain.request())
                }
            val engine = builder.build()
            val request = Request.Builder().url(url).get()
            scope.headers(fields, url.toString(), role).forEach { (name, value) -> request.header(name, value) }
            // Only the caller's transport-generated fields bypass credential classification.
            request.header("Accept-Encoding", "identity")
            fields.entries.firstOrNull { it.key.equals("Range", true) }?.value?.let {
                if (!it.matches(Regex("bytes=[0-9]+-[0-9]*"))) throw IOException("Scoped range rejected")
                request.header("Range", it)
            }
            val pending = engine.newCall(request.build())
            synchronized(lock) {
                if (closed) {
                    pending.cancel()
                    engine.connectionPool.evictAll()
                    engine.dispatcher.executorService.shutdown()
                    throw IOException("Scoped request cancelled")
                }
                client = engine
                call = pending
            }
            checkAuthority()
            val result = pending.execute()
            synchronized(lock) {
                if (closed || !scope.allows(url.toString(), role)) {
                    result.close()
                    throw IOException("Scoped result rejected")
                }
                response = result
                connected = true
            }
            return result
        } catch (_: Exception) {
            disconnect()
            // OkHttp/platform failures may include a private hostname, URL or header. Do not chain.
            throw IOException("Scoped transport failed")
        }
    }

    override fun connect() { execute() }
    override fun usingProxy() = false
    override fun getResponseCode(): Int = execute().code
    override fun getContentLengthLong(): Long = execute().body?.contentLength() ?: -1
    override fun getContentType(): String? = execute().header("Content-Type")
    override fun getHeaderField(name: String?): String? = name?.let { execute().header(it) }
    override fun getHeaderFields(): Map<String, List<String>> = execute().headers.toMultimap()
    override fun getInputStream(): InputStream =
        execute().body?.byteStream() ?: throw IOException("Scoped response body missing")

    override fun disconnect() {
        val detached = synchronized(lock) {
            if (closed) return
            closed = true
            Triple(call, response, client).also { call = null; response = null; client = null }
        }
        detached.first?.cancel()
        sockets.cancel()
        runCatching { detached.second?.close() }
        detached.third?.connectionPool?.evictAll()
        detached.third?.dispatcher?.executorService?.shutdown()
    }

    override fun toString() = "ScopedOkHttpConnection([redacted])"
}
