package com.beswatch.app.data.catalog

import java.net.URI

/** Orthogonal WEB capability dimensions; none of these implies that a video is playable. */
enum class WebReachability { UNKNOWN, REACHABLE, UNREACHABLE, BLOCKED }

enum class WebAutoSearch { UNKNOWN, SUPPORTED, UNSUPPORTED, DISALLOWED }

enum class WebPermission { UNKNOWN, GRANTED, DENIED }

enum class WebPlaybackCapability { UNVERIFIED, DIRECT_SUPPORTED, UNSUPPORTED, AUTH_REQUIRED }

/**
 * Persisted capability snapshot for a WEB source. Adapter presence, provider permission, automatic
 * search and playback verification stay separate; a saved URL is never treated as authorization.
 */
data class WebSourceSupport(
    val adapterId: String? = null,
    val reachability: WebReachability = WebReachability.UNKNOWN,
    val autoSearch: WebAutoSearch = WebAutoSearch.UNSUPPORTED,
    val permission: WebPermission = WebPermission.UNKNOWN,
    val playback: WebPlaybackCapability = WebPlaybackCapability.UNVERIFIED,
    val checkedAtMillis: Long? = null,
) {
    val canAutoSearch: Boolean
        get() = adapterId != null && autoSearch == WebAutoSearch.SUPPORTED && permission == WebPermission.GRANTED

    companion object {
        /** Default for a URL saved without a site adapter: no automatic network work is allowed. */
        fun adapterless() = WebSourceSupport()

        fun forUrl(url: String, adapterId: String? = null) = WebSourceSupport(
            adapterId = adapterId,
            autoSearch = if (adapterId == null) WebAutoSearch.UNSUPPORTED else WebAutoSearch.UNKNOWN,
        )
    }
}

/** Pure URL policy; no network calls are made here. */
object WebSourcePolicy {
    /**
     * Gives a scheme-less host/path its explicit https:// scheme before validation, detection and
     * save. Inputs that already carry a scheme stay untouched, so http:// still fails
     * [validHttpsUrl] instead of being silently upgraded. Ambiguous text (no dot in the host part,
     * whitespace, other schemes) is returned unchanged and remains invalid.
     */
    fun normalizeUserUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains("://")) return trimmed
        return if (SCHEME_LESS_ADDRESS.matches(trimmed)) "https://$trimmed" else trimmed
    }

    fun validHttpsUrl(raw: String): String? = runCatching {
        val uri = URI(raw.trim())
        require(uri.scheme.equals("https", ignoreCase = true))
        require(!uri.host.isNullOrBlank())
        require(uri.rawUserInfo == null)
        require(uri.port in -1..65535 && uri.port != 0)
        raw.trim()
    }.getOrNull()

    /** At least two host labels, an optional port and an optional path/query/fragment suffix. */
    private val SCHEME_LESS_ADDRESS = Regex(
        "^[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?" +
            "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+" +
            "(?::\\d{1,5})?(?:[/?#]\\S*)?$",
    )

    /**
     * Hosts allowed for automatic health/search work. Saving may still accept a private URL, but no
     * automatic request may be made to it.
     */
    fun automaticHostAllowed(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host?.lowercase()?.removeSurrounding("[", "]") ?: return false
        if (host == "localhost" || host.endsWith(".localhost") || host == "127.0.0.1" || host == "::1") return false
        if (host.endsWith(".local")) return false
        return !isPrivateLiteral(host)
    }

    private fun isPrivateLiteral(host: String): Boolean {
        if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) return true
        if (host.startsWith("172.")) {
            val second = host.split('.').getOrNull(1)?.toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")
    }
}
