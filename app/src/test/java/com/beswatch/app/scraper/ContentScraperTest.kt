package com.beswatch.app.scraper

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

class ContentScraperTest {
    @Test fun fetchedRelativeEmbedUsesFinalDocumentBaseWhileRawParserIsCompatible() {
        val doc = Jsoup.parse("<h1 class='film-title'>Film</h1><iframe class='embed-player' src='../embed/player'></iframe>", "https://redirect.invalid/new/path/page")
        assertEquals("../embed/player", parseMovieDocument(doc).embedUrl)
        assertEquals("https://redirect.invalid/new/embed/player", parseFetchedMovieDocument(doc).embedUrl)
    }

    @Test
    fun primaryMarkupExtractsNormalizedTitleAndUrls() {
        val content = parse(
            """
            <h1>İlgisiz başlık</h1>
            <img src="https://images.example.test/decoy.jpg">
            <iframe src="https://media.example.test/decoy"></iframe>
            <h1 class="film-title">
                Örnek &amp; <em>Film</em>
            </h1>
            <div class="poster"><img src="https://images.example.test/main.jpg"></div>
            <iframe class="embed-player" src="https://media.example.test/player/primary"></iframe>
            """
        )

        assertEquals("Örnek & Film", content.title)
        assertEquals("https://images.example.test/main.jpg", content.posterUrl)
        assertEquals("https://media.example.test/player/primary", content.embedUrl)
    }

    @Test
    fun alternateMarkupExtractsNestedElements() {
        val content = parse(
            """
            <article>
                <h1 class="entry-title">Alternatif <span>Başlık</span></h1>
                <div class="film-poster"><a><img src="https://images.example.test/alternate.jpg"></a></div>
                <div class="player-container"><section><iframe src="https://media.example.test/player/alternate"></iframe></section></div>
            </article>
            """
        )

        assertEquals("Alternatif Başlık", content.title)
        assertEquals("https://images.example.test/alternate.jpg", content.posterUrl)
        assertEquals("https://media.example.test/player/alternate", content.embedUrl)
    }

    @Test
    fun unmatchedElementsProduceFallbackAndEmptyUrls() {
        val content = parse(
            """
            <h1>Seçilmeyen başlık</h1>
            <div class="cover"><img src="https://images.example.test/unmatched.jpg"></div>
            <iframe src="https://media.example.test/unmatched"></iframe>
            """
        )

        assertEquals("İsimsiz Film", content.title)
        assertEquals("", content.posterUrl)
        assertEquals("", content.embedUrl)
    }

    @Test
    fun whitespaceOnlyTitleUsesFallbackAndKeepsUrls() {
        val content = parse(
            """
            <h1 class="film-title">
                <span> </span>
            </h1>
            <div class="poster"><img src="https://images.example.test/blank-title.jpg"></div>
            <iframe class="embed-player" src="https://media.example.test/player/blank-title"></iframe>
            """
        )

        assertEquals("İsimsiz Film", content.title)
        assertEquals("https://images.example.test/blank-title.jpg", content.posterUrl)
        assertEquals("https://media.example.test/player/blank-title", content.embedUrl)
    }

    @Test
    fun dataSrcAttributesAreUsedAsSourceUrls() {
        val content = parse(
            """
            <h1 class="entry-title">Gecikmeli Yükleme</h1>
            <div class="film-poster"><img data-src="https://images.example.test/lazy.jpg"></div>
            <div class="player-container"><iframe data-src="https://media.example.test/player/lazy"></iframe></div>
            """
        )

        assertEquals("Gecikmeli Yükleme", content.title)
        assertEquals("https://images.example.test/lazy.jpg", content.posterUrl)
        assertEquals("https://media.example.test/player/lazy", content.embedUrl)
        assertEquals(listOf("https://media.example.test/player/lazy"), content.iframeCandidates)
    }

    @Test
    fun emptySrcDoesNotHideValidDataSrcOnTheSameElement() {
        val content = parse(
            """
            <h1 class="film-title">Boş src</h1>
            <div class="poster"><img src="" data-src="https://images.example.test/same-element.jpg"></div>
            <iframe class="embed-player" src="" data-src="https://example.invalid/player"></iframe>
            """
        )

        assertEquals("https://images.example.test/same-element.jpg", content.posterUrl)
        assertEquals("https://example.invalid/player", content.embedUrl)
        assertEquals(listOf("https://example.invalid/player"), content.iframeCandidates)
        assertEquals("https://example.invalid/player", content.playerPageUrl)
    }

    @Test
    fun multipleMatchesFollowDocumentOrderAcrossMarkupFamilies() {
        val content = parse(
            """
            <h1 class="entry-title">İlk</h1>
            <div class="film-poster"><img src="https://images.example.test/first.jpg"></div>
            <div class="player-container"><iframe src="https://media.example.test/player/first"></iframe></div>
            <h1 class="film-title">İkinci</h1>
            <div class="poster"><img src="https://images.example.test/second.jpg"></div>
            <iframe class="embed-player" src="https://media.example.test/player/second"></iframe>
            """
        )

        assertEquals("İlk İkinci", content.title)
        assertEquals("https://images.example.test/first.jpg", content.posterUrl)
        assertEquals("https://media.example.test/player/first", content.embedUrl)
    }

    @Test
    fun missingSrcAttributesAllowLaterMatchedUrls() {
        val content = parse(
            """
            <h1 class="film-title">Eksik Öznitelik</h1>
            <div class="poster"><img alt="Kaynak yok"></div>
            <iframe class="embed-player"></iframe>
            <div class="film-poster"><img src="https://images.example.test/available.jpg"></div>
            <div class="player-container"><iframe src="https://media.example.test/player/available"></iframe></div>
            """
        )

        assertEquals("Eksik Öznitelik", content.title)
        assertEquals("https://images.example.test/available.jpg", content.posterUrl)
        assertEquals("https://media.example.test/player/available", content.embedUrl)
    }

    @Test
    fun explicitlyEmptySrcAttributesTakePrecedenceOverLaterUrls() {
        val content = parse(
            """
            <h1 class="film-title">Boş Öznitelik</h1>
            <div class="poster"><img src=""></div>
            <iframe class="embed-player" src=""></iframe>
            <div class="film-poster"><img src="https://images.example.test/later.jpg"></div>
            <div class="player-container"><iframe src="https://media.example.test/player/later"></iframe></div>
            """
        )

        assertEquals("Boş Öznitelik", content.title)
        assertEquals("", content.posterUrl)
        assertEquals("", content.embedUrl)
    }

    @Test
    fun sourceUrlsStayRawDespiteDocumentBaseUri() {
        val content = parse(
            """
            <h1 class="film-title">Göreli Adresler</h1>
            <div class="poster"><img src="/posters/a.jpg"></div>
            <iframe class="embed-player" src="//media.example.test/player?id=42&amp;lang=tr"></iframe>
            """,
            "https://catalog.example.test/movies/42"
        )

        assertEquals("Göreli Adresler", content.title)
        assertEquals("/posters/a.jpg", content.posterUrl)
        assertEquals("//media.example.test/player?id=42&lang=tr", content.embedUrl)
    }

    @Test
    fun malformedHtmlRecoversHeadingAndUrls() {
        val content = parse(
            """
            <h1 class="film-title">Kurtarılan <em>Başlık</h1>
            <div class="poster"><img src="https://images.example.test/recovered.jpg"></div>
            <iframe class="embed-player" src="https://media.example.test/player/recovered"></iframe>
            """
        )

        assertEquals("Kurtarılan Başlık", content.title)
        assertEquals("https://images.example.test/recovered.jpg", content.posterUrl)
        assertEquals("https://media.example.test/player/recovered", content.embedUrl)
    }

    @Test
    fun emptyHtmlProducesFallbackAndEmptyUrls() {
        val content = parse("")

        assertEquals("İsimsiz Film", content.title)
        assertEquals("", content.posterUrl)
        assertEquals("", content.embedUrl)
    }

    private fun parse(html: String, baseUri: String = ""): ScrapedContent =
        parseMovieDocument(Jsoup.parse(html, baseUri))
}
