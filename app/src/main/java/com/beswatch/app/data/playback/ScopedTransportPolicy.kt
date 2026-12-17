package com.beswatch.app.data.playback

import java.io.Closeable
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

/** A request role is never inferred from a filename, a Location header or an allHosts union. */
enum class ScopedRequestRole { DISCOVERY, MEDIA, REDIRECT, SEGMENT, KEY }

/**
 * Process-local, read-only transport scope. A distinct snapshot prevents mutable registry sets
 * from expanding an already admitted request. Null/unknown roles fail closed.
 */
class ScopedTransportPolicy private constructor(
    private val lease: ScopedAuthorityLease,
    val initialUrl: String,
    val initialRole: ScopedRequestRole,
    private val nowMillis: () -> Long,
    private val state: ScopedAuthorityState,
    private val credentials: ScopedCredentialPolicy,
    private val authorityLive: () -> Boolean,
) {
    fun live(): Boolean {
        if (!runCatching(authorityLive).getOrDefault(false)) return false
        if (!state.live(nowMillis())) return false
        val current = PlaybackHostRegistry.scopedLease(lease.id, lease.ownerNonce, nowMillis()) ?: return false
        return current == lease && PlaybackHostRegistry.validScope(
            lease.id, lease.ownerNonce, lease.identity, lease.sourceRevision,
            lease.configurationDigest ?: return false, nowMillis(),
        )
    }

    /** Each request/Activity owns and closes its own watcher; no global player state. */
    fun watch(onInvalidated: () -> Unit): ScopedSessionLifecycle =
        ScopedSessionLifecycle(state, nowMillis, onInvalidated)

    internal fun watch(
        schedule: (Long, () -> Unit) -> Closeable, onInvalidated: () -> Unit,
    ): ScopedSessionLifecycle = ScopedSessionLifecycle(state, nowMillis, onInvalidated, schedule)

    fun allows(url: String, role: ScopedRequestRole?): Boolean {
        if (role == null || !live()) return false
        val uri = safeUri(url) ?: return false
        val hosts = when (role) {
            ScopedRequestRole.DISCOVERY -> {
                if (initialRole != role || url != initialUrl) return false
                if (origin(url) != origin(lease.discoveryOrigin)) return false
                setOf(URI(lease.discoveryOrigin).host.lowercase())
            }
            ScopedRequestRole.MEDIA -> lease.mediaHosts
            ScopedRequestRole.REDIRECT -> lease.redirectHosts
            ScopedRequestRole.SEGMENT -> lease.segmentHosts
            ScopedRequestRole.KEY -> lease.keyHosts
        }
        return uri.host.lowercase() in hosts
    }

    /** No Media3 role provenance exists for child HLS requests yet. Only the admitted URI is MEDIA. */
    fun playerRole(url: String): ScopedRequestRole? =
        ScopedRequestRole.MEDIA.takeIf { initialRole == it && url == initialUrl }

    fun headers(headers: Map<String, String>, url: String, role: ScopedRequestRole?): Map<String, String> =
        credentials.filter(
            lease, headers, url, role, initialUrl, initialRole, allows(url, role), ::live,
        )

    override fun toString() = "ScopedTransportPolicy([redacted])"

    companion object {
        internal fun create(
            lease: ScopedAuthorityLease,
            initialUrl: String,
            role: ScopedRequestRole,
            nowMillis: () -> Long = System::currentTimeMillis,
        ): ScopedTransportPolicy? = createForAuthority(lease, initialUrl, role, nowMillis) { true }

        internal fun createForAuthority(
            lease: ScopedAuthorityLease,
            initialUrl: String,
            role: ScopedRequestRole,
            nowMillis: () -> Long,
            authorityLive: () -> Boolean,
        ): ScopedTransportPolicy? {
            val snapshot = lease.copy(
                mediaHosts = lease.mediaHosts.toSet(), redirectHosts = lease.redirectHosts.toSet(),
                segmentHosts = lease.segmentHosts.toSet(), keyHosts = lease.keyHosts.toSet(),
            )
            val state = PlaybackHostRegistry.scopeState(lease.id, lease.ownerNonce, nowMillis()) ?: return null
            return ScopedTransportPolicy(
                snapshot, initialUrl, role, nowMillis, state, ScopedCredentialPolicy.bound(state), authorityLive,
            ).takeIf { it.allows(initialUrl, role) }
        }

        fun forCandidate(
            candidate: PlaybackCandidate,
            uri: String,
            nowMillis: () -> Long = System::currentTimeMillis,
        ): ScopedTransportPolicy? {
            val identity = candidate.anime?.identity ?: return null
            if (candidate.kind != PlaybackSessionKind.ANIME ||
                candidate.resolverId != PlaybackSessionValidator.ANIME_RESOLVER_ID ||
                !PlaybackSessionValidator.candidateScopeValid(candidate, identity, nowMillis())
            ) return null
            val lease = PlaybackHostRegistry.scopedLease(
                candidate.authorityLeaseId ?: return null, candidate.authorityLeaseNonce ?: return null,
                nowMillis(),
            ) ?: return null
            return create(lease, uri, ScopedRequestRole.MEDIA, nowMillis)
        }

        internal fun sensitive(name: String): Boolean =
            ScopedCredentialPolicy.classify(name, emptySet()) != ScopedHeaderClass.PROTOCOL

        internal fun origin(raw: String): String? = safeUri(raw)?.let {
            "https://${it.host.lowercase()}:${if (it.port == -1) 443 else it.port}"
        }

        /**
         * Total origin for the LEGACY redirect credential comparison only. [origin] keeps its
         * strict scoped shape; this variant accepts every absolute http(s) form: scheme and host
         * are normalized, fragment and user-info are ignored, an absent port means 443 (https) or
         * 80 (http) and an IPv6 literal keeps its bracketed form. A trailing dot stays significant
         * so two spellings can never share an origin. Null means "not determinable"; callers must
         * fail closed instead of treating the destinations as equal.
         */
        internal fun redirectOrigin(raw: String): String? {
            val uri = runCatching { URI(raw) }.getOrNull() ?: return null
            if (uri.isOpaque) return null
            val scheme = uri.scheme?.lowercase() ?: return null
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val port = uri.port
            if (scheme != "https" && scheme != "http" || port != -1 && port !in 1..65535) return null
            val effectivePort = if (port != -1) port else if (scheme == "https") 443 else 80
            return "$scheme://${host.lowercase()}:$effectivePort"
        }

        /** Fail-closed redirect gate: an undeterminable origin is never "equal" to anything. */
        internal fun sameRedirectOrigin(current: String, next: String): Boolean {
            val before = redirectOrigin(current) ?: return false
            val after = redirectOrigin(next) ?: return false
            return before == after
        }

        private fun safeUri(raw: String): URI? = runCatching {
            URI(raw).takeIf {
                it.scheme.equals("https", true) && it.rawUserInfo == null && it.rawFragment == null &&
                    !it.host.isNullOrBlank() && (it.port == -1 || it.port == 443) &&
                    !it.host.endsWith('.') && !it.host.contains('*')
            }
        }.getOrNull()
    }
}

/** Parsed numeric addresses only: malformed DNS answers never trigger another hostname lookup. */
internal object PublicPlaybackAddress {
    fun parse(raw: String): InetAddress? = runCatching {
        if (raw.isBlank() || raw.contains('%') || raw != raw.trim()) return null
        val text = raw.removeSurrounding("[", "]")
        if (':' in text) {
            if (!text.all { it in "0123456789abcdefABCDEF:." }) return null
        } else {
            val parts = text.split('.')
            if (parts.size != 4 || parts.any {
                    it.isEmpty() || it.any { char -> char !in '0'..'9' } ||
                        it.length > 3 || it.length > 1 && it.startsWith('0') ||
                        it.toIntOrNull() !in 0..255
                }) return null
        }
        InetAddress.getByName(text)
    }.getOrNull()

    fun allowed(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress
        ) return false
        val b = address.address.map { it.toInt() and 255 }
        if (b.size == 4) {
            val a = b[0]; val c = b[1]
            return !(a == 0 || a == 10 || a == 127 || a >= 224 ||
                a == 100 && c in 64..127 || a == 169 && c == 254 ||
                a == 172 && c in 16..31 || a == 192 && (c == 168 || c == 0 || c == 2) ||
                a == 198 && (c in 18..19 || c == 51 && b[2] == 100) ||
                a == 203 && c == 0 && b[2] == 113)
        }
        // Global unicast only; reject transition/documentation ranges as well as local classes.
        return b.size == 16 && b[0] in 0x20..0x3f &&
            !(b[0] == 0x20 && b[1] == 0x02) &&
            !(b[0] == 0x20 && b[1] == 0x01 && (b[2] == 0 && b[3] == 0 ||
                b[2] == 0x0d && b[3] == 0xb8))
    }

    fun answers(raw: List<String>): Set<InetAddress>? {
        if (raw.isEmpty()) return null
        val parsed = raw.map { parse(it) ?: return null }
        return parsed.toSet().takeIf { it.all(::allowed) }
    }
}

/**
 * Historical post-connect compatibility hook. Scoped production requests now use
 * openScopedPlaybackConnection; this hook does NOT provide pre-connect binding.
 */
internal class ScopedConnectionBinding(
    private val policy: ScopedTransportPolicy,
    private val url: String,
    private val role: ScopedRequestRole,
    resolve: (String) -> List<String>,
) {
    private val addresses = PublicPlaybackAddress.answers(resolve(URI(url).host))
        ?: throw IOException("Scoped DNS rejected")

    fun prepare(connection: HttpURLConnection) {
        if (!policy.allows(url, role) || connection.url.toString() != url || connection.usingProxy() ||
            java.net.CookieHandler.getDefault() != null
        ) throw IOException("Scoped connection rejected")
        val https = connection as? HttpsURLConnection ?: throw IOException("Scoped HTTPS required")
        https.hostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
        https.sslSocketFactory = PeerCheckedSocketFactory(
            javax.net.ssl.SSLContext.getDefault().socketFactory, addresses, URI(url).host, policy, url, role,
        )
        https.setRequestProperty("Connection", "close")
    }
}

internal class PeerCheckedSocketFactory(
    private val delegate: SSLSocketFactory,
    private val addresses: Set<InetAddress>,
    private val host: String,
    internal val policy: ScopedTransportPolicy,
    private val url: String,
    private val role: ScopedRequestRole,
) : SSLSocketFactory() {
    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
    override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket {
        if (!socket.isConnected || socket.inetAddress !in addresses ||
            !PublicPlaybackAddress.allowed(socket.inetAddress) || !host.equals(this.host, true) ||
            port != 443 || socket.port != 443 || !policy.allows(url, role)
        ) {
            runCatching { socket.close() }
            throw IOException("Scoped connection target rejected")
        }
        return delegate.createSocket(socket, host, port, autoClose)
    }
    private fun unsupported(): Nothing = throw IOException("Unbound scoped socket rejected")
    override fun createSocket(): Socket = unsupported()
    override fun createSocket(host: String, port: Int): Socket = unsupported()
    override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress, port: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket = unsupported()
}

