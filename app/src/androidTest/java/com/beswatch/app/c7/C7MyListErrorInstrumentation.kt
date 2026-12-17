package com.beswatch.app.c7

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.runner.AndroidJUnitRunner
import com.beswatch.app.R
import com.beswatch.app.ap001f.Ap001fPlayerActivity
import com.beswatch.app.ui.archive.ArchiveDetailsActivity
import com.beswatch.app.ui.archive.ArchiveMyListActivity
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import org.json.JSONObject
import java.io.File

/**
 * One device case, with no database writes or replacement production components.
 *
 * Also the instrumentation runner for the androidTest JUnit4 suite: with an explicit
 * `-e class` / `-e package` / `-e annotation` request the base [AndroidJUnitRunner] runs the
 * requested tests; without one the original single C7 case runs unchanged.
 */
class C7MyListErrorInstrumentation : AndroidJUnitRunner() {
    @Volatile private var resumed: Activity? = null
    private var junitRequest = false

    override fun newActivity(cl: ClassLoader, className: String, intent: Intent): Activity = when {
        className == ArchiveMyListActivity::class.java.name -> C7MyListActivity()
        // AP-001F: only a launch explicitly marked by the device-validation driver is
        // substituted; every other player launch keeps the production class.
        className == ArchivePlayerActivity::class.java.name &&
            intent.getBooleanExtra(Ap001fPlayerActivity.EXTRA_SUBCLASS, false) ->
            Ap001fPlayerActivity()
        else -> super.newActivity(cl, className, intent)
    }

    override fun callActivityOnResume(activity: Activity) {
        super.callActivityOnResume(activity)
        resumed = activity
    }

    override fun callActivityOnPause(activity: Activity) {
        if (resumed === activity) resumed = null
        super.callActivityOnPause(activity)
    }

    override fun onCreate(arguments: Bundle?) {
        junitRequest = arguments != null &&
            (arguments.containsKey("class") || arguments.containsKey("package") ||
                arguments.containsKey("annotation"))
        // AndroidJUnitRunner's MonitoringInstrumentation starts the instrumentation itself.
        super.onCreate(arguments)
    }

    override fun onStart() {
        if (junitRequest) {
            // Explicit JUnit4 request: run the requested androidTest classes and finish.
            super.onStart()
            return
        }
        var stage = "launch"
        var list: C7MyListActivity? = null
        val result = Bundle().apply { putInt("case_count", 1); putInt("passed_count", 0) }
        try {
            list = startActivitySync(ArchiveMyListActivity.intent(targetContext)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as C7MyListActivity
            val screen = list
            stage = "real_favorites_loaded"
            await(stage) {
                val grid = screen.findViewById<RecyclerView>(R.id.myListItems)
                resumed === screen && screen.favoriteReads == 1 && grid.isShown &&
                    (grid.adapter?.itemCount ?: 0) > 0 && grid.findViewHolderForAdapterPosition(0) != null &&
                    screen.findViewById<View>(R.id.myListStatus).visibility == View.GONE &&
                    screen.findViewById<View>(R.id.myListRetry).visibility == View.GONE
            }
            capture(screen, "before")
            stage = "poster_to_real_details"
            runOnMainSync {
                val poster = screen.findViewById<RecyclerView>(R.id.myListItems)
                    .findViewHolderForAdapterPosition(0)!!.itemView
                check(poster.isShown && poster.isEnabled && poster.performClick()) { "Poster click rejected" }
            }
            await(stage) { resumed is ArchiveDetailsActivity }
            stage = "back_to_injected_reload"
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            await(stage) {
                val status = screen.findViewById<TextView>(R.id.myListStatus)
                val retry = screen.findViewById<View>(R.id.myListRetry)
                resumed === screen && screen.favoriteReads == 2 && status.isShown &&
                    status.text.isNotBlank() && status.text.toString() == screen.getString(R.string.archive_my_list_error) &&
                    retry.isShown && retry.isEnabled
            }
            capture(screen, "after")
            stage = "complete"
            result.putInt("passed_count", 1)
            result.putBoolean("case_passed", true)
        } catch (failure: Throwable) {
            result.putBoolean("case_passed", false)
            // Deliberately omit exception messages, which may contain provider data.
            result.putString("error_type", failure.javaClass.simpleName)
        } finally {
            result.putString("stage", stage)
            result.putString("proof_directory", "files/c7-test-proof")
            runOnMainSync {
                resumed?.takeIf { it !== list }?.finish()
                list?.finish()
            }
            finish(if (result.getBoolean("case_passed")) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
        }
    }

    private fun await(stage: String, predicate: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            var satisfied = false
            runOnMainSync { satisfied = predicate() }
            if (satisfied) return
            SystemClock.sleep(50)
        }
        error("Timed out at $stage")
    }

    private fun capture(activity: C7MyListActivity, phase: String) {
        val proof = File(targetContext.filesDir, "c7-test-proof").apply { check(isDirectory || mkdirs()) }
        lateinit var state: JSONObject
        runOnMainSync {
            val status = activity.findViewById<TextView>(R.id.myListStatus)
            val retry = activity.findViewById<View>(R.id.myListRetry)
            val grid = activity.findViewById<RecyclerView>(R.id.myListItems)
            state = JSONObject().put("phase", phase).put("favorite_reads", activity.favoriteReads)
                .put("status_visibility", status.visibility).put("status_shown", status.isShown)
                .put("status_text", status.text.toString()).put("retry_shown", retry.isShown)
                .put("retry_enabled", retry.isEnabled).put("item_count", grid.adapter?.itemCount ?: 0)
        }
        File(proof, "$phase.json").writeText(state.toString(2))
        val screenshot = checkNotNull(uiAutomation.takeScreenshot()) { "Screenshot unavailable" }
        try {
            File(proof, "$phase.png").outputStream().use { check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            screenshot.recycle()
        }
    }
}
