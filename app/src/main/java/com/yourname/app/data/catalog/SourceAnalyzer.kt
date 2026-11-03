package com.yourname.app.data.catalog

import com.yourname.app.data.archive.*
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException

/** Counts only the bounded catalogue response. No detail/stream resolution, segments or playback probes. */
class SourceAnalyzer {
    suspend fun analyze(source: HomeSource): Int = try { withTimeout(30_000) {
        when (source.provider) {
            HomeProvider.ARCHIVE -> ArchiveRepository().search(1).entries.size
            HomeProvider.TILVIDS -> TilvidsRepository().list(0).items.size
            HomeProvider.M3U -> M3uCatalogRepository().load(source.url).size
            HomeProvider.HLS -> { M3uCatalogRepository().validateHls(source.url); 1 }
        }
    } } catch (_: TimeoutCancellationException) { throw ArchiveFailure(ArchiveErrorKind.TIMEOUT) }
}
