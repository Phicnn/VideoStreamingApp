package com.beswatch.app.debug

import com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivity

/**
 * Debug-only exported entry used by the TV acceptance command. It contains no film-specific
 * mapping; the normal detail reads the verified TMDb -> page catalog and enables Play only on an
 * exact entry match.
 */
class WebFilmDetailsActivity : TmdbMovieDetailsActivity()
