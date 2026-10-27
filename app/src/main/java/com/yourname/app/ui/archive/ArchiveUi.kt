package com.yourname.app.ui.archive

import android.content.Context
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveFailure

internal const val EXTRA_ARCHIVE_IDENTIFIER = "com.yourname.app.archive.IDENTIFIER"

internal fun Context.archiveError(failure: ArchiveFailure): String = getString(when (failure.kind) {
    ArchiveErrorKind.ACCESS -> R.string.archive_error_access
    ArchiveErrorKind.NETWORK -> R.string.archive_error_network
    ArchiveErrorKind.TIMEOUT -> R.string.archive_error_timeout
    ArchiveErrorKind.PARSE -> R.string.archive_error_parse
    ArchiveErrorKind.UNAVAILABLE -> R.string.archive_error_unavailable
    ArchiveErrorKind.RATE_LIMIT -> R.string.archive_error_rate_limit
})
