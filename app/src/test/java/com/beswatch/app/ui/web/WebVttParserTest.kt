package com.beswatch.app.ui.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebVttParserTest {
    @Test
    fun parsesCuesAndFindsActiveCue() {
        val vtt = "\uFEFFWEBVTT\n\n" +
            "1\n00:00:06.166 --> 00:00:08.833\nBir netflix dizisi\n\n" +
            "2\n00:01:10.291 --> 00:01:14.083\nİki satır\nikinci satır\n"
        val cues = WebVttParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals(6_166L, cues[0].startMillis)
        assertEquals(8_833L, cues[0].endMillis)
        assertEquals("Bir netflix dizisi", cues[0].text)
        assertEquals("İki satır\nikinci satır", cues[1].text)
        assertEquals(cues[0], WebVttParser.activeAt(cues, 7_000))
        assertNull(WebVttParser.activeAt(cues, 9_000))
        assertEquals(cues[1], WebVttParser.activeAt(cues, 71_000))
    }

    @Test
    fun malformedTimingIsSkippedWithoutLosingValidCues() {
        val vtt = "WEBVTT\n\n" +
            "00:00:01.000 --> not-a-time\nbozuk\n\n" +
            "00:00:02.000 --> 00:00:03.000\ngeçerli\n"
        val cues = WebVttParser.parse(vtt)
        assertEquals(1, cues.size)
        assertEquals("geçerli", cues.single().text)
    }

    @Test
    fun emptyAndHeaderOnlyFilesProduceNoCues() {
        assertTrue(WebVttParser.parse("").isEmpty())
        assertTrue(WebVttParser.parse("WEBVTT\n\nNOTE bu bir not\n").isEmpty())
    }
}
