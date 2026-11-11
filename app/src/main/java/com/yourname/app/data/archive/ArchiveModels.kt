package com.yourname.app.data.archive

import com.yourname.app.data.catalog.WyzieMediaIdentity
data class ArchiveEntry(val identifier: String, val title: String, val date: String?)

data class ArchivePage(val entries: List<ArchiveEntry>, val hasMore: Boolean)

enum class ArchiveSort(val queryValue: String) {
    POPULAR("downloads desc"), DATE_NEWEST("date desc"), DATE_OLDEST("date asc")
}

data class ArchiveVideo(val filename: String, val format: String, val size: Long, val lengthSeconds: Double?)

enum class ArchiveAvailability { AVAILABLE, NO_MP4, RESTRICTED, OUTSIDE_COLLECTION }

data class ArchiveDetails(
    val entry: ArchiveEntry,
    val summary: String?,
    val runtime: String?,
    val license: String?,
    val videos: List<ArchiveVideo>,
    val availability: ArchiveAvailability
)

data class PlaybackDescriptor(val uri: String, val mimeType: String?, val title: String, val sourceDate: String? = null,
    val subtitleIdentity: WyzieMediaIdentity? = null)

enum class ArchiveErrorKind { ACCESS, NETWORK, TIMEOUT, PARSE, UNAVAILABLE, RATE_LIMIT }

class ArchiveFailure(val kind: ArchiveErrorKind, val retryAfterSeconds: Long? = null) : Exception(kind.name)
