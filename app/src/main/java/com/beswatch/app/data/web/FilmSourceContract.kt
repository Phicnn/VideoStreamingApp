package com.beswatch.app.data.web

/** Main/debug contract for the debug-only film source manager/selector. */
object FilmSourceContract {
    const val ACTION_MANAGE = "com.beswatch.app.action.MANAGE_FILM_SOURCES"
    const val ACTION_SELECT = "com.beswatch.app.action.SELECT_FILM_SOURCE"
    const val EXTRA_TMDB_ID = "filmSource.tmdbId"
    const val EXTRA_TITLE = "filmSource.title"
    const val EXTRA_ORIGINAL_TITLE = "filmSource.originalTitle"
    const val EXTRA_YEAR = "filmSource.year"
    const val EXTRA_MODE = "filmSource.mode"
    const val MODE_MANAGE = "manage"
    const val MODE_SELECT = "select"
    const val RESULT_SOURCE_ID = "filmSource.selectedId"
}
