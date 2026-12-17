package com.beswatch.app.data.archive

import com.beswatch.app.data.stremio.ProviderAuthorizationInvalidation
import com.beswatch.app.data.stremio.StremioAddon
import com.beswatch.app.data.stremio.StremioAddonStore
import com.beswatch.app.data.stremio.StremioCatalogDefinition
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.StremioMeta
import com.beswatch.app.data.stremio.StremioMetaVideo
import java.net.URI
import java.security.MessageDigest
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * PUBLIC_PROVIDER v1: fetched metadata from the current installed provider may name public HTTPS
 * artwork, not media. No CDN registry, playback lease, credentials or persistent mappings.
 * Only the trusted metadata consumer creates this binding; UI URL strings cannot mint requests.
 */
internal class EpisodeArtworkPolicy private constructor(
    private val meta: StremioMeta,
    private val configurationKey: String,
    private val current: () -> Boolean,
) {
    class Request private constructor(
        val url: String,
        val cacheKey: String,
        private val current: () -> Boolean,
    ) {
        fun admitted(): Boolean = runCatching(current).getOrDefault(false)
        override fun toString() = "EpisodeArtworkRequest([redacted])"

        companion object {
            internal fun from(policy: EpisodeArtworkPolicy, video: StremioMetaVideo): Request? {
                if (!runCatching(policy.current).getOrDefault(false) || policy.meta.videos.none { it === video }) return null
                val id = video.id?.takeIf(::rawIdentity) ?: return null
                if (policy.meta.videos.count { it.id == id } != 1) return null
                val url = video.thumbnail?.takeIf { publicUrl(it) != null } ?: return null
                val key = "episode-public-v1:" + digest(listOf(
                    policy.configurationKey, policy.meta.type, policy.meta.id, id, url,
                ))
                return Request(url, key) {
                    policy.current() && policy.meta.videos.any { it === video && it.id == id && it.thumbnail == url }
                }
            }
        }
    }

    fun request(video: StremioMetaVideo): Request? = Request.from(this, video)

    companion object {
        fun bind(
            addon: StremioAddon, manifest: StremioManifest, catalog: StremioCatalogDefinition,
            values: Map<String, String>, meta: StremioMeta, metadataGeneration: Int,
            providerGeneration: Long, current: () -> Boolean,
        ): EpisodeArtworkPolicy? {
            val namespace = StremioAddonStore.normalizeBaseUrl(addon.url) ?: return null
            if (!addon.enabled || namespace != addon.url || addon.id != manifest.id ||
                meta.type !in setOf("anime", "series") || !rawIdentity(meta.id) ||
                !manifest.permits("meta", meta.type, meta.id) ||
                !manifest.permits("catalog", catalog.type) ||
                manifest.catalogs.count { it == catalog } != 1 ||
                ProviderAuthorizationInvalidation.generation(namespace) != providerGeneration ||
                !current()) return null
            val key = digest(listOf(
                namespace, addon.toString(), manifest.toString(), catalog.toString(),
                metadataGeneration.toString(), providerGeneration.toString(),
            ) + values.toSortedMap().flatMap { listOf(it.key, it.value) })
            return EpisodeArtworkPolicy(meta, key) {
                ProviderAuthorizationInvalidation.generation(namespace) == providerGeneration && current()
            }
        }

        /** Strict authority and unambiguous ASCII host; signed raw path/query are left unchanged. */
        fun publicUrl(raw: String): URI? = runCatching {
            require(raw.isNotEmpty() && raw.length <= 8192 && raw.all { it.code in 33..126 } && '\\' !in raw)
            val uri = URI(raw)
            require(uri.isAbsolute && !uri.isOpaque && uri.scheme.equals("https", true))
            require(uri.rawUserInfo == null && uri.rawFragment == null)
            require(uri.port == -1 || uri.port in 1..65535)
            val host = requireNotNull(uri.host)
            require(!host.endsWith('.') && '%' !in host)
            val authority = host + if (uri.port == -1) "" else ":${uri.port}"
            require(uri.rawAuthority.equals(authority, true))
            val transport = requireNotNull(raw.toHttpUrlOrNull())
            require(transport.encodedQuery == uri.rawQuery &&
                transport.encodedPath == uri.rawPath.ifEmpty { "/" })
            if (host.startsWith('[') || host.all { it in "0123456789." }) {
                require(ArtworkPublicAddress.parse(host) != null)
            } else {
                require(host.length <= 253 && host.split('.').size >= 2 &&
                    host.split('.').all { label ->
                        label.length in 1..63 && label.first().isLetterOrDigit() &&
                            label.last().isLetterOrDigit() && label.all { it.isLetterOrDigit() || it == '-' }
                    })
                require(!host.endsWith(".localhost", true) && !host.endsWith(".local", true) &&
                    !host.endsWith(".internal", true))
            }
            uri
        }.getOrNull()

        private fun rawIdentity(value: String) =
            value.isNotBlank() && value == value.trim() && value.length <= 512 && !value.any(Char::isISOControl)

        private fun digest(fields: List<String>): String {
            val hash = MessageDigest.getInstance("SHA-256")
            fields.forEach {
                val bytes = it.toByteArray(Charsets.UTF_8)
                hash.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
                hash.update(bytes)
            }
            return hash.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
