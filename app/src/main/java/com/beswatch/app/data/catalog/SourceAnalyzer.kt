package com.beswatch.app.data.catalog

import com.beswatch.app.data.archive.*
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException

/** Counts only the bounded catalogue response. No detail/stream resolution, segments or playback probes. */
class SourceAnalyzer {
    /**
     * WEB sources have no catalogue count. Stage 2 has no site adapters, so this deliberately makes
     * no network request; a future authorized adapter can replace this with one bounded health probe.
     */
    suspend fun health(source: HomeSource): WebSourceSupport {
        require(source.provider == HomeProvider.WEB)
        return WebSourceSupport.adapterless()
    }

    suspend fun analyze(source: HomeSource): Int = try { withTimeout(30_000) {
        when (source.provider) {
            HomeProvider.ARCHIVE -> ArchiveRepository().search(1).entries.size
            HomeProvider.TILVIDS -> TilvidsRepository().list(0).items.size
            HomeProvider.M3U -> M3uCatalogRepository().load(source.url).size
            HomeProvider.HLS -> { M3uCatalogRepository().validateHls(source.url); 1 }
            HomeProvider.WEB -> throw UnsupportedOperationException("WEB sources use health(), not catalogue analysis")
        }
    } } catch (_: TimeoutCancellationException) { throw ArchiveFailure(ArchiveErrorKind.TIMEOUT) }
}
