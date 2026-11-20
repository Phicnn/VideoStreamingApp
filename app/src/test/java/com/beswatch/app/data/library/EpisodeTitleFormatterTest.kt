package com.beswatch.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeTitleFormatterTest {
    private val shortMojibake = "\u00C3\u201A\u00C2\u00B7"
    private val longMojibake =
        "\u00C3\u0192\u00E2\u20AC\u0161\u00C3\u201A\u00C2\u00B7"

    private val actualDoubleEncoded = "\u00C2\u00B7"

    @Test fun newTitleUsesNormalSeparatorAndKeepsTurkishCharacters() {
        assertEquals(
            "İyi Şanslar · S1E2",
            EpisodeTitleFormatter.format("İyi Şanslar", 1, 2),
        )
        assertEquals(
            "Çığlık · S2E10 · Ölüm Çıkmazı",
            EpisodeTitleFormatter.format("Çığlık", 2, 10, "Ölüm Çıkmazı"),
        )
    }

    @Test fun missingEpisodeNameDoesNotLeaveATrailingSeparator() {
        assertEquals(
            "İyi Şanslar · S1E2",
            EpisodeTitleFormatter.format("İyi Şanslar", 1, 2, "   "),
        )
    }

    @Test fun knownLegacySeparatorsAreRemovedBeforeAddingTheCanonicalSuffix() {
        assertEquals(
            "Lost Ollie · S1E2",
            EpisodeTitleFormatter.continueTitle("Lost Ollie $shortMojibake S1E2", 1, 2),
        )
        assertEquals(
            "Lost Ollie · S1E1",
            EpisodeTitleFormatter.continueTitle("Lost Ollie $actualDoubleEncoded S1E1", 1, 1),
        )
        assertEquals(
            "Lost Ollie · S1E2",
            EpisodeTitleFormatter.continueTitle("Lost Ollie $longMojibake S1E2", 1, 2),
        )
        assertEquals(
            "Lost Ollie",
            EpisodeTitleFormatter.baseTitle("Lost Ollie · S1E2 · Bölüm"),
        )
    }

    @Test fun healthyTitlesAndUnrelatedCharactersAreNotStripped() {
        assertEquals("Âlem", EpisodeTitleFormatter.baseTitle("Âlem · S1E2"))
        assertEquals("CÃ©sar", EpisodeTitleFormatter.baseTitle("CÃ©sar"))
        assertEquals("Lost Ollie", EpisodeTitleFormatter.baseTitle("Lost Ollie"))
        assertEquals("Lost Ollie S1E2", EpisodeTitleFormatter.baseTitle("Lost Ollie S1E2"))
    }

    @Test fun continueTitleKeepsTheStoredTitleWhenItHasNoSuffix() {
        assertEquals(
            "Lost Ollie · S1E2",
            EpisodeTitleFormatter.continueTitle("Lost Ollie", 1, 2),
        )
    }
}
