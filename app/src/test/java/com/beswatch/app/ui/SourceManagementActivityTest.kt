package com.beswatch.app.ui

import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import com.beswatch.app.ui.catalog.SourceSearchActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class SourceManagementActivityTest {
    @Before fun reset() {
        val app = RuntimeEnvironment.getApplication()
        listOf("source_registry", "archive_source", "submitted_url_history").forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        ManagerFixture.pending = null; ManagerFixture.count = 5; ManagerFixture.starts.clear(); ManagerFixture.failWrites = false; ManagerFixture.failAnalysis = false
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
    }
    private val context get() = RuntimeEnvironment.getApplication()
    private fun source(index: Int = 0) = HomeSources.fromUrl("https://example.org/$index.m3u?private=secret")!!
    private fun archive() = HomeSources.fromUrl(ArchiveSource.CANONICAL_URL)!!
    private fun screen() = Robolectric.buildActivity(ManagerFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun layout(a: ManagerFixture) { repeat(4) {
        a.window.decorView.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
        a.window.decorView.layout(0,0,360,800); shadowOf(Looper.getMainLooper()).idle()
    } }
    private fun layoutDialog(dialog: Dialog?) {
        if (dialog == null || !dialog.isShowing) return
        val decor = dialog.window!!.decorView
        repeat(3) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, 360, 800); shadowOf(Looper.getMainLooper()).idle()
        }
    }
    private fun dialogField(a: ManagerFixture, name: String) = ReflectionHelpers.getField<Dialog>(a, name)
    private fun addDialog(a: ManagerFixture) = requireNotNull(dialogField(a, "addDialog")) { "add dialog is not showing" }
    private fun menuDialog(a: ManagerFixture) = requireNotNull(dialogField(a, "menuDialog")) { "menu dialog is not showing" }
    private fun detailsDialog(a: ManagerFixture) = requireNotNull(dialogField(a, "detailsDialog")) { "details dialog is not showing" }
    private fun status(a: ManagerFixture) = a.findViewById<TextView>(R.id.sourceRegistryStatus).text.toString()
    private fun addStatus(a: ManagerFixture) = addDialog(a).findViewById<TextView>(R.id.sourceAddStatus).text.toString()
    private fun text(dialog: Dialog, id: Int) = dialog.findViewById<TextView>(id).text.toString()
    private fun list(a: ManagerFixture) = a.findViewById<RecyclerView>(R.id.sourceRegistryList)
    private fun card(a: ManagerFixture, index: Int): View = requireNotNull(list(a).findViewHolderForAdapterPosition(index)) { "card $index is not laid out" }.itemView
    private fun action(a: ManagerFixture, index: Int, id: Int) = card(a, index).findViewById<View>(id)
    private fun click(a: ManagerFixture, id: Int) { a.findViewById<View>(id).performClick(); layout(a) }
    private fun clickDialog(a: ManagerFixture, dialog: Dialog, id: Int) { dialog.findViewById<View>(id).performClick(); layout(a) }
    private fun openAdd(a: ManagerFixture): Dialog { click(a, R.id.sourceRegistryAdd); val dialog = addDialog(a); layoutDialog(dialog); return dialog }
    private fun typeUrl(a: ManagerFixture, url: String) { addDialog(a).findViewById<EditText>(R.id.sourceAddUrl).setText(url); layout(a) }
    private fun analyzeDraft(a: ManagerFixture, url: String = source().url) {
        if (dialogField(a, "addDialog") == null) openAdd(a)
        typeUrl(a, url); clickDialog(a, addDialog(a), R.id.sourceAddAnalyze)
    }
    private fun openMenu(a: ManagerFixture, index: Int): Dialog {
        action(a, index, R.id.sourceMore).performClick(); layout(a)
        val dialog = menuDialog(a); layoutDialog(dialog); return dialog
    }
    @Test fun sourceSearchEntryOpensTheExistingSourceSearchScreen() {
        val controller = screen(); val a = controller.get()
        click(a, R.id.sourceRegistrySearch)
        val started = shadowOf(a).nextStartedActivity
        assertEquals(SourceSearchActivity::class.java.name, started.component?.className)
        controller.pause().stop().destroy()
    }

    @Test fun dpadUpFromFiltersReachesTheSourceSearchEntry() {
        val controller = screen(); val a = controller.get()
        val search = a.findViewById<Button>(R.id.sourceRegistrySearch)
        val filter = a.findViewById<Button>(R.id.sourceFilterAll)
        filter.requestFocus()
        assertTrue(a.dispatchKeyEvent(android.view.KeyEvent(
            android.view.KeyEvent.ACTION_DOWN,
            android.view.KeyEvent.KEYCODE_DPAD_UP,
        )))
        assertTrue(a.dispatchKeyEvent(android.view.KeyEvent(
            android.view.KeyEvent.ACTION_UP,
            android.view.KeyEvent.KEYCODE_DPAD_UP,
        )))
        assertTrue("Source search must be reachable from the filter row with D-pad", search.hasFocus())
        search.performClick()
        assertEquals(SourceSearchActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        controller.pause().stop().destroy()
    }

    @Test fun webCardShowsWebCapabilityAndDisablesCatalogueAction() {
        val web = HomeSources.fromUrl("https://example.org/film-site")!!
        SourceRegistryStore(context).confirmWeb(web).getOrThrow()
        val controller = screen(); val a = controller.get()
        val card = card(a, 0)
        assertEquals("Web Sitesi", card.findViewById<TextView>(R.id.sourceTitle).text.toString())
        assertEquals("WEB", card.findViewById<TextView>(R.id.sourceBadge).text.toString())
        assertEquals("example.org", card.findViewById<TextView>(R.id.sourceHost).text.toString())
        assertTrue(card.findViewById<TextView>(R.id.sourceStatus).text.toString().contains("otomatik arama desteklenmiyor"))
        assertTrue(card.findViewById<TextView>(R.id.sourceStatus).text.toString().contains("Oynatma doğrulanmadı"))
        assertFalse(card.findViewById<View>(R.id.sourceOpen).isEnabled)
        controller.pause().stop().destroy()
    }

    @Test fun supportedAnalysisRequiresExplicitConfirmAndCaptionsSampleWithoutSecretsOrPlayback() {
        val controller = screen(); val a=controller.get(); analyzeDraft(a)
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        assertEquals(View.VISIBLE, addDialog(a).findViewById<View>(R.id.sourceAddConfirm).visibility)
        val message = addStatus(a)
        assertTrue(message.contains("ilk sayfa")); assertTrue(message.contains("5")); assertFalse(message.contains("private")); assertFalse(message.contains("secret"))
        assertNull(shadowOf(a).nextStartedActivity)
        val dialog = addDialog(a)
        clickDialog(a, dialog, R.id.sourceAddConfirm); clickDialog(a, dialog, R.id.sourceAddConfirm)
        val stored=SourceRegistryStore(a).read().single(); assertEquals(source().url,stored.source.url); assertEquals(5, stored.count)
        assertEquals(1, SourceRegistryStore(a).read().size)
        assertNull(dialogField(a, "addDialog"))
        controller.pause().stop().destroy()
    }
    @Test fun cancelAndEditingInvalidateAnalyzedDraftAndWebAddressesSaveWithoutAnalysis() {
        val controller=screen(); val a=controller.get(); analyzeDraft(a)
        val dialog = addDialog(a)
        typeUrl(a, "https://example.org/different.m3u")
        assertEquals(View.GONE, dialog.findViewById<View>(R.id.sourceAddConfirm).visibility)
        assertEquals("", addStatus(a))
        clickDialog(a, dialog, R.id.sourceAddConfirm); assertTrue(SourceRegistryStore(a).read().isEmpty())
        typeUrl(a, source().url); clickDialog(a, dialog, R.id.sourceAddAnalyze)
        clickDialog(a, dialog, R.id.sourceAddCancel)
        assertNull(dialogField(a, "addDialog"))
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        openAdd(a); typeUrl(a, "https://example.org/movie.html"); clickDialog(a, addDialog(a), R.id.sourceAddAnalyze)
        assertEquals(2,ManagerFixture.starts.size)
        assertEquals(View.VISIBLE, addDialog(a).findViewById<View>(R.id.sourceAddConfirm).visibility)
        assertEquals(a.getString(R.string.source_management_add_web_ready), addStatus(a))
        clickDialog(a, addDialog(a), R.id.sourceAddConfirm)
        val saved = SourceRegistryStore(a).read().single()
        assertEquals(HomeProvider.WEB, saved.source.provider)
        assertNull(saved.count)
        assertEquals(WebAutoSearch.UNSUPPORTED, saved.web?.autoSearch)
        controller.pause().stop().destroy()
    }
    @Test fun staleCompletionAfterEditStopOrReadFailureCannotPublishConfirmOrSave() {
        val pending=CompletableDeferred<Int>(); ManagerFixture.pending=pending
        val controller=screen(); val a=controller.get(); analyzeDraft(a)
        controller.pause().stop()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(dialogField(a, "addDialog"))
        context.getSharedPreferences("source_registry",Context.MODE_PRIVATE).edit().putString(SourceRegistryStore.DOCUMENT,"{broken").commit()
        controller.restart().start().resume().visible(); layout(a)
        pending.complete(9); layout(a)
        assertNull(dialogField(a, "addDialog"))
        assertEquals(a.getString(R.string.registry_read_error),status(a))
        assertEquals("{broken",context.getSharedPreferences("source_registry",Context.MODE_PRIVATE).getString(SourceRegistryStore.DOCUMENT,null))
        assertNull(shadowOf(a).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun writeFailureKeepsConfirmAvailableAndDoesNotCreateEntry() {
        val controller=screen(); val a=controller.get(); analyzeDraft(a)
        ManagerFixture.failWrites=true
        val dialog = addDialog(a)
        clickDialog(a, dialog, R.id.sourceAddConfirm)
        assertEquals(a.getString(R.string.registry_write_error), addStatus(a))
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        assertEquals(View.VISIBLE, dialog.findViewById<View>(R.id.sourceAddConfirm).visibility)
        ManagerFixture.failWrites=false; clickDialog(a, dialog, R.id.sourceAddConfirm)
        assertEquals(1,SourceRegistryStore(a).read().size)
        controller.pause().stop().destroy()
    }
    @Test fun stoppedAnalysisShowsInterruptedStatusAndLateCompletionCannotRestoreConfirm() {
        val pending=CompletableDeferred<Int>(); ManagerFixture.pending=pending
        val controller=screen(); val a=controller.get(); analyzeDraft(a)
        controller.pause().stop().restart().start().resume().visible(); layout(a)
        assertEquals(a.getString(R.string.registry_interrupted),status(a))
        pending.complete(7); layout(a)
        assertEquals(a.getString(R.string.registry_interrupted),status(a))
        assertNull(dialogField(a, "addDialog"))
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        controller.pause().stop().destroy()
    }
    @Test fun toggleAndRefreshOnlyChosenSourcePreserveCardFocusAndDisabledRecord() {
        val registry=SourceRegistryStore(context); registry.confirm(source(0),2).getOrThrow(); registry.confirm(source(1),3).getOrThrow()
        val controller=screen(); val a=controller.get()
        assertTrue(action(a,0,R.id.sourceMore).requestFocus())
        val toggleMenu = openMenu(a, 0)
        assertEquals(a.getString(R.string.source_management_menu_disable), toggleMenu.findViewById<Button>(R.id.sourceMenuToggle).text.toString())
        clickDialog(a, toggleMenu, R.id.sourceMenuToggle); layout(a)
        assertFalse(registry.read()[0].enabled); assertEquals(2,registry.read().size)
        assertTrue(action(a,0,R.id.sourceMore).hasFocus())
        val unchanged=registry.read()[1]
        val refreshMenu = openMenu(a, 0)
        clickDialog(a, refreshMenu, R.id.sourceMenuReanalyze); layout(a)
        assertEquals(listOf(source(0).key),ManagerFixture.starts)
        assertEquals(unchanged,registry.read()[1]); assertEquals(5,registry.read()[0].count)
        assertFalse(registry.read()[0].enabled); assertTrue(action(a,0,R.id.sourceMore).hasFocus())
        val more = action(a, 0, R.id.sourceMore)
        assertTrue(more.width >= 44 && more.height >= 44); assertNull(more.backgroundTintList)
        controller.pause().stop().destroy()
    }
    @Test fun asyncRefreshDoesNotStealCardFocusAndErrorIsStoredPerSource() {
        val registry=SourceRegistryStore(context); registry.confirm(source(),2).getOrThrow()
        val pending=CompletableDeferred<Int>(); ManagerFixture.pending=pending
        val controller=screen(); val a=controller.get()
        clickDialog(a, openMenu(a, 0), R.id.sourceMenuReanalyze)
        val add = a.findViewById<View>(R.id.sourceRegistryAdd)
        assertTrue(add.requestFocusFromTouch()); a.onUserInteraction(); layout(a)
        pending.complete(0); layout(a)
        assertTrue(add.hasFocus()); assertEquals("EMPTY",registry.read().single().status)
        ManagerFixture.pending=null; ManagerFixture.failAnalysis=true
        clickDialog(a, openMenu(a, 0), R.id.sourceMenuReanalyze)
        assertEquals("NETWORK",registry.read().single().status); assertEquals(0,registry.read().single().count)
        controller.pause().stop().destroy()
    }
    @Test fun storedAnalysisReasonsRemainSeparateFromPlaybackAndSuccessfulRefreshClearsThem() {
        val registry = SourceRegistryStore(context)
        registry.confirm(source(), 2).getOrThrow()
        val row = registry.read().single()
        registry.analyzed(row.source.key, row.source.revision, null, "ACCESS").getOrThrow()
        val controller = screen(); val a = controller.get()
        fun cardText(id: Int) = card(a, 0).findViewById<TextView>(id).text.toString()
        assertTrue(cardText(R.id.sourceError).contains("Son analiz başarısız"))
        assertTrue(cardText(R.id.sourceError).contains("Erişim reddedildi"))
        assertFalse(cardText(R.id.sourceError).contains("secret"))
        assertFalse(cardText(R.id.sourceHost).contains("secret"))
        assertTrue(cardText(R.id.sourceStatus).contains("Oynatma kontrol edilmedi"))
        clickDialog(a, openMenu(a, 0), R.id.sourceMenuReanalyze); layout(a)
        assertEquals(View.GONE, card(a,0).findViewById<View>(R.id.sourceError).visibility)
        assertTrue(cardText(R.id.sourceStatus).contains("Oynatma kontrol edilmedi"))
        assertFalse(cardText(R.id.sourceError).contains("Erişim reddedildi"))
        assertEquals("READY", registry.read().single().status)
        controller.pause().stop().destroy()
    }
    @Test fun removalRequiresConfirmFailurePreservesRowAndSuccessFocusesNeighbour() {
        val registry=SourceRegistryStore(context); registry.confirm(source(0),2).getOrThrow(); registry.confirm(source(1),3).getOrThrow()
        val controller=screen(); val a=controller.get()
        clickDialog(a, openMenu(a, 0), R.id.sourceMenuRemove)
        var dialog=ReflectionHelpers.getField<AlertDialog>(a,"removeDialog")
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick(); layout(a)
        assertEquals(2,registry.read().size)
        clickDialog(a, openMenu(a, 0), R.id.sourceMenuRemove); dialog=ReflectionHelpers.getField(a,"removeDialog")
        ManagerFixture.failWrites=true; dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); layout(a)
        assertTrue(dialog.isShowing); assertEquals(2,registry.read().size)
        ManagerFixture.failWrites=false; dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); layout(a)
        assertEquals(source(1).key,registry.read().single().source.key)
        assertTrue(action(a,0,R.id.sourceMore).hasFocus())
        controller.pause().stop().destroy()
    }
    @Test fun filterChipsCountRegistryFilterCardsAndKeepTheirSelection() {
        val registry=SourceRegistryStore(context)
        registry.confirm(source(0),2).getOrThrow(); registry.confirm(source(1),3).getOrThrow(); registry.confirm(source(2),4).getOrThrow()
        registry.setEnabled(source(1).key,false).getOrThrow()
        val controller=screen(); val a=controller.get()
        assertEquals("Tümü (3)", a.findViewById<Button>(R.id.sourceFilterAll).text.toString())
        assertEquals("Etkin (2)", a.findViewById<Button>(R.id.sourceFilterEnabled).text.toString())
        assertEquals("Devre Dışı (1)", a.findViewById<Button>(R.id.sourceFilterDisabled).text.toString())
        assertEquals(3, list(a).adapter!!.itemCount)
        a.findViewById<View>(R.id.sourceFilterDisabled).performClick(); layout(a)
        assertEquals(1, list(a).adapter!!.itemCount); assertTrue(a.findViewById<View>(R.id.sourceFilterDisabled).isSelected)
        assertEquals(source(1).key, card(a,0).tag)
        a.findViewById<View>(R.id.sourceFilterEnabled).performClick(); layout(a)
        assertEquals(2, list(a).adapter!!.itemCount)
        a.findViewById<View>(R.id.sourceFilterAll).performClick(); layout(a)
        assertEquals(3, list(a).adapter!!.itemCount); assertTrue(a.findViewById<View>(R.id.sourceFilterAll).isSelected)
        controller.pause().stop().destroy()
    }
    @Test fun overflowMenuShowsAllActionsAndBackRestoresTriggerFocus() {
        val registry=SourceRegistryStore(context); registry.confirm(source(),2).getOrThrow()
        val controller=screen(); val a=controller.get()
        assertTrue(action(a,0,R.id.sourceMore).requestFocus())
        val menu = openMenu(a, 0)
        listOf(R.id.sourceMenuReanalyze, R.id.sourceMenuDetails, R.id.sourceMenuToggle, R.id.sourceMenuRemove).forEach {
            assertEquals(View.VISIBLE, menu.findViewById<View>(it).visibility)
        }
        assertTrue(menu.findViewById<View>(R.id.sourceMenuReanalyze).hasFocus())
        menu.onBackPressed(); layout(a)
        assertNull(dialogField(a, "menuDialog"))
        assertTrue(action(a,0,R.id.sourceMore).hasFocus())
        controller.pause().stop().destroy()
    }
    @Test fun detailsPanelShowsAnalysisWithoutPlaybackClaimAndOpensArchiveCatalogue() {
        val registry=SourceRegistryStore(context)
        registry.confirm(archive(),20).getOrThrow()
        val row=registry.read().single()
        registry.analyzed(row.source.key,row.source.revision,20,"ACCESS").getOrThrow()
        val controller=screen(); val a=controller.get()
        clickDialog(a, openMenu(a, 0), R.id.sourceMenuDetails)
        val details = detailsDialog(a); layoutDialog(details)
        assertEquals(a.getString(R.string.source_management_type_archive), text(details, R.id.sourceDetailsTypeValue))
        assertTrue(text(details, R.id.sourceDetailsAddressValue).contains("feature_films"))
        assertEquals("20 katalog girdisi", text(details, R.id.sourceDetailsCountValue))
        assertEquals(a.getString(R.string.source_management_details_analysis_error), text(details, R.id.sourceDetailsAnalysisValue))
        assertEquals(a.getString(R.string.source_management_playback_unverified), text(details, R.id.sourceDetailsPlaybackValue))
        assertEquals(View.VISIBLE, details.findViewById<View>(R.id.sourceDetailsErrorRow).visibility)
        assertTrue(text(details, R.id.sourceDetailsErrorValue).contains("Erişim reddedildi"))
        assertTrue(text(details, R.id.sourceDetailsErrorValue).contains("ACCESS"))
        details.findViewById<View>(R.id.sourceDetailsOpen).performClick(); layout(a)
        assertEquals(ArchiveCatalogActivity::class.java.name, shadowOf(a).nextStartedActivity.component?.className)
        controller.pause().stop().destroy()
    }
    @Test fun addDialogTypeHintRejectsMismatchAndBackRestoresAddFocus() {
        val controller=screen(); val a=controller.get()
        val add=a.findViewById<View>(R.id.sourceRegistryAdd)
        assertTrue(add.requestFocus())
        openAdd(a)
        clickDialog(a, addDialog(a), R.id.sourceAddTypeM3u)
        assertTrue(addDialog(a).findViewById<View>(R.id.sourceAddTypeM3u).isSelected)
        typeUrl(a, ArchiveSource.CANONICAL_URL)
        clickDialog(a, addDialog(a), R.id.sourceAddAnalyze)
        assertTrue(ManagerFixture.starts.isEmpty())
        assertEquals(a.getString(R.string.source_management_add_type_mismatch), addStatus(a))
        addDialog(a).onBackPressed(); layout(a)
        assertNull(dialogField(a, "addDialog"))
        assertTrue(add.hasFocus())
        controller.pause().stop().destroy()
    }
    private fun seed(count: Int) {
        val store = SourceRegistryStore(context)
        repeat(count) { store.confirm(source(it), 5).getOrThrow() }
    }
    @Test fun phoneLayoutKeepsFullWidthAddAndIconOnlyCardActions() {
        seed(1)
        val controller = screen(); val a = controller.get()
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, a.findViewById<View>(R.id.sourceRegistryAdd).layoutParams.width)
        assertTrue(action(a, 0, R.id.sourceOpen) is android.widget.ImageButton)
        controller.pause().stop().destroy()
    }
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi")
    fun tabletLayoutUsesWideHeaderAndLabelledCardAction() {
        seed(1)
        val controller = screen(); val a = controller.get()
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, a.findViewById<View>(R.id.sourceRegistryAdd).layoutParams.width)
        val open = action(a, 0, R.id.sourceOpen)
        assertTrue(open is Button)
        assertEquals(a.getString(R.string.source_management_open), (open as Button).text.toString())
        controller.pause().stop().destroy()
    }
    @Test fun recreationKeepsFilterAndFocusedCard() {
        seed(4)
        val controller = screen(); val a = controller.get()
        click(a, R.id.sourceFilterEnabled)
        val more = action(a, 1, R.id.sourceMore)
        assertTrue(more.requestFocus()); layout(a)
        val key = list(a).findContainingItemView(more)!!.tag
        controller.recreate(); val b = controller.get(); layout(b)
        assertTrue(b.findViewById<View>(R.id.sourceFilterEnabled).isSelected)
        val focused = b.window.decorView.findFocus()
        assertNotNull("Recreation must restore card focus", focused)
        assertEquals(R.id.sourceMore, focused!!.id)
        assertEquals(key, list(b).findContainingItemView(focused)?.tag)
        controller.pause().stop().destroy()
    }
    @Test fun recreationReopensAddDialogWithDraftAndChosenType() {
        val controller = screen(); val a = controller.get()
        openAdd(a)
        typeUrl(a, "https://example.org/keep.m3u")
        clickDialog(a, addDialog(a), R.id.sourceAddTypeM3u)
        controller.recreate(); val b = controller.get(); layout(b)
        val dialog = addDialog(b); layoutDialog(dialog)
        assertEquals("https://example.org/keep.m3u", dialog.findViewById<EditText>(R.id.sourceAddUrl).text.toString())
        assertTrue(dialog.findViewById<View>(R.id.sourceAddTypeM3u).isSelected)
        controller.pause().stop().destroy()
    }
    @Test fun recreationReopensDetailsForTheSameSource() {
        seed(2)
        val controller = screen(); val a = controller.get()
        clickDialog(a, openMenu(a, 0), R.id.sourceMenuDetails)
        val title = text(detailsDialog(a), R.id.sourceDetailsTitle)
        controller.recreate(); val b = controller.get(); layout(b)
        val dialog = detailsDialog(b); layoutDialog(dialog)
        assertEquals(title, text(dialog, R.id.sourceDetailsTitle))
        controller.pause().stop().destroy()
    }
}
class ManagerFixture : SourceManagementActivity() {
    override fun createRegistry(): SourceRegistryStore {
        val prefs=getSharedPreferences("source_registry",Context.MODE_PRIVATE)
        return SourceRegistryStore(object : SharedPreferences by prefs {
            override fun edit(): SharedPreferences.Editor {
                val editor=prefs.edit()
                return object : SharedPreferences.Editor by editor {
                    override fun putString(key:String?,value:String?):SharedPreferences.Editor { editor.putString(key,value); return this }
                    override fun remove(key:String?):SharedPreferences.Editor { editor.remove(key); return this }
                    override fun commit():Boolean { val result=editor.commit(); return result && !failWrites }
                }
            }
        }) { false }
    }
    override suspend fun analyze(source:com.beswatch.app.data.catalog.HomeSource):Int {
        starts+=source.key
        if(failAnalysis) error("offline")
        return pending?.let { withContext(NonCancellable) { it.await() } } ?: count
    }
    companion object { var pending:CompletableDeferred<Int>?=null; var count=5; var failWrites=false; var failAnalysis=false; val starts=mutableListOf<String>() }
}
