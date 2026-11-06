package com.yourname.app.ui.archive

import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.google.android.material.chip.Chip
import com.yourname.app.R
import com.yourname.app.data.archive.*
import com.yourname.app.data.tmdb.TmdbMovie
import com.yourname.app.data.catalog.*
import com.yourname.app.data.playability.*
import com.yourname.app.ui.SettingsActivity
import com.yourname.app.ui.catalog.CatalogHomeActivity
import com.yourname.app.ui.catalog.LocalCatalogHomeFixture
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.io.File
import java.time.Duration

/** His Girl Friday (1940), mocked metadata and synthetic art: no API match or real provider evidence. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class HisGirlFridayDetailsTest {
    @Before fun reset() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        HisGirlFixture.reset(); LocalCatalogHomeFixture.sources = emptyList(); LocalCatalogHomeFixture.contents = emptyList()
    }
    private fun screen() = Robolectric.buildActivity(HisGirlFixture::class.java,
        ArchiveDetailsActivity.intent(RuntimeEnvironment.getApplication(), "his_girl_friday")).setup().visible().also { idle(); layout(it.get()) }
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun layout(a: android.app.Activity) {
        val decor = a.window.decorView; val c = a.resources.configuration
        repeat(2) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(c.screenWidthDp, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(c.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, c.screenWidthDp, c.screenHeightDp); decor.viewTreeObserver.dispatchOnPreDraw()
        }
    }
    private fun text(a: android.app.Activity, id: Int) = a.findViewById<TextView>(id).text.toString()
    private fun buttons(a: android.app.Activity) = listOf(R.id.archivePlay, R.id.archiveStartOver, R.id.archiveFavorite).map { a.findViewById<Button>(it) }
    private fun assertActionBounds(a: android.app.Activity) {
        val parent = a.findViewById<View>(R.id.archiveActions)
        for (button in buttons(a)) {
            assertTrue(button.width >= 48 && button.height >= 48)
            assertNotNull(button.compoundDrawablesRelative[0])
            assertTrue(button.width <= parent.width)
            for (line in 0 until button.layout.lineCount) assertEquals(0, button.layout.getEllipsisCount(line))
            assertTrue(button.layout.height <= button.height - button.compoundPaddingTop - button.compoundPaddingBottom)
        }
    }

    @Test fun normalTvHasSingleSynopsisRealFieldsVisibleArtworkAndThreeActionsWithFixturePreview() {
        val controller = screen(); val a = controller.get()
        assertEquals("His Girl Friday", text(a, R.id.archiveDetailTitle))
        assertEquals("1940", text(a, R.id.archiveDetailDate))
        assertEquals(44f, a.findViewById<TextView>(R.id.archiveDetailTitle).textSize, .1f)
        assertEquals(LinearLayout.HORIZONTAL, a.findViewById<LinearLayout>(R.id.archiveActions).orientation)
        assertActionBounds(a)
        val row = buttons(a)
        val p = IntArray(2); val r = IntArray(2); val f = IntArray(2)
        row[0].getLocationOnScreen(p); row[1].getLocationOnScreen(r); row[2].getLocationOnScreen(f)
        assertEquals(p[1], r[1]); assertEquals(r[1], f[1])
        assertTrue(p[0] + row[0].width <= r[0] && r[0] + row[1].width <= f[0])
        val chips = a.findViewById<ViewGroup>(R.id.archiveTmdbGenres)
        assertEquals(listOf("Komedi", "Romantik"), (0 until chips.childCount).map { (chips.getChildAt(it) as Chip).text.toString() })
        assertEquals(1f, a.findViewById<View>(R.id.archiveBackdrop).alpha, 0f)
        assertSame(HisGirlFixture.backdrop, (a.findViewById<ImageView>(R.id.archiveBackdrop).drawable as android.graphics.drawable.BitmapDrawable).bitmap)
        val shade = androidx.appcompat.content.res.AppCompatResources.getDrawable(a, R.drawable.archive_details_shade)!!
        val sample = Bitmap.createBitmap(100, 10, Bitmap.Config.ARGB_8888)
        sample.eraseColor(Color.WHITE); shade.setBounds(0, 0, 100, 10); shade.draw(Canvas(sample))
        assertTrue(Color.red(sample.getPixel(99, 5)) > 170)
        assertTrue(Color.red(sample.getPixel(0, 5)) in 55..100)
        assertEquals("Video kaynağı bulundu", text(a, R.id.archiveSourceAvailability))
        val availableBounds = Rect()
        val available = a.findViewById<View>(R.id.archiveSourceAvailability)
        assertTrue(available.getGlobalVisibleRect(availableBounds))
        assertEquals(available.height, availableBounds.height())
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveSummaryToggle).visibility)
        val rail = a.findViewById<ViewGroup>(R.id.detailsNavigation)
        assertEquals(7, rail.childCount)
        for (i in 0 until rail.childCount) {
            val button = rail.getChildAt(i) as com.google.android.material.button.MaterialButton
            assertTrue(button.text.isNotBlank()); assertNotNull(button.icon)
        }
        val movies = a.findViewById<View>(R.id.detailsNavMovies)
        assertTrue(movies.isSelected)
        val mark = Bitmap.createBitmap(movies.width, movies.height, Bitmap.Config.ARGB_8888)
        movies.background.setBounds(0, 0, movies.width, movies.height); movies.background.draw(Canvas(mark))
        val red = mark.getPixel(1, movies.height / 2)
        assertTrue(Color.red(red) > 150 && Color.red(red) > Color.green(red) * 2)
        val bitmap = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        a.window.decorView.draw(Canvas(bitmap))
        val project = File(requireNotNull(System.getProperty("user.dir"))).let { if (File(it, "app").isDirectory) it else requireNotNull(it.parentFile) }
        File(project, ".gradle/his-girl-friday-details-preview.png").apply { parentFile.mkdirs(); outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        controller.pause().stop().destroy()
    }

    @Test fun largeFontTvKeepsIconLabelsAndActionsWithinMeasuredInfoColumn() {
        RuntimeEnvironment.setFontScale(1.5f)
        try { val c = screen(); assertActionBounds(c.get()); c.pause().stop().destroy() }
        finally { RuntimeEnvironment.setFontScale(1f) }
    }

    @Test @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun narrowPhoneWithoutTmdbUsesSourceSummaryAndCoverWithoutSidebarOrInventedTags() {
        HisGirlFixture.enrichment = null
        val c = screen(); val a = c.get()
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveTvNavigation).visibility)
        assertEquals(View.GONE, a.findViewById<View>(R.id.archiveTmdbMetadata).visibility)
        assertEquals(HisGirlFixture.sourceSummary, text(a, R.id.archiveDetailSummary))
        assertSame(HisGirlFixture.cover, (a.findViewById<ImageView>(R.id.archiveBackdrop).drawable as android.graphics.drawable.BitmapDrawable).bitmap)
        assertActionBounds(a)
        c.pause().stop().destroy()
    }

    @Test fun summaryExpandsSameTextAndNewSummaryResetsWithoutDuplicateLowerCopy() {
        HisGirlFixture.enrichment = HisGirlFixture.enrichment!!.copy(overview = "His Girl Friday açıklaması. ".repeat(80))
        val c = screen(); val a = c.get()
        val summary = a.findViewById<TextView>(R.id.archiveDetailSummary)
        val toggle = a.findViewById<Button>(R.id.archiveSummaryToggle)
        assertEquals(View.VISIBLE, toggle.visibility)
        assertTrue(toggle.requestFocus())
        val full = summary.text.toString(); toggle.performClick(); layout(a)
        assertEquals(Int.MAX_VALUE, summary.maxLines); assertEquals(full, summary.text.toString())
        assertTrue(toggle.hasFocus())
        toggle.performClick(); assertTrue(toggle.hasFocus()); layout(a); assertEquals(4, summary.maxLines)
        assertTrue(toggle.hasFocus())
        ReflectionHelpers.setField(a, "tmdbMovie", null)
        ReflectionHelpers.callInstanceMethod<Unit>(a, "renderTmdb"); layout(a)
        assertEquals(HisGirlFixture.sourceSummary, summary.text.toString())
        assertEquals(View.GONE, toggle.visibility)
        c.pause().stop().destroy()
    }

    @Test fun sourceProofExpiresAndRegistryChangeDowngradesWithoutChangingPlay() {
        HisGirlFixture.proofUntil = SystemClock.uptimeMillis() + 1000
        val c = screen(); val a = c.get(); val play = a.findViewById<View>(R.id.archivePlay)
        assertEquals("Oynatılabilir kaynak mevcut", text(a, R.id.archiveSourceAvailability))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1001))
        assertEquals("Video kaynağı bulundu", text(a, R.id.archiveSourceAvailability)); assertTrue(play.isEnabled)
        HisGirlFixture.proofUntil = SystemClock.uptimeMillis() + 10_000
        ReflectionHelpers.callInstanceMethod<Unit>(a, "renderSourceAvailability")
        a.getSharedPreferences("source_registry", 0).edit().putString("fixture_change", "disabled").commit(); idle()
        assertEquals("Video kaynağı bulundu", text(a, R.id.archiveSourceAvailability)); assertTrue(play.isEnabled)
        c.pause().stop().destroy()
    }

    @Test fun defaultProofReadRequiresEnabledSourceAndExistingFreshStreamEvidence() {
        val c = screen(); val a = c.get()
        val source = HomeSources.fromUrl(ArchiveSource.CANONICAL_URL)!!
        val registry = SourceRegistryStore(a)
        assertTrue(registry.confirm(source, 1).isSuccess)
        val coordinator = CataloguePlayability.coordinator(a)
        val store = ReflectionHelpers.getField<PlayabilityStore>(coordinator, "store")
        val now = System.currentTimeMillis()
        assertNull(a.defaultProof())
        store.restore(PlayabilityRecord(source.key, HomeProvider.ARCHIVE, "archive:his_girl_friday", PlayabilityState.VERIFIED,
            PlayabilityEvidence.STREAM_PROBE, now, 10_000))
        assertNotNull(a.defaultProof())
        assertTrue(registry.setEnabled(source.key, false).isSuccess)
        assertNull(a.defaultProof())
        c.pause().stop().destroy()
    }

    @Test fun detailsNavigationReusesHomeAndHomeConsumesRealSectionOnce() {
        val c = screen(); val a = c.get()
        a.findViewById<View>(R.id.detailsSettings).performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        a.findViewById<View>(R.id.detailsNavMovies).performClick()
        val route = shadowOf(a).nextStartedActivity
        assertEquals(CatalogHomeActivity::class.java.name, route.component?.className)
        assertTrue(route.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0 && route.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(a.isFinishing)
        val home = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java, route).setup().visible(); idle(); layout(home.get())
        assertTrue(home.get().findViewById<View>(R.id.catalogRailMovies).isSelected)
        assertTrue(home.get().findViewById<View>(R.id.catalogNavMovies).isSelected)
        home.get().findViewById<View>(R.id.catalogRailSeries).performClick(); idle(); layout(home.get())
        val saved = Bundle(); home.pause().saveInstanceState(saved).stop().destroy()
        val restored = Robolectric.buildActivity(LocalCatalogHomeFixture::class.java, route).create(saved).start().resume().visible(); idle()
        assertTrue(restored.get().findViewById<View>(R.id.catalogRailSeries).isSelected)
        assertNull(shadowOf(restored.get()).nextStartedActivity)
        restored.pause().stop().destroy(); c.pause().stop().destroy()
    }
}

class HisGirlFixture : ArchiveDetailsActivity() {
    override suspend fun loadSnapshot(): ArchiveDetailsSnapshot? = null
    override suspend fun saveSnapshot(details: ArchiveDetails) = true
    override suspend fun loadCachedCover(id: String): Bitmap? = null
    override suspend fun saveCachedCover(id: String, bitmap: Bitmap) = true
    override suspend fun loadCover(identifier: String) = cover
    override suspend fun loadArchiveDetails() = details()
    override suspend fun loadProgress() = 1_200_000L
    override suspend fun loadFavorite() = false
    override suspend fun loadTmdbDetails(details: ArchiveDetails): TmdbMovie? { yield(); return enrichment }
    override suspend fun loadTmdbImage(url: String) = if (url.contains("backdrop")) backdrop else cover
    override fun existingSourceProofMillis(details: ArchiveDetails) = (proofUntil - SystemClock.uptimeMillis()).takeIf { it > 0 }
    fun defaultProof() = super.existingSourceProofMillis(details())
    companion object {
        const val sourceSummary = "Bir gazete editörü, eski eşi olan muhabiri son bir haber için ikna etmeye çalışır."
        var enrichment: TmdbMovie? = null
        var proofUntil = 0L
        lateinit var cover: Bitmap
        lateinit var backdrop: Bitmap
        fun details() = ArchiveDetails(ArchiveEntry("his_girl_friday", "His Girl Friday", "1940"), sourceSummary, "92 dakika", null,
            listOf(ArchiveVideo("HisGirlFriday.mp4", "h.264", 10, 5520.0)), ArchiveAvailability.AVAILABLE)
        fun reset() {
            proofUntil = 0
            enrichment = TmdbMovie(987, "His Girl Friday", "His Girl Friday", "1940", sourceSummary, 7.4, 321,
                listOf("Komedi", "Romantik"), listOf("Cary Grant", "Rosalind Russell"), listOf("Howard Hawks"),
                "https://image.tmdb.org/t/p/w500/fixture_poster.jpg", "https://image.tmdb.org/t/p/w500/fixture_backdrop.jpg")
            backdrop = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(backdrop)
            val paint = Paint().apply { shader = LinearGradient(0f, 0f, 960f, 540f, Color.rgb(50, 75, 95), Color.rgb(180, 140, 90), Shader.TileMode.CLAMP) }
            canvas.drawRect(0f, 0f, 960f, 540f, paint)
            paint.shader = null; paint.color = Color.rgb(210, 190, 155)
            canvas.drawCircle(750f, 230f, 100f, paint); canvas.drawRect(650f, 320f, 900f, 540f, paint)
            paint.color = Color.WHITE; paint.textSize = 24f; canvas.drawText("SYNTHETIC FIXTURE ART", 620f, 45f, paint)
            cover = Bitmap.createScaledBitmap(backdrop, 168, 252, false)
        }
    }
}
