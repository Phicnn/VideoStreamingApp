package com.beswatch.app.data.stremio

enum class AnimeCompatibilityBlocker {
    DisabledProvider,
    ProviderNamespaceMismatch,
    AddonManifestMismatch,
    NoDeclaredStream,
    TypePrefixMismatch,
    RequiredConfiguration,
}

/** Declaration-only result; eligibility does not mean authentication, resolution, or playability. */
data class AnimeEpisodeEligibility(
    val blockers: Set<AnimeCompatibilityBlocker>,
) {
    val isEligible: Boolean get() = blockers.isEmpty()
}

/** Pure installed-declaration evaluator. No endpoints, streams, or configuration are produced. */
object AnimeEpisodeCompatibility {
    fun evaluate(
        addon: StremioAddon,
        manifest: StremioManifest,
        identity: AnimeEpisodeIdentity,
        catalog: StremioCatalogDefinition,
        suppliedValues: Map<String, String> = emptyMap(),
    ): AnimeEpisodeEligibility {
        val blockers = linkedSetOf<AnimeCompatibilityBlocker>()
        if (!addon.enabled) blockers += AnimeCompatibilityBlocker.DisabledProvider
        if (identity.providerNamespace != StremioAddonStore.normalizeBaseUrl(addon.url)) {
            blockers += AnimeCompatibilityBlocker.ProviderNamespaceMismatch
        }
        if (addon.id != manifest.id) blockers += AnimeCompatibilityBlocker.AddonManifestMismatch
        if (!manifest.permits("stream", identity.rawType, identity.rawVideoId)) {
            if (manifest.resources.contains("stream")) {
                blockers += AnimeCompatibilityBlocker.TypePrefixMismatch
            } else {
                blockers += AnimeCompatibilityBlocker.NoDeclaredStream
            }
        }
        if (catalog.extras.any { extra -> extra.isRequired && !isSupplied(extra, suppliedValues[extra.name]) }) {
            blockers += AnimeCompatibilityBlocker.RequiredConfiguration
        }
        return AnimeEpisodeEligibility(blockers)
    }

    private fun isSupplied(extra: StremioCatalogExtra, value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        return extra.name == "search" || extra.options.isEmpty() || extra.options.count { it == value } == 1
    }
}
