package com.beswatch.app.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.catalog.ContentCategory
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSources
import com.beswatch.app.data.catalog.RegisteredSource
import com.beswatch.app.data.catalog.SourceAnalyzer
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.TechnicalSourceDetector
import com.beswatch.app.data.catalog.DetectedSourceKind
import com.beswatch.app.data.web.SiteSource
import com.beswatch.app.data.web.SiteSourceFactory
import com.beswatch.app.data.web.SiteSourceStore
import com.beswatch.app.ui.archive.ArchiveCatalogActivity
import kotlinx.coroutines.runBlocking

/**
 * Single production-facing Kaynaklar screen. Legacy M3U/Archive rows and WEB SITE_SOURCE rows are
 * merged for presentation while their storage remains separate. No technical type is requested
 * from the user; it is detected from the URL/content before saving.
 */
class UnifiedSourcesActivity : Activity() {
    private lateinit var legacyStore: SourceRegistryStore
    private lateinit var siteStore: SiteSourceStore
    private lateinit var content: LinearLayout
    private lateinit var statusView: TextView
    private var filter = SourceFilter.ALL

    private enum class SourceFilter { ALL, MOVIE, SERIES, VIDEO, ENABLED, DISABLED }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        legacyStore = SourceRegistryStore(this)
        siteStore = SiteSourceStore(this)
        setContentView(buildRoot())
        render()
        intent.getStringExtra(EXTRA_URL)?.takeIf { it.isNotBlank() }?.let { showAddDialog(null, it) }
    }

    private fun buildRoot(): ScrollView {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(10, 10, 10)) }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 40)
        }
        scroll.addView(content)
        return scroll
    }

    private fun render() {
        content.removeAllViews()
        content.addView(text("Kaynaklar", 28f, Color.WHITE, true))
        content.addView(text("Film, dizi ve video kaynaklarını buradan yönet.", 15f, Color.LTGRAY))
        content.addView(space(10))
        content.addView(button("+ Kaynak Ekle") { showAddDialog(null) })
        content.addView(space(10))
        content.addView(filterRow())
        statusView = text("", 13f, Color.LTGRAY)
        content.addView(statusView)
        content.addView(space(8))

        val legacy = runCatching { legacyStore.read() }.getOrDefault(emptyList())
        val sites = runCatching { siteStore.read() }.getOrDefault(emptyList())
        val visibleLegacy = legacy.filter { matches(it.enabled, it.categories) }
        val visibleSites = sites.filter { matches(it.enabled, it.contentCategories) }
        if (visibleLegacy.isEmpty() && visibleSites.isEmpty()) {
            content.addView(text("Bu filtrede kaynak yok.", 16f, Color.LTGRAY))
            statusView.text = "Kaynaklar: ${legacy.size} yerel + ${sites.size} WEB"
            return
        }
        statusView.text = "Kaynaklar: ${legacy.size} yerel + ${sites.size} WEB · ${visibleLegacy.size + visibleSites.size} gösteriliyor"
        sites.filter { it in visibleSites }.forEach { content.addView(siteCard(it)) }
        legacy.filter { it in visibleLegacy }.forEach { content.addView(legacyCard(it)) }
    }

    private fun matches(enabled: Boolean, categories: Set<ContentCategory>): Boolean = when (filter) {
        SourceFilter.ALL -> true
        SourceFilter.MOVIE -> ContentCategory.MOVIE in categories
        SourceFilter.SERIES -> ContentCategory.TV_SERIES in categories
        SourceFilter.VIDEO -> ContentCategory.VIDEO in categories
        SourceFilter.ENABLED -> enabled
        SourceFilter.DISABLED -> !enabled
    }

    private fun filterRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
        }
        listOf(
            SourceFilter.ALL to "Tümü",
            SourceFilter.MOVIE to "Filmler",
            SourceFilter.SERIES to "Diziler",
            SourceFilter.VIDEO to "Videolar",
            SourceFilter.ENABLED to "Etkin",
            SourceFilter.DISABLED to "Devre Dışı",
        ).forEach { (kind, label) ->
            row.addView(Button(this).apply {
                text = label
                isFocusable = true
                isSelected = filter == kind
                background = focusableBackground(filter == kind)
                setTextColor(Color.WHITE)
                setOnClickListener {
                    filter = kind
                    render()
                }
            })
        }
        return android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun siteCard(site: SiteSource): LinearLayout {
        val card = card()
        card.addView(text(safeName(site.siteName, site.baseUrl), 20f, Color.WHITE, true))
        card.addView(urlText(site.baseUrl))
        card.addView(text(categoryText(site.contentCategories), 13f, Color.rgb(240, 180, 80)))
        card.addView(text(
            "Durum: ${if (site.enabled) "Etkin" else "Pasif"}   |   " +
                "Keşif: ${site.discoveryCapability.name}   |   " +
                "Oynatma: ${site.playerCapabilities.joinToString { it.name }}",
            13f,
            Color.LTGRAY,
        ))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Düzenle") { showAddDialog(site) })
        actions.addView(button(if (site.enabled) "Pasifleştir" else "Etkinleştir") {
            siteStore.setEnabled(site.sourceId, !site.enabled).onSuccess { render() }
        })
        actions.addView(button("Sil") {
            showDark(
                AlertDialog.Builder(this)
                    .setMessage("${safeName(site.siteName, site.baseUrl)} sitesi silinsin mi?\n\nFilm Kaynakları'ndaki keşfedilmiş film sayfaları silinmez.")
                    .setPositiveButton("Sil") { _, _ ->
                        siteStore.delete(site.sourceId).onSuccess { render() }
                    }
                    .setNegativeButton("Vazgeç", null),
            )
        })
        actions.addView(button("Bağlantıyı Kontrol Et") {
            statusView.text = "Bağlantı kontrolü: ${site.baseUrl}"
        })
        card.addView(actionScroll(actions))
        return card
    }

    private fun legacyCard(row: RegisteredSource): LinearLayout {
        val card = card()
        val name = safeName(row.displayName, fallbackLegacyName(row.source.provider))
        card.addView(text(name, 20f, Color.WHITE, true))
        card.addView(urlText(row.source.url))
        if (row.categories.isEmpty()) {
            card.addView(text("Kategori seçilmedi — inceleme gerekli", 13f, Color.rgb(240, 180, 80)))
        } else {
            card.addView(text(categoryText(row.categories), 13f, Color.rgb(240, 180, 80)))
        }
        val state = if (row.enabled) "Etkin" else "Pasif"
        val count = row.count?.let { " · $it içerik" } ?: " · analiz edilmedi"
        card.addView(text("Durum: $state$count · Oynatma ayrıca doğrulanır", 13f, Color.LTGRAY))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("Düzenle") { editLegacy(row) })
        actions.addView(button(if (row.enabled) "Pasifleştir" else "Etkinleştir") {
            legacyStore.setEnabled(row.source.key, !row.enabled).onSuccess { render() }
        })
        actions.addView(button("Sil") {
            showDark(
                AlertDialog.Builder(this)
                    .setMessage("${safeName(row.displayName, fallbackLegacyName(row.source.provider))} silinsin mi?")
                    .setPositiveButton("Sil") { _, _ ->
                        legacyStore.remove(row.source.key).onSuccess { render() }
                    }
                    .setNegativeButton("Vazgeç", null),
            )
        })
        contentIntent(row)?.let { intent ->
            actions.addView(button("İçeriği Gör") { startActivity(intent) })
        }
        if (row.source.provider in setOf(HomeProvider.ARCHIVE, HomeProvider.M3U, HomeProvider.TILVIDS)) {
            actions.addView(button("Analiz Et") { analyzeLegacy(row) })
        }
        card.addView(actionScroll(actions))
        return card
    }

    private fun contentIntent(row: RegisteredSource): Intent? = when (row.source.provider) {
        HomeProvider.ARCHIVE -> ArchiveCatalogActivity.intent(this)
        HomeProvider.M3U, HomeProvider.HLS, HomeProvider.TILVIDS -> SourceResultsActivity.intent(this, row.source.url)
        HomeProvider.WEB -> null
    }

    private fun analyzeLegacy(row: RegisteredSource) {
        val name = safeName(row.displayName, fallbackLegacyName(row.source.provider))
        statusView.text = "$name analiz ediliyor…"
        Thread {
            val result = runCatching { runBlocking { SourceAnalyzer().analyze(row.source) } }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.fold(
                    onSuccess = { count ->
                        legacyStore.analyzed(row.source.key, row.source.revision, count).fold(
                            onSuccess = {
                                statusView.text = "$name · $count içerik"
                                render()
                            },
                            onFailure = { statusView.text = "Analiz kaydedilemedi: ${it.message}" },
                        )
                    },
                    onFailure = { error ->
                        val kind = (error as? ArchiveFailure)?.kind?.name ?: "NETWORK"
                        legacyStore.analyzed(row.source.key, row.source.revision, null, kind)
                        statusView.text = "$name analiz edilemedi · $kind"
                        render()
                    },
                )
            }
        }.start()
    }

    private fun editLegacy(row: RegisteredSource) {
        val name = EditText(this).apply {
            setText(cleanName(row.displayName))
            hint = "Kaynak adı"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            backgroundTintList = ColorStateList.valueOf(ACCENT)
        }
        val categoryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val selected = row.categories.toMutableSet()
        ContentCategory.entries.forEach { category ->
            categoryRow.addView(Button(this).apply {
                text = label(category)
                isSelected = category in selected
                background = focusableBackground(category in selected)
                setTextColor(Color.WHITE)
                setOnClickListener {
                    if (category in selected) selected.remove(category) else selected.add(category)
                    isSelected = category in selected
                    background = focusableBackground(category in selected)
                }
            })
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 0)
            addView(name)
            addView(text("İçerik kategorileri", 13f, Color.LTGRAY))
            addView(categoryRow)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Kaynağı Düzenle")
            .setView(form)
            .setPositiveButton("Kaydet") { _, _ ->
                legacyStore.setPresentation(row.source.key, name.text.toString(), selected).onSuccess { render() }
            }
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener { styleDialog(dialog) }
        dialog.show()
    }

    private fun showAddDialog(existing: SiteSource?, initialUrl: String? = null) {
        val name = EditText(this).apply {
            hint = "Kaynak adı"
            setSingleLine(true)
            setText(cleanName(existing?.siteName))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            backgroundTintList = ColorStateList.valueOf(ACCENT)
        }
        val url = EditText(this).apply {
            hint = "https://site.example"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setText(existing?.baseUrl ?: initialUrl.orEmpty())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            backgroundTintList = ColorStateList.valueOf(ACCENT)
        }
        val categories = existing?.contentCategories?.toMutableSet() ?: mutableSetOf()
        val categoryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ContentCategory.entries.forEach { category ->
            categoryRow.addView(Button(this).apply {
                text = label(category)
                setTextColor(Color.WHITE)
                background = focusableBackground(category in categories)
                setOnClickListener {
                    if (category in categories) categories.remove(category) else categories.add(category)
                    background = focusableBackground(category in categories)
                }
            })
        }
        val status = text("", 13f, Color.LTGRAY)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 0)
            addView(name)
            addView(url)
            addView(text("İçerik kategorileri (en az birini seçin)", 13f, Color.LTGRAY))
            addView(categoryRow)
            addView(status)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Kaynak Ekle" else "Siteyi Düzenle")
            .setView(form)
            .setPositiveButton("Kaydet", null)
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener {
            styleDialog(dialog)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val sourceName = name.text.toString().trim()
                val rawUrl = url.text.toString().trim()
                if (sourceName.isEmpty() || rawUrl.isEmpty()) {
                    status.text = "Kaynak adı ve adresi zorunlu."
                    return@setOnClickListener
                }
                if (categories.isEmpty()) {
                    status.text = "En az bir içerik kategorisi seçin."
                    return@setOnClickListener
                }
                status.text = "Kaynak biçimi doğrulanıyor…"
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                Thread {
                    val kind = TechnicalSourceDetector.detect(rawUrl)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        when (kind) {
                            DetectedSourceKind.WEB -> {
                                SiteSourceFactory.fromUrl(rawUrl).fold(
                                    onSuccess = { parsed ->
                                        if (existing != null && existing.sourceId != parsed.sourceId) {
                                            siteStore.delete(existing.sourceId)
                                        }
                                        siteStore.upsert(
                                            parsed.copy(siteName = sourceName, contentCategories = categories),
                                        ).onSuccess {
                                            dialog.dismiss()
                                            render()
                                        }.onFailure {
                                            status.text = "Kaydedilemedi: ${it.message}"
                                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                        }
                                    },
                                    onFailure = {
                                        status.text = it.message ?: "Site adresi geçersiz."
                                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                    },
                                )
                            }
                            DetectedSourceKind.M3U, DetectedSourceKind.HLS, DetectedSourceKind.ARCHIVE -> {
                                val source = HomeSources.fromUrl(rawUrl)
                                if (source == null) {
                                    status.text = "Kaynak biçimi doğrulanamadı."
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                    return@runOnUiThread
                                }
                                legacyStore.confirmUnanalyzed(source, sourceName, categories).fold(
                                    onSuccess = {
                                        dialog.dismiss()
                                        render()
                                    },
                                    onFailure = {
                                        status.text = "Kaydedilemedi: ${it.message}"
                                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                    },
                                )
                            }
                            DetectedSourceKind.UNKNOWN -> {
                                status.text = "Kaynak biçimi doğrulanamadı. M3U/Archive/HTML erişimini kontrol edin."
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                            }
                        }
                    }
                }.start()
            }
        }
        dialog.show()
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.rgb(28, 28, 28))
        setPadding(18, 14, 18, 14)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = 12 }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 4, 0, 4)
        }

    private fun urlText(value: String): TextView = text(value, 13f, Color.LTGRAY).apply {
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun actionScroll(actions: LinearLayout): HorizontalScrollView =
        HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(actions)
        }

    private fun safeName(raw: String?, fallback: String): String = cleanName(raw) ?: fallback

    private fun cleanName(raw: String?): String? = raw?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", true)
    }

    private fun fallbackLegacyName(provider: HomeProvider): String = when (provider) {
        HomeProvider.ARCHIVE -> "Internet Archive"
        HomeProvider.M3U -> "M3U Listesi"
        HomeProvider.HLS -> "HLS Kaynağı"
        HomeProvider.TILVIDS -> "Tilvids"
        HomeProvider.WEB -> "Web Kaynağı"
    }

    private fun space(dp: Int): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, (dp * resources.displayMetrics.density).toInt()) }

    private fun button(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isFocusable = true
        setTextColor(Color.WHITE)
        background = focusableBackground(false)
        setOnClickListener { action() }
    }

    private fun focusableBackground(selected: Boolean): StateListDrawable {
        fun shape(color: Int, stroke: Int = 0) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = 8f * resources.displayMetrics.density
            if (stroke > 0) setStroke(stroke, ACCENT)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(if (selected) ACCENT else Color.rgb(70, 70, 70), 3))
            addState(intArrayOf(android.R.attr.state_selected), shape(ACCENT))
            addState(intArrayOf(), shape(if (selected) ACCENT else Color.rgb(52, 52, 52)))
        }
    }

    private fun styleDialog(dialog: AlertDialog) {
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.rgb(24, 24, 24)))
        dialog.findViewById<TextView>(android.R.id.title)?.setTextColor(Color.WHITE)
        dialog.findViewById<TextView>(resources.getIdentifier("alertTitle", "id", "android"))
            ?.setTextColor(Color.WHITE)
        dialog.findViewById<TextView>(android.R.id.message)?.setTextColor(Color.LTGRAY)
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL).forEach { which ->
            dialog.getButton(which)?.setTextColor(ACCENT)
        }
    }

    private fun showDark(builder: AlertDialog.Builder): AlertDialog {
        val dialog = builder.create()
        dialog.setOnShowListener { styleDialog(dialog) }
        dialog.show()
        return dialog
    }

    private fun label(category: ContentCategory): String = when (category) {
        ContentCategory.MOVIE -> "Film"
        ContentCategory.TV_SERIES -> "Dizi"
        ContentCategory.VIDEO -> "Video"
    }

    private fun categoryText(categories: Set<ContentCategory>): String =
        if (categories.isEmpty()) "Kategori seçilmedi" else categories.joinToString(" · ") { label(it) }

    companion object {
        private const val ACCENT = -0x1AF6EC // 0xFFE50914
        const val EXTRA_URL = "source.registry.url"
        fun intent(context: android.content.Context, prefillUrl: String? = null): Intent =
            Intent(context, UnifiedSourcesActivity::class.java).putExtra(EXTRA_URL, prefillUrl)
    }
}
