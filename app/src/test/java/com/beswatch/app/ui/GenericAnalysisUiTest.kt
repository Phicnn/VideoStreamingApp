package com.beswatch.app.ui

import android.app.Activity
import android.app.Dialog
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.catalog.ContentCategory
import com.beswatch.app.data.web.AllowlistedGenericAnalysisPermission
import com.beswatch.app.data.web.ControlledHttpsPageFetcher
import com.beswatch.app.data.web.DisabledGenericAnalysisPermission
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.GenericAnalysisPermission
import com.beswatch.app.data.web.GenericAnalysisReport
import com.beswatch.app.data.web.GenericAnalysisService
import com.beswatch.app.data.web.GenericAnalysisStatus
import com.beswatch.app.data.web.PlaybackStrategy
import com.beswatch.app.data.web.SiteDiscoveryCapability
import com.beswatch.app.data.web.SiteSource
import com.beswatch.app.data.web.SiteSourceFactory
import com.beswatch.app.data.web.SiteSourceStore
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog

/**
 * POC-02B UI matrix: only explicitly permitted generic WEB sources show the analysis status and the
 * user-initiated "Analiz Et" action; the result stays in-memory, never creates a FilmSource and never
 * claims playback verification. Known providers keep their existing adapter action.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class GenericAnalysisUiTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before fun reset() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        PermittedFixture.nextStatus = GenericAnalysisStatus.MEDIA_CANDIDATE
        listOf("archive_source", "source_registry", "site_source_registry", "film_source_registry", "source_health")
            .forEach { app.getSharedPreferences(it, 0).edit().clear().commit() }
    }

    private fun customSite(): SiteSource = SiteSource(
        sourceId = "site-film.example",
        providerId = "custom:film.example",
        siteName = "film.example",
        baseUrl = "https://film.example/film/aile-plani/",
        enabled = true,
        discoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
        playerCapabilities = setOf(PlaybackStrategy.UNSUPPORTED),
        allowedHosts = setOf("film.example"),
        lastCheckedAt = null,
        contentCategories = setOf(ContentCategory.MOVIE),
    )

    @Test fun permittedGenericSourceShowsPendingStatusAndRunsUserInitiatedAnalysis() {
        SiteSourceStore(app).upsert(customSite()).getOrThrow()
        val controller = Robolectric.buildActivity(PermittedFixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)

        val pending = card(activity, 0).findViewById<TextView>(R.id.sourceStatus).text.toString()
        assertTrue("expected pending generic label, was: $pending", pending.contains("Genel analiz bekliyor"))

        val menu = openMenu(activity, 0)
        val action = menu.findViewById<View>(R.id.sourceMenuReanalyze)
        assertTrue(action.isShown)
        assertEquals("Analiz Et", (action as TextView).text.toString())
        action.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)

        assertEquals(1, activity.analysisCalls)
        val summary = card(activity, 0).findViewById<TextView>(R.id.sourceStatus).text.toString()
        assertTrue("expected media candidate label, was: $summary", summary.contains("Medya adayı bulundu"))
        assertTrue("playback must stay unverified", summary.contains("Oynatma doğrulanmadı"))
        val statusText = activity.findViewById<TextView>(R.id.unifiedStatus).text.toString()
        assertEquals("Analiz tamamlandı (bu oturumda)", statusText)
        assertFalse("save and analyze must stay separate", statusText == "Kaynak kaydedildi.")

        val store = FilmSourceStore(app.getSharedPreferences("film_source_registry", 0))
        assertTrue("generic analysis must not create a FilmSource", store.read().isEmpty())
        assertNull(shadowOf(activity).nextStartedActivity)

        card(activity, 0).performClick()
        val details = activeDialog()
        val analysisValue = details.findViewById<TextView>(R.id.sourceDetailsAnalysisValue).text.toString()
        assertTrue(analysisValue.contains("Medya adayı bulundu"))
        controller.pause().stop().destroy()
    }

    @Test fun unpermittedGenericSourceShowsNoAnalysisActionAndNeverRuns() {
        SiteSourceStore(app).upsert(customSite()).getOrThrow()
        val controller = Robolectric.buildActivity(DisabledFixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)

        val menu = openMenu(activity, 0)
        assertFalse(menu.findViewById<View>(R.id.sourceMenuReanalyze).isShown)
        assertEquals(0, activity.analysisCalls)
        controller.pause().stop().destroy()
    }

    @Test fun knownProviderKeepsItsConnectionCheckActionEvenWithBroadGenericPermission() {
        val fullhd = SiteSourceFactory.fromUrl("https://www.fullhdfilmizlesene.now").getOrThrow()
        SiteSourceStore(app).upsert(fullhd).getOrThrow()
        val controller = Robolectric.buildActivity(PermittedFixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)

        val menu = openMenu(activity, 0)
        val action = menu.findViewById<View>(R.id.sourceMenuReanalyze)
        assertTrue(action.isShown)
        assertEquals("Bağlantıyı Kontrol Et", (action as TextView).text.toString())
        assertEquals(0, activity.analysisCalls)
        controller.pause().stop().destroy()
    }

    @Test fun debugDefaultPermissionExposesAnalysisOnlyForTheControlledExampleHost() {
        SiteSourceStore(app).upsert(customHostSite("example.com")).getOrThrow()
        SiteSourceStore(app).upsert(customHostSite("evil.example")).getOrThrow()
        val controller = Robolectric.buildActivity(UnifiedSourcesActivity::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)

        val titles = (0 until list(activity).adapter!!.itemCount)
            .map { card(activity, it).findViewById<TextView>(R.id.sourceTitle).text.toString() }
        val exampleIndex = titles.indexOf("example.com")
        val evilIndex = titles.indexOf("evil.example")
        assertTrue("expected both rows, titles=$titles", exampleIndex >= 0 && evilIndex >= 0)

        val pending = card(activity, exampleIndex).findViewById<TextView>(R.id.sourceStatus).text.toString()
        assertTrue("expected pending label, was: $pending", pending.contains("Genel analiz bekliyor"))
        val menu = openMenu(activity, exampleIndex)
        val action = menu.findViewById<View>(R.id.sourceMenuReanalyze)
        assertTrue(action.isShown)
        assertEquals("Analiz Et", (action as TextView).text.toString())
        menu.onBackPressed()
        layout(activity)

        val evilMenu = openMenu(activity, evilIndex)
        assertFalse("non-controlled host must stay unpermitted", evilMenu.findViewById<View>(R.id.sourceMenuReanalyze).isShown)
        controller.pause().stop().destroy()
    }

    @Test fun uiAnalysisRunsTheFetchOffMainAndShowsStatusWithoutFilmSource() {
        SiteSourceStore(app).upsert(customHostSite("film.example", "https://film.example/film/aile-plani/"))
            .getOrThrow()
        val controller = Robolectric.buildActivity(RealServiceFixture::class.java).setup().visible()
        val activity = controller.get() as RealServiceFixture
        layout(activity)

        val index = (0 until list(activity).adapter!!.itemCount).first { position ->
            card(activity, position).findViewById<TextView>(R.id.sourceTitle).text.toString() == "film.example"
        }
        val menu = openMenu(activity, index)
        menu.findViewById<View>(R.id.sourceMenuReanalyze).performClick()

        waitUntil(activity) { activity.transport.calls.isNotEmpty() && !activity.isFinishing }
        layout(activity)
        val summary = card(activity, index).findViewById<TextView>(R.id.sourceStatus).text.toString()
        assertTrue("expected media candidate label, was: $summary", summary.contains("Medya adayı bulundu"))
        assertTrue("playback must stay unverified", summary.contains("Oynatma doğrulanmadı"))
        assertEquals(
            "Analiz tamamlandı (bu oturumda)",
            activity.findViewById<TextView>(R.id.unifiedStatus).text.toString(),
        )
        assertFalse("DNS/fetch must not run on the Main looper", activity.transport.mainThreadCall)
        assertTrue("exactly one bounded fetch", activity.transport.calls.size == 1)
        assertTrue(FilmSourceStore(app.getSharedPreferences("film_source_registry", 0)).read().isEmpty())
        assertNull(shadowOf(activity).nextStartedActivity)
        controller.pause().stop().destroy()
    }

    private fun waitUntil(activity: Activity, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline && !condition()) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        layout(activity)
        assertTrue("timeout waiting for analysis", condition())
    }

    @Test fun contentCatalogUnsupportedAndUnreachableUseExactNeutralStatusText() {
        runStatusScenario(
            status = GenericAnalysisStatus.CONTENT_CANDIDATE,
            expectedStatusText = "Analiz tamamlandı (bu oturumda)",
            expectedRowLabel = "İçerik adayı bulundu",
        )
        runStatusScenario(
            status = GenericAnalysisStatus.CATALOG_FOUND,
            expectedStatusText = "Analiz tamamlandı (bu oturumda)",
            expectedRowLabel = "Katalog sayfası bulundu",
        )
        runStatusScenario(
            status = GenericAnalysisStatus.UNSUPPORTED,
            expectedStatusText = "Analiz tamamlanamadı: Desteklenmeyen içerik",
            expectedRowLabel = "Desteklenmeyen içerik",
        )
        runStatusScenario(
            status = GenericAnalysisStatus.UNREACHABLE,
            expectedStatusText = "Analiz tamamlanamadı: Kaynağa ulaşılamadı",
            expectedRowLabel = "Kaynağa ulaşılamadı",
        )
    }

    private fun runStatusScenario(
        status: GenericAnalysisStatus,
        expectedStatusText: String,
        expectedRowLabel: String,
    ) {
        PermittedFixture.nextStatus = status
        SiteSourceStore(app).upsert(customSite()).getOrThrow()
        val controller = Robolectric.buildActivity(PermittedFixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)

        val menu = openMenu(activity, 0)
        menu.findViewById<View>(R.id.sourceMenuReanalyze).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        layout(activity)

        assertEquals(1, activity.analysisCalls)
        val summary = card(activity, 0).findViewById<TextView>(R.id.sourceStatus).text.toString()
        assertTrue("expected row label '$expectedRowLabel', was: $summary", summary.contains(expectedRowLabel))
        val statusText = activity.findViewById<TextView>(R.id.unifiedStatus).text.toString()
        assertEquals(expectedStatusText, statusText)
        assertFalse("save toast must not appear after analysis", statusText == "Kaynak kaydedildi.")
        assertTrue(FilmSourceStore(app.getSharedPreferences("film_source_registry", 0)).read().isEmpty())
        controller.pause().stop().destroy()
    }

    private fun customHostSite(host: String, baseUrl: String = "https://$host/"): SiteSource = SiteSource(
        sourceId = "site-$host",
        providerId = "custom:$host",
        siteName = host,
        baseUrl = baseUrl,
        enabled = true,
        discoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
        playerCapabilities = setOf(PlaybackStrategy.UNSUPPORTED),
        allowedHosts = setOf(host),
        lastCheckedAt = null,
        contentCategories = setOf(ContentCategory.MOVIE),
    )

    /** Drives the real service path (no seam override) with an in-memory transport; no network. */
    open class RealServiceFixture : UnifiedSourcesActivity() {
        val transport = RecordingTransport()

        override fun genericAnalysisPermission(): GenericAnalysisPermission =
            AllowlistedGenericAnalysisPermission(setOf("film.example"))

        override fun createGenericAnalysisService(): GenericAnalysisService = GenericAnalysisService(
            permission = genericAnalysisPermission(),
            fetcherFor = { hosts ->
                ControlledHttpsPageFetcher(
                    allowedHosts = hosts,
                    transport = transport,
                    hostResolver = { listOf(java.net.InetAddress.getByName("93.184.216.34")) },
                )
            },
        )
    }

    class RecordingTransport(
        private val html: String = """
            <!DOCTYPE html><html><head><script type="application/ld+json">
            {"@context":"https://schema.org","@type":"Movie","name":"Aile Planı",
             "datePublished":"2023-05-02",
             "contentUrl":"https://cdn.film.example/media/aile-plani/master.m3u8"}
            </script></head><body><h1>Aile Planı</h1></body></html>
        """.trimIndent(),
    ) : com.beswatch.app.data.web.AnalysisHttpTransport {
        val calls = mutableListOf<String>()
        var mainThreadCall = false

        override suspend fun get(
            request: com.beswatch.app.data.web.PinnedRequest,
        ): com.beswatch.app.data.web.AnalysisHttpResponse {
            if (Looper.myLooper() != null) mainThreadCall = true
            calls += request.pathAndQuery
            return com.beswatch.app.data.web.AnalysisHttpResponse(
                200,
                "text/html; charset=utf-8",
                null,
                html.toByteArray(),
            )
        }
    }

    private fun card(activity: Activity, index: Int): View {
        val list = list(activity)
        if (list.findViewHolderForAdapterPosition(index) == null) {
            list.scrollToPosition(index)
            layout(activity)
        }
        return requireNotNull(list.findViewHolderForAdapterPosition(index)).itemView
    }

    private fun list(activity: Activity): RecyclerView = activity.findViewById(R.id.unifiedList)

    private fun activeDialog(): Dialog = requireNotNull(ShadowDialog.getLatestDialog()).also { assertTrue(it.isShowing) }

    private fun openMenu(activity: Activity, index: Int): Dialog {
        card(activity, index).findViewById<View>(R.id.sourceMore).performClick()
        return activeDialog()
    }

    private fun layout(activity: Activity) {
        val config = activity.resources.configuration
        val decor = activity.window.decorView
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idle()
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
        }
    }

    open class PermittedFixture : UnifiedSourcesActivity() {
        var analysisCalls = 0
        override fun genericAnalysisPermission(): GenericAnalysisPermission =
            AllowlistedGenericAnalysisPermission(setOf("film.example", "www.fullhdfilmizlesene.now"))

        override suspend fun analyzeGenericSite(site: SiteSource): GenericAnalysisReport {
            analysisCalls++
            val status = nextStatus
            return GenericAnalysisReport(
                status = status,
                siteSourceId = site.sourceId,
                siteName = site.siteName,
                pageUrl = site.baseUrl,
                title = "Aile Planı",
                year = "2023",
                mediaCandidates = if (status == GenericAnalysisStatus.MEDIA_CANDIDATE) {
                    listOf("https://cdn.film.example/media/aile-plani/master.m3u8")
                } else {
                    emptyList()
                },
                catalogLinks = if (status == GenericAnalysisStatus.CATALOG_FOUND) {
                    listOf(
                        "https://film.example/film/a/",
                        "https://film.example/film/b/",
                    )
                } else {
                    emptyList()
                },
            )
        }

        companion object {
            var nextStatus: GenericAnalysisStatus = GenericAnalysisStatus.MEDIA_CANDIDATE
        }
    }

    class DisabledFixture : UnifiedSourcesActivity() {
        var analysisCalls = 0
        override fun genericAnalysisPermission(): GenericAnalysisPermission = DisabledGenericAnalysisPermission

        override suspend fun analyzeGenericSite(site: SiteSource): GenericAnalysisReport {
            analysisCalls++
            return GenericAnalysisReport(
                status = GenericAnalysisStatus.MEDIA_CANDIDATE,
                siteSourceId = site.sourceId,
                siteName = site.siteName,
            )
        }
    }
}
