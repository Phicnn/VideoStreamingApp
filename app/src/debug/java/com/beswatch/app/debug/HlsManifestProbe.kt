package com.beswatch.app.debug

/** Pure parser used by the HLS compatibility tests; it does not download or play anything. */
data class HlsVariant(
    val uri: String,
    val bandwidth: Long?,
    val codecs: Set<String>,
    val resolution: String?,
    val audioGroup: String?,
)

data class HlsAudioRendition(
    val uri: String?,
    val groupId: String?,
    val name: String?,
    val default: Boolean,
)

data class HlsMaster(
    val variants: List<HlsVariant>,
    val audioRenditions: List<HlsAudioRendition>,
    val hasKey: Boolean,
    val hasMap: Boolean,
)

data class HlsMedia(
    val mapUri: String?,
    val segments: List<String>,
    val hasKey: Boolean,
)

object HlsManifestProbe {
    fun parseMaster(text: String): HlsMaster {
        val variants = mutableListOf<HlsVariant>()
        val audio = mutableListOf<HlsAudioRendition>()
        var pending: Map<String, String>? = null
        var hasKey = false
        var hasMap = false
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXT-X-KEY")) hasKey = true
            if (line.startsWith("#EXT-X-MAP")) hasMap = true
            if (line.startsWith("#EXT-X-MEDIA:")) {
                val attrs = attributes(line)
                if (attrs["TYPE"].equals("AUDIO", ignoreCase = true)) {
                    audio += HlsAudioRendition(
                        uri = attrs["URI"],
                        groupId = attrs["GROUP-ID"],
                        name = attrs["NAME"],
                        default = attrs["DEFAULT"].equals("YES", ignoreCase = true),
                    )
                }
            }
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                pending = attributes(line)
                continue
            }
            if (!line.startsWith("#") && pending != null) {
                val attrs = pending
                pending = null
                variants += HlsVariant(
                    uri = line,
                    bandwidth = attrs["BANDWIDTH"]?.toLongOrNull(),
                    codecs = attrs["CODECS"].orEmpty()
                        .split(',')
                        .map(String::trim)
                        .filter(String::isNotEmpty)
                        .toSet(),
                    resolution = attrs["RESOLUTION"],
                    audioGroup = attrs["AUDIO"],
                )
            }
        }
        return HlsMaster(variants, audio, hasKey, hasMap)
    }

    fun parseMedia(text: String): HlsMedia {
        var mapUri: String? = null
        var hasKey = false
        val segments = mutableListOf<String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXT-X-KEY")) hasKey = true
            if (line.startsWith("#EXT-X-MAP:")) mapUri = attributes(line)["URI"]
            if (!line.startsWith("#")) segments += line
        }
        return HlsMedia(mapUri, segments, hasKey)
    }

    private fun attributes(line: String): Map<String, String> =
        Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)")
            .findAll(line.substringAfter(':'))
            .associate { match ->
                match.groupValues[1] to match.groupValues[2].removeSurrounding("\"")
            }
}
