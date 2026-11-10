package com.yourname.app.data.playability

import android.content.Context
import android.util.AtomicFile
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.data.catalog.HomeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The persistence seam of the catalogue evidence. Optional: a coordinator built without one keeps
 * today's process-only behaviour.
 */
interface PlayabilityPersister {
    /** Restores the persisted VERIFIED records exactly once per process, off the main thread. */
    suspend fun hydrateOnce(store: PlayabilityStore, now: Long)

    /** Marks the in-memory evidence as needing a coalesced write. */
    fun markDirty()

    /** Explicit, non-blocking flush (shelf stop / registry reconcile). */
    fun flushAsync()

    /** Awaited flush; returns false instead of throwing on any write failure. */
    suspend fun flush(): Boolean
}

/**
 * Bounded, versioned, app-private evidence cache, modelled on [com.yourname.app.data.catalog.CatalogIndexStore].
 *
 * Only {sha256(sourceKey), revision, provider, contentKey, checkedAtMillis, evidence} is written, and
 * only for VERIFIED records. The TTL is derived at hydrate time from [PlayabilityTtl], never stored,
 * so a forged file cannot stretch an evidence window. A failed read or write fails closed: nothing is
 * trusted and the previous bytes stay untouched.
 */
class PlayabilityEvidenceStore internal constructor(
    private val directory: File,
    private val enabledSources: () -> List<HomeSource>,
    private val writeBody: (FileOutputStream, ByteArray) -> Unit = { output, bytes -> output.write(bytes) },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val coalesceMillis: Long = COALESCE_MILLIS,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : PlayabilityPersister {

    constructor(context: Context, enabledSources: () -> List<HomeSource>) :
        this(File(context.applicationContext.filesDir, "playability"), enabledSources)

    private val file get() = File(directory, "evidence.json")
    private val hydrateMutex = Mutex()
    private val flushMutex = Mutex()
    @Volatile private var hydrated = false
    @Volatile private var store: PlayabilityStore? = null
    private val dirty = AtomicBoolean(false)
    private val scheduleLock = Any()
    private var scheduled: Job? = null

    /** Number of hydrate reads attempted; one per process, zero on activity recreation. */
    @Volatile internal var hydrateReads: Int = 0
        private set

    fun attach(store: PlayabilityStore) { this.store = store }

    override suspend fun hydrateOnce(store: PlayabilityStore, now: Long) {
        if (hydrated) return
        hydrateMutex.withLock {
            if (hydrated) return
            withContext(Dispatchers.IO) { restore(store, now) }
            hydrated = true
        }
    }

    override fun markDirty() {
        dirty.set(true)
        synchronized(scheduleLock) {
            if (scheduled?.isActive == true) return
            scheduled = scope.launch {
                delay(coalesceMillis)
                val written = flushInternal()
                synchronized(scheduleLock) { scheduled = null }
                // A failed write waits for the next explicit flush/record instead of retrying in a loop.
                if (written && dirty.get()) markDirty()
            }
        }
    }

    override fun flushAsync() { scope.launch { flushInternal() } }

    override suspend fun flush(): Boolean = flushInternal()

    private suspend fun flushInternal(): Boolean = flushMutex.withLock {
        val store = store ?: return@withLock true
        try {
            val enabled = enabledSources()
            if (enabled.isEmpty()) {
                // The user removed every source: the cache must not outlive them.
                dirty.set(false)
                delete()
                return@withLock true
            }
            // A clean store needs no write; stop/reconcile can flush without touching the disk.
            if (!dirty.getAndSet(false)) return@withLock true
            val now = nowMillis()
            store.prune(now)
            val allowed = enabled.associateBy { it.key }
            store.snapshot().map { it.sourceKey }.distinct().filter { it !in allowed }
                .forEach { store.removeSource(it) }
            val persistable = store.snapshot()
                .filter { it.state == PlayabilityState.VERIFIED && it.evidence != null }
                .mapNotNull { record ->
                    allowed[record.sourceKey]
                        ?.takeIf { it.provider == record.provider }
                        ?.let { source -> record to source }
                }
                .sortedBy { it.first.checkedAtMillis }
            val bytes = encode(persistable)
            if (bytes == null) {
                // The snapshot cannot be represented within the format's bounds; refuse and keep
                // the previous file instead of writing a document the reader would reject.
                dirty.set(true)
                return@withLock false
            }
            write(bytes)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Retry on the next dirty signal; gating must never depend on a successful write.
            dirty.set(true)
            false
        }
    }

    private fun restore(store: PlayabilityStore, now: Long) {
        hydrateReads++
        val enabled = runCatching(enabledSources).getOrDefault(emptyList())
        if (enabled.isEmpty()) return
        val body = readBounded() ?: return
        if (body.isEmpty()) return
        val restored = try {
            decode(body, enabled, now)
        } catch (_: Exception) {
            emptyList()
        }
        // Oldest first: the LRU then holds the newest evidence last, so it cannot evict fresh records.
        restored.sortedBy { it.checkedAtMillis }.forEach(store::restore)
    }

    private fun readBounded(): ByteArray? {
        val backup = File(file.path + ".bak")
        if (!file.exists() && !backup.exists()) return null
        return try {
            AtomicFile(file).openRead().use { input ->
                require(input.channel.size() <= MAX_BYTES)
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer, 0, minOf(buffer.size, MAX_BYTES + 1 - output.size()))
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    require(output.size() <= MAX_BYTES)
                }
                output.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decode(body: ByteArray, enabled: List<HomeSource>, now: Long): List<PlayabilityRecord> {
        val json = JSONObject(body.toString(Charsets.UTF_8))
        require(json.get("version") == 1)
        val records = json.getJSONArray("records")
        require(records.length() <= MAX_RECORDS)
        val byDigest = enabled.associateBy { digest(it.key) }
        val restored = ArrayList<PlayabilityRecord>(records.length())
        for (index in 0 until records.length()) {
            val row = records.getJSONObject(index)
            val source = byDigest[text(row, "source", 64).also { require(HEX.matches(it)) }] ?: continue
            if (number(row, "revision") > source.revision) continue
            val provider = HomeProvider.valueOf(text(row, "provider", 16))
            if (provider != source.provider) continue
            val checkedAt = number(row, "checkedAt")
            val evidence = PlayabilityEvidence.valueOf(text(row, "evidence", 16))
            val content = text(row, "content", MAX_CONTENT_KEY)
            val record = PlayabilityRecord(source.key, provider, content, PlayabilityState.VERIFIED,
                evidence, checkedAt, PlayabilityTtl.of(provider))
            // `isFresh` already rejects every future-dated record; no separate skew branch is needed.
            if (!record.isFresh(now)) continue
            restored += record
        }
        return restored
    }

    /** Internal so the byte/record bounds can be exercised at the seam without a pathological store. */
    internal fun encode(records: List<Pair<PlayabilityRecord, HomeSource>>): ByteArray? {
        // The format owns the content-key bound: skip an unrepresentable key rather than write a
        // document the reader would reject wholesale. Every length-valid key is kept, so skipping
        // one bad record cannot hide a valid record.
        val representable = records.filter { (record, _) ->
            record.contentKey.length in 1..MAX_CONTENT_KEY
        }
        // Keep the newest MAX_RECORDS so a snapshot that outgrew the store's capacity can never
        // produce a file the reader refuses wholesale.
        val selected = if (representable.size > MAX_RECORDS) representable.takeLast(MAX_RECORDS) else representable
        val array = JSONArray()
        selected.forEach { (record, source) ->
            array.put(JSONObject()
                .put("source", digest(source.key))
                .put("revision", source.revision)
                .put("provider", record.provider.name)
                .put("content", record.contentKey)
                .put("checkedAt", record.checkedAtMillis)
                .put("evidence", record.evidence!!.name))
        }
        val bytes = JSONObject().put("version", 1).put("records", array)
            .toString().toByteArray(Charsets.UTF_8)
        return if (bytes.size <= MAX_BYTES) bytes else null
    }

    private suspend fun write(bytes: ByteArray) {
        // `encode` is the single byte-bound guard; every caller receives an already bounded snapshot.
        currentCoroutineContext().ensureActive()
        check(directory.isDirectory || directory.mkdirs())
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            writeBody(output, bytes)
            currentCoroutineContext().ensureActive()
            // Verify the staged bytes before the commit boundary: a short write must abort here so
            // failWrite can restore the previous snapshot instead of committing a broken file.
            check(File(file.path + ".new").length() == bytes.size.toLong())
            atomic.finishWrite(output)
            // AtomicFile can log a failed rename without throwing; do not report that as persisted.
            check(!File(file.path + ".new").exists() && file.length() == bytes.size.toLong())
            check(file.inputStream().use { it.readBytes().contentEquals(bytes) })
        } catch (failure: Exception) {
            atomic.failWrite(output)
            throw failure
        }
    }

    private fun delete() {
        runCatching { File(file.path + ".bak").delete() }
        runCatching { file.delete() }
    }

    private fun text(json: JSONObject, key: String, limit: Int): String =
        (json.get(key) as? String)?.also { require(it.length in 1..limit) } ?: error("Invalid evidence field")

    private fun number(json: JSONObject, key: String): Long {
        val value = json.get(key) as? Number ?: error("Invalid evidence number")
        return value.toLong().also { require(it >= 0 && value.toDouble() == it.toDouble()) }
    }

    private fun digest(key: String): String = MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    internal companion object {
        const val MAX_RECORDS = 512
        const val MAX_BYTES = 128 * 1024
        const val MAX_CONTENT_KEY = 200
        const val COALESCE_MILLIS = 1_000L
        private val HEX = Regex("[0-9a-f]{64}")
    }
}
