package com.beswatch.app.data.playability

import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Stable, source-scoped catalogue content keys for playability evidence.
 *
 * The key is what a record is stored under inside one source, so it must survive the cosmetic churn
 * of a catalogue refresh: a re-signed M3U entry, a cache-busted URL or a reordered playlist must keep
 * pointing at the same evidence. Query and fragment are therefore deliberately excluded from the M3U
 * identity. A signed or cache-busted URL only changes its query (`?expires=…&sig=…`), and players
 * append fragments (`#t=10`) that never identify different media; hashing them would throw away valid
 * evidence on every refresh and force a fresh network probe per row. The normalized title stays in
 * the hash because two playlist rows can deliberately share a media location while naming different
 * content, and those must not share one probe result.
 *
 * Keys are locator-free: the source's own store key already scopes a record, so a content key must
 * never embed the source URL (and its possible query token) that a persisted cache would write.
 *
 * Pure functions only: no Android and no I/O, so keys are deterministic on the JVM and on device.
 */
object PlayabilityKey {
    /**
     * A single entry's key. Repeat entries are normally resolved through [keys], which makes the
     * result collision-free for the whole list.
     */
    fun of(source: HomeSource, item: HomeSourceItem): String = when (source.provider) {
        HomeProvider.ARCHIVE -> "archive:" + providerLocalId(item, ContentProvider.ARCHIVE)
        HomeProvider.TILVIDS -> "tilvids:" + providerLocalId(item, ContentProvider.TILVIDS).lowercase(Locale.ROOT)
        HomeProvider.HLS -> "hls:"
        HomeProvider.M3U -> "m3u:" + sha256(entryIdentity(item))
        // WEB has no verified playback key in Stage 2; it must never receive playability evidence.
        HomeProvider.WEB -> "web:"
    }

    /**
     * Batch form used by the coordinator. Two entries that normalize to the same M3U identity keep
     * their first key and the later occurrences gain their list index (`…#<index>`), which is
     * deterministic for a given catalogue order and never silently shares one record.
     */
    fun keys(source: HomeSource, items: List<HomeSourceItem>): List<String> {
        val seen = HashMap<String, Int>()
        return items.mapIndexed { index, item ->
            val base = of(source, item)
            val occurrence = (seen[base] ?: 0) + 1
            seen[base] = occurrence
            if (occurrence == 1) base else base + "#" + index
        }
    }

    private fun providerLocalId(item: HomeSourceItem, provider: ContentProvider): String =
        item.identity.providerLocalId?.takeIf { item.identity.provider == provider } ?: item.id

    /** Lowercased scheme/host + path + normalized title; query and fragment are excluded. */
    private fun entryIdentity(item: HomeSourceItem): String =
        normalizedLocation(item.playbackUrl?.takeIf { it.isNotBlank() } ?: item.id) + "\n" + normalizedTitle(item.title)

    private fun normalizedLocation(raw: String): String {
        val uri = runCatching { URI(raw) }.getOrNull()
        if (uri?.scheme != null && uri.host != null) {
            return uri.scheme.lowercase(Locale.ROOT) + "://" + uri.host.lowercase(Locale.ROOT) +
                uri.rawPath.orEmpty()
        }
        return raw.substringBefore('#').substringBefore('?').trim().lowercase(Locale.ROOT)
    }

    private fun normalizedTitle(title: String): String =
        WHITESPACE.replace(title.trim(), " ").lowercase(Locale.ROOT)

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (octet in digest) {
            val bits = octet.toInt() and 0xFF
            hex.append(HEX[bits ushr 4]).append(HEX[bits and 0x0F])
        }
        return hex.toString()
    }

    private const val HEX = "0123456789abcdef"
    private val WHITESPACE = Regex("\\s+")
}
