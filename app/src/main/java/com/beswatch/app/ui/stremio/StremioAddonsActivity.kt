package com.beswatch.app.ui.stremio

import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.beswatch.app.R
import com.beswatch.app.data.stremio.StremioAddon
import com.beswatch.app.data.stremio.StremioAddonStore
import com.beswatch.app.data.stremio.StremioClient
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.StremioPlaybackSupport
import com.beswatch.app.databinding.ActivityStremioAddonsBinding
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

/** Minimal TV-friendly add-on manager; only user-entered manifest/stream requests. */
open class StremioAddonsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityStremioAddonsBinding
    private lateinit var store: StremioAddonStore
    private val client by lazy { createClient() }
    private var filter = "all"
    private var validationJob: Job? = null
    private var validationGeneration = 0

    /** Keeps HTTP behavior testable without a new network dependency or data-source changes. */
    protected open fun createClient(): StremioClient = StremioClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StremioPlaybackSupport.initialize(this)
        binding = ActivityStremioAddonsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        store = StremioAddonStore(this)
        binding.stremioBack.setOnClickListener { finish() }
        binding.stremioAdd.setOnClickListener { editAddon(null) }
        binding.stremioAnimeCatalog.setOnClickListener { openAnimeCatalog() }
        binding.stremioFilterAll.setOnClickListener { setFilter("all") }
        binding.stremioFilterFilm.setOnClickListener { setFilter("movie") }
        binding.stremioFilterSeries.setOnClickListener { setFilter("series") }
        binding.stremioFilterAnime.setOnClickListener { setFilter("anime") }
        binding.stremioFilterSubtitles.setOnClickListener { setFilter("subtitles") }
        render()
    }

    private fun setFilter(value: String) {
        filter = value
        render()
    }

    private data class AnimeProvider(val url: String, val manifest: StremioManifest)

    private fun openAnimeCatalog() {
        val candidates = store.read().filter { it.enabled && it.hasCatalog && it.hasAnime }
        binding.stremioStatus.setText(R.string.stremio_status_fetching)
        lifecycleScope.launch {
            // A broken provider must not prevent other installed providers from opening.
            val providers = supervisorScope {
                candidates.map { addon ->
                    async(Dispatchers.IO) {
                        runCatching {
                            val manifest = client.fetchManifest(addon.url)
                            if (manifest.animeCatalogs.isEmpty()) null else AnimeProvider(addon.url, manifest)
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            when (providers.size) {
                0 -> binding.stremioStatus.setText(R.string.anime_no_provider)
                1 -> startActivity(AnimeCatalogActivity.intent(this@StremioAddonsActivity, providers.single().url))
                else -> AlertDialog.Builder(this@StremioAddonsActivity)
                    .setTitle(R.string.anime_source_picker)
                    .setItems(providers.map { it.manifest.name }.toTypedArray()) { _, index ->
                        startActivity(AnimeCatalogActivity.intent(this@StremioAddonsActivity, providers[index].url))
                    }
                    .setNegativeButton(R.string.stremio_cancel, null)
                    .show()
            }
        }
    }

    private fun filterAddons(addons: List<StremioAddon>): List<StremioAddon> = when (filter) {
        "movie" -> addons.filter { it.types.contains("movie") }
        "series" -> addons.filter { it.types.contains("series") }
        "anime" -> addons.filter { it.hasAnime }
        "subtitles" -> addons.filter { it.hasSubtitles }
        else -> addons
    }

    private fun render() {
        binding.stremioList.removeAllViews()
        val all = store.read()
        val addons = filterAddons(all)
        if (all.isEmpty()) {
            binding.stremioStatus.setText(R.string.stremio_empty)
            return
        }
        binding.stremioStatus.text = getString(R.string.stremio_count, addons.size, all.size)
        if (addons.isEmpty()) return
        for (addon in addons) binding.stremioList.addView(row(addon))
    }

    private fun row(addon: StremioAddon): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 8)
        }
        val label = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "${addon.name} (${addon.host})\n" +
                getString(R.string.stremio_row_detail, addon.types.joinToString(","), addon.resources.joinToString(",")) +
                "\n" + getString(R.string.stremio_capabilities, addon.resources.joinToString(",")) +
                "\nidPrefixes: ${addon.idPrefixes.joinToString(",").ifBlank { "-" }} · " +
                if (addon.enabled) getString(R.string.stremio_status_enabled) else getString(R.string.stremio_status_disabled)
            setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.app_text_primary))
            textSize = 13f
        }
        row.addView(label)
        row.addView(actionButton(if (addon.enabled) R.string.stremio_disable else R.string.stremio_enable) {
            val saved = store.setEnabled(addon.url, !addon.enabled)
            if (saved) render() else binding.stremioStatus.setText(R.string.stremio_status_write_failed)
        })
        row.addView(actionButton(R.string.stremio_edit) { editAddon(addon) })
        row.addView(actionButton(R.string.stremio_remove) {
            val saved = store.remove(addon.url)
            if (saved) {
                binding.stremioStatus.setText(R.string.stremio_status_removed)
                render()
            } else {
                binding.stremioStatus.setText(R.string.stremio_status_write_failed)
            }
        })
        return row
    }

    private fun actionButton(labelRes: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            text = getString(labelRes)
            isFocusable = true
            minWidth = 0
            setOnClickListener { onClick() }
        }

    private fun editAddon(existing: StremioAddon?) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            hint = getString(R.string.stremio_status_add)
            setText(existing?.url.orEmpty())
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.stremio_add_dialog_title else R.string.stremio_edit_dialog_title)
            .setView(input)
            .setNegativeButton(R.string.stremio_cancel, null)
            .setPositiveButton(
                if (existing == null) R.string.stremio_add_confirm else R.string.stremio_edit_confirm,
                null,
            )
            .create()
        // This child belongs to both the form and the Activity lifecycle, not only the Activity.
        val formJob = Job(lifecycleScope.coroutineContext[Job])
        dialog.setOnDismissListener { formJob.cancel() }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!dialog.isShowing) return@setOnClickListener
                val url = input.text.toString()
                val generation = ++validationGeneration
                validationJob?.cancel()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                binding.stremioStatus.setText(R.string.stremio_status_fetching)
                val request = lifecycleScope.launch(formJob, start = CoroutineStart.LAZY) {
                    try {
                        val manifest = withContext(Dispatchers.IO) {
                            runCatching { client.fetchManifest(url) }.getOrNull()
                        }
                        if (!dialog.isShowing || generation != validationGeneration) return@launch
                        if (manifest == null) {
                            binding.stremioStatus.setText(R.string.stremio_status_invalid)
                            return@launch
                        }
                        val normalized = StremioAddonStore.normalizeBaseUrl(url) ?: run {
                            binding.stremioStatus.setText(R.string.stremio_status_invalid)
                            return@launch
                        }
                        // The dialog and this exact validation must still be active before mutation.
                        if (!dialog.isShowing || generation != validationGeneration) return@launch
                        val saved = store.addOrReplace(
                            StremioAddon(
                                url = normalized,
                                id = manifest.id,
                                name = manifest.name,
                                version = manifest.version,
                                types = manifest.types,
                                resources = manifest.resources,
                                idPrefixes = manifest.idPrefixes,
                                enabled = true,
                            ),
                        )
                        if (!saved) {
                            binding.stremioStatus.setText(R.string.stremio_status_write_failed)
                            return@launch
                        }
                        dialog.dismiss()
                        binding.stremioStatus.setText(R.string.stremio_status_added)
                        render()
                    } finally {
                        if (dialog.isShowing && generation == validationGeneration) {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                        }
                    }
                }
                validationJob = request
                request.start()
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus()
        }
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus()
    }
}
