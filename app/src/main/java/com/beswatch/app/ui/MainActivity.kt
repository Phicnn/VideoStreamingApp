package com.beswatch.app.ui

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import android.widget.Toast
import androidx.core.view.doOnNextLayout
import androidx.recyclerview.widget.LinearLayoutManager
import com.beswatch.app.databinding.ActivityMainBinding
import com.beswatch.app.R
import com.beswatch.app.data.archive.*
import com.beswatch.app.ui.archive.ArchiveCatalogActivity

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
        binding.urlHistoryHint.visibility = if (SubmittedUrlRow.alwaysShowActions(this)) View.GONE else View.VISIBLE
        binding.etUrlInput.setText(savedInstanceState?.getString("url") ?: source.getSavedUrl().orEmpty())
        val length = binding.etUrlInput.length()
        binding.etUrlInput.setSelection(savedInstanceState?.getInt("start", length)?.coerceIn(0, length) ?: length,
            savedInstanceState?.getInt("end", length)?.coerceIn(0, length) ?: length)
        binding.tvStatus.text = if (savedInstanceState?.getBoolean("busy") == true) getString(R.string.url_ready)
            else savedInstanceState?.getString("status") ?: getString(R.string.url_ready)
        binding.urlBack.setOnClickListener { back() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { back() }
        })
        binding.btnStartStreaming.setOnClickListener { submit() }
        binding.urlManageSources.setOnClickListener {
            if (!busy) { setBusy(true); startActivity(UnifiedSourcesActivity.intent(this, binding.etUrlInput.text.toString())) }
        }
        binding.urlSearchSources.setOnClickListener {
            startActivity(com.beswatch.app.ui.catalog.SourceSearchActivity.intent(this))
        }
        binding.etUrlInput.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { submit(); true } else false
        }
        binding.urlHistoryRetry.setOnClickListener { failedDelete?.let { deleteHistory(it) } ?: refreshHistory() }
        refreshHistory()
    }
    private fun back() {
        if ((binding.urlHistoryItems.adapter as? SubmittedUrlAdapter)?.closeActions() == true) return
        cancelPending(); finish()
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
        val httpsUrl = DirectWebPlayerActivity.validHttpsUrl(submitted)
        val archiveWebPage = archiveHttpsPage(submitted)
        // Temporary DIRECT-PLAY-007 path: an explicitly authorized direct media URL is
        // handed to the native Media3 player before Archive host classification can reject it.
        if (httpsUrl != null && DirectWebPlayerActivity.isDirectMediaUrl(httpsUrl)) {
            val recorded = history.add(httpsUrl)
            if (recorded.isSuccess) refreshHistory()
            val player = VideoPlayerActivity.streamIntent(this, httpsUrl)
            if (player == null) {
                binding.tvStatus.setText(R.string.url_invalid)
                return
            }
            setBusy(true)
            startActivity(player)
            return
        }
        if (match == ArchiveSourceMatch.INVALID_ARCHIVE && !archiveWebPage ||
            match == ArchiveSourceMatch.OTHER && httpsUrl == null
        ) {
            binding.tvStatus.setText(
                if (match == ArchiveSourceMatch.INVALID_ARCHIVE) {
                    R.string.archive_invalid_source
                } else {
                    R.string.url_invalid
                },
            )
            return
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
        val directUrl = httpsUrl ?: run {
            binding.tvStatus.setText(R.string.url_invalid)
            return
        }
        if (DirectWebPlayerActivity.isDirectMediaUrl(directUrl)) {
            val player = VideoPlayerActivity.streamIntent(this, directUrl)
            if (player == null) {
                binding.tvStatus.setText(R.string.url_invalid)
                return
            }
            setBusy(true)
            startActivity(player)
            return
        }
        val webPlayer = DirectWebPlayerActivity.intent(this, directUrl)
        if (webPlayer == null) {
            binding.tvStatus.setText(R.string.url_invalid)
            return
        }
        setBusy(true)
        startActivity(webPlayer)
    }
    private fun archiveHttpsPage(raw: String): Boolean = runCatching {
        val uri = java.net.URI(raw.trim())
        val path = uri.path.orEmpty()
        uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("archive.org", ignoreCase = true) &&
            (path.startsWith("/details/") || path.startsWith("/embed/"))
    }.getOrDefault(false)

    private fun refreshHistory() {
        try { showHistory(history.read()); failedDelete = null; binding.urlHistoryRetry.visibility = View.GONE }
        catch (_: Exception) { binding.tvStatus.setText(R.string.url_history_error); binding.urlHistoryRetry.visibility = View.VISIBLE }
    }
    private fun showHistory(items: List<String>) {
        if (binding.urlHistoryItems.adapter != null && historyItems == items) return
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
                    if (token == focusGeneration && !isFinishing) {
                        val row = binding.urlHistoryItems.findViewHolderForAdapterPosition(next)?.itemView
                        val delete = row?.findViewById<View>(R.id.urlHistoryDelete)
                        (delete?.takeIf { it.isFocusable } ?: row?.findViewById(R.id.urlHistoryMore))?.requestFocus()
                    }
                }
                binding.urlHistoryItems.requestLayout()
            }
        }
    }
    override fun onUserInteraction() { focusGeneration++; super.onUserInteraction() }
    override fun onResume() { super.onResume(); refreshHistory() }
    override fun onStop() { (binding.urlHistoryItems.adapter as? SubmittedUrlAdapter)?.closeActions(); cancelPending(); focusGeneration++; super.onStop() }
    override fun onDestroy() { binding.urlHistoryItems.adapter = null; cancelPending(); super.onDestroy() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("url", binding.etUrlInput.text.toString()); outState.putInt("start", binding.etUrlInput.selectionStart); outState.putInt("end", binding.etUrlInput.selectionEnd)
        outState.putString("status", binding.tvStatus.text.toString()); super.onSaveInstanceState(outState)
        outState.putBoolean("busy", busy)
    }
}
