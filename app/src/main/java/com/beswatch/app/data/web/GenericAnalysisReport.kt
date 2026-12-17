package com.beswatch.app.data.web

/**
 * UI-facing generic analysis status. These are analysis/candidate states only; none of them is a
 * playback proof and no value may ever be presented as STREAM_VERIFIED/PLAYBACK_CONFIRMED.
 */
enum class GenericAnalysisStatus {
    /** Saved source row; no analysis has run yet. */
    SAVED,
    /** Saved with generic analysis eligible but not executed. */
    PENDING_ANALYSIS,
    /** A catalogue/index page was identified (no specific content yet). */
    CATALOG_FOUND,
    /** Exactly one content/film page candidate was identified. */
    CONTENT_CANDIDATE,
    /** Direct media or player candidates were identified; playback is still unverified. */
    MEDIA_CANDIDATE,
    /** Explicit UI guard: playback has not been verified. */
    PLAYBACK_UNVERIFIED,
    /** Multiple distinct content candidates; nothing was selected. */
    AMBIGUOUS,
    /** No supported content, media or metadata was found. */
    UNSUPPORTED,
    /** Fetch failed (network/timeout/size/redirect/content type). */
    UNREACHABLE,
    /** Generic analysis was not explicitly permitted for this host. */
    PERMISSION_DENIED,
    /** The page could not be parsed at all. */
    PARSE_ERROR,
}

/** Result of one user-initiated generic analysis. Never persisted as playback evidence. */
data class GenericAnalysisReport(
    val status: GenericAnalysisStatus,
    val siteSourceId: String,
    val siteName: String,
    val pageUrl: String? = null,
    val title: String? = null,
    val year: String? = null,
    val mediaCandidates: List<String> = emptyList(),
    val iframeCandidates: List<String> = emptyList(),
    /** Safe item links from explicit Schema.org ItemList catalog evidence; never playback proof. */
    val catalogLinks: List<String> = emptyList(),
    val reason: String? = null,
    val analyzedAtMillis: Long = 0L,
) {
    /** Generic analysis is candidate discovery only; this can never become true. */
    val playbackVerified: Boolean get() = false
}
