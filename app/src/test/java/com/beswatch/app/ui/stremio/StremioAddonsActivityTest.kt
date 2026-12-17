package com.beswatch.app.ui.stremio

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.beswatch.app.R
import com.beswatch.app.data.stremio.StremioClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class StremioAddonsActivityTest {
    private val controllers = mutableListOf<ActivityController<*>>()
    private val preferences get() = RuntimeEnvironment.getApplication().getSharedPreferences("stremio_addons", Context.MODE_PRIVATE)

    @Before fun resetTestPreferences() {
        // Only this isolated Robolectric application's preferences are cleared.
        preferences.edit().clear().commit()
    }

    @After fun finishScreens() {
        controllers.forEach { it.destroy() }
    }

    @Test fun rejectedToggleShowsWriteFailureAndKeepsOriginalDocument() {
        val original = partiallyCorruptDocument()
        preferences.edit().putString(KEY, original).commit()
        val activity = screen()

        button(activity, R.string.stremio_disable).performClick()

        assertEquals(activity.getString(R.string.stremio_status_write_failed), status(activity))
        assertEquals(original, preferences.getString(KEY, null))
    }

    @Test fun rejectedRemovalDoesNotReportSuccessAndKeepsOriginalDocument() {
        val original = partiallyCorruptDocument()
        preferences.edit().putString(KEY, original).commit()
        val activity = screen()

        button(activity, R.string.stremio_remove).performClick()

        assertEquals(activity.getString(R.string.stremio_status_write_failed), status(activity))
        assertEquals(original, preferences.getString(KEY, null))
    }

    @Test fun cancelDuringManifestValidationDoesNotWriteToStore() {
        assertDelayedValidationIsNotSaved { it.cancel() }
    }

    @Test fun dismissDuringManifestValidationDoesNotWriteToStore() {
        assertDelayedValidationIsNotSaved { dialog ->
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        }
    }

    private fun assertDelayedValidationIsNotSaved(close: (AlertDialog) -> Unit) {
        val original = JSONArray().put(addon("https://original.example")).toString()
        preferences.edit().putString(KEY, original).commit()
        val response = CountDownLatch(1)
        val activity = screen()
        activity.pendingResponse = response

        activity.findViewById<Button>(R.id.stremioAdd).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        firstEditText(dialog.window!!.decorView)!!.setText("https://valid.example")
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.enteredResponse.await(1, TimeUnit.SECONDS))
        assertFalse("Repeated submission must be disabled while validation is pending",
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled)

        val job = org.robolectric.util.ReflectionHelpers.getField<kotlinx.coroutines.Job?>(activity, "validationJob")
        assertTrue("Validation request must be active before dialog cancellation", job?.isActive == true)
        close(dialog)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Closing the form must cancel its validation job", job?.isCancelled == true)
        assertTrue("Dismissed form's request must be cancelled/disconnected",
            activity.cancelledDisconnect.await(1, TimeUnit.SECONDS))
        response.countDown()
        repeat(3) { shadowOf(Looper.getMainLooper()).idle() }

        assertEquals("A cancelled form must not append or replace an add-on", original, preferences.getString(KEY, null))
    }

    private fun firstEditText(view: View): EditText? {
        if (view is EditText) return view
        if (view !is ViewGroup) return null
        for (index in 0 until view.childCount) {
            firstEditText(view.getChildAt(index))?.let { return it }
        }
        return null
    }

    private fun screen(): TestAddonsActivity {
        val controller = Robolectric.buildActivity(TestAddonsActivity::class.java)
        controllers += controller
        return controller.setup().get()
    }

    private fun status(activity: StremioAddonsActivity): String =
        activity.findViewById<TextView>(R.id.stremioStatus).text.toString()

    private fun button(activity: StremioAddonsActivity, text: Int): Button {
        val firstRow = activity.findViewById<LinearLayout>(R.id.stremioList).getChildAt(0)
        require(firstRow is LinearLayout)
        return (0 until firstRow.childCount).map { firstRow.getChildAt(it) }
            .filterIsInstance<Button>().first { it.text == activity.getString(text) }
    }

    private fun partiallyCorruptDocument() = JSONArray()
        .put(addon("https://valid.example"))
        .put(JSONObject().put("url", "not-a-url"))
        .toString()

    private fun addon(url: String) = JSONObject()
        .put("url", url).put("id", "valid").put("name", "Keep")
        .put("version", "1")
        .put("types", JSONArray(listOf("anime")))
        .put("resources", JSONArray(listOf("catalog")))
        .put("idPrefixes", JSONArray(listOf("kitsu")))
        .put("enabled", true)

    class TestAddonsActivity : StremioAddonsActivity() {
        var pendingResponse: CountDownLatch? = null
        val enteredResponse = CountDownLatch(1)
        val cancelledDisconnect = CountDownLatch(1)

        override fun createClient(): StremioClient {
            val response = pendingResponse ?: return StremioClient()
            return StremioClient(resolve = { listOf("93.184.216.34") }) { url ->
                object : HttpURLConnection(url) {
                    override fun connect() = Unit
                    override fun usingProxy() = false
                    override fun disconnect() = cancelledDisconnect.countDown()
                    override fun setRequestProperty(key: String?, value: String?) = Unit
                    override fun getResponseCode(): Int {
                        enteredResponse.countDown()
                        response.await()
                        return HTTP_OK
                    }
                    override fun getInputStream() = ByteArrayInputStream(DELAYED_MANIFEST.toByteArray())
                }
            }
        }
    }

    private companion object {
        const val KEY = "addons_json"
        const val DELAYED_MANIFEST = """{"id":"delayed.valid","name":"Delayed","version":"1",
            "resources":["catalog","meta"],"types":["anime"],"idPrefixes":["kitsu"]}"""
    }
}
