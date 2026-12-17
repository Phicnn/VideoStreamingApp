package com.beswatch.app.data.stremio

import android.content.Context
import android.os.SystemClock

/**
 * A pre-verified entitlement, supplied only by reviewed application composition. This is NOT a
 * parser for a provider response and there is deliberately no public submit/promote-evidence API.
 * Hosts come exclusively from the reviewed profile, never from this evidence or a stream result.
 */
internal data class TrustedProviderEntitlement(
    val snapshot: CanonicalProviderSnapshot,
    val identity: AnimeEpisodeIdentity,
    val issuerId: String,
    val rightsReference: String,
    val issuedAtMillis: Long,
    val expiresAtMillis: Long,
)

/** Implementations must return already verified, cached state; no network or login in this call. */
internal fun interface TrustedProviderEvidenceSource {
    fun current(snapshot: CanonicalProviderSnapshot, identity: AnimeEpisodeIdentity): TrustedProviderEntitlement?
}

/**
 * The production evidence boundary. Consent AND a currently installed exact source AND independently
 * trusted entitlement are mandatory. Public construction has no approved profiles/evidence source:
 * installing an add-on or writing consent cannot activate authorization.
 */
class ProviderAuthorizationRepository internal constructor(
    private val installedAddons: () -> List<StremioAddon>,
    private val activeConsent: (String, String, Long) -> ProviderConsentRecord?,
    profiles: Collection<AuthorizedProviderProfile>,
    private val trustedEvidence: TrustedProviderEvidenceSource,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val elapsedMillis: () -> Long = SystemClock::elapsedRealtime,
) : OwnerAuthorityEvidenceProvider {
    private val profiles = profiles.associateBy { it.profileId }.also { require(it.size == profiles.size) }
    private val deadlines = mutableMapOf<TrustedProviderEntitlement, Long>()

    /** Same validation for isolated, process-local compositions; never installs a user source. */
    internal constructor(
        addons: StremioAddonStore,
        consents: ProviderAuthorizationStore,
        profiles: Collection<AuthorizedProviderProfile>,
        trustedEvidence: TrustedProviderEvidenceSource,
        nowMillis: () -> Long = System::currentTimeMillis,
        elapsedMillis: () -> Long = SystemClock::elapsedRealtime,
    ) : this(addons::read, consents::activeConsent, profiles, trustedEvidence, nowMillis, elapsedMillis)

    constructor(context: Context) : this(
        StremioAddonStore(context), ProviderAuthorizationStore(context), emptyList(),
        TrustedProviderEvidenceSource { _, _ -> null },
    )

    override fun evidenceFor(source: AuthoritySource, identity: AnimeEpisodeIdentity): OwnerAuthorityEvidence? =
        synchronized(ProviderAuthorizationInvalidation.lock) {
            runCatching { evidenceVerified(source, identity) }.getOrNull()
        }

    override fun isCurrent(
        source: AuthoritySource,
        identity: AnimeEpisodeIdentity,
        evidence: OwnerAuthorityEvidence,
    ): Boolean = synchronized(ProviderAuthorizationInvalidation.lock) {
        val current = evidenceFor(source, identity) ?: return false
        current.opaqueIssuer == evidence.opaqueIssuer && current.proofReference == evidence.proofReference &&
            current.ownerInput == evidence.ownerInput && current.sourceRevision == evidence.sourceRevision &&
            current.configurationDigest == evidence.configurationDigest &&
            current.canonicalSnapshot == evidence.canonicalSnapshot &&
            current.issuedAtMillis == evidence.issuedAtMillis &&
            current.revocationGeneration == evidence.revocationGeneration &&
            current.authorityOwner == evidence.authorityOwner && current.discoveryOrigin == evidence.discoveryOrigin &&
            current.mediaHosts == evidence.mediaHosts && current.redirectHosts == evidence.redirectHosts &&
            current.segmentHosts == evidence.segmentHosts && current.keyHosts == evidence.keyHosts &&
            evidence.expiresAtMillis != null && evidence.expiresAtMillis <= requireNotNull(current.expiresAtMillis)
    }

    private fun evidenceVerified(source: AuthoritySource, identity: AnimeEpisodeIdentity): OwnerAuthorityEvidence? {
        val profile = profiles[source.profileId] ?: return null
        val instance = source.sourceInstanceId ?: return null
        ProviderAuthorizationInvalidation.bind(instance, profile.profileId, profile.namespace)
        val installed = installedAddons().singleOrNull { it.url == profile.namespace && it.enabled } ?: return null
        if (installed.id != profile.addonId || identity.providerNamespace != profile.namespace) return null
        val snapshot = CanonicalProviderSnapshot.create(source.copy(addon = installed), profile) ?: return null
        if (!snapshot.matches(source) || !AnimeEpisodeCompatibility.evaluate(
                installed, source.manifest, identity, source.catalog, source.configurationValues,
            ).isEligible
        ) return null

        // Also catches changes outside the add-on store, including from another repository.
        if (!ProviderAuthorizationInvalidation.observe(snapshot)) return null
        val now = nowMillis()
        val consent = activeConsent(instance, profile.profileId, now) ?: return null
        if (!consent.activeAt(now) || consent.sourceInstanceId != instance || consent.profileId != profile.profileId ||
            consent.scope != snapshot.scopeFor(identity) || consent.policyRevision != profile.rightsRevision ||
            consent.configurationGeneration != snapshot.configurationGeneration
        ) return null
        val trusted = trustedEvidence.current(snapshot, identity) ?: return null
        if (trusted.snapshot != snapshot || trusted.identity != identity || trusted.issuerId != profile.issuerId ||
            !authorizationLabel(trusted.rightsReference) || trusted.rightsReference != consent.rightsReference ||
            trusted.issuedAtMillis > now || now - trusted.issuedAtMillis !in 0 until MAX_EVIDENCE_MILLIS ||
            trusted.expiresAtMillis <= now ||
            trusted.expiresAtMillis - trusted.issuedAtMillis !in 1..MAX_EVIDENCE_MILLIS
        ) return null
        val elapsed = elapsedMillis()
        // Fixed monotonic deadline per verified proof: wall-clock rollback cannot reissue authority.
        val deadline = deadlines.getOrPut(trusted) {
            elapsed + minOf(trusted.expiresAtMillis - now, consent.expiresAtMillis - now)
        }
        if (elapsed >= deadline) return null
        // The trusted cache contract is synchronous, but a reentrant callback may still revoke or
        // mutate the source. Never return evidence from before that successful mutation.
        val current = installedAddons().singleOrNull { it.url == profile.namespace } ?: return null
        if (!snapshot.matches(source.copy(addon = current)) ||
            activeConsent(instance, profile.profileId, nowMillis()) != consent
        ) return null
        val expiry = minOf(trusted.expiresAtMillis, consent.expiresAtMillis, now + (deadline - elapsed))
        return OwnerAuthorityEvidence(
            opaqueIssuer = profile.issuerId,
            proofReference = trusted.rightsReference,
            ownerInput = profile.addonId,
            sourceRevision = snapshot.sourceRevision,
            configurationDigest = snapshot.configurationDigest,
            authorityOwner = immutableSet(setOf(AuthorityOwnerPath(
                profile.namespace, identity.rawType, identity.rawMetaId, identity.rawVideoId,
                profile.addonId, snapshot.catalogId, snapshot.catalogType, profile.addonId,
            ))),
            discoveryOrigin = profile.namespace,
            mediaHosts = profile.mediaHosts, redirectHosts = profile.redirectHosts,
            segmentHosts = profile.segmentHosts, keyHosts = profile.keyHosts,
            expiresAtMillis = expiry, canonicalSnapshot = snapshot,
            issuedAtMillis = trusted.issuedAtMillis, revocationGeneration = snapshot.revocationGeneration,
        )
    }

    private companion object {
        const val MAX_EVIDENCE_MILLIS = 60_000L
    }
}
