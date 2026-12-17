package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.Closeable
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Explicit internal-validation entry only. Not a catalog/add-on installer or a production provider.
 * The Owner's 001F permission (Samplelib licence + terms, reviewed 2026-12-11) permits this one
 * bounded internal demo, NOT serving production users. Samplelib is not impersonated as an issuer:
 * the local project owner attests the reviewed permission. No remote Stremio service is invented.
 *
 * installForInternalValidation() is the explicit consent action for THIS asset. All state remains
 * process-local. prepareSession() is one-shot; close() revokes the lease, including active player IO.
 * A caller may hand the returned UUID to ArchivePlayerActivity.resolvedIntent, the existing player.
 */
internal class ReferencePlaybackComposition private constructor(
    internal val source: AuthoritySource,
    internal val snapshot: CanonicalProviderSnapshot,
    internal val permission: OwnerPermission.Accepted,
    private val authority: ScopedDiscoveryAuthority,
    private val nowMillis: () -> Long,
    private val resolve: (String) -> List<String>,
    private val transport: BoundedPlaybackTransport,
    scope: ScopedTransportPolicy,
) : Closeable {
    private val consumed = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val sessionLock = Any()
    private var sessionId: String? = null
    private var lifetime: ScopedSessionLifecycle? = null

    init {
        val watcher = scope.watch { close() }
        lifetime = watcher
        if (closed.get()) watcher.close()
    }

    suspend fun prepareSession(): String? {
        if (closed.get() || !consumed.compareAndSet(false, true)) return null
        var published = false
        try {
            return withContext(Dispatchers.IO) {
                withTimeout(15_000) {
                    val identity = IDENTITY
                    if (!authority.valid(source, identity)) return@withTimeout null
                    val scope = ScopedTransportPolicy.createForAuthority(
                        permission.lease, MEDIA_URL, ScopedRequestRole.MEDIA, nowMillis,
                    ) { !closed.get() && authority.valid(source, identity) } ?: return@withTimeout null
                    // Local reviewed descriptor, not a fabricated /stream endpoint. Complete an
                    // actual bounded scoped MEDIA lookup before issuing discovery provenance.
                    val result = transport.fetch(
                        PlaybackUrlPolicy(setOf(MEDIA_HOST), resolve), MEDIA_URL, emptyMap(),
                        "video/mp4", byteRange = true, scope = scope,
                    )
                    val fetched = result.fetched ?: return@withTimeout null
                    if (result.failure != null || result.httpStatus !in setOf(200, 206) ||
                        fetched.url != MEDIA_URL ||
                        fetched.contentType.substringBefore(';').trim().lowercase() != "video/mp4" ||
                        !authority.valid(source, identity)
                    ) return@withTimeout null
                    val found = ScopedAnimeDiscovery.issue(authority, source, identity, StremioDiscovery(
                        sources = listOf(StremioSource(
                            addonId = source.addon.id, addonName = source.addon.name,
                            addonUrl = source.addon.url, url = MEDIA_URL, host = MEDIA_HOST,
                            title = TITLE, description = null, quality = null,
                            mimeType = "video/mp4", headers = emptyMap(),
                        )),
                        failures = emptyList(), eligibleAddons = 1,
                    ))
                    val selected = AnimePlaybackCandidateFactory(resolve).select(
                        identity, permission.owner, found, nowMillis(),
                    ) as? AnimeCandidateDecision.Single ?: return@withTimeout null
                    val candidate = selected.candidate
                    if (ScopedPlayerAdmission.authorizedHosts(
                            candidate, AnimePlaybackResolver.ID, setOf(MEDIA_HOST), nowMillis(),
                        ) == null
                    ) return@withTimeout null
                    synchronized(sessionLock) {
                        if (closed.get() || !scope.live()) return@synchronized null
                        PlaybackResolverRegistry.register(AnimePlaybackResolver())
                        val id = PlaybackSessionStore.create(
                            listOf(candidate), AnimePlaybackResolver.ID, "", TITLE, nowMillis(),
                            kind = PlaybackSessionKind.ANIME, anime = AnimePlaybackPayload(identity),
                        )
                        sessionId = id
                        // Revocation may race publication; never return a stale handoff.
                        if (closed.get() || !scope.live()) {
                            PlaybackSessionStore.remove(id)
                            sessionId = null
                            null
                        } else {
                            published = true
                            id
                        }
                    }
                }
            }
        } finally {
            if (!published) close()
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        PlaybackHostRegistry.revokeScope(permission.lease.id, permission.lease.ownerNonce, nowMillis())
        synchronized(sessionLock) {
            sessionId?.let(PlaybackSessionStore::remove)
            sessionId = null
        }
        lifetime?.close()
    }

    companion object {
        const val MEDIA_HOST = "samplelib.com"
        const val MEDIA_URL = "https://samplelib.com/mp4/sample-30s-360p.mp4"
        const val TITLE = "BESWatch internal reference — 30 seconds"
        // Namespace is a synthetic local provider identity, NOT a claimed remote add-on endpoint.
        const val NAMESPACE = "https://samplelib.com/beswatch-reference"
        val IDENTITY = AnimeEpisodeIdentity(
            NAMESPACE, "anime", "beswatch-reference-asset", "ref-6d58c7b1-9e42-4a03-b826-71ac5d209f60",
        )
        internal val PROFILE = AuthorizedProviderProfile(
            "beswatch-reference", "beswatch-reference", NAMESPACE, "beswatch-reference",
            "samplelib-internal-20261211", "beswatch-owner-berkay", setOf(MEDIA_HOST),
        )
        internal const val RIGHTS_REFERENCE = "owner-001f-samplelib-license-terms-20261211"
        private const val LIFETIME_MILLIS = 60_000L

        fun installForInternalValidation(): ReferencePlaybackComposition? {
            val resolve: (String) -> List<String> = { host ->
                InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
            }
            return install(System::currentTimeMillis, ::scopedElapsedRealtime, resolve,
                BoundedPlaybackTransport(resolve) { error("Reference cannot use legacy networking") })
        }

        /** Deterministic JVM seams only; the fixed profile/identity/URL cannot be configured. */
        internal fun install(
            nowMillis: () -> Long,
            elapsedMillis: () -> Long,
            resolve: (String) -> List<String>,
            transport: BoundedPlaybackTransport,
            consent: (ProviderConsentRecord) -> ProviderConsentRecord? = { it },
            entitlement: (TrustedProviderEntitlement) -> TrustedProviderEntitlement? = { it },
            currentSource: (AuthoritySource) -> AuthoritySource? = { it },
        ): ReferencePlaybackComposition? {
            val catalog = StremioCatalogDefinition("internal-reference", "anime", TITLE)
            val addon = StremioAddon(NAMESPACE, PROFILE.addonId, TITLE, "1",
                listOf("anime"), listOf("catalog", "meta", "stream"), emptyList())
            val source = AuthoritySource(addon, StremioManifest(
                addon.id, addon.name, addon.version, addon.types, addon.resources, addon.idPrefixes,
                addon.resources.map { StremioResource(it) }, listOf(catalog),
            ), catalog, emptyMap(), UUID.randomUUID().toString(), PROFILE.profileId, 1)
            val snapshot = CanonicalProviderSnapshot.create(source, PROFILE) ?: return null
            val now = nowMillis()
            val consentRecord = consent(ProviderConsentRecord(
                requireNotNull(source.sourceInstanceId), PROFILE.profileId, snapshot.scopeFor(IDENTITY),
                PROFILE.rightsRevision, source.configurationGeneration, now, now + LIFETIME_MILLIS,
                RIGHTS_REFERENCE,
            ))
            val proof = entitlement(TrustedProviderEntitlement(
                snapshot, IDENTITY, PROFILE.issuerId, RIGHTS_REFERENCE, now, now + LIFETIME_MILLIS,
            ))
            val repository = ProviderAuthorizationRepository(
                installedAddons = { listOfNotNull(currentSource(source)?.addon) },
                activeConsent = { instance, profile, time ->
                    consentRecord?.takeIf {
                        it.sourceInstanceId == instance && it.profileId == profile && it.activeAt(time)
                    }
                },
                profiles = listOf(PROFILE),
                trustedEvidence = TrustedProviderEvidenceSource { _, _ -> proof },
                nowMillis = nowMillis, elapsedMillis = elapsedMillis,
            )
            val policy = AuthorityResolver(repository, nowMillis)
            val permission = policy.resolve(source, IDENTITY) as? OwnerPermission.Accepted ?: return null
            val authority = ScopedDiscoveryAuthority.create(
                permission, snapshot, PROFILE, { currentSource(source) }, nowMillis,
            )
            if (authority == null) {
                PlaybackHostRegistry.revokeScope(permission.lease.id, permission.lease.ownerNonce, nowMillis())
                return null
            }
            val scope = ScopedTransportPolicy.create(
                permission.lease, MEDIA_URL, ScopedRequestRole.MEDIA, nowMillis,
            )
            if (scope == null) {
                PlaybackHostRegistry.revokeScope(permission.lease.id, permission.lease.ownerNonce, nowMillis())
                return null
            }
            return ReferencePlaybackComposition(source, snapshot, permission, authority, nowMillis, resolve, transport, scope)
        }
    }
}
