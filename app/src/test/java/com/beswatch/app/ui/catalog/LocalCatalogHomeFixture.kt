package com.beswatch.app.ui.catalog

import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.playability.PlayabilityCoordinator
import com.beswatch.app.data.playability.PlayabilityEvidence
import com.beswatch.app.data.playability.PlayabilityRecord
import com.beswatch.app.data.playability.PlayabilityState
import com.beswatch.app.data.playability.PlayabilityTtl

/**
 * Hermetic Home activity: no registry, no network. The playability coordinator verifies whatever the test
 * feeds it, so shelf and section behaviour is deterministic. Demo catalogue was retired, so nothing here
 * fabricates titles, years or types.
 */
open class LocalCatalogHomeFixture : CatalogHomeActivity() {
    override val tmdbHomeEnabled: Boolean get() = false
    override suspend fun lookupCatalogueMetadata(title: String, date: String?): com.beswatch.app.data.tmdb.TmdbLookup? = null
    override fun createCatalogIndexStore(): com.beswatch.app.data.catalog.CatalogIndexStore? = null
    override fun readHomeSources(): List<HomeSource> = sources
    override suspend fun loadHomeSource(source: HomeSource): List<HomeSourceItem> = contents
    override fun createPlayabilityCoordinator() = PlayabilityCoordinator(verifier = { source, item ->
        PlayabilityRecord(source.key, source.provider, item.id, PlayabilityState.VERIFIED,
            PlayabilityEvidence.STREAM_PROBE, System.currentTimeMillis(), PlayabilityTtl.of(source.provider))
    })
    override suspend fun loadContinueItems() = emptyList<com.beswatch.app.data.archive.ArchiveEntry>()
    override suspend fun loadHomeFavorites() = favorites
    override suspend fun loadEmbeddedMyListThumbnail(identifier: String): android.graphics.Bitmap? = null
    override suspend fun loadContinueThumbnail(identifier: String): android.graphics.Bitmap? = null
    companion object {
        /** Tests that need grid rows seed these before building the activity; defaults keep it empty. */
        var sources = emptyList<HomeSource>()
        var contents = emptyList<HomeSourceItem>()
        var favorites = emptyList<com.beswatch.app.data.archive.ArchiveEntry>()
    }
}
