package com.beswatch.app.data.playability

/**
 * Thread-safe, bounded, in-memory playability evidence.
 *
 * Records are process-scoped; an optional persisted layer can restore verified evidence on the next
 * process start. Every accessor is synchronous and guarded by one lock so the UI, the verification
 * workers and the persister can share it safely.
 *
 * Only [record] notifies [onDirty]; [restore] (hydration), [prune] and [removeSource] are maintenance
 * operations that must not schedule a persist of their own.
 */
class PlayabilityStore(
    private val capacity: Int = DEFAULT_CAPACITY,
    private val onDirty: (() -> Unit)? = null
) {
    init { require(capacity > 0) { "Capacity must be positive" } }

    private data class Key(val sourceKey: String, val contentKey: String)

    private val lock = Any()
    private val records = LinkedHashMap<Key, PlayabilityRecord>(capacity, 0.75f, true)

    fun record(record: PlayabilityRecord) {
        insert(record)
        onDirty?.invoke()
    }

    /** Hydration path: restores evidence without marking the store dirty. */
    internal fun restore(record: PlayabilityRecord) = insert(record)

    private fun insert(record: PlayabilityRecord) {
        synchronized(lock) {
            records[Key(record.sourceKey, record.contentKey)] = record
            if (records.size > capacity) {
                val iterator = records.entries.iterator()
                while (records.size > capacity && iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                }
            }
        }
    }

    /** A point-in-time copy for the persister; never a live view. */
    fun snapshot(): List<PlayabilityRecord> = synchronized(lock) { records.values.toList() }

    /** Raw record for diagnostics only; it is never proof unless [isFresh] says so. */
    fun get(sourceKey: String, contentKey: String): PlayabilityRecord? =
        synchronized(lock) { records[Key(sourceKey, contentKey)] }

    fun isFresh(sourceKey: String, contentKey: String, nowMillis: Long): Boolean =
        get(sourceKey, contentKey)?.isFresh(nowMillis) == true

    /** True when the stored outcome is a completed failure; a re-probe is not new evidence. */
    fun isFailed(sourceKey: String, contentKey: String): Boolean =
        synchronized(lock) { records[Key(sourceKey, contentKey)]?.state == PlayabilityState.FAILED }

    /** The only safe accessor for a playback decision: expired or failed evidence yields null. */
    fun fresh(sourceKey: String, contentKey: String, nowMillis: Long): PlayabilityRecord? =
        get(sourceKey, contentKey)?.takeIf { it.isFresh(nowMillis) }

    /**
     * Drops expired VERIFIED and UNKNOWN records. FAILED records are retained as session-local
     * "known dead" markers so a flush (stop/reconcile/source toggle) cannot make a re-probe look like
     * new evidence. They are bounded by the same LRU [capacity] as every other record, never satisfy
     * [isFresh], and are never persisted.
     */
    fun prune(nowMillis: Long): Int = synchronized(lock) {
        var removed = 0
        val iterator = records.entries.iterator()
        while (iterator.hasNext()) {
            val record = iterator.next().value
            if (record.state != PlayabilityState.FAILED && !record.isFresh(nowMillis)) {
                iterator.remove()
                removed++
            }
        }
        removed
    }

    fun removeSource(sourceKey: String): Int = synchronized(lock) {
        var removed = 0
        val iterator = records.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().key.sourceKey == sourceKey) {
                iterator.remove()
                removed++
            }
        }
        removed
    }

    val size: Int get() = synchronized(lock) { records.size }

    companion object {
        const val DEFAULT_CAPACITY = 512
    }
}
