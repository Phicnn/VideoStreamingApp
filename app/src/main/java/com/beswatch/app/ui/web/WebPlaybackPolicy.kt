package com.beswatch.app.ui.web

import com.beswatch.app.data.web.WebProviderProfile
import com.beswatch.app.data.web.WebProviders
import java.net.URI

/** Pure URL gate shared by the production and diagnostic players; no fetch or JS. */
object WebPlaybackPolicy {
    const val DEFAULT_URL = "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/"

    private val trustedNavigationHosts = WebProviders.all
        .flatMap { it.pageHosts + it.playerHosts }
        .toSet()

    fun sanitize(raw: String?, fallback: String = DEFAULT_URL): String {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isEmpty()) return fallback
        return valid(candidate)?.takeIf(::navigationAllowed) ?: fallback
    }

    fun valid(raw: String): String? = runCatching {
        val uri = URI(raw.trim())
        require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true))
        require(!uri.host.isNullOrBlank())
        require(uri.rawUserInfo == null)
        require(uri.port in -1..65535 && uri.port != 0)
        raw.trim()
    }.getOrNull()

    fun navigationAllowed(raw: String): Boolean {
        val value = valid(raw) ?: return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", true)) return false
        if (uri.port != -1 && uri.port != 443) return false
        return uri.host?.lowercase() in trustedNavigationHosts
    }

    fun navigationAllowed(raw: String, provider: WebProviderProfile): Boolean {
        val value = valid(raw) ?: return false
        return provider.pagePathAllowed(value) || provider.isPlayerUrl(value)
    }

    fun playerAllowed(raw: String, provider: WebProviderProfile): Boolean =
        provider.isPlayerUrl(valid(raw).orEmpty())
}
