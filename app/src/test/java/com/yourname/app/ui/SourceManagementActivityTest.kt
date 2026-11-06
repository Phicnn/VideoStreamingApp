package com.yourname.app.ui

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.platform.app.InstrumentationRegistry
import com.yourname.app.R
import com.yourname.app.data.catalog.*
import kotlinx.coroutines.*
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
    private fun screen() = Robolectric.buildActivity(ManagerFixture::class.java).setup().visible().also { layout(it.get()) }
    private fun layout(a: ManagerFixture) { repeat(4) {
        a.window.decorView.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
        a.window.decorView.layout(0,0,360,800); shadowOf(Looper.getMainLooper()).idle()
    } }
    private fun input(a: ManagerFixture) = a.findViewById<EditText>(R.id.sourceRegistryInput)
    private fun status(a: ManagerFixture) = a.findViewById<TextView>(R.id.sourceRegistryStatus).text.toString()
    private fun click(a: ManagerFixture, id: Int) { a.findViewById<View>(id).performClick(); layout(a) }
    private fun analyze(a: ManagerFixture) { input(a).setText(source().url); click(a, R.id.sourceRegistryAnalyze) }
    private fun action(a: ManagerFixture, index: Int, name: String): Button {
        val root = a.findViewById<LinearLayout>(R.id.sourceRegistryRows).getChildAt(index) as LinearLayout
        val actions = root.getChildAt(2) as LinearLayout
        return (0 until actions.childCount).map { actions.getChildAt(it) }.first { it.tag == name } as Button
    }
    @Test fun supportedAnalysisRequiresExplicitConfirmAndCaptionsSampleWithoutSecretsOrPlayback() {
        val controller = screen(); val a=controller.get(); analyze(a)
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.sourceRegistryConfirm).visibility)
        assertTrue(status(a).contains("ilk sayfa")); assertTrue(status(a).contains("5")); assertFalse(status(a).contains("private")); assertFalse(status(a).contains("secret"))
        assertNull(shadowOf(a).nextStartedActivity)
        click(a, R.id.sourceRegistryConfirm); click(a, R.id.sourceRegistryConfirm)
        val stored=SourceRegistryStore(a).read().single(); assertEquals(source().url,stored.source.url); assertEquals(5, stored.count)
        controller.pause().stop().destroy()
    }
    @Test fun cancelAndEditingInvalidateAnalyzedDraftAndUnsupportedAddressesNeverAnalyze() {
        val controller=screen(); val a=controller.get(); analyze(a)
        input(a).setText("https://example.org/different.m3u"); layout(a)
        assertEquals(View.GONE, a.findViewById<View>(R.id.sourceRegistryConfirm).visibility)
        assertEquals("",status(a))
        click(a,R.id.sourceRegistryConfirm); assertTrue(SourceRegistryStore(a).read().isEmpty())
        analyze(a); click(a,R.id.sourceRegistryCancel)
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        input(a).setText("https://example.org/movie.html"); click(a,R.id.sourceRegistryAnalyze)
        assertEquals(2,ManagerFixture.starts.size)
        assertEquals(a.getString(R.string.registry_unsupported),status(a))
        controller.pause().stop().destroy()
    }
    @Test fun staleCompletionAfterEditStopOrReadFailureCannotPublishConfirmOrSave() {
        val pending=CompletableDeferred<Int>(); ManagerFixture.pending=pending
        val controller=screen(); val a=controller.get(); analyze(a)
        controller.pause().stop()
        context.getSharedPreferences("source_registry",Context.MODE_PRIVATE).edit().putString(SourceRegistryStore.DOCUMENT,"{broken").commit()
        controller.restart().start().resume().visible(); layout(a)
        pending.complete(9); layout(a)
        assertEquals(View.GONE,a.findViewById<View>(R.id.sourceRegistryConfirm).visibility)
        assertEquals(a.getString(R.string.registry_read_error),status(a))
        assertEquals("{broken",context.getSharedPreferences("source_registry",Context.MODE_PRIVATE).getString(SourceRegistryStore.DOCUMENT,null))
        assertNull(shadowOf(a).nextStartedActivity)
        controller.pause().stop().destroy()
    }
    @Test fun writeFailureKeepsConfirmAvailableAndDoesNotCreateEntry() {
        val controller=screen(); val a=controller.get(); analyze(a)
        ManagerFixture.failWrites=true; click(a,R.id.sourceRegistryConfirm)
        assertEquals(a.getString(R.string.registry_write_error),status(a))
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        assertEquals(View.VISIBLE,a.findViewById<View>(R.id.sourceRegistryConfirm).visibility)
        ManagerFixture.failWrites=false; click(a,R.id.sourceRegistryConfirm)
        assertEquals(1,SourceRegistryStore(a).read().size)
        controller.pause().stop().destroy()
    }
    @Test fun stoppedAnalysisShowsInterruptedStatusAndLateCompletionCannotRestoreConfirm() {
        val pending=CompletableDeferred<Int>(); ManagerFixture.pending=pending
        val controller=screen(); val a=controller.get(); analyze(a)
        controller.pause().stop().restart().start().resume().visible(); layout(a)
        assertEquals(a.getString(R.string.registry_interrupted),status(a))
        pending.complete(7); layout(a)
        assertEquals(a.getString(R.string.registry_interrupted),status(a))
        assertEquals(View.GONE,a.findViewById<View>(R.id.sourceRegistryConfirm).visibility)
        assertTrue(SourceRegistryStore(a).read().isEmpty())
        controller.pause().stop().destroy()
    }
    @Test fun toggleAndRefreshOnlyChosenSourcePreserveRemoteActionFocusAndDisabledRecord() {
        val registry=SourceRegistryStore(context); registry.confirm(source(0),2).getOrThrow(); registry.confirm(source(1),3).getOrThrow()
        val controller=screen(); val a=controller.get()
        val toggle=action(a,0,"toggle"); assertTrue(toggle.requestFocus()); toggle.performClick(); layout(a)
        assertTrue(action(a,0,"toggle").hasFocus()); assertFalse(registry.read()[0].enabled); assertEquals(2,registry.read().size)
        val unchanged=registry.read()[1]
        val refresh=action(a,0,"refresh"); assertTrue(refresh.requestFocus()); refresh.performClick(); layout(a)
        assertEquals(listOf(source(0).key),ManagerFixture.starts)
        assertEquals(unchanged,registry.read()[1]); assertEquals(5,registry.read()[0].count)
        assertFalse(registry.read()[0].enabled); assertTrue(action(a,0,"refresh").hasFocus())
        assertTrue(action(a,0,"refresh").minimumHeight>=48); assertNull(action(a,0,"refresh").backgroundTintList)
        controller.pause().stop().destroy()
    }
    @Test fun asyncRefreshDoesNotStealInputFocusAndErrorIsStoredPerSource() {
        val registry=SourceRegistryStore(context); registry.confirm(source(),2).getOrThrow()
        val pending=CompletableDeferred<Int>(); ManagerFixture.pending=pending
        val controller=screen(); val a=controller.get(); action(a,0,"refresh").performClick(); layout(a)
        assertTrue(input(a).requestFocusFromTouch()); a.onUserInteraction()
        pending.complete(0); layout(a)
        assertTrue(input(a).hasFocus()); assertEquals("EMPTY",registry.read().single().status)
        ManagerFixture.pending=null; ManagerFixture.failAnalysis=true
        action(a,0,"refresh").performClick(); layout(a)
        assertEquals("NETWORK",registry.read().single().status); assertEquals(0,registry.read().single().count)
        controller.pause().stop().destroy()
    }
    @Test fun storedAnalysisReasonsRemainSeparateFromPlaybackAndSuccessfulRefreshClearsThem() {
        val registry = SourceRegistryStore(context)
        registry.confirm(source(), 2).getOrThrow()
        val row = registry.read().single()
        registry.analyzed(row.source.key, row.source.revision, null, "ACCESS").getOrThrow()
        val controller = screen(); val a = controller.get()
        fun rowText(): String {
            val root = a.findViewById<LinearLayout>(R.id.sourceRegistryRows).getChildAt(0) as LinearLayout
            return (root.getChildAt(1) as TextView).text.toString()
        }
        assertTrue(rowText().contains("Son analiz başarısız"))
        assertTrue(rowText().contains("Erişim reddedildi"))
        assertFalse(rowText().contains("secret"))
        action(a, 0, "refresh").performClick(); layout(a)
        assertTrue(rowText().contains("Oynatma doğrulanmadı"))
        assertFalse(rowText().contains("Erişim reddedildi"))
        assertEquals("READY", registry.read().single().status)
        controller.pause().stop().destroy()
    }
    @Test fun removalRequiresConfirmFailurePreservesRowAndSuccessFocusesNeighbour() {
        val registry=SourceRegistryStore(context); registry.confirm(source(0),2).getOrThrow(); registry.confirm(source(1),3).getOrThrow()
        val controller=screen(); val a=controller.get()
        val remove=action(a,0,"remove"); assertTrue(remove.requestFocus()); remove.performClick(); layout(a)
        var dialog=ReflectionHelpers.getField<AlertDialog>(a,"removeDialog")
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick(); layout(a)
        assertEquals(2,registry.read().size)
        action(a,0,"remove").performClick(); layout(a); dialog=ReflectionHelpers.getField(a,"removeDialog")
        ManagerFixture.failWrites=true; dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); layout(a)
        assertTrue(dialog.isShowing); assertEquals(2,registry.read().size)
        ManagerFixture.failWrites=false; dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); layout(a)
        assertEquals(source(1).key,registry.read().single().source.key)
        assertTrue(action(a,0,"remove").hasFocus())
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
    override suspend fun analyze(source:HomeSource):Int {
        starts+=source.key
        if(failAnalysis) error("offline")
        return pending?.let { withContext(NonCancellable) { it.await() } } ?: count
    }
    companion object { var pending:CompletableDeferred<Int>?=null; var count=5; var failWrites=false; var failAnalysis=false; val starts=mutableListOf<String>() }
}
