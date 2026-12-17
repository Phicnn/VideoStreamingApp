package com.beswatch.app.data.stremio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.coroutineContext
import java.net.URI
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.ScopedTransportPolicy
import com.beswatch.app.data.playback.ScopedRequestRole
import com.beswatch.app.data.playback.ScopedCredentialPolicy

/** Trusted composition supplies a LIVE source reader, never an installed URL as permission. */
class ScopedDiscoveryAuthority private constructor(
    internal val permission: OwnerPermission.Accepted,
    internal val snapshot: CanonicalProviderSnapshot,
    private val profile: AuthorizedProviderProfile,
    private val currentSource: () -> AuthoritySource?,
    private val nowMillis: () -> Long,
) {
    internal fun valid(source: AuthoritySource, identity: AnimeEpisodeIdentity): Boolean = runCatching {
        val lease = permission.lease
        val context = permission.context
        val current = currentSource() ?: return false
        val authorization = permission.owner.authorization
        snapshot.matches(current) && snapshot.matches(source) &&
            CanonicalProviderSnapshot.create(current, profile) == snapshot &&
            CanonicalProviderSnapshot.create(source, profile) == snapshot &&
            identity == lease.identity && identity.providerNamespace == snapshot.providerNamespace &&
            context.providerNamespace == snapshot.providerNamespace && context.addonId == snapshot.addonId &&
            context.manifestVersion == snapshot.addonVersion && context.configurationValues == source.configurationValues &&
            context.rawType == identity.rawType && context.rawMetaId == identity.rawMetaId &&
            context.rawVideoId == identity.rawVideoId &&
            context.catalogId == snapshot.catalogId && context.catalogType == snapshot.catalogType &&
            context.sourceRevision == snapshot.sourceRevision &&
            context.configurationDigest == snapshot.configurationDigest &&
            lease.sourceRevision == snapshot.sourceRevision && lease.configurationDigest == snapshot.configurationDigest &&
            lease.discoveryOrigin == snapshot.providerNamespace &&
            authorization.authorityLeaseId == lease.id && authorization.authorityLeaseNonce == lease.ownerNonce &&
            authorization.authoritySourceRevision == lease.sourceRevision &&
            authorization.authorityConfigurationDigest == lease.configurationDigest &&
            authorization.providerNamespace == snapshot.providerNamespace &&
            authorization.mediaHosts == lease.mediaHosts && authorization.redirectHosts == lease.redirectHosts &&
            authorization.segmentHosts == lease.segmentHosts && authorization.keyHosts == lease.keyHosts &&
            lease.mediaHosts == profile.mediaHosts && lease.redirectHosts == profile.redirectHosts &&
            lease.segmentHosts == profile.segmentHosts && lease.keyHosts == profile.keyHosts &&
            PlaybackHostRegistry.scopedLease(lease.id, lease.ownerNonce, nowMillis()) == lease &&
            PlaybackHostRegistry.validScope(
                lease.id, lease.ownerNonce, identity, snapshot.sourceRevision, snapshot.configurationDigest, nowMillis(),
            )
    }.getOrDefault(false)

    internal fun source(addon: StremioAddon, manifest: StremioManifest,
                        catalog: StremioCatalogDefinition, values: Map<String, String>) = AuthoritySource(
        addon, manifest, catalog, values, snapshot.sourceInstanceId, snapshot.profileId, snapshot.configurationGeneration,
    )

    internal fun transport(endpoint: String): ScopedTransportPolicy? =
        ScopedTransportPolicy.createForAuthority(
            permission.lease, endpoint, ScopedRequestRole.DISCOVERY, nowMillis,
        ) {
            val current = currentSource()
            current != null && valid(current, permission.lease.identity)
        }

    override fun toString() = "ScopedDiscoveryAuthority([redacted])"

    companion object {
        fun create(
            permission: OwnerPermission.Accepted,
            snapshot: CanonicalProviderSnapshot,
            profile: AuthorizedProviderProfile,
            currentSource: () -> AuthoritySource?,
            nowMillis: () -> Long = System::currentTimeMillis,
        ): ScopedDiscoveryAuthority? {
            val authority = ScopedDiscoveryAuthority(permission, snapshot, profile, currentSource, nowMillis)
            val source = runCatching { currentSource() }.getOrNull() ?: return null
            if (!authority.valid(source, permission.lease.identity)) return null
            val credentialsBound = ScopedCredentialPolicy.bind(
                permission.lease, snapshot.providerNamespace, profile.providerId,
                snapshot.sourceRevision, snapshot.configurationDigest,
                permission.owner.authorization.credentialGrants, nowMillis,
            )
            return authority.takeIf { credentialsBound }
        }
    }
}

/** Not a copyable metadata record: only a completed, still-live scoped lookup issues provenance. */
class ScopedAnimeDiscovery private constructor(
    internal val authority: ScopedDiscoveryAuthority,
    internal val source: AuthoritySource,
    internal val identity: AnimeEpisodeIdentity,
    val discovery: StremioDiscovery,
) {
    internal fun valid(owner: AnimePlaybackOwner, identity: AnimeEpisodeIdentity): Boolean =
        this.identity == identity && authority.permission.owner == owner && authority.valid(source, identity)

    override fun toString() = "ScopedAnimeDiscovery([redacted])"

    companion object {
        internal fun issue(authority: ScopedDiscoveryAuthority, source: AuthoritySource,
                           identity: AnimeEpisodeIdentity, discovery: StremioDiscovery) =
            ScopedAnimeDiscovery(authority, source, identity, discovery)
    }
}

/**
 * Explicit metadata-only discovery of an already validated Anime episode.
 * No new provider/auth mapping, player, progress write, URL or endpoint is synthesized from a title.
 * Only the existing Stremio boundary is called after all declaration/configuration gates pass.
 */
class AnimeStreamDiscovery(
    private val loadStreams: (suspend (String) -> List<StremioStream>)? = null,
) {
    suspend fun discoverScoped(
        authority: ScopedDiscoveryAuthority,
        addon: StremioAddon,
        manifest: StremioManifest,
        identity: AnimeEpisodeIdentity,
        catalog: StremioCatalogDefinition,
        suppliedValues: Map<String, String> = emptyMap(),
    ): ScopedAnimeDiscovery? {
        val source = authority.source(addon, manifest, catalog, suppliedValues.toMap())
        if (!authority.valid(source, identity)) return null
        val result = discover(addon, manifest, identity, catalog, suppliedValues, authority)
        if (!authority.valid(source, identity) || result.failures.isNotEmpty()) return null
        return ScopedAnimeDiscovery.issue(authority, source, identity, result)
    }

    suspend fun discover(
        addon: StremioAddon,
        manifest: StremioManifest,
        identity: AnimeEpisodeIdentity,
        catalog: StremioCatalogDefinition,
        suppliedValues: Map<String, String> = emptyMap(),
        authority: ScopedDiscoveryAuthority? = null,
    ): StremioDiscovery {
        val blockers = AnimeEpisodeCompatibility.evaluate(addon, manifest, identity, catalog, suppliedValues).blockers
        if (blockers.isNotEmpty()) return StremioDiscovery(
            sources = emptyList(),
            failures = blockers.map { StremioAddonFailure(addon.id, addon.name, it.name) },
            eligibleAddons = 0,
        )
        val source = authority?.source(addon, manifest, catalog, suppliedValues)
        if (authority == null || source == null || !authority.valid(source, identity)) {
            return failure(addon, "OwnerRequired").copy(eligibleAddons = 0)
        }
        try {
            val endpoint = StremioAddonStore.streamEndpoint(addon.url, identity.rawType, identity.rawVideoId)
            val scope = authority.transport(endpoint) ?: return failure(addon, "Security")
            val streams = withTimeout(15_000L) {
                // Reuse the existing parser/bounded response loop with explicit scoped transport.
                loadStreams?.invoke(endpoint) ?: run {
                    StremioClient(scope).fetchStreams(endpoint)
                }
            }
            if (!authority.valid(source, identity)) return failure(addon, "Security")
            return StremioDiscovery(
                sources = streams.mapNotNull { it.directSourceOrNull(addon) },
                failures = emptyList(),
                eligibleAddons = 1,
            )
        } catch (timeout: TimeoutCancellationException) {
            if (!coroutineContext.isActive) throw timeout
            return failure(addon, "Timeout")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: StremioSecurityException) {
            return failure(addon, "Security")
        } catch (_: StremioProviderException) {
            return failure(addon, "Provider")
        } catch (_: Exception) {
            return failure(addon, "Provider")
        }
    }

    private fun failure(addon: StremioAddon, reason: String) = StremioDiscovery(
        sources = emptyList(),
        failures = listOf(StremioAddonFailure(addon.id, addon.name, reason)),
        eligibleAddons = 1,
    )

    private fun StremioStream.directSourceOrNull(addon: StremioAddon): StremioSource? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return null
        val path = uri.path.lowercase()
        if (!path.endsWith(".mp4") && !path.endsWith(".m3u8")) return null
        return StremioSource(
            addonId = addon.id,
            addonName = addon.name,
            addonUrl = addon.url,
            url = url,
            title = title,
            description = description,
            quality = quality,
            mimeType = mimeType,
            headers = headers,
            host = uri.host.orEmpty().lowercase(),
        )
    }
}
