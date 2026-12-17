package com.beswatch.app.data.playback

import java.util.Locale
import java.util.WeakHashMap

/** Classification never depends on provider metadata, a response, or a destination URL. */
enum class ScopedHeaderClass {
    PROTOCOL,
    STANDARD_CREDENTIAL,
    PROVIDER_CREDENTIAL,
    UNKNOWN,
    PROHIBITED,
}

/** Trusted provider configuration: one custom credential name, exact HTTPS origin and role. */
data class ScopedCredentialGrant(
    val headerName: String,
    val origin: String,
    val role: ScopedRequestRole,
) {
    override fun toString() = "ScopedCredentialGrant([redacted])"
}

/**
 * Lease-incarnation-local header classification. Only non-secret names and trusted configuration
 * fingerprints are retained here; credential values stay in the existing transient request maps.
 */
internal class ScopedCredentialPolicy private constructor(
    private val providerNamespace: String,
    private val providerIdentity: String,
    private val sourceRevision: String,
    private val configurationDigest: String,
    private val grants: List<NormalizedGrant>,
) {
    private data class NormalizedGrant(
        val name: String,
        val origin: String,
        val role: ScopedRequestRole,
    )

    private data class Entry(val name: String, val value: String)

    fun classify(name: String): ScopedHeaderClass = classify(name, grants.map { it.name }.toSet())

    fun filter(
        lease: ScopedAuthorityLease,
        headers: Map<String, String>,
        url: String,
        role: ScopedRequestRole?,
        initialUrl: String,
        initialRole: ScopedRequestRole,
        destinationAllowed: Boolean,
        authorityLive: () -> Boolean,
    ): Map<String, String> {
        if (!matches(lease) || role == null || !authorityLive()) return emptyMap()
        val destinationOrigin = ScopedTransportPolicy.origin(url)
        val initialOrigin = ScopedTransportPolicy.origin(initialUrl)
        val initialContext = destinationAllowed && initialOrigin != null &&
            destinationOrigin == initialOrigin && role == initialRole && role in CREDENTIAL_ROLES
        val normalized = normalizedEntries(headers)
        val result = linkedMapOf<String, String>()
        for ((name, entry) in normalized) {
            when (classify(name)) {
                ScopedHeaderClass.PROTOCOL -> {
                    // PROTOCOL is not a confidentiality guarantee: Referer can carry a private
                    // path/query. Keep legitimate initial-context use, never forward it to a
                    // different origin or role (including same-origin redirects).
                    if (name == "referer" && !initialContext) continue
                    result[entry.name] = entry.value
                    continue
                }
                else -> Unit
            }
            val credentialOrigin = when (classify(name)) {
                ScopedHeaderClass.STANDARD_CREDENTIAL -> initialOrigin
                ScopedHeaderClass.PROVIDER_CREDENTIAL -> grants
                    .firstOrNull { it.name == name && it.role == role }?.origin
                else -> null
            } ?: continue
            if (!destinationAllowed || role != initialRole ||
                role !in CREDENTIAL_ROLES || destinationOrigin != initialOrigin ||
                destinationOrigin != credentialOrigin || !authorityLive()
            ) continue
            result[entry.name] = entry.value
        }
        return result
    }

    private fun matches(lease: ScopedAuthorityLease): Boolean =
        providerIdentity.isNotBlank() && providerNamespace == lease.identity.providerNamespace &&
            providerNamespace == lease.discoveryOrigin && sourceRevision == lease.sourceRevision &&
            configurationDigest.isNotBlank() && configurationDigest == lease.configurationDigest

    override fun toString() = "ScopedCredentialPolicy([redacted])"

    companion object {
        private val CREDENTIAL_ROLES = setOf(ScopedRequestRole.DISCOVERY, ScopedRequestRole.MEDIA)
        private val PROTOCOL_HEADERS = setOf(
            "accept", "accept-language", "cache-control", "if-match", "if-modified-since",
            "if-none-match", "if-unmodified-since", "pragma", "referer", "user-agent",
        )
        private val STANDARD_CREDENTIAL_HEADERS = setOf(
            "authentication", "authorization", "cookie", "cookie2", "proxy-authorization",
        )
        private val PROHIBITED_HEADERS = setOf(
            "accept-encoding", "connection", "content-length", "content-type", "expect", "host",
            "range", "te", "trailer", "transfer-encoding", "upgrade",
        )
        private val bindings = WeakHashMap<ScopedAuthorityState, ScopedCredentialPolicy>()

        /** Binding is per registry incarnation, not an application-global Anime credential grant. */
        internal fun bind(
            lease: ScopedAuthorityLease,
            providerNamespace: String,
            providerIdentity: String,
            sourceRevision: String,
            configurationDigest: String,
            configuredGrants: Set<ScopedCredentialGrant>,
            nowMillis: () -> Long,
        ): Boolean {
            if (providerIdentity.isBlank() || providerNamespace != lease.identity.providerNamespace ||
                providerNamespace != lease.discoveryOrigin || sourceRevision != lease.sourceRevision ||
                configurationDigest.isBlank() || configurationDigest != lease.configurationDigest
            ) return false
            val state = PlaybackHostRegistry.scopeState(lease.id, lease.ownerNonce, nowMillis()) ?: return false
            if (state.lease != lease) return false
            val grants = configuredGrants.map { grant ->
                val name = normalizeName(grant.headerName) ?: return false
                val origin = ScopedTransportPolicy.origin(grant.origin) ?: return false
                if (grant.role !in CREDENTIAL_ROLES) return false
                NormalizedGrant(name, origin, grant.role)
            }
            val policy = ScopedCredentialPolicy(
                providerNamespace, providerIdentity, sourceRevision, configurationDigest, grants,
            )
            synchronized(bindings) { bindings[state] = policy }
            return true
        }

        internal fun bound(state: ScopedAuthorityState): ScopedCredentialPolicy {
            val lease = state.lease
            val bound = synchronized(bindings) { bindings[state] }
            return bound?.takeIf { it.matches(lease) } ?: ScopedCredentialPolicy(
                lease.identity.providerNamespace, "lease-bound-provider", lease.sourceRevision,
                lease.configurationDigest.orEmpty(), emptyList(),
            )
        }

        /**
         * Metadata may AUGMENT absent protocol names, never REPLACE a trusted owner name/value.
         * Reserve even unusable/ambiguous/bounded-out owner names so metadata cannot resurrect them.
         * Credential classification and prohibited transport names are independent of this merge.
         */
        internal fun candidateHeaders(
            ownerHeaders: Map<String, String>,
            providerHeaders: Map<String, String>,
            configuredGrants: Set<ScopedCredentialGrant>,
        ): Map<String, String> {
            val customNames = configuredGrants.mapNotNull { normalizeName(it.headerName) }.toSet()
            val ownerNames = ownerHeaders.keys.mapNotNull(::normalizeName).toSet()
            val result = linkedMapOf<String, Entry>()
            for ((normalized, entry) in normalizedEntries(ownerHeaders)) {
                when (classify(normalized, customNames)) {
                    ScopedHeaderClass.PROTOCOL, ScopedHeaderClass.STANDARD_CREDENTIAL,
                    ScopedHeaderClass.PROVIDER_CREDENTIAL,
                    -> result[normalized] = entry
                    ScopedHeaderClass.UNKNOWN, ScopedHeaderClass.PROHIBITED -> Unit
                }
            }
            for ((normalized, entry) in normalizedEntries(providerHeaders)) {
                if (normalized !in ownerNames &&
                    classify(normalized, customNames) == ScopedHeaderClass.PROTOCOL
                ) {
                    result[normalized] = entry
                }
            }
            return result.values.associate { it.name to it.value }
        }

        internal fun classify(name: String, customNames: Set<String>): ScopedHeaderClass {
            val normalized = normalizeName(name) ?: return ScopedHeaderClass.PROHIBITED
            return when {
                normalized in PROHIBITED_HEADERS -> ScopedHeaderClass.PROHIBITED
                normalized in STANDARD_CREDENTIAL_HEADERS -> ScopedHeaderClass.STANDARD_CREDENTIAL
                normalized in customNames -> ScopedHeaderClass.PROVIDER_CREDENTIAL
                normalized in PROTOCOL_HEADERS -> ScopedHeaderClass.PROTOCOL
                else -> ScopedHeaderClass.UNKNOWN
            }
        }

        private fun normalizedEntries(headers: Map<String, String>): Map<String, Entry> {
            val bounded = BoundedPlaybackTransport.boundedHeaders(headers)
            val result = linkedMapOf<String, Entry>()
            val ambiguous = mutableSetOf<String>()
            for ((rawName, value) in bounded) {
                val name = normalizeName(rawName) ?: continue
                if (!safeValue(value)) continue
                val previous = result[name]
                if (previous != null && previous.value != value) {
                    result.remove(name)
                    ambiguous += name
                } else if (name !in ambiguous && previous == null) {
                    result[name] = Entry(rawName, value)
                }
            }
            return result
        }

        private fun normalizeName(raw: String): String? {
            if (raw.isEmpty() || raw.length > 100 || raw != raw.trim()) return null
            if (raw.any { char ->
                    char.code !in 33..126 ||
                        !(char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' ||
                            char in "!#$%&'*+-.^_`|~")
                }
            ) return null
            return raw.lowercase(Locale.ROOT)
        }

        private fun safeValue(value: String): Boolean =
            value.isNotBlank() && value.length <= 500 &&
                value.none { it.code < 32 || it.code == 127 }
    }
}
