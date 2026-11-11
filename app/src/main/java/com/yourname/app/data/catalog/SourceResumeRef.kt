package com.yourname.app.data.catalog

import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.M3uCatalogItem
import com.yourname.app.data.archive.M3uCatalogRepository
import com.yourname.app.data.archive.PlaybackDescriptor
import com.yourname.app.data.archive.TilvidsRepository
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale
import kotlinx.coroutines.CancellationException

/** A provider item scoped to its registry source, with no source or media address. */
internal data class SourceResumeRef private constructor(val provider: HomeProvider, val sourceDigest: String, val itemId: String) {
    val focusKey: String get() = "source:${provider.name}:$sourceDigest:$itemId"

    fun enabledSource(sources: List<HomeSource>): HomeSource? = sources.singleOrNull {
        it.provider == provider && CatalogIndexStore.digest(it.key) == sourceDigest
    }

    suspend fun resolve(title: String, enabled: () -> List<HomeSource>,
        tilvids: suspend (String) -> String = { TilvidsRepository().playback(it) },
        playlist: suspend (String) -> List<M3uCatalogItem> = { M3uCatalogRepository().load(it) }): PlaybackDescriptor {
        val source = enabledSource(enabled()) ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        val descriptor = try { when (provider) {
            HomeProvider.TILVIDS -> PlaybackDescriptor(tilvids(itemId), null, title)
            HomeProvider.M3U -> playlist(source.url).singleOrNull { it.resumeId == itemId }
                ?.let { PlaybackDescriptor(it.videoUrl, null, it.title, subtitleIdentity = it.subtitleIdentity) }
                ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
            else -> throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        } } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: ArchiveFailure) { throw failure }
        catch (_: SocketTimeoutException) { throw ArchiveFailure(ArchiveErrorKind.TIMEOUT) }
        catch (_: IOException) { throw ArchiveFailure(ArchiveErrorKind.NETWORK) }
        catch (_: IllegalArgumentException) { throw ArchiveFailure(ArchiveErrorKind.PARSE) }
        catch (_: IllegalStateException) { throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE) }
        if (enabledSource(enabled()) != source) throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        return descriptor
    }

    companion object {
        private val digestPattern = Regex("[a-f0-9]{64}")

        fun forItem(source: HomeSource, item: HomeSourceItem): SourceResumeRef? {
            val id = when (source.provider) {
                HomeProvider.TILVIDS -> item.identity.takeIf { it.provider == ContentProvider.TILVIDS }?.providerLocalId
                HomeProvider.M3U -> item.resumeId
                else -> null
            }
            return forId(source, id)
        }

        fun forId(source: HomeSource, id: String?): SourceResumeRef? =
            from(source.provider.name, CatalogIndexStore.digest(source.key), id)

        fun from(provider: String?, digest: String?, id: String?): SourceResumeRef? {
            if (digest == null || !digestPattern.matches(digest) || id == null) return null
            return when (provider) {
                HomeProvider.TILVIDS.name -> id.takeIf(TilvidsRepository::validUuid)
                    ?.let { SourceResumeRef(HomeProvider.TILVIDS, digest, it.lowercase(Locale.ROOT)) }
                HomeProvider.M3U.name -> id.takeIf(M3uCatalogRepository::validEntryId)
                    ?.let { SourceResumeRef(HomeProvider.M3U, digest, it) }
                else -> null
            }
        }
    }
}
