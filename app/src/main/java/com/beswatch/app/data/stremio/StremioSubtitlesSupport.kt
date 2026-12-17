package com.beswatch.app.data.stremio

import android.content.Context
import com.beswatch.app.data.playback.PlaybackSubject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class StremioSubtitleProviderResult(
    val addonId: String,
    val addonName: String,
    val subtitles: List<StremioSubtitle>,
    val failed: Boolean,
)

/**
 * Queries only enabled subtitle-capable add-ons, independently of any stream resolver.
 * IMDb identity is never inferred from a title or an Anime add-on's own id namespace.
 */
object StremioSubtitlesSupport {
    suspend fun query(
        context: Context,
        subject: PlaybackSubject,
        imdbId: String?,
        client: StremioClient = StremioClient(),
    ): List<StremioSubtitleProviderResult> = withContext(Dispatchers.IO) {
        val streamId = StremioIdentityMapper.streamId(subject, imdbId) ?: return@withContext emptyList()
        val type = StremioIdentityMapper.streamType(subject)
        val providers = StremioAddonStore(context).read()
            .filter { addon ->
                addon.enabled && addon.hasSubtitles && addon.types.contains(type) &&
                    (addon.idPrefixes.isEmpty() || addon.idPrefixes.any { prefix ->
                        prefix.trim().removeSuffix(":").equals("tt", ignoreCase = true)
                    })
            }
        val results = withTimeoutOrNull<List<StremioSubtitleProviderResult>>(GLOBAL_DEADLINE_MS) {
            val semaphore = Semaphore(MAX_PARALLEL)
            coroutineScope {
                providers.map { addon ->
                    async {
                        val tracks = try {
                            semaphore.withPermit {
                                withTimeoutOrNull(PER_PROVIDER_TIMEOUT_MS) {
                                    client.fetchSubtitles(
                                        StremioAddonStore.subtitleEndpoint(addon.url, type, streamId),
                                    ).sortedBy { if (isTurkish(it.language, it.label)) 0 else 1 }
                                        .take(MAX_SUBTITLES)
                                }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                        StremioSubtitleProviderResult(
                            addon.id,
                            addon.name,
                            tracks.orEmpty(),
                            failed = tracks == null,
                        )
                    }
                }.awaitAll()
            }
        } ?: providers.map { addon ->
            // Timeout is not the same as no providers or no subtitles.
            StremioSubtitleProviderResult(addon.id, addon.name, emptyList(), failed = true)
        }
        results
    }

    private fun isTurkish(language: String?, label: String?): Boolean {
        if (language?.lowercase() in setOf("tr", "tur", "turkish", "tr-tr")) return true
        val text = label?.lowercase().orEmpty()
        return text.contains("turk") || text.contains("türk")
    }

    private const val GLOBAL_DEADLINE_MS = 15_000L
    private const val PER_PROVIDER_TIMEOUT_MS = 7_000L
    private const val MAX_PARALLEL = 4
    private const val MAX_SUBTITLES = 50
}
