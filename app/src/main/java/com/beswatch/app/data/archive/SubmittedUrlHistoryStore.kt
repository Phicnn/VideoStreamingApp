package com.beswatch.app.data.archive

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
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
        synchronized(lock) { write((listOf(valid) + read().filterNot { it == valid }).take(10)) }
    }
    fun remove(url: String): Result<Unit> = runCatching { synchronized(lock) { write(read().filterNot { it == url }) } }
    fun covers(): Map<String, String> = synchronized(lock) {
        val pages = read().toSet()
        readCovers().filter { (source, _) -> source in pages }
    }
    private fun readCovers(): Map<String, String> = runCatching {
        val json = JSONObject(preferences.all["covers"] as? String ?: return@runCatching emptyMap<String, String>())
        json.keys().asSequence().mapNotNull { source ->
            val cover = persistableCover(json.opt(source) as? String)
            if (cover == null || validUrl(source) == null || TilvidsRepository.supports(source) && TilvidsRepository.thumbnailUrl(cover) == null) null
            else source to cover
        }.toMap()
    }.getOrDefault(emptyMap())
    fun rememberCover(source: String, poster: String): Result<Unit> = runCatching {
        synchronized(lock) {
            val key = requireNotNull(validUrl(source))
            val cover = requireNotNull(persistableCover(poster))
            if (TilvidsRepository.supports(key)) require(TilvidsRepository.thumbnailUrl(cover) != null)
            val pages = read()
            if (key !in pages) return@synchronized
            val covers = readCovers().filterKeys { it in pages }
            if (key in covers) return@synchronized
            check(preferences.edit().putString("covers", JSONObject(covers + (key to cover)).toString()).commit()) { "Cover could not be persisted" }
        }
    }
    private fun write(urls: List<String>) {
        check(preferences.edit().putString("pages", JSONArray(urls).toString())
            .putString("covers", JSONObject(readCovers().filterKeys { it in urls }).toString()).commit()) { "History could not be persisted" }
    }
    companion object {
        private val lock = Any()
        internal fun persistableCover(value: String?): String? = value?.let { validUrl(it) }?.takeIf {
            val uri = URI(it)
            uri.rawQuery == null && uri.rawFragment == null
        }
        fun validUrl(value: String): String? = runCatching {
            val text = value.trim()
            require(text.length in 1..8192)
            val uri = URI(text)
            require(uri.scheme?.lowercase() in listOf("http", "https") && !uri.host.isNullOrBlank() && uri.rawUserInfo == null && uri.port in -1..65535 && uri.port != 0)
            text
        }.getOrNull()
    }
}
