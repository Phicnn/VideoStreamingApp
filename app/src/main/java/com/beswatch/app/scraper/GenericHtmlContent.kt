package com.beswatch.app.scraper

/**
 * POC-01 analysis outcome. This is candidate discovery only: it never represents playback proof
 * (no STREAM_VERIFIED/PLAYBACK_CONFIRMED), executes JavaScript or performs network requests.
 */
enum class GenericHtmlStatus {
    /** Exactly one film/content candidate was identified, with no media or player candidate. */
    CONTENT_FOUND,
    /** At least one direct media or iframe player candidate was identified. */
    MEDIA_CANDIDATE_FOUND,
    /** Explicit catalog/index structure (Schema.org ItemList) with >= 2 valid distinct content links. */
    CATALOG_FOUND,
    /** No supported content or media candidate; [GenericHtmlResult.reason] explains why. */
    UNSUPPORTED,
    /** Multiple distinct film/content candidates; no content is selected. */
    AMBIGUOUS,
    /** The base URL or HTML input could not be analyzed at all. */
    PARSE_ERROR,
}

data class GenericContentCandidate(
    val title: String,
    val year: String? = null,
    val pageUrl: String? = null,
)

data class GenericHtmlResult(
    val status: GenericHtmlStatus,
    val title: String? = null,
    val year: String? = null,
    val posterUrl: String? = null,
    val candidates: List<GenericContentCandidate> = emptyList(),
    val mediaCandidates: List<String> = emptyList(),
    val iframeCandidates: List<String> = emptyList(),
    /** Safe item links from an explicit catalog structure (Schema.org ItemList, >= 2 items). */
    val catalogLinks: List<String> = emptyList(),
    val reason: String? = null,
)
