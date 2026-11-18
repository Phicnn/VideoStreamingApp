package com.beswatch.app.debug

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import com.beswatch.app.data.discovery.DiziyouDiscoveryAdapter
import com.beswatch.app.data.discovery.DiscoveryRequest
import com.beswatch.app.data.discovery.WebDiscoverySource
import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebPlaybackCapability
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.ui.web.WebPlaybackActivity
import com.beswatch.app.ui.web.WebPlaybackPage
import com.beswatch.app.ui.web.WebPlaybackPageStore
import kotlinx.coroutines.runBlocking

/** Debug-only live probe for Diziyou; excluded from Release. */
class DiziyouProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = "Diziyou canlı bölüm aranıyor…" })
        Thread {
            val season = intent.getIntExtra("season", 1)
            val episode = intent.getIntExtra("episode", 1)
            val subject = PlaybackSubject.SeriesEpisode(156935, season, episode)
            val request = DiscoveryRequest.episode(
                subject = subject,
                seriesTitle = "Lost Ollie",
                seriesOriginalTitle = "Lost Ollie",
                firstAirYear = "2022",
                episodeTitle = "$episode. Bölüm",
                airDate = null,
            )
            val source = WebDiscoverySource(
                key = "site-diziyou",
                label = "Diziyou",
                url = "https://www.diziyou.one",
                support = WebSourceSupport(
                    adapterId = "diziyou-html-search",
                    reachability = WebReachability.REACHABLE,
                    autoSearch = WebAutoSearch.SUPPORTED,
                    permission = WebPermission.GRANTED,
                    playback = WebPlaybackCapability.UNVERIFIED,
                ),
            )
            val hit = runBlocking {
                runCatching { DiziyouDiscoveryAdapter().search(source, request) }.getOrNull()
            }
            Log.i("DiziyouProbe", "hit=${hit?.finalUrl} media=${hit?.mediaType} s=${hit?.seasonNumber} e=${hit?.episodeNumber}")
            val pageUrl = hit?.finalUrl ?: run {
                runOnUiThread { setContentView(TextView(this).apply { text = "Bölüm bulunamadı" }) }
                return@Thread
            }
            val token = WebPlaybackPageStore.create(
                WebPlaybackPage(
                    pageUrl = pageUrl,
                    providerId = "diziyou",
                    subject = subject,
                    title = "Lost Ollie · S${season}E${episode}",
                    posterUrl = null,
                ),
            )
            val startPosition = runBlocking {
                val forced = intent.getLongExtra("startMs", -1L)
                if (forced >= 0L) forced else runCatching {
                    TmdbLibraryStore(this@DiziyouProbeActivity)
                        .loadEpisodeProgress(156935, season, episode)
                }.getOrDefault(0L)
            }
            runOnUiThread {
                startActivity(
                    Intent(this, WebPlaybackActivity::class.java)
                        .putExtra(WebPlaybackActivity.EXTRA_URL, pageUrl)
                        .putExtra(WebPlaybackActivity.EXTRA_PAGE_TOKEN, token)
                        .putExtra(WebPlaybackActivity.EXTRA_PLAYER_ONLY, true)
                        .putExtra(WebPlaybackActivity.EXTRA_START_POSITION_MS, startPosition)
                        .putExtra(WebPlaybackActivity.EXTRA_TITLE, "Lost Ollie · S${season}E${episode}"),
                )
            }
        }.start()
    }
}
