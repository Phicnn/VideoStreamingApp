package com.yourname.app.ui.catalog

import com.yourname.app.data.catalog.ContentProvider
import com.yourname.app.data.catalog.HomeProvider
import com.yourname.app.data.catalog.HomeSource
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.SourceContentIdentity
import com.yourname.app.data.playability.PlayabilityCoordinator
import com.yourname.app.data.playability.PlayabilityEvidence
import com.yourname.app.data.playability.PlayabilityRecord
import com.yourname.app.data.playability.PlayabilityState
import com.yourname.app.data.playability.VerificationMeasurement
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VerifiedCatalogueTest {
    private var wall = 10_000L
    private var ttl = 60_000L
    private val failing = mutableSetOf<String>()
    private val loads = mutableListOf<String>()
    private val probes = mutableListOf<String>()

    private fun item(id: String) = HomeSourceItem(
        id, "Title $id", null, "https://cdn.example/$id.mp4",
        SourceContentIdentity.pending(ContentProvider.M3U),
    )

    private fun source(key: String) = HomeSource(key, "https://$key.example/list.m3u", HomeProvider.M3U)

    private fun catalogue(sources: List<HomeSource>, contents: Map<String, List<HomeSourceItem>>) = VerifiedCatalogue(
        sources = { sources },
        load = { source -> loads += source.key; contents[source.key].orEmpty() },
        coordinator = PlayabilityCoordinator(clock = { wall }, verifier = { source, probe ->
            probes += probe.id
            if (probe.id in failing) PlayabilityRecord(source.key, source.provider, probe.id, PlayabilityState.FAILED, null, wall, ttl)
            else PlayabilityRecord(source.key, source.provider, probe.id, PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, wall, ttl)
        }),
        now = { wall },
    )

    @Test fun onlyCurrentlyVerifiedItemsBecomeRows() = runBlocking {
        val a = source("one")
        failing += "bad"
        val catalogue = catalogue(listOf(a), mapOf(a.key to listOf(item("ok"), item("bad"))))
        catalogue.refresh()
        assertEquals(listOf("ok"), catalogue.all().map { it.item.id })
        assertEquals(listOf("bad", "ok"), probes.sorted())
        assertTrue(catalogue.all().single().token.matches(Regex("[a-f0-9]{64}")))
        assertEquals(1, loads.size)
    }

    @Test fun expiredEvidenceIsDroppedInsteadOfStayingClickable() = runBlocking {
        val a = source("one")
        ttl = 1_000
        val catalogue = catalogue(listOf(a), mapOf(a.key to listOf(item("ok"))))
        catalogue.refresh()
        assertEquals(1, catalogue.all().size)
        wall += 1_000
        assertEquals(0, catalogue.freshRows().size)
        assertEquals(0, catalogue.all().size)
    }

    @Test fun aFailingSourceDoesNotDropTheOthersAndNeverRunsTwoPassesPerSource() = runBlocking {
        val a = source("one")
        val b = source("two")
        val catalogue = VerifiedCatalogue(
            sources = { listOf(a, b) },
            load = { source -> loads += source.key; if (source.key == b.key) error("offline") else listOf(item("ok")) },
            coordinator = PlayabilityCoordinator(clock = { wall }, verifier = { source, probe ->
                probes += probe.id
                PlayabilityRecord(source.key, source.provider, probe.id, PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, wall, ttl)
            }),
            now = { wall },
        )
        catalogue.refresh()
        assertEquals(listOf("one"), catalogue.all().map { it.source.key })
        assertEquals(listOf("one", "two"), loads)
        assertEquals(1, probes.size)
    }
}
