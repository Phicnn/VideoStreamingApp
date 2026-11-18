package com.beswatch.app.data.catalog

import com.beswatch.app.data.archive.*
import java.net.URI
import java.util.Locale

enum class HomeProvider { ARCHIVE, TILVIDS, M3U, HLS, WEB }
data class HomeSource(val key: String, val url: String, val provider: HomeProvider, val revision: Long = 0) {
    val label: String get() = when (provider) {
        HomeProvider.ARCHIVE -> "Internet Archive · feature_films"
        HomeProvider.TILVIDS -> "Tilvids"
        HomeProvider.M3U -> "M3U · " + address()
        HomeProvider.HLS -> "HLS · " + address()
        HomeProvider.WEB -> "Web · " + address()
    }
    private fun address() = URI(url).host
}
data class HomeSourceItem(
    /** Source-scoped UI restoration key only; signed URLs may change it between fetches. */
    val id: String,
    val title: String,
    val poster: String?,
    val playbackUrl: String? = null,
      val identity: SourceContentIdentity,
      /** Release date/year the provider reports; TMDB matches on it. */
      val date: String? = null,
      val resumeId: String? = null,
      val subtitleIdentity: WyzieMediaIdentity? = null
)

object HomeSources {
    const val MAX_SOURCES = 10
    /**
     * A safety ceiling, not a product limit. A shelf that returns more entries than this is not
     * rendered as a rail on Home; it offers the provider's full list instead. Pages at or below the
     * ceiling are kept untrimmed so the shelf can report its true count.
     */
    const val MAX_SHELF_ITEMS = 400
    /**
     * Single-origin providers (Archive/Tilvids) verify only this many leading entries on Home; the
     * rest of the page is reached through the existing full-list screen.
     */
    const val VERIFY_WINDOW = 6
    /** Backstop around every Home provider pass: items verified before this deadline remain visible. */
    const val VERIFY_DEADLINE_MILLIS = 8_000L
    fun fromUrl(raw: String): HomeSource? {
            if (ArchiveSource.classify(raw) == ArchiveSourceMatch.SUPPORTED)
                return HomeSource("archive", ArchiveSource.CANONICAL_URL, HomeProvider.ARCHIVE)
            val url = SubmittedUrlHistoryStore.validUrl(raw) ?: return null
            val uri = URI(url)
            val provider = when {
                TilvidsRepository.supports(url) -> HomeProvider.TILVIDS
                M3uCatalogRepository.supports(url) -> HomeProvider.M3U
                M3uCatalogRepository.isHls(url) -> HomeProvider.HLS
                WebSourcePolicy.validHttpsUrl(url) != null -> HomeProvider.WEB
                else -> return null
            }
            val port = if (uri.port == (if (uri.scheme.equals("https", true)) 443 else 80)) -1 else uri.port
            val key = if (provider == HomeProvider.TILVIDS) "tilvids" else
                uri.scheme.lowercase(Locale.ROOT) + "://" + uri.host.lowercase(Locale.ROOT) +
                    (if (port == -1) "" else ":$port") + uri.rawPath.orEmpty() +
                    (uri.rawQuery?.let { "?$it" } ?: "")
            return HomeSource(key, url, provider)
    }
    fun archiveItems(entries: List<ArchiveEntry>): List<HomeSourceItem> = entries.mapNotNull { item ->
        SourceContentIdentity.archiveFeatureFilm(item.identifier)?.let {
            HomeSourceItem(item.identifier, item.title, "https://archive.org/services/img/" + item.identifier, date = item.date, identity = it)
        }
    }
    fun tilvidsItems(entries: List<TilvidsVideo>): List<HomeSourceItem> = entries.mapNotNull(::tilvidsItem)
    fun tilvidsItem(item: TilvidsVideo): HomeSourceItem? = SourceContentIdentity.tilvids(item.uuid)
        ?.let { HomeSourceItem(item.uuid, item.title, item.posterUrl, identity = it) }
    fun playlistItems(entries: List<M3uCatalogItem>): List<HomeSourceItem> = entries.map(::playlistItem)
    fun playlistItem(item: M3uCatalogItem) = HomeSourceItem(item.videoUrl, item.title, item.posterUrl, item.videoUrl,
        SourceContentIdentity.pending(ContentProvider.M3U), resumeId = item.resumeId, subtitleIdentity = item.subtitleIdentity)
    /** Next page of a paged provider; single-page providers return nothing. */
    suspend fun loadPage(source: HomeSource, page: Int): List<HomeSourceItem> = when (source.provider) {
        HomeProvider.ARCHIVE -> if (page in 1..ArchiveSource.MAX_PAGES) archiveItems(ArchiveRepository().search(page).entries) else emptyList()
        HomeProvider.TILVIDS -> if (page in 1..5) tilvidsItems(TilvidsRepository().list(page - 1).items) else emptyList()
        else -> emptyList()
    }.distinctBy { it.id }

    suspend fun load(source: HomeSource): List<HomeSourceItem> = when (source.provider) {
        HomeProvider.ARCHIVE -> archiveItems(ArchiveRepository().search(1).entries)
        HomeProvider.TILVIDS -> tilvidsItems(TilvidsRepository().list(0).items)
        HomeProvider.M3U -> playlistItems(M3uCatalogRepository().load(source.url))
        HomeProvider.HLS -> listOf(HomeSourceItem(source.url, source.label, null, source.url, SourceContentIdentity.pending(ContentProvider.HLS)))
        HomeProvider.WEB -> emptyList()
    }.distinctBy { it.id }
}
