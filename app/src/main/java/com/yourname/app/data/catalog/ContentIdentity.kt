package com.yourname.app.data.catalog

import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.data.archive.TilvidsRepository
import java.util.Locale

/** UNKNOWN is unclassified; it is never implicitly VIDEO. */
enum class ContentKind { MOVIE, SERIES, SEASON, EPISODE, VIDEO, UNKNOWN }
enum class ContentProvider { ARCHIVE, TILVIDS, M3U, HLS }

/** A durable content key, never a title, artwork address, row index or playback locator. */
class ContentId private constructor(val namespace: String, val value: String) {
    override fun equals(other: Any?) = other is ContentId && namespace == other.namespace && value == other.value
    override fun hashCode() = 31 * namespace.hashCode() + value.hashCode()
    override fun toString() = "$namespace:$value"
    internal val isShared get() = namespace.startsWith("external.")
    val legacyArchiveAlias: String? get() = archiveIdentifier?.let { "archive:$it" }
    val archiveIdentifier: String? get() = value.takeIf { namespace == ARCHIVE_NAMESPACE && ArchiveSource.validIdentifier(it) }
    companion object {
        private const val ARCHIVE_NAMESPACE = "archive.feature_films"
        fun archiveFeatureFilm(identifier: String): ContentId? = identifier.takeIf(ArchiveSource::validIdentifier)?.let { ContentId(ARCHIVE_NAMESPACE, it) }
        fun fromLegacyArchiveAlias(alias: String): ContentId? {
            if (!alias.startsWith("archive:")) return null
            return archiveFeatureFilm(alias.removePrefix("archive:"))
        }
        internal fun shared(namespace: String, value: String, kind: ContentKind): ContentId {
            val normalized = namespace.lowercase(Locale.ROOT)
            require(Regex("[a-z][a-z0-9_.-]{0,63}").matches(normalized))
            require(Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,199}").matches(value))
            require(kind != ContentKind.UNKNOWN)
            return ContentId("external.$normalized.${kind.name.lowercase(Locale.ROOT)}", value)
        }
    }
}

/** Only a known type can have a ContentIdentity. Shared references are explicit adapter evidence. */
class ContentIdentity private constructor(val id: ContentId, val kind: ContentKind) {
    fun sameContentAs(other: ContentIdentity) = id == other.id && kind == other.kind
    companion object {
        fun archiveFeatureFilm(identifier: String): ContentIdentity? = ContentId.archiveFeatureFilm(identifier)?.let { ContentIdentity(it, ContentKind.MOVIE) }
        /** The caller must supply a reliable common reference; no name/artwork matching is performed. */
        fun shared(namespace: String, value: String, kind: ContentKind): ContentIdentity {
            require(kind != ContentKind.UNKNOWN)
            return ContentIdentity(ContentId.shared(namespace, value, kind), kind)
        }
    }
}

/** Provider identity and classification are distinct from a possibly absent common content key. */
class SourceContentIdentity private constructor(
    val provider: ContentProvider,
    val providerLocalId: String?,
    val kind: ContentKind,
    val content: ContentIdentity?
) {
    val isPending get() = content == null
    val legacyArchiveAlias: String? get() = providerLocalId?.takeIf { provider == ContentProvider.ARCHIVE && kind == ContentKind.MOVIE }
        ?.let { ContentId.archiveFeatureFilm(it)?.legacyArchiveAlias }
    fun linkShared(identity: ContentIdentity): SourceContentIdentity {
        require(identity.id.isShared && kind != ContentKind.UNKNOWN && kind == identity.kind) { "Known matching types required" }
        return SourceContentIdentity(provider, providerLocalId, kind, identity)
    }
    companion object {
        fun archiveFeatureFilm(identifier: String): SourceContentIdentity? = ContentIdentity.archiveFeatureFilm(identifier)?.let {
            SourceContentIdentity(ContentProvider.ARCHIVE, identifier, ContentKind.MOVIE, it)
        }
        fun tilvids(uuid: String): SourceContentIdentity? = uuid.takeIf(TilvidsRepository::validUuid)?.let {
            SourceContentIdentity(ContentProvider.TILVIDS, it.lowercase(Locale.ROOT), ContentKind.UNKNOWN, null)
        }
        fun pending(provider: ContentProvider): SourceContentIdentity {
            require(provider == ContentProvider.M3U || provider == ContentProvider.HLS)
            return SourceContentIdentity(provider, null, ContentKind.UNKNOWN, null)
        }
    }
}
