package com.beswatch.app.data.library

import com.beswatch.app.data.archive.ArchiveEntry
import java.util.Locale

/** One row of the single My List ordering used by both the Home preview and the full list. */
data class LibraryListRow(
    val entry: ArchiveEntry,
    val posterUrl: String?,
)

/**
 * Merge Archive favourites, TMDb movie favourites and TMDb series favourites into one stable order.
 * Only favourites participate; episode-progress rows are never passed to this merge.
 */
object LibraryList {
    fun merge(
        archive: List<ArchiveEntry>,
        movies: List<TmdbFavorite>,
        series: List<TmdbSeriesFavorite>,
    ): List<LibraryListRow> {
        val rows = buildList {
            archive.forEach { add(LibraryListRow(it, null)) }
            movies.forEach {
                add(LibraryListRow(ArchiveEntry(TmdbLibraryStore.key(it.movieId), it.title, null), it.posterUrl))
            }
            series.forEach {
                add(LibraryListRow(ArchiveEntry(TmdbLibraryKey.series(it.seriesId), it.title, null), it.posterUrl))
            }
        }
        return rows.distinctBy { it.entry.identifier }
            .sortedWith(
                compareBy<LibraryListRow> { it.entry.title.lowercase(Locale.ROOT) }
                    .thenBy { it.entry.identifier },
            )
    }

    fun entries(rows: List<LibraryListRow>): List<ArchiveEntry> = rows.map { it.entry }

    fun posters(rows: List<LibraryListRow>): Map<String, String> =
        rows.mapNotNull { row -> row.posterUrl?.let { row.entry.identifier to it } }.toMap()
}
