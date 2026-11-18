package com.beswatch.app.debug

import com.beswatch.app.data.web.WebProviderProfile
import com.beswatch.app.ui.web.WebPlaybackPolicy

/** Debug diagnostic facade over the shared production URL gate. */
object WebViewPrototypePolicy {
    const val DEFAULT_URL = WebPlaybackPolicy.DEFAULT_URL

    fun sanitize(raw: String?, fallback: String = DEFAULT_URL): String =
        WebPlaybackPolicy.sanitize(raw, fallback)

    fun valid(raw: String): String? = WebPlaybackPolicy.valid(raw)

    fun navigationAllowed(raw: String): Boolean = WebPlaybackPolicy.navigationAllowed(raw)

    fun navigationAllowed(raw: String, provider: WebProviderProfile): Boolean =
        WebPlaybackPolicy.navigationAllowed(raw, provider)

    fun playerAllowed(raw: String, provider: WebProviderProfile): Boolean =
        WebPlaybackPolicy.playerAllowed(raw, provider)
}
