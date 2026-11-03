package com.yourname.app.data.catalog

import com.yourname.app.data.archive.*
import java.net.URI
import java.util.Locale

enum class HomeProvider { ARCHIVE, TILVIDS, M3U, HLS }
data class HomeSource(val key: String, val url: String, val provider: HomeProvider) {
    val label: String get() = when (provider) {
        HomeProvider.ARCHIVE -> "Internet Archive · feature_films"
        HomeProvider.TILVIDS -> "Tilvids"
        HomeProvider.M3U -> "M3U · " + address()
        HomeProvider.HLS -> "HLS · " + address()
    }
    private fun address() = URI(url).let { it.host + it.path.orEmpty() }
}
data class HomeSourceItem(val id: String, val title: String, val poster: String?, val playbackUrl: String? = null)

object HomeSources {
    const val MAX_SOURCES = 10
    const val MAX_ITEMS = 10
    fun eligible(savedArchive: Boolean, history: List<String>): List<HomeSource> {
        val sources = mutableListOf<HomeSource>()
        if (savedArchive) sources += HomeSource("archive", ArchiveSource.CANONICAL_URL, HomeProvider.ARCHIVE)
        for (raw in history) {
            val url = SubmittedUrlHistoryStore.validUrl(raw) ?: continue
            val provider = when {
                TilvidsRepository.supports(url) -> HomeProvider.TILVIDS
                M3uCatalogRepository.supports(url) -> HomeProvider.M3U
                M3uCatalogRepository.isHls(url) -> HomeProvider.HLS
                else -> continue
            }
            val uri = URI(url)
            val port = if (uri.port == (if (uri.scheme.equals("https", true)) 443 else 80)) -1 else uri.port
            val key = if (provider == HomeProvider.TILVIDS) "tilvids" else
                uri.scheme.lowercase(Locale.ROOT) + "://" + uri.host.lowercase(Locale.ROOT) +
                    (if (port == -1) "" else ":$port") + uri.rawPath.orEmpty() +
                    (uri.rawQuery?.let { "?$it" } ?: "")
            sources += HomeSource(key, url, provider)
        }
        return sources.distinctBy { it.key }.take(MAX_SOURCES)
    }
    suspend fun load(source: HomeSource): List<HomeSourceItem> = when (source.provider) {
        HomeProvider.ARCHIVE -> ArchiveRepository().search(1).entries.map {
            HomeSourceItem(it.identifier, it.title, "https://archive.org/services/img/" + it.identifier)
        }
        HomeProvider.TILVIDS -> TilvidsRepository().list(0).items.map { HomeSourceItem(it.uuid, it.title, it.posterUrl) }
        HomeProvider.M3U -> M3uCatalogRepository().load(source.url).map { HomeSourceItem(it.videoUrl, it.title, it.posterUrl, it.videoUrl) }
        HomeProvider.HLS -> listOf(HomeSourceItem(source.url, source.label, null, source.url))
    }.distinctBy { it.id }.take(MAX_ITEMS)
}
