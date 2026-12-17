package com.beswatch.app.data.stremio

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * BUL-19 focused verification: the literal must be a proper UTF-8 "türk" (U+00FC), the matcher
 * must cover the required language/label forms without the listed false positives, and Turkish
 * ordering must happen before the 50-result cap.
 */
@RunWith(RobolectricTestRunner::class)
class StremioTurkishSubtitleTest {
    private val client = StremioClient()

    @Test
    fun turkishLanguageAndLabelFormsArePromotedByParseSubtitles() {
        listOf<Pair<String?, String?>>(
            "tr" to null,
            "TR" to null,
            "tur" to null,
            "turkish" to null,
            "tr-TR" to null,
            null to "Türkçe",
            null to "türkçe",
            null to "TÜRKÇE",
            null to "Turkish",
            "en" to "Turkish",
        ).forEach { (language, label) ->
            assertTrue(
                "expected Turkish for lang=$language label=$label",
                promotedByClient(language, label),
            )
        }

        listOf<Pair<String?, String?>>(
            "en" to "English",
            "de" to "German",
            null to "spanish",
            "es" to "Español",
        ).forEach { (language, label) ->
            assertFalse(
                "expected non-Turkish for lang=$language label=$label",
                promotedByClient(language, label),
            )
        }
    }

    @Test
    fun turkishBeyondTheFiftyResultCapSurvivesAtTheTop() {
        val rows = JSONArray()
        repeat(60) { index ->
            rows.put(subtitle("https://cdn.invalid/en-$index.srt", "en", "English $index"))
        }
        // All four Turkish candidates sit beyond index 50; an early-cap would drop every one.
        rows.put(subtitle("https://cdn.invalid/tr-late.srt", "tr", null))
        rows.put(subtitle("https://cdn.invalid/turkce-late.srt", "en", "Türkçe"))
        rows.put(subtitle("https://cdn.invalid/turkce-upper.srt", "de", "TÜRKÇE"))
        rows.put(subtitle("https://cdn.invalid/tur-late.srt", "tur", null))
        assertEquals(64, rows.length())

        val captions = client.parseSubtitles(JSONObject().put("subtitles", rows))

        assertEquals(50, captions.size)
        assertEquals(
            listOf("tr-late", "turkce-late", "turkce-upper", "tur-late"),
            captions.take(4).map { it.url.substringAfterLast('/').removeSuffix(".srt") },
        )
        assertTrue(
            captions.drop(4).all { it.language == "en" && it.label?.startsWith("English") == true },
        )
    }

    @Test
    fun supportMatcherUsesProperTurkishCodepointAndCoversRequiredForms() {
        listOf<Pair<String?, String?>>(
            "tr" to null,
            "tur" to null,
            "turkish" to null,
            null to "Türkçe",
            null to "türkçe",
            null to "TÜRKÇE",
            null to "Turkish",
        ).forEach { (language, label) ->
            assertTrue(
                "support matcher must accept lang=$language label=$label",
                supportIsTurkish(language, label),
            )
        }

        listOf<Pair<String?, String?>>(
            "en" to "English",
            "de" to "German",
            null to "spanish",
        ).forEach { (language, label) ->
            assertFalse(
                "support matcher must reject lang=$language label=$label",
                supportIsTurkish(language, label),
            )
        }
    }

    /** Candidate is inserted second; it is first only when the matcher promotes it as Turkish. */
    private fun promotedByClient(language: String?, label: String?): Boolean {
        val rows = JSONArray()
            .put(subtitle("https://cdn.invalid/other.srt", "en", "English"))
            .put(subtitle("https://cdn.invalid/candidate.srt", language, label))
        val captions = client.parseSubtitles(JSONObject().put("subtitles", rows))
        assertEquals(2, captions.size)
        return captions.first().url == "https://cdn.invalid/candidate.srt"
    }

    private fun supportIsTurkish(language: String?, label: String?): Boolean =
        SUPPORT_IS_TURKISH.invoke(StremioSubtitlesSupport, language, label) as Boolean

    private fun subtitle(url: String, language: String?, label: String?): JSONObject =
        JSONObject().apply {
            put("url", url)
            if (language != null) put("lang", language)
            if (label != null) put("name", label)
        }

    private companion object {
        private val SUPPORT_IS_TURKISH = StremioSubtitlesSupport::class.java
            .getDeclaredMethod("isTurkish", String::class.java, String::class.java)
            .apply { isAccessible = true }
    }
}
