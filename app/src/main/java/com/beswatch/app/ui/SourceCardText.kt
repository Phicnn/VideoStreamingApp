package com.beswatch.app.ui

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.RegisteredSource
import com.beswatch.app.data.catalog.SourceRegistryStore
import java.net.URI
import java.util.Locale

/**
 * Presentation text for one registered source. Katalog analysis is never reported as playback
 * verification: the status line always says "Oynatma kontrol edilmedi".
 */
internal object SourceCardText {
    fun title(context: Context, source: HomeSource): String = context.getString(when (source.provider) {
        HomeProvider.ARCHIVE -> R.string.source_management_type_archive
        HomeProvider.TILVIDS -> R.string.source_management_type_tilvids
        HomeProvider.M3U -> R.string.source_management_type_m3u
        HomeProvider.HLS -> R.string.source_management_type_hls
        HomeProvider.WEB -> R.string.source_management_type_web
    })

    fun badge(context: Context, source: HomeSource): String = context.getString(when (source.provider) {
        HomeProvider.ARCHIVE -> R.string.source_management_badge_archive
        HomeProvider.TILVIDS -> R.string.source_management_badge_tilvids
        HomeProvider.M3U -> R.string.source_management_badge_m3u
        HomeProvider.HLS -> R.string.source_management_badge_hls
        HomeProvider.WEB -> R.string.source_management_badge_web
    })

    @DrawableRes
    fun badgeBackground(source: HomeSource): Int = when (source.provider) {
        HomeProvider.ARCHIVE -> R.drawable.source_badge_archive
        HomeProvider.TILVIDS -> R.drawable.source_badge_tilvids
        HomeProvider.M3U -> R.drawable.source_badge_m3u
        HomeProvider.HLS -> R.drawable.source_badge_hls
        HomeProvider.WEB -> R.drawable.source_badge_web
    }

    @ColorRes
    fun badgeColor(source: HomeSource): Int = when (source.provider) {
        HomeProvider.ARCHIVE -> R.color.source_management_badge_archive_text
        HomeProvider.TILVIDS -> R.color.source_management_badge_tilvids_text
        HomeProvider.M3U -> R.color.source_management_badge_m3u_text
        HomeProvider.HLS -> R.color.source_management_badge_hls_text
        HomeProvider.WEB -> R.color.source_management_badge_web_text
    }

    /** Second line: host (or the archive collection, matching the reference). No query secrets. */
    fun subtitle(source: HomeSource): String = when (source.provider) {
        HomeProvider.ARCHIVE -> path(source.url).orEmpty().trimEnd('/').substringAfterLast('/').ifBlank { HOST_FALLBACK }
        else -> uri(source.url)?.host ?: HOST_FALLBACK
    }

    /** Details address: scheme-less host + path so query tokens are never displayed. */
    fun detailsAddress(source: HomeSource): String {
        val parsed = uri(source.url) ?: return source.url.substringBefore('?')
        val host = parsed.host ?: HOST_FALLBACK
        return host + parsed.rawPath.orEmpty()
    }

    fun state(context: Context, row: RegisteredSource): CharSequence {
        val text = context.getString(if (row.enabled) R.string.source_management_state_enabled else R.string.source_management_state_disabled)
        val color = ContextCompat.getColor(context,
            if (row.enabled) R.color.source_management_enabled else R.color.source_management_text_tertiary)
        return SpannableString("● $text").apply { setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    fun status(context: Context, row: RegisteredSource): CharSequence {
        val state = context.getString(if (row.enabled) R.string.source_management_state_enabled else R.string.source_management_state_disabled)
        val text = if (row.web != null) {
            val auto = if (row.web.canAutoSearch) {
                context.getString(R.string.source_management_web_auto_supported)
            } else {
                context.getString(R.string.source_management_web_auto_unsupported)
            }
            context.getString(R.string.source_management_status_web, state, auto)
        } else if (row.count == null) {
            context.getString(R.string.source_management_status_unanalyzed, state)
        } else {
            context.getString(R.string.source_management_status, state, row.count)
        }
        val color = ContextCompat.getColor(context,
            if (row.enabled) R.color.source_management_enabled else R.color.source_management_text_tertiary)
        return SpannableString(text).apply { setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    /** Friendly reason for a stored analysis failure; the technical kind stays on the details panel. */
    fun error(context: Context, row: RegisteredSource): String? = kind(row)?.let {
        context.getString(R.string.source_management_error, SourceHealthText.reason(context, it))
    }

    fun kind(row: RegisteredSource): ArchiveErrorKind? = row.status
        .takeIf { it in SourceRegistryStore.ERRORS }
        ?.let { runCatching { ArchiveErrorKind.valueOf(it) }.getOrNull() }

    fun menuTitle(context: Context, source: HomeSource): String =
        context.getString(R.string.source_management_menu_title, title(context, source).uppercase(Locale.getDefault()))

    fun descriptionRes(source: HomeSource): Int = when (source.provider) {
        HomeProvider.ARCHIVE -> R.string.source_management_details_description_archive
        HomeProvider.TILVIDS -> R.string.source_management_details_description_tilvids
        HomeProvider.M3U -> R.string.source_management_details_description_m3u
        HomeProvider.HLS -> R.string.source_management_details_description_hls
        HomeProvider.WEB -> R.string.source_management_details_description_web
    }

    fun countValue(context: Context, row: RegisteredSource): String = row.count
        ?.let { context.getString(R.string.source_management_details_count_value, it) }
        ?: context.getString(R.string.source_management_details_count_none)

    fun analysisValue(context: Context, row: RegisteredSource): String = when {
        row.web != null -> context.getString(R.string.source_management_details_analysis_web)
        row.status == "LEGACY" -> context.getString(R.string.source_management_details_analysis_legacy)
        kind(row) != null -> context.getString(R.string.source_management_details_analysis_error)
        (row.count ?: 0) <= 0 -> context.getString(R.string.source_management_details_analysis_empty)
        else -> context.getString(R.string.source_management_details_analysis_found, row.count ?: 0)
    }

    private fun uri(raw: String): URI? = runCatching { URI(raw) }.getOrNull()
    private fun path(raw: String): String? = uri(raw)?.rawPath
    private const val HOST_FALLBACK = "kaynak"
}
