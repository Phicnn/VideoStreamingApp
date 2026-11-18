package com.beswatch.app.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class TechnicalSourceDetectorTest {
    @Test fun knownSiteArchiveAndPlaylistExtensionsAreDetected() {
        assertEquals(
            DetectedSourceKind.WEB,
            TechnicalSourceDetector.detect("https://www.fullhdfilmizlesene.now") { null },
        )
        assertEquals(
            DetectedSourceKind.ARCHIVE,
            TechnicalSourceDetector.detect("https://archive.org/details/feature_films") { null },
        )
        assertEquals(
            DetectedSourceKind.M3U,
            TechnicalSourceDetector.detect("https://example.org/list.m3u") { null },
        )
        assertEquals(
            DetectedSourceKind.HLS,
            TechnicalSourceDetector.detect("https://example.org/list.m3u8") { null },
        )
    }

    @Test fun ambiguousUrlsAreSniffedRatherThanGuessedFromTheExtension() {
        assertEquals(
            DetectedSourceKind.M3U,
            TechnicalSourceDetector.detect("https://example.org/play") { "#EXTM3U\n#EXTINF:1,\nhttps://x" },
        )
        assertEquals(
            DetectedSourceKind.HLS,
            TechnicalSourceDetector.detect("https://example.org/play") { "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\nseg.ts" },
        )
        assertEquals(
            DetectedSourceKind.WEB,
            TechnicalSourceDetector.detect("https://example.org/site") { "<!doctype html><html></html>" },
        )
        assertEquals(
            DetectedSourceKind.UNKNOWN,
            TechnicalSourceDetector.detect("https://example.org/file") { "binary" },
        )
    }
}
