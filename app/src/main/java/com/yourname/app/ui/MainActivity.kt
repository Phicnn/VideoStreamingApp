package com.yourname.app.ui

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import android.widget.Toast
import androidx.core.view.doOnNextLayout
import androidx.recyclerview.widget.LinearLayoutManager
import com.yourname.app.databinding.ActivityMainBinding
import com.yourname.app.R
import com.yourname.app.data.archive.*
import com.yourname.app.ui.archive.ArchiveCatalogActivity

open class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val history by lazy { createHistoryStore() }
    private val source by lazy { createSourceStore() }
    private var busy = false
    private var historyItems = emptyList<String>()
    private var failedDelete: String? = null
    private var focusGeneration = 0
    protected open fun createHistoryStore() = SubmittedUrlHistoryStore(this)
    protected open fun createSourceStore() = SavedArchiveSourceStore(this)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.urlHistoryItems.layoutManager = LinearLayoutManager(this)
        binding.etUrlInput.setText(savedInstanceState?.getString("url") ?: source.getSavedUrl().orEmpty())
        val length = binding.etUrlInput.length()
        binding.etUrlInput.setSelection(savedInstanceState?.getInt("start", length)?.coerceIn(0, length) ?: length,
            savedInstanceState?.getInt("end", length)?.coerceIn(0, length) ?: length)
        binding.tvStatus.text = if (savedInstanceState?.getBoolean("busy") == true) getString(R.string.url_ready)
            else savedInstanceState?.getString("status") ?: getString(R.string.url_ready)
        binding.urlBack.setOnClickListener { cancelPending(); finish() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { cancelPending(); finish() }
        })
        binding.btnStartStreaming.setOnClickListener { submit() }
        binding.etUrlInput.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { submit(); true } else false
        }
        binding.urlHistoryRetry.setOnClickListener { failedDelete?.let { deleteHistory(it) } ?: refreshHistory() }
        refreshHistory()
    }
    private fun setBusy(value: Boolean) {
        busy = value
        binding.btnStartStreaming.isEnabled = !value
        binding.progressBar.visibility = if (value) View.VISIBLE else View.GONE
    }
    private fun cancelPending() {
        if (busy) binding.tvStatus.setText(R.string.url_ready)
        setBusy(false)
    }
    private fun submit() {
        if (busy) return
        val submitted = binding.etUrlInput.text.toString().trim()
        val match = ArchiveSource.classify(submitted)
        if (match == ArchiveSourceMatch.INVALID_ARCHIVE || match == ArchiveSourceMatch.OTHER && SubmittedUrlHistoryStore.validUrl(submitted) == null) {
            binding.tvStatus.setText(if (match == ArchiveSourceMatch.INVALID_ARCHIVE) R.string.archive_invalid_source else R.string.url_invalid)
            return
        }
        if (match == ArchiveSourceMatch.SUPPORTED && source.save().isFailure) {
            binding.tvStatus.setText(R.string.archive_source_write_error); return
        }
        val historyUrl = if (match == ArchiveSourceMatch.SUPPORTED) ArchiveSource.CANONICAL_URL else submitted
        val recorded = history.add(historyUrl)
        if (recorded.isSuccess) refreshHistory()
        else {
            binding.tvStatus.setText(R.string.url_history_write_error)
            Toast.makeText(this, R.string.url_history_write_error, Toast.LENGTH_LONG).show()
        }
        if (match == ArchiveSourceMatch.SUPPORTED) {
            setBusy(true)
            startActivity(ArchiveCatalogActivity.intent(this))
            return
        }
        setBusy(true)
        startActivity(SourceResultsActivity.intent(this, submitted))
    }
    private fun refreshHistory() {
        try { showHistory(history.read()); failedDelete = null; binding.urlHistoryRetry.visibility = View.GONE }
        catch (_: Exception) { binding.tvStatus.setText(R.string.url_history_error); binding.urlHistoryRetry.visibility = View.VISIBLE }
    }
    private fun showHistory(items: List<String>) {
        historyItems = items
        binding.urlHistoryItems.adapter = SubmittedUrlAdapter(items, { url ->
            cancelPending(); binding.etUrlInput.setText(url); binding.etUrlInput.setSelection(url.length)
            binding.tvStatus.setText(R.string.url_loaded); binding.etUrlInput.requestFocus()
        }, { deleteHistory(it) })
        if (items.isEmpty() && binding.tvStatus.text == getString(R.string.url_ready)) binding.tvStatus.setText(R.string.url_history_empty)
    }
    private fun deleteHistory(url: String) {
        val focused = binding.urlHistoryItems.hasFocus()
        val index = historyItems.indexOf(url).coerceAtLeast(0)
        if (history.remove(url).isFailure) {
            failedDelete = url; binding.tvStatus.setText(R.string.url_history_write_error); binding.urlHistoryRetry.visibility = View.VISIBLE; return
        }
        refreshHistory()
        val token = ++focusGeneration
        if (focused && !binding.urlHistoryItems.isInTouchMode) {
            if (historyItems.isEmpty()) binding.etUrlInput.requestFocus() else {
                val next = index.coerceAtMost(historyItems.lastIndex)
                binding.urlHistoryItems.scrollToPosition(next)
                binding.urlHistoryItems.doOnNextLayout {
                    if (token == focusGeneration && !isFinishing) binding.urlHistoryItems.findViewHolderForAdapterPosition(next)?.itemView?.findViewById<View>(R.id.urlHistoryDelete)?.requestFocus()
                }
                binding.urlHistoryItems.requestLayout()
            }
        }
    }
    override fun onUserInteraction() { focusGeneration++; super.onUserInteraction() }
    override fun onStop() { cancelPending(); focusGeneration++; super.onStop() }
    override fun onDestroy() { cancelPending(); super.onDestroy() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("url", binding.etUrlInput.text.toString()); outState.putInt("start", binding.etUrlInput.selectionStart); outState.putInt("end", binding.etUrlInput.selectionEnd)
        outState.putString("status", binding.tvStatus.text.toString()); super.onSaveInstanceState(outState)
        outState.putBoolean("busy", busy)
    }
}
