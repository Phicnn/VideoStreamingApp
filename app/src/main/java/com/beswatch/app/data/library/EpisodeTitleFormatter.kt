package com.beswatch.app.data.library

/**
 * Formats episode titles and repairs only the known mojibake separators seen in historical rows.
 * It deliberately does not strip arbitrary characters that can be valid text in a series name.
 */
object EpisodeTitleFormatter {
    private const val SEPARATOR = " \u00B7 "
    private val EPISODE_MARKER = Regex("S\\d+E\\d+")
    private val LEGACY_SEPARATORS = listOf(
        "\u00C3\u0192\u00E2\u20AC\u0161\u00C3\u201A\u00C2\u00B7",
        "\u00C3\u201A\u00C2\u00B7",
        "\u00C2\u00B7",
        "\u00B7",
    )

    /** Builds the existing display format: `Series · S1E2` or `Series · S1E2 · Episode`. */
    fun format(
        seriesTitle: String,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeName: String? = null,
    ): String {
        val name = episodeName?.trim()?.takeIf { it.isNotEmpty() }
        return buildString {
            append(seriesTitle.trim())
            append(SEPARATOR)
            append('S').append(seasonNumber).append('E').append(episodeNumber)
            if (name != null) append(SEPARATOR).append(name)
        }
    }

    /** Home uses the stored base title and appends the canonical season/episode marker. */
    fun continueTitle(storedTitle: String, seasonNumber: Int, episodeNumber: Int): String =
        format(baseTitle(storedTitle), seasonNumber, episodeNumber)

    /**
     * Removes a trailing episode suffix only when it is introduced by the normal separator or a
     * known legacy mojibake variant. A title with no episode marker is returned unchanged.
     */
    fun baseTitle(storedTitle: String): String {
        val title = storedTitle.trim()
        val marker = EPISODE_MARKER.find(title) ?: return title
        val prefix = title.substring(0, marker.range.first).trimEnd()
        val separator = LEGACY_SEPARATORS.firstOrNull { prefix.endsWith(it) } ?: return title
        return prefix.removeSuffix(separator).trim()
    }
}
