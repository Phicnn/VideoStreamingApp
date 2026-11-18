package com.beswatch.app.ui.catalog

import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.SourceContentIdentity
import com.beswatch.app.data.playability.PlayabilityCoordinator
import com.beswatch.app.data.playability.PlayabilityEvidence
import com.beswatch.app.data.playability.PlayabilityRecord
import com.beswatch.app.data.playability.PlayabilityState
import com.beswatch.app.data.playability.VerificationMeasurement
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VerifiedCatalogueTest {
    private fun paged(loader: suspend (HomeSource, Int) -> List<HomeSourceItem>) = VerifiedCatalogue(
        sources = { listOf(source("one")) }, load = { listOf(item("one")) },
        coordinator = PlayabilityCoordinator(clock = { wall }, verifier = { source, probe ->
            PlayabilityRecord(source.key, source.provider, probe.id, PlayabilityState.VERIFIED, PlayabilityEvidence.STREAM_PROBE, wall, ttl)
        }), now = { wall }, pageLoader = loader,
    )

    @Test fun pagingDeduplicatesAndRefreshResetsExhaustionAndPageNumbers() = runBlocking {
        val pages = mutableListOf<Int>()
        var empty = true
        val catalogue = paged { _, page ->
            pages += page
            if (empty || page > 2) emptyList() else listOf(item("one"), item("two"), item("two"))
        }
        catalogue.refresh(); catalogue.loadMore()
        assertTrue(!catalogue.hasMore())
        empty = false
        catalogue.refresh(); catalogue.loadMore()
        assertEquals(listOf("one", "two"), catalogue.all().map { it.item.id })
        catalogue.loadMore()
        assertEquals(listOf(2, 2, 3), pages)
        assertTrue(!catalogue.hasMore())
    }

    @Test fun transientPageFailurePreservesRowsAndAllowsExplicitRetry() = runBlocking {
        var attempts = 0
        val catalogue = paged { _, _ ->
            attempts++
            if (attempts == 1) error("fixture offline")
            listOf(item("two"))
        }
        catalogue.refresh()
        try { catalogue.loadMore(); org.junit.Assert.fail("Page failure must propagate") }
        catch (_: IllegalStateException) { }
        assertEquals(listOf("one"), catalogue.all().map { it.item.id })
        assertTrue(catalogue.hasMore())
        assertTrue(catalogue.loadMore())
        assertEquals(2, attempts)
        assertEquals(listOf("one", "two"), catalogue.all().map { it.item.id })
    }

    @Test fun duplicateOnlyPageDoesNotHideALaterNovelPage() = runBlocking {
        val pages = mutableListOf<Int>()
        val catalogue = paged { _, page ->
            pages += page
            when (page) {
                2 -> listOf(item("one"))
                3 -> listOf(item("one"), item("two"))
                else -> emptyList()
            }
        }
        catalogue.refresh()
        assertTrue(!catalogue.loadMore())
        assertTrue(catalogue.hasMore())
        assertTrue(catalogue.loadMore())
        assertEquals(listOf("one", "two"), catalogue.all().map { it.item.id })
        assertEquals(listOf(2, 3), pages)
    }

    @Test fun cancellationIsNotExhaustionAndReleasesTheInFlightGuard() = runBlocking {
        var cancel = true
        val catalogue = paged { _, _ ->
            if (cancel) throw CancellationException("fixture stopped")
            listOf(item("two"))
        }
        catalogue.refresh()
        try { catalogue.loadMore(); org.junit.Assert.fail("Cancellation must propagate") }
        catch (_: CancellationException) { }
        assertTrue(catalogue.hasMore())
        cancel = false
        assertTrue(catalogue.loadMore())
        assertEquals(listOf("one", "two"), catalogue.all().map { it.item.id })
    }

    @Test fun cancellationDuringInitialLoadCanBeRetried() = runBlocking {
        var cancel = true
        val catalogue = VerifiedCatalogue(sources = { listOf(source("one")) },
            load = { if (cancel) throw CancellationException("fixture stopped") else emptyList() },
            coordinator = PlayabilityCoordinator(verifier = { _, _ -> error("No items to verify") }))
        try { catalogue.refresh(); org.junit.Assert.fail("Cancellation must propagate") }
        catch (_: CancellationException) { }
        cancel = false
        catalogue.refresh()
        assertTrue(catalogue.all().isEmpty())
    }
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
        org.junit.Assert.assertNull(catalogue.expiresInMillis())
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
