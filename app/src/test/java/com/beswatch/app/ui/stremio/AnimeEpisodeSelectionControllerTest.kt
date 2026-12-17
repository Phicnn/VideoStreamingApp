package com.beswatch.app.ui.stremio

import com.beswatch.app.data.playback.AnimePlaybackPayload
import com.beswatch.app.data.playback.PlaybackAuthorization
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.stremio.AnimeCandidateDecision
import com.beswatch.app.data.stremio.AnimeCandidateFailure
import com.beswatch.app.data.stremio.AnimeOwnerAuthorization
import com.beswatch.app.data.stremio.AnimePlaybackOwner
import com.beswatch.app.data.stremio.StremioAddon
import com.beswatch.app.data.stremio.StremioCatalogDefinition
import com.beswatch.app.data.stremio.StremioCatalogExtra
import com.beswatch.app.data.stremio.StremioDiscovery
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.StremioMeta
import com.beswatch.app.data.stremio.StremioMetaVideo
import com.beswatch.app.data.stremio.StremioResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeEpisodeSelectionControllerTest {
    private val video = StremioMetaVideo("provider:1:1", "Episode", 1, 1, null, null)
    private val identity = com.beswatch.app.data.stremio.AnimeEpisodeIdentity(
        NAMESPACE, "anime", "provider:1", video.id!!, 1, 1,
    )

    @Test fun productionDefaultGatesOwnerBeforeDiscoveryAndCandidateCreation() = runBlocking {
        var discoveries = 0
        var candidates = 0
        val selected = AnimeEpisodeSelectionController(
            discover = { _, _ -> discoveries++; StremioDiscovery(emptyList(), emptyList(), 0) },
            candidates = { _, _, _ -> candidates++; error("unreachable") },
        ).selectEpisode(source(), video)

        assertEquals(AnimeCandidateFailure.OWNER_REQUIRED,
            (selected?.decision as AnimeCandidateDecision.Unavailable).reason)
        assertEquals(0, discoveries)
        assertEquals(0, candidates)
    }

    @Test fun foreignOrEqualCopiedAndMissingEpisodeIdentityCannotQuery() = runBlocking {
        var queries = 0
        var ownerAccesses = 0
        val controller = AnimeEpisodeSelectionController(
            ownerProvider = { ownerAccesses++; owner() },
            discover = { _, _ -> queries++; StremioDiscovery(emptyList(), emptyList(), 0) },
            ioDispatcher = Dispatchers.Unconfined,
        )
        val stale = source(meta = source().meta.copy(videos = emptyList()))

        assertNull(controller.selectEpisode(source(), video.copy()))
        assertNull(controller.selectEpisode(source(), video.copy(id = null)))
        assertNull(controller.selectEpisode(source(), video.copy(id = " ")))
        assertNull(controller.selectEpisode(stale, video))
        assertEquals(0, queries)
        assertEquals(0, ownerAccesses)
    }

    @Test fun compatibilityPrecedesOwnerAndDiscovery() = runBlocking {
        var ownerAccesses = 0
        var queries = 0
        val selected = AnimeEpisodeSelectionController(
            ownerProvider = { ownerAccesses++; owner() },
            discover = { _, _ -> queries++; StremioDiscovery(emptyList(), emptyList(), 0) },
            ioDispatcher = Dispatchers.Unconfined,
        ).selectEpisode(source(addon = addon().copy(enabled = false)), video)

        assertEquals(AnimeCandidateFailure.UNAVAILABLE,
            (selected?.decision as AnimeCandidateDecision.Unavailable).reason)
        assertEquals(0, ownerAccesses)
        assertEquals(0, queries)
    }

    @Test fun exactMemberCarriesProvenanceAndOnlyTheExplicitOwnerDiscoversOnce() = runBlocking {
        var queries = 0
        val owner = owner()
        val candidate = candidate("selected")
        val binding = source()
        val selected = AnimeEpisodeSelectionController(
            ownerProvider = { owner },
            discover = { actualBinding, actualIdentity ->
                queries++
                assertSame(binding, actualBinding)
                assertEquals(mapOf("search" to "query", "genre" to "Action"), actualBinding.values)
                assertEquals(video.id, actualIdentity.rawVideoId)
                StremioDiscovery(emptyList(), emptyList(), 1)
            },
            candidates = { actualIdentity, actualOwner, _ ->
                assertEquals(identity, actualIdentity)
                assertSame(owner, actualOwner)
                AnimeCandidateDecision.Single(candidate)
            },
            ioDispatcher = Dispatchers.Unconfined,
        ).selectEpisode(binding, video)!!

        assertEquals(identity, selected.identity)
        assertSame(candidate, (selected.decision as AnimeCandidateDecision.Single).candidate)
        assertEquals(1, queries)
    }

    private fun source(
        addon: StremioAddon = addon(),
        meta: StremioMeta = StremioMeta("provider:1", "anime", "Anime", videos = listOf(video)),
    ) = AnimeSourceBinding(
        addon, NAMESPACE,
        StremioManifest(
            id = addon.id, name = addon.name, version = addon.version,
            types = listOf("anime"), resources = listOf("meta", "catalog", "stream"),
            idPrefixes = listOf("provider:"),
            resourceScopes = listOf("meta", "catalog", "stream").map {
                StremioResource(it, listOf("anime"), listOf("provider:"))
            },
        ),
        StremioCatalogDefinition(
            "catalog", "anime", "Catalog",
            listOf(StremioCatalogExtra("search"), StremioCatalogExtra("genre", listOf("Action"))),
        ),
        mapOf("search" to "query", "genre" to "Action"), meta,
    )

    private fun addon() = StremioAddon(
        NAMESPACE, "provider.fixture", "Provider", "1", listOf("anime"),
        listOf("meta", "catalog", "stream"), listOf("provider:"),
    )

    private fun owner() = AnimePlaybackOwner(
        AnimeOwnerAuthorization(NAMESPACE, setOf("media.fixture.test")),
    )

    private fun candidate(id: String) = PlaybackCandidate(
        candidateId = id, sourceKey = "stremio:provider.fixture", tmdbKey = "",
        pageUrl = "https://media.fixture.test/selected.mp4",
        playerPageUrl = "https://media.fixture.test/selected.mp4",
        resolverId = PlaybackSessionValidator.ANIME_RESOLVER_ID,
        authorization = PlaybackAuthorization.GRANTED,
        allowedHosts = setOf("media.fixture.test"),
        kind = PlaybackSessionKind.ANIME,
        anime = AnimePlaybackPayload(identity),
    )

    private companion object {
        const val NAMESPACE = "https://provider.fixture.test"
    }
}
