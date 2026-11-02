package com.yourname.app.data.archive

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.net.URI

class SubmittedUrlHistoryStore internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("submitted_url_history", Context.MODE_PRIVATE))
    fun read(): List<String> {
        val raw = preferences.all["pages"] ?: return emptyList()
        check(raw is String) { "History unreadable" }
        val array = JSONArray(raw)
        return (0 until array.length()).map { array.getString(it) }.filter { validUrl(it) != null }.distinct().take(10)
    }
    fun add(url: String): Result<Unit> = runCatching {
        val valid = requireNotNull(validUrl(url))
        write((listOf(valid) + read().filterNot { it == valid }).take(10))
    }
    fun remove(url: String): Result<Unit> = runCatching { write(read().filterNot { it == url }) }
    private fun write(urls: List<String>) {
        check(preferences.edit().putString("pages", JSONArray(urls).toString()).commit()) { "History could not be persisted" }
    }
    companion object {
        fun validUrl(value: String): String? = runCatching {
            val text = value.trim()
            require(text.length in 1..8192)
            val uri = URI(text)
            require(uri.scheme?.lowercase() in listOf("http", "https") && !uri.host.isNullOrBlank() && uri.rawUserInfo == null && uri.port in -1..65535 && uri.port != 0)
            text
        }.getOrNull()
    }
}
