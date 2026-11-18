package com.beswatch.app.data.web

import java.net.URI
import java.util.Locale

/**
 * Explicit provider profiles. Page and player hosts are intentionally separate allowlists; a URL
 * never becomes trusted merely because another provider uses the same suffix or because a page is
 * reachable. New providers require a new reviewed profile.
 */
data class WebProviderProfile(
    val id: String,
    val name: String,
    val pageHosts: Set<String>,
    val pathPrefix: String,
    val playerHosts: Set<String>,
    val playerPathPrefix: String = "",
    val playerFrameSelector: String,
    val playbackStrategies: Set<PlaybackStrategy>,
    val directMediaTypes: Set<String> = emptySet(),
    val discoveryAdapterId: String? = null,
    val discoveryCapability: SiteDiscoveryCapability = SiteDiscoveryCapability.UNSUPPORTED,
) {
    fun sanitizePageUrl(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.length > 8192) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true)) return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        if (uri.port != -1 && uri.port != 443) return null
        if (uri.host?.lowercase(Locale.ROOT) !in pageHosts) return null
        if (!uri.path.orEmpty().startsWith(pathPrefix)) return null
        return uri.toString()
    }

    fun isPlayerUrl(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        val pathAllowed = playerPathPrefix.isBlank() || uri.path.orEmpty().startsWith(playerPathPrefix)
        return uri.scheme.equals("https", true) &&
            (uri.port == -1 || uri.port == 443) &&
            uri.rawUserInfo == null &&
            pathAllowed &&
            uri.host?.lowercase(Locale.ROOT) in playerHosts
    }

    fun pagePathAllowed(raw: String): Boolean = sanitizePageUrl(raw) != null
}

object WebProviders {
    val FULLHD = WebProviderProfile(
        id = "fullhd",
        name = "FullHD Filmizlesene",
        pageHosts = setOf("www.fullhdfilmizlesene.now", "fullhdfilmizlesene.now"),
        pathPrefix = "/film/",
        playerHosts = setOf("rapidvid.org"),
        playerFrameSelector = "#plx iframe",
        playbackStrategies = setOf(PlaybackStrategy.WEBVIEW_EMBED),
        discoveryAdapterId = "fullhd-autocomplete",
        discoveryCapability = SiteDiscoveryCapability.AUTOCOMPLETE,
    )
    val FILMDOZU = WebProviderProfile(
        id = "filmdozu",
        name = "FilmDozu",
        pageHosts = setOf("filmdozu.com", "www.filmdozu.com"),
        pathPrefix = "/film/",
        playerHosts = setOf("vidmoly.net", "vidmoly.biz"),
        playerFrameSelector = "#video-frame",
        playbackStrategies = setOf(PlaybackStrategy.WEBVIEW_EMBED),
        discoveryAdapterId = "filmdozu-html-search",
        discoveryCapability = SiteDiscoveryCapability.HTML_SEARCH,
    )
    val DIZIYOU = WebProviderProfile(
        id = "diziyou",
        name = "Diziyou",
        pageHosts = setOf("www.diziyou.one", "diziyou.one"),
        pathPrefix = "/",
        playerHosts = setOf("www.diziyou.one", "diziyou.one"),
        playerPathPrefix = "/player/",
        playerFrameSelector = "#diziyouPlayer",
        playbackStrategies = setOf(PlaybackStrategy.WEBVIEW_EMBED),
        discoveryAdapterId = "diziyou-html-search",
        discoveryCapability = SiteDiscoveryCapability.HTML_SEARCH,
    )

    val all: List<WebProviderProfile> = listOf(FULLHD, FILMDOZU, DIZIYOU)

    fun byId(id: String?): WebProviderProfile? = all.firstOrNull { it.id == id }
}

