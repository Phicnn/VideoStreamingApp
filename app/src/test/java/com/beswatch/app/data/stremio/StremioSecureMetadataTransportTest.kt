package com.beswatch.app.data.stremio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StremioSecureMetadataTransportTest {
    @Test fun realStreamLookupUsesDnsGuardAndParsesBoundedJson() = runBlocking {
        val connections = mutableListOf<FixtureConnection>()
        val streams = StremioClient(
            connectionFactory = { url -> FixtureConnection(url).also(connections::add) },
            resolve = { listOf("93.184.216.34") },
        ).fetchStreams("https://provider.fixture.test/stream/series/raw%20id.json")
        assertEquals("https://media.fixture.test/episode.mp4", streams.single().url)
        assertEquals("application/json", connections.single().headers["Accept"]?.substringBefore(','))
        assertTrue(connections.single().disconnected)
    }

    @Test fun missingOrEmptyContentTypeStillParsesValidBoundedJson() = runBlocking {
        for (contentType in listOf<String?>(null, "")) {
            val connections = mutableListOf<FixtureConnection>()
            val streams = StremioClient(
                connectionFactory = { url ->
                    FixtureConnection(url, contentType = contentType).also(connections::add)
                },
                resolve = { listOf("93.184.216.34") },
            ).fetchStreams("https://provider.fixture.test/stream/series/raw%20id.json")
            assertEquals("https://media.fixture.test/episode.mp4", streams.single().url)
            assertEquals("application/json", connections.single().headers["Accept"]?.substringBefore(','))
            assertTrue(connections.single().disconnected)
        }
    }

    @Test fun privateDnsAndCrossHostRedirectNeverOpenNextConnection() = runBlocking {
        var calls = 0
        val privateResult = runCatching {
            StremioClient(
                connectionFactory = { calls++; FixtureConnection(it) },
                resolve = { listOf("10.0.0.8") },
            ).fetchStreams("https://provider.fixture.test/stream/series/id.json")
        }
        assertTrue(privateResult.exceptionOrNull() is StremioSecurityException)
        assertEquals(0, calls)

        val requests = mutableListOf<FixtureConnection>()
        val redirected = runCatching {
            StremioClient(
                connectionFactory = { FixtureConnection(it, status = 302, location = "https://other.fixture.test/x").also(requests::add) },
                resolve = { host ->
                    calls++
                    if (host == "other.fixture.test") throw AssertionError("Cross-host DNS must not resolve")
                    listOf("93.184.216.34")
                },
            ).fetchStreams("https://provider.fixture.test/stream/series/id.json")
        }
        assertTrue(redirected.exceptionOrNull() is StremioSecurityException)
        assertEquals(1, requests.size)
        assertTrue(requests.single().disconnected)
    }

    @Test fun htmlIsRejectedWithoutBeingParsedAndParentCancellationIsRethrown() = runBlocking {
        val html = runCatching {
            StremioClient(
                connectionFactory = { FixtureConnection(it, contentType = "text/html") },
                resolve = { listOf("93.184.216.34") },
            ).fetchStreams("https://provider.fixture.test/stream/series/id.json")
        }
        assertTrue(html.exceptionOrNull() is StremioException)

        val cancelled = runCatching {
            kotlinx.coroutines.withTimeout(1) {
                StremioClient(
                    connectionFactory = { FixtureConnection(it, blockResponse = true) },
                    resolve = { listOf("93.184.216.34") },
                ).fetchStreams("https://provider.fixture.test/stream/series/id.json")
            }
        }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
    }

    // ANIME-UNIFIED-SERIES-001: the Kitsu relationship request must carry the JSON:API Accept
    // value. Asserted on the captured request headers at the transport boundary, not on a
    // mocked relation result.
    @Test fun kitsuRelationshipRequestSendsJsonApiAcceptAndParsesJsonApiBody() = runBlocking {
        val connections = mutableListOf<FixtureConnection>()
        val json = StremioClient(
            connectionFactory = { url ->
                FixtureConnection(url, contentType = "application/vnd.api+json", body = KITSU_BODY)
                    .also(connections::add)
            },
            resolve = { listOf("93.184.216.34") },
        ).fetchKitsuRelations("kitsu:50024")
        assertEquals("application/vnd.api+json", connections.single().headers["Accept"])
        assertEquals(
            "https://kitsu.io/api/edge/anime/50024/media-relationships?include=destination",
            connections.single().url.toString(),
        )
        // The legitimate JSON:API body still reaches the existing bounded parser unchanged.
        assertEquals(
            RelationEvidence.Complete(listOf(KitsuRelation("kitsu:13209", "prequel", false, "TV"))),
            KitsuRelationClient.parse(json),
        )
        assertTrue(connections.single().disconnected)
    }

    // ANIME-UNIFIED-SERIES-001: every ordinary Stremio JSON call keeps the previous Accept value
    // byte for byte, so the Kitsu correction cannot leak into catalog/meta/manifest behaviour.
    @Test fun ordinaryStremioJsonRequestsKeepPreviousAcceptValue() = runBlocking {
        val connections = mutableListOf<FixtureConnection>()
        val client = StremioClient(
            connectionFactory = { url ->
                val body = if (url.path.endsWith("/manifest.json")) MANIFEST_BODY else META_BODY
                FixtureConnection(url, body = body).also(connections::add)
            },
            resolve = { listOf("93.184.216.34") },
        )
        val manifest = client.fetchManifest("https://provider.fixture.test")
        val meta = client.fetchMeta("https://provider.fixture.test", manifest, "movie", "tt123")
        assertEquals("tt123", meta.id)
        assertEquals(2, connections.size)
        for (connection in connections) {
            assertEquals("application/json, application/*+json", connection.headers["Accept"])
        }
    }

    // ANIME-UNIFIED-SERIES-001: the JSON:API Accept value grants no permissive MIME bypass; a
    // non-JSON response type is still rejected before parsing.
    @Test fun nonJsonContentTypeIsStillRejectedForKitsuRequest() = runBlocking {
        for (contentType in listOf("text/html", "text/plain", "application/xml")) {
            val rejected = runCatching {
                StremioClient(
                    connectionFactory = { url ->
                        FixtureConnection(url, contentType = contentType, body = KITSU_BODY)
                    },
                    resolve = { listOf("93.184.216.34") },
                ).fetchKitsuRelations("kitsu:50024")
            }
            assertTrue("$contentType must be rejected", rejected.exceptionOrNull() is StremioException)
        }
    }

    private class FixtureConnection(
        url: URL,
        private val status: Int = 200,
        private val contentType: String? = "application/json; charset=utf-8",
        private val location: String? = null,
        private val blockResponse: Boolean = false,
        private val body: String = BODY,
    ) : HttpURLConnection(url) {
        val headers = linkedMapOf<String, String>()
        var disconnected = false
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun setRequestProperty(key: String?, value: String?) {
            if (key != null && value != null) headers[key] = value
        }
        override fun getResponseCode(): Int {
            if (blockResponse) Thread.sleep(20)
            return status
        }
        override fun getContentType(): String? = contentType
        override fun getHeaderField(name: String?): String? =
            if (name.equals("Location", true)) location else null
        override fun getContentLengthLong(): Long = body.toByteArray().size.toLong()
        override fun getInputStream() = ByteArrayInputStream(body.toByteArray())
    }

    companion object {
        private const val BODY = "{\"streams\":[{\"url\":\"https://media.fixture.test/episode.mp4\"}]}"
        private const val MANIFEST_BODY =
            "{\"id\":\"fixture\",\"name\":\"Fixture\",\"version\":\"1.0.0\"," +
                "\"resources\":[\"meta\"],\"types\":[\"movie\"],\"idPrefixes\":[\"tt\"]}"
        private const val META_BODY =
            "{\"meta\":{\"id\":\"tt123\",\"type\":\"movie\",\"name\":\"Fixture\"}}"
        private const val KITSU_BODY = "{\"data\":[" +
            "{\"attributes\":{\"role\":\"prequel\"}," +
            "\"relationships\":{\"destination\":{\"data\":{\"id\":\"13209\",\"type\":\"anime\"}}}}" +
            "],\"included\":[{\"id\":\"13209\",\"type\":\"anime\"," +
            "\"attributes\":{\"canonicalTitle\":\"Black Clover\",\"subtype\":\"TV\"}}]}"
    }
}
