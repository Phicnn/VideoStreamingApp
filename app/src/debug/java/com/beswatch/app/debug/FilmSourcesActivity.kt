package com.beswatch.app.debug

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.beswatch.app.data.tmdb.TmdbMovie
import com.beswatch.app.data.web.FilmSource
import com.beswatch.app.data.web.FilmSourceContract
import com.beswatch.app.data.web.FilmSourceStore
import com.beswatch.app.data.web.FilmSourceValidator
import com.beswatch.app.data.web.PlaybackStrategies
import com.beswatch.app.data.web.PlaybackStrategy
import com.beswatch.app.data.web.WebPageCatalog
import com.beswatch.app.data.web.WebProviderProfile
import com.beswatch.app.data.web.WebProviders

/**
 * Debug-only source manager/selector. It has no film-specific constants: movie identity arrives
 * from the TMDb details intent, and every URL is checked against an explicit provider profile.
 */
class FilmSourcesActivity : Activity() {
    private lateinit var store: FilmSourceStore
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private lateinit var add: Button
    private var movie: TmdbMovie? = null
    private var selectMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        movie = readMovie() ?: run {
            finish()
            return
        }
        selectMode = intent.getStringExtra(FilmSourceContract.EXTRA_MODE) == FilmSourceContract.MODE_SELECT
        store = FilmSourceStore(this)
        setContentView(buildRoot())
        if (!selectMode) {
            runCatching { store.seedLegacy(resources, System.currentTimeMillis()) }
        }
        render()
    }

    private fun buildRoot(): ScrollView {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(14, 14, 14)) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 40)
        }
        scroll.addView(content)
        val title = TextView(this).apply {
            text = if (selectMode) "Kaynak Seç" else "Film Kaynakları"
            setTextColor(Color.WHITE)
            textSize = 24f
            setPadding(0, 0, 0, 6)
        }
        content.addView(title)
        content.addView(TextView(this).apply {
            text = "${movie?.title} (${movie?.year})"
            setTextColor(Color.LTGRAY)
            textSize = 16f
            setPadding(0, 0, 0, 12)
        })
        status = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 14f
            setPadding(0, 0, 0, 12)
        }
        content.addView(status)
        add = Button(this).apply {
            text = getString(com.beswatch.app.R.string.tmdb_sources_add)
            isFocusable = true
            setOnClickListener { showEditor(null) }
            if (selectMode) visibility = android.view.View.GONE
        }
        content.addView(add)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 12, 0, 12)
        }
        content.addView(list)
        content.addView(Button(this).apply {
            text = "Siteleri Yönet"
            isFocusable = true
            setOnClickListener {
                startActivity(Intent(this@FilmSourcesActivity, SiteSourcesActivity::class.java))
            }
            if (selectMode) visibility = android.view.View.GONE
        })
        content.addView(Button(this).apply {
            text = "Kapat"
            isFocusable = true
            setOnClickListener { finish() }
        })
        return scroll
    }

    private fun render() {
        val value = movie ?: return
        val sources = store.forMovie(value.id)
        list.removeAllViews()
        status.text = when {
            sources.isEmpty() -> getString(com.beswatch.app.R.string.tmdb_sources_none)
            selectMode -> "Oynatılabilir kaynak seçin. Doğrulanmamış kaynaklar kapalıdır."
            else -> "${sources.size} kaynak. Film eşleşmesi, kullanıcı onayı ve teknik gözlem ayrı tutulur; " +
                "cross-origin video ilerlemesi otomatik gözlenemez."
        }
        sources.forEach { source -> list.addView(sourceRow(source)) }
    }

    private fun sourceRow(source: FilmSource): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(32, 32, 32))
            setPadding(16, 12, 16, 12)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = 10 }
        }
        row.addView(TextView(this).apply {
            text = source.providerName
            setTextColor(Color.WHITE)
            textSize = 18f
        })
        row.addView(TextView(this).apply {
            text = source.pageUrl
            setTextColor(Color.LTGRAY)
            textSize = 12f
        })
        row.addView(TextView(this).apply {
            text = "FILM_MATCH_VERIFIED: ${if (source.filmMatchVerified) "PASS" else "NOT VERIFIED"}   |   " +
                "PLAYBACK_USER_CONFIRMED: ${if (source.playbackUserConfirmed) "PASS" else "NOT RUN"}   |   " +
                "PLAYBACK_TECHNICALLY_CONFIRMED: ${if (source.playbackTechnicallyConfirmed) "PASS" else "NOT OBSERVED"}"
            setTextColor(if (source.playbackUserConfirmed) Color.rgb(120, 220, 140) else Color.rgb(230, 190, 100))
            textSize = 13f
            setPadding(0, 4, 0, 4)
        })
        row.addView(TextView(this).apply {
            text = "Oynatma yöntemi: ${WebProviders.byId(source.providerId)?.let { PlaybackStrategies.choose(it) } ?: PlaybackStrategy.UNSUPPORTED}"
            setTextColor(Color.LTGRAY)
            textSize = 12f
        })
        row.addView(TextView(this).apply {
            text = "Kaynak: ${source.origin.name}" + (source.discoveryMethod?.let { " · $it" } ?: "")
            setTextColor(Color.GRAY)
            textSize = 11f
        })
        row.addView(TextView(this).apply {
            text = "Kaynak kimliği: ${source.id}"
            setTextColor(Color.GRAY)
            textSize = 11f
        })
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, 8, 0, 0)
        }
        if (selectMode) {
            actions.addView(button(if (source.playbackUserConfirmed) "Oynat" else "Kullanıcı doğrulaması yok") {
                if (source.filmMatchVerified && source.playbackUserConfirmed) {
                    setResult(
                        RESULT_OK,
                        Intent().putExtra(FilmSourceContract.RESULT_SOURCE_ID, source.id),
                    )
                    finish()
                }
            }.apply { isEnabled = source.filmMatchVerified && source.playbackUserConfirmed })
        } else {
            actions.addView(button("Düzenle") { showEditor(source) })
            actions.addView(button("Sil") { delete(source) })
            if (source.filmMatchVerified && !source.playbackUserConfirmed) {
                actions.addView(button("Oynatımı test et") { testPlayback(source) })
                actions.addView(button("Oynatımı doğruladım (kullanıcı)") { markPlayback(source) })
            }
        }
        row.addView(actions)
        return row
    }

    private fun button(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun delete(source: FilmSource) {
        AlertDialog.Builder(this)
            .setMessage("${source.providerName} kaynağı silinsin mi?")
            .setPositiveButton("Sil") { _, _ ->
                store.delete(source.id).onSuccess { render() }.onFailure {
                    Toast.makeText(this, "Silinemedi: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun markPlayback(source: FilmSource) {
        store.markPlaybackUserConfirmed(source.id, System.currentTimeMillis())
            .onSuccess { render() }
            .onFailure { Toast.makeText(this, "Kaydedilemedi: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    private fun testPlayback(source: FilmSource) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setClassName(packageName, "com.beswatch.app.debug.WebViewPrototypeActivity")
            putExtra("webview.sourceId", source.id)
            putExtra("webview.providerId", source.providerId)
            putExtra("webview.tmdbId", source.tmdbId)
            putExtra("webview.url", source.pageUrl)
            putExtra("webview.playerOnly", true)
        }
        startActivity(intent)
    }

    private fun showEditor(existing: FilmSource?) {
        val value = movie ?: return
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 0)
        }
        val providerSpinner = Spinner(this)
        providerSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            WebProviders.all.map { it.name },
        )
        if (existing != null) {
            val index = WebProviders.all.indexOfFirst { it.id == existing.providerId }.coerceAtLeast(0)
            providerSpinner.setSelection(index)
            providerSpinner.isEnabled = false
        }
        form.addView(TextView(this).apply { text = "Sağlayıcı"; setTextColor(Color.DKGRAY) })
        form.addView(providerSpinner)
        val url = EditText(this).apply {
            hint = "https://.../film/..."
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setText(existing?.pageUrl.orEmpty())
        }
        form.addView(TextView(this).apply { text = "Film sayfası URL'si"; setTextColor(Color.DKGRAY) })
        form.addView(url)
        val validation = TextView(this).apply {
            setTextColor(Color.DKGRAY)
            textSize = 13f
            setPadding(0, 8, 0, 8)
        }
        form.addView(validation)
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Kaynak Ekle" else "Kaynağı Düzenle")
            .setView(form)
            .setPositiveButton("Doğrula ve Kaydet", null)
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val provider = WebProviders.all.getOrNull(providerSpinner.selectedItemPosition) ?: return@setOnClickListener
                val canonical = provider.sanitizePageUrl(url.text.toString())
                if (canonical == null) {
                    validation.text = "URL bu sağlayıcının HTTPS /film/ adresi değil."
                    return@setOnClickListener
                }
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                validation.text = "Doğrulanıyor..."
                Thread {
                    val legacy = WebPageCatalog.fromResources(resources)
                        .firstOrNull { it.tmdbId == value.id && it.pageUrl == canonical }
                    val result = if (legacy != null) {
                        true to "FILM_MATCH_VERIFIED (legacy)"
                    } else {
                        val checked = FilmSourceValidator().validate(value, provider, canonical)
                        checked.ok to checked.message
                    }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (!result.first) {
                            validation.text = result.second
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                            return@runOnUiThread
                        }
                        val now = System.currentTimeMillis()
                        val keepPlayback = existing != null &&
                            existing.providerId == provider.id &&
                            existing.pageUrl == canonical &&
                            existing.filmMatchVerified
                        val updated = FilmSource(
                            tmdbId = value.id,
                            title = value.title,
                            year = value.year,
                            providerId = provider.id,
                            providerName = provider.name,
                            pageUrl = canonical,
                            filmMatchVerified = true,
                            playbackUserConfirmed = keepPlayback && existing?.playbackUserConfirmed == true,
                            playbackTechnicallyConfirmed = keepPlayback && existing?.playbackTechnicallyConfirmed == true,
                            lastVerifiedAt = now,
                            origin = existing?.origin ?: com.beswatch.app.data.web.FilmSourceOrigin.MANUAL,
                            discoveryMethod = existing?.discoveryMethod,
                        )
                        store.upsert(updated)
                            .onSuccess {
                                validation.text = result.second
                                dialog.dismiss()
                                render()
                            }
                            .onFailure {
                                validation.text = "Kaydedilemedi: ${it.message}"
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                            }
                    }
                }.start()
            }
        }
        dialog.show()
    }

    private fun readMovie(): TmdbMovie? {
        val id = intent.getIntExtra(FilmSourceContract.EXTRA_TMDB_ID, 0)
        val title = intent.getStringExtra(FilmSourceContract.EXTRA_TITLE).orEmpty()
        val original = intent.getStringExtra(FilmSourceContract.EXTRA_ORIGINAL_TITLE).orEmpty()
        val year = intent.getStringExtra(FilmSourceContract.EXTRA_YEAR).orEmpty()
        if (id <= 0 || title.isBlank() || !year.matches(Regex("[0-9]{4}"))) return null
        return TmdbMovie(
            id = id,
            title = title,
            originalTitle = original,
            year = year,
            overview = null,
            rating = null,
            voteCount = 0,
            genres = emptyList(),
            cast = emptyList(),
            directors = emptyList(),
            posterUrl = null,
            backdropUrl = null,
        )
    }
}
