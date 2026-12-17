package com.beswatch.app.ui.stremio

import com.beswatch.app.data.stremio.AnimeCandidateDecision
import com.beswatch.app.data.stremio.AnimeCandidateFailure
import com.beswatch.app.data.stremio.AnimeEpisodeCompatibility
import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import com.beswatch.app.data.stremio.AnimePlaybackCandidateFactory
import com.beswatch.app.data.stremio.AnimePlaybackOwner
import com.beswatch.app.data.stremio.AuthoritySource
import com.beswatch.app.data.stremio.OwnerAuthorityPolicy
import com.beswatch.app.data.stremio.OwnerPermission
import com.beswatch.app.data.stremio.AnimeStreamDiscovery
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.stremio.StremioAddon
import com.beswatch.app.data.stremio.StremioCatalogDefinition
import com.beswatch.app.data.stremio.StremioDiscovery
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.StremioMeta
import com.beswatch.app.data.stremio.StremioMetaVideo
import com.beswatch.app.data.stremio.StremioIdentityMapper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One fetched details response and the exact installed/catalog declarations that authorized it. */
data class AnimeSourceBinding(
    val addon: StremioAddon,
    val namespace: String,
    val manifest: StremioManifest,
    val catalog: StremioCatalogDefinition,
    val values: Map<String, String>,
    val meta: StremioMeta,
)

data class AnimeEpisodeSelection(
    val identity: AnimeEpisodeIdentity,
    val decision: AnimeCandidateDecision,
)

/**
 * Explicit episode interaction only. Production has no owner and therefore never performs the
 * stream lookup. Tests or a future explicit owner UI may inject an owner, never catalog metadata.
 */
class AnimeEpisodeSelectionController(
    private val ownerProvider: () -> AnimePlaybackOwner? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val discover: suspend (AnimeSourceBinding, AnimeEpisodeIdentity) -> StremioDiscovery = { binding, identity ->
        AnimeStreamDiscovery().discover(
            binding.addon, binding.manifest, identity, binding.catalog, binding.values,
        )
    },
    private val candidates: (AnimeEpisodeIdentity, AnimePlaybackOwner?, StremioDiscovery) -> AnimeCandidateDecision =
        AnimePlaybackCandidateFactory()::select,
) {
    @Volatile
    private var ownerAuthorityPolicy: OwnerAuthorityPolicy? = null

    /** Explicit trusted-caller binding; no default policy or global owner is installed. */
    fun setOwnerAuthorityPolicy(policy: OwnerAuthorityPolicy?) {
        ownerAuthorityPolicy = policy
    }

    fun contains(binding: AnimeSourceBinding, video: StremioMetaVideo): Boolean =
        binding.meta.videos.any { it === video }

    suspend fun selectEpisode(
        binding: AnimeSourceBinding,
        video: StremioMetaVideo,
    ): AnimeEpisodeSelection? = withContext(ioDispatcher) {
        if (!contains(binding, video)) return@withContext null
        val identity = StremioIdentityMapper.animeEpisode(binding.meta, video, binding.namespace)
            ?: return@withContext null
        val eligibility = AnimeEpisodeCompatibility.evaluate(
            binding.addon, binding.manifest, identity, binding.catalog, binding.values,
        )
        if (!eligibility.isEligible) {
            return@withContext AnimeEpisodeSelection(
                identity, AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.UNAVAILABLE),
            )
        }
        val owner = resolveOwner(binding, identity) ?: return@withContext AnimeEpisodeSelection(
            identity, AnimeCandidateDecision.Unavailable(AnimeCandidateFailure.OWNER_REQUIRED),
        )
        val discovery = discover(binding, identity)
        AnimeEpisodeSelection(identity, candidates(identity, owner, discovery))
    }

    private fun resolveOwner(
        binding: AnimeSourceBinding,
        identity: AnimeEpisodeIdentity,
    ): AnimePlaybackOwner? {
        val policy = ownerAuthorityPolicy ?: return ownerProvider()
        val accepted = policy.resolve(
            AuthoritySource(binding.addon, binding.manifest, binding.catalog, binding.values), identity,
        ) as? OwnerPermission.Accepted ?: return null
        val context = accepted.context
        val authorization = accepted.owner.authorization
        val lease = accepted.lease
        if (context.providerNamespace != identity.providerNamespace || context.rawType != identity.rawType ||
            context.rawMetaId != identity.rawMetaId || context.rawVideoId != identity.rawVideoId ||
            context.addonId != binding.addon.id || context.manifestVersion != binding.manifest.version ||
            context.catalogId != binding.catalog.id || context.catalogType != binding.catalog.type ||
            context.configurationValues != binding.values ||
            authorization.providerNamespace != identity.providerNamespace ||
            authorization.authorityLeaseId != lease.id || authorization.authorityLeaseNonce != lease.ownerNonce ||
            authorization.authoritySourceRevision != lease.sourceRevision ||
            authorization.authorityConfigurationDigest != lease.configurationDigest ||
            context.sourceRevision != lease.sourceRevision ||
            context.configurationDigest != lease.configurationDigest || lease.identity != identity
        ) return null
        return accepted.owner.takeIf {
            PlaybackHostRegistry.validScope(
                lease.id, lease.ownerNonce, identity, lease.sourceRevision,
                lease.configurationDigest ?: return null,
            )
        }
    }
}
