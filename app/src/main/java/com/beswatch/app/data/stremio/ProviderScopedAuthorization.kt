package com.beswatch.app.data.stremio

import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.ScopedAuthorityLease
import java.net.URI
import java.security.MessageDigest
import java.util.UUID
import java.util.Collections
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom

/** Exact source instance evaluated by the authority resolver; it contains no discovery stream data. */
data class AuthoritySource(
    val addon: StremioAddon,
    val manifest: StremioManifest,
    val catalog: StremioCatalogDefinition,
    val configurationValues: Map<String, String>,
    val sourceInstanceId: String? = null,
    val profileId: String? = null,
    val configurationGeneration: Long = 0,
)

/** One exact entry in the externally supplied owner identity table. */
data class AuthorityOwnerPath(
    val providerNamespace: String,
    val rawType: String,
    val rawMetaId: String,
    val rawVideoId: String,
    val addonId: String,
    val catalogId: String,
    val catalogType: String,
    val ownerInput: String,
)

/**
 * Immutable selected identity and exact scopes. Configuration values are process-local request
 * inputs, never serialized by the authority implementation. Discovery is deliberately not a host
 * role: its approved origin never authorizes media, redirects, segments, or keys.
 */
class AuthorityContext(
    val providerNamespace: String,
    val rawType: String,
    val rawMetaId: String,
    val rawVideoId: String,
    val addonId: String,
    val manifestVersion: String,
    val catalogId: String,
    val catalogType: String,
    configurationValues: Map<String, String>,
    val sourceRevision: String,
    val configurationDigest: String,
    val discoveryOrigin: String,
    mediaHosts: Set<String>,
    redirectHosts: Set<String>,
    segmentHosts: Set<String>,
    keyHosts: Set<String>,
) {
    val configurationValues: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(configurationValues))
    val mediaHosts: Set<String> = immutableSet(mediaHosts)
    val redirectHosts: Set<String> = immutableSet(redirectHosts)
    val segmentHosts: Set<String> = immutableSet(segmentHosts)
    val keyHosts: Set<String> = immutableSet(keyHosts)
}

/**
 * Caller-issued attestation. It must originate in a trusted owner/configuration actor outside
 * add-on manifests and stream responses. The opaque reference is proof linkage, not a user API
 * secret and not authentication to a third party. No factory accepts metadata, URLs, or headers.
 */
data class OwnerAuthorityEvidence(
    val opaqueIssuer: String,
    val proofReference: String,
    val ownerInput: String,
    val sourceRevision: String,
    val configurationDigest: String,
    val authorityOwner: Set<AuthorityOwnerPath>,
    val discoveryOrigin: String,
    val mediaHosts: Set<String>,
    val redirectHosts: Set<String> = emptySet(),
    val segmentHosts: Set<String> = emptySet(),
    val keyHosts: Set<String> = emptySet(),
    val expiresAtMillis: Long? = null,
    val canonicalSnapshot: CanonicalProviderSnapshot? = null,
    val issuedAtMillis: Long? = null,
    val revocationGeneration: Long? = null,
)

/** External policy input; absent or malformed evidence is never replaced by legacy metadata. */
fun interface OwnerAuthorityEvidenceProvider {
    fun evidenceFor(source: AuthoritySource, identity: AnimeEpisodeIdentity): OwnerAuthorityEvidence?

    /** Legacy trusted actors retain their API; the production repository rechecks live state. */
    fun isCurrent(source: AuthoritySource, identity: AnimeEpisodeIdentity, evidence: OwnerAuthorityEvidence): Boolean = true
}

fun interface OwnerAuthorityPolicy {
    fun resolve(source: AuthoritySource, identity: AnimeEpisodeIdentity): OwnerPermission
}

sealed interface OwnerPermission {
    data object OwnerRequired : OwnerPermission
    data object Rejected : OwnerPermission
    data class Accepted(
        val context: AuthorityContext,
        val owner: AnimePlaybackOwner,
        val lease: ScopedAuthorityLease,
    ) : OwnerPermission
}

/**
 * Resolves an explicitly attested owner and creates only a LOCAL, bounded, in-memory lease.
 * This is not a third-party authentication, authorization, or revocation protocol. Provider
 * configuration/authentication values may be required for eligibility but never confer ownership.
 */
class AuthorityResolver(
    private val evidenceProvider: OwnerAuthorityEvidenceProvider,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : OwnerAuthorityPolicy {
    override fun resolve(source: AuthoritySource, identity: AnimeEpisodeIdentity): OwnerPermission {
        return synchronized(ProviderAuthorizationInvalidation.lock) {
            runCatching { resolveVerified(source, identity) }.getOrElse { OwnerPermission.Rejected }
        }
    }

    private fun resolveVerified(source: AuthoritySource, identity: AnimeEpisodeIdentity): OwnerPermission {
        val addon = source.addon
        val manifest = source.manifest
        val catalog = source.catalog
        val namespace = StremioAddonStore.normalizeBaseUrl(addon.url) ?: return OwnerPermission.Rejected
        if (!addon.enabled || identity.providerNamespace != namespace || addon.id != manifest.id ||
            manifest.version != addon.version ||
            manifest.catalogs.none { it == catalog && it.id == catalog.id && it.type == catalog.type } ||
            !manifest.permits("stream", identity.rawType, identity.rawVideoId) ||
            !AnimeEpisodeCompatibility.evaluate(
                addon, manifest, identity, catalog, source.configurationValues,
            ).isEligible
        ) return OwnerPermission.Rejected

        val supplied = evidenceProvider.evidenceFor(source, identity) ?: return OwnerPermission.OwnerRequired
        // Copy every externally owned collection before validating or passing it to the registry.
        val evidence = supplied.copy(
            authorityOwner = immutableSet(supplied.authorityOwner),
            mediaHosts = immutableSet(supplied.mediaHosts),
            redirectHosts = immutableSet(supplied.redirectHosts),
            segmentHosts = immutableSet(supplied.segmentHosts),
            keyHosts = immutableSet(supplied.keyHosts),
        )
        if (evidence.opaqueIssuer.isBlank() || evidence.proofReference.isBlank() ||
            evidence.ownerInput.isBlank() || evidence.sourceRevision.isBlank() ||
            evidence.configurationDigest.isBlank() || evidence.authorityOwner.isEmpty()
        ) return OwnerPermission.Rejected

        val snapshot = evidence.canonicalSnapshot
        if (snapshot != null && !snapshot.matches(source)) return OwnerPermission.Rejected
        // Legacy fingerprints are retained only for the existing injected trusted-actor API.
        val sourceRevision = snapshot?.sourceRevision ?: sourceRevision(source)
        val configurationDigest = snapshot?.configurationDigest ?: configurationDigest(source, sourceRevision)
        if (evidence.sourceRevision != sourceRevision ||
            evidence.configurationDigest != configurationDigest
        ) return OwnerPermission.Rejected

        if (evidence.ownerInput != addon.id) return OwnerPermission.Rejected
        val path = AuthorityOwnerPath(
            namespace, identity.rawType, identity.rawMetaId, identity.rawVideoId,
            addon.id, catalog.id, catalog.type, addon.id,
        )
        // ownerInput is the exact external owner key for this path, not a title/position conversion.
        if (evidence.authorityOwner.singleOrNull() != path) return OwnerPermission.Rejected

        val discoveryOrigin = namespace
        val discoveryHost = URI(namespace).host?.lowercase() ?: return OwnerPermission.Rejected
        if (evidence.discoveryOrigin != discoveryOrigin || discoveryHost.isBlank()) {
            return OwnerPermission.Rejected
        }
        val context = AuthorityContext(
            namespace, identity.rawType, identity.rawMetaId, identity.rawVideoId,
            addon.id, manifest.version, catalog.id, catalog.type, source.configurationValues,
            sourceRevision, configurationDigest, discoveryOrigin, evidence.mediaHosts,
            evidence.redirectHosts, evidence.segmentHosts, evidence.keyHosts,
        )
        val ownerNonce = UUID.randomUUID().toString()
        val authorization = runCatching {
            AnimeOwnerAuthorization(
                providerNamespace = namespace,
                mediaHosts = evidence.mediaHosts,
                redirectHosts = evidence.redirectHosts,
                segmentHosts = evidence.segmentHosts,
                keyHosts = evidence.keyHosts,
                authorityLeaseId = UUID.randomUUID().toString(),
                authorityLeaseNonce = ownerNonce,
                authoritySourceRevision = sourceRevision,
                authorityConfigurationDigest = configurationDigest,
            )
        }.getOrElse { return OwnerPermission.Rejected }

        val now = nowMillis()
        val requestedExpiry = evidence.expiresAtMillis
        if (snapshot != null && (requestedExpiry == null || evidence.issuedAtMillis == null ||
                evidence.issuedAtMillis > now || now - evidence.issuedAtMillis >= MAX_LEASE_MILLIS ||
                requestedExpiry - evidence.issuedAtMillis !in 1..MAX_LEASE_MILLIS ||
                evidence.revocationGeneration != ProviderAuthorizationInvalidation.generation(namespace))
        ) return OwnerPermission.Rejected
        if (requestedExpiry != null && requestedExpiry <= now) return OwnerPermission.Rejected
        val expiresAt = minOf(requestedExpiry ?: (now + MAX_LEASE_MILLIS), now + MAX_LEASE_MILLIS)
        val lease = ScopedAuthorityLease(
            id = requireNotNull(authorization.authorityLeaseId),
            ownerNonce = ownerNonce,
            identity = identity,
            sourceRevision = sourceRevision,
            configurationDigest = configurationDigest,
            discoveryOrigin = discoveryOrigin,
            mediaHosts = authorization.mediaHosts,
            redirectHosts = authorization.redirectHosts,
            segmentHosts = authorization.segmentHosts,
            keyHosts = authorization.keyHosts,
            expiresAtMillis = expiresAt,
        )
        if (!evidenceProvider.isCurrent(source, identity, evidence) ||
            snapshot != null && !snapshot.matches(source) ||
            !PlaybackHostRegistry.registerScope(lease, now)
        ) return OwnerPermission.Rejected
        return OwnerPermission.Accepted(context, AnimePlaybackOwner(authorization), lease)
    }

    private fun sourceRevision(source: AuthoritySource): String = digest(
        buildList {
            appendFields(this, source.addon.url, source.addon.id, source.addon.version, source.addon.enabled.toString())
            source.addon.types.forEach { appendFields(this, it) }
            source.addon.resources.forEach { appendFields(this, it) }
            source.addon.idPrefixes.forEach { appendFields(this, it) }
        },
    )

    private fun configurationDigest(source: AuthoritySource, revision: String): String = digest(
        buildList {
            appendFields(this, revision, source.manifest.id, source.manifest.version)
            source.manifest.resourceScopes.forEach { scope ->
                appendFields(this, scope.name)
                scope.types.orEmpty().forEach { appendFields(this, it) }
                scope.idPrefixes.orEmpty().forEach { appendFields(this, it) }
            }
            appendFields(this, source.catalog.id, source.catalog.type)
            source.catalog.extras.forEach { extra ->
                appendFields(this, extra.name, extra.isRequired.toString())
                extra.options.forEach { appendFields(this, it) }
            }
            source.configurationValues.toSortedMap().forEach { (key, value) -> appendFields(this, key, value) }
        },
    )
    private fun appendFields(buffer: MutableList<String>, vararg values: String) {
        values.forEach { value ->
            buffer.add(value.length.toString())
            buffer.add(value)
        }
    }    private fun digest(fields: List<String>): String = MessageDigest.getInstance("SHA-256")
        .digest(fields.joinToString(separator = "|").toByteArray(Charsets.UTF_8))
        .joinToString(separator = "") { "%02x".format(it) }

    private companion object {
        const val MAX_LEASE_MILLIS = 60_000L
    }
}

internal fun <T> immutableSet(values: Collection<T>): Set<T> =
    Collections.unmodifiableSet(LinkedHashSet(values))

/**
 * Process-wide serialization point for store mutations, evidence checks and lease issuance.
 * No observer/lease/nonce is persisted. A change-and-revert cannot revive an earlier generation.
 */
internal object ProviderAuthorizationInvalidation {
    val lock = Any()
    private val generations = mutableMapOf<String, Long>()
    private val consentNamespaces = mutableMapOf<Pair<String, String>, MutableSet<String>>()
    private val observedRevisions = mutableMapOf<Pair<String, String>, Pair<Long, String>>()

    fun generation(namespace: String): Long = synchronized(lock) { generations[namespace] ?: 0L }

    fun bind(sourceInstanceId: String, profileId: String, namespace: String) = synchronized(lock) {
        consentNamespaces.getOrPut(sourceInstanceId to profileId) { mutableSetOf() }.add(namespace)
    }

    fun invalidate(namespaces: Set<String>) = synchronized(lock) {
        namespaces.forEach {
            generations[it] = Math.addExact(generation(it), 1L)
            PlaybackHostRegistry.invalidateByNamespace(it)
        }
    }

    fun invalidateConsent(sourceInstanceId: String, profileId: String) = synchronized(lock) {
        invalidate(consentNamespaces[sourceInstanceId to profileId].orEmpty().toSet())
    }

    fun observe(snapshot: CanonicalProviderSnapshot): Boolean = synchronized(lock) {
        val key = snapshot.sourceInstanceId to snapshot.profileId
        val previous = observedRevisions[key]
        if (previous != null && previous.first == snapshot.revocationGeneration &&
            previous.second != snapshot.configurationDigest
        ) {
            invalidate(setOf(snapshot.providerNamespace))
            observedRevisions.remove(key)
            false
        } else {
            observedRevisions[key] = snapshot.revocationGeneration to snapshot.configurationDigest
            true
        }
    }
}

/**
 * A scalar-only immutable value: no configuration values or mutable manifest objects escape.
 * Configuration MACs use a process-local random key, not a dictionary-testable plain secret hash.
 * Equal inputs in a process have equal snapshots; restart intentionally requires fresh evidence.
 */
data class CanonicalProviderSnapshot private constructor(
    val sourceInstanceId: String,
    val profileId: String,
    val providerId: String,
    val providerNamespace: String,
    val addonId: String,
    val addonVersion: String,
    val rightsRevision: String,
    val catalogId: String,
    val catalogType: String,
    val configurationGeneration: Long,
    val revocationGeneration: Long,
    val manifestDigest: String,
    val configurationValueDigest: String,
    val sourceRevision: String,
    val configurationDigest: String,
) {
    fun scopeFor(identity: AnimeEpisodeIdentity): String = canonicalDigest(listOf(
        "scope-v1", sourceInstanceId, profileId, catalogId, catalogType,
        identity.providerNamespace, identity.rawType, identity.rawMetaId, identity.rawVideoId,
    ))

    internal fun matches(source: AuthoritySource): Boolean = runCatching {
        source.sourceInstanceId == sourceInstanceId && source.profileId == profileId &&
            source.configurationGeneration == configurationGeneration &&
            StremioAddonStore.normalizeBaseUrl(source.addon.url) == providerNamespace &&
            source.addon.id == addonId && source.addon.version == addonVersion &&
            source.addon.enabled && source.manifest.id == addonId && source.manifest.version == addonVersion &&
            source.catalog.id == catalogId && source.catalog.type == catalogType &&
            manifestDigest(source) == manifestDigest &&
            configurationMac(source.configurationValues) == configurationValueDigest &&
            ProviderAuthorizationInvalidation.generation(providerNamespace) == revocationGeneration
    }.getOrDefault(false)

    companion object {
        fun create(source: AuthoritySource, profile: AuthorizedProviderProfile): CanonicalProviderSnapshot? =
            synchronized(ProviderAuthorizationInvalidation.lock) {
                runCatching {
                    val instance = requireNotNull(source.sourceInstanceId)
                    require(authorizationLabel(instance) && source.profileId == profile.profileId)
                    require(source.configurationGeneration >= 0 && source.addon.enabled)
                    require(StremioAddonStore.normalizeBaseUrl(source.addon.url) == profile.namespace)
                    require(source.addon.id == profile.addonId && source.manifest.id == profile.addonId)
                    require(source.addon.version.isNotBlank() && source.addon.version == source.manifest.version)
                    val manifest = manifestDigest(source)
                    val values = configurationMac(source.configurationValues)
                    val generation = ProviderAuthorizationInvalidation.generation(profile.namespace)
                    val revision = canonicalDigest(listOf(
                        "source-v1", instance, profile.profileId, profile.providerId, profile.namespace,
                        profile.addonId, source.addon.version, profile.rightsRevision, profile.issuerId,
                        canonicalDigest(profile.mediaHosts.sorted()), canonicalDigest(profile.redirectHosts.sorted()),
                        canonicalDigest(profile.segmentHosts.sorted()), canonicalDigest(profile.keyHosts.sorted()),
                        generation.toString(), manifest,
                    ))
                    CanonicalProviderSnapshot(
                        instance, profile.profileId, profile.providerId, profile.namespace, profile.addonId,
                        source.addon.version, profile.rightsRevision, source.catalog.id, source.catalog.type,
                        source.configurationGeneration, generation, manifest, values, revision,
                        canonicalDigest(listOf("configuration-v1", revision, source.configurationGeneration.toString(), values)),
                    )
                }.getOrNull()
            }

        private val configurationKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        private fun configurationMac(values: Map<String, String>): String {
            require(values.size <= 128)
            val fields = buildList {
                add("configuration-values-v1")
                values.toSortedMap().forEach { (key, value) -> add(key); add(value) }
            }
            return Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(configurationKey, "HmacSHA256"))
                doFinal(canonicalBytes(fields)).hex()
            }
        }

        private fun catalogDigest(catalog: StremioCatalogDefinition): String = canonicalDigest(listOf(
            "catalog", catalog.id, catalog.type,
            canonicalDigest(catalog.extras.map {
                canonicalDigest(listOf("extra", it.name, it.isRequired.toString(), canonicalDigest(it.options.distinct().sorted())))
            }.distinct().sorted()),
        ))

        private fun manifestDigest(source: AuthoritySource): String {
            val manifest = source.manifest
            val selected = catalogDigest(source.catalog)
            val catalogs = manifest.catalogs.filter { it.id == source.catalog.id && it.type == source.catalog.type }
                .map(::catalogDigest).distinct()
            require(catalogs == listOf(selected))
            // Ambiguous same-name extra definitions are not configuration authority.
            require(source.catalog.extras.groupBy { it.name }.values.all { extras ->
                extras.map { it.copy(options = it.options.distinct().sorted()) }.distinct().size == 1
            })
            val resources = manifest.resourceScopes.filter { it.name in manifest.resources }.map {
                canonicalDigest(listOf(
                    "resource", it.name,
                    canonicalDigest((it.types ?: manifest.manifestTypes).distinct().sorted()),
                    canonicalDigest((it.idPrefixes ?: manifest.manifestIdPrefixes).distinct().sorted()),
                ))
            }.distinct().sorted()
            return canonicalDigest(listOf(
                "manifest-v1", manifest.id, manifest.version,
                canonicalDigest(manifest.resources.distinct().sorted()), canonicalDigest(resources),
                canonicalDigest(manifest.types.distinct().sorted()), canonicalDigest(manifest.idPrefixes.distinct().sorted()),
                canonicalDigest(source.addon.types.distinct().sorted()),
                canonicalDigest(source.addon.resources.distinct().sorted()),
                canonicalDigest(source.addon.idPrefixes.distinct().sorted()), selected,
            ))
        }
    }
}

private fun canonicalBytes(fields: List<String>): ByteArray {
    require(fields.size <= 4096)
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { output ->
        output.writeInt(fields.size)
        fields.forEach {
            val value = it.toByteArray(Charsets.UTF_8)
            require(value.size <= 64 * 1024 && bytes.size() + value.size + 4 <= 256 * 1024)
            output.writeInt(value.size)
            output.write(value)
        }
    }
    return bytes.toByteArray()
}

private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
private fun canonicalDigest(fields: List<String>): String =
    MessageDigest.getInstance("SHA-256").digest(canonicalBytes(fields)).hex()
