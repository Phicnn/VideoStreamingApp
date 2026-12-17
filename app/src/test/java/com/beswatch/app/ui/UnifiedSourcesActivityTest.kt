package com.beswatch.app.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Rect
import android.content.Intent
import android.os.Looper
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.descendants
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.data.catalog.ContentCategory
import com.beswatch.app.data.catalog.DetectedSourceKind
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.TechnicalSourceDetector
import com.beswatch.app.data.discovery.WebDiscoveryAdapter
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.discovery.WebHealth
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.SiteSourceFactory
import com.beswatch.app.data.web.SiteSourceStore
import com.beswatch.app.data.web.SourceHealthCheck
import com.beswatch.app.data.web.SourceHealthStore
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class UnifiedSourcesActivityTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before fun reset() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        listOf("archive_source", "source_registry", "site_source_registry", "film_source_registry", "source_health").forEach {
            app.getSharedPreferences(it, 0).edit().clear().commit()
        }
    }

    @Test fun tvCardsKeepBodyMenuAndCatalogueActionsDistinct() {
        populate()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        val filters = activity.findViewById<ViewGroup>(R.id.unifiedFilters)
        assertEquals(listOf("Tümü", "Filmler", "Diziler", "Videolar", "Etkin", "Devre Dışı"),
            (0 until filters.childCount).map { (filters.getChildAt(it) as TextView).text.toString() })
        assertTrue(filters.getChildAt(0).isSelected)
        assertNull(activity.findViewById<View>(R.id.catalogRail))
        assertEquals(5, list(activity).adapter!!.itemCount)

        val web = card(activity, 0)
        assertTrue(web.requestFocus())
        key(activity, KeyEvent.KEYCODE_ENTER)
        val details = activeDialog()
        assertEquals("FullHD Filmizlesene", details.findViewById<TextView>(R.id.sourceDetailsTitle).text.toString())
        assertEquals("Oynatma doğrulanmadı", details.findViewById<TextView>(R.id.sourceDetailsPlaybackValue).text.toString())
        assertFalse(details.findViewById<View>(R.id.sourceDetailsOpen).isShown)
        details.onBackPressed()
        layout(activity)
        assertTrue(web.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT)
        val more = web.findViewById<View>(R.id.sourceMore)
        assertTrue(more.hasFocus())
        key(activity, KeyEvent.KEYCODE_ENTER)
        val menu = activeDialog()
        assertEquals("Kaynak İşlemleri", menu.findViewById<TextView>(R.id.sourceMenuTitle).text.toString())
        assertEquals("Bağlantıyı Kontrol Et", menu.findViewById<TextView>(R.id.sourceMenuReanalyze).text.toString())
        menu.onBackPressed()
        layout(activity)
        assertTrue(more.hasFocus())

        card(activity, 3).findViewById<View>(R.id.sourceOpen).performClick()
        assertEquals(SourceResultsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        card(activity, 4).findViewById<View>(R.id.sourceOpen).performClick()
        assertEquals(ArchiveCatalogActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        filters.getChildAt(2).performClick(); layout(activity)
        assertEquals(1, list(activity).adapter!!.itemCount)
        assertEquals("1 / 5 kaynak gösteriliyor", activity.findViewById<TextView>(R.id.unifiedCount).text.toString())
        filters.getChildAt(5).performClick(); layout(activity)
        assertEquals("FilmDozu", card(activity, 0).findViewById<TextView>(R.id.sourceTitle).text.toString())
        activity.findViewById<View>(R.id.unifiedBack).performClick()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }

    @Test fun tvDownFromFiltersLandsOnCardBodyAndMenuCheckReturnsToThatCardsMoreButton() {
        populate()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        val filters = activity.findViewById<ViewGroup>(R.id.unifiedFilters)
        assertTrue(filters.getChildAt(0).requestFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN)
        val first = card(activity, 0)
        val bodyFocus = requireNotNull(activity.window.decorView.findFocus())
        assertEquals(R.id.sourceCard, bodyFocus.id)
        assertSame("DOWN from filters must land on the card body, not ⋯", first, bodyFocus)

        val more = first.findViewById<View>(R.id.sourceMore)
        assertTrue(more.requestFocus())
        key(activity, KeyEvent.KEYCODE_ENTER)
        activeDialog().findViewById<View>(R.id.sourceMenuReanalyze).performClick()
        layout(activity)
        val returned = requireNotNull(activity.window.decorView.findFocus())
        assertEquals(R.id.sourceMore, returned.id)
        assertSame("the menu must return focus to the same ⋯, not + Kaynak Ekle", more, returned)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun longPhoneSourceTextKeepsBothActionsUnobstructed() {
        val name = "Uzun kaynak adı ".repeat(8).trim().take(120)
        val host = "${"arsiv".repeat(10)}.example"
        val source = requireNotNull(HomeSources.fromUrl("https://$host/koleksiyon/list.m3u"))
        SourceRegistryStore(app).confirmUnanalyzed(
            source, name, ContentCategory.entries.toSet(),
        ).getOrThrow()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)

        val row = card(activity, 0)
        val title = row.findViewById<TextView>(R.id.sourceTitle)
        val address = row.findViewById<TextView>(R.id.sourceHost)
        val open = row.findViewById<View>(R.id.sourceOpen)
        val more = row.findViewById<View>(R.id.sourceMore)
        assertEquals(listOf(name, host), listOf(title.text.toString(), address.text.toString()))
        for (text in listOf(title, address)) {
            assertEquals(1, text.maxLines)
            assertEquals(TextUtils.TruncateAt.END, text.ellipsize)
            assertTrue(visibleRect(text).right <= visibleRect(open).left)
        }
        assertTrue(visibleRect(open).right <= visibleRect(more).left)
        assertTrue(visibleRect(more).right <= visibleRect(row).right)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun narrowFiltersKeepTheirWidthAndLaunchEditorUsesTheViewportBeforeLayout() {
        val url = "https://site.example/list.m3u"
        val intent = Intent(app, Fixture::class.java).putExtra(UnifiedSourcesActivity.EXTRA_URL, url)
        val controller = Robolectric.buildActivity(Fixture::class.java, intent).setup().visible()
        val activity = controller.get()
        val editor = activeDialog()
        assertEquals(336, editor.window!!.attributes.width)
        assertEquals(url, editor.findViewById<EditText>(R.id.unifiedEditUrl).text.toString())
        editor.onBackPressed()
        layout(activity)
        val filters = activity.findViewById<View>(R.id.unifiedFiltersScroll)
        val count = activity.findViewById<View>(R.id.unifiedCount)
        val container = filters.parent as LinearLayout
        assertEquals(LinearLayout.VERTICAL, container.orientation)
        assertEquals(container.width - container.paddingLeft - container.paddingRight, filters.width)
        assertTrue(count.top >= filters.bottom)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-port-mdpi")
    fun rotationKeepsTheDraftAndShortEditorPinsActionsBelowItsScrollableBody() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        val filters = activity.findViewById<ViewGroup>(R.id.unifiedFilters)
        filters.getChildAt(2).performClick()
        activity.findViewById<View>(R.id.unifiedAdd).performClick()
        val initialEditor = activeDialog()
        initialEditor.findViewById<EditText>(R.id.unifiedEditName).setText("Kaydedilmemiş kaynak")
        val url = "https://site.example/list.m3u"
        initialEditor.findViewById<EditText>(R.id.unifiedEditUrl).setText(url)
        val initialCategories = initialEditor.findViewById<ViewGroup>(R.id.unifiedEditCategories)
        initialCategories.getChildAt(0).performClick()
        initialCategories.getChildAt(2).performClick()

        RuntimeEnvironment.setQualifiers("w800dp-h360dp-land-mdpi")
        controller.recreate()
        val rotated = controller.get()
        assertTrue(rotated.findViewById<ViewGroup>(R.id.unifiedFilters).getChildAt(2).isSelected)
        val editor = activeDialog()
        assertEquals("Kaydedilmemiş kaynak", editor.findViewById<EditText>(R.id.unifiedEditName).text.toString())
        assertEquals(url, editor.findViewById<EditText>(R.id.unifiedEditUrl).text.toString())
        val categories = editor.findViewById<ViewGroup>(R.id.unifiedEditCategories)
        assertEquals(listOf(true, false, true), (0..2).map { categories.getChildAt(it).isSelected })
        assertEquals(0, list(rotated).adapter!!.itemCount)

        val actions = editor.findViewById<ViewGroup>(R.id.unifiedEditActions)
        val body = editor.findViewById<ScrollView>(R.id.unifiedEditScroll)
        val root = actions.parent as ViewGroup
        root.measure(View.MeasureSpec.makeMeasureSpec(460, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(144, View.MeasureSpec.AT_MOST))
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        assertTrue(body.height > 0 && body.canScrollVertically(1))
        assertTrue(actions.top >= body.bottom && actions.bottom <= root.height)
        assertTrue((0 until actions.childCount).all { actions.getChildAt(it).height >= 48 })
        editor.onBackPressed()
        assertFalse(editor.isShowing)
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun addValidatesVisibleErrorsAndPersistsMultipleCategoriesForRealDetectedTypes() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        val examples = listOf(
            "https://site.example/unknown" to null,
            "https://site.example/list.m3u" to HomeProvider.M3U,
            "https://site.example/live.m3u8" to HomeProvider.HLS,
            "https://www.diziyou.one" to HomeProvider.WEB,
        )
        for ((address, provider) in examples) {
            activity.findViewById<View>(R.id.unifiedAdd).performClick()
            val editor = activeDialog()
            val name = editor.findViewById<EditText>(R.id.unifiedEditName)
            val url = editor.findViewById<EditText>(R.id.unifiedEditUrl)
            val confirm = editor.findViewById<View>(R.id.unifiedEditConfirm)
            val status = editor.findViewById<TextView>(R.id.unifiedEditStatus)
            val categories = editor.findViewById<ViewGroup>(R.id.unifiedEditCategories)
            confirm.performClick()
            assertTrue(status.isShown)
            assertEquals(activity.getString(R.string.unified_copy_name_required), status.text.toString())
            name.setText("Deneme")
            url.setText("invalid")
            confirm.performClick()
            assertEquals(activity.getString(R.string.unified_copy_url_required), status.text.toString())
            url.setText(address)
            confirm.performClick()
            assertTrue(status.isShown)
            assertEquals(activity.getString(R.string.unified_copy_categories_required), status.text.toString())
            categories.getChildAt(ContentCategory.MOVIE.ordinal).performClick()
            categories.getChildAt(ContentCategory.VIDEO.ordinal).performClick()
            confirm.performClick(); layout(activity)
            if (provider == null) {
                assertTrue(editor.isShowing && status.isShown)
                assertEquals(activity.getString(R.string.unified_copy_unknown), status.text.toString())
                editor.onBackPressed()
                layout(activity)
                assertFalse(editor.isShowing)
            } else assertFalse(editor.isShowing)
        }
        val categories = setOf(ContentCategory.MOVIE, ContentCategory.VIDEO)
        val legacy = SourceRegistryStore(activity).read()
        assertEquals(setOf(HomeProvider.M3U, HomeProvider.HLS), legacy.map { it.source.provider }.toSet())
        assertTrue(legacy.all { it.categories == categories })
        assertEquals(categories, SiteSourceStore(activity).read().single().contentCategories)
        assertEquals(3, list(activity).adapter!!.itemCount)
        controller.pause().stop().destroy()
        val reopened = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        layout(reopened.get())
        assertEquals(3, list(reopened.get()).adapter!!.itemCount)
        reopened.pause().stop().destroy()
    }

    @Test fun menuHealthAnalysisEditAndConfirmationUseTheExistingStores() {
        populate()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        openMenu(activity, 0).findViewById<View>(R.id.sourceMenuReanalyze).performClick()
        layout(activity)
        assertEquals(1, activity.healthChecks)
        assertEquals(activity.getString(R.string.unified_copy_check_reachable),
            activity.findViewById<TextView>(R.id.unifiedStatus).text.toString())

        val editMenu = openMenu(activity, 0)
        editMenu.window!!.decorView.findViewById<ViewGroup>(android.R.id.content).descendants
            .filterIsInstance<TextView>().first { it.text.toString() == "Düzenle" }.performClick()
        val editor = activeDialog()
        editor.findViewById<EditText>(R.id.unifiedEditName).setText("Film Arşivim")
        editor.findViewById<View>(R.id.unifiedEditConfirm).performClick(); layout(activity)
        val edited = SiteSourceStore(activity).read().single { it.providerId == "fullhd" }
        assertEquals("Film Arşivim", edited.siteName)
        assertTrue(edited.enabled)
        val editedPosition = (0..2).first { card(activity, it).findViewById<TextView>(R.id.sourceTitle).text == "Film Arşivim" }
        openMenu(activity, editedPosition).findViewById<View>(R.id.sourceMenuToggle).performClick(); layout(activity)
        assertFalse(SiteSourceStore(activity).read().single { it.providerId == "fullhd" }.enabled)
        val enable = openMenu(activity, editedPosition).findViewById<TextView>(R.id.sourceMenuToggle)
        assertEquals("Etkinleştir", enable.text.toString())
        enable.performClick(); layout(activity)
        assertTrue(SiteSourceStore(activity).read().single { it.providerId == "fullhd" }.enabled)

        openMenu(activity, 3).findViewById<View>(R.id.sourceMenuReanalyze).performClick(); layout(activity)
        assertEquals(7, SourceRegistryStore(activity).read().single { it.source.provider == HomeProvider.M3U }.count)
        openMenu(activity, 3).findViewById<View>(R.id.sourceMenuRemove).performClick()
        val confirmation = activeDialog() as AlertDialog
        assertEquals(2, SourceRegistryStore(activity).read().size)
        confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).performClick(); layout(activity)
        assertEquals(2, SourceRegistryStore(activity).read().size)
        openMenu(activity, 3).findViewById<View>(R.id.sourceMenuRemove).performClick()
        (activeDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick(); layout(activity)
        assertEquals(HomeProvider.ARCHIVE, SourceRegistryStore(activity).read().single().source.provider)
        assertEquals(3, SiteSourceStore(activity).read().size)
        controller.pause().stop().destroy()
    }

    @Test fun measuredCheckStoresActualTimeAndDetailsShowItAfterReopenAndRecreate() {
        populate()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        val before = System.currentTimeMillis()
        openMenu(activity, 0).findViewById<View>(R.id.sourceMenuReanalyze).performClick()
        layout(activity)
        val after = System.currentTimeMillis()
        assertEquals(activity.getString(R.string.unified_copy_check_reachable),
            activity.findViewById<TextView>(R.id.unifiedStatus).text.toString())
        val key = card(activity, 0).tag as String
        val stored = requireNotNull(SourceHealthStore(activity).forSource(key))
        assertEquals(WebHealth.REACHABLE, stored.health)
        assertTrue("stored time must be the measured one: $stored", stored.checkedAt in before..after)

        assertLastCheckDetails(activity, 0, stored)
        assertLastCheckDetails(activity, 0, stored)

        controller.recreate()
        val recreated = controller.get()
        layout(recreated)
        assertLastCheckDetails(recreated, 0, stored)
        assertEquals(stored, SourceHealthStore(recreated).forSource(key))
        controller.pause().stop().destroy()
    }

    @Test fun blockedAndCaughtExceptionResultsUseTheirShortLabels() {
        populate()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)

        activity.health = WebHealth.BLOCKED
        openMenu(activity, 0).findViewById<View>(R.id.sourceMenuReanalyze).performClick()
        layout(activity)
        assertEquals(activity.getString(R.string.unified_copy_check_blocked),
            activity.findViewById<TextView>(R.id.unifiedStatus).text.toString())
        val blocked = requireNotNull(SourceHealthStore(activity).forSource(card(activity, 0).tag as String))
        assertEquals(WebHealth.BLOCKED, blocked.health)
        assertLastCheckDetails(activity, 0, blocked)

        activity.throwOnCheck = true
        openMenu(activity, 1).findViewById<View>(R.id.sourceMenuReanalyze).performClick()
        layout(activity)
        assertEquals(activity.getString(R.string.unified_copy_check_unreachable),
            activity.findViewById<TextView>(R.id.unifiedStatus).text.toString())
        val unreachable = requireNotNull(SourceHealthStore(activity).forSource(card(activity, 1).tag as String))
        assertEquals(WebHealth.UNREACHABLE, unreachable.health)
        assertLastCheckDetails(activity, 1, unreachable)
        controller.pause().stop().destroy()
    }

    @Test fun lastCheckStaysHiddenForUnmeasuredAndNonWebRows() {
        populate()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertLastCheckHidden(activity, 0)
        assertLastCheckHidden(activity, 3)

        openMenu(activity, 0).findViewById<View>(R.id.sourceMenuReanalyze).performClick(); layout(activity)
        assertLastCheckHidden(activity, 1)
        assertLastCheckHidden(activity, 3)
        controller.pause().stop().destroy()
    }

    private fun openDetails(activity: Activity, index: Int) {
        assertTrue(card(activity, index).requestFocus())
        key(activity, KeyEvent.KEYCODE_ENTER)
    }

    private fun assertLastCheckDetails(activity: Activity, index: Int, expected: SourceHealthCheck) {
        openDetails(activity, index)
        val dialog = activeDialog()
        val row = dialog.findViewById<View>(R.id.sourceDetailsLastCheckRow)
        assertTrue("last check row must be shown", row.isShown)
        val value = dialog.findViewById<TextView>(R.id.sourceDetailsLastCheckValue)
        assertEquals(1, value.maxLines)
        val time = DateFormat.getTimeFormat(activity).format(Date(expected.checkedAt))
        val result = activity.getString(
            when (expected.health) {
                WebHealth.REACHABLE -> R.string.source_management_health_reachable
                WebHealth.BLOCKED -> R.string.source_management_health_blocked
                WebHealth.UNREACHABLE -> R.string.source_management_health_unreachable
            },
        )
        assertEquals(activity.getString(R.string.source_management_last_check_value, time, result),
            value.text.toString())
        val texts = (row as ViewGroup).descendants.filterIsInstance<TextView>().map { it.text.toString() }
        assertTrue("missing last check label: $texts",
            texts.contains(activity.getString(R.string.source_management_details_last_check)))
        dialog.onBackPressed()
        layout(activity)
    }

    private fun assertLastCheckHidden(activity: Activity, index: Int) {
        openDetails(activity, index)
        val dialog = activeDialog()
        assertFalse(dialog.findViewById<View>(R.id.sourceDetailsLastCheckRow).isShown)
        dialog.onBackPressed()
        layout(activity)
    }

    @Test fun corruptSiteDocumentDoesNotHideLegacyOrGetRewritten() {
        val source = requireNotNull(HomeSources.fromUrl("https://legacy-only.example"))
        SourceRegistryStore(app).confirmWeb(source).getOrThrow()
        val prefs = app.getSharedPreferences("site_source_registry", 0)
        val raw = "{not-json"
        prefs.edit().putString(SiteSourceStore.DOCUMENT, raw).commit()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertEquals(1, list(activity).adapter!!.itemCount)
        assertEquals(raw, prefs.getString(SiteSourceStore.DOCUMENT, null))
        controller.pause().stop().destroy()
    }

    @Test fun legacyWebOnlyRemainsVisible() {
        val source = requireNotNull(HomeSources.fromUrl("https://legacy-only.example"))
        SourceRegistryStore(app).confirmWeb(source).getOrThrow()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertEquals(1, list(activity).adapter!!.itemCount)
        assertEquals("Web Sitesi", card(activity, 0).findViewById<TextView>(R.id.sourceTitle).text.toString())
        controller.pause().stop().destroy()
    }

    @Test fun differentSiteProviderIdsRemainSeparateCards() {
        val store = SiteSourceStore(app)
        store.upsert(SiteSourceFactory.fromUrl("https://example.com").getOrThrow()
            .copy(sourceId = "site-a", providerId = "provider-a", siteName = "Site A")).getOrThrow()
        store.upsert(SiteSourceFactory.fromUrl("https://example.com").getOrThrow()
            .copy(sourceId = "site-b", providerId = "provider-b", siteName = "Site B")).getOrThrow()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertEquals(2, list(activity).adapter!!.itemCount)
        assertEquals(setOf("Site A", "Site B"),
            (0..1).map { card(activity, it).findViewById<TextView>(R.id.sourceTitle).text.toString() }.toSet())
        controller.pause().stop().destroy()
    }

    @Test fun duplicateWebSiteUsesTheSiteCardAndLeavesLegacyDataOnlyWhenSiteIsRemoved() {
        val siteUrl = "https://www.fullhdfilmizlesene.now"
        val legacyUrl = "https://fullhdfilmizlesene.now"
        val legacySource = requireNotNull(HomeSources.fromUrl(legacyUrl))
        val site = SiteSourceFactory.fromUrl(siteUrl).getOrThrow().copy(
            siteName = "Yeni Site",
            contentCategories = setOf(ContentCategory.MOVIE),
        )
        SiteSourceStore(app).upsert(site).getOrThrow()
        SourceRegistryStore(app).confirmWeb(legacySource).getOrThrow()
        SourceRegistryStore(app).setPresentation(
            legacySource.key, "Eski Site", setOf(ContentCategory.TV_SERIES),
        ).getOrThrow()

        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertEquals(1, list(activity).adapter!!.itemCount)
        assertEquals("Yeni Site", card(activity, 0).findViewById<TextView>(R.id.sourceTitle).text.toString())
        assertEquals("1 / 1 kaynak gösteriliyor",
            activity.findViewById<TextView>(R.id.unifiedCount).text.toString())

        val filters = activity.findViewById<ViewGroup>(R.id.unifiedFilters)
        filters.getChildAt(1).performClick(); layout(activity)
        assertEquals(1, list(activity).adapter!!.itemCount)
        filters.getChildAt(2).performClick(); layout(activity)
        assertEquals(0, list(activity).adapter!!.itemCount)
        assertEquals("0 / 1 kaynak gösteriliyor",
            activity.findViewById<TextView>(R.id.unifiedCount).text.toString())
        filters.getChildAt(0).performClick(); layout(activity)

        val editMenu = openMenu(activity, 0)
        editMenu.window!!.decorView.findViewById<ViewGroup>(android.R.id.content).descendants
            .filterIsInstance<TextView>().first { it.text.toString() == "Düzenle" }.performClick()
        val editor = activeDialog()
        editor.findViewById<EditText>(R.id.unifiedEditName).setText("Düzenlenmiş Site")
        editor.findViewById<View>(R.id.unifiedEditConfirm).performClick(); layout(activity)
        assertEquals("Düzenlenmiş Site", SiteSourceStore(activity).read().single().siteName)
        assertEquals("Eski Site", SourceRegistryStore(activity).read().single().displayName)

        openMenu(activity, 0).findViewById<View>(R.id.sourceMenuToggle).performClick(); layout(activity)
        assertFalse(SiteSourceStore(activity).read().single().enabled)
        assertTrue(SourceRegistryStore(activity).read().single().enabled)

        openMenu(activity, 0).findViewById<View>(R.id.sourceMenuRemove).performClick()
        (activeDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick(); layout(activity)
        assertEquals(1, list(activity).adapter!!.itemCount)
        assertEquals("Eski Site", card(activity, 0).findViewById<TextView>(R.id.sourceTitle).text.toString())
        assertEquals(1, SourceRegistryStore(activity).read().size)
        assertTrue(SiteSourceStore(activity).read().isEmpty())
        controller.pause().stop().destroy()
    }

    @Test fun tvSourceMoreActionsExposeTheFormattedAccessibleDescription() {
        populate()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        assertEquals(5, list(activity).adapter!!.itemCount)
        (0..4).forEach { index ->
            val row = card(activity, index)
            val name = row.findViewById<TextView>(R.id.sourceTitle).text.toString()
            val description = row.findViewById<View>(R.id.sourceMore).contentDescription.toString()
            assertEquals("$name description", activity.getString(R.string.source_management_more_actions, name), description)
            assertFalse(description.contains("%1\$s"))
        }
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun phoneSourceMoreActionsExposeTheFormattedAccessibleDescription() {
        val name = "Uzun kaynak adı ".repeat(8).trim().take(120)
        val host = "${"arsiv".repeat(10)}.example"
        val source = requireNotNull(HomeSources.fromUrl("https://$host/koleksiyon/list.m3u"))
        SourceRegistryStore(app).confirmUnanalyzed(source, name, ContentCategory.entries.toSet()).getOrThrow()
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        val description = card(activity, 0).findViewById<View>(R.id.sourceMore).contentDescription.toString()
        assertEquals(activity.getString(R.string.source_management_more_actions, name), description)
        assertFalse(description.contains("%1\$s"))
        controller.pause().stop().destroy()
    }

    @Test @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun editorPrefixesHttpsForSchemeLessHostsAndKeepsInvalidInputOpen() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        activity.findViewById<View>(R.id.unifiedAdd).performClick()
        val editor = activeDialog()
        editor.findViewById<EditText>(R.id.unifiedEditName).setText("Deneme")
        val url = editor.findViewById<EditText>(R.id.unifiedEditUrl)
        val status = editor.findViewById<TextView>(R.id.unifiedEditStatus)
        val categories = editor.findViewById<ViewGroup>(R.id.unifiedEditCategories)
        val confirm = editor.findViewById<View>(R.id.unifiedEditConfirm)
        categories.getChildAt(ContentCategory.MOVIE.ordinal).performClick()

        url.setText("invalid")
        confirm.performClick()
        assertEquals(activity.getString(R.string.unified_copy_url_required), status.text.toString())
        assertTrue(editor.isShowing)
        assertTrue(categories.getChildAt(ContentCategory.MOVIE.ordinal).isSelected)
        assertTrue(SiteSourceStore(activity).read().isEmpty())
        assertTrue(activity.detectedUrls.isEmpty())

        url.setText("http://www.diziyou.one")
        confirm.performClick()
        assertEquals(activity.getString(R.string.unified_copy_url_required), status.text.toString())
        assertTrue(editor.isShowing)
        assertTrue(activity.detectedUrls.isEmpty())

        url.setText("www.diziyou.one")
        confirm.performClick(); layout(activity)
        assertFalse(editor.isShowing)
        assertEquals(listOf("https://www.diziyou.one"), activity.detectedUrls)
        assertEquals("https://www.diziyou.one", SiteSourceStore(activity).read().single().baseUrl)
        controller.pause().stop().destroy()
    }

    @Test fun toolbarDpadMovesBackToStremioToAddAndReturnsInOrder() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        val back = activity.findViewById<View>(R.id.unifiedBack)
        back.requestFocus()

        val stremio = back.focusSearch(View.FOCUS_RIGHT)
        assertEquals(R.id.unifiedStremio, stremio.id)
        assertTrue(stremio.requestFocus())
        val add = stremio.focusSearch(View.FOCUS_RIGHT)
        assertEquals(R.id.unifiedAdd, add.id)
        assertTrue(add.requestFocus())
        val backFromAdd = add.focusSearch(View.FOCUS_LEFT)
        assertEquals(R.id.unifiedStremio, backFromAdd.id)
        assertTrue(backFromAdd.requestFocus())
        val backAgain = stremio.focusSearch(View.FOCUS_LEFT)
        assertEquals(R.id.unifiedBack, backAgain.id)
        assertTrue(backAgain.requestFocus())
        controller.pause().stop().destroy()
    }

    @Test fun dpadCenterOpensStremioManagerAndSeparateNormalSourceEditorWithoutSaving() {
        val controller = Robolectric.buildActivity(Fixture::class.java).setup().visible()
        val activity = controller.get()
        layout(activity)
        activity.findViewById<View>(R.id.unifiedBack).requestFocus()
        val stremio = activity.findViewById<View>(R.id.unifiedBack).focusSearch(View.FOCUS_RIGHT)
        assertEquals(R.id.unifiedStremio, stremio.id)
        assertTrue(stremio.requestFocus())
        key(activity, KeyEvent.KEYCODE_ENTER)
        assertEquals("com.beswatch.app.ui.stremio.StremioAddonsActivity",
            shadowOf(activity).nextStartedActivity.component?.className)

        activity.findViewById<View>(R.id.unifiedAdd).requestFocus()
        key(activity, KeyEvent.KEYCODE_ENTER)
        assertEquals("Kaynak Ekle", activeDialog().findViewById<TextView>(R.id.unifiedEditTitle).text.toString())
        activeDialog().onBackPressed()
        assertTrue(SourceRegistryStore(app).read().isEmpty())
        assertTrue(SiteSourceStore(app).read().isEmpty())
        assertTrue(FilmSourceStore(app).read().isEmpty())
        controller.pause().stop().destroy()
    }

    private fun populate() {
        val sites = SiteSourceStore(app)
        val movie = setOf(ContentCategory.MOVIE)
        listOf("https://www.fullhdfilmizlesene.now", "https://www.diziyou.one", "https://filmdozu.com").forEach { url ->
            val site = SiteSourceFactory.fromUrl(url).getOrThrow()
            sites.upsert(site.copy(enabled = site.providerId != "filmdozu")).getOrThrow()
        }
        val legacy = SourceRegistryStore(app)
        legacy.confirmUnanalyzed(requireNotNull(HomeSources.fromUrl("https://fixture.example/list.m3u")), "M3U Listesi", movie).getOrThrow()
        legacy.confirmUnanalyzed(requireNotNull(HomeSources.fromUrl(ArchiveSource.CANONICAL_URL)), "Internet Archive", movie).getOrThrow()
    }

    private fun list(activity: Activity) = activity.findViewById<RecyclerView>(R.id.unifiedList)

    private fun visibleRect(view: View) = Rect().also { assertTrue(view.getGlobalVisibleRect(it)) }

    private fun card(activity: Activity, index: Int): View {
        if (list(activity).findViewHolderForAdapterPosition(index) == null) {
            list(activity).scrollToPosition(index)
            layout(activity)
        }
        return requireNotNull(list(activity).findViewHolderForAdapterPosition(index)).itemView
    }

    private fun activeDialog(): Dialog = requireNotNull(ShadowDialog.getLatestDialog()).also { assertTrue(it.isShowing) }

    private fun openMenu(activity: Activity, index: Int): Dialog {
        card(activity, index).findViewById<View>(R.id.sourceMore).performClick()
        return activeDialog()
    }

    private fun key(activity: Activity, code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        layout(activity)
    }

    private fun layout(activity: Activity) {
        val config = activity.resources.configuration
        val decor = activity.window.decorView
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idle()
            decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
        }
    }

    class Fixture : UnifiedSourcesActivity() {
        var healthChecks = 0
        var health = WebHealth.REACHABLE
        var throwOnCheck = false
        val detectedUrls = mutableListOf<String>()
        override suspend fun detectSource(url: String): DetectedSourceKind {
            detectedUrls += url
            return TechnicalSourceDetector.detect(url) { null }
        }
        override suspend fun analyzeSource(source: HomeSource): Int = 7
        override suspend fun checkSite(adapter: WebDiscoveryAdapter, source: WebDiscoverySource): WebHealth {
            healthChecks++
            if (throwOnCheck) throw IllegalStateException("fixture connection failure")
            return health
        }
    }
}
