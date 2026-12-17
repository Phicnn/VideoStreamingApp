package com.beswatch.app.data.stremio

/**
 * Provider-scoped, immutable episode identity. The raw Stremio IDs are opaque: titles,
 * external database IDs, and inferred episode numbering are not alternate identities.
 */
data class AnimeEpisodeIdentity(
    val providerNamespace: String,
    val rawType: String,
    val rawMetaId: String,
    val rawVideoId: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
) {
    init {
        require(providerNamespace.isNotBlank()) { "Blank provider namespace" }
        require(rawType.isNotBlank()) { "Blank metadata type" }
        require(rawMetaId.isNotBlank()) { "Blank metadata id" }
        require(rawVideoId.isNotBlank()) { "Blank video id" }
        require(seasonNumber == null || seasonNumber >= 0) { "Negative season number" }
        require(episodeNumber == null || episodeNumber >= 0) { "Negative episode number" }
    }
}
