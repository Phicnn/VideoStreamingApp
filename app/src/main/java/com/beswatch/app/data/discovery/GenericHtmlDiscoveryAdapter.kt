package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebSourcePolicy
import com.beswatch.app.scraper.GenericHtmlContentAnalyzer
import com.beswatch.app.scraper.GenericHtmlResult
import com.beswatch.app.scraper.GenericHtmlStatus
import kotlinx.coroutines.CancellationException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * Detailed, offline generic lookup result. [status] preserves the POC-01 analyzer outcome so an
 * AMBIGUOUS page is never silently collapsed into an arbitrary hit; [hit] is only non-null for a
 * matched content/media candidate page.
 */
data class GenericDiscoveryLookup(
    val status: GenericHtmlStatus,
    val pageUrl: String? = null,
    val title: String? = null,
    val year: String? = null,
    val mediaCandidates: List<String> = emptyList(),
    val iframeCandidates: List<String> = emptyList(),
    val reason: String? = null,
    val hit: DiscoveryHit? = null,
)

/**
 * POC-02A generic adapter over [GenericHtmlContentAnalyzer]. It analyzes one page per lookup and
 * never searches a site. The fetch is injectable and defaults to null, so a production instance
 * performs no network work until a caller supplies an authorized fetcher; permission and allowlists
 * stay in [WebDiscoveryCoordinator]/the service, not here.
 */
class GenericHtmlDiscoveryAdapter(
    private val fetch: suspend (String) -> String? = { null },
    private val analyzer: GenericHtmlContentAnalyzer = GenericHtmlContentAnalyzer(),
) : WebDiscoveryAdapter {

    override val id: String = ID

    private val lookups = ConcurrentHashMap<String, GenericDiscoveryLookup>()

    override fun allowedHosts(source: WebDiscoverySource): Set<String> =
        hostOf(WebSourcePolicy.validHttpsUrl(source.url))?.let(::setOf).orEmpty()

    override suspend fun health(source: WebDiscoverySource): WebHealth =
        runCatching { fetch(source.url) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?.let { WebHealth.REACHABLE }
            ?: WebHealth.UNREACHABLE

    override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? =
        lookup(source, request).hit

    /** Records the last detailed lookup per source key so callers can inspect it directly. */
    fun lookupFor(sourceKey: String): GenericDiscoveryLookup? = lookups[sourceKey]

    /** Clears per-run lookup state; a new discovery run must not reuse a previous run's details. */
    fun beginRun() {
        lookups.clear()
    }

    /** Removes and returns this run's lookup; each detail is consumed at most once. */
    fun consumeLookup(sourceKey: String): GenericDiscoveryLookup? = lookups.remove(sourceKey)

    suspend fun lookup(source: WebDiscoverySource, request: DiscoveryRequest): GenericDiscoveryLookup {
        val pageUrl = WebSourcePolicy.validHttpsUrl(source.url)
            ?: return record(
                source.key,
                GenericDiscoveryLookup(
                    status = GenericHtmlStatus.PARSE_ERROR,
                    reason = "Kaynak adresi geçerli bir HTTPS adresi değil.",
                ),
            )
        val html = try {
            fetch(pageUrl)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (html.isNullOrBlank()) {
            return record(
                source.key,
                GenericDiscoveryLookup(
                    status = GenericHtmlStatus.PARSE_ERROR,
                    pageUrl = pageUrl,
                    reason = "Sayfa okunamadı veya boş.",
                ),
            )
        }
        val analysis = runCatching { analyzer.analyze(pageUrl, html) }.getOrElse {
            GenericHtmlResult(GenericHtmlStatus.PARSE_ERROR, reason = "HTML çözümlenemedi.")
        }
        val hit = hitFor(analysis, request, source, pageUrl)
        return record(
            source.key,
            GenericDiscoveryLookup(
                status = analysis.status,
                pageUrl = hit?.finalUrl ?: pageUrl,
                title = analysis.title,
                year = analysis.year,
                mediaCandidates = analysis.mediaCandidates,
                iframeCandidates = analysis.iframeCandidates,
                reason = analysis.reason,
                hit = hit,
            ),
        )
    }

    private fun record(sourceKey: String, lookup: GenericDiscoveryLookup): GenericDiscoveryLookup {
        lookups[sourceKey] = lookup
        return lookup
    }

    private fun hitFor(
        analysis: GenericHtmlResult,
        request: DiscoveryRequest,
        source: WebDiscoverySource,
        pageUrl: String,
    ): DiscoveryHit? {
        // Only a single, matched movie/content page becomes a hit; episodes are out of this POC.
        if (request.episode != null) return null
        if (analysis.status != GenericHtmlStatus.CONTENT_FOUND &&
            analysis.status != GenericHtmlStatus.MEDIA_CANDIDATE_FOUND
        ) {
            return null
        }
        val title = analysis.title?.takeIf { it.isNotBlank() } ?: return null
        if (!matchesRequest(request, title, analysis.year)) return null
        val finalUrl = pageUrlFor(analysis, source, pageUrl) ?: return null
        return DiscoveryHit(
            title = title,
            year = analysis.year,
            requestedUrl = pageUrl,
            finalUrl = finalUrl,
            mediaType = DiscoveryMediaType.MOVIE,
        )
    }

    /** Same title/year contract as the coordinator; a missing year never matches a year request. */
    private fun matchesRequest(request: DiscoveryRequest, title: String, year: String?): Boolean {
        val requestedTitles = listOfNotNull(request.title, request.originalTitle)
            .map(::normalize)
            .filter { it.isNotEmpty() }
        if (requestedTitles.isEmpty() || normalize(title) !in requestedTitles) return false
        if (!request.year.isNullOrBlank()) {
            if (year.isNullOrBlank() || year.take(4) != request.year.take(4)) return false
        }
        return true
    }

    private fun pageUrlFor(
        analysis: GenericHtmlResult,
        source: WebDiscoverySource,
        pageUrl: String,
    ): String? {
        val allowed = allowedHosts(source)
        val candidate = analysis.candidates.singleOrNull()?.pageUrl
        return listOfNotNull(candidate, pageUrl).firstOrNull { url ->
            val valid = WebSourcePolicy.validHttpsUrl(url) ?: return@firstOrNull false
            hostOf(valid) in allowed
        }?.let(WebSourcePolicy::validHttpsUrl)
    }

    private fun normalize(value: String?): String = value.orEmpty().trim().lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    private fun hostOf(url: String?): String? =
        url?.let { runCatching { URI(it).host?.lowercase() }.getOrNull() }

    companion object {
        const val ID = "generic-html"
    }
}
