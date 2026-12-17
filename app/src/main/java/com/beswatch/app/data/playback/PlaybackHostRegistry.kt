package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import java.util.Collections

/** Explicit process-local grants. No scoped authority, listener, nonce or deadline is persisted. */
object PlaybackHostRegistry {
    private const val MAX_SCOPED_LEASES = 8
    // Bounded replay tombstones. Exhaustion fails closed until process restart, never drops history.
    private const val MAX_USED_KEYS = 4096
    private val grants = linkedMapOf<String, Set<String>>()
    private val scopedGrants = linkedMapOf<ScopedGrantKey, ScopedAuthorityState>()
    private val usedKeys = mutableSetOf<ScopedGrantKey>()
    private val generations = mutableMapOf<String, Long>()

    @Synchronized
    internal fun namespaceGeneration(namespace: String): Long = generations[namespace] ?: 0

    @Synchronized
    fun register(resolverId: String, hosts: Collection<String>): Boolean {
        if (resolverId.isBlank()) return false
        val normalized = hosts.mapNotNull(::normalizeHost).toSet()
        if (normalized.isEmpty()) return false
        grants[resolverId] = normalized
        return true
    }

    @Synchronized
    fun authorizedHosts(resolverId: String, requestedHosts: Set<String>): Set<String>? {
        val granted = grants[resolverId] ?: return null
        val requested = requestedHosts.mapNotNull(::normalizeHost).toSet()
        if (requested.isEmpty() || !granted.containsAll(requested)) return null
        return requested
    }

    fun registerScope(
        lease: ScopedAuthorityLease,
        nowMillis: Long = System.currentTimeMillis(),
        elapsedMillis: () -> Long = ::scopedElapsedRealtime,
    ): Boolean {
        if (lease.id.isBlank() || lease.ownerNonce.isBlank() || lease.sourceRevision.isBlank() ||
            lease.configurationDigest.isNullOrBlank() || lease.discoveryOrigin.isBlank() ||
            lease.mediaHosts.isEmpty() || lease.expiresAtMillis <= nowMillis ||
            lease.configurationDigest.length > 256 || lease.id.length > 256 || lease.ownerNonce.length > 256
        ) return false
        if (lease.allHosts().mapNotNull(::normalizeHost).toSet() != lease.allHosts()) return false
        fun snapshot(set: Set<String>) = Collections.unmodifiableSet(LinkedHashSet(set))
        val frozen = lease.copy(
            mediaHosts = snapshot(lease.mediaHosts), redirectHosts = snapshot(lease.redirectHosts),
            segmentHosts = snapshot(lease.segmentHosts), keyHosts = snapshot(lease.keyHosts),
        )
        var evicted: ScopedAuthorityState? = null
        synchronized(this) {
            val key = ScopedGrantKey(lease.ownerNonce, lease.id)
            if (lease.registryGeneration != namespaceGeneration(lease.identity.providerNamespace) ||
                key in usedKeys || usedKeys.size >= MAX_USED_KEYS
            ) return false
            usedKeys.add(key)
            if (scopedGrants.size >= MAX_SCOPED_LEASES) {
                evicted = scopedGrants.remove(scopedGrants.keys.first())
            }
            scopedGrants[key] = ScopedAuthorityState(frozen, nowMillis, elapsedMillis)
        }
        evicted?.invalidate()
        return true
    }

    internal fun scopeState(
        leaseId: String, ownerNonce: String, nowMillis: Long,
    ): ScopedAuthorityState? {
        val state = synchronized(this) { scopedGrants[ScopedGrantKey(ownerNonce, leaseId)] } ?: return null
        return state.takeIf { it.live(nowMillis) }
    }

    fun scopedLease(
        leaseId: String, ownerNonce: String, nowMillis: Long = System.currentTimeMillis(),
    ): ScopedAuthorityLease? = scopeState(leaseId, ownerNonce, nowMillis)?.lease

    fun validScope(
        leaseId: String, ownerNonce: String, identity: AnimeEpisodeIdentity, sourceRevision: String,
        configurationDigest: String, nowMillis: Long = System.currentTimeMillis(),
    ): Boolean = matchingGrant(leaseId, ownerNonce, identity, sourceRevision, configurationDigest, nowMillis) != null

    fun authorizedScopedHosts(
        resolverId: String, leaseId: String, identity: AnimeEpisodeIdentity, sourceRevision: String,
        configurationDigest: String, ownerNonce: String, requestedHosts: Set<String>,
        role: ScopedHostRole? = null, nowMillis: Long = System.currentTimeMillis(),
    ): Set<String>? {
        if (resolverId != PlaybackSessionValidator.ANIME_RESOLVER_ID) return null
        val lease = matchingGrant(leaseId, ownerNonce, identity, sourceRevision, configurationDigest, nowMillis)
            ?: return null
        val requested = requestedHosts.mapNotNull(::normalizeHost).toSet()
        if (requested.isEmpty() || requested.size != requestedHosts.size) return null
        val hosts = when (role) {
            null -> lease.allHosts()
            ScopedHostRole.MEDIA -> lease.mediaHosts
            ScopedHostRole.REDIRECT -> lease.redirectHosts
            ScopedHostRole.SEGMENT -> lease.segmentHosts
            ScopedHostRole.KEY -> lease.keyHosts
        }
        return requested.takeIf { hosts.containsAll(it) }
    }

    fun revokeScope(
        leaseId: String, ownerNonce: String, nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val state = synchronized(this) {
            val key = ScopedGrantKey(ownerNonce, leaseId)
            // Also tombstone a revoke arriving before registration.
            if (usedKeys.size < MAX_USED_KEYS) usedKeys.add(key)
            scopedGrants.remove(key)
        } ?: return false
        val wasLive = state.live(nowMillis)
        state.invalidate()
        return wasLive
    }

    fun invalidateByNamespace(namespace: String): Int {
        if (namespace.isBlank()) return 0
        val removed = synchronized(this) {
            generations[namespace] = Math.addExact(namespaceGeneration(namespace), 1L)
            val matching = scopedGrants.filterValues { it.lease.identity.providerNamespace == namespace }
            matching.keys.forEach { scopedGrants.remove(it) }
            matching.values.toList()
        }
        removed.forEach { it.invalidate() }
        return removed.size
    }

    /** Test/process reset only. Production invalidation must never clear replay history. */
    fun clear() {
        val removed = synchronized(this) {
            val states = scopedGrants.values.toList()
            grants.clear()
            scopedGrants.clear()
            usedKeys.clear()
            generations.clear()
            states
        }
        removed.forEach { it.invalidate() }
    }

    private fun matchingGrant(
        leaseId: String, ownerNonce: String, identity: AnimeEpisodeIdentity,
        sourceRevision: String, configurationDigest: String, nowMillis: Long,
    ): ScopedAuthorityLease? = scopedLease(leaseId, ownerNonce, nowMillis)?.takeIf {
        sourceRevision.isNotBlank() && sourceRevision == it.sourceRevision &&
            configurationDigest.isNotBlank() && configurationDigest == it.configurationDigest &&
            identity == it.identity && identity.providerNamespace == it.discoveryOrigin
    }

    private fun normalizeHost(raw: String): String? {
        val value = raw.trim().lowercase()
        if (value.isEmpty() || value == "*" || value.contains('/') || value.contains('*')) return null
        if (value.any { it.isWhitespace() }) return null
        return value
    }

    private data class ScopedGrantKey(val ownerNonce: String, val leaseId: String)
}
