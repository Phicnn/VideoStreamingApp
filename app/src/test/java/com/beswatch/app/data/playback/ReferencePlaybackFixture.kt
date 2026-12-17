package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AuthoritySource
import com.beswatch.app.data.stremio.ProviderConsentRecord
import com.beswatch.app.data.stremio.TrustedProviderEntitlement
import org.junit.Assert.*
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

/** No socket/HTTP execution: instantiate the real scoped engine, replace only its response IO. */
internal class ReferencePlaybackFixture {
    var now = System.currentTimeMillis()
    var elapsed = scopedElapsedRealtime()
    var addresses = listOf("82.25.115.72")
    var status = 206
    var mime = "video/mp4"
    var location: String? = null
    var responding: () -> Unit = {}
    var onDisconnect: () -> Unit = {}
    var legacyCalls = 0
    val requests: MutableList<Connection> = Collections.synchronizedList(mutableListOf())
    val roles: MutableList<ScopedRequestRole> = Collections.synchronizedList(mutableListOf())
    val opener: ScopedConnectionOpener = { scope, url, role, _ ->
        // This constructs the same engine selected by the default factory; no execute/connect.
        val engine = openScopedPlaybackConnection(scope, url, role) { addresses }
        assertTrue(engine is ScopedOkHttpConnection)
        engine.disconnect()
        roles += role
        Connection(URL(url), status, mime, location, responding, onDisconnect).also { requests += it }
    }
    private val transport = BoundedPlaybackTransport({ addresses }) {
        legacyCalls++
        error("Reference must never use legacy transport")
    }.also { it.scopedConnections = opener }

    fun install(
        consent: (ProviderConsentRecord) -> ProviderConsentRecord? = { it },
        entitlement: (TrustedProviderEntitlement) -> TrustedProviderEntitlement? = { it },
        source: (AuthoritySource) -> AuthoritySource? = { it },
    ) = ReferencePlaybackComposition.install(
        { now }, { elapsed }, { addresses }, transport, consent, entitlement, source,
    )

    class Connection(
        url: URL, private val status: Int, private val mime: String,
        private val location: String?, private val responding: () -> Unit,
        private val onDisconnect: () -> Unit,
    ) : HttpURLConnection(url) {
        val sent = linkedMapOf<String, String>()
        var streams = 0
        @Volatile var disconnected = false
        override fun connect() = error("No real network")
        override fun disconnect() { disconnected = true; onDisconnect() }
        override fun usingProxy() = false
        override fun setRequestProperty(key: String, value: String) { sent[key] = value }
        override fun getResponseCode(): Int { responding(); return status }
        override fun getContentType() = mime
        override fun getContentLengthLong() = 8L
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getInputStream() = ByteArrayInputStream(ByteArray(8)).also { streams++ }
    }
}
