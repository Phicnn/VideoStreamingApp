package com.beswatch.app.data.stremio

import java.net.URI

/**
 * Application-owned, reviewed trust data, never parsed from an add-on manifest. No production
 * profile is approved by this package. A future composition must review the issuer and rights
 * independently before supplying a profile and its pre-verified evidence source.
 */
class AuthorizedProviderProfile internal constructor(
    val profileId: String,
    val providerId: String,
    val namespace: String,
    val addonId: String,
    val rightsRevision: String,
    val issuerId: String,
    mediaHosts: Set<String>,
    redirectHosts: Set<String> = emptySet(),
    segmentHosts: Set<String> = emptySet(),
    keyHosts: Set<String> = emptySet(),
) {
    val mediaHosts = immutableSet(mediaHosts)
    val redirectHosts = immutableSet(redirectHosts)
    val segmentHosts = immutableSet(segmentHosts)
    val keyHosts = immutableSet(keyHosts)

    init {
        require(listOf(profileId, providerId, addonId, rightsRevision, issuerId).all(::authorizationLabel))
        require(StremioAddonStore.normalizeBaseUrl(namespace) == namespace)
        require(this.mediaHosts.isNotEmpty())
        require((this.mediaHosts + this.redirectHosts + this.segmentHosts + this.keyHosts).all {
            it == it.lowercase() && it.length <= 253 && !it.contains('*') &&
                runCatching { URI("https://$it").host == it }.getOrDefault(false)
        })
    }
}

internal fun authorizationLabel(value: String): Boolean =
    value.length in 1..128 && value.all { it.isLetterOrDigit() && it.code < 128 || it in "._-" }
