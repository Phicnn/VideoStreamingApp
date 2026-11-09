package com.yourname.app.data.catalog

import com.yourname.app.data.archive.ArchiveSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceIndexTest {
    private val archive = HomeSource("archive", ArchiveSource.CANONICAL_URL, HomeProvider.ARCHIVE)
    private val m3u = HomeSource("m3u", "https://example.invalid/list.m3u", HomeProvider.M3U)

    @After fun clear() { SourceIndex.clear() }

    @Test fun theSameTitleFromTwoSourcesIsCountedPerSource() {
        SourceIndex.remember(archive, "His Girl Friday")
        SourceIndex.remember(m3u, "His Girl Friday!")
        assertEquals(2, SourceIndex.sources("HIS GIRL  FRIDAY").size)
        assertEquals(0, SourceIndex.sources("Sex Madness").size)
    }

    @Test fun turkishLettersCaseAndPunctuationNormalise() {
        SourceIndex.remember(archive, "IŞIK: İNCİ")
        assertEquals(1, SourceIndex.sources("ışık inci").size)
        assertEquals(0, SourceIndex.sources("başka film").size)
    }
}
