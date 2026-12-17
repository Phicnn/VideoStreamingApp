package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory
import java.security.cert.Certificate

/** Deterministic policy/HTTP-adapter fixtures, NOT a real TLS or Android pinning test. */
class ScopedTransportPolicyTest {
    private val now = 10_000L
    private var clock = now
    private val start = "https://media.fixture.test/start.mp4?signature=private"
    private val identity = AnimeEpisodeIdentity("https://provider.fixture.test", "anime", "meta", "video")
    private val lease = ScopedAuthorityLease(
        "lease", "nonce", identity, "revision", "digest", identity.providerNamespace,
        setOf("media.fixture.test"), setOf("redirect.fixture.test", "media.fixture.test"),
        setOf("segment.fixture.test"), setOf("key.fixture.test"), now + 30_000,
    )
    private val publicAnswers = listOf("93.184.216.34", "2606:4700:4700::1111")

    @Before fun setup() {
        clock = now
        PlaybackHostRegistry.clear()
        assertTrue(PlaybackHostRegistry.registerScope(lease, now))
    }
    @After fun cleanup() = PlaybackHostRegistry.clear()
    private fun scope() = requireNotNull(ScopedTransportPolicy.create(lease, start, ScopedRequestRole.MEDIA) { clock })

    @Test fun roleSpecificHostsDoNotAuthorizeOtherRoles() {
        val scope = scope()
        val roles = mapOf(
            ScopedRequestRole.MEDIA to "media", ScopedRequestRole.REDIRECT to "redirect",
            ScopedRequestRole.SEGMENT to "segment", ScopedRequestRole.KEY to "key",
        )
        roles.forEach { (role, host) ->
            assertTrue(scope.allows("https://$host.fixture.test/resource", role))
            roles.filterKeys { it != role }.forEach { (other, _) ->
                if (!(host == "media" && other == ScopedRequestRole.REDIRECT)) {
                    assertFalse("$host cannot escalate to $other", scope.allows("https://$host.fixture.test/resource", other))
                }
            }
        }
    }

    @Test fun exactHostNoWildcardSuffixOrSuperset() {
        val scope = scope()
        for (url in listOf("https://sub.media.fixture.test/x", "https://media.fixture.test.evil/x",
            "https://media.fixture.test./x", "https://media.fixture.test:444/x",
            "https://user:secret@media.fixture.test/x")) {
            assertFalse(url, scope.allows(url, ScopedRequestRole.MEDIA))
        }
        assertTrue(scope.allows("https://MEDIA.FIXTURE.TEST/x", ScopedRequestRole.MEDIA))
    }

    @Test fun legacyRedirectOriginIsTotalAndNormalizesEveryAbsoluteForm() {
        // Non-default port, fragment, user-info, uppercase and IPv6 must all yield a usable origin,
        // because the legacy credential gate now depends on this value being total.
        assertEquals("https://media.fixture.test:443", ScopedTransportPolicy.redirectOrigin(start))
        assertEquals("https://media.fixture.test:443",
            ScopedTransportPolicy.redirectOrigin("HTTPS://MEDIA.FIXTURE.TEST/x"))
        assertEquals("https://media.fixture.test:443",
            ScopedTransportPolicy.redirectOrigin("https://user:secret@media.fixture.test/x#fragment"))
        assertEquals("https://media.fixture.test:8443",
            ScopedTransportPolicy.redirectOrigin("https://media.fixture.test:8443/x?signature=private"))
        assertEquals("https://media.fixture.test:443",
            ScopedTransportPolicy.redirectOrigin("https://media.fixture.test:443/x"))
        assertEquals("http://media.fixture.test:80",
            ScopedTransportPolicy.redirectOrigin("http://media.fixture.test/x"))
        assertEquals("http://media.fixture.test:8080",
            ScopedTransportPolicy.redirectOrigin("HTTP://MEDIA.FIXTURE.TEST:8080/x#fragment"))
        assertEquals("https://[2606:4700:4700::1111]:443",
            ScopedTransportPolicy.redirectOrigin("https://[2606:4700:4700::1111]/x"))
        assertEquals("https://[2606:4700:4700::1111]:8443",
            ScopedTransportPolicy.redirectOrigin("https://[2606:4700:4700::1111]:8443/x#f"))
        // A trailing dot stays significant: two spellings must never share an origin.
        assertEquals("https://media.fixture.test.:443",
            ScopedTransportPolicy.redirectOrigin("https://MEDIA.FIXTURE.TEST./x"))
        assertNull("A fragment alone is not an origin",
            ScopedTransportPolicy.redirectOrigin("#fragment"))
    }

    @Test fun legacyRedirectOriginFailsClosedForUnknownForms() {
        for (raw in listOf("", "https://", "https:///x", "media.fixture.test/x", "/relative", "ftp://media.fixture.test/x",
            "https://media.fixture.test:0/x", "https://media.fixture.test:70000/x", "https://media.fixture.test /x")) {
            assertNull(raw, ScopedTransportPolicy.redirectOrigin(raw))
        }
    }

    @Test fun sameRedirectOriginOnlyForProvableSameOriginAndNeverForUnknownForms() {
        assertTrue(ScopedTransportPolicy.sameRedirectOrigin(
            start, "https://MEDIA.FIXTURE.TEST:443/next.mp4#fragment"))
        assertTrue(ScopedTransportPolicy.sameRedirectOrigin(
            "https://user:secret@media.fixture.test:8443/a", "https://media.fixture.test:8443/b#f"))
        for ((current, next) in listOf(
            "https://media.fixture.test/a" to "https://cdn.fixture.test/a",
            "https://media.fixture.test:8443/a" to "https://cdn.fixture.test:8443/a",
            "https://media.fixture.test/a#f" to "https://cdn.fixture.test/a#f",
            "https://media.fixture.test/a" to "https://media.fixture.test./a",
            "https://media.fixture.test/a" to "https://[2606:4700:4700::1111]/a",
            "https://media.fixture.test/a" to "http://media.fixture.test/a",
            "https://media.fixture.test:8443/a" to "https://media.fixture.test/a",
            "not a url" to "https://media.fixture.test/a",
            "https://media.fixture.test/a" to "",
        )) {
            assertFalse("$current -> $next", ScopedTransportPolicy.sameRedirectOrigin(current, next))
        }
    }

    @Test fun legacyRedirectGateNoLongerTreatsTwoUndeterminableOriginsAsEqual() {
        // Regression pin for SCOPED-TRANSPORT-001: for these forms origin() is null on BOTH sides,
        // so the previous `origin(current) != origin(next)` test was false and Authorization /
        // Cookie / Proxy-Authorization survived a cross-host legacy redirect.
        for ((current, next) in listOf(
            "https://media.fixture.test:8443/a" to "https://cdn.fixture.test:8443/b",
            "https://media.fixture.test/a#synthetic" to "https://cdn.fixture.test/b#synthetic",
            "https://MEDIA.FIXTURE.TEST./a" to "https://CDN.FIXTURE.TEST./b",
        )) {
            assertNull(current, ScopedTransportPolicy.origin(current))
            assertNull(next, ScopedTransportPolicy.origin(next))
            assertFalse("The old comparison is false when both origins are null (the defect)",
                ScopedTransportPolicy.origin(current) != ScopedTransportPolicy.origin(next))
            assertFalse("The legacy gate must strip for $current -> $next",
                ScopedTransportPolicy.sameRedirectOrigin(current, next))
        }
    }

    @Test fun scopedOriginStaysStrictSoLegacyRedirectTotalityCannotWidenScopedCredentials() {
        // Pins the scoped contract the legacy helper must not touch: origin() still rejects every
        // form that safeUri rejects, so scoped credential binding/grants cannot widen.
        for (raw in listOf("https://media.fixture.test:8443/x", "https://media.fixture.test/x#fragment",
            "https://user:secret@media.fixture.test/x", "https://media.fixture.test./x",
            "http://media.fixture.test/x", "https://media.fixture.test:80/x")) {
            assertNull(raw, ScopedTransportPolicy.origin(raw))
            assertNotNull(ScopedTransportPolicy.redirectOrigin(raw))
        }
        assertEquals("https://media.fixture.test:443", ScopedTransportPolicy.origin("https://MEDIA.FIXTURE.TEST/x"))
    }

    @Test fun unknownRoleRejects() = assertFalse(scope().allows(start, null))
    @Test fun discoveryOriginNeverAuthorizesMediaOrViceVersa() {
        assertFalse(scope().allows("https://provider.fixture.test/x", ScopedRequestRole.MEDIA))
        assertFalse(scope().allows(start, ScopedRequestRole.DISCOVERY))
    }
    @Test fun playerDoesNotGuessSegmentOrKeyRoleFromExtension() {
        assertNull(scope().playerRole("https://segment.fixture.test/segment.mp4"))
        assertNull(scope().playerRole("https://key.fixture.test/key.bin"))
        assertEquals(ScopedRequestRole.MEDIA, scope().playerRole(start))
    }
    @Test fun liveExpiryAndRevocationRejectEveryRole() {
        val scope = scope()
        clock = lease.expiresAtMillis
        assertFalse(scope.allows(start, ScopedRequestRole.MEDIA))
        clock = now
        assertFalse("Expiry is terminal after clock rollback", scope.live())
        assertFalse(PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce, now))
        assertFalse(scope.allows(start, ScopedRequestRole.MEDIA))
    }
    @Test fun changedLeaseCannotExpandCapturedRoles() {
        val media = mutableSetOf("media.fixture.test")
        val mutableLease = lease.copy(id = "mutable", mediaHosts = media)
        assertTrue(PlaybackHostRegistry.registerScope(mutableLease, now))
        val scope = requireNotNull(ScopedTransportPolicy.create(mutableLease, start, ScopedRequestRole.MEDIA) { clock })
        media += "evil.fixture.test"
        assertTrue("The admitted immutable snapshot is unaffected by caller mutation", scope.live())
        assertFalse(scope.allows("https://evil.fixture.test/x", ScopedRequestRole.MEDIA))
    }
    @Test fun privateLoopbackAndIpv4ProhibitedClassesReject() {
        listOf("0.0.0.0", "0.1.2.3", "10.1.2.3", "127.2.3.4", "169.254.1.2",
            "172.16.0.1", "172.31.255.255", "192.168.1.1", "100.64.0.1", "100.127.255.255",
            "224.0.0.1", "239.255.0.1", "255.255.255.255", "198.18.0.1").forEach {
            assertNull(it, PublicPlaybackAddress.answers(listOf(it)))
        }
    }
    @Test fun ipv6ProhibitedClassesAndMappedPrivateReject() {
        listOf("::", "::1", "0:0:0:0:0:0:0:1", "FC00::1", "fd00::1", "fe80::1",
            "febf::1", "fec0::1", "ff02::1", "::ffff:127.0.0.1", "::ffff:10.0.0.1",
            "64:ff9b::7f00:1", "2002:7f00:1::", "2001:db8::1").forEach {
            assertNull(it, PublicPlaybackAddress.answers(listOf(it)))
        }
    }
    @Test fun malformedAnswersDoNotResolveAsNames() {
        listOf("localhost", "127.1", "0127.0.0.1", "93.184.216.999", "fe80::1%wlan0", "").forEach {
            assertNull(it, PublicPlaybackAddress.answers(listOf(it)))
        }
    }
    @Test fun multiplePublicAAndAaaaAcceptedButOnePrivatePoisonsEntireAnswerSet() {
        assertEquals(2, PublicPlaybackAddress.answers(publicAnswers)!!.size)
        assertNull(PublicPlaybackAddress.answers(publicAnswers + "10.0.0.1"))
        assertNull(PublicPlaybackAddress.answers(emptyList()))
    }

    private class Peer(private val address: String, private val targetPort: Int = 443) : Socket() {
        var closedByPolicy = false
        override fun isConnected() = true
        override fun getInetAddress() = requireNotNull(PublicPlaybackAddress.parse(address))
        override fun getPort() = targetPort
        override fun close() { closedByPolicy = true }
    }
    private class Delegate : SSLSocketFactory() {
        var calls = 0
        override fun getDefaultCipherSuites() = emptyArray<String>()
        override fun getSupportedCipherSuites() = emptyArray<String>()
        override fun createSocket(s: Socket, h: String, p: Int, close: Boolean): Socket { calls++; return s }
        override fun createSocket(h: String, p: Int): Socket = error("Unexpected")
        override fun createSocket(h: String, p: Int, l: InetAddress, lp: Int): Socket = error("Unexpected")
        override fun createSocket(h: InetAddress, p: Int): Socket = error("Unexpected")
        override fun createSocket(h: InetAddress, p: Int, l: InetAddress, lp: Int): Socket = error("Unexpected")
    }
    private fun peerFactory(delegate: Delegate) = PeerCheckedSocketFactory(
        delegate, requireNotNull(PublicPlaybackAddress.answers(publicAnswers)), "media.fixture.test",
        scope(), start, ScopedRequestRole.MEDIA,
    )
    @Test fun actualConnectionTargetMismatchRejectedBeforeTlsDelegate() {
        val delegate = Delegate()
        val factory = peerFactory(delegate)
        for (address in listOf("10.0.0.1", "127.0.0.1", "93.184.216.35", "2606:4700:4700::1001")) {
            val socket = Peer(address)
            expectIo { factory.createSocket(socket, "media.fixture.test", 443, true) }
            assertTrue(socket.closedByPolicy)
        }
        assertEquals(0, delegate.calls)
    }
    @Test fun eitherValidatedAOrAaaaPeerCanReachUnmodifiedTlsDelegate() {
        val delegate = Delegate()
        val factory = peerFactory(delegate)
        publicAnswers.forEach {
            val peer = Peer(it)
            assertSame(peer, factory.createSocket(peer, "media.fixture.test", 443, true))
        }
        assertEquals(2, delegate.calls)
    }
    @Test fun wrongHostnamePortAndUnboundSocketPathReject() {
        val delegate = Delegate()
        val factory = peerFactory(delegate)
        expectIo { factory.createSocket(Peer(publicAnswers.first()), "foreign.fixture.test", 443, true) }
        expectIo { factory.createSocket(Peer(publicAnswers.first(), 444), "media.fixture.test", 443, true) }
        expectIo { factory.createSocket("media.fixture.test", 443) }
        expectIo { factory.createSocket() }
        assertEquals(0, delegate.calls)
    }
    @Test fun rebindingPrivateAnswerOnNewHopFailsBeforeConnectionCreation() = runBlocking {
        var requests = 0
        val transport = fixtureBoundedTransport({ listOf("10.0.0.1") }) { requests++; FixtureConnection(it) }
        val result = transport.fetch(PlaybackUrlPolicy(lease.allHosts()) { listOf("10.0.0.1") },
            start, emptyMap(), "video/*", scope = scope())
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, result.failure)
        assertEquals(0, requests)
    }
    @Test fun prohibitedDnsAnswerFailsBeforeOpeningConnection() = runBlocking {
        var requests = 0
        val transport = fixtureBoundedTransport({ listOf("127.0.0.1") }) { requests++; FixtureConnection(it) }
        val result = transport.fetch(PlaybackUrlPolicy(lease.allHosts()) { publicAnswers }, start,
            emptyMap(), "video/*", scope = scope())
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, result.failure)
        assertEquals(0, requests)
    }
    @Test fun scopedConnectionPreservesDefaultHostnameVerificationAndRequiresHttps() {
        val binding = ScopedConnectionBinding(scope(), start, ScopedRequestRole.MEDIA) { publicAnswers }
        val connection = FixtureConnection(URL(start))
        binding.prepare(connection)
        assertSame(HttpsURLConnection.getDefaultHostnameVerifier(), connection.hostnameVerifier)
        assertEquals("close", connection.sent["Connection"])
        assertTrue(connection.sslSocketFactory is PeerCheckedSocketFactory)
    }
    @Test fun ambientCookieHandlerFailsClosedRatherThanAddingUnscopedCookies() {
        val previous = java.net.CookieHandler.getDefault()
        try {
            java.net.CookieHandler.setDefault(java.net.CookieManager())
            expectIo {
                ScopedConnectionBinding(scope(), start, ScopedRequestRole.MEDIA) { publicAnswers }
                    .prepare(FixtureConnection(URL(start)))
            }
        } finally { java.net.CookieHandler.setDefault(previous) }
    }

    private class FixtureConnection(url: URL, private val status: Int = 200, private val location: String? = null) :
        HttpsURLConnection(url) {
        val sent = linkedMapOf<String, String>()
        var disconnected = false
        override fun setRequestProperty(key: String, value: String) { sent[key] = value }
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getContentType() = "video/mp4"
        override fun getContentLengthLong() = 1L
        override fun getInputStream() = ByteArrayInputStream(byteArrayOf(1))
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getCipherSuite() = "fixture-not-TLS"
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates(): Array<Certificate> = emptyArray()
    }
    private suspend fun fetch(
        routes: (URL, Int) -> FixtureConnection,
        headers: Map<String, String> = emptyMap(),
    ): Pair<BoundedPlaybackTransport.Result, List<FixtureConnection>> {
        val requests = mutableListOf<FixtureConnection>()
        val transport = fixtureBoundedTransport({ publicAnswers }) { routes(it, requests.size).also(requests::add) }
        val result = transport.fetch(PlaybackUrlPolicy(lease.allHosts()) { publicAnswers },
            start, headers, "video/*", scope = scope())
        assertTrue(requests.all { it.disconnected })
        return result to requests
    }
    @Test fun authorizedRedirectUsesRedirectRole() = runBlocking {
        val (result, requests) = fetch({ url, n ->
            FixtureConnection(url, if (n == 0) 302 else 200, "https://redirect.fixture.test/next.mp4")
        })
        assertNotNull(result.fetched)
        assertEquals(2, requests.size)
    }
    @Test fun mediaOnlyOrKeyOnlyHostCannotBeRedirectDestination() = runBlocking {
        for (host in listOf("key", "segment", "evil")) {
            val (result, requests) = fetch({ url, _ -> FixtureConnection(url, 302, "https://$host.fixture.test/x") })
            assertEquals(BoundedPlaybackTransport.Failure.SECURITY, result.failure)
            assertEquals(1, requests.size)
        }
    }
    @Test fun httpsDowngradeRejected() = runBlocking {
        val (result, requests) = fetch({ url, _ -> FixtureConnection(url, 302, "http://redirect.fixture.test/x") })
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, result.failure)
        assertEquals(1, requests.size)
    }
    @Test fun crossHostRedirectStripsSecretsIncludingConfiguredProviderXHeaders() = runBlocking {
        assertTrue(ScopedCredentialPolicy.bind(
            lease, identity.providerNamespace, "fixture-provider", lease.sourceRevision,
            requireNotNull(lease.configurationDigest),
            listOf("x-api-key", "X-Provider-Mode").map {
                ScopedCredentialGrant(it, "https://media.fixture.test", ScopedRequestRole.MEDIA)
            }.toSet(),
        ) { clock })
        val headers = mapOf("Authorization" to "secret", "Cookie" to "secret", "Proxy-Authorization" to "secret",
            "x-api-key" to "secret", "X-Provider-Mode" to "secret", "User-Agent" to "fixture")
        val (result, requests) = fetch({ url, n ->
            FixtureConnection(url, if (n == 0) 302 else 200, "https://redirect.fixture.test/x")
        }, headers)
        assertNotNull(result.fetched)
        headers.keys.filter(ScopedTransportPolicy::sensitive).forEach {
            assertEquals("secret", requests.first().sent[it])
            assertNull(requests.last().sent[it])
        }
        assertEquals("fixture", requests.last().sent["User-Agent"])
    }
    @Test fun sameOriginDifferentRoleAlsoStripsSecrets() {
        assertFalse(scope().headers(mapOf("Authorization" to "secret"), start, ScopedRequestRole.REDIRECT)
            .containsKey("Authorization"))
    }
    @Test fun segmentAndKeyHostsCannotReceiveInitialOriginSecrets() {
        for ((role, host) in listOf(ScopedRequestRole.SEGMENT to "segment", ScopedRequestRole.KEY to "key")) {
            assertEquals(mapOf("User-Agent" to "fixture"), scope().headers(
                mapOf("Cookie" to "secret", "X-Token" to "secret", "User-Agent" to "fixture"),
                "https://$host.fixture.test/x", role,
            ))
        }
    }
    @Test fun redirectLoopAndRequestCapPreserved() = runBlocking {
        val (loop, loopRequests) = fetch({ url, _ -> FixtureConnection(url, 302, start) })
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, loop.failure)
        assertEquals(1, loopRequests.size)
        val (limit, requests) = fetch({ url, n ->
            FixtureConnection(url, 302, "https://redirect.fixture.test/hop$n")
        })
        assertEquals(BoundedPlaybackTransport.Failure.SECURITY, limit.failure)
        assertEquals(HlsManifestPolicy.MAX_REDIRECTS + 1, requests.size)
    }
    @Test fun revocationBetweenRedirectHopsStopsBeforeNextConnection() = runBlocking {
        var requests = 0
        val connection = FixtureConnection(URL(start), 302, "https://redirect.fixture.test/x")
        val transport = fixtureBoundedTransport({ publicAnswers }) {
            requests++
            PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce, now)
            connection
        }
        try {
            transport.fetch(PlaybackUrlPolicy(lease.allHosts()) { publicAnswers },
                start, emptyMap(), "video/*", scope = scope())
            fail("Revocation must cancel in-flight transport")
        } catch (_: kotlinx.coroutines.CancellationException) { }
        assertEquals(1, requests)
        assertTrue(connection.disconnected)
    }
    @Test fun sensitiveUrlsHeadersAndLeaseIdsAreRedactedFromDiagnostics() {
        val resolved = ResolvedPlayback(start, "video/mp4", mapOf("Authorization" to "fixture-secret-value"), candidateId = "id")
        val text = listOf(scope(), lease, resolved,
            BoundedPlaybackTransport.Fetched(start, "private", "video/mp4")).joinToString()
        for (secret in listOf("signature", "fixture-secret-value", "provider.fixture.test", "nonce", "lease", "Authorization")) {
            assertFalse(secret, text.contains(secret))
        }
        assertFalse(text.contains(start))
        assertFalse(text.contains("=private"))
    }
    @Test fun providerCannotOverrideHostOrConnectionBindingHeaders() {
        assertEquals(emptyMap<String, String>(), scope().headers(mapOf(
            "Host" to "foreign.fixture.test", "Connection" to "keep-alive",
            "Transfer-Encoding" to "chunked", "Content-Length" to "42",
        ), start, ScopedRequestRole.MEDIA))
    }
    @Test fun productionAndGlobalAnimeGrantRemainAbsent() {
        assertNull(PlaybackCandidateProviders.production())
        assertNull(PlaybackHostRegistry.authorizedHosts("stremio-anime", lease.allHosts()))
    }
    @Test fun scopedHlsRemainsBlockedWithoutRequestRoleProvenance() = runBlocking {
        var connections = 0
        val verifier = ResolvedStreamVerifier(resolve = { publicAnswers },
            openConnection = { connections++; FixtureConnection(it) })
        assertEquals(PlaybackState.PLAYBACK_FAILED, verifier.verify(ResolvedPlayback(
            start, "application/vnd.apple.mpegurl", candidateId = "id", allowedHosts = lease.allHosts(),
            transportPolicy = scope(),
        )))
        assertEquals(0, connections)
    }

    @Test fun tsg24ConnectionRejectionsAndRegistryDiagnosticsDoNotDiscloseSyntheticSecrets() {
        val secret = "synthetic-tsg24-secret"
        val privateUrl = "https://media.fixture.test/private/$secret.mp4?token=$secret"
        val privateLease = lease.copy(id = secret, ownerNonce = secret)
        assertTrue(PlaybackHostRegistry.registerScope(privateLease, now))
        val privateScope = requireNotNull(ScopedTransportPolicy.create(
            privateLease, privateUrl, ScopedRequestRole.MEDIA,
        ) { clock })
        fun message(block: () -> Unit): String = try {
            block()
            fail("Expected fail-closed IOException")
            ""
        } catch (error: IOException) {
            assertNull(error.cause)
            error.toString()
        }
        val texts = mutableListOf(
            privateLease.toString(), privateScope.toString(),
            requireNotNull(PlaybackHostRegistry.scopeState(secret, secret, now)).toString(),
            PlaybackHostRegistry.toString(),
        )
        texts += message {
            ScopedConnectionBinding(privateScope, privateUrl, ScopedRequestRole.MEDIA) { listOf("127.0.0.1") }
        }
        texts += message {
            ScopedConnectionBinding(privateScope, privateUrl, ScopedRequestRole.MEDIA) { publicAnswers }
                .prepare(FixtureConnection(URL("$privateUrl&changed=true")))
        }
        val delegate = Delegate()
        val factory = PeerCheckedSocketFactory(
            delegate, requireNotNull(PublicPlaybackAddress.answers(publicAnswers)), "media.fixture.test",
            privateScope, privateUrl, ScopedRequestRole.MEDIA,
        )
        texts += message { factory.createSocket(Peer("127.0.0.1"), "media.fixture.test", 443, true) }
        texts += message { factory.createSocket("media.fixture.test", 443) }
        assertEquals(0, delegate.calls)
        for (text in texts) {
            assertFalse("Diagnostics must omit synthetic secrets", text.contains(secret))
            assertFalse("Diagnostics must omit URLs", text.contains("https://"))
            assertFalse("Diagnostics must omit query data", text.contains("token="))
        }
    }

    private fun expectIo(block: () -> Unit) {
        try { block(); fail("Expected fail-closed IOException") } catch (_: IOException) { }
    }
}
