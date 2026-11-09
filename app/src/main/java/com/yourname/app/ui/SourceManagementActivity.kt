package com.yourname.app.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.catalog.*
import com.yourname.app.databinding.ActivitySourceManagementBinding
import kotlinx.coroutines.*
import kotlin.math.roundToInt

open class SourceManagementActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySourceManagementBinding
    private val registry by lazy { createRegistry() }
    private var request: Job? = null
    private var generation = 0
    private var candidate: Pair<HomeSource, Int>? = null
    private var readable = false
    private var running = false
    private var removeDialog: AlertDialog? = null
    private var focusEpoch = 0
    private data class FocusTarget(val key: String, val action: String, val index: Int)
    private val retryAt = mutableMapOf<String, Long>()
    protected open fun createRegistry() = SourceRegistryStore(this)
    protected open suspend fun analyze(source: HomeSource) = SourceAnalyzer().analyze(source)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySourceManagementBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.sourceRegistryInput.setText(savedInstanceState?.getString("draft") ?: intent.getStringExtra(EXTRA_URL).orEmpty())
        savedInstanceState?.getBundle("cooldowns")?.let { saved -> saved.keySet().forEach { retryAt[it] = saved.getLong(it) } }
        binding.sourceRegistryInput.doAfterTextChanged { cancelAnalysis(); binding.sourceRegistryStatus.text = "" }
        binding.sourceRegistryBack.setOnClickListener { finish() }
        binding.sourceRegistryAnalyze.setOnClickListener { analyzeNew() }
        binding.sourceRegistryCancel.setOnClickListener { cancelAnalysis(); binding.sourceRegistryStatus.text = "" }
        binding.sourceRegistryConfirm.setOnClickListener {
            val found = candidate ?: return@setOnClickListener
            if (!current(generation) || running) return@setOnClickListener
            if (registry.confirm(found.first, found.second).isSuccess) {
                cancelAnalysis(); binding.sourceRegistryStatus.setText(R.string.registry_saved); renderRegistry()
            } else binding.sourceRegistryStatus.setText(R.string.registry_write_error)
        }
        binding.sourceRegistryRetry.setOnClickListener { renderRegistry() }
        // Remote-first: land on Back so the D-pad always has a starting point on TV.
        if (savedInstanceState == null) {
            binding.root.post { if (!binding.root.isInTouchMode) binding.sourceRegistryBack.requestFocus() }
        }
    }
    override fun onResume() { super.onResume(); renderRegistry() }
    private fun current(value: Int) = value == generation && !isFinishing && !isDestroyed && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    private fun cancelAnalysis() {
        generation++; request?.cancel(); request = null; candidate = null; running = false
        binding.sourceRegistryConfirm.visibility = View.GONE; binding.sourceRegistryCancel.visibility = View.GONE
        binding.sourceRegistryAnalyze.isEnabled = readable
    }
    private fun analyzeNew() {
        if (running || !readable) return
        val source = HomeSources.fromUrl(binding.sourceRegistryInput.text.toString())
        if (source == null) { binding.sourceRegistryStatus.setText(R.string.registry_unsupported); return }
        val rows = try { registry.read() } catch (_: Exception) { renderRegistry(); return }
        if (rows.size >= HomeSources.MAX_SOURCES || rows.any { it.source.key == source.key }) {
            binding.sourceRegistryStatus.setText(R.string.registry_duplicate_limit); return
        }
        startAnalysis(source, null)
    }
    private fun startAnalysis(source: HomeSource, existing: RegisteredSource?) {
        if (running || !current(generation)) return
        if (SystemClock.elapsedRealtime() < (retryAt[source.key] ?: 0)) { binding.sourceRegistryStatus.setText(R.string.source_rate_limit); return }
        cancelAnalysis()
        running = true; binding.sourceRegistryAnalyze.isEnabled = false
        binding.sourceRegistryCancel.visibility = View.VISIBLE
        binding.sourceRegistryStatus.text = getString(R.string.registry_analyzing) + " · " + source.label
        val version = generation
        request = lifecycleScope.launch {
            try {
                val count = analyze(source)
                if (!current(version)) return@launch
                require(count in 0..2000)
                running = false; binding.sourceRegistryAnalyze.isEnabled = readable
                if (existing == null) {
                    candidate = source to count
                    binding.sourceRegistryStatus.text = getString(R.string.registry_result, source.label, count)
                    binding.sourceRegistryConfirm.visibility = View.VISIBLE
                } else {
                    val result = registry.analyzed(source.key, source.revision, count)
                    binding.sourceRegistryStatus.setText(if (result.isSuccess) R.string.registry_saved else R.string.registry_write_error)
                    binding.sourceRegistryCancel.visibility = View.GONE
                    renderRegistry()
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (!current(version)) return@launch
                running = false; binding.sourceRegistryAnalyze.isEnabled = readable
                binding.sourceRegistryCancel.visibility = View.GONE
                val kind = (failure as? ArchiveFailure)?.kind
                if (kind == ArchiveErrorKind.RATE_LIMIT) retryAt[source.key] = SystemClock.elapsedRealtime() + ((failure.retryAfterSeconds ?: 30) * 1000)
                val recorded = existing?.let { registry.analyzed(source.key, source.revision, null, kind?.name ?: "NETWORK") }
                binding.sourceRegistryStatus.text = if (recorded?.isFailure == true) getString(R.string.registry_write_error)
                    else getString(R.string.registry_analysis_error) + "\n" + SourceHealthText.reason(this@SourceManagementActivity, kind)
                if (existing != null) renderRegistry()
            }
        }
    }
    private fun renderRegistry(restore: FocusTarget? = null) {
        val oldRows = (0 until binding.sourceRegistryRows.childCount).map { binding.sourceRegistryRows.getChildAt(it) }
        val focused = oldRows.indexOfFirst { it.hasFocus() }
        val target = restore ?: oldRows.getOrNull(focused)?.let { row ->
            (row.findFocus()?.tag as? String)?.let { FocusTarget(row.tag as String, it, focused) }
        }
        val rows = try { registry.read() } catch (_: Exception) {
            cancelAnalysis()
            readable = false; binding.sourceRegistryRows.removeAllViews(); binding.sourceRegistryAnalyze.isEnabled = false
            binding.sourceRegistryConfirm.visibility = View.GONE
            binding.sourceRegistryStatus.setText(R.string.registry_read_error); binding.sourceRegistryRetry.visibility = View.VISIBLE; return
        }
        readable = true; binding.sourceRegistryAnalyze.isEnabled = !running; binding.sourceRegistryRetry.visibility = View.GONE
        binding.sourceRegistryRows.removeAllViews()
        if (rows.isEmpty()) binding.sourceRegistryRows.addView(label(getString(R.string.registry_empty)))
        rows.forEach { row ->
            val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, 0); tag = row.source.key }
            root.addView(label(row.source.label + " · " + getString(if (row.enabled) R.string.registry_enabled else R.string.registry_disabled)))
            root.addView(label(when (row.status) {
                "LEGACY" -> getString(R.string.registry_legacy)
                "READY", "EMPTY" -> getString(R.string.registry_row_result, row.count ?: 0)
                else -> getString(R.string.registry_row_error) + "\n" + SourceHealthText.reason(this,
                    ArchiveErrorKind.values().firstOrNull { it.name == row.status })
            }))
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(button(getString(if (row.enabled) R.string.registry_disable else R.string.registry_enable), "toggle") {
                cancelAnalysis()
                if (registry.setEnabled(row.source.key, !row.enabled).isFailure) binding.sourceRegistryStatus.setText(R.string.registry_write_error)
                renderRegistry()
            })
            actions.addView(button(getString(R.string.registry_refresh), "refresh") { startAnalysis(row.source, row) })
            actions.addView(button(getString(R.string.registry_remove), "remove") { confirmRemoval(row) })
            root.addView(actions); binding.sourceRegistryRows.addView(root)
        }
        if (target != null && !binding.root.isInTouchMode) {
            val epoch = focusEpoch
            val version = generation
            binding.sourceRegistryRows.post {
                if (epoch != focusEpoch || !current(version) || binding.root.isInTouchMode) return@post
                val index = rows.indexOfFirst { it.source.key == target.key }.takeIf { it >= 0 }
                    ?: target.index.coerceAtMost(rows.lastIndex)
                val row = binding.sourceRegistryRows.getChildAt(index) as? LinearLayout
                val actions = row?.getChildAt(2) as? LinearLayout
                val action = actions?.let { (0 until it.childCount).map(it::getChildAt).firstOrNull { child -> child.tag == target.action } }
                (action ?: binding.sourceRegistryAnalyze).requestFocus()
            }
        }
    }
    private fun confirmRemoval(row: RegisteredSource) {
        if (removeDialog != null || !current(generation)) return
        cancelAnalysis()
        val dialog = AlertDialog.Builder(this).setTitle(R.string.registry_remove)
            .setMessage(getString(R.string.registry_remove_message, row.source.label))
            .setNegativeButton(R.string.registry_cancel, null).setPositiveButton(R.string.registry_remove, null).create()
        removeDialog = dialog
        dialog.setOnDismissListener { removeDialog = null }
        dialog.show()
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE).forEach { dialog.getButton(it).minHeight = dp(48) }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (!current(generation)) return@setOnClickListener
            if (registry.remove(row.source.key).isSuccess) {
                val index = (0 until binding.sourceRegistryRows.childCount).indexOfFirst { binding.sourceRegistryRows.getChildAt(it).tag == row.source.key }
                dialog.dismiss(); renderRegistry(FocusTarget(row.source.key, "remove", index.coerceAtLeast(0)))
            }
            else dialog.setMessage(getString(R.string.registry_write_error))
        }
    }
    private fun label(text: String) = TextView(this).apply { this.text = text; setTextColor(getColor(R.color.app_text_secondary)); setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.catalog_body_size)) }
    private fun button(text: String, action: String, clicked: () -> Unit) = Button(this).apply {
        this.text = text; tag = action; minHeight = dp(48); minimumWidth = dp(48)
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        backgroundTintList = null; setBackgroundResource(R.drawable.catalog_card_background); setTextColor(getColor(R.color.app_text_primary))
        setOnClickListener { if (current(generation)) clicked() }
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    override fun onUserInteraction() { focusEpoch++; super.onUserInteraction() }
    override fun onStop() {
        val interrupted = running || candidate != null
        cancelAnalysis()
        if (interrupted) binding.sourceRegistryStatus.setText(R.string.registry_interrupted)
        removeDialog?.dismiss()
        super.onStop()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("draft", binding.sourceRegistryInput.text.toString())
        outState.putBundle("cooldowns", Bundle().apply { retryAt.forEach { (key, time) -> putLong(key, time) } })
        super.onSaveInstanceState(outState)
    }
    companion object {
        private const val EXTRA_URL = "source.registry.url"
        fun intent(context: Context, url: String? = null) = Intent(context, SourceManagementActivity::class.java).apply { if (url != null) putExtra(EXTRA_URL, url) }
    }
}
