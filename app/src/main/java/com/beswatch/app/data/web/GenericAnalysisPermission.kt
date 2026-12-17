package com.beswatch.app.data.web

import java.net.URI
import java.util.Locale

/**
 * Permission is separate from registration: a generic WEB source is analysis-eligible only when the
 * host is explicitly allowlisted here (controlled test source). Production defaults to [Disabled],
 * so no real host is ever analyzed automatically.
 */
interface GenericAnalysisPermission {
    fun isPermitted(site: SiteSource): Boolean
}

/** Production default: generic analysis performs no network work for any real source. */
object DisabledGenericAnalysisPermission : GenericAnalysisPermission {
    override fun isPermitted(site: SiteSource): Boolean = false
}

/** Explicit, controlled allowlist used by tests/controlled setups; registration alone is not permission. */
class AllowlistedGenericAnalysisPermission(
    permittedHosts: Set<String>,
) : GenericAnalysisPermission {
    private val hosts = permittedHosts.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()

    override fun isPermitted(site: SiteSource): Boolean {
        // Known providers keep their reviewed profile adapters; the generic path never replaces them.
        if (WebProviders.byId(site.providerId) != null) return false
        val uri = runCatching { URI(site.baseUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host?.lowercase(Locale.ROOT)?.removeSurrounding("[", "]") ?: return false
        return host in hosts
    }
}
