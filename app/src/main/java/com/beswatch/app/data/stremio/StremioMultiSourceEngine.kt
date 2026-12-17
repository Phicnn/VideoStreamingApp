package com.beswatch.app.data.stremio

import android.content.Context
import com.beswatch.app.data.playback.PlaybackSubject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.URI

data class StremioSource(
    val addonId: String,
    val addonName: String,
    val addonUrl: String,
    val url: String,
    val title: String?,
    val description: String?,
    val quality: String?,
    val mimeType: String?,
    val headers: Map<String, String>,
    val host: String,
)

data class StremioAddonFailure(
    val addonId: String,
    val addonName: String,
    val message: String,
)

data class StremioDiscovery(
    val sources: List<StremioSource>,
    val failures: List<StremioAddonFailure>,
    val eligibleAddons: Int,
)

/** Multi-add-on direct stream discovery; bounded, per-add-on and global timeouts. */
class StremioMultiSourceEngine(
    private val client: StremioClient = StremioClient(),
    private val storeProvider: () -> StremioAddonStore? = { StremioPlaybackSupport.storeOrNull() },
) {
    suspend fun discover(
        context: Context,
        subject: PlaybackSubject,
        imdbId: String?,
    ): StremioDiscovery = withContext(Dispatchers.IO) {
        val store = storeProvider() ?: return@withContext StremioDiscovery(emptyList(), emptyList(), 0)
        val type = StremioIdentityMapper.streamType(subject)
        val streamId = StremioIdentityMapper.streamId(subject, imdbId)
            ?: return@withContext StremioDiscovery(emptyList(), emptyList(), 0)
        val addons = store.read().filter { it.enabled && supports(it, type) }
        if (addons.isEmpty()) return@withContext StremioDiscovery(emptyList(), emptyList(), 0)
        val semaphore = Semaphore(MAX_PARALLEL)
        val collected = withTimeout(GLOBAL_TIMEOUT_MS) {
            coroutineScope {
                addons.map { addon ->
                    async {
                        semaphore.withPermit {
                            runCatchingStreams(addon, type, streamId)
                        }
                    }
                }.awaitAll()
            }
        }
        val seen = LinkedHashSet<String>()
        val sources = mutableListOf<StremioSource>()
        val failures = mutableListOf<StremioAddonFailure>()
        for (result in collected) {
            when (result) {
                is AddonResult.Ok -> for (stream in result.streams) {
                    val uri = runCatching { URI(stream.url) }.getOrNull() ?: continue
                    if (!uri.scheme.equals("https", ignoreCase = true)) continue
                    val key = normalizeKey(uri)
                    if (!seen.add(key)) continue
                    sources.add(
                        StremioSource(
                            addonId = result.addon.id,
                            addonName = result.addon.name,
                            addonUrl = result.addon.url,
                            url = stream.url,
                            title = stream.title,
                            description = stream.description,
                            quality = stream.quality,
                            mimeType = stream.mimeType,
                            headers = stream.headers,
                            host = uri.host.orEmpty().lowercase(),
                        ),
                    )
                }
                is AddonResult.Failed -> failures.add(
                    StremioAddonFailure(result.addon.id, result.addon.name, result.message),
                )
            }
        }
        StremioDiscovery(sources, failures, addons.size)
    }

    private suspend fun runCatchingStreams(
        addon: StremioAddon,
        type: String,
        streamId: String,
    ): AddonResult = try {
        val endpoint = StremioAddonStore.streamEndpoint(addon.url, type, streamId)
        val streams = withTimeout(PER_ADDON_TIMEOUT_MS) {
            client.fetchStreams(endpoint).map {
                it.copy(addonId = addon.id, addonName = addon.name)
            }
        }
        AddonResult.Ok(addon, streams)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AddonResult.Failed(addon, error.javaClass.simpleName)
    }

    private fun supports(addon: StremioAddon, type: String): Boolean {
        if (!addon.resources.contains("stream")) return false
        if (!addon.types.contains(type)) return false
        if (addon.idPrefixes.isNotEmpty() && !addon.idPrefixes.contains("tt")) return false
        return true
    }

    private fun normalizeKey(uri: URI): String = buildString {
        append(uri.scheme.lowercase())
        append("://")
        append(uri.host.orEmpty().lowercase())
        if (uri.port != -1) append(':').append(uri.port)
        append(uri.path.orEmpty())
        uri.rawQuery?.let { append('?').append(it) }
    }

    private sealed interface AddonResult {
        data class Ok(val addon: StremioAddon, val streams: List<StremioStream>) : AddonResult
        data class Failed(val addon: StremioAddon, val message: String) : AddonResult
    }

    companion object {
        private const val MAX_PARALLEL = 4
        private const val PER_ADDON_TIMEOUT_MS = 7_000L
        private const val GLOBAL_TIMEOUT_MS = 15_000L
    }
}
