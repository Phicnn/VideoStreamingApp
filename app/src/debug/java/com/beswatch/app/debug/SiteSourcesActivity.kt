package com.beswatch.app.debug

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.beswatch.app.data.web.SiteDiscoveryCapability
import com.beswatch.app.data.web.SiteSource
import com.beswatch.app.data.web.SiteSourceFactory
import com.beswatch.app.data.web.SiteSourceStore

/** Debug-only SITE_SOURCE management. Unknown hosts are saved as UNSUPPORTED, never auto-trusted. */
class SiteSourcesActivity : Activity() {
    private lateinit var store: SiteSourceStore
    private lateinit var list: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SiteSourceStore(this)
        setContentView(buildRoot())
        render()
    }

    private fun buildRoot(): ScrollView {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(14, 14, 14)) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 40)
        }
        scroll.addView(content)
        content.addView(TextView(this).apply {
            text = "WEB Siteleri"
            setTextColor(Color.WHITE)
            textSize = 24f
            setPadding(0, 0, 0, 6)
        })
        content.addView(TextView(this).apply {
            text = "Yalnız site ana adresini girin. Film sayfası URL'si otomatik aranır."
            setTextColor(Color.LTGRAY)
            textSize = 14f
            setPadding(0, 0, 0, 12)
        })
        status = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }
        content.addView(status)
        content.addView(Button(this).apply {
            text = "Site Ekle"
            isFocusable = true
            setOnClickListener { showEditor(null) }
        })
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 12, 0, 12)
        }
        content.addView(list)
        content.addView(Button(this).apply {
            text = "Kapat"
            isFocusable = true
            setOnClickListener { finish() }
        })
        return scroll
    }

    private fun render() {
        val sites = store.read()
        list.removeAllViews()
        status.text = if (sites.isEmpty()) {
            "Kayıtlı site yok. Önce site ana adresini ekleyin."
        } else {
            "${sites.size}/10 site. Keşif ve oynatma yetenekleri site bazında gösterilir."
        }
        sites.forEach { site -> list.addView(siteRow(site)) }
    }

    private fun siteRow(site: SiteSource): LinearLayout {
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
            text = site.siteName
            setTextColor(Color.WHITE)
            textSize = 18f
        })
        row.addView(TextView(this).apply {
            text = site.baseUrl
            setTextColor(Color.LTGRAY)
            textSize = 12f
        })
        row.addView(TextView(this).apply {
            text = "Keşif: ${site.discoveryCapability.name}   |   " +
                "Oynatma: ${site.playerCapabilities.joinToString { it.name }}   |   " +
                "Durum: ${if (site.enabled) "AKTİF" else "PASİF"}"
            setTextColor(if (site.discoveryCapability == SiteDiscoveryCapability.UNSUPPORTED) {
                Color.rgb(230, 190, 100)
            } else {
                Color.rgb(120, 220, 140)
            })
            textSize = 13f
            setPadding(0, 4, 0, 4)
        })
        if (site.discoveryCapability == SiteDiscoveryCapability.UNSUPPORTED) {
            row.addView(TextView(this).apply {
                text = "Bu host için doğrulanmış keşif adaptörü yok; otomatik arama/yetkilendirme yapılmaz."
                setTextColor(Color.rgb(230, 190, 100))
                textSize = 12f
            })
        }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, 8, 0, 0)
        }
        actions.addView(button(if (site.enabled) "Pasifleştir" else "Etkinleştir") {
            store.setEnabled(site.sourceId, !site.enabled).onSuccess { render() }
        })
        actions.addView(button("Düzenle") { showEditor(site) })
        actions.addView(button("Sil") { delete(site) })
        row.addView(actions)
        return row
    }

    private fun button(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun delete(site: SiteSource) {
        AlertDialog.Builder(this)
            .setMessage("${site.siteName} sitesi silinsin mi? Film kaynakları korunur.")
            .setPositiveButton("Sil") { _, _ -> store.delete(site.sourceId).onSuccess { render() } }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun showEditor(existing: SiteSource?) {
        val input = EditText(this).apply {
            hint = "https://www.example.com"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setText(existing?.baseUrl.orEmpty())
        }
        val message = TextView(this).apply {
            setTextColor(Color.DKGRAY)
            textSize = 13f
            setPadding(0, 8, 0, 8)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 0)
            addView(TextView(this@SiteSourcesActivity).apply {
                text = "Site ana URL'si (HTTPS)"
                setTextColor(Color.DKGRAY)
            })
            addView(input)
            addView(message)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Site Ekle" else "Siteyi Düzenle")
            .setView(form)
            .setPositiveButton("Kaydet", null)
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val parsed = SiteSourceFactory.fromUrl(input.text.toString())
                    .getOrElse {
                        message.text = it.message ?: "Geçersiz site adresi."
                        return@setOnClickListener
                    }
                val result = runCatching {
                    if (existing != null && existing.sourceId != parsed.sourceId) {
                        store.delete(existing.sourceId).getOrThrow()
                    }
                    store.upsert(parsed).getOrThrow()
                }
                if (result.isSuccess) {
                    dialog.dismiss()
                    render()
                } else {
                    message.text = result.exceptionOrNull()?.message ?: "Kaydedilemedi."
                }
            }
        }
        dialog.show()
    }
}
