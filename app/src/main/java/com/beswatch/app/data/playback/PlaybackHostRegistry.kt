package com.beswatch.app.data.playback

/**
 * Explicit, process-local authorization for the hosts a resolver may return.
 *
 * Production starts with no grants. Only a reviewed debug/prototype entry point may add one.
 * A resolver can never authorize a new CDN host by merely returning it in [ResolvedPlayback]:
 * the requested candidate + resolved host set must be a subset of the granted exact hosts.
 */
object PlaybackHostRegistry {
    private val grants = linkedMapOf<String, Set<String>>()

    @Synchronized
    fun register(resolverId: String, hosts: Collection<String>): Boolean {
        if (resolverId.isBlank()) return false
        val normalized = hosts.mapNotNull(::normalizeHost).toSet()
        if (normalized.isEmpty()) return false
        grants[resolverId] = normalized
        return true
    }

    /**
     * Returns the exact normalized hosts when every requested host was explicitly granted for
     * [resolverId]; otherwise null. Wildcards and suffix matching are intentionally unsupported.
     */
    @Synchronized
    fun authorizedHosts(resolverId: String, requestedHosts: Set<String>): Set<String>? {
        val granted = grants[resolverId] ?: return null
        val requested = requestedHosts.mapNotNull(::normalizeHost).toSet()
        if (requested.isEmpty() || !granted.containsAll(requested)) return null
        return requested
    }

    @Synchronized
    fun clear() = grants.clear()

    private fun normalizeHost(raw: String): String? {
        val value = raw.trim().lowercase()
        if (value.isEmpty() || value == "*" || value.contains('/') || value.contains('*')) return null
        if (value.any { it.isWhitespace() }) return null
        return value
    }
}
