package com.beswatch.app.data.playback

import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.Closeable

/** Android authority deadlines include sleep. SDK 0 is the host-only, unmocked JVM fixture. */
internal fun scopedElapsedRealtime(): Long =
    if (Build.VERSION.SDK_INT == 0) System.nanoTime() / 1_000_000 else SystemClock.elapsedRealtime()

/** One registration incarnation. Terminal state is irreversible, even if the wall clock rolls back. */
internal class ScopedAuthorityState(
    val lease: ScopedAuthorityLease,
    nowMillis: Long,
    private val elapsedMillis: () -> Long,
) {
    private val lock = Any()
    private val deadline = elapsedMillis().let { elapsed ->
        val lifetime = (lease.expiresAtMillis - nowMillis).coerceAtLeast(0)
        if (elapsed > Long.MAX_VALUE - lifetime) Long.MAX_VALUE else elapsed + lifetime
    }
    private var invalid = false
    private val listeners = linkedMapOf<Any, () -> Unit>()

    fun remainingMillis(): Long = (deadline - elapsedMillis()).coerceAtLeast(0)

    fun live(nowMillis: Long): Boolean {
        if (nowMillis >= lease.expiresAtMillis || remainingMillis() == 0L) invalidate()
        return synchronized(lock) { !invalid }
    }

    fun invalidate() {
        val callbacks = synchronized(lock) {
            if (invalid) return
            invalid = true
            listeners.values.toList().also { listeners.clear() }
        }
        // Never execute consumers under a registry/state lock. One failed consumer cannot mask others.
        callbacks.forEach { runCatching(it) }
    }

    fun observe(callback: () -> Unit): Closeable {
        val key = Any()
        val terminal = synchronized(lock) {
            if (invalid) true else { listeners[key] = callback; false }
        }
        if (terminal) callback()
        return Closeable { synchronized(lock) { listeners.remove(key) }; Unit }
    }
}

/**
 * A disposable watcher, independent of network reads, playback confirmation and pause state.
 * No polling: a single delayed task rechecks the fixed elapsedRealtime deadline. Early delivery is
 * rescheduled, never treated as an extension. Closing suppresses even already queued callbacks.
 *
 * Timing: registry invalidation marks authority terminal synchronously and invokes consumers outside
 * locks; expiry is dispatched at/after the monotonic deadline. Player/UI work must be marshalled to
 * its application looper by the consumer. Neither dispatcher nor application-looper latency has a
 * hard real-time bound; already transmitted bytes/decoded frames cannot be recalled.
 */
class ScopedSessionLifecycle internal constructor(
    private val state: ScopedAuthorityState,
    private val nowMillis: () -> Long,
    private val onInvalidated: () -> Unit,
    private val schedule: (Long, () -> Unit) -> Closeable = { millis, action ->
        val job = CoroutineScope(Dispatchers.Default).launch { delay(millis); action() }
        Closeable { job.cancel() }
    },
) : Closeable {
    private val lock = Any()
    private var closed = false
    private var observation: Closeable? = null
    private var timer: Closeable? = null

    init {
        val subscription = state.observe(::invalidate)
        synchronized(lock) {
            if (closed) subscription.close() else observation = subscription
        }
        arm()
    }

    fun live(): Boolean = synchronized(lock) { !closed } && state.live(nowMillis())

    private fun arm() {
        if (!state.live(nowMillis())) return
        synchronized(lock) {
            if (closed) return
            timer = schedule(state.remainingMillis()) {
                if (state.live(nowMillis())) arm()
            }
        }
    }

    private fun invalidate() {
        if (dispose()) onInvalidated()
    }

    private fun dispose(): Boolean {
        val resources = synchronized(lock) {
            if (closed) return false
            closed = true
            listOfNotNull(observation, timer).also { observation = null; timer = null }
        }
        resources.forEach { it.close() }
        return true
    }

    override fun close() { dispose() }
}
