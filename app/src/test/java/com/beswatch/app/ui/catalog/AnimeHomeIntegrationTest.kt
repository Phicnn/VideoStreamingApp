package com.beswatch.app.ui.catalog

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.stremio.StremioClient
import com.beswatch.app.ui.M3uCatalogAdapter
import com.beswatch.app.ui.stremio.AnimeCatalogController
import com.beswatch.app.ui.stremio.AnimeDetailsActivity
import com.beswatch.app.ui.stremio.AnimeUnifiedCatalogTest
import com.beswatch.app.ui.stremio.AnimeEpisodeAdapter
import com.beswatch.app.ui.stremio.AnimeSourceBinding
import com.beswatch.app.data.stremio.StremioAddon
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class AnimeHomeIntegrationTest {
    private val screens = mutableListOf<ActivityController<out LocalCatalogHomeFixture>>()

    @Before fun reset() {
        MainAnimeFixture.disabled = false
        MainAnimeFixture.uniqueForBudget = false
        MainAnimeFixture.failNextCatalog = false
    }

    @After fun destroy() = screens.forEach { it.destroy() }

    @Test fun mhPrimaryAnimeRendersBeforeLaterHopThenOpensVerifiedRootAndEveryMembersOwnEpisodes() {
        val screen = Robolectric.buildActivity(MultiHopHomeFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:102", "kitsu:9"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val original = requireCard(grid, 0)
        assertEquals("Record 102", original.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertTrue(original.requestFocus())
        val adapter = grid.adapter as M3uCatalogAdapter
        val oldGeneration = adapter.currentBindGeneration
        val obsoleteClick = requireNotNull(shadowOf(original).onClickListener)
        val obsoleteFocus = requireNotNull(original.onFocusChangeListener)
        try {
            // The last support metadata request is held. Raw cards/focus are already usable.
            val deadline = System.nanoTime() + 5_000_000_000L
            while (!activity.paths.contains("/meta/anime/kitsu%3A104.json") && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle(); viewThreadWait()
            }
            assertTrue(activity.paths.contains("/meta/anime/kitsu%3A104.json"))
            assertEquals(listOf("kitsu:102", "kitsu:9"), activity.controller().entries.map { it.id })
            assertFalse(activity.controller().loading)
        } finally { activity.allowMeta.countDown() }
        awaitEntries(activity, activity::controller, listOf("kitsu:101", "kitsu:9"))
        assertSame(adapter, grid.adapter)
        assertTrue(adapter.currentBindGeneration > oldGeneration)
        assertEquals("kitsu:101", activity.controller().selectedId)
        assertEquals("kitsu:101", activity.animeSelectedKey()?.substringAfterLast('\u0000'))
        assertEquals(2, activity.controller().nextSkip)
        val expanded = requireCard(grid, 0)
        obsoleteClick.onClick(expanded)
        obsoleteFocus.onFocusChange(expanded, true)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:101", activity.controller().selectedId)
        assertTrue(expanded.performClick())
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:101", intent.data?.pathSegments?.getOrNull(2))
        assertEquals((101..104).map { "kitsu:$it" }, intent.getStringArrayListExtra("anime.members.ids"))
        assertEquals(List(4) { "anime" }, intent.getStringArrayListExtra("anime.members.types"))
        val detailsScreen = Robolectric.buildActivity(MultiHopDetailsFixture::class.java, intent).setup().visible()
        try {
            val details = detailsScreen.get()
            val selector = details.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
            val episodes = details.findViewById<RecyclerView>(R.id.animeEpisodes).adapter as AnimeEpisodeAdapter
            assertEquals(4, selector.childCount)
            for ((step, id) in listOf(101, 102, 103, 104, 101).withIndex()) {
                if (step > 0) assertTrue(selector.getChildAt(id - 101).performClick())
                val deadline = System.nanoTime() + 5_000_000_000L
                fun current() = org.robolectric.util.ReflectionHelpers.getField<AnimeSourceBinding?>(details, "source")
                while (current()?.meta?.id != "kitsu:$id" && System.nanoTime() < deadline) {
                    shadowOf(Looper.getMainLooper()).idle(); viewThreadWait()
                }
                assertEquals("kitsu:$id", current()?.meta?.id)
                assertEquals("anime", current()?.meta?.type)
                assertEquals("opaque $id /:+% episode", episodes.videos().single().id)
                assertEquals("Record $id", details.findViewById<TextView>(R.id.animeDetailTitle).text.toString())
            }
            assertEquals(listOf(101, 102, 103, 104, 101).map { "/meta/anime/kitsu%3A$it.json" },
                details.paths.filter { it.startsWith("/meta/") })
            assertNull(shadowOf(details).nextStartedActivity)
        } finally { detailsScreen.pause().stop().destroy() }
        val calls = activity.paths.size
        repeat(2) {
            navigateHomeAndBackToAnime(activity)
            assertTrue(requireCard(grid, 0).performClick())
            assertEquals("kitsu:101", shadowOf(activity).nextStartedActivity.data?.pathSegments?.getOrNull(2))
            assertEquals(calls, activity.paths.size)
        }
    }

    @Test fun asePrimaryHomeExpansionRebindsSameAdapterKeepsSelectionAndOpensRealMemberEpisodes() {
        val screen = Robolectric.buildActivity(ExpansionHomeFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:50024", "kitsu:9"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val original = requireCard(grid, 0)
        assertTrue(original.requestFocus())
        val adapter = grid.adapter as M3uCatalogAdapter
        val oldGeneration = adapter.currentBindGeneration
        val obsoleteClick = requireNotNull(shadowOf(original).onClickListener)
        val obsoleteFocus = requireNotNull(original.onFocusChangeListener)
        activity.allowMeta.countDown()
        awaitEntries(activity, activity::controller, listOf("kitsu:13209", "kitsu:9"))
        assertSame(adapter, grid.adapter)
        assertTrue(adapter.currentBindGeneration > oldGeneration)
        assertEquals("kitsu:13209", activity.controller().selectedId)
        assertEquals("kitsu:13209", activity.animeSelectedKey()?.substringAfterLast('\u0000'))
        assertEquals(2, activity.controller().nextSkip)
        val expanded = requireCard(grid, 0)
        assertEquals("Black Clover", expanded.findViewById<TextView>(R.id.myListTitle).text.toString())
        obsoleteClick.onClick(expanded)
        obsoleteFocus.onFocusChange(expanded, true)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:13209", activity.controller().selectedId)
        assertTrue(expanded.performClick())
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(listOf("kitsu:13209", "kitsu:50024"), intent.extras?.getStringArrayList("anime.members.ids"))
        val detailsScreen = Robolectric.buildActivity(ExpansionDetailsFixture::class.java, intent).setup().visible()
        try {
            val details = detailsScreen.get()
            fun current() = org.robolectric.util.ReflectionHelpers.getField<AnimeSourceBinding?>(details, "source")
            val deadline = System.nanoTime() + 5_000_000_000L
            while (current()?.meta?.id != "kitsu:13209" && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle(); viewThreadWait()
            }
            assertEquals("kitsu:13209", current()?.meta?.id)
            val episodes = details.findViewById<RecyclerView>(R.id.animeEpisodes).adapter as AnimeEpisodeAdapter
            assertEquals("opaque /:+% episode", episodes.videos().single().id)
            val selector = details.findViewById<android.widget.LinearLayout>(R.id.animeMembers)
            assertTrue(selector.getChildAt(1).performClick())
            val switchDeadline = System.nanoTime() + 5_000_000_000L
            while (current()?.meta?.id != "kitsu:50024" && System.nanoTime() < switchDeadline) {
                shadowOf(Looper.getMainLooper()).idle(); viewThreadWait()
            }
            assertEquals("kitsu:50024", current()?.meta?.id)
            assertEquals("opaque /:+% episode", episodes.videos().single().id)
            assertEquals(listOf("/manifest.json", "/meta/anime/kitsu%3A13209.json",
                "/manifest.json", "/meta/anime/kitsu%3A50024.json"), details.paths)
            assertNull(shadowOf(details).nextStartedActivity)
        } finally { detailsScreen.pause().stop().destroy() }
        val calls = activity.paths.size
        navigateHomeAndBackToAnime(activity)
        val returnedAdapter = grid.adapter
        assertTrue(requireCard(grid, 0).performClick())
        assertEquals("kitsu:13209", shadowOf(activity).nextStartedActivity.data?.pathSegments?.getOrNull(2))
        layout(activity)
        assertSame(returnedAdapter, grid.adapter)
        assertEquals(calls, activity.paths.size)
    }

    @Test fun animeRailOrderExpansionAndCollapsedAccessIncludesSettings() {
        val screen = start(); keyboard(screen.get()); val activity = screen.get()
        val rail = activity.findViewById<View>(R.id.catalogRail)
        val series = activity.findViewById<View>(R.id.catalogRailSeries)
        val anime = activity.findViewById<View>(R.id.catalogNavAnime)
        val list = activity.findViewById<View>(R.id.catalogNavMyList)
        assertTrue(series.requestFocus()); assertTrue(rail.layoutParams.width > 64)
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN); layout(activity)
        assertEquals(R.id.catalogNavAnime, activity.window.decorView.findFocus()?.id)
        assertTrue(anime.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_DOWN); layout(activity)
        assertTrue(list.hasFocus())
        key(activity, KeyEvent.KEYCODE_DPAD_UP); layout(activity)
        key(activity, KeyEvent.KEYCODE_ENTER); awaitItems(activity, 4)
        assertTrue(anime.isSelected)
        val current = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        key(activity, KeyEvent.KEYCODE_DPAD_RIGHT); layout(activity)
        assertFalse(rail.hasFocus())
        assertTrue(current.hasFocus() || current.findFocus()?.hasFocus() == true)
        assertEquals(64, rail.layoutParams.width)
        // The existing pinned-setting and ScrollView keep the final menu stops reachable.
        for (buttonId in listOf(R.id.catalogNavHome, R.id.catalogNavDiscover, R.id.catalogRailMovies,
            R.id.catalogRailSeries, R.id.catalogNavAnime, R.id.catalogNavMyList, R.id.catalogNavSources,
            R.id.catalogNavSearch, R.id.catalogRailSettings)) {
            val target = activity.findViewById<View>(buttonId)
            assertTrue("Menu remains keyboard/focus accessible: ${activity.resources.getResourceEntryName(buttonId)}",
                target.isEnabled && target.isFocusable && target.requestFocus())
        }
    }

    @Test fun mainAnimeUsesSharedSixColumnTwoByThreeCardsAndNoTechnicalControls() {
        val screen = start(); val activity = openAnime(screen)
        assertTrue(activity.findViewById<View>(R.id.catalogNavAnime).isSelected)
        assertEquals("Anime", activity.findViewById<TextView>(R.id.catalogHeading).text.toString())
        assertNull(activity.findViewById(R.id.animeType))
        assertNull(activity.findViewById(R.id.animeCatalog))
        assertNull(activity.findViewById(R.id.animeSearch))
        assertNull(activity.findViewById(R.id.animeSearchSubmit))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        assertEquals(6, (grid.layoutManager as GridLayoutManager).spanCount)
        val movieWidths = (0..1).map {
            grid.findViewHolderForAdapterPosition(it)!!.itemView.findViewById<ImageView>(R.id.myListImage).width
        }
        // The shared current card sizing distributes an indivisible pixel across grid bounds.
        // Preserve its existing implementation; do not enlarge the image region to force equality.
        assertTrue(kotlin.math.abs(movieWidths[0] - movieWidths[1]) <= 1)
        val image = grid.findViewHolderForAdapterPosition(3)!!.itemView.findViewById<ImageView>(R.id.myListImage)
        assertTrue(image.height > 0 && image.height.toFloat() / image.width in 1.49f..1.51f)
        assertTrue(activity.findViewById<View>(R.id.catalogGenreScroll).isShown)
        assertTrue(grid.findViewHolderForAdapterPosition(3)!!.itemView.isFocusable)
    }

    @Test fun genreFiltersUseOnlyDeclaredManifestValuesAndRawRequests() {
        val screen = start(); val activity = openAnime(screen)
        val action = activity.findViewById<View>(R.id.catalogGenreChips).findViewWithTag<View>("genre:1")
        assertNotNull(action)
        assertTrue(action.performClick()); awaitCount(activity, 4)
        assertTrue(withRequests(activity, "genre=Action"))
        activity.findViewById<View>(R.id.catalogNavAnime).performClick()
        val space = activity.findViewById<View>(R.id.catalogGenreChips).findViewWithTag<View>("genre:2")
        assertNotNull(space)
        assertTrue(space.performClick()); awaitCount(activity, 4)
        assertTrue(withRequests(activity, "genre=Space"))
    }

    @Test fun bottomMoreLoadsUniqueItemsStopsOutsideGridAndDoesNotOverlapCards() {
        val screen = start(); val activity = openAnime(screen)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val more = activity.findViewById<View>(R.id.catalogMore)
        layout(activity)
        assertTrue(more.isShown)
        assertTrue("The footer belongs below, not on, the grid", more.top >= grid.bottom)
        assertTrue(more.performClick())
        awaitCount(activity, 6)
        assertTrue(more.performClick())
        awaitCount(activity, 6)
        assertEquals(6, grid.adapter?.itemCount)
        assertFalse(more.isShown)
        assertEquals(3, activity.catalogRequests.size)
        assertTrue(activity.catalogPaths.any { it.contains("skip=4") })
    }

    @Config(sdk = [34], qualifiers = "w1280dp-h720dp-television-mdpi")
    @Test fun dpadDownReachesSecondGridRowAndQueuedRestoreYieldsToNewChoice() {
        MainAnimeFixture.uniqueForBudget = true
        val screen = start(); val activity = openAnime(screen)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        for (required in listOf(8, 12, 16)) {
            assertTrue(activity.findViewById<View>(R.id.catalogMore).performClick())
            awaitCount(activity, required)
        }
        requireCard(grid, 0).requestFocus()
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        layout(activity)
        assertTrue(requireCard(grid, 6).hasFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        layout(activity)
        assertTrue(requireCard(grid, 12).hasFocus())
        shadowOf(Looper.getMainLooper()).pause()
        val choice = requireCard(grid, 1)
        assertTrue(choice.requestFocus())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Late queued old scroll must not override a new user focus choice", choice.hasFocus())
    }

    @Test fun sectionSwitchCancelsOldPendingFocusButKeepsItsCatalogueState() {
        MainAnimeFixture.uniqueForBudget = true
        val screen = start()
        val activity = openAnime(screen)
        assertTrue(requireCard(activity.findViewById(R.id.catalogGrid), 3).requestFocus())
        val beforeCount = (activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount ?: 0)
        shadowOf(Looper.getMainLooper()).pause()
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.findViewById<View>(R.id.catalogNavHome).performClick()
        activity.findViewById<View>(R.id.catalogNavAnime).performClick()
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        layout(activity)
        val choice = requireCard(grid, 1)
        assertTrue(choice.requestFocus())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("A queued focus from the prior section switch must not supersede the user's selection", choice.hasFocus())
        assertEquals("Second kitsu:1", choice.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertEquals("Anime", activity.findViewById<TextView>(R.id.catalogHeading).text.toString())
        assertTrue("Switching sections must not discard the loaded catalogue", (grid.adapter?.itemCount ?: 0) >= beforeCount)
    }

    // Enlarged viewport only: lets the real appended child attach in Robolectric; it is not a claim
    // of a physical-display size, nor substitute evidence for the real-TV D-pad/visual acceptance.
    @Config(sdk = [34], qualifiers = "w1280dp-h1600dp-television-mdpi")
    @Test fun dpadAtPendingPagePrefetchesThenKeepsCorrectNewCardFocused() {
        MainAnimeFixture.uniqueForBudget = true
        val screen = start(); val activity = openAnime(screen)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        assertTrue(requireCard(grid, 3).requestFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        awaitMinimumCount(activity, 10)
        layout(activity)
        val card = requireCard(grid, 9)
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!card.hasFocus() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
            layout(activity)
        }
        assertTrue("Future page focus must only follow an actually appended opaque item", card.hasFocus())
        assertEquals("Second kitsu:9", card.findViewById<TextView>(R.id.myListTitle).text.toString())
    }

    @Test fun homeAnimeShelfShowsMetadataAndAllOpensTheSameMainSection() {
        val screen = start(); val activity = screen.get()
        val row = activity.findViewById<RecyclerView>(R.id.catalogAnimeRail)
        val deadline = System.nanoTime() + 5_000_000_000L
        while ((row.adapter?.itemCount ?: 0) < 4 && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
        }
        layout(activity)
        assertTrue(row.adapter?.itemCount!! >= 4)
        assertTrue(activity.findViewById<View>(R.id.catalogAnimeHeader).isShown)
        assertTrue(activity.findViewById<View>(R.id.catalogAnimeRail).isShown)
        val all = activity.findViewById<View>(R.id.catalogAnimeAll)
        all.requestFocus(); assertTrue(all.performClick()); layout(activity)
        assertTrue(activity.findViewById<View>(R.id.catalogNavAnime).isSelected)
        assertEquals("Anime", activity.findViewById<TextView>(R.id.catalogHeading).text.toString())
    }

    @Test fun retryAfterFailedCatalogPageRefetchesAndClearsError() {
        MainAnimeFixture.failNextCatalog = true
        val screen = start(); val activity = openAnimeExpectError(screen)
        val before = activity.catalogRequests.size
        MainAnimeFixture.failNextCatalog = false
        assertTrue(activity.findViewById<View>(R.id.catalogSectionRetry).performClick())
        awaitItems(activity, 4)
        assertEquals(before + 1, activity.catalogRequests.size)
        assertFalse(activity.findViewById<View>(R.id.catalogSectionRetry).isShown)
        assertFalse(activity.findViewById<View>(R.id.catalogEmpty).isShown)
    }

    @Test fun appendWhileScrollingKeepsCurrentCardFocusedAndSelectable() {
        MainAnimeFixture.uniqueForBudget = true
        val screen = start(); val activity = openAnime(screen)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val selected = requireCard(grid, 0)
        assertTrue(selected.requestFocus())
        val adapter = grid.adapter as M3uCatalogAdapter
        val generation = adapter.currentBindGeneration
        var refreshes = 0
        val insertions = mutableListOf<Pair<Int, Int>>()
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { refreshes++ }
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                insertions += positionStart to itemCount
            }
        })
        val existingClick = requireNotNull(shadowOf(selected).onClickListener)
        val existingFocus = requireNotNull(selected.onFocusChangeListener)
        activity.appendNextCatalogPage()
        awaitCount(activity, 8)
        assertSame(adapter, grid.adapter)
        assertEquals("A genuine raw-identity append must keep valid bindings", generation, adapter.currentBindGeneration)
        assertEquals(0, refreshes)
        assertEquals(listOf(4 to 4), insertions)
        assertTrue("Append must not replace the focused card/owner", selected.hasFocus())
        assertSame(selected, requireCard(grid, 0))
        assertSame(existingClick, shadowOf(selected).onClickListener)
        assertTrue(requireCard(grid, 1).requestFocus())
        existingFocus.onFocusChange(selected, true)
        assertEquals("kitsu:0", activity.controller().selectedId)
        existingClick.onClick(selected)
        assertEquals("kitsu:0", shadowOf(activity).nextStartedActivity.data?.pathSegments?.getOrNull(2))
        val restarted = requireCard(grid, 4)
        restarted.requestFocus()
        restarted.performClick()
        assertEquals(AnimeDetailsActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun b3rawIncompleteContinuationRegroupRejectsPresentationEqualPrefixReplacement() {
        val screen = Robolectric.buildActivity(RawIdentityRegroupFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        // Accumulated A, B, D; complete A->B evidence hides B behind representative A.
        awaitEntries(activity, activity::controller, listOf("kitsu:100", "kitsu:400"))
        assertEquals(listOf("kitsu:100", "kitsu:200"),
            activity.controller().membersFor(activity.controller().entries[0]).map { it.id })
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val oldD = requireCard(grid, 1)
        assertTrue(oldD.requestFocus())
        assertEquals("kitsu:400", activity.controller().selectedId)
        val obsoleteClick = requireNotNull(shadowOf(oldD).onClickListener)
        val obsoleteFocus = requireNotNull(oldD.onFocusChangeListener)
        val adapter = grid.adapter as M3uCatalogAdapter
        val generation = adapter.currentBindGeneration
        var refreshes = 0
        val insertions = mutableListOf<Pair<Int, Int>>()
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { refreshes++ }
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                insertions += positionStart to itemCount
            }
        })

        // C arrives with INCOMPLETE evidence. B2 separates A->B->C into raw A, B, D, C.
        activity.appendNextCatalogPage()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!activity.incompleteRelationReturned && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
        }
        assertTrue("C must return an incomplete relation page through the actual client",
            activity.incompleteRelationReturned)
        awaitEntries(activity, activity::controller, listOf("kitsu:100", "kitsu:200", "kitsu:400", "kitsu:300"))
        val b = activity.controller().entries[1]
        val d = activity.controller().entries[2]
        assertEquals(b.name, d.name)
        assertEquals(b.poster, d.poster)
        assertNotEquals(b.id, d.id)
        assertSame(adapter, grid.adapter)
        val currentB = requireCard(grid, 1)
        assertTrue(requireCard(grid, 0).requestFocus())
        assertEquals("kitsu:100", activity.controller().selectedId)

        // Discriminating negative: the previous implementation silently opens B for obsolete D.
        obsoleteClick.onClick(currentB)
        assertNull("Obsolete D callback must not open presentation-equal B after regroup",
            shadowOf(activity).nextStartedActivity)
        assertTrue("A changed raw prefix must force a rebind", adapter.currentBindGeneration > generation)
        assertEquals("A changed raw prefix is not a pure append", 1, refreshes)
        assertTrue(insertions.isEmpty())
        val selectedBeforeObsoleteFocus = activity.controller().selectedId
        val keyBeforeObsoleteFocus = activity.animeSelectedKey()
        obsoleteFocus.onFocusChange(currentB, true)
        assertEquals(selectedBeforeObsoleteFocus, activity.controller().selectedId)
        assertEquals(keyBeforeObsoleteFocus, activity.animeSelectedKey())

        // Force a real focus transition even if RecyclerView retained focus at the old position.
        assertTrue(activity.findViewById<View>(R.id.catalogNavAnime).requestFocus())
        assertTrue(currentB.requestFocus())
        assertTrue(currentB.hasFocus())
        assertEquals("kitsu:200", activity.controller().selectedId)
        assertEquals("kitsu:200", activity.animeSelectedKey()?.substringAfterLast('\u0000'))
        currentB.performClick()
        val bIntent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:200", bIntent.data?.pathSegments?.getOrNull(2))
        assertEquals("anime", bIntent.data?.pathSegments?.getOrNull(1))
        assertEquals(listOf("kitsu:200"),
            activity.controller().membersFor(activity.controller().entries[1]).map { it.id })
        assertNull("Singleton details must not carry grouped-member extras",
            bIntent.extras?.getStringArrayList("anime.members.ids"))

        val currentD = requireCard(grid, 2)
        assertTrue(currentD.requestFocus())
        assertTrue(currentD.hasFocus())
        assertEquals("kitsu:400", activity.controller().selectedId)
        assertEquals("kitsu:400", activity.animeSelectedKey()?.substringAfterLast('\u0000'))
        currentD.performClick()
        val dIntent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:400", dIntent.data?.pathSegments?.getOrNull(2))
        assertEquals(listOf("kitsu:400"),
            activity.controller().membersFor(activity.controller().entries[2]).map { it.id })
        assertNull("Singleton details must not carry grouped-member extras",
            dIntent.extras?.getStringArrayList("anime.members.ids"))
    }

    // COR-06 / B3-R2 — regrouping changes the representative. The displayed card must still focus and
    // open the correct detail, the valid selection must survive, and a callback bound before the
    // change must be REJECTED: an obsolete binding never authorizes navigation for a replacement.
    @Test fun cor06RegroupedRepresentativeKeepsCardClickableAndStaleCallbackCannotOpenWrongRecord() {
        val screen = Robolectric.buildActivity(RegroupFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:50024", "kitsu:9"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        layout(activity)
        val first = requireCard(grid, 0)
        assertEquals("Black Clover 2nd Season", first.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertTrue(first.requestFocus())
        layout(activity)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("kitsu:50024", activity.animeSelectedKey()?.substringAfterLast('\u0000'))
        // The click callback bound while adapter position 0 was kitsu:50024.
        val staleClick = requireNotNull(shadowOf(first).onClickListener)

        activity.appendNextCatalogPage()
        awaitEntries(activity, activity::controller, listOf("kitsu:13209", "kitsu:9"))
        layout(activity)
        // The valid selection is reconciled by membership, not silently discarded.
        assertEquals("kitsu:13209", activity.controller().selectedId)
        assertEquals("kitsu:13209", activity.animeSelectedKey()?.substringAfterLast('\u0000'))
        val regrouped = requireCard(grid, 0)
        assertEquals("Black Clover", regrouped.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertTrue(regrouped.requestFocus())
        layout(activity)
        assertEquals("kitsu:13209", activity.controller().selectedId)

        // B3-R2: the obsolete pre-regroup binding is rejected instead of resolving the replacement.
        staleClick.onClick(regrouped)
        layout(activity)
        assertNull("An obsolete pre-regroup binding must not open the replacement record",
            shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:13209", activity.controller().selectedId)

        // The currently displayed card stays clickable and opens the same logical record.
        regrouped.performClick()
        layout(activity)
        val currentIntent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(AnimeDetailsActivity::class.java.name, currentIntent.component?.className)
        assertEquals("kitsu:13209", currentIntent.data?.pathSegments?.getOrNull(2))
        assertEquals(listOf("kitsu:13209", "kitsu:50024"),
            currentIntent.extras?.getStringArrayList("anime.members.ids"))
    }

    // B3-R1 — a valid current card still opens the expected raw provider detail.
    @Test fun b3r1ValidCurrentCardOpensExpectedDetail() {
        val screen = start(); val activity = openAnime(screen)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val card = requireCard(grid, 1)
        assertEquals("Second kitsu:1", card.findViewById<TextView>(R.id.myListTitle).text.toString())
        card.performClick(); layout(activity)
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(AnimeDetailsActivity::class.java.name, intent.component?.className)
        assertEquals("anime-catalog", intent.data?.host)
        assertEquals("kitsu:1", intent.data?.pathSegments?.getOrNull(2))
        assertEquals("kitsu:1", activity.controller().selectedId)
    }

    // RE-01/02/03 — actual shared Home grid, not a controller-only activation simulation.
    @Test fun reentryInitialAndTwoHomeRoundTripsKeepCurrentCardActiveWithoutReload() {
        val activity = openAnime(start())
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val controller = activity.controller()
        val initial = requireCard(grid, 1)
        assertTrue(initial.requestFocus())
        assertTrue(initial.hasFocus())
        assertTrue(initial.performClick())
        val initialIntent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(AnimeDetailsActivity::class.java.name, initialIntent.component?.className)
        assertEquals("series", initialIntent.data?.pathSegments?.getOrNull(1))
        assertEquals("kitsu:1", initialIntent.data?.pathSegments?.getOrNull(2))
        val requests = activity.catalogRequests.size
        val queryGeneration = controller.generation

        repeat(2) { round ->
            val previousCard = requireCard(grid, 1)
            val previousClick = requireNotNull(shadowOf(previousCard).onClickListener)
            val previousFocus = requireNotNull(previousCard.onFocusChangeListener)
            navigateHomeAndBackToAnime(activity)
            assertSame(controller, activity.controller())
            assertEquals("Category activation must reuse cached catalog data", requests, activity.catalogRequests.size)
            assertEquals(queryGeneration, controller.generation)
            assertEquals("kitsu:1", controller.selectedId)
            val current = requireCard(grid, 1)
            assertEquals("Second kitsu:1", current.findViewById<TextView>(R.id.myListTitle).text.toString())

            // The initial bindings were invalidated when Home replaced the shared adapter.
            previousClick.onClick(current)
            assertNull("Detached adapter click must stay obsolete", shadowOf(activity).nextStartedActivity)
            val selectedBefore = controller.selectedId
            val keyBefore = activity.animeSelectedKey()
            previousFocus.onFocusChange(requireCard(grid, 0), true)
            assertEquals(selectedBefore, controller.selectedId)
            assertEquals(keyBefore, activity.animeSelectedKey())

            assertTrue(current.performClick())
            val intent = shadowOf(activity).nextStartedActivity
            assertNotNull("RE-0${round + 2}: current Anime card must open after Home round trip", intent)
            assertEquals(AnimeDetailsActivity::class.java.name, intent.component?.className)
            assertEquals("series", intent.data?.pathSegments?.getOrNull(1))
            assertEquals("kitsu:1", intent.data?.pathSegments?.getOrNull(2))
            assertNull(shadowOf(activity).nextStartedActivity)
            assertTrue(requireCard(grid, 0).requestFocus())
            assertEquals("Current focus callback must select the displayed record", "kitsu:0", controller.selectedId)
            assertTrue(current.requestFocus())
            assertTrue(current.hasFocus())
            assertEquals("kitsu:1", controller.selectedId)
            // An unchanged Anime render must keep its own adapter and current bindings.
            val adapter = grid.adapter
            val click = shadowOf(current).onClickListener
            val generation = (adapter as M3uCatalogAdapter).currentBindGeneration
            assertTrue(requireCard(grid, 0).requestFocus())
            layout(activity)
            assertSame(adapter, grid.adapter)
            assertEquals(generation, adapter.currentBindGeneration)
            assertSame(click, shadowOf(requireCard(grid, 1)).onClickListener)
            assertTrue(requireCard(grid, 1).requestFocus())
            assertEquals("kitsu:1", controller.selectedId)
        }
    }

    // RE-04 — unrelated query callback stays invalid after category activation changes.
    @Test fun reentryRejectsUnrelatedBindingButCurrentRecordStillOpens() {
        val screen = Robolectric.buildActivity(ReplaceFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:100", "kitsu:200"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val alpha = requireCard(grid, 0)
        val obsoleteClick = requireNotNull(shadowOf(alpha).onClickListener)
        val obsoleteFocus = requireNotNull(alpha.onFocusChangeListener)
        activity.findViewById<View>(R.id.catalogGenreChips).findViewWithTag<View>("genre:2").performClick()
        awaitEntries(activity, activity::controller, listOf("kitsu:300"))
        navigateHomeAndBackToAnime(activity)
        val gamma = requireCard(grid, 0)
        assertEquals("Gamma", gamma.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertTrue(gamma.requestFocus())
        val selectedBefore = activity.controller().selectedId
        val keyBefore = activity.animeSelectedKey()
        obsoleteClick.onClick(gamma)
        obsoleteFocus.onFocusChange(gamma, true)
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(selectedBefore, activity.controller().selectedId)
        assertEquals(keyBefore, activity.animeSelectedKey())
        assertTrue(gamma.performClick())
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(AnimeDetailsActivity::class.java.name, intent.component?.className)
        assertEquals("anime", intent.data?.pathSegments?.getOrNull(1))
        assertEquals("kitsu:300", intent.data?.pathSegments?.getOrNull(2))
        assertEquals("kitsu:300", activity.controller().selectedId)
    }

    // RE-05 — unified members remain the original typed provider records after re-entry.
    @Test fun reentryUnifiedCardPreservesRawIdentityAndGroupProvenance() {
        val screen = Robolectric.buildActivity(RegroupFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:50024", "kitsu:9"))
        activity.appendNextCatalogPage()
        awaitEntries(activity, activity::controller, listOf("kitsu:13209", "kitsu:9"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        assertTrue(requireCard(grid, 0).requestFocus())
        navigateHomeAndBackToAnime(activity)
        val card = requireCard(grid, 0)
        assertEquals("Black Clover", card.findViewById<TextView>(R.id.myListTitle).text.toString())
        assertTrue(card.requestFocus())
        assertTrue(card.hasFocus())
        assertTrue(card.performClick())
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals(AnimeDetailsActivity::class.java.name, intent.component?.className)
        assertEquals("anime", intent.data?.pathSegments?.getOrNull(1))
        assertEquals("kitsu:13209", intent.data?.pathSegments?.getOrNull(2))
        assertEquals("regroup-popular", intent.data?.getQueryParameter("catalogId"))
        assertEquals("anime", intent.data?.getQueryParameter("catalogType"))
        val members = activity.controller().membersFor(activity.controller().entries[0])
        assertEquals(listOf("kitsu:13209", "kitsu:50024"), members.map { it.id })
        assertEquals(members.map { it.id }, intent.extras?.getStringArrayList("anime.members.ids"))
        assertEquals(members.map { it.type }, intent.extras?.getStringArrayList("anime.members.types"))
        assertEquals(listOf("anime", "anime"), members.map { it.type })
        assertEquals("kitsu:13209", activity.controller().selectedId)
        assertFalse(intent.data.toString().contains("anime-group:"))
    }

    // B3-R3 — an unrelated record replaces the captured card at the same position.
    @Test fun b3r3UnrelatedReplacementRejectsObsoleteCallbackAndOpensCurrentCard() {
        val screen = Robolectric.buildActivity(ReplaceFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:100", "kitsu:200"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        layout(activity)
        val first = requireCard(grid, 0)
        assertEquals("Alpha", first.findViewById<TextView>(R.id.myListTitle).text.toString())
        val obsoleteClick = requireNotNull(shadowOf(first).onClickListener)

        // Space is an unrelated catalogue: position 0 becomes kitsu:300.
        val space = activity.findViewById<View>(R.id.catalogGenreChips).findViewWithTag<View>("genre:2")
        assertNotNull(space)
        assertTrue(space.performClick())
        awaitEntries(activity, activity::controller, listOf("kitsu:300"))
        layout(activity)
        val replaced = requireCard(grid, 0)
        assertEquals("Gamma", replaced.findViewById<TextView>(R.id.myListTitle).text.toString())

        obsoleteClick.onClick(replaced)
        layout(activity)
        assertNull("An obsolete binding must not open the record that replaced it",
            shadowOf(activity).nextStartedActivity)

        replaced.performClick(); layout(activity)
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:300", intent.data?.pathSegments?.getOrNull(2))
    }

    // B3-R4 — a removed card's binding must not open the record that now occupies its position.
    @Test fun b3r4RemovedCardBindingCannotOpenOccupyingRecord() {
        val screen = Robolectric.buildActivity(ReplaceFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:100", "kitsu:200"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        layout(activity)
        val second = requireCard(grid, 1)
        assertEquals("Beta", second.findViewById<TextView>(R.id.myListTitle).text.toString())
        val removedClick = requireNotNull(shadowOf(second).onClickListener)

        // The Space catalogue is shorter, so position 1 no longer exists.
        val space = activity.findViewById<View>(R.id.catalogGenreChips).findViewWithTag<View>("genre:2")
        assertNotNull(space)
        assertTrue(space.performClick())
        awaitEntries(activity, activity::controller, listOf("kitsu:300"))
        layout(activity)
        assertEquals(1, grid.adapter?.itemCount)
        val occupying = requireCard(grid, 0)
        assertEquals("Gamma", occupying.findViewById<TextView>(R.id.myListTitle).text.toString())

        removedClick.onClick(occupying)
        layout(activity)
        assertNull("A binding for a removed card must not open the occupying record",
            shadowOf(activity).nextStartedActivity)

        occupying.performClick(); layout(activity)
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:300", intent.data?.pathSegments?.getOrNull(2))
    }

    // B3-R5 — a stale query generation must not open a detail or alter the selection.
    @Test fun b3r5StaleQueryGenerationCannotOpenDetailOrChangeSelection() {
        val screen = Robolectric.buildActivity(ReplaceFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:100", "kitsu:200"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        layout(activity)
        val first = requireCard(grid, 0)
        assertTrue(first.requestFocus())
        layout(activity)
        assertEquals("kitsu:100", activity.controller().selectedId)
        val obsoleteClick = requireNotNull(shadowOf(first).onClickListener)

        activity.controller().submit("gamma")
        awaitEntries(activity, activity::controller, listOf("kitsu:100", "kitsu:200"))
        layout(activity)
        assertEquals("gamma", activity.controller().appliedSearch)
        val current = requireCard(grid, 0)

        obsoleteClick.onClick(current)
        layout(activity)
        assertNull("A stale query generation must not open a detail",
            shadowOf(activity).nextStartedActivity)
        assertEquals("A stale query generation must not alter the selection",
            "kitsu:100", activity.controller().selectedId)
    }

    // B3-R6 — valid navigation keeps the raw provider identity and member-list provenance.
    @Test fun b3r6ValidNavigationCarriesRawProviderIdentityAndMemberProvenance() {
        val screen = Robolectric.buildActivity(RegroupFixture::class.java).setup().visible()
        screens += screen
        val activity = screen.get()
        openAnimeSection(activity)
        awaitEntries(activity, activity::controller, listOf("kitsu:50024", "kitsu:9"))
        activity.appendNextCatalogPage()
        awaitEntries(activity, activity::controller, listOf("kitsu:13209", "kitsu:9"))
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        layout(activity)
        val card = requireCard(grid, 0)
        assertEquals("Black Clover", card.findViewById<TextView>(R.id.myListTitle).text.toString())
        card.performClick(); layout(activity)
        val intent = requireNotNull(shadowOf(activity).nextStartedActivity)
        assertEquals("kitsu:13209", intent.data?.pathSegments?.getOrNull(2))
        assertEquals("anime", intent.data?.pathSegments?.getOrNull(1))
        assertEquals(listOf("kitsu:13209", "kitsu:50024"),
            intent.extras?.getStringArrayList("anime.members.ids"))
        assertEquals(listOf("anime", "anime"),
            intent.extras?.getStringArrayList("anime.members.types"))
        assertEquals("kitsu:13209", activity.controller().selectedId)
        // No presentation identifier reaches playback resolution.
        assertFalse(intent.data.toString().contains("anime-group:"))
        assertNotEquals("anime-group:", intent.data?.pathSegments?.getOrNull(2)?.take(12))
    }

    @Test fun noCompatibleProviderLeavesCategoryUsableAndShowsRequiredEmptyCopy() {
        MainAnimeFixture.disabled = true
        val screen = start(); val activity = screen.get()
        activity.findViewById<View>(R.id.catalogNavAnime).performClick()
        layout(activity)
        assertEquals(activity.getString(R.string.anime_provider_required),
            activity.findViewById<TextView>(R.id.catalogEmpty).text.toString())
        assertTrue(activity.findViewById<View>(R.id.catalogEmpty).isShown)
        assertFalse(activity.findViewById<RecyclerView>(R.id.catalogAnimeRail).isShown)
        assertTrue(activity.findViewById<View>(R.id.catalogNavAnime).isEnabled)
        assertTrue(activity.catalogRequests.isEmpty())
    }

    @Test fun detailBackRestoresSameOpaqueCardAndNormalPageContents() {
        val screen = start(); val activity = openAnime(screen)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val child = requireCard(grid, 1)
        assertTrue(child.requestFocus())
        child.performClick(); layout(activity)
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(AnimeDetailsActivity::class.java.name, intent.component?.className)
        assertEquals("anime-catalog", intent.data?.host)
        assertEquals("kitsu:1", intent.data?.pathSegments?.getOrNull(2))
        screen.pause().stop().restart().start().resume().visible()
        awaitCount(activity, 4)
        val returned = requireCard(grid, 1)
        assertTrue("Actual card focus must return to selected second item", returned.hasFocus())
        assertEquals("Second kitsu:1", returned.findViewById<TextView>(R.id.myListTitle).text.toString())
    }

    @Test fun scrolledCardBackRestoresBothSameCardAndViewport() {
        MainAnimeFixture.uniqueForBudget = true
        val screen = start(); val activity = openAnime(screen)
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        for (required in listOf(8, 12, 16)) {
            assertTrue(activity.findViewById<View>(R.id.catalogMore).performClick())
            awaitCount(activity, required)
        }
        requireCard(grid, 13).requestFocus()
        layout(activity)
        val before = requireCard(grid, 13)
        val oldTop = before.top
        assertTrue(before.hasFocus())
        before.performClick()
        layout(activity)
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(AnimeDetailsActivity::class.java.name, intent.component?.className)
        screen.pause().stop().restart().start().resume().visible()
        awaitCount(activity, 16)
        val returned = requireCard(grid, 13)
        assertTrue(returned.hasFocus())
        assertTrue("Scrolled viewport should remain at the selected card, not jump to the first page", returned.top == oldTop)
        assertTrue(grid.adapter?.itemCount!! >= 16)
    }

    @Test fun disablingProviderRemovesItsContributionsWithoutNewRequests() {
        val screen = start(); val activity = openAnime(screen)
        val previous = activity.catalogRequests.size
        MainAnimeFixture.disabled = true
        screen.pause().stop().restart().start().resume().visible()
        layout(activity)
        assertEquals(previous, activity.catalogRequests.size)
        assertFalse(activity.findViewById<View>(R.id.catalogAnimeRail).isShown)
        assertEquals(activity.getString(R.string.anime_provider_required),
            activity.findViewById<TextView>(R.id.catalogEmpty).text.toString())
    }

    @Test fun sharedControllerRecreationRestorationNeverExceedsFourPageRequests() {
        val screen = start(); val activity = screen.get()
        val saved = Bundle().apply {
            putString("catalog.anime.base", MainAnimeFixture.BASE)
            putString("selectedId", "kitsu:missing")
            putString("catalogId", "fixture-popular")
            putString("catalogType", "anime")
            putString("appliedGenre", "Action")
        }
        MainAnimeFixture.uniqueForBudget = true
        val parentState = Bundle().apply { putBundle("catalog.anime", saved) }
        val controller = activity.controllerForBudget(parentState)
        controller.start()
        val deadline = System.nanoTime() + 4_000_000_000L
        while (activity.catalogRequests.size < 4 && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
        }
        assertEquals(4, activity.catalogRequests.size)
        assertNull(controller.selectedEntry)
        assertTrue(controller.hasNext)
    }

    private fun start(): ActivityController<MainAnimeFixture> {
        val controller = Robolectric.buildActivity(MainAnimeFixture::class.java).setup().visible()
        screens += controller
        keyboard(controller.get())
        return controller
    }

    private fun openAnimeExpectError(screen: ActivityController<MainAnimeFixture>): MainAnimeFixture {
        val activity = screen.get()
        activity.findViewById<View>(R.id.catalogNavAnime).performClick()
        val retry = activity.findViewById<View>(R.id.catalogSectionRetry)
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!retry.isShown && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
        }
        assertTrue(retry.isShown)
        return activity
    }

    private fun openAnime(screen: ActivityController<MainAnimeFixture>): MainAnimeFixture {
        val activity = screen.get()
        activity.findViewById<View>(R.id.catalogNavAnime).requestFocus()
        activity.findViewById<View>(R.id.catalogNavAnime).performClick()
        awaitItems(activity, 4)
        return activity
    }

    private fun awaitItems(activity: MainAnimeFixture, count: Int) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount != count &&
            System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount != count) {
                activity.findViewById<View>(R.id.catalogNavAnime).performClick()
            }
            viewThreadWait()
        }
        layout(activity)
        assertEquals(count, activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount)
    }

    private fun awaitCount(activity: MainAnimeFixture, count: Int) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount != count &&
            System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
        }
        layout(activity)
        assertEquals(count, activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount)
    }

    private fun awaitMinimumCount(activity: MainAnimeFixture, count: Int) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while ((activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount ?: 0) < count &&
            System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
        }
        layout(activity)
        assertTrue("Pending focus must have the real required entries, not an unavailable future index",
            (activity.findViewById<RecyclerView>(R.id.catalogGrid).adapter?.itemCount ?: 0) >= count)
    }

    private fun openAnimeSection(activity: LocalCatalogHomeFixture) {
        keyboard(activity)
        activity.findViewById<View>(R.id.catalogNavAnime).requestFocus()
        activity.findViewById<View>(R.id.catalogNavAnime).performClick()
    }

    private fun navigateHomeAndBackToAnime(activity: LocalCatalogHomeFixture) {
        val grid = activity.findViewById<RecyclerView>(R.id.catalogGrid)
        val animeAdapter = grid.adapter
        val home = activity.findViewById<View>(R.id.catalogNavHome)
        assertTrue(home.requestFocus())
        assertTrue(home.performClick())
        layout(activity)
        assertEquals(CatalogSection.HOME, activity.activeSectionName())
        assertTrue(activity.findViewById<View>(R.id.catalogHomeScroll).isShown)
        assertFalse(grid.isShown)
        assertTrue("Home replaces the shared grid with its own same-class adapter",
            grid.adapter is M3uCatalogAdapter && grid.adapter !== animeAdapter)
        val anime = activity.findViewById<View>(R.id.catalogNavAnime)
        assertTrue(anime.requestFocus())
        assertTrue(anime.performClick())
        layout(activity)
        assertEquals(CatalogSection.ANIME, activity.activeSectionName())
        assertTrue(anime.isSelected)
        assertEquals("Anime", activity.findViewById<TextView>(R.id.catalogHeading).text.toString())
        assertTrue(grid.isShown)
    }

    private fun awaitEntries(
        activity: LocalCatalogHomeFixture,
        controller: () -> AnimeCatalogController,
        ids: List<String>,
    ) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (controller().entries.map { it.id } != ids && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (controller().entries.isEmpty()) {
                activity.findViewById<View>(R.id.catalogNavAnime).performClick()
            }
            viewThreadWait()
        }
        layout(activity)
        assertEquals("catalog=${controller().catalog?.id} failed=${controller().failed}",
            ids, controller().entries.map { it.id })
    }

    private fun requireCard(grid: RecyclerView, index: Int): View {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (System.nanoTime() < deadline) {
            grid.scrollToPosition(index); layout(grid)
            grid.findViewHolderForAdapterPosition(index)?.let { return it.itemView }
            shadowOf(Looper.getMainLooper()).idle()
            viewThreadWait()
        }
        error("No real attached grid child at $index; count=${grid.adapter?.itemCount}, " +
            "children=${grid.childCount}, first=${(grid.layoutManager as GridLayoutManager).findFirstVisibleItemPosition()}, " +
            "last=${(grid.layoutManager as GridLayoutManager).findLastVisibleItemPosition()}")
    }

    private fun withRequests(activity: MainAnimeFixture, fragment: String): Boolean =
        activity.catalogPaths.any { it.contains(fragment) }

    private fun keyboard(activity: Activity) {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        layout(activity)
    }

    private fun key(activity: Activity, code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        layout(activity)
    }

    private fun layout(view: View) {
        val activity = if (view is Activity) view else view.context as Activity
        layout(activity)
    }

    companion object {
        private fun layout(activity: Activity) {
            val decor = activity.window.decorView
            val width = activity.resources.configuration.screenWidthDp
            val height = activity.resources.configuration.screenHeightDp
            repeat(3) {
                decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                decor.layout(0, 0, width, height)
                shadowOf(Looper.getMainLooper()).idle()
            }
        }

        @JvmStatic fun viewThreadWait() = Thread.sleep(12)
    }

    class MainAnimeFixture : LocalCatalogHomeFixture() {
        val catalogPaths = mutableListOf<String>()
        val catalogRequests: List<String> get() = catalogPaths.filter { it.startsWith("/catalog/") }
        private lateinit var sharedController: AnimeCatalogController
        override fun newAnimeController(saved: Bundle?): AnimeCatalogController =
            super.newAnimeController(saved).also { sharedController = it }
        fun controller(): AnimeCatalogController = sharedController
        fun controllerForBudget(saved: Bundle): AnimeCatalogController = newAnimeController(saved)
        fun appendNextCatalogPage() = sharedController.loadNextPage()
        override fun enabledAnimeBases(): List<String> =
            if (disabled) emptyList() else listOf(BASE)
        override fun createAnimeClient(): StremioClient = StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
            val path = url.path
            catalogPaths += path
            if (path == "/manifest.json") {
                Client(url, MANIFEST)
            } else if (path.startsWith("/catalog/") && failNextCatalog) {
                Client(url, null, 503)
            } else if (path.startsWith("/catalog/")) {
                val skip = path.substringAfter("skip=", "0").substringBefore("&").substringBefore(".json").toInt()
                val count = if (uniqueForBudget) 4 else when (skip) { 0 -> 4; 4 -> 2; else -> 0 }
                val ids = (0 until count).map { "kitsu:${skip + it}" }
                Client(url, page(ids))
            } else Client(url, null, 404)
        }
        override suspend fun loadAnimeCatalogThumbnail(url: String): Bitmap? = null

        companion object {
            const val BASE = "https://anime.fixture.test"
            var disabled = false
            var uniqueForBudget = false
            var failNextCatalog = false
            private const val MANIFEST = """{"id":"Kitsu","name":"Kitsu","version":"1",
                "resources":["catalog"],"types":["anime"],"idPrefixes":["kitsu"],
                "catalogs":[{"id":"fixture-popular","name":"Most Popular","type":"anime",
                  "extra":[{"name":"genre","options":["Action","Space"]},{"name":"skip"}]}]}"""
            private fun page(ids: List<String>): String {
                val rows = org.json.JSONArray()
                ids.forEach { id ->
                    rows.put(org.json.JSONObject().apply {
                        put("id", id)
                        put("type", "series")
                        put("name", "Second $id")
                        put("releaseInfo", "2019")
                        put("poster", "https://images.fixture.test/poster.png")
                    })
                }
                return org.json.JSONObject().put("metas", rows).toString()
            }
        }
    }

    /**
     * Two visible records first, then a later page adds kitsu:13209 and enrichment regroups it with
     * kitsu:50024. The representative changes from 50024 to 13209 without any new user action.
     */
    open class RegroupFixture : LocalCatalogHomeFixture() {
        protected open val supportExpansion = false
        protected open val multiHop = false
        val allowMeta = java.util.concurrent.CountDownLatch(1)
        val paths = java.util.Collections.synchronizedList(mutableListOf<String>())
        private lateinit var sharedController: AnimeCatalogController
        override fun newAnimeController(saved: Bundle?): AnimeCatalogController =
            super.newAnimeController(saved).also { sharedController = it }
        fun controller(): AnimeCatalogController = sharedController
        fun appendNextCatalogPage() = sharedController.loadNextPage()
        override fun enabledAnimeBases(): List<String> = listOf(BASE)
        override fun createAnimeClient(): StremioClient = StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
            val path = url.path
            paths += path
            val body = when {
                path == "/manifest.json" -> if (supportExpansion) EXPANSION_MANIFEST else MANIFEST
                multiHop && path.startsWith("/meta/") -> AnimeUnifiedCatalogTest.memberMeta(
                    java.net.URLDecoder.decode(path.substringAfterLast('/').removeSuffix(".json"), "UTF-8")
                        .removePrefix("kitsu:").toInt())
                supportExpansion && path.startsWith("/meta/") -> AnimeUnifiedCatalogTest.ROOT_META
                multiHop && path.contains("media-relationships") -> AnimeUnifiedCatalogTest.chain(101..104)[
                    path.substringAfter("/anime/").substringBefore('/')
                ] ?: """{"data":[]}"""
                path.contains("media-relationships") ->
                    if (path.contains("/50024/")) RELATIONS else """{"data":[]}"""
                path.startsWith("/catalog/") -> {
                    val skip = path.substringAfter("skip=", "0").substringBefore("&").substringBefore(".json").toInt()
                    when (skip) {
                        0 -> if (multiHop) AnimeUnifiedCatalogTest.memberPage(listOf(102, 9)) else PAGE_ONE
                        2 -> PAGE_TWO
                        else -> """{"metas":[]}"""
                    }
                }
                else -> null
            }
            Client(url, body, readGate = if (supportExpansion && path.startsWith("/meta/") &&
                (!multiHop || path.endsWith("kitsu%3A104.json"))) allowMeta else null)
        }
        override suspend fun loadAnimeCatalogThumbnail(url: String): Bitmap? = null

        companion object {
            const val BASE = "https://regroup.fixture.test"
            private const val MANIFEST = """{"id":"Regroup","name":"Regroup","version":"1",
                "resources":["catalog"],"types":["anime"],"idPrefixes":["kitsu"],
                "catalogs":[{"id":"regroup-popular","name":"Most Popular","type":"anime",
                  "extra":[{"name":"genre","options":["Action"]},{"name":"skip"}]}]}"""
            val EXPANSION_MANIFEST = MANIFEST.replace("""["catalog"]""", """["catalog","meta"]""")
            private const val PAGE_ONE = """{"metas":[
                {"id":"kitsu:50024","type":"anime","name":"Black Clover 2nd Season","year":"2026","animeType":"TV"},
                {"id":"kitsu:9","type":"anime","name":"Unrelated","year":"2020","animeType":"TV"}]}"""
            private const val PAGE_TWO = """{"metas":[
                {"id":"kitsu:13209","type":"anime","name":"Black Clover","year":"2017","animeType":"TV"}]}"""
            private const val RELATIONS = """{"data":[
                {"attributes":{"role":"prequel"},"relationships":{"destination":{"data":{"id":"13209","type":"anime"}}}}
                ],"included":[
                {"id":"13209","type":"anime","attributes":{"canonicalTitle":"Black Clover","subtype":"TV"}}]}"""
        }
    }

    class ExpansionHomeFixture : RegroupFixture() {
        override val supportExpansion = true
    }

    class MultiHopHomeFixture : RegroupFixture() {
        override val supportExpansion = true
        override val multiHop = true
    }

    class MultiHopDetailsFixture : AnimeDetailsActivity() {
        val paths = mutableListOf<String>()
        override fun installedAddons() = listOf(StremioAddon(
            RegroupFixture.BASE, "Regroup", "Regroup", "1", listOf("anime"),
            listOf("catalog", "meta"), listOf("kitsu"),
        ))
        override fun createClient() = StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
            paths += url.path
            Client(url, if (url.path == "/manifest.json") RegroupFixture.EXPANSION_MANIFEST
                else AnimeUnifiedCatalogTest.memberMeta(
                    java.net.URLDecoder.decode(url.path.substringAfterLast('/').removeSuffix(".json"), "UTF-8")
                        .removePrefix("kitsu:").toInt()))
        }
    }

    class ExpansionDetailsFixture : AnimeDetailsActivity() {
        val paths = mutableListOf<String>()
        override fun installedAddons() = listOf(StremioAddon(
            RegroupFixture.BASE, "Regroup", "Regroup", "1", listOf("anime"),
            listOf("catalog", "meta"), listOf("kitsu"),
        ))
        override fun createClient() = StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
            paths += url.path
            Client(url, if (url.path == "/manifest.json") RegroupFixture.EXPANSION_MANIFEST
                else AnimeUnifiedCatalogTest.ROOT_META.replace("kitsu:13209",
                    java.net.URLDecoder.decode(url.path.substringAfterLast('/').removeSuffix(".json"), "UTF-8")))
        }
    }

    /**
     * Two unrelated catalogues selected by genre. Switching genre replaces the record at a position
     * with a different logical record, and the Space catalogue is shorter so a position disappears.
     */
    class ReplaceFixture : LocalCatalogHomeFixture() {
        private lateinit var sharedController: AnimeCatalogController
        override fun newAnimeController(saved: Bundle?): AnimeCatalogController =
            super.newAnimeController(saved).also { sharedController = it }
        fun controller(): AnimeCatalogController = sharedController
        override fun enabledAnimeBases(): List<String> = listOf(BASE)
        override fun createAnimeClient(): StremioClient = StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
            val path = url.path
            val body = when {
                path == "/manifest.json" -> MANIFEST
                path.startsWith("/catalog/") -> if (path.contains("genre=Space")) SPACE else ACTION
                else -> null
            }
            Client(url, body)
        }
        override suspend fun loadAnimeCatalogThumbnail(url: String): Bitmap? = null

        companion object {
            const val BASE = "https://replace.fixture.test"
            private const val MANIFEST = """{"id":"Replace","name":"Replace","version":"1",
                "resources":["catalog"],"types":["anime"],"idPrefixes":["kitsu"],
                "catalogs":[{"id":"replace-popular","name":"Most Popular","type":"anime",
                  "extra":[{"name":"search"},{"name":"genre","options":["Action","Space"]},{"name":"skip"}]}]}"""
            private const val ACTION = """{"metas":[
                {"id":"kitsu:100","type":"anime","name":"Alpha","year":"2020","animeType":"TV"},
                {"id":"kitsu:200","type":"anime","name":"Beta","year":"2021","animeType":"TV"}]}"""
            private const val SPACE = """{"metas":[
                {"id":"kitsu:300","type":"anime","name":"Gamma","year":"2022","animeType":"TV"}]}"""
        }
    }

    /** Synthetic A->B->C continuation; D shares B's presentation, never its raw identity. */
    class RawIdentityRegroupFixture : LocalCatalogHomeFixture() {
        private lateinit var sharedController: AnimeCatalogController
        @Volatile var incompleteRelationReturned = false
            private set
        override fun newAnimeController(saved: Bundle?): AnimeCatalogController =
            super.newAnimeController(saved).also { sharedController = it }
        fun controller(): AnimeCatalogController = sharedController
        fun appendNextCatalogPage() = sharedController.loadNextPage()
        override fun enabledAnimeBases(): List<String> = listOf("https://raw-identity.fixture.test")
        override fun createAnimeClient(): StremioClient = StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
            val path = url.path
            val body = when {
                path == "/manifest.json" -> MANIFEST
                path.contains("media-relationships") -> when {
                    path.contains("/100/") -> continuation("200")
                    path.contains("/200/") -> continuation("300")
                    path.contains("/300/") -> {
                        incompleteRelationReturned = true
                        """{"data":[],"links":{"next":"https://kitsu.io/api/edge/next"}}"""
                    }
                    else -> """{"data":[]}"""
                }
                path.startsWith("/catalog/") -> when (
                    path.substringAfter("skip=", "0").substringBefore("&").substringBefore(".json").toInt()
                ) {
                    0 -> """{"metas":[${record("100", "Opening Arc", "2020")},
                        ${record("200", "Continuation Arc", "2021")},${record("400", "Continuation Arc", "2021")}]}"""
                    3 -> """{"metas":[${record("300", "Final Arc", "2022")}]}"""
                    else -> """{"metas":[]}"""
                }
                else -> null
            }
            Client(url, body)
        }
        override suspend fun loadAnimeCatalogThumbnail(url: String): Bitmap? = null

        companion object {
            private const val MANIFEST = """{"id":"RawIdentity","name":"RawIdentity","version":"1",
                "resources":["catalog"],"types":["anime"],"idPrefixes":["kitsu"],
                "catalogs":[{"id":"raw-popular","name":"Most Popular","type":"anime",
                  "extra":[{"name":"genre","options":["Action"]},{"name":"skip"}]}]}"""
            private fun record(id: String, name: String, year: String) =
                """{"id":"kitsu:$id","type":"anime","name":"$name","year":"$year","animeType":"TV",
                    "poster":"https://images.fixture.test/shared-poster.png"}"""
            private fun continuation(destination: String) = """{"data":[
                {"attributes":{"role":"sequel"},"relationships":{"destination":{"data":{"id":"$destination","type":"anime"}}}}
                ],"included":[{"id":"$destination","type":"anime",
                "attributes":{"canonicalTitle":"Continuation Arc","subtype":"TV"}}]}"""
        }
    }

    private class Client(
        url: URL, private val response: String?, private val status: Int = 200,
        private val readGate: java.util.concurrent.CountDownLatch? = null,
    ) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() { readGate?.countDown() }
        override fun usingProxy() = false
        override fun setRequestProperty(key: String?, value: String?) = Unit
        override fun getResponseCode() = status
        override fun getInputStream(): ByteArrayInputStream {
            readGate?.await(4, java.util.concurrent.TimeUnit.SECONDS)
            return ByteArrayInputStream((response ?: "{}").toByteArray())
        }
    }
}

private object InstrumentationRegistryForTests {
    fun setTvMode() = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
}
