package com.beswatch.app.data.web

import com.beswatch.app.data.tmdb.TmdbMovie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmSourceValidatorTest {
    private val movie = TmdbMovie(
        id = 157336,
        title = "Yıldızlararası",
        originalTitle = "Interstellar",
        year = "2014",
        overview = null,
        rating = null,
        voteCount = 0,
        genres = emptyList(),
        cast = emptyList(),
        directors = emptyList(),
        posterUrl = null,
        backdropUrl = null,
    )

    private val filmdozuHtml = """
        <html><head><title>Yıldızlararası (Interstellar) izle</title></head>
        <body><h1 class="hero-title" itemprop="name">Yıldızlararası</h1>
        <div class="hero-sub" itemprop="alternativeHeadline">Interstellar (2014)</div></body></html>
    """.trimIndent()

    @Test fun parserMatchesTheExactFilmTitleAndYear() {
        val metadata = FilmPageParser.parse(filmdozuHtml)
        assertEquals("2014", metadata.year)
        assertTrue(FilmPageParser.matches(movie, metadata))
        assertFalse(FilmPageParser.matches(movie.copy(title = "Tenet", originalTitle = "Tenet", year = "2020"), metadata))
        assertFalse(FilmPageParser.matches(movie.copy(year = "2015"), metadata))
    }

    @Test fun validatorAcceptsOnlyTheProviderFilmPathAndMatchingMetadata() {
        val validator = FilmSourceValidator { _, _ -> filmdozuHtml }
        assertTrue(validator.validate(movie, WebProviders.FILMDOZU, "https://filmdozu.com/film/yildizlararasi").ok)
        assertFalse(validator.validate(movie, WebProviders.FILMDOZU, "https://evil.example/film/yildizlararasi").ok)
        assertFalse(validator.validate(movie.copy(year = "2015"), WebProviders.FILMDOZU, "https://filmdozu.com/film/yildizlararasi").ok)
    }

    @Test fun filmdozuAndFullhdHaveDifferentUrlPolicies() {
        assertTrue(WebProviders.FILMDOZU.sanitizePageUrl("https://filmdozu.com/film/yildizlararasi") != null)
        assertFalse(WebProviders.FILMDOZU.sanitizePageUrl("https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/") != null)
        assertTrue(WebProviders.FULLHD.sanitizePageUrl("https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/") != null)
        assertFalse(WebProviders.FULLHD.sanitizePageUrl("https://filmdozu.com/film/yildizlararasi") != null)
    }
}
