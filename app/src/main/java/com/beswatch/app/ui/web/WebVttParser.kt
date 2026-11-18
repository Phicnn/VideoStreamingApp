package com.beswatch.app.ui.web

/** Small, dependency-free WebVTT cue parser used only for the provider's public subtitle files. */
data class WebVttCue(val startMillis: Long, val endMillis: Long, val text: String)

object WebVttParser {
    private val timing = Regex(
        "^\\s*((?:\\d{1,2}:)?\\d{2}:\\d{2}[.,]\\d{3})\\s*-->\\s*" +
            "((?:\\d{1,2}:)?\\d{2}:\\d{2}[.,]\\d{3})",
    )

    fun parse(raw: String): List<WebVttCue> {
        val lines = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val cues = mutableListOf<WebVttCue>()
        var index = 0
        while (index < lines.size) {
            val match = timing.find(lines[index])
            if (match == null) {
                index++
                continue
            }
            val start = time(match.groupValues[1])
            val end = time(match.groupValues[2])
            index++
            val text = mutableListOf<String>()
            while (index < lines.size && lines[index].isNotBlank()) {
                text += lines[index].trim()
                index++
            }
            if (start != null && end != null && end >= start && text.isNotEmpty()) {
                cues += WebVttCue(start, end, text.joinToString("\n"))
            }
        }
        return cues
    }

    private fun time(raw: String): Long? {
        val parts = raw.replace(',', '.').split(':')
        if (parts.size !in 2..3) return null
        val numbers = parts.map { it.toDoubleOrNull() ?: return null }
        val seconds = when (numbers.size) {
            2 -> numbers[0] * 60 + numbers[1]
            3 -> numbers[0] * 3600 + numbers[1] * 60 + numbers[2]
            else -> return null
        }
        return (seconds * 1000).toLong().coerceAtLeast(0)
    }

    fun activeAt(cues: List<WebVttCue>, positionMillis: Long): WebVttCue? =
        cues.firstOrNull { positionMillis in it.startMillis..it.endMillis }
}
