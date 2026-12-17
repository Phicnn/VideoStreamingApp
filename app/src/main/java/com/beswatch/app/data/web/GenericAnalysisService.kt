package com.beswatch.app.data.web

import com.beswatch.app.scraper.GenericHtmlContentAnalyzer
import com.beswatch.app.scraper.GenericHtmlResult
import com.beswatch.app.scraper.GenericHtmlStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.util.Locale

/**
 * POC-02B generic analysis for one explicitly permitted WEB source. It fetches one bounded HTTPS
 * page, reuses [GenericHtmlContentAnalyzer] and returns a UI-facing report. It never writes
 * FilmSource/Room state, never loads a WebView and never marks playback verified; the production
 * default permission is disabled, so no real host is analyzed without an explicit allowlist.
 */
class GenericAnalysisService(
    private val permission: GenericAnalysisPermission = DisabledGenericAnalysisPermission,
    private val fetcherFor: (Set<String>) -> ControlledHttpsPageFetcher = { hosts ->
        ControlledHttpsPageFetcher(hosts)
    },
    private val analyzer: GenericHtmlContentAnalyzer = GenericHtmlContentAnalyzer(),
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    /**
     * Correction 2 root cause: DNS resolution, the bounded HTTPS fetch and parsing must never run on
     * the Main thread, because callers may launch from an Android lifecycle scope. All analysis work
     * is therefore dispatched to [Dispatchers.IO]; cancellation and status mapping stay unchanged.
     */
    suspend fun analyze(site: SiteSource): GenericAnalysisReport =
        withContext(Dispatchers.IO) { analyzeOnWorker(site) }

    private suspend fun analyzeOnWorker(site: SiteSource): GenericAnalysisReport {
        val base = GenericAnalysisReport(
            status = GenericAnalysisStatus.SAVED,
            siteSourceId = site.sourceId,
            siteName = site.siteName,
            analyzedAtMillis = nowMillis(),
        )
        if (WebProviders.byId(site.providerId) != null) {
            return base.copy(
                status = GenericAnalysisStatus.UNSUPPORTED,
                reason = "Bilinen sağlayıcı; sağlayıcıya özel mevcut aksiyonlar kullanılmalı.",
            )
        }
        if (!permission.isPermitted(site)) {
            return base.copy(
                status = GenericAnalysisStatus.PERMISSION_DENIED,
                reason = "Bu kaynak için genel analiz izni yok.",
            )
        }
        val hosts = allowedHosts(site) ?: return base.copy(
            status = GenericAnalysisStatus.UNSUPPORTED,
            reason = "Kaynak adresi geçerli bir HTTPS adresi değil.",
        )
        val page = try {
            fetcherFor(hosts).fetch(site.baseUrl)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: PageFetchException) {
            return base.copy(status = mapFetchFailure(failure.failure), reason = failure.message)
        } catch (_: Exception) {
            return base.copy(status = GenericAnalysisStatus.UNREACHABLE, reason = "Analiz tamamlanamadı.")
        }
        val analysis = try {
            analyzer.analyze(page.finalUrl, page.body)
        } catch (_: Exception) {
            GenericHtmlResult(GenericHtmlStatus.PARSE_ERROR, reason = "HTML çözümlenemedi.")
        }
        return base.copy(
            status = mapAnalysisStatus(analysis.status),
            pageUrl = page.finalUrl,
            title = analysis.title,
            year = analysis.year,
            mediaCandidates = analysis.mediaCandidates,
            iframeCandidates = analysis.iframeCandidates,
            catalogLinks = analysis.catalogLinks,
            reason = analysis.reason,
        )
    }

    private fun allowedHosts(site: SiteSource): Set<String>? {
        val uri = runCatching { URI(site.baseUrl.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.rawUserInfo != null) return null
        val host = uri.host?.lowercase(Locale.ROOT)?.removeSurrounding("[", "]") ?: return null
        return (setOf(host) + site.allowedHosts.map { it.lowercase(Locale.ROOT) })
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun mapFetchFailure(failure: PageFetchFailure): GenericAnalysisStatus = when (failure) {
        PageFetchFailure.INVALID_URL,
        PageFetchFailure.HOST_NOT_ALLOWED,
        PageFetchFailure.UNSAFE_ADDRESS,
        -> GenericAnalysisStatus.UNSUPPORTED
        PageFetchFailure.TIMEOUT,
        PageFetchFailure.NETWORK,
        PageFetchFailure.HTTP_ERROR,
        PageFetchFailure.UNSUPPORTED_CONTENT,
        PageFetchFailure.TOO_LARGE,
        PageFetchFailure.REDIRECT_LIMIT,
        PageFetchFailure.TRUNCATED_RESPONSE,
        -> GenericAnalysisStatus.UNREACHABLE
    }

    private fun mapAnalysisStatus(status: GenericHtmlStatus): GenericAnalysisStatus = when (status) {
        GenericHtmlStatus.CONTENT_FOUND -> GenericAnalysisStatus.CONTENT_CANDIDATE
        GenericHtmlStatus.MEDIA_CANDIDATE_FOUND -> GenericAnalysisStatus.MEDIA_CANDIDATE
        GenericHtmlStatus.CATALOG_FOUND -> GenericAnalysisStatus.CATALOG_FOUND
        GenericHtmlStatus.AMBIGUOUS -> GenericAnalysisStatus.AMBIGUOUS
        GenericHtmlStatus.PARSE_ERROR -> GenericAnalysisStatus.PARSE_ERROR
        GenericHtmlStatus.UNSUPPORTED -> GenericAnalysisStatus.UNSUPPORTED
    }
}
