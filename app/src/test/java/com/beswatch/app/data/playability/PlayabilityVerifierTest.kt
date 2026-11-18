package com.beswatch.app.data.playability

import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.PlaybackDescriptor
import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.SourceContentIdentity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PlayabilityVerifierTest {
    private val now = 1_000L
    private val m3uSource = HomeSource("m3u-source", "https://list.invalid/list.m3u", HomeProvider.M3U)
    private val hlsSource = HomeSource("hls-source", "https://cdn.invalid/live.m3u8", HomeProvider.HLS)
    private val archiveSource = HomeSource("archive-source", "https://archive.org/details/feature_films", HomeProvider.ARCHIVE)
    private val tilvidsSource = HomeSource("tilvids-source", "https://tilvids.com", HomeProvider.TILVIDS)

    @Test fun archiveDescriptorIsResolvedThenProbedAsStream() = runBlocking {
        val requested = mutableListOf<String>()
        var connection: FakeConnection? = null
        val verifier = verifier(
            connectionFactory = { url -> requested += url.toString(); FakeConnection(url, 206).also { connection = it } },
            archivePlayback = { identifier ->
                assertEquals("feature-film", identifier)
                PlaybackDescriptor("https://cdn.invalid/feature-film.mp4", "video/mp4", "Film")
            }
        )
        val record = verifier.verify(archiveSource, archiveItem("feature-film"))
        assertEquals(PlayabilityState.VERIFIED, record.state)
        assertEquals(PlayabilityEvidence.STREAM_PROBE, record.evidence)
        assertNull(record.failure)
        assertEquals("archive.feature_films:feature-film", record.contentKey)
        assertEquals(listOf("https://cdn.invalid/feature-film.mp4"), requested)
        // The resolved download URL is only range-probed: the media body is never read.
        assertEquals("bytes=0-0", connection!!.rangeHeader)
        assertFalse(connection!!.inputStreamOpened)
        assertTrue(connection!!.disconnected)
        assertEquals(now, record.checkedAtMillis)
        assertEquals(PlayabilityTtl.of(HomeProvider.ARCHIVE), record.ttlMillis)
        assertTrue(record.isFresh(now))
    }

    @Test fun m3uDirectStream206VerifiesWithoutReadingTheBody() = runBlocking {
        var connection: FakeConnection? = null
        val verifier = verifier(connectionFactory = { url -> FakeConnection(url, 206).also { connection = it } })
        val record = verifier.verify(m3uSource, playlistItem("https://cdn.invalid/movie.mp4"))
        assertEquals(PlayabilityState.VERIFIED, record.state)
        assertEquals(PlayabilityEvidence.STREAM_PROBE, record.evidence)
        assertNull(record.failure)
        assertEquals("m3u-source", record.sourceKey)
        assertEquals(HomeProvider.M3U, record.provider)
        assertEquals(PlayabilityTtl.of(HomeProvider.M3U), record.ttlMillis)
        assertTrue(record.isFresh(now))
        assertEquals("bytes=0-0", connection!!.rangeHeader)
        assertFalse(connection!!.inputStreamOpened)
        assertTrue(connection!!.disconnected)
    }

    @Test fun hlsManifestsVerifyAsManifestProbesForBothProviders() = runBlocking {
        for ((source, item) in listOf(hlsSource to hlsItem(hlsSource.url), m3uSource to playlistItem("https://cdn.invalid/live.m3u8"))) {
            var connection: FakeConnection? = null
            val verifier = verifier(connectionFactory = { url -> FakeConnection(url, 200, MANIFEST.toByteArray()).also { connection = it } })
            val record = verifier.verify(source, item)
            assertEquals(PlayabilityState.VERIFIED, record.state)
            assertEquals(PlayabilityEvidence.MANIFEST_PROBE, record.evidence)
            assertEquals(PlayabilityTtl.of(source.provider), record.ttlMillis)
            assertTrue(record.isFresh(now))
            assertNull(connection!!.rangeHeader)
            assertTrue(connection!!.inputStreamOpened)
            assertTrue(connection!!.disconnected)
        }
    }

    @Test fun tilvidsDetailResultIsProbedAndAnHlsResultIsAValidatedManifest() = runBlocking {
        val uuid = "00000000-0000-0000-0000-000000000001"
        val requested = mutableListOf<String>()
        val verifier = verifier(
            connectionFactory = { url -> requested += url.toString(); FakeConnection(url, 200, MANIFEST.toByteArray()) },
            tilvidsPlayback = { id -> assertEquals(uuid, id); "https://cdn.invalid/video.m3u8?sig=one" }
        )
        val record = verifier.verify(tilvidsSource, tilvidsItem(uuid))
        assertEquals(PlayabilityState.VERIFIED, record.state)
        assertEquals(PlayabilityEvidence.MANIFEST_PROBE, record.evidence)
        assertEquals(listOf("https://cdn.invalid/video.m3u8?sig=one"), requested)
    }

    @Test fun tilvidsMp4DetailResultUsesARangeStreamProbe() = runBlocking {
        val uuid = "00000000-0000-0000-0000-000000000002"
        var connection: FakeConnection? = null
        val verifier = verifier(
            connectionFactory = { url -> FakeConnection(url, 206).also { connection = it } },
            tilvidsPlayback = { "https://cdn.invalid/video.mp4" })
        val record = verifier.verify(tilvidsSource, tilvidsItem(uuid))
        assertEquals(PlayabilityState.VERIFIED, record.state)
        assertEquals(PlayabilityEvidence.STREAM_PROBE, record.evidence)
        assertEquals("bytes=0-0", connection!!.rangeHeader)
        assertFalse(connection!!.inputStreamOpened)
        assertTrue(connection!!.disconnected)
    }

    @Test fun aHungResolutionIsBoundedByTheWholeItemBudget() = runBlocking {
        withTimeout(5_000) {
            val verifier = DefaultPlayabilityVerifier(
                connectionFactory = { error("no probe expected") },
                archivePlayback = { awaitCancellation() },
                budget = ProbeBudget.CATALOGUE.copy(totalMillis = 100),
                nowMillis = { now })
            val record = verifier.verify(archiveSource, archiveItem("feature-film"))
            assertEquals(PlayabilityState.FAILED, record.state)
            assertEquals(ArchiveErrorKind.TIMEOUT, record.failure)
            assertNull(record.evidence)
        }
    }

    @Test fun rateLimitCarriesTheProvidersRetryAfterForTheShelfCooldown() = runBlocking {
        val verifier = verifier(connectionFactory = { url -> FakeConnection(url, 429) })
        val record = verifier.verify(m3uSource, playlistItem("https://cdn.invalid/movie.mp4"))
        assertEquals(PlayabilityState.FAILED, record.state)
        assertEquals(ArchiveErrorKind.RATE_LIMIT, record.failure)
        assertEquals(45L, record.retryAfterSeconds)
    }

    @Test fun sixArchiveItemsUseOneResolutionAndOneRangeProbeEach() = runBlocking {
        var resolutions = 0
        val probes = mutableListOf<String>()
        val verifier = verifier(
            connectionFactory = { url -> probes += url.toString(); FakeConnection(url, 206) },
            archivePlayback = { identifier ->
                resolutions++
                PlaybackDescriptor("https://cdn.invalid/$identifier.mp4", "video/mp4", identifier)
            })
        (1..HomeSources.VERIFY_WINDOW).forEach { verifier.verify(archiveSource, archiveItem("film_$it")) }
        // Window of 6: 6 resolutions + 6 range probes; the shelf adds exactly one catalogue load.
        assertEquals(HomeSources.VERIFY_WINDOW, resolutions)
        assertEquals(HomeSources.VERIFY_WINDOW, probes.size)
        assertEquals(13, 1 + resolutions + probes.size)
    }

    @Test fun evidenceVocabularyCannotExpressMetadataOrCatalogueProof() {
        assertEquals(setOf("STREAM_PROBE", "MANIFEST_PROBE"), PlayabilityEvidence.values().map { it.name }.toSet())
    }

    @Test fun archiveCatalogueItemWithoutPlayableDescriptorIsNeverVerified() = runBlocking {
        val verifier = verifier(archivePlayback = { throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE) })
        val record = verifier.verify(archiveSource, archiveItem("feature-film"))
        assertEquals(PlayabilityState.FAILED, record.state)
        assertNull(record.evidence)
        assertEquals(ArchiveErrorKind.UNAVAILABLE, record.failure)
        assertFalse(record.isFresh(record.checkedAtMillis))
    }

    @Test fun catalogueListingServedAtAnHlsUrlIsNotAValidatedManifest() = runBlocking {
        val listing = "#EXTM3U\n#EXTINF:10,Film\na.mp4\n"
        val verifier = verifier(connectionFactory = { url -> FakeConnection(url, 200, listing.toByteArray()) })
        val record = verifier.verify(m3uSource, playlistItem("https://cdn.invalid/channel.m3u8"))
        assertEquals(PlayabilityState.FAILED, record.state)
        assertEquals(ArchiveErrorKind.PARSE, record.failure)
        assertFalse(record.isFresh(record.checkedAtMillis))
    }

    @Test fun httpFailuresMapOntoExistingArchiveErrorKinds() = runBlocking {
        val cases = listOf(401 to ArchiveErrorKind.ACCESS, 403 to ArchiveErrorKind.ACCESS,
            404 to ArchiveErrorKind.UNAVAILABLE, 410 to ArchiveErrorKind.UNAVAILABLE,
            429 to ArchiveErrorKind.RATE_LIMIT, 500 to ArchiveErrorKind.NETWORK)
        for ((status, kind) in cases) {
            val verifier = verifier(connectionFactory = { url -> FakeConnection(url, status) })
            val record = verifier.verify(m3uSource, playlistItem("https://cdn.invalid/movie.mp4"))
            assertEquals("HTTP $status", PlayabilityState.FAILED, record.state)
            assertEquals("HTTP $status", kind, record.failure)
            assertNull("HTTP $status", record.evidence)
            assertFalse("HTTP $status", record.isFresh(now))
        }
    }

    @Test fun socketTimeoutBecomesFailedTimeout() = runBlocking {
        val verifier = verifier(connectionFactory = { url -> FakeConnection(url, 200).apply { timeout = true } })
        val record = verifier.verify(hlsSource, hlsItem(hlsSource.url))
        assertEquals(PlayabilityState.FAILED, record.state)
        assertEquals(ArchiveErrorKind.TIMEOUT, record.failure)
        assertFalse(record.isFresh(now))
    }

    @Test fun missingStreamReferenceFailsWithoutAnyRequest() = runBlocking {
        val item = HomeSourceItem("id", "Video", null, null, SourceContentIdentity.pending(ContentProvider.M3U))
        val record = verifier().verify(m3uSource, item)
        assertEquals(PlayabilityState.FAILED, record.state)
        assertEquals(ArchiveErrorKind.UNAVAILABLE, record.failure)
    }

    @Test fun redirectsAreFollowedButBounded() = runBlocking {
        val requested = mutableListOf<String>()
        val followed = verifier(connectionFactory = { url ->
            requested += url.toString()
            if (requested.size == 1) FakeConnection(url, 302, location = "/final.mp4") else FakeConnection(url, 206)
        })
        val record = followed.verify(m3uSource, playlistItem("https://cdn.invalid/start.mp4"))
        assertEquals(PlayabilityState.VERIFIED, record.state)
        assertEquals(listOf("https://cdn.invalid/start.mp4", "https://cdn.invalid/final.mp4"), requested)

        var calls = 0
        val loop = verifier(connectionFactory = { url -> calls++; FakeConnection(url, 302, location = "/loop.mp4") })
        val failed = loop.verify(m3uSource, playlistItem("https://cdn.invalid/loop.mp4"))
        assertEquals(PlayabilityState.FAILED, failed.state)
        assertEquals(ArchiveErrorKind.NETWORK, failed.failure)
        assertEquals(DefaultPlayabilityVerifier.MAX_REDIRECTS + 1, calls)
    }

    @Test fun oversizedManifestIsNotProof() = runBlocking {
        val verifier = verifier(connectionFactory = { url ->
            FakeConnection(url, 200, ByteArray(DefaultPlayabilityVerifier.MAX_MANIFEST_BYTES + 1))
        })
        val record = verifier.verify(hlsSource, hlsItem(hlsSource.url))
        assertEquals(PlayabilityState.FAILED, record.state)
        assertEquals(ArchiveErrorKind.PARSE, record.failure)
    }

    @Test fun cancellationDisconnectsAnInFlightProbe() = runBlocking {
        withTimeout(5_000) {
            val entered = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            lateinit var connection: FakeConnection
            val verifier = verifier(connectionFactory = { url ->
                object : FakeConnection(url, 206) {
                    override fun getResponseCode(): Int {
                        entered.complete(Unit)
                        release.await(3, TimeUnit.SECONDS)
                        return 206
                    }
                    override fun disconnect() {
                        super.disconnect()
                        release.countDown()
                    }
                }.also { connection = it }
            })
            val task = async { runCatching { verifier.verify(m3uSource, playlistItem("https://cdn.invalid/movie.mp4")) } }
            entered.await()
            task.cancelAndJoin()
            assertTrue(connection.disconnected)
        }
    }

    @Test fun catalogueBudgetSetsShortSocketTimeoutsAndTheDefaultEnvelopeIsUnchanged() = runBlocking {
        var catalogue: FakeConnection? = null
        val short = DefaultPlayabilityVerifier(
            connectionFactory = { url -> FakeConnection(url, 206).also { catalogue = it } },
            budget = ProbeBudget.CATALOGUE, nowMillis = { now })
        assertEquals(PlayabilityState.VERIFIED, short.verify(m3uSource, playlistItem("https://cdn.invalid/catalogue.mp4")).state)
        assertEquals(3_000, catalogue!!.connectTimeout)
        assertEquals(3_000, catalogue!!.readTimeout)
        assertEquals(ProbeBudget.CATALOGUE.connectMillis, catalogue!!.connectTimeout)
        assertEquals(ProbeBudget.CATALOGUE.readMillis, catalogue!!.readTimeout)
        assertEquals(6_000L, ProbeBudget.CATALOGUE.totalMillis)
        assertEquals(15_000L, ProbeBudget.DEFAULT.totalMillis)

        var standard: FakeConnection? = null
        val default = DefaultPlayabilityVerifier(
            connectionFactory = { url -> FakeConnection(url, 206).also { standard = it } },
            nowMillis = { now })
        assertEquals(PlayabilityState.VERIFIED, default.verify(m3uSource, playlistItem("https://cdn.invalid/default.mp4")).state)
        assertEquals(10_000, standard!!.connectTimeout)
        assertEquals(10_000, standard!!.readTimeout)
    }

    @Test fun probeBudgetTotalMillisIsTheOverallProbeDeadline() = runBlocking {
        withTimeout(5_000) {
            val release = CountDownLatch(1)
            lateinit var connection: FakeConnection
            val verifier = DefaultPlayabilityVerifier(
                connectionFactory = { url ->
                    object : FakeConnection(url, 206) {
                        override fun getResponseCode(): Int {
                            release.await(3, TimeUnit.SECONDS)
                            return 206
                        }
                        override fun disconnect() {
                            super.disconnect()
                            release.countDown()
                        }
                    }.also { connection = it }
                },
                budget = ProbeBudget.CATALOGUE.copy(totalMillis = 100),
                nowMillis = { now })
            val record = verifier.verify(m3uSource, playlistItem("https://cdn.invalid/slow.mp4"))
            assertEquals(PlayabilityState.FAILED, record.state)
            assertEquals(ArchiveErrorKind.TIMEOUT, record.failure)
            assertEquals(ProbeBudget.CATALOGUE.connectMillis, connection.connectTimeout)
        }
    }

    private fun verifier(
        connectionFactory: (URL) -> HttpURLConnection = { error("no probe expected") },
        archivePlayback: suspend (String) -> PlaybackDescriptor = { error("no archive resolution expected") },
        tilvidsPlayback: suspend (String) -> String = { error("no Tilvids resolution expected") }
    ) = DefaultPlayabilityVerifier(connectionFactory, archivePlayback, tilvidsPlayback, nowMillis = { now })

    private fun playlistItem(url: String) =
        HomeSourceItem(url, "Video", null, url, SourceContentIdentity.pending(ContentProvider.M3U))

    private fun hlsItem(url: String) =
        HomeSourceItem(url, "Live", null, url, SourceContentIdentity.pending(ContentProvider.HLS))

    private fun archiveItem(identifier: String) =
        HomeSourceItem(identifier, "Film", null, null, requireNotNull(SourceContentIdentity.archiveFeatureFilm(identifier)))

    private fun tilvidsItem(uuid: String) =
        HomeSourceItem(uuid, "Video", null, null, requireNotNull(SourceContentIdentity.tilvids(uuid)))

    private open class FakeConnection(
        url: URL,
        private val status: Int = 200,
        private val body: ByteArray = byteArrayOf(),
        private val location: String? = null
    ) : HttpURLConnection(url) {
        var timeout = false

        @Volatile var disconnected = false
        @Volatile var inputStreamOpened = false
        @Volatile var rangeHeader: String? = null
        @Volatile var acceptHeader: String? = null

        override fun connect() = Unit
        override fun usingProxy() = false
        override fun disconnect() { disconnected = true }
        override fun getResponseCode(): Int {
            if (timeout) throw SocketTimeoutException("simulated timeout")
            return status
        }
        override fun getHeaderField(name: String?): String? = when (name) {
            "Location" -> location
            "Retry-After" -> "45"
            else -> null
        }
        override fun getContentLengthLong() = body.size.toLong()
        override fun getInputStream(): InputStream {
            inputStreamOpened = true
            return ByteArrayInputStream(body)
        }
        override fun setRequestProperty(key: String, value: String) {
            super.setRequestProperty(key, value)
            if (key.equals("Range", true)) rangeHeader = value
            if (key.equals("Accept", true)) acceptHeader = value
        }
    }

    private companion object {
        const val MANIFEST = "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:9.9,\nsegment0.ts\n"
    }
}
