package com.beswatch.app.data.catalog

import android.content.Context
import android.util.AtomicFile
import com.beswatch.app.data.archive.SubmittedUrlHistoryStore
import com.beswatch.app.data.archive.TilvidsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest

/** Display metadata only; neither rows nor snapshots contain selection keys or playback descriptors. */
data class CatalogIndexRow(val title: String, val cover: String?, val identity: SourceContentIdentity)
data class CatalogSourceSnapshot(val sourceDigest: String, val revision: Long, val observedAt: Long,
    val provider: HomeProvider, val rows: List<CatalogIndexRow>)

/** Optional index. A metadata observation is not an availability/playability verification. */
class CatalogIndexStore internal constructor(
    private val directory: File,
    private val enabledSources: () -> List<HomeSource>,
    private val writeBody: (FileOutputStream, ByteArray) -> Unit = { output, bytes -> output.write(bytes) }
) {
    constructor(context: Context, enabledSources: () -> List<HomeSource>) : this(
        File(context.applicationContext.filesDir, "catalog_index"), enabledSources)
    private val file get() = File(directory, "metadata.json")

    /** Always filters against the current enabled registry; cannot return foreign or obsolete revisions. */
    suspend fun read(): List<CatalogSourceSnapshot> = withContext(Dispatchers.IO) {
        mutex.withLock { optional(emptyList()) { matching(readDocument(), sources()) } }
    }
    suspend fun reconcile(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock { optional(false) {
            val previous = readDocument()
            val retained = matching(previous, sources())
            if (retained.size != previous.size) write(retained)
            true
        } }
    }
    suspend fun capture(source: HomeSource, items: List<HomeSourceItem>, observedAt: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock { optional(false) {
            require(observedAt >= 0 && source.revision >= 0)
            val enabled = sources()
            if (source !in enabled) return@optional false
            val previous = matching(readDocument(), enabled)
            val digest = digest(source.key)
            if (previous.any { it.sourceDigest == digest && it.observedAt > observedAt }) return@optional false
            val provider = ContentProvider.valueOf(source.provider.name)
            val rows = items.take(MAX_ROWS_PER_SOURCE).map { item ->
                require(item.identity.provider == provider)
                // Cap before allocating normalization buffers; do not split a final surrogate pair.
                val bounded = item.title.take(MAX_TITLE).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
                val title = bounded.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim()
                require(title.isNotEmpty())
                CatalogIndexRow(title, safeCover(item.poster, item.identity), item.identity)
            }
            val snapshot = CatalogSourceSnapshot(digest, source.revision, observedAt, source.provider, rows)
            // Re-read immediately before the commit boundary; Registry and files have no cross-store transaction.
            val latest = sources()
            if (source !in latest) return@optional false
            write(matching(previous.filterNot { it.sourceDigest == digest } + snapshot, latest))
            source in sources()
        } }
    }
    private fun sources(): List<HomeSource> = enabledSources().also { rows ->
        require(rows.size <= HomeSources.MAX_SOURCES && rows.distinctBy { it.key }.size == rows.size)
        require(rows.all { it.revision >= 0 })
    }
    private fun matching(rows: List<CatalogSourceSnapshot>, enabled: List<HomeSource>): List<CatalogSourceSnapshot> {
        val allowed = enabled.associateBy { digest(it.key) }
        return rows.filter { row -> allowed[row.sourceDigest]?.let { it.revision == row.revision && it.provider == row.provider } == true }
    }
    private suspend fun <T> optional(fallback: T, operation: suspend () -> T): T = try {
        currentCoroutineContext().ensureActive(); operation()
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { fallback }

    private suspend fun readDocument(): List<CatalogSourceSnapshot> {
        currentCoroutineContext().ensureActive()
        if (!file.exists() && !File(file.path + ".bak").exists()) return emptyList()
        val body = AtomicFile(file).openRead().use { input ->
            require(input.channel.size() <= MAX_BYTES)
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer, 0, minOf(buffer.size, MAX_BYTES + 1 - output.size()))
                if (count < 0) break
                output.write(buffer, 0, count)
                require(output.size() <= MAX_BYTES)
            }
            output.toByteArray()
        }
        val json = JSONObject(body.toString(Charsets.UTF_8))
        require(json.get("version") == 1)
        val snapshots = json.getJSONArray("sources")
        require(snapshots.length() <= HomeSources.MAX_SOURCES)
        val decoded = (0 until snapshots.length()).map { index ->
            val source = snapshots.getJSONObject(index)
            val digest = text(source, "digest", 64).also { require(Regex("[a-f0-9]{64}").matches(it)) }
            val revision = number(source, "revision")
            val observed = number(source, "observedAt")
            val provider = HomeProvider.valueOf(text(source, "provider", 16))
            val rows = source.getJSONArray("rows")
            require(rows.length() <= MAX_ROWS_PER_SOURCE)
            val entries = (0 until rows.length()).map { rowIndex ->
                val row = rows.getJSONObject(rowIndex)
                val title = text(row, "title", MAX_TITLE).also { require(it.isNotBlank() && it.none(Char::isISOControl)) }
                val identity = decodeIdentity(row.getJSONObject("identity"), provider)
                val cover = nullableText(row, "cover", MAX_COVER)
                require(cover == null || safeCover(cover, identity) == cover)
                CatalogIndexRow(title, cover, identity)
            }
            CatalogSourceSnapshot(digest, revision, observed, provider, entries)
        }
        require(decoded.distinctBy { it.sourceDigest }.size == decoded.size)
        return decoded
    }
    private fun decodeIdentity(json: JSONObject, provider: HomeProvider): SourceContentIdentity {
        val local = nullableText(json, "localId", 200)
        val kind = ContentKind.valueOf(text(json, "kind", 16))
        val identity = when (provider) {
            HomeProvider.ARCHIVE -> requireNotNull(local?.let(SourceContentIdentity::archiveFeatureFilm))
            HomeProvider.TILVIDS -> requireNotNull(local?.let(SourceContentIdentity::tilvids))
            HomeProvider.M3U, HomeProvider.HLS -> { require(local == null); SourceContentIdentity.pending(ContentProvider.valueOf(provider.name)) }
            HomeProvider.WEB -> error("WEB sources have no catalogue identity")
        }
        require(identity.kind == kind && identity.providerLocalId == local)
        val content = json.opt("content")
        if (content == null || content == JSONObject.NULL) { require(identity.content == null); return identity }
        require(content is JSONObject && kind != ContentKind.UNKNOWN)
        val namespace = text(content, "namespace", 100)
        val value = text(content, "value", 200)
        if (namespace == identity.content?.id?.namespace) {
            require(value == identity.content?.id?.value)
            return identity
        }
        val suffix = "." + kind.name.lowercase(java.util.Locale.ROOT)
        require(namespace.startsWith("external.") && namespace.endsWith(suffix))
        val shared = ContentIdentity.shared(namespace.removePrefix("external.").removeSuffix(suffix), value, kind)
        require(shared.id.namespace == namespace)
        return identity.linkShared(shared)
    }
    private fun text(json: JSONObject, key: String, limit: Int): String = (json.get(key) as? String)?.also { require(it.length in 1..limit) }
        ?: error("Invalid metadata field")
    private fun nullableText(json: JSONObject, key: String, limit: Int): String? = if (json.isNull(key)) null else text(json, key, limit)
    private fun number(json: JSONObject, key: String): Long {
        val value = json.get(key) as? Number ?: error("Invalid metadata number")
        return value.toLong().also { require(it >= 0 && value.toDouble() == it.toDouble()) }
    }
    private suspend fun write(snapshots: List<CatalogSourceSnapshot>) {
        require(snapshots.size <= HomeSources.MAX_SOURCES)
        val rows = JSONArray()
        snapshots.forEach { snapshot ->
            val entries = JSONArray()
            snapshot.rows.forEach { row ->
                val identity = JSONObject().put("kind", row.identity.kind.name).put("localId", row.identity.providerLocalId ?: JSONObject.NULL)
                row.identity.content?.let { identity.put("content", JSONObject().put("namespace", it.id.namespace).put("value", it.id.value)) }
                entries.put(JSONObject().put("title", row.title).put("cover", row.cover ?: JSONObject.NULL).put("identity", identity))
            }
            rows.put(JSONObject().put("digest", snapshot.sourceDigest).put("revision", snapshot.revision).put("observedAt", snapshot.observedAt)
                .put("provider", snapshot.provider.name).put("rows", entries))
        }
        val bytes = JSONObject().put("version", 1).put("sources", rows).toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES)
        currentCoroutineContext().ensureActive()
        check(directory.isDirectory || directory.mkdirs())
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            writeBody(output, bytes)
            currentCoroutineContext().ensureActive()
            atomic.finishWrite(output)
            // AtomicFile can log a failed rename without throwing; do not report that as persisted.
            check(!File(file.path + ".new").exists() && file.length() == bytes.size.toLong())
            check(file.inputStream().use { it.readBytes().contentEquals(bytes) })
        } catch (failure: Exception) { atomic.failWrite(output); throw failure }
    }
    internal companion object {
        const val MAX_BYTES = 512 * 1024
        /** The 512 KiB file budget assumes at most ten rows per source; do not raise this bound. */
        const val MAX_ROWS_PER_SOURCE = 10
        const val MAX_TITLE = 240
        const val MAX_COVER = 2048
        private val mutex = Mutex()
        fun digest(key: String): String = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        /** Only public provider artwork paths are persisted; untrusted playlist logos remain fresh-memory-only. */
        private fun safeCover(value: String?, identity: SourceContentIdentity): String? {
            val safe = value?.takeIf { it.length <= MAX_COVER }?.let(SubmittedUrlHistoryStore::persistableCover) ?: return null
            val uri = URI(safe)
            if (!uri.scheme.equals("https", true)) return null
            return when (identity.provider) {
                ContentProvider.ARCHIVE -> safe.takeIf { it == "https://archive.org/services/img/" + identity.providerLocalId }
                ContentProvider.TILVIDS -> safe.takeIf {
                    TilvidsRepository.thumbnailUrl(it) == it && Regex("/(?:lazy-)?static/thumbnails/[A-Za-z0-9_-]{1,160}\\.(?:jpg|jpeg|png|webp)").matches(uri.path.orEmpty())
                }
                else -> null
            }
        }
    }
}
