package com.beswatch.app.data.web

import com.beswatch.app.data.tmdb.TmdbMovie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPageCatalogTest {
    private fun movie(
        id: Int = 157336,
        title: String = "Yıldızlararası",
        original: String = "Interstellar",
        year: String = "2014",
    ) = TmdbMovie(
        id = id,
        title = title,
        originalTitle = original,
        year = year,
        overview = null,
        rating = null,
        voteCount = 0,
        genres = emptyList(),
        cast = emptyList(),
        directors = emptyList(),
        posterUrl = null,
        backdropUrl = null,
    )

    private val page = VerifiedWebPage(
        157336,
        "Yıldızlararası",
        "2014",
        "https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/",
    )

    @Test fun exactIdTitleAndYearMatch() {
        assertTrue(page.matches(movie()))
    }

    @Test fun wrongIdTitleOrYearIsRejected() {
        assertFalse(page.matches(movie(id = 577922, title = "Tenet", original = "Tenet", year = "2020")))
        assertFalse(page.matches(movie(title = "Tenet", original = "Tenet")))
        assertFalse(page.matches(movie(year = "2015")))
    }

    @Test fun onlyTrustedHttpsFilmPathsCanBeBuilt() {
        assertTrue(WebPageCatalog.build(157336, "Yıldızlararası", "2014", page.pageUrl) != null)
        assertNull(WebPageCatalog.build(157336, "Yıldızlararası", "2014", "http://www.fullhdfilmizlesene.now/film/x/"))
        assertNull(WebPageCatalog.build(157336, "Yıldızlararası", "2014", "https://evil.example/film/x/"))
        assertNull(WebPageCatalog.build(157336, "Yıldızlararası", "2014", "https://www.fullhdfilmizlesene.now/film/x/?token=1"))
        assertNull(WebPageCatalog.build(157336, "Yıldızlararası", "2014", "https://user:pass@www.fullhdfilmizlesene.now/film/x/"))
        assertNull(WebPageCatalog.build(157336, "Yıldızlararası", "2014", "https://www.fullhdfilmizlesene.now/other/x/"))
        assertEquals(2014, page.year.toInt())
    }
}
