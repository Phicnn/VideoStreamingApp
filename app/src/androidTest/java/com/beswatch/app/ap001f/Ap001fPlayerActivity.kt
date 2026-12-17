package com.beswatch.app.ap001f

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.data.playback.ScopedSessionLifecycle
import com.beswatch.app.data.playback.ScopedTransportPolicy
import com.beswatch.app.player.PolicyDataSourceFactory
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * AP-001F device-validation observation subclass for [ArchivePlayerActivity].
 *
 * No production behaviour is added or relaxed: every override calls the real super
 * implementation and only records which seam the production code actually selected
 * (the resolved DataSource factory and the scoped-authority watcher). The player itself is
 * observed through the existing public PlayerView.player reference, not a new hook.
 */
@OptIn(UnstableApi::class)
class Ap001fPlayerActivity : ArchivePlayerActivity() {
    val factoryCalls = AtomicInteger()
    val authorityWatchRegistrations = AtomicInteger()
    val authorityInvalidations = AtomicInteger()
    val lastPlayback = AtomicReference<ResolvedPlayback?>(null)
    @Volatile var lastInvalidationElapsedMs: Long = 0L
    @Volatile var lastFactoryScopeLive: Boolean? = null

    override fun createResolvedDataSourceFactory(playback: ResolvedPlayback): PolicyDataSourceFactory {
        factoryCalls.incrementAndGet()
        lastPlayback.set(playback)
        lastFactoryScopeLive = playback.transportPolicy?.live()
        return super.createResolvedDataSourceFactory(playback)
    }

    override fun watchScopedAuthority(
        policy: ScopedTransportPolicy,
        onInvalidated: () -> Unit,
    ): ScopedSessionLifecycle {
        authorityWatchRegistrations.incrementAndGet()
        return super.watchScopedAuthority(policy) {
            lastInvalidationElapsedMs = SystemClock.elapsedRealtime()
            authorityInvalidations.incrementAndGet()
            onInvalidated()
        }
    }

    companion object {
        /** Only an intent carrying this marker is substituted, so no other launch changes class. */
        const val EXTRA_SUBCLASS = "com.beswatch.app.ap001f.SUBCLASS"
    }
}
