package com.yourname.app.data.archive

import android.content.Context
import android.graphics.Bitmap
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest

/** Descriptive fields only. This type deliberately cannot grant playback eligibility. */
data class ArchiveDetailsSnapshot(val entry: ArchiveEntry, val summary: String?, val runtime: String?, val license: String?) {
    companion object {
        fun from(details: ArchiveDetails) = ArchiveDetailsSnapshot(details.entry, details.summary, details.runtime, details.license)
    }
}

/** Optional bounded app-private display cache; never stores media descriptors or progress. */
class ArchiveDetailsSnapshotStore internal constructor(private val directory: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "archive_details_snapshots"))

    suspend fun load(identifier: String): ArchiveDetailsSnapshot? {
        if (!ArchiveSource.validIdentifier(identifier)) return null
        return withContext(Dispatchers.IO) { synchronized(lock) { runCatching {
            val bytes = read(file(identifier, "json"), MAX_METADATA_BYTES) ?: return@runCatching null
            val json = JSONObject(bytes.toString(Charsets.UTF_8))
            require(json.get("identifier") == identifier)
            fun field(key: String, limit: Int): String? {
                val value = json.opt(key)
                if (value == null || value == JSONObject.NULL) return null
                require(value is String && value.length <= limit)
                return value
            }
            val title = requireNotNull(field("title", 240)).also { require(it.isNotBlank()) }
            ArchiveDetailsSnapshot(ArchiveEntry(identifier, title, field("date", 64)), field("summary", 6000), field("runtime", 64), field("license", 512))
        }.getOrNull() } }
    }

    suspend fun save(details: ArchiveDetails): Boolean {
        val id = details.entry.identifier
        if (!ArchiveSource.validIdentifier(id) || details.entry.title.isBlank()) return false
        return withContext(Dispatchers.IO) { synchronized(lock) { runCatching {
            val json = JSONObject().put("identifier", id).put("title", details.entry.title.take(240))
                .put("date", details.entry.date?.take(64)).put("summary", details.summary?.take(6000))
                .put("runtime", details.runtime?.take(64)).put("license", details.license?.take(512))
            val bytes = json.toString().toByteArray(Charsets.UTF_8)
            require(bytes.size <= MAX_METADATA_BYTES)
            write(file(id, "json"), bytes)
            prune()
            true
        }.getOrDefault(false) } }
    }

    suspend fun loadCover(identifier: String): Bitmap? {
        if (!ArchiveSource.validIdentifier(identifier)) return null
        return withContext(Dispatchers.IO) { synchronized(lock) { runCatching {
            val bytes = read(file(identifier, "png"), MAX_COVER_BYTES) ?: return@runCatching null
            ArchiveThumbnailLoader().decode(bytes)
        }.getOrNull() } }
    }

    suspend fun saveCover(identifier: String, bitmap: Bitmap): Boolean {
        if (!ArchiveSource.validIdentifier(identifier) || bitmap.isRecycled || bitmap.width !in 1..512 || bitmap.height !in 1..512 ||
            bitmap.allocationByteCount > 512 * 512 * 4) return false
        return withContext(Dispatchers.IO) { synchronized(lock) { runCatching {
            val bytes = ByteArrayOutputStream()
            val bounded = object : OutputStream() {
                override fun write(value: Int) { if (bytes.size() == MAX_COVER_BYTES) throw IOException("Cover too large"); bytes.write(value) }
                override fun write(buffer: ByteArray, offset: Int, length: Int) {
                    if (bytes.size() + length > MAX_COVER_BYTES) throw IOException("Cover too large")
                    bytes.write(buffer, offset, length)
                }
            }
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bounded))
            require(bytes.size() in 1..MAX_COVER_BYTES)
            write(file(identifier, "png"), bytes.toByteArray())
            prune()
            true
        }.getOrDefault(false) } }
    }

    private fun file(identifier: String, extension: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(identifier.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(directory, "$hash.$extension")
    }
    private fun read(file: File, limit: Int): ByteArray? = AtomicFile(file).openRead().use { input ->
        if (input.channel.size() > limit) return@use null
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer, 0, minOf(buffer.size, limit + 1 - bytes.size()))
            if (count < 0) break
            bytes.write(buffer, 0, count)
            if (bytes.size() > limit) return@use null
        }
        bytes.toByteArray()
    }
    private fun write(file: File, bytes: ByteArray) {
        check(directory.isDirectory || directory.mkdirs())
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try { output.write(bytes); atomic.finishWrite(output) }
        catch (failure: Exception) { atomic.failWrite(output); throw failure }
    }
    private fun prune() {
        val root = directory.canonicalFile
        val groups = directory.listFiles().orEmpty().filter {
            it.isFile && it.canonicalFile.parentFile == root && owned.matches(it.name)
        }.groupBy { it.name.substringBefore('.') }.values.sortedBy { files -> files.maxOf { it.lastModified() } }.toMutableList()
        var size = groups.sumOf { files -> files.sumOf { it.length() } }
        var count = groups.size
        for (oldest in groups) {
            if (count <= MAX_ENTRIES && size <= MAX_TOTAL_BYTES) break
            oldest.forEach { val length = it.length(); if (it.delete()) size -= length }
            if (oldest.none { it.exists() }) count--
        }
        check(count <= MAX_ENTRIES && size <= MAX_TOTAL_BYTES)
    }
    internal companion object {
        const val MAX_ENTRIES = 20
        const val MAX_METADATA_BYTES = 32 * 1024
        const val MAX_COVER_BYTES = 512 * 1024
        const val MAX_TOTAL_BYTES = 6L * 1024 * 1024
        private val owned = Regex("[a-f0-9]{64}\\.(json|png)(\\.bak|\\.new)?")
        private val lock = Any()
    }
}
