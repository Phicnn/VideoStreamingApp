package com.yourname.app.data.catalog

import com.yourname.app.data.archive.ArchiveSource
import org.junit.Assert.*
import org.junit.Test

class HomeSourcesTest {
    @Test fun onlySavedArchiveAndSupportedHistoryQualifyAndProviderAliasesDeduplicate() {
        val history = listOf(ArchiveSource.CANONICAL_URL, "https://example.org/movie.html", "https://tilvids.com/", "https://www.tilvids.com",
            "HTTPS://EXAMPLE.ORG:443/list.m3u", "https://example.org/list.m3u#fragment", "https://example.org/live.m3u8")
        val sources = HomeSources.eligible(true, history)
        assertEquals(listOf(HomeProvider.ARCHIVE, HomeProvider.TILVIDS, HomeProvider.M3U, HomeProvider.HLS), sources.map { it.provider })
        assertFalse(HomeSources.eligible(false, history).any { it.provider == HomeProvider.ARCHIVE })
        assertEquals("https://example.org/list.m3u", sources[2].key)
    }
    @Test fun sourceLimitIsTenIncludingSavedArchive() {
        val sources = HomeSources.eligible(true, (0..20).map { "https://example.org/$it.m3u" })
        assertEquals(10, sources.size)
        assertEquals(HomeProvider.ARCHIVE, sources.first().provider)
    }
    @Test fun encodedQueryAndPathRemainDifferentSources() {
        val urls = listOf("https://example.org/a%2Fb.m3u?token=a%26b", "https://example.org/a/b.m3u?token=a&b",
            "https://example.org/list.m3u?token=a%26b", "https://example.org/list.m3u?token=a&b")
        val sources = HomeSources.eligible(false, urls)
        assertEquals(4, sources.size)
        assertEquals(urls, sources.map { it.key })
    }
}
