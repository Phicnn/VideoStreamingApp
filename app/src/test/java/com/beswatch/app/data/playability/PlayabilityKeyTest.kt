package com.beswatch.app.data.playability

import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.SourceContentIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayabilityKeyTest {
    private val m3u = HomeSource("list", "https://example.org/list.m3u", HomeProvider.M3U)
    private val hls = HomeSource("live", "https://example.org/live.m3u8", HomeProvider.HLS)

    @Test fun signedQueryAndFragmentDoNotChangeTheM3uKey() {
        val plain = PlayabilityKey.of(m3u, m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film"))
        val signed = PlayabilityKey.of(m3u, m3uItem("https://cdn.example.org/Films/Movie.mp4?expires=1700000000&signature=abc#t=30", "Film"))
        val resigned = PlayabilityKey.of(m3u, m3uItem("https://cdn.example.org/Films/Movie.mp4?expires=1900000000&signature=zzz", "Film"))

        // A re-signed or cache-busted URL must keep reusing the evidence probed for the same entry.
        assertEquals(plain, signed)
        assertEquals(plain, resigned)
        // The host is case-insensitive, the title is whitespace-normalized and case-folded.
        assertEquals(plain, PlayabilityKey.of(m3u, m3uItem("https://CDN.EXAMPLE.ORG/Films/Movie.mp4", "  film \n")))
        // Locator-free: the source URL (and any query token) never enters a persisted content key.
        assertTrue(plain.startsWith("m3u:"))
        assertTrue(plain.removePrefix("m3u:").matches(Regex("[0-9a-f]{64}")))
    }

    @Test fun aDifferentTitleOrPathProducesADifferentKey() {
        val base = PlayabilityKey.of(m3u, m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film"))
        assertNotEquals(base, PlayabilityKey.of(m3u, m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film (Remastered)")))
        assertNotEquals(base, PlayabilityKey.of(m3u, m3uItem("https://cdn.example.org/Films/Movie-2.mp4", "Film")))
        // Source scoping lives in the store key (sourceKey, contentKey); the content key never embeds
        // the source URL, so the same entry under another playlist has the same locator-free key.
        assertEquals(base, PlayabilityKey.of(HomeSource("other", "https://example.org/other.m3u", HomeProvider.M3U),
            m3uItem("https://cdn.example.org/Films/Movie.mp4", "Film")))
    }

    @Test fun collidingEntriesAreSuffixedByIndexAndStayDeterministic() {
        val items = listOf(
            m3uItem("https://cdn.example.org/same.mp4", "Film"),
            m3uItem("https://cdn.example.org/same.mp4", "Film"),
            m3uItem("https://cdn.example.org/other.mp4", "Other")
        )
        val keys = PlayabilityKey.keys(m3u, items)
        assertEquals(keys[0] + "#1", keys[1])
        assertEquals(3, keys.toSet().size)
        assertEquals(keys, PlayabilityKey.keys(m3u, items))
        assertEquals(keys[0], PlayabilityKey.of(m3u, items[0]))
    }

    @Test fun archiveTilvidsAndHlsUseTheirProviderShapes() {
        val archive = HomeSource("archive", "https://archive.org/details/feature_films", HomeProvider.ARCHIVE)
        val archiveItem = HomeSourceItem("transient-row", "Film", null, null,
            SourceContentIdentity.archiveFeatureFilm("night_of_the_living_dead")!!)
        assertEquals("archive:night_of_the_living_dead", PlayabilityKey.of(archive, archiveItem))

        val tilvids = HomeSource("tilvids", "https://tilvids.com", HomeProvider.TILVIDS)
        val uuid = "00000000-0000-0000-0000-00000000000A"
        val tilvidsItem = HomeSourceItem("row", "Video", null, null, SourceContentIdentity.tilvids(uuid)!!)
        assertEquals("tilvids:" + uuid.lowercase(), PlayabilityKey.of(tilvids, tilvidsItem))

        assertEquals("hls:", PlayabilityKey.of(hls, HomeSourceItem("row", "Live", null, hls.url,
            SourceContentIdentity.pending(ContentProvider.HLS))))
    }

    private fun m3uItem(url: String, title: String) =
        HomeSourceItem(url, title, null, url, SourceContentIdentity.pending(ContentProvider.M3U))
}
