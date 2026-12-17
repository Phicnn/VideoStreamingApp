package com.beswatch.app.data.web

import android.content.Context
import com.beswatch.app.data.catalog.ContentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * POC-02B service matrix: permission is separate from registration, known providers keep their
 * profile priority, and analysis output never writes FilmSource or playback evidence.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GenericAnalysisServiceTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before fun reset() {
        listOf("film_source_registry", "site_source_registry").forEach {
            app.getSharedPreferences(it, 0).edit().clear().commit()
        }
    }

    private fun site(url: String = "https://film.example/film/aile-plani-the-family-plan/") = SiteSource(
        sourceId = "site-film.example",
        providerId = "custom:film.example",
        siteName = "film.example",
        baseUrl = url,
        enabled = true,
        discoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
        playerCapabilities = setOf(PlaybackStrategy.UNSUPPORTED),
        allowedHosts = setOf("film.example"),
        lastCheckedAt = null,
        contentCategories = setOf(ContentCategory.MOVIE),
    )

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/scraper/$name")?.bufferedReader()?.use { it.readText() }
            ?: error("Missing fixture $name")

    private class FakeTransport(
        private val html: String,
        val calls: MutableList<String> = mutableListOf(),
    ) : AnalysisHttpTransport {
        override suspend fun get(request: PinnedRequest): AnalysisHttpResponse {
            calls += request.pathAndQuery
            return AnalysisHttpResponse(200, "text/html; charset=utf-8", null, html.toByteArray())
        }
    }

    private class TruncatedTransport : AnalysisHttpTransport {
        override suspend fun get(request: PinnedRequest): AnalysisHttpResponse =
            throw TruncatedResponseException("short body")
    }

    private class OversizedTransport : AnalysisHttpTransport {
        override suspend fun get(request: PinnedRequest): AnalysisHttpResponse =
            AnalysisHttpResponse(200, "text/html", null, "xxxxx".toByteArray(), truncated = true)
    }

    private class TimeoutTransport : AnalysisHttpTransport {
        override suspend fun get(request: PinnedRequest): AnalysisHttpResponse =
            throw SocketTimeoutException("stub")
    }

    private fun service(
        transport: AnalysisHttpTransport,
        permission: GenericAnalysisPermission = AllowlistedGenericAnalysisPermission(setOf("film.example")),
    ) = GenericAnalysisService(
        permission = permission,
        fetcherFor = { hosts ->
            ControlledHttpsPageFetcher(
                allowedHosts = hosts,
                transport = transport,
                hostResolver = { listOf(InetAddress.getByName("93.184.216.34")) },
            )
        },
        nowMillis = { 1_000L },
    )

    @Test fun permittedSourceReturnsMediaCandidateWithoutPlaybackProofOrFilmSource() {
        val transport = FakeTransport(fixture("generic_jsonld_movie.html"))
        val report = runBlockingService { service(transport).analyze(site()) }

        assertEquals(GenericAnalysisStatus.MEDIA_CANDIDATE, report.status)
        assertEquals("Aile Planı", report.title)
        assertEquals("2023", report.year)
        assertEquals(listOf("https://cdn.film.example/media/aile-plani/master.m3u8"), report.mediaCandidates)
        assertTrue(report.iframeCandidates.isEmpty())
        assertFalse(report.playbackVerified)
        assertEquals(listOf("/film/aile-plani-the-family-plan/"), transport.calls)
        assertTrue(FilmSourceStore(app.getSharedPreferences("film_source_registry", 0)).read().isEmpty())
    }

    @Test fun permissionDeniedPerformsZeroTransportCalls() {
        val transport = FakeTransport(fixture("generic_jsonld_movie.html"))
        val report = runBlockingService {
            service(transport, DisabledGenericAnalysisPermission).analyze(site())
        }

        assertEquals(GenericAnalysisStatus.PERMISSION_DENIED, report.status)
        assertTrue(transport.calls.isEmpty())
    }

    @Test fun knownProviderKeepsProfilePriorityEvenWhenGenericPermissionIsBroad() {
        val fullhd = SiteSourceFactory.fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        val transport = FakeTransport(fixture("generic_jsonld_movie.html"))
        val report = runBlockingService {
            service(transport, AllowlistedGenericAnalysisPermission(setOf("www.fullhdfilmizlesene.now")))
                .analyze(fullhd)
        }

        assertEquals(GenericAnalysisStatus.UNSUPPORTED, report.status)
        assertTrue(transport.calls.isEmpty())
    }

    /** yts-official is intentionally never fetched: URL-shape/type evaluation stays documentation-only. */
    @Test fun ytsShapedSourceIsPermissionDeniedAndNeverFetchedByDefault() {
        val yts = site("https://en.yts-official.com/movies")
        val transport = FakeTransport(fixture("generic_jsonld_movie.html"))
        val report = runBlockingService { service(transport, DisabledGenericAnalysisPermission).analyze(yts) }

        assertEquals(GenericAnalysisStatus.PERMISSION_DENIED, report.status)
        assertTrue(transport.calls.isEmpty())
    }

    @Test fun fetchFailureAndBlankBodyMapToUnreachableAndParseError() {
        val timeout = runBlockingService { service(TimeoutTransport()).analyze(site()) }
        assertEquals(GenericAnalysisStatus.UNREACHABLE, timeout.status)
        assertNull(timeout.pageUrl)

        val blank = runBlockingService { service(FakeTransport("   ")).analyze(site()) }
        assertEquals(GenericAnalysisStatus.PARSE_ERROR, blank.status)
    }

    @Test fun analyzerStatusesArePreservedAndUnsafeCandidatesAreDropped() {
        val content = runBlockingService {
            service(FakeTransport(fixture("generic_opengraph_h1.html"))).analyze(
                site("https://film.example/film/yildizlararasi/"),
            )
        }
        assertEquals(GenericAnalysisStatus.CONTENT_CANDIDATE, content.status)
        assertEquals("Yıldızlararası", content.title)

        val unsafe = runBlockingService {
            service(FakeTransport(fixture("generic_unsafe_urls.html"))).analyze(
                site("https://film.example/film/guvenli-film/"),
            )
        }
        assertEquals(GenericAnalysisStatus.CONTENT_CANDIDATE, unsafe.status)
        assertTrue(unsafe.mediaCandidates.isEmpty())
        assertTrue(unsafe.iframeCandidates.isEmpty())
    }

    @Test fun resolverAndTransportRunOffTheCallingThread() = kotlinx.coroutines.runBlocking {
        val caller = Thread.currentThread()
        var resolveThread: Thread? = null
        var fetchThread: Thread? = null
        val transport = object : AnalysisHttpTransport {
            override suspend fun get(request: PinnedRequest): AnalysisHttpResponse {
                fetchThread = Thread.currentThread()
                return AnalysisHttpResponse(
                    200,
                    "text/html; charset=utf-8",
                    null,
                    fixture("generic_jsonld_movie.html").toByteArray(),
                )
            }
        }
        val subject = GenericAnalysisService(
            permission = AllowlistedGenericAnalysisPermission(setOf("film.example")),
            fetcherFor = { hosts ->
                ControlledHttpsPageFetcher(
                    allowedHosts = hosts,
                    transport = transport,
                    hostResolver = { resolveThread = Thread.currentThread(); listOf(InetAddress.getByName("93.184.216.34")) },
                )
            },
            nowMillis = { 1_000L },
        )

        val report = subject.analyze(site())

        assertEquals(GenericAnalysisStatus.MEDIA_CANDIDATE, report.status)
        val resolver = requireNotNull(resolveThread)
        val fetcher = requireNotNull(fetchThread)
        assertNotSame("DNS must not run on the calling/Main thread", caller, resolver)
        assertNotSame("fetch must not run on the calling/Main thread", caller, fetcher)
        assertTrue(
            "expected a DefaultDispatcher (IO) thread, was ${fetcher.name}",
            fetcher.name.contains("DefaultDispatcher"),
        )
        assertFalse(report.playbackVerified)
    }

    @Test fun explicitCatalogIsReportedAsCatalogFoundWithoutPlaybackProof() {
        val report = runBlockingService {
            service(FakeTransport(fixture("generic_catalog_itemlist.html")))
                .analyze(site("https://film.example/katalog/"))
        }

        assertEquals(GenericAnalysisStatus.CATALOG_FOUND, report.status)
        assertEquals(2, report.catalogLinks.size)
        assertFalse(report.playbackVerified)
        assertTrue(report.mediaCandidates.isEmpty())
        assertTrue(FilmSourceStore(app.getSharedPreferences("film_source_registry", 0)).read().isEmpty())
    }

    @Test fun truncatedResponseIsReportedUnreachableWithoutContent() {
        val report = runBlockingService {
            service(TruncatedTransport()).analyze(site("https://film.example/film/aile-plani/"))
        }

        assertEquals(GenericAnalysisStatus.UNREACHABLE, report.status)
        assertEquals(PageFetchFailure.TRUNCATED_RESPONSE.safeMessage, report.reason)
        assertTrue(report.mediaCandidates.isEmpty())
        assertTrue(report.catalogLinks.isEmpty())
        assertFalse(report.playbackVerified)
        assertTrue(FilmSourceStore(app.getSharedPreferences("film_source_registry", 0)).read().isEmpty())
    }

    @Test fun oversizedResponseIsUnreachableWithoutContentOrCatalog() {
        val report = runBlockingService {
            service(OversizedTransport()).analyze(site("https://film.example/film/aile-plani/"))
        }

        assertEquals(GenericAnalysisStatus.UNREACHABLE, report.status)
        assertEquals(PageFetchFailure.TOO_LARGE.safeMessage, report.reason)
        assertTrue(report.mediaCandidates.isEmpty())
        assertTrue(report.iframeCandidates.isEmpty())
        assertTrue(report.catalogLinks.isEmpty())
        assertFalse(report.playbackVerified)
        assertTrue(FilmSourceStore(app.getSharedPreferences("film_source_registry", 0)).read().isEmpty())
    }

    private fun <T> runBlockingService(block: suspend () -> T): T = kotlinx.coroutines.runBlocking { block() }
}
