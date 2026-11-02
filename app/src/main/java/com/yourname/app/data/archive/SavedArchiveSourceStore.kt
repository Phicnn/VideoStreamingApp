package com.yourname.app.data.archive

import android.content.Context
import android.content.SharedPreferences

class SavedArchiveSourceStore internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("archive_source", Context.MODE_PRIVATE))

    fun getSavedUrl(): String? {
        // A legacy or corrupted preference can have a different type; reads never rewrite it.
        val saved = preferences.all["last_source"] as? String ?: return null
        if (saved.length !in 1..2048) return null
        return if (ArchiveSource.classify(saved) == ArchiveSourceMatch.SUPPORTED) ArchiveSource.CANONICAL_URL else null
    }

    fun save(): Result<Unit> = runCatching {
        check(preferences.edit().putString("last_source", ArchiveSource.CANONICAL_URL).commit()) { "Source could not be persisted" }
    }

    fun remove(): Result<Unit> = runCatching {
        check(preferences.edit().remove("last_source").commit()) { "Source removal could not be persisted" }
    }
}
