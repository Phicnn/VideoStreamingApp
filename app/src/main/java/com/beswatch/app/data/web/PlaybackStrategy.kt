package com.beswatch.app.data.web

/** Shared player strategies. Provider support is a capability, never a playback proof. */
enum class PlaybackStrategy {
    WEBVIEW_EMBED,
    WEBVIEW_HTML5,
    MEDIA3_HLS,
    MEDIA3_MP4,
    UNSUPPORTED,
}

enum class SiteDiscoveryCapability {
    AUTOCOMPLETE,
    HTML_SEARCH,
    UNSUPPORTED,
}

data class SiteSource(
    val sourceId: String,
    val providerId: String,
    val siteName: String,
    val baseUrl: String,
    val enabled: Boolean,
    val discoveryCapability: SiteDiscoveryCapability,
    val playerCapabilities: Set<PlaybackStrategy>,
    val allowedHosts: Set<String>,
    val lastCheckedAt: Long?,
    val contentCategories: Set<com.beswatch.app.data.catalog.ContentCategory> = emptySet(),
)

object PlaybackStrategies {
    /**
     * A provider profile chooses a strategy only for a known, reviewed embed shape. A direct media
     * URL is required before either Media3 path can be selected.
     */
    fun choose(
        profile: WebProviderProfile,
        directMediaAvailable: Boolean = false,
    ): PlaybackStrategy = when {
        directMediaAvailable && "video/mp4" in profile.directMediaTypes -> PlaybackStrategy.MEDIA3_MP4
        directMediaAvailable && "application/x-mpegURL" in profile.directMediaTypes -> PlaybackStrategy.MEDIA3_HLS
        PlaybackStrategy.WEBVIEW_EMBED in profile.playbackStrategies -> PlaybackStrategy.WEBVIEW_EMBED
        PlaybackStrategy.WEBVIEW_HTML5 in profile.playbackStrategies -> PlaybackStrategy.WEBVIEW_HTML5
        else -> PlaybackStrategy.UNSUPPORTED
    }
}
