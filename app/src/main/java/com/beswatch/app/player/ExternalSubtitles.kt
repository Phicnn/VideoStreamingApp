package com.beswatch.app.player

import androidx.media3.common.MimeTypes
import com.beswatch.app.data.catalog.WyzieMediaIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL

internal data class ExternalSubtitle(val id: String, val mimeType: String, val release: String)

/** The debug emulator only talks to the host's loopback proxy. */
internal class ExternalSubtitles {
    suspend fun search(media: WyzieMediaIdentity): List<ExternalSubtitle> {
        val episode = if (media.season != null) "&season=${media.season}&episode=${media.episode}" else ""
        val result = request("/search?id=${media.id}&language=tr$episode", "application/json")
        return parse(result.toString(Charsets.UTF_8))
    }

    suspend fun download(subtitle: ExternalSubtitle): ByteArray {
        require(opaqueId.matches(subtitle.id))
        return request("/subtitle/${subtitle.id}", subtitle.mimeType).also {
            if (it.isEmpty()) throw IOException("Empty subtitle")
        }
    }

    private suspend fun request(path: String, contentType: String): ByteArray = withContext(Dispatchers.IO) {
        val connection = URL("http://10.0.2.2:8787$path").openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            connection.connectTimeout = 2000
            connection.readTimeout = 7000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("X-BESWatch-Client", "subtitle-prototype")
            if (connection.responseCode != HttpURLConnection.HTTP_OK ||
                connection.contentType?.substringBefore(';') != contentType || connection.contentLength > maxBytes) {
                throw IOException("Subtitle proxy response unavailable")
            }
            connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (output.size() + count > maxBytes) throw IOException("Subtitle response too large")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val maxBytes = 256 * 1024
        private val opaqueId = Regex("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}")
        internal fun parse(body: String): List<ExternalSubtitle> {
            val entries = JSONArray(body)
            return (0 until minOf(entries.length(), 8)).mapNotNull { index ->
                val row = entries.optJSONObject(index) ?: return@mapNotNull null
                val id = row.opt("id") as? String ?: return@mapNotNull null
                if (!opaqueId.matches(id) || row.optString("language") != "tr") return@mapNotNull null
                val mimeType = when (row.optString("format")) {
                    "srt" -> MimeTypes.APPLICATION_SUBRIP
                    "vtt" -> MimeTypes.TEXT_VTT
                    else -> return@mapNotNull null
                }
                val release = (row.opt("release") as? String).orEmpty().filterNot(Char::isISOControl).take(120).trim()
                ExternalSubtitle(id, mimeType, release)
            }.distinctBy(ExternalSubtitle::id)
        }
    }
}
