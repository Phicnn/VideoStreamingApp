package com.beswatch.app.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsManifestProbeTest {
    private fun text(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("hls/$name")) { "missing $name" }.readText()

    @Test fun av1MasterDeclaresSeparateAudioAndAv1Video() {
        val master = HlsManifestProbe.parseMaster(text("av1-master.m3u8"))
        assertEquals(1, master.variants.size)
        assertEquals(1, master.audioRenditions.size)
        assertFalse(master.hasKey)
        val video = master.variants.single()
        assertEquals("stream_video/index.m3u8", video.uri)
        assertEquals("1920x1080", video.resolution)
        assertEquals("aud", video.audioGroup)
        assertTrue(video.codecs.any { it.startsWith("av01.") })
        assertTrue(video.codecs.any { it.startsWith("mp4a.") })
        val audio = master.audioRenditions.single()
        assertEquals("aud", audio.groupId)
        assertEquals("stream_audio/index.m3u8", audio.uri)
        assertTrue(audio.default)
    }

    @Test fun av1MediaPlaylistUsesMapAndJpgFmp4SegmentNamesWithoutKeys() {
        val media = HlsManifestProbe.parseMedia(text("av1-video.m3u8"))
        assertEquals("init.mp4", media.mapUri)
        assertEquals(listOf("seg_000.jpg", "seg_001.jpg", "seg_002.jpg"), media.segments)
        assertFalse(media.hasKey)
        val audio = HlsManifestProbe.parseMedia(text("av1-audio.m3u8"))
        assertNotNull(audio.mapUri)
        assertTrue(audio.segments.all { it.endsWith(".jpg") })
        assertFalse(audio.hasKey)
    }

    @Test fun avcControlMasterHasTheSamePacketStructureButDifferentCodecs() {
        val master = HlsManifestProbe.parseMaster(text("avc-master.m3u8"))
        assertEquals(1, master.variants.size)
        assertEquals(1, master.audioRenditions.size)
        assertTrue(master.variants.single().codecs.any { it.startsWith("avc1.") })
        assertTrue(master.variants.single().codecs.any { it.startsWith("mp4a.") })
        assertFalse(master.hasKey)
    }
}
