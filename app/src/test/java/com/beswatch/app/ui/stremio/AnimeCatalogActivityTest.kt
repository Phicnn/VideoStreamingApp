package com.beswatch.app.ui.stremio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.stremio.StremioClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.android.controller.ActivityController
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class AnimeCatalogActivityTest {
    private val controllers = mutableListOf<ActivityController<*>>()

    @After fun destroyScreens() {
        controllers.forEach { it.destroy() }
    }

    @Test fun fixtureManifestSupportsDeclaredCatalogs() = kotlinx.coroutines.runBlocking {
        val manifest = FixtureActivity().fixtureClient().fetchManifest("https://catalog.fixture.test")
        assertEquals(4, manifest.animeCatalogs.size)
    }

    @Test fun gridDetailsCarryExactCatalogTypeAndAppliedSearch() {
        val activity = screen()
        chooseCatalog(activity, "kitsu-anime-list")
        originalSearch(activity, "attack")
        applyFilters(activity)
        awaitItems(activity, 2)

        card(activity, 0).performClick()
        val intent = shadowOf(activity).nextStartedActivity
        val route = intent.data!!
        assertEquals(AnimeDetailsActivity::class.java.name, intent.component?.className)
        assertEquals("https://catalog.fixture.test", route.pathSegments[0])
        assertEquals("series", route.pathSegments[1])
        assertEquals("kitsu:7442", route.pathSegments[2])
        assertEquals("kitsu-anime-list", route.getQueryParameter("catalogId"))
        assertEquals("anime", route.getQueryParameter("catalogType"))
        assertEquals("attack", route.getQueryParameter("search"))
        assertTrue(activity.requests.none { it.contains("/stream/") })
    }

    private fun originalSearch(activity: AnimeCatalogActivity, query: String) {
        activity.findViewById<EditText>(R.id.animeSearch).setText(query)
    }

    @Test fun recreationRestoresDeclaredCatalogGenreAndFocusedCard() {
        val original = screen()
        chooseCatalog(original, "kitsu-anime-airing")
        chooseGenre(original, "Space")
        applyFilters(original)
        awaitItems(original, 2)
        requireNotNull(card(original, 1)).requestFocus()
        val saved = Bundle().also { controllers.last().saveInstanceState(it) }
        val restored = screen(saved)

        assertEquals("kitsu-anime-airing", selectedCatalogKey(restored))
        assertEquals("Space", restored.findViewById<Spinner>(R.id.animeGenre).selectedItem.toString())
        assertEquals("kitsu:1", card(restored, 1).tag)
        assertTrue(card(restored, 1).hasFocus())
    }

    @Test fun recreationRestoresAppliedSearchAndRefetchesDeclaredCursor() {
        val original = screen()
        chooseCatalog(original, "kitsu-anime-list")
        original.findViewById<EditText>(R.id.animeSearch).setText("attack")
        applyFilters(original)
        awaitItems(original, 2)
        requireNotNull(card(original, 1)).requestFocus()
        val saved = Bundle().also { controllers.last().saveInstanceState(it) }
        val restored = screen(saved)

        assertEquals("attack", restored.findViewById<EditText>(R.id.animeSearch).text.toString())
        assertEquals("kitsu-anime-list", selectedCatalogKey(restored))
        assertTrue(restored.requests.any { it.contains("kitsu-anime-list/search=attack") })
        assertEquals("kitsu:1", card(restored, 1).tag)
        assertTrue(card(restored, 1).hasFocus())
    }

    @Test fun expiredSavedCatalogSafelyFallsBackWithoutForcingOldFilters() {
        val saved = Bundle().apply {
            putString("selectedId", "kitsu:1")
            putString("catalogId", "removed-catalog")
            putString("catalogType", "anime")
            putString("appliedSearch", "do-not-force-query")
            putString("appliedGenre", "not-declared")
        }
        val activity = screen(saved)

        assertEquals("kitsu-anime-trending", selectedCatalogKey(activity))
        assertEquals("", activity.findViewById<EditText>(R.id.animeSearch).text.toString())
        assertFalse(activity.findViewById<Spinner>(R.id.animeGenre).isShown)
        assertTrue(activity.requests.none { it.contains("do-not-force-query") })
        assertEquals("kitsu:1", card(activity, 1).tag)
        assertTrue(card(activity, 1).hasFocus())
    }

    @Test fun restorationPageRequestsStopAtBoundedBudget() {
        val intent = AnimeCatalogActivity.intent(RuntimeEnvironment.getApplication(), "https://catalog.fixture.test")
        val controller = Robolectric.buildActivity(PagedCatalogFixture::class.java, intent)
        controllers += controller
        controller.create(Bundle().apply {
            putString("selectedId", "kitsu:missing")
            putString("catalogId", "kitsu-anime-airing")
            putString("catalogType", "anime")
            putString("appliedGenre", "Space")
        }).start().resume().visible()

        awaitItems(controller.get(), 4)
        assertEquals("Restore must not chain beyond its four-page budget", 4, controller.get().catalogRequests)
    }

    class PagedCatalogFixture : AnimeCatalogActivity() {
        var catalogRequests = 0

        override fun createClient(): StremioClient = StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
            val path = url.path
            when {
                path.endsWith("/manifest.json") -> JsonConnection(url, MANIFEST)
                path.contains("/catalog/") && path.contains("genre=Space") -> {
                    // Unique test-only opaque IDs prevent the normal repeated-page early stop.
                    // They exercise only the explicit restore-budget stop, not a provider stream.
                    catalogRequests++
                    val offset = path.substringAfter("skip=", "0").substringBefore(".json").toInt()
                    val page = """{"metas":[{"id":"kitsu:page-$offset","type":"series",
                        "name":"Card","releaseInfo":"2013"}]}""".trimIndent()
                    JsonConnection(url, page)
                }
                else -> JsonConnection(url, null, 404)
            }
        }
    }

    private fun chooseCatalog(activity: AnimeCatalogActivity, id: String) {
        val spinner = activity.findViewById<Spinner>(R.id.animeCatalog)
        val position = catalogIds(activity).indexOf(id)
        assertTrue("Catalog must be advertised: $id", position >= 0)
        val listener = spinner.onItemSelectedListener ?: error("Catalog listener is not registered")
        spinner.setSelection(position)
        // Robolectric does not always send a real dropdown click. Drive the same installed
        // listener used by Spinner.onItemSelected instead of accepting a stale default item.
        listener.onItemSelected(spinner, null, position, position.toLong())
        shadowOf(Looper.getMainLooper()).idle()
    }


    private fun screen(saved: Bundle? = null): FixtureActivity {
        val intent = AnimeCatalogActivity.intent(RuntimeEnvironment.getApplication(), "https://catalog.fixture.test")
        val controller = Robolectric.buildActivity(FixtureActivity::class.java, intent)
        controllers += controller
        controller.create(saved).start().resume().visible()
        val activity = controller.get()
        awaitItems(activity, 2)
        return activity
    }

    private fun catalogIds(activity: AnimeCatalogActivity): List<String> =
        listOf("kitsu-anime-trending", "kitsu-anime-airing", "kitsu-anime-rating", "kitsu-anime-list")

    private fun chooseGenre(activity: AnimeCatalogActivity, option: String) {
        val genre = activity.findViewById<Spinner>(R.id.animeGenre)
        val items = (0 until genre.count).map { genre.getItemAtPosition(it).toString() }
        genre.setSelection(items.indexOf(option))
    }

    private fun applyFilters(activity: AnimeCatalogActivity) {
        activity.findViewById<Button>(R.id.animeSearchSubmit).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun delayedChildAttachmentRestoresTheSelectedNonFirstCard() {
        val (controller, activity) = screenWithDelayedAttachment("kitsu:1")
        controller.resume().visible()
        layout(activity)
        val child = card(activity, 1)
        assertEquals("kitsu:1", child.tag)
        assertTrue("The real selected resolved child must hold focus, not merely be requested once", child.hasFocus())
    }

    @Test fun pendingFocusCannotOverrideAUserSelectionDuringLateLayout() {
        val (controller, activity) = screenWithDelayedAttachment("kitsu:1")
        shadowOf(Looper.getMainLooper()).pause()
        controller.resume().visible()
        val alternative = card(activity, 0)
        assertTrue(alternative.requestFocus())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("kitsu:7442", alternative.tag)
        assertTrue("Latest user selection must win over stale restore callback", alternative.hasFocus())
        assertFalse(card(activity, 1).hasFocus())
    }

    @Test fun missingSavedCardFallsBackWithoutForcingAProviderIdentity() {
        val (controller, activity) = screenWithDelayedAttachment("kitsu:missing")
        controller.resume().visible()
        layout(activity)
        assertEquals("kitsu-anime-trending", selectedCatalogKey(activity))
        assertFalse(activity.findViewById<View>(R.id.animeGenreGroup).isShown)
        assertFalse(card(activity, 0).hasFocus() && card(activity, 1).hasFocus())
    }

    @Test fun unifiedCardOpensRawMemberDetailAndBackRestoresCardFocusAndViewport() {
        val intent = AnimeCatalogActivity.intent(RuntimeEnvironment.getApplication(), "https://catalog.fixture.test")
        val parent = Robolectric.buildActivity(GroupedFixture::class.java, intent).setup().visible()
        controllers += parent
        val activity = parent.get()
        // Expansion no longer eagerly enriches off-screen records. Make the real continuation
        // card visible/focused before asserting the unchanged unified-card/navigation contract.
        awaitItems(activity, 20)
        assertTrue(card(activity, 12).requestFocus())
        awaitItems(activity, 19)
        val manager = grid(activity).layoutManager as GridLayoutManager
        manager.scrollToPositionWithOffset(12, -15)
        layout(activity)
        val selected = card(activity, 12)
        assertEquals("kitsu:13209", selected.tag)
        assertTrue(selected.requestFocus())
        layout(activity)
        val first = manager.findFirstVisibleItemPosition()
        val top = manager.findViewByPosition(first)!!.top
        selected.performClick()
        val detailsIntent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:13209", detailsIntent.data!!.pathSegments[2])
        assertTrue(detailsIntent.extras?.keySet().orEmpty().none {
            detailsIntent.extras?.get(it).toString().contains("anime-group:")
        })
        parent.pause().stop()
        val detail = Robolectric.buildActivity(GroupDetailsFixture::class.java, detailsIntent).setup().visible()
        controllers += detail
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (detail.get().findViewById<RecyclerView>(R.id.animeEpisodes).adapter?.itemCount != 1 &&
            System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        assertEquals(2, detail.get().findViewById<android.widget.LinearLayout>(R.id.animeMembers).childCount)
        assertEquals(1, detail.get().findViewById<RecyclerView>(R.id.animeEpisodes).adapter?.itemCount)
        detail.get().onBackPressed()
        assertTrue(detail.get().isFinishing)
        detail.pause().stop()
        parent.start().resume().visible()
        layout(activity)
        assertEquals(first, manager.findFirstVisibleItemPosition())
        assertEquals(top, manager.findViewByPosition(first)!!.top)
        assertEquals("kitsu:13209", card(activity, 12).tag)
        assertTrue(card(activity, 12).hasFocus())
    }

    class GroupedFixture : AnimeCatalogActivity() {
        override fun createClient() = groupedClient()
        override suspend fun loadThumbnail(url: String): android.graphics.Bitmap? = null
    }

    class GroupDetailsFixture : AnimeDetailsActivity() {
        override fun createClient() = groupedClient()
        override fun installedAddons() = listOf(com.beswatch.app.data.stremio.StremioAddon(
            "https://catalog.fixture.test", "group.fixture", "Fixture", "1", listOf("anime"),
            listOf("catalog", "meta"), listOf("kitsu:"),
        ))
    }

    private fun screenWithDelayedAttachment(selectedId: String): Pair<ActivityController<FixtureActivity>, FixtureActivity> {
        val saved = Bundle().apply {
            putString("selectedId", selectedId)
            putString("catalogId", "kitsu-anime-trending")
            putString("catalogType", "anime")
            putString("appliedGenre", "Action")
        }
        val intent = AnimeCatalogActivity.intent(RuntimeEnvironment.getApplication(), "https://catalog.fixture.test")
        val controller = Robolectric.buildActivity(FixtureActivity::class.java, intent)
        controllers += controller
        controller.create(saved).start()
        awaitItemCount(controller.get(), 2)
        return controller to controller.get()
    }

    private fun awaitItemCount(activity: AnimeCatalogActivity, count: Int) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (grid(activity).adapter?.itemCount != count && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        assertEquals(count, grid(activity).adapter?.itemCount)
    }

    private fun selectedCatalogKey(activity: AnimeCatalogActivity): String = when (val position =
        activity.findViewById<Spinner>(R.id.animeCatalog).selectedItemPosition) {
        in catalogIds(activity).indices -> catalogIds(activity)[position]
        else -> ""
    }

    private fun awaitItems(activity: AnimeCatalogActivity, count: Int) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (grid(activity).adapter?.itemCount != count && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        assertEquals(count, grid(activity).adapter?.itemCount)
        layout(activity)
    }

    private fun grid(activity: AnimeCatalogActivity): RecyclerView = activity.findViewById(R.id.animeGrid)

    private fun card(activity: AnimeCatalogActivity, position: Int): View {
        if (grid(activity).findViewHolderForAdapterPosition(position) == null) {
            grid(activity).scrollToPosition(position)
            layout(activity)
        }
        return requireNotNull(grid(activity).findViewHolderForAdapterPosition(position)).itemView
    }

    private fun layout(activity: AnimeCatalogActivity) {
        val config = activity.resources.configuration
        val decor = activity.window.decorView
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    class FixtureActivity : AnimeCatalogActivity() {
        val requests = mutableListOf<String>()

        fun fixtureClient(): StremioClient = createClient()

        override fun createClient(): StremioClient {
            requests.clear()
            return StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
                val path = url.path
                requests += path
                when {
                    path.endsWith("/manifest.json") -> JsonConnection(url, MANIFEST)
                    path.contains("kitsu-anime-list") && path.contains("search=attack") ->
                        JsonConnection(url, METAS)
                    path.contains("kitsu-anime-airing") && path.contains("genre=Space") ->
                        JsonConnection(url, METAS)
                    path.contains("kitsu-anime-trending") -> JsonConnection(url, METAS)
                    else -> JsonConnection(url, null, 404)
                }
            }
        }
    }

    private class JsonConnection(url: URL, private val body: String?, private val status: Int = 200) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun setRequestProperty(key: String?, value: String?) = Unit
        override fun getResponseCode() = status
        override fun getInputStream() = ByteArrayInputStream((body ?: "{}").toByteArray())
    }

    private companion object {
        fun groupedClient() = StremioClient({ listOf("93.184.216.34") }) { url ->
            val body = when {
                url.path.contains("media-relationships") -> if (url.path.contains("/50024/"))
                    com.beswatch.app.data.stremio.KitsuRelationClientTest.PAYLOAD else """{"data":[]}"""
                url.path.endsWith("manifest.json") -> """{"id":"group.fixture","name":"Fixture","version":"1",
                    "types":["anime"],"resources":["catalog","meta"],"idPrefixes":["kitsu:"],
                    "catalogs":[{"id":"all","type":"anime","name":"All"}]}"""
                url.path.contains("/meta/") -> """{"meta":{"id":"kitsu:13209","type":"anime","name":"Black Clover",
                    "videos":[{"id":"kitsu:13209:1","season":1,"episode":1}]}}"""
                else -> {
                    val rows = (1..18).map {
                        """{"id":"kitsu:$it","type":"anime","name":"Unrelated $it","year":"2000"}"""
                    }.toMutableList()
                    rows.add(12, """{"id":"kitsu:50024","type":"anime","name":"Black Clover 2nd Season","year":"2026","animeType":"TV"}""")
                    rows += """{"id":"kitsu:13209","type":"anime","name":"Black Clover","year":"2017","animeType":"TV"}"""
                    """{"metas":[${rows.joinToString(",")}]}"""
                }
            }
            JsonConnection(url, body)
        }
        val METAS = """{"metas":[{"id":"kitsu:7442","type":"series","name":"First","releaseInfo":"2013"},
            {"id":"kitsu:1","type":"series","name":"Second","releaseInfo":"1969"}]}""".trimIndent()
        val MANIFEST = """{"id":"fixture.catalog","name":"Kitsu","version":"1",
            "resources":["catalog"],"types":["anime"],"idPrefixes":["kitsu"],
            "catalogs":[
            {"id":"kitsu-anime-trending","name":"Kitsu Trending","type":"anime"},
            {"id":"kitsu-anime-airing","name":"Kitsu Top Airing","type":"anime",
              "extra":[{"name":"genre","options":["Action","Space"]},{"name":"skip"}]},
            {"id":"kitsu-anime-rating","name":"Kitsu Highest Rated","type":"anime",
              "extra":[{"name":"genre","options":["Action"]},{"name":"skip"}]},
            {"id":"kitsu-anime-list","name":"Kitsu","type":"anime",
              "extra":[{"name":"search","isRequired":true},{"name":"skip"}]}]}
            ]}""".trimIndent()
    }
}
