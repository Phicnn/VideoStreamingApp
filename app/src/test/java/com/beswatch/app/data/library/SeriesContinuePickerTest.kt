package com.beswatch.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesContinuePickerTest {
    private fun episode(season: Int, episode: Int, position: Long = 1_000L) =
        TmdbEpisodeProgress(
            seriesId = 156935,
            seasonNumber = season,
            episodeNumber = episode,
            position = position,
            title = "Lost Ollie",
            posterUrl = null,
        )

    @Test
    fun recordedLastEpisodeWinsAndPreservesItsOwnPosition() {
        val rows = listOf(episode(1, 1, 10_000), episode(1, 2, 20_000))
        val result = SeriesContinuePicker.latestPerSeries(rows) { EpisodeRef(1, 2) }
        assertEquals(1, result.size)
        assertEquals(2, result.single().episodeNumber)
        assertEquals(20_000L, result.single().position)
    }

    @Test
    fun fallbackUsesHighestEpisodeWhenNoResumeRecordExists() {
        val result = SeriesContinuePicker.latestPerSeries(
            listOf(episode(1, 1), episode(1, 2), episode(2, 1)),
        ) { null }
        assertEquals(1, result.size)
        assertEquals(2, result.single().seasonNumber)
        assertEquals(1, result.single().episodeNumber)
    }

    @Test
    fun inputOrderAndMultipleSeriesDoNotChangeIdentity() {
        val rows = listOf(
            episode(1, 2, 22_000),
            episode(1, 1, 11_000),
        )
        val result = SeriesContinuePicker.latestPerSeries(rows) { null }
        assertEquals(1, result.size)
        assertEquals(1, result.single().seasonNumber)
        assertEquals(2, result.single().episodeNumber)
        assertEquals(22_000L, result.single().position)
    }
}
