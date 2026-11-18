package com.beswatch.app.data.catalog

import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.TilvidsVideo
import com.beswatch.app.data.archive.M3uCatalogItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeSourcesTest {
    @Test fun pagesOutsideExistingProviderLimitsAreExhaustedWithoutNetwork() = runBlocking {
        val limits = listOf(
            HomeSources.fromUrl(ArchiveSource.CANONICAL_URL)!! to ArchiveSource.MAX_PAGES,
            HomeSources.fromUrl("https://tilvids.com")!! to 5,
        )
        for ((source, maxPage) in limits) {
            for (page in listOf(0, -1, maxPage + 1, Int.MAX_VALUE)) {
                assertTrue("${source.provider} page $page must be exhausted", HomeSources.loadPage(source, page).isEmpty())
            }
        }
    }
    @Test fun explicitSupportedAddressesNormalizeWithoutImportingHistory() {
        assertEquals(HomeProvider.ARCHIVE, HomeSources.fromUrl(ArchiveSource.CANONICAL_URL)?.provider)
        assertEquals(HomeProvider.WEB, HomeSources.fromUrl("https://example.org/movie.html")?.provider)
        assertNull(HomeSources.fromUrl("http://example.org/movie.html"))
        assertEquals(HomeSources.fromUrl("https://tilvids.com/")?.key, HomeSources.fromUrl("https://www.tilvids.com")?.key)
        assertEquals("https://example.org/list.m3u", HomeSources.fromUrl("HTTPS://EXAMPLE.ORG:443/list.m3u#fragment")?.key)
        assertEquals(HomeProvider.HLS, HomeSources.fromUrl("https://example.org/live.m3u8")?.provider)
    }
    @Test fun labelsOmitQueryAndPathSecretsAndUserinfoIsRejected() {
        val source = HomeSources.fromUrl("https://example.org/private-token/list.m3u?secret=token")!!
        assertEquals("M3U · example.org", source.label)
        assertNull(HomeSources.fromUrl("https://user:secret@example.org/list.m3u"))
    }
    @Test fun encodedQueryAndPathRemainDifferentSources() {
        val urls = listOf("https://example.org/a%2Fb.m3u?token=a%26b", "https://example.org/a/b.m3u?token=a&b",
            "https://example.org/list.m3u?token=a%26b", "https://example.org/list.m3u?token=a&b")
        val sources = urls.mapNotNull { HomeSources.fromUrl(it) }
        assertEquals(4, sources.distinctBy { it.key }.size)
        assertEquals(urls, sources.map { it.key })
    }
    @Test fun providerNormalizationCarriesValidatedArchiveIdentityAndUnknownTilvidsIdentity() {
        val archive=HomeSources.archiveItems(listOf(ArchiveEntry("film","Actual title",null),ArchiveEntry("bad:id","Bad",null)))
        assertEquals(1,archive.size)
        assertEquals("Actual title",archive.single().title)
        assertEquals(ContentKind.MOVIE,archive.single().identity.kind)
        assertEquals("archive:film",archive.single().identity.legacyArchiveAlias)
        val uuid="12345678-1234-1234-1234-123456789abc"
        val videos=HomeSources.tilvidsItems(listOf(TilvidsVideo(uuid,"Actual provider video"),TilvidsVideo("invalid","Bad")))
        assertEquals(1,videos.size)
        assertEquals(uuid,videos.single().identity.providerLocalId)
        assertEquals(ContentKind.UNKNOWN,videos.single().identity.kind)
        assertNull(videos.single().identity.content)
    }
    @Test fun webSourcesAreSavedAsLocatorsButNeverLoadCatalogueItems() = runBlocking {
        val web = HomeSources.fromUrl("https://example.org/film/sayfa?token=SECRET#frag")!!
        assertEquals(HomeProvider.WEB, web.provider)
        assertEquals("Web · example.org", web.label)
        assertTrue(HomeSources.load(web).isEmpty())
        assertTrue(HomeSources.loadPage(web, 1).isEmpty())
        assertEquals("https://example.org/film/sayfa?token=SECRET", web.key)
    }
    @Test fun signedPlaylistAndHlsUrlsRemainLocatorsWithoutStableContentIdentity() = runBlocking {
        val first=HomeSources.playlistItems(listOf(M3uCatalogItem("Same title","https://example.org/video.mp4?token=one","https://example.org/poster.jpg"))).single()
        val second=HomeSources.playlistItems(listOf(M3uCatalogItem("Same title","https://example.org/video.mp4?token=two","https://example.org/poster.jpg"))).single()
        assertNotEquals(first.id,second.id)
        assertNull(first.identity.content); assertNull(second.identity.content)
        assertNull(first.identity.providerLocalId); assertNull(second.identity.providerLocalId)
        for (token in listOf("one","two")) {
            val hls=HomeSources.load(HomeSources.fromUrl("https://example.org/video.m3u8?token=$token")!!).single()
            assertEquals(ContentProvider.HLS,hls.identity.provider)
            assertEquals(ContentKind.UNKNOWN,hls.identity.kind)
            assertNull(hls.identity.content); assertNull(hls.identity.providerLocalId)
        }
    }
}
