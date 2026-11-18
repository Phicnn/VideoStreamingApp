package com.beswatch.app.data.tmdb

/** Poster plus TMDB genre ids for one title; null fields are honest misses, never guesses. */
data class TmdbLookup(val posterUrl: String?, val genreIds: List<Int> = emptyList())