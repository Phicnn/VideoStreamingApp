package com.beswatch.app.ui.catalog

import com.beswatch.app.data.catalog.ContentKind
import com.beswatch.app.data.tmdb.TmdbCatalogPage
import com.beswatch.app.data.tmdb.TmdbSeriesPage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal data class TmdbBrowseQuery(val kind: ContentKind?, val genreId: Int?)

/** The UI selection is shared; each TMDb endpoint receives the corresponding genre ID. */
internal object TmdbBrowseGenres {
    data class Genre(
        val id: Int,
        val label: String,
        val movieId: Int? = null,
        val tvId: Int? = null,
        val tvLabel: String = label,
    )

    private val genres = listOf(
        Genre(28, "Aksiyon", 28, 10759, "Aksiyon ve Macera"),
        Genre(53, "Gerilim", 53),
        Genre(9648, "Gizem", 9648, 9648),
        Genre(35, "Komedi", 35, 35),
        Genre(878, "Bilim Kurgu", 878, 10765, "Bilim Kurgu ve Fantastik"),
        Genre(27, "Korku", 27),
        Genre(18, "Dram", 18, 18),
        Genre(16, "Animasyon", 16, 16),
        Genre(80, "Suç", 80, 80),
        Genre(12, "Macera", 12),
        Genre(99, "Belgesel", 99, 99),
        Genre(10751, "Aile", 10751, 10751),
        Genre(14, "Fantastik", 14),
        Genre(36, "Tarih", 36),
        Genre(10402, "Müzik", 10402),
        Genre(10749, "Romantik", 10749),
        Genre(10770, "TV Filmi", 10770),
        Genre(10752, "Savaş", 10752, 10768, "Savaş ve Politika"),
        Genre(37, "Vahşi Batı", 37, 37),
        Genre(10762, "Çocuk", tvId = 10762),
        Genre(10763, "Haber", tvId = 10763),
        Genre(10764, "Gerçeklik", tvId = 10764),
        Genre(10766, "Pembe Dizi", tvId = 10766),
        Genre(10767, "Sohbet", tvId = 10767),
    )

    fun choices(kind: ContentKind?): List<Genre> = when (kind) {
        ContentKind.MOVIE -> genres.filter { it.movieId != null }
        ContentKind.SERIES -> genres.filter { it.tvId != null }.map { it.copy(label = it.tvLabel) }
        else -> genres
    }

    fun find(id: Int): Genre? = genres.firstOrNull { it.id == id }
}

internal data class TmdbBrowseItem(
    val id: Int,
    val kind: ContentKind,
    val title: String,
    val posterUrl: String?,
) {
    val key: String get() = "${kind.name}:$id"
}

/** Paging results are built off-screen so a cancelled or failed request cannot advance either cursor. */
internal data class TmdbBrowseResult(
    val items: List<TmdbBrowseItem> = emptyList(),
    val loaded: Boolean = false,
    private val moviePage: Int? = 1,
    private val tvPage: Int? = 1,
) {
    val hasMore: Boolean get() = loaded && (moviePage != null || tvPage != null)

    suspend fun loadNext(
        query: TmdbBrowseQuery,
        movies: suspend (Int, Int?) -> TmdbCatalogPage,
        series: suspend (Int, Int?) -> TmdbSeriesPage,
    ): TmdbBrowseResult = coroutineScope {
        val genre = query.genreId?.let(TmdbBrowseGenres::find)
        val movieRequest = moviePage?.takeIf {
            query.kind != ContentKind.SERIES && (query.genreId == null || genre?.movieId != null)
        }?.let { number -> async { movies(number, genre?.movieId) } }
        val tvRequest = tvPage?.takeIf {
            query.kind != ContentKind.MOVIE && (query.genreId == null || genre?.tvId != null)
        }?.let { number -> async { series(number, genre?.tvId) } }

        val movieResult = movieRequest?.await()
        val tvResult = tvRequest?.await()
        val movieItems = movieResult?.items.orEmpty()
        val tvItems = tvResult?.items.orEmpty()
        val additions = buildList {
            repeat(maxOf(movieItems.size, tvItems.size)) { index ->
                movieItems.getOrNull(index)?.let { add(TmdbBrowseItem(it.id, ContentKind.MOVIE, it.title, it.posterUrl)) }
                tvItems.getOrNull(index)?.let { add(TmdbBrowseItem(it.id, ContentKind.SERIES, it.name, it.posterUrl)) }
            }
        }
        TmdbBrowseResult(
            items = (items + additions).distinctBy(TmdbBrowseItem::key),
            loaded = true,
            moviePage = movieResult?.takeIf { it.hasMore }?.let { it.page + 1 },
            tvPage = tvResult?.takeIf { it.hasMore }?.let { it.page + 1 },
        )
    }
}
