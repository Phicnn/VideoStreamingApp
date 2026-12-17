package com.beswatch.app.data.playback

import java.net.HttpURLConnection
import java.net.URL

/** C-level policy fixtures, explicitly NOT the production socket engine. */
internal fun fixtureBoundedTransport(
    resolve: (String) -> List<String>,
    open: (URL) -> HttpURLConnection,
): BoundedPlaybackTransport = BoundedPlaybackTransport(resolve, open).also {
    it.scopedConnections = fixtureScopedConnections(open)
}

internal fun fixtureScopedConnections(open: (URL) -> HttpURLConnection): ScopedConnectionOpener =
    { scope, url, role, resolve ->
        val binding = ScopedConnectionBinding(scope, url, role, resolve)
        if (!scope.live()) throw java.io.IOException("Scoped authority rejected")
        val connection = open(URL(url))
        // The caller must receive late-created connections so its cancellation owner closes them.
        if (scope.live()) {
            try { binding.prepare(connection) } catch (error: Exception) {
                connection.disconnect()
                throw error
            }
        }
        connection
    }

