package com.beswatch.app.data.web

import com.beswatch.app.BuildConfig

/**
 * Explicitly permitted CONTROLLED generic analysis host. The host value exists only in the DEBUG
 * variant (`BuildConfig.GENERIC_ANALYSIS_DEBUG_HOST`, set by a `buildConfigField` in debug; release
 * sets it to null), so release artifacts neither contain nor enable an allowlist. The controlled
 * host is the IANA-reserved documentation host `example.com` (RFC 2606): one exact host, no
 * wildcard, no YTS/arbitrary site, no crawl. The permission only gates one user-initiated bounded
 * HTTPS GET through [GenericAnalysisService]; it never creates playback proof.
 */
object GenericAnalysisPermissions {
    fun active(
        debugHost: String? = BuildConfig.GENERIC_ANALYSIS_DEBUG_HOST,
        debugBuild: Boolean = BuildConfig.DEBUG,
    ): GenericAnalysisPermission =
        if (debugBuild && !debugHost.isNullOrBlank()) {
            AllowlistedGenericAnalysisPermission(setOf(debugHost))
        } else {
            DisabledGenericAnalysisPermission
        }
}
