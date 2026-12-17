package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import com.beswatch.app.data.stremio.AnimeOwnerAuthorization
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

/** Synthetic scoped-credential fixtures only; no provider, real secret, DNS or socket is used. */
class ScopedCredentialPolicyTest {
    private val now = 10_000L
    private var clock = now
    private val namespace = "https://provider.fixture.test"
    private val initial = "https://media.fixture.test/episode.mp4"
    private val identity = AnimeEpisodeIdentity(namespace, "anime", "meta", "video")
    private val lease = ScopedAuthorityLease(
        "credential-lease", "credential-nonce", identity, "credential-revision", "credential-digest",
        namespace, setOf("media.fixture.test", "other-media.fixture.test"),
        setOf("redirect-a.fixture.test", "redirect-b.fixture.test"),
        setOf("segment.fixture.test"), setOf("key.fixture.test"), now + 30_000,
    )
    private val mediaGrant = ScopedCredentialGrant(
        "FilmHub-Auth", "https://media.fixture.test", ScopedRequestRole.MEDIA,
    )

    @Before fun setup() {
        clock = now
        PlaybackHostRegistry.clear()
        assertTrue(PlaybackHostRegistry.registerScope(lease, now))
    }

    @After fun cleanup() = PlaybackHostRegistry.clear()

    @Test fun e3ClassificationIsCaseInsensitiveAndUnknownOrMalformedFailClosed() {
        val custom = setOf("filmhub-auth")
        assertEquals(ScopedHeaderClass.PROTOCOL, ScopedCredentialPolicy.classify("uSeR-aGeNt", custom))
        for (name in listOf("Authorization", "COOKIE", "cookie2", "Proxy-Authorization", "AUTHENTICATION")) {
            assertEquals(ScopedHeaderClass.STANDARD_CREDENTIAL, ScopedCredentialPolicy.classify(name, custom))
        }
        assertEquals(
            ScopedHeaderClass.PROVIDER_CREDENTIAL,
            ScopedCredentialPolicy.classify("fILMhUB-aUTh", custom),
        )
        assertEquals(ScopedHeaderClass.UNKNOWN, ScopedCredentialPolicy.classify("FilmHub-Other", custom))
        for (name in listOf("Host", "Range", "Content-Length", "Bad Header", "Authorization\n", " Name")) {
            assertEquals(ScopedHeaderClass.PROHIBITED, ScopedCredentialPolicy.classify(name, custom))
        }
    }

    @Test fun e3ConfiguredCredentialAttachesOnlyToItsExactAuthorizedInitialContext() {
        bind(setOf(mediaGrant))
        val scope = mediaScope()
        val input = linkedMapOf(
            "fILMhUB-aUTh" to CUSTOM_SECRET,
            "Authorization" to AUTH_SECRET,
            "User-Agent" to "protocol-fixture",
            "Unclassified-Credential" to UNKNOWN_SECRET,
        )
        val admitted = scope.headers(input, initial, ScopedRequestRole.MEDIA)
        assertTrue(admitted.value("FilmHub-Auth") == CUSTOM_SECRET)
        assertTrue(admitted.value("Authorization") == AUTH_SECRET)
        assertEquals("protocol-fixture", admitted.value("User-Agent"))
        assertNull(admitted.value("Unclassified-Credential"))

        for ((url, role) in listOf(
            initial to ScopedRequestRole.REDIRECT,
            "https://other-media.fixture.test/episode.mp4" to ScopedRequestRole.MEDIA,
            initial to ScopedRequestRole.DISCOVERY,
            initial to null,
        )) {
            val filtered = scope.headers(input, url, role)
            assertNull(filtered.value("FilmHub-Auth"))
            assertNull(filtered.value("Authorization"))
            assertNull(filtered.value("Unclassified-Credential"))
        }
    }

    @Test fun e3DiscoveryAndMediaCredentialsAreIsolatedInBothDirections() {
        val discoveryUrl = "$namespace/stream/anime/video.json"
        val discoveryGrant = ScopedCredentialGrant(
            "Discovery-Auth", namespace, ScopedRequestRole.DISCOVERY,
        )
        bind(setOf(mediaGrant, discoveryGrant))
        val media = mediaScope()
        val discovery = requireNotNull(ScopedTransportPolicy.create(
            lease, discoveryUrl, ScopedRequestRole.DISCOVERY,
        ) { clock })
        val input = mapOf(
            "FilmHub-Auth" to CUSTOM_SECRET,
            "Discovery-Auth" to DISCOVERY_SECRET,
            "User-Agent" to "protocol-fixture",
        )
        val mediaHeaders = media.headers(input, initial, ScopedRequestRole.MEDIA)
        assertTrue(mediaHeaders.value("FilmHub-Auth") == CUSTOM_SECRET)
        assertNull(mediaHeaders.value("Discovery-Auth"))
        val discoveryHeaders = discovery.headers(input, discoveryUrl, ScopedRequestRole.DISCOVERY)
        assertTrue(discoveryHeaders.value("Discovery-Auth") == DISCOVERY_SECRET)
        assertNull(discoveryHeaders.value("FilmHub-Auth"))
    }

    @Test fun e3ProviderIdentityRevisionAndConfigurationMismatchCannotReuseBinding() {
        val otherIdentity = identity.copy(providerNamespace = "https://other-provider.fixture.test")
        val otherLease = lease.copy(
            id = "other-lease", ownerNonce = "other-nonce", identity = otherIdentity,
            discoveryOrigin = otherIdentity.providerNamespace,
            mediaHosts = setOf("media.fixture.test"),
        )
        bind(setOf(mediaGrant))
        val state = requireNotNull(PlaybackHostRegistry.scopeState(lease.id, lease.ownerNonce, clock))
        val policy = ScopedCredentialPolicy.bound(state)
        val crossProvider = policy.filter(
            otherLease, mapOf("FilmHub-Auth" to CUSTOM_SECRET), initial, ScopedRequestRole.MEDIA,
            initial, ScopedRequestRole.MEDIA, destinationAllowed = true, authorityLive = { true },
        )
        assertTrue(crossProvider.isEmpty())
        assertTrue(PlaybackHostRegistry.registerScope(otherLease, now))
        assertNull(ScopedTransportPolicy.create(
            otherLease, initial, ScopedRequestRole.MEDIA,
        ) { clock }?.headers(
            mapOf("FilmHub-Auth" to CUSTOM_SECRET), initial, ScopedRequestRole.MEDIA,
        )?.value("FilmHub-Auth"))

        for (call in listOf(
            { ScopedCredentialPolicy.bind(lease, "https://wrong.fixture.test", "provider", "credential-revision", "credential-digest", setOf(mediaGrant)) { clock } },
            { ScopedCredentialPolicy.bind(lease, namespace, "provider", "stale-revision", "credential-digest", setOf(mediaGrant)) { clock } },
            { ScopedCredentialPolicy.bind(lease, namespace, "provider", "credential-revision", "stale-digest", setOf(mediaGrant)) { clock } },
            { ScopedCredentialPolicy.bind(lease, namespace, " ", "credential-revision", "credential-digest", setOf(mediaGrant)) { clock } },
        )) assertFalse(call())
    }

    @Test fun e3UnsafeValuesMalformedNamesAndCaseCollisionsNeverAttach() {
        bind(setOf(mediaGrant))
        val headers = mediaScope().headers(linkedMapOf(
            "FilmHub-Auth" to "first-ambiguous-fixture",
            "filmhub-auth" to "second-ambiguous-fixture",
            "Authorization" to "line1\r\nline2",
            "Cookie" to " ",
            "Proxy-Authorization" to "x".repeat(501),
            "Unknown-Scoped" to UNKNOWN_SECRET,
            "Bad Header" to CUSTOM_SECRET,
            "Host" to "foreign.fixture.test",
            "Range" to "bytes=0-999999",
            "User-Agent" to "protocol-fixture",
        ), initial, ScopedRequestRole.MEDIA)
        assertEquals(setOf("User-Agent"), headers.keys)
    }

    @Test fun e3ProviderMetadataCannotDowngradeOrOverrideTrustedCredentials() {
        val grants = setOf(mediaGrant)
        val merged = ScopedCredentialPolicy.candidateHeaders(linkedMapOf(
            "Authorization" to AUTH_SECRET,
            "FilmHub-Auth" to CUSTOM_SECRET,
            "User-Agent" to "owner-protocol",
        ), linkedMapOf(
            "authorization" to "untrusted-replacement",
            "filmhub-auth" to "untrusted-custom-replacement",
            "Provider-Introduced-Credential" to UNKNOWN_SECRET,
            "User-Agent" to "provider-protocol",
        ), grants)
        assertTrue(merged.value("Authorization") == AUTH_SECRET)
        assertTrue(merged.value("FilmHub-Auth") == CUSTOM_SECRET)
        assertNull(merged.value("Provider-Introduced-Credential"))
        assertEquals("owner-protocol", merged.value("User-Agent"))
    }

    @Test fun tsg20OwnerProtocolValuesWinOverMetadataIncludingCaseAliases() {
        for (name in listOf(
            "User-Agent", "Referer", "Accept", "Accept-Language", "Cache-Control", "If-Match",
            "If-Modified-Since", "If-None-Match", "If-Unmodified-Since", "Pragma",
        )) {
            val owner = if (name == "Referer") "$namespace/watch?token=$AUTH_SECRET" else "owner-fixture"
            for (alias in listOf(name, name.lowercase(), name.uppercase())) {
                val merged = ScopedCredentialPolicy.candidateHeaders(
                    mapOf(name to owner), mapOf(alias to "metadata-replacement"), emptySet(),
                )
                assertTrue("Trusted owner value must win", merged[name] == owner)
                assertEquals(setOf(name), merged.keys)
            }
        }
    }

    @Test fun tsg21MetadataAugmentsOnlyAbsentProtocolNamesWithoutReclassification() {
        val merged = ScopedCredentialPolicy.candidateHeaders(
            mapOf("User-Agent" to "owner-fixture", "Authorization" to AUTH_SECRET),
            linkedMapOf(
                "Accept" to "video/*", "Accept-Language" to "tr",
                "Referer" to "$namespace/watch", "Authorization" to UNKNOWN_SECRET,
                "FilmHub-Auth" to CUSTOM_SECRET, "Host" to "foreign.fixture.test",
                "Range" to "bytes=0-99", "Unknown" to UNKNOWN_SECRET,
            ), setOf(mediaGrant),
        )
        assertEquals(setOf("User-Agent", "Authorization", "Accept", "Accept-Language", "Referer"), merged.keys)
        assertEquals("video/*", merged["Accept"])
        assertEquals("tr", merged["Accept-Language"])
        assertEquals("$namespace/watch", merged["Referer"])
        assertTrue(merged["Authorization"] == AUTH_SECRET)
        // A trusted declaration takes precedence over the protocol allow-list, never vice versa.
        val declared = setOf(ScopedCredentialGrant("Referer", initial, ScopedRequestRole.MEDIA))
        assertTrue(ScopedCredentialPolicy.candidateHeaders(
            emptyMap(), mapOf("rEfErEr" to CUSTOM_SECRET), declared,
        ).isEmpty())
        assertTrue(ScopedCredentialPolicy.candidateHeaders(
            mapOf("Referer" to CUSTOM_SECRET), mapOf("referer" to UNKNOWN_SECRET), declared,
        )["Referer"] == CUSTOM_SECRET)
    }

    @Test fun tsg22MetadataCannotResurrectAmbiguousUnsafeOrBoundedOutOwnerValues() {
        val owners = listOf(
            linkedMapOf("User-Agent" to "owner-a", "user-agent" to "owner-b"),
            mapOf("User-Agent" to "unsafe\r\nowner"),
            mapOf("User-Agent" to "x".repeat(501)),
            linkedMapOf<String, String>().apply {
                repeat(10) { put("Unknown-$it", "fixture") }
                put("User-Agent", "bounded-out-owner")
            },
        )
        owners.forEach { owner ->
            assertNull(ScopedCredentialPolicy.candidateHeaders(
                owner, mapOf("USER-AGENT" to "metadata-replacement"), emptySet(),
            ).value("User-Agent"))
        }
        assertTrue(ScopedCredentialPolicy.candidateHeaders(
            emptyMap(), linkedMapOf("Accept" to "first", "accept" to "second"), emptySet(),
        ).isEmpty())
        assertEquals(mapOf("User-Agent" to "same"), ScopedCredentialPolicy.candidateHeaders(
            linkedMapOf("User-Agent" to "same", "user-agent" to "same"),
            mapOf("USER-AGENT" to "replacement"), emptySet(),
        ))
    }

    @Test fun tsg23UrlBearingHeadersStayInAuthorizedInitialOriginAndRole() {
        val scope = mediaScope()
        val referer = "$namespace/watch/private-path?token=$AUTH_SECRET"
        val input = mapOf(
            "rEfErEr" to referer, "User-Agent" to "fixture", "Origin" to namespace,
            "Location" to referer, "Content-Location" to referer, "Link" to referer,
        )
        val sameContext = scope.headers(input, initial, ScopedRequestRole.MEDIA)
        assertTrue(sameContext.value("Referer") == referer)
        assertEquals(setOf("rEfErEr", "User-Agent"), sameContext.keys)
        for ((url, role) in listOf(
            "https://other-media.fixture.test/episode.mp4" to ScopedRequestRole.MEDIA,
            "https://redirect-a.fixture.test/episode.mp4" to ScopedRequestRole.REDIRECT,
            "https://segment.fixture.test/child" to ScopedRequestRole.SEGMENT,
            "https://key.fixture.test/child" to ScopedRequestRole.KEY,
            initial to ScopedRequestRole.REDIRECT,
        )) {
            assertEquals(mapOf("User-Agent" to "fixture"), scope.headers(input, url, role))
        }
        val endpoint = "$namespace/stream/anime/video.json"
        val discovery = requireNotNull(ScopedTransportPolicy.create(
            lease, endpoint, ScopedRequestRole.DISCOVERY,
        ) { clock })
        assertTrue(discovery.headers(input, endpoint, ScopedRequestRole.DISCOVERY).value("Referer") == referer)
        assertNull(discovery.headers(input, initial, ScopedRequestRole.MEDIA).value("Referer"))
    }

    @Test fun tsg23TransportStripsRefererOnSameOriginRedirectAndNeverRestoresIt() = runBlocking {
        val redirectLease = lease.copy(
            id = "referrer-lease", redirectHosts = lease.redirectHosts + "media.fixture.test",
        )
        assertTrue(PlaybackHostRegistry.registerScope(redirectLease, now))
        val scope = requireNotNull(ScopedTransportPolicy.create(
            redirectLease, initial, ScopedRequestRole.MEDIA,
        ) { clock })
        val destinations = listOf(
            "https://media.fixture.test/next.mp4",
            "https://redirect-a.fixture.test/next.mp4",
            "https://media.fixture.test/final.mp4",
        )
        val requests = mutableListOf<FixtureConnection>()
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { url ->
            FixtureConnection(url, destinations.getOrNull(requests.size)).also(requests::add)
        }
        val referer = "$namespace/private?token=$AUTH_SECRET"
        val result = transport.fetch(
            PlaybackUrlPolicy(redirectLease.allHosts()) { listOf("93.184.216.34") }, initial,
            mapOf("rEfErEr" to referer, "Authorization" to AUTH_SECRET, "User-Agent" to "fixture"),
            "video/*", scope = scope,
        )
        assertNotNull(result.fetched)
        assertEquals(4, requests.size)
        assertTrue(requests.first().sent.value("Referer") == referer)
        assertTrue(requests.first().sent.value("Authorization") == AUTH_SECRET)
        requests.drop(1).forEach {
            assertNull(it.sent.value("Referer"))
            assertNull(it.sent.value("Authorization"))
            assertEquals("fixture", it.sent.value("User-Agent"))
        }
        assertTrue(requests.all { it.disconnected })
    }

    @Test fun e3AuthorizedRedirectNeverReceivesOrRestoresCredentials() = runBlocking {
        bind(setOf(mediaGrant))
        val destinations = listOf(
            "https://redirect-a.fixture.test/first.mp4",
            "https://redirect-b.fixture.test/final.mp4",
        )
        val requests = mutableListOf<FixtureConnection>()
        val transport = fixtureBoundedTransport({ listOf("93.184.216.34") }) { url ->
            val index = requests.size
            FixtureConnection(url, destinations.getOrNull(index)).also(requests::add)
        }
        val result = transport.fetch(
            PlaybackUrlPolicy(lease.allHosts()) { listOf("93.184.216.34") }, initial,
            mapOf("FilmHub-Auth" to CUSTOM_SECRET, "Authorization" to AUTH_SECRET, "User-Agent" to "fixture"),
            "video/*", scope = mediaScope(),
        )
        assertNotNull(result.fetched)
        assertEquals(3, requests.size)
        assertTrue(requests.first().sent.value("FilmHub-Auth") == CUSTOM_SECRET)
        assertTrue(requests.first().sent.value("Authorization") == AUTH_SECRET)
        requests.drop(1).forEach {
            assertNull(it.sent.value("FilmHub-Auth"))
            assertNull(it.sent.value("Authorization"))
            assertEquals("fixture", it.sent.value("User-Agent"))
        }
        assertTrue(requests.all { it.disconnected })
    }

    @Test fun e3ExpiredRevokedAndInvalidatedAuthorityCannotAttachCredentials() {
        bind(setOf(mediaGrant))
        val input = mapOf("FilmHub-Auth" to CUSTOM_SECRET, "Authorization" to AUTH_SECRET)
        val expiring = mediaScope()
        clock = lease.expiresAtMillis
        assertTrue(expiring.headers(input, initial, ScopedRequestRole.MEDIA).isEmpty())

        clock = now
        PlaybackHostRegistry.clear()
        assertTrue(PlaybackHostRegistry.registerScope(lease, now))
        bind(setOf(mediaGrant))
        val revoked = mediaScope()
        assertTrue(PlaybackHostRegistry.revokeScope(lease.id, lease.ownerNonce, now))
        assertTrue(revoked.headers(input, initial, ScopedRequestRole.MEDIA).isEmpty())

        PlaybackHostRegistry.clear()
        assertTrue(PlaybackHostRegistry.registerScope(lease, now))
        bind(setOf(mediaGrant))
        val invalidated = mediaScope()
        assertEquals(1, PlaybackHostRegistry.invalidateByNamespace(namespace))
        assertTrue(invalidated.headers(input, initial, ScopedRequestRole.MEDIA).isEmpty())
    }

    @Test fun e3CredentialsCreateNoOwnerGrantLegacyFallbackProductionProviderOrSecretDiagnostic() {
        val state = requireNotNull(PlaybackHostRegistry.scopeState(lease.id, lease.ownerNonce, clock))
        val owner = AnimeOwnerAuthorization(
            namespace, setOf("media.fixture.test"),
            headers = mapOf("FilmHub-Auth" to CUSTOM_SECRET), credentialGrants = setOf(mediaGrant),
        )
        val text = listOf(
            ScopedCredentialPolicy.bound(state), mediaGrant, owner, mediaScope(),
            ResolvedPlayback(initial, "video/mp4", owner.headers, candidateId = "fixture"),
            BoundedPlaybackTransport.Fetched(initial, "private-body", "video/mp4"),
        ).joinToString()
        for (private in listOf(CUSTOM_SECRET, AUTH_SECRET, UNKNOWN_SECRET, namespace, "credential-nonce")) {
            assertFalse(text.contains(private))
        }
        assertNull(PlaybackHostRegistry.authorizedHosts(AnimePlaybackResolverId, lease.allHosts()))
        assertNull(PlaybackCandidateProviders.production())
        assertTrue(ScopedCredentialPolicy.candidateHeaders(emptyMap(), owner.headers, owner.credentialGrants).isEmpty())
    }

    private fun bind(grants: Set<ScopedCredentialGrant>) {
        assertTrue(ScopedCredentialPolicy.bind(
            lease, namespace, "trusted-provider", "credential-revision", "credential-digest", grants,
        ) { clock })
    }

    private fun mediaScope() = requireNotNull(
        ScopedTransportPolicy.create(lease, initial, ScopedRequestRole.MEDIA) { clock },
    )

    private fun Map<String, String>.value(name: String): String? =
        entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private class FixtureConnection(url: URL, private val location: String?) : HttpsURLConnection(url) {
        val sent = linkedMapOf<String, String>()
        var disconnected = false
        override fun setRequestProperty(key: String, value: String) { sent[key] = value }
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun getResponseCode() = if (location == null) 200 else 302
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getContentType() = "video/mp4"
        override fun getContentLengthLong() = 1L
        override fun getInputStream() = ByteArrayInputStream(byteArrayOf(1))
        override fun getCipherSuite() = "fixture-not-TLS"
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates(): Array<Certificate> = emptyArray()
    }

    private companion object {
        const val AUTH_SECRET = "synthetic-e3-standard-secret"
        const val CUSTOM_SECRET = "synthetic-e3-custom-secret"
        const val DISCOVERY_SECRET = "synthetic-e3-discovery-secret"
        const val UNKNOWN_SECRET = "synthetic-e3-unknown-secret"
        const val AnimePlaybackResolverId = "stremio-anime"
    }
}
