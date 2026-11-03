package com.yourname.app.data.catalog

import com.yourname.app.data.archive.M3uCatalogRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

class SourceAnalysisTest {
    @Test fun acceptsMasterAndMediaWithInterveningTagsWithoutFollowingStreamUris() {
        for (body in listOf("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000\nvariant.m3u8", "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\n#EXT-X-BYTERANGE:100@0\nsegment.ts")) {
            var requests = 0
            val repo = M3uCatalogRepository(connectionFactory = { url -> requests++; response(url, body) })
            runBlocking { repo.validateHls("https://example.org/main.m3u8") }
            assertEquals(1, requests)
        }
    }
    @Test fun rejectsHtmlMissingUrisAndOversizeManifest() {
        for (body in listOf("<html>not hls</html>", "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1", "#EXTM3U\n#EXT-X-TARGETDURATION:1\n#EXTINF:1,\nfile:///secret", "#EXTM3U\n" + "#".repeat(65 * 1024))) {
            val repo = M3uCatalogRepository(connectionFactory = { response(it, body) })
            assertTrue(runCatching { runBlocking { repo.validateHls("https://example.org/main.m3u8") } }.isFailure)
        }
    }
    @Test fun catalogueAndManifestValidationRemainSeparate() {
        assertFalse(M3uCatalogRepository.validHlsManifest("#EXTM3U\n#EXTINF:-1,Movie\nmovie.mp4", "https://example.org/list.m3u8"))
        assertTrue(runCatching { M3uCatalogRepository.parse("#EXTM3U\n#EXT-X-TARGETDURATION:10", "https://example.org/list.m3u") }.isFailure)
    }
    private fun response(url: URL, body: String) = object : HttpURLConnection(url) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getResponseCode() = 200
        override fun getContentLengthLong() = body.toByteArray().size.toLong()
        override fun getInputStream() = ByteArrayInputStream(body.toByteArray())
    }
}
