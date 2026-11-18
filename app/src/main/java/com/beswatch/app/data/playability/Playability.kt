package com.beswatch.app.data.playability

import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.catalog.HomeProvider

/** UNKNOWN means no probe has completed; it is never implicitly playable. */
enum class PlayabilityState { UNKNOWN, VERIFIED, FAILED }

/**
 * Deliberately no metadata/analysis member: only an actual media or manifest probe can record proof.
 * A catalogue result, a search response or an M3U line merely selects a candidate URL; on its own it
 * can never produce a VERIFIED record.
 */
enum class PlayabilityEvidence { STREAM_PROBE, MANIFEST_PROBE }

data class PlayabilityRecord(
    val sourceKey: String,
    val provider: HomeProvider,
    val contentKey: String,
    val state: PlayabilityState,
    val evidence: PlayabilityEvidence?,
    val checkedAtMillis: Long,
    val ttlMillis: Long,
    val failure: ArchiveErrorKind? = null,
    /** Only a RATE_LIMIT result carries the provider's Retry-After so a shelf can arm its cooldown. */
    val retryAfterSeconds: Long? = null
) {
    /**
     * A record may justify playback only while it is VERIFIED, carries probe evidence, has a real
     * (non-future) timestamp and has not reached its per-provider TTL. Expired evidence is treated
     * exactly like no evidence; callers must never fall back to the raw record.
     */
    fun isFresh(nowMillis: Long): Boolean =
        state == PlayabilityState.VERIFIED &&
            evidence != null &&
            checkedAtMillis in 0..nowMillis &&
            nowMillis - checkedAtMillis < ttlMillis
}

/**
 * Provisional, per-provider validity windows. The product design explicitly leaves the TTL policy
 * undecided, so these values are placeholders that the later availability policy can replace.
 */
object PlayabilityTtl {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    /** Archive item identifiers are durable; only file availability can change, so a daily window is enough. */
    private const val ARCHIVE = 24 * HOUR
    /** Tilvids detail resolves to CDN file/playlist links that are stable for hours, not days. */
    private const val TILVIDS = 6 * HOUR
    /** User playlists often carry short-lived signed stream URLs; re-check twice an hour. */
    private const val M3U = 30 * MINUTE
    /** A bare HLS manifest URL is the most volatile evidence; re-check it most often. */
    private const val HLS = 15 * MINUTE

    fun of(provider: HomeProvider): Long = when (provider) {
        HomeProvider.ARCHIVE -> ARCHIVE
        HomeProvider.TILVIDS -> TILVIDS
        HomeProvider.M3U -> M3U
        HomeProvider.HLS -> HLS
        // WEB is not a playable provider in Stage 2; zero TTL can never justify playback.
        HomeProvider.WEB -> 0L
    }
}
