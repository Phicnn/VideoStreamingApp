package com.beswatch.app.ui

import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.RegisteredSource
import com.beswatch.app.data.web.SiteSource
import java.net.URI
import java.util.Locale

/**
 * Hides only legacy WEB rows that represent the same site as a current SiteSourceStore row.
 * Both stores remain untouched. A legacy path/query is never folded into a site source because
 * those can address genuinely different content on the same host.
 */
internal object LegacyWebSourceDeduplicator {
    fun withoutSiteDuplicates(
        sites: List<SiteSource>,
        legacy: List<RegisteredSource>,
    ): List<RegisteredSource> {
        if (sites.isEmpty() || legacy.isEmpty()) return legacy
        val siteKeys = sites.mapNotNull(::siteKey)
        if (siteKeys.isEmpty()) return legacy
        return legacy.filterNot { row ->
            row.source.provider == HomeProvider.WEB && siteKeys.any { it.matches(row.source.url) }
        }
    }

    private data class SiteKey(val hosts: Set<String>, val path: String) {
        fun matches(rawUrl: String): Boolean {
            val uri = parse(rawUrl) ?: return false
            if (!uri.scheme.equals("https", true)) return false
            if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return false
            if (uri.port != -1 && uri.port != 443) return false
            val host = normalizeHost(uri.host) ?: return false
            return host in hosts && normalizePath(uri.rawPath) == path
        }
    }

    private fun siteKey(site: SiteSource): SiteKey? {
        val uri = parse(site.baseUrl) ?: return null
        if (!uri.scheme.equals("https", true)) return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        if (uri.port != -1 && uri.port != 443) return null
        val hosts = site.allowedHosts.mapNotNull(::normalizeHost).toSet()
        if (hosts.isEmpty()) return null
        return SiteKey(hosts, normalizePath(uri.rawPath))
    }

    private fun parse(raw: String): URI? = runCatching { URI(raw.trim()) }.getOrNull()

    private fun normalizeHost(raw: String?): String? =
        raw?.trim()?.trimEnd('.')?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

    private fun normalizePath(rawPath: String?): String =
        rawPath.orEmpty().let { if (it == "/") "" else it }
}
