package com.beswatch.app.ui.stremio

import android.os.Looper
import com.beswatch.app.data.stremio.KitsuRelationClientTest
import com.beswatch.app.data.stremio.StremioClient
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class AnimeUnifiedCatalogTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val relationGate = CountDownLatch(1)
    @After fun stop() { relationGate.countDown(); scope.cancel() }

    @Test fun mh01MiddleRecordDiscoversFourMemberChainAndMissingRootWithExactNavigation() {
        val fixture = multiHopFixture(102)
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() > 0 }
        val root = controller.entries.single()
        assertEquals("kitsu:101", root.id)
        assertEquals((101..104).map { "kitsu:$it" }, controller.membersFor(root).map { it.id })
        assertEquals(1, controller.nextSkip)
        assertEquals(3, fixture.metaCalls.get())
        assertEquals(4, fixture.relationCalls.get())
        assertEquals(4, fixture.relationIds.toSet().size)
        assertEquals(3, fixture.metaPaths.toSet().size)
        val intent = controller.detailsIntent(RuntimeEnvironment.getApplication(), root)
        assertEquals("kitsu:101", intent.data?.pathSegments?.getOrNull(2))
        assertEquals((101..104).map { "kitsu:$it" }, intent.getStringArrayListExtra("anime.members.ids"))
        assertEquals(List(4) { "anime" }, intent.getStringArrayListExtra("anime.members.types"))
        assertFalse(intent.toString().contains("anime-group:"))
    }

    @Test fun mh02EveryStartingMemberResolvesTheSameClosedChainWithoutDuplicateRequests() {
        for (seed in 101..104) {
            val fixture = multiHopFixture(seed)
            val controller = fixture.controller()
            controller.start()
            await { fixture.afterMetaPublication.get() > 0 }
            assertEquals("seed=$seed", listOf("kitsu:101"), controller.entries.map { it.id })
            assertEquals((101..104).map { "kitsu:$it" },
                controller.membersFor(controller.entries.single()).map { it.id })
            assertEquals(3, fixture.metaCalls.get())
            assertEquals(4, fixture.relationCalls.get())
            assertEquals(4, fixture.relationIds.toSet().size)
            repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
            assertEquals(3, fixture.metaCalls.get())
            assertEquals(4, fixture.relationCalls.get())
            controller.stop()
        }
    }

    private fun multiHopFixture(seed: Int, bodies: Map<String, String> = chain(101..104),
        metas: Map<String, String> = (101..104).associate { "kitsu:$it" to memberMeta(it) },
    ) = Fixture(firstPage = memberPage(listOf(seed)), relationBodies = bodies, metaById = metas)

    @Test fun mh05LaterHopFailedOrIncompleteEvidenceNeverPublishesPartialProof() {
        for (status in listOf(200, 503)) {
            val fixture = Fixture(firstPage = memberPage(listOf(102)),
                relationBodies = chain(101..104) + ("104" to "{}"),
                relationStatuses = mapOf("104" to status),
                metaById = (101..104).associate { "kitsu:$it" to memberMeta(it) })
            val controller = fixture.controller()
            controller.start()
            await { fixture.afterMetaPublication.get() > 0 }
            assertEquals(listOf("kitsu:102"), controller.entries.map { it.id })
            assertEquals(listOf("102", "101", "103", "104"), fixture.relationIds.toList())
            assertEquals(3, fixture.metaCalls.get())
            repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
            assertEquals(4, fixture.relationCalls.get())
            controller.stop()
        }
    }

    @Test fun mh06LaterHopMetadataIsRequiredWithExactRawIdentityTypeAndSerializedFormat() {
        val valid = memberMeta(104)
        val invalid = listOf("{}", valid.replace("kitsu:104", "kitsu:999"),
            valid.replace("kitsu:104", "imdb:104"), valid.replace("kitsu:104", " kitsu:104 "),
            valid.replace("\"type\":\"anime\"", "\"type\":\"series\""),
            valid.replace("\"animeType\":\"TV\"", "\"animeType\":\"OVA\""),
            valid.replace("\"animeType\":\"TV\"", "\"animeType\":\"Movie\""),
            valid.replace("\"animeType\":\"TV\"", "\"other\":\"TV\""))
        for (body in invalid) {
            val fixture = multiHopFixture(102, metas =
                (101..104).associate { "kitsu:$it" to memberMeta(it) } + ("kitsu:104" to body))
            val controller = fixture.controller()
            controller.start()
            await { fixture.afterMetaPublication.get() > 0 }
            assertEquals(listOf("kitsu:102"), controller.entries.map { it.id })
            assertEquals(3, fixture.metaCalls.get())
            assertTrue(fixture.metaPaths.contains("/meta/anime/kitsu%3A104.json"))
            assertFalse(fixture.relationIds.contains("104"))
            assertFalse(controller.failed)
            controller.stop()
        }
    }

    @Test fun mh07LaterHopBranchCycleContradictionAndParentOnlyRejectTheExpandedComponent() {
        val graphs = listOf(
            chain(101..104) + ("103" to relationPairs(listOf(102 to "prequel", 104 to "sequel", 105 to "sequel"))),
            chain(101..104) + ("104" to relationPairs(listOf(103 to "prequel", 101 to "sequel"))),
            chain(101..104) + ("104" to relationship(103, "sequel")),
            chain(101..104) + ("104" to relationship(105, "parent_story")),
        )
        for (graph in graphs) {
            val fixture = multiHopFixture(102, bodies = graph,
                metas = (101..105).associate { "kitsu:$it" to memberMeta(it) })
            val controller = fixture.controller()
            controller.start()
            await { fixture.afterMetaPublication.get() > 0 }
            assertEquals(listOf("kitsu:102"), controller.entries.map { it.id })
            assertEquals(1, controller.membersFor(controller.entries.single()).size)
            val calls = fixture.metaCalls.get() to fixture.relationCalls.get()
            repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
            assertEquals(calls, fixture.metaCalls.get() to fixture.relationCalls.get())
            controller.stop()
        }
    }

    @Test fun mh07RejectedLaterHopBranchCannotReappearAsLoadedPrefixOnUnrelatedPublication() {
        val fixture = Fixture(firstPage = memberPage(listOf(102, 103, 9)),
            relationBodies = chain(101..104) +
                ("104" to relationPairs(listOf(103 to "prequel", 105 to "sequel", 106 to "sequel"))),
            metaById = (101..106).associate { "kitsu:$it" to memberMeta(it) })
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() >= 3 }
        assertEquals(listOf("kitsu:102", "kitsu:103", "kitsu:9"), controller.entries.map { it.id })
        assertTrue(controller.entries.all { controller.membersFor(it).size == 1 })
        assertEquals(4, fixture.metaCalls.get())
        assertTrue(fixture.relationIds.contains("9")) // a genuinely unrelated incremental publication
        assertEquals(3, controller.nextSkip)
    }

    @Test fun mh08DepthAndMemberMetadataBudgetsNeverAuthorizeATruncatedChain() {
        // End seed needs a fourth edge; middle seed needs five support members.
        for ((seed, ids, expectedMeta) in listOf(Triple(101, 101..105, 3), Triple(103, 101..106, 4))) {
            val fixture = multiHopFixture(seed, chain(ids), ids.associate { "kitsu:$it" to memberMeta(it) })
            val controller = fixture.controller()
            controller.start()
            await { fixture.afterMetaPublication.get() > 0 }
            assertEquals(listOf("kitsu:$seed"), controller.entries.map { it.id })
            assertEquals(expectedMeta, fixture.metaCalls.get())
            assertTrue(fixture.relationCalls.get() <= AnimeCatalogController.MAX_RELATIONSHIP_REQUESTS)
            assertTrue(fixture.metaCalls.get() <= AnimeCatalogController.MAX_METADATA_REQUESTS)
            assertFalse(fixture.metaPaths.contains("/meta/anime/kitsu%3A105.json") && seed == 101)
            val calls = fixture.metaCalls.get() to fixture.relationCalls.get()
            repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
            assertEquals(calls, fixture.metaCalls.get() to fixture.relationCalls.get())
            controller.stop()
        }
        // Exact member/metadata boundary is accepted when the whole chain closes.
        val fixture = multiHopFixture(103, chain(101..105), (101..105).associate { "kitsu:$it" to memberMeta(it) })
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() > 0 }
        assertEquals((101..105).map { "kitsu:$it" },
            controller.membersFor(controller.entries.single()).map { it.id })
        assertEquals(4, fixture.metaCalls.get())
        assertEquals(5, fixture.relationCalls.get())
    }

    @Test fun mh09LaterHopRelationshipBudgetIncludesCachedOperationsAndBlocksIncrementalSuffixes() {
        val raw = (101..109).filter { it != 103 }
        val fixture = Fixture(firstPage = memberPage(raw), relationBodies = chain(101..109),
            metaById = mapOf("kitsu:103" to memberMeta(103)))
        val controller = fixture.controller()
        controller.start()
        await { fixture.publicationRelationCounts.count { it > 0 } >= raw.size }
        assertEquals(8, fixture.publicationRelationCounts.first { it > 0 })
        assertEquals(9, fixture.relationCalls.get()) // later attempts reuse, not refetch, the first eight
        assertEquals(1, fixture.metaCalls.get())
        assertEquals(raw.map { "kitsu:$it" }, controller.entries.map { it.id })
        assertTrue(controller.entries.all { controller.membersFor(it).size == 1 })
        val counts = fixture.metaCalls.get() to fixture.relationCalls.get()
        repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
        assertEquals(counts, fixture.metaCalls.get() to fixture.relationCalls.get())
    }

    @Test fun mh09AggregateDeadlineAtLaterHopCancelsRequestWithoutPublishingOrRestartingBudgets() {
        val gates = (102..104).associate { "kitsu:$it" to CountDownLatch(1) }
        val fixture = Fixture(firstPage = memberPage(listOf(101)), relationBodies = chain(101..104),
            metaById = (101..104).associate { "kitsu:$it" to memberMeta(it) }, metaGates = gates)
        val controller = fixture.controller()
        try {
            controller.start()
            for (id in 102..103) {
                await { fixture.metaCalls.get() == id - 101 && fixture.activeReads.get() == 1 }
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
                assertEquals(0, fixture.afterMetaPublication.get())
                gates.getValue("kitsu:$id").countDown()
            }
            await { fixture.metaCalls.get() == 3 && fixture.activeReads.get() == 1 }
            // 6 seconds already spent across earlier hops. The aggregate deadline wins before
            // this operation's own four-second timeout. No wall-clock delay is needed.
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(2_001))
            await { fixture.afterMetaPublication.get() > 0 && fixture.activeReads.get() == 0 }
            assertEquals(listOf("kitsu:101"), controller.entries.map { it.id })
            assertEquals(3, fixture.metaCalls.get())
            assertEquals(3, fixture.relationCalls.get())
            repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
            assertEquals(3, fixture.metaCalls.get())
        } finally { gates.values.forEach { it.countDown() } }
    }

    @Test fun mh10SharedMissingDestinationIsResolvedOnceAcrossMultipleVerifiedEdges() {
        val fixture = multiHopFixture(101, bodies = mapOf(
            "101" to relationPairs(listOf(102 to "sequel", 103 to "sequel")),
            "102" to relationship(104, "sequel"),
            "103" to relationship(104, "sequel"),
            "104" to """{"data":[]}""",
        ))
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() > 0 }
        // The diamond is not a linear continuation. Shared discovery is still bounded/deduplicated.
        assertEquals(listOf("kitsu:101"), controller.entries.map { it.id })
        assertEquals(3, fixture.metaCalls.get())
        assertEquals(1, fixture.metaPaths.count { it == "/meta/anime/kitsu%3A104.json" })
        assertEquals(4, fixture.relationCalls.get())
        assertEquals(1, fixture.relationIds.count { it == "104" })
    }

    @Test fun mhLoadedOnlyComponentKeepsExistingContractBeyondDiscoveryDepth() {
        val fixture = Fixture(firstPage = memberPage((101..105).toList()), relationBodies = chain(101..105))
        val controller = fixture.controller()
        controller.start()
        await { fixture.publicationRelationCounts.count { it > 0 } >= 5 }
        assertEquals(listOf("kitsu:101"), controller.entries.map { it.id })
        assertEquals((101..105).map { "kitsu:$it" },
            controller.membersFor(controller.entries.single()).map { it.id })
        assertEquals(0, fixture.metaCalls.get())
        assertEquals(5, fixture.relationCalls.get())
        assertEquals(5, controller.nextSkip)
    }

    @Test fun mh11LaterRawPageWinsExactDiscoveredIdentityWithoutChangingProviderOffsets() {
        val fixture = Fixture(firstPage = memberPage(listOf(102)),
            secondPage = memberPage(listOf(104, 101, 104)), secondSkip = 1,
            relationBodies = chain(101..104), metaById = (101..104).associate { "kitsu:$it" to memberMeta(it) })
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() > 0 }
        assertEquals(1, controller.nextSkip)
        controller.loadNextPage()
        await { !controller.loading && controller.nextSkip == 4 }
        assertEquals(listOf("kitsu:101"), controller.entries.map { it.id })
        assertEquals((101..104).map { "kitsu:$it" }, controller.membersFor(controller.entries.single()).map { it.id })
        controller.loadNextPage()
        await { !controller.loading && controller.nextSkip == null }
        assertEquals(listOf(0, 1, 4), fixture.skips)
        assertEquals(3, fixture.metaCalls.get())
        assertEquals(4, fixture.relationCalls.get())
    }

    @Test fun mh12LaterHopCancelledOwnerCanBeDiscoveredAgainAfterQueryOrProviderTransition() {
        for (providerChange in listOf(false, true)) {
            val fixture = Fixture(firstPage = memberPage(listOf(102)),
                relationBodies = chain(101..104), metaById = (101..104).associate { "kitsu:$it" to memberMeta(it) },
                pendingFirstRelationFor = "104")
            var base = BASE
            val controller = AnimeCatalogController(scope, { fixture.client }, null, { listOf(base) }, changed = {})
            controller.start()
            await { fixture.pendingRelationStarted.get() == 1 && fixture.activeReads.get() == 1 }
            assertEquals(listOf("kitsu:102"), controller.entries.map { it.id })
            if (providerChange) {
                base = "https://other.fixture.test"
                controller.refreshBaseIfChanged()
            } else {
                controller.submit("new")
                await { controller.entries.singleOrNull()?.id == "kitsu:77" && !controller.loading }
                assertEquals(listOf("kitsu:77"), controller.entries.map { it.id })
                controller.submit("")
            }
            await { controller.entries.singleOrNull()?.id == "kitsu:101" }
            assertEquals((101..104).map { "kitsu:$it" },
                controller.membersFor(controller.entries.single()).map { it.id })
            assertEquals(2, fixture.relationIds.count { it == "104" })
            assertEquals(6, fixture.metaCalls.get()) // query/provider-scoped metadata, no stale reuse
            assertEquals(1, controller.nextSkip)
            controller.stop()
        }
    }

    @Test fun aseContinuationOnlyResolvesProviderRootWithoutAddingCatalogResults() {
        val fixture = Fixture(relatedMeta = ROOT_META)
        val controller = fixture.controller()
        controller.start()
        await { controller.entries.size == 2 && !controller.loading }
        controller.selectItem(controller.entries.first())
        await { controller.entries.first().id == "kitsu:13209" }
        assertEquals(listOf("kitsu:13209", "kitsu:50024"),
            controller.membersFor(controller.entries.first()).map { it.id })
        assertEquals("kitsu:13209", controller.selectedId)
        assertEquals(2, controller.nextSkip)
        assertEquals(1, fixture.metaCalls.get())
        controller.loadNextPage()
        await { !controller.loading && controller.nextSkip == 5 }
        assertEquals(listOf("kitsu:13209", "kitsu:9", "kitsu:10"), controller.entries.map { it.id })
        assertEquals(2, controller.membersFor(controller.entries.first()).size)
        controller.loadNextPage()
        await { !controller.loading && controller.nextSkip == null }
        assertEquals(listOf(0, 2, 5), fixture.skips)
        assertEquals(1, fixture.metaCalls.get())
    }

    @Test fun aseMissingMismatchedUnsupportedOrIncompleteMemberFailsClosedWithoutRetries() {
        val invalid = listOf(
            "{}", ROOT_META.replace("kitsu:13209", "imdb:13209"),
            ROOT_META.replace("kitsu:13209", "kitsu:9"),
            ROOT_META.replace("\"type\":\"anime\"", "\"type\":\"series\""),
            ROOT_META.replace("\"animeType\":\"TV\"", "\"animeType\":\"Movie\""),
            ROOT_META.replace("\"animeType\":\"TV\"", "\"animeType\":\"OVA\""),
            ROOT_META.replace("\"animeType\":\"TV\"", "\"other\":\"TV\""),
            ROOT_META.replace("kitsu:13209", " kitsu:13209 "),
        )
        for ((meta, status) in invalid.map { it to 200 } + listOf(ROOT_META to 200, ROOT_META to 503)) {
            val fixture = Fixture(relatedMeta = meta, firstPage = CONTINUATION_ONLY,
                incompleteFor = if (meta == ROOT_META && status == 200) "13209" else null, metaStatus = status)
            val controller = fixture.controller()
            controller.start()
            await { fixture.afterMetaPublication.get() > 0 }
            assertEquals(listOf("kitsu:50024"), controller.entries.map { it.id })
            assertEquals(1, controller.membersFor(controller.entries.single()).size)
            repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, fixture.metaCalls.get())
            assertEquals(listOf("/meta/anime/kitsu%3A13209.json"), fixture.metaPaths)
            assertEquals(1, controller.nextSkip)
            assertFalse(controller.failed)
            controller.stop()
        }
    }

    @Test fun aseMissingLaterHopMetadataDoesNotPublishTruncatedChain() {
        val fixture = Fixture(relatedMeta = ROOT_META, firstPage = CONTINUATION_ONLY,
            rootRelations = relationship(7, "prequel"))
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() > 0 }
        assertEquals(listOf("kitsu:50024"), controller.entries.map { it.id })
        assertEquals(2, fixture.metaCalls.get())
        assertEquals(2, fixture.relationCalls.get())
        repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
        assertEquals(2, fixture.relationCalls.get())
        assertEquals(2, fixture.metaCalls.get())
    }

    @Test fun aseDiscoveryBudgetExhaustionIsAtomicAndDoesNotRetryOrAddCards() {
        val destinations = (1..5).toList()
        val fixture = Fixture(firstPage = CONTINUATION_ONLY, sourceRelations = relationships(destinations),
            metaById = destinations.associate { id -> "kitsu:$id" to ROOT_META.replace("kitsu:13209", "kitsu:$id") })
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() > 0 }
        assertEquals(AnimeCatalogController.MAX_METADATA_REQUESTS, fixture.metaCalls.get())
        assertTrue(fixture.relationCalls.get() <= AnimeCatalogController.MAX_RELATIONSHIP_REQUESTS)
        assertEquals(listOf("kitsu:50024"), controller.entries.map { it.id })
        assertEquals(listOf("kitsu:50024"), controller.membersFor(controller.entries.single()).map { it.id })
        repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
        assertEquals(4, fixture.metaCalls.get())
        assertEquals(1, controller.nextSkip)
    }

    @Test fun aseRejectedExpandedBranchCannotReappearAsPartialGroupOnUnrelatedPublication() {
        val fixture = Fixture(firstPage = SECOND, rootRelations = relationships(listOf(7, 8)),
            metaById = listOf(7, 8).associate { "kitsu:$it" to ROOT_META.replace("kitsu:13209", "kitsu:$it") })
        val controller = fixture.controller()
        controller.start()
        await { fixture.afterMetaPublication.get() >= 3 }
        assertEquals(listOf("kitsu:50024", "kitsu:13209", "kitsu:10"), controller.entries.map { it.id })
        assertTrue(controller.entries.all { controller.membersFor(it).size == 1 })
        assertEquals(2, fixture.metaCalls.get())
        assertEquals(3, controller.nextSkip)
    }

    @Test fun aseLaterBranchRejectionReturnsFocusToOriginalRawMemberWithoutDroppingCards() {
        val fixture = Fixture(firstPage = CONTINUATION_ONLY, relatedMeta = ROOT_META,
            secondPage = """{"metas":[{"id":"kitsu:7","type":"anime","name":"Conflicting continuation","animeType":"TV"}]}""",
            relationBodies = mapOf("7" to relationship(13209, "prequel")))
        val controller = fixture.controller()
        controller.start()
        await { controller.entries.singleOrNull()?.id == "kitsu:13209" }
        controller.selectItem(controller.entries.single())
        controller.loadNextPage()
        await { !controller.loading && controller.entries.map { it.id } == listOf("kitsu:50024", "kitsu:7") }
        assertEquals("kitsu:50024", controller.selectedId)
        assertEquals(listOf("kitsu:50024"), controller.selectedMemberIds.toList())
        assertTrue(controller.entries.all { controller.membersFor(it).size == 1 })
        assertEquals(2, controller.nextSkip)
        assertEquals(1, fixture.metaCalls.get())
    }

    @Test fun aseRelationshipBudgetKeepsWholeCandidateSeparateInsteadOfPublishingSuffix() {
        val ids = (1..9).toList()
        val firstPage = """{"metas":[""" + ids.joinToString(",") {
            """{"id":"kitsu:$it","type":"anime","name":"Record $it","animeType":"TV"}"""
        } + "]}"
        val fixture = Fixture(firstPage = firstPage,
            relationBodies = (1..8).associate { "$it" to relationship(it + 1, "sequel") })
        val controller = fixture.controller()
        controller.start()
        await { fixture.publicationRelationCounts.count { it > 0 } >= 9 }
        assertEquals(ids.map { "kitsu:$it" }, controller.entries.map { it.id })
        assertTrue(controller.entries.all { controller.membersFor(it).size == 1 })
        assertEquals(AnimeCatalogController.MAX_RELATIONSHIP_REQUESTS,
            fixture.publicationRelationCounts.first { it > 0 })
        assertEquals(9, fixture.relationCalls.get()) // one cached answer per id across bounded attempts
        assertEquals(0, fixture.metaCalls.get())
        assertEquals(9, controller.nextSkip)
    }

    @Test fun aseOnlyVisibleWindowIsEnrichedUntilAnotherRealRecordIsPrioritized() {
        val firstPage = """{"metas":[""" + (1..40).joinToString(",") {
            """{"id":"kitsu:$it","type":"anime","name":"Visible $it","animeType":"TV"}"""
        } + "]}"
        val fixture = Fixture(firstPage = firstPage)
        val controller = fixture.controller()
        controller.start()
        await { fixture.relationsFinished.get() == AnimeCatalogController.MAX_QUEUED_EXPANSIONS }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(40, controller.entries.size)
        assertEquals(10, fixture.relationCalls.get())
        controller.prioritizeVisible(listOf(controller.entries[39]))
        await { fixture.relationsFinished.get() == 11 }
        assertEquals(0, fixture.metaCalls.get())
        assertEquals(40, controller.nextSkip)
    }

    @Test fun aseActualVisibleRecordTakesPriorityOverQueuedInitialWindow() {
        val firstPage = """{"metas":[""" + (1..40).joinToString(",") {
            """{"id":"kitsu:$it","type":"anime","name":"Record $it","animeType":"TV"}"""
        } + "]}"
        val fixture = Fixture(firstPage = firstPage, blockRelation = true)
        val controller = fixture.controller()
        controller.start()
        await { fixture.relationCalls.get() == 1 && controller.entries.size == 40 }
        controller.prioritizeVisible(listOf(controller.entries.last()))
        relationGate.countDown()
        await { fixture.relationsFinished.get() == 11 }
        assertEquals("40", fixture.relationIds[1])
        assertEquals(0, fixture.metaCalls.get())
        assertEquals(40, controller.entries.size)
    }

    @Test fun aseProviderChangeCancelsOldMetadataAndCannotReuseItsDiscoveredRecord() {
        val fixture = Fixture(relatedMeta = ROOT_META, firstPage = CONTINUATION_ONLY, blockMeta = true)
        var base = BASE
        val controller = AnimeCatalogController(scope, { fixture.client }, null, { listOf(base) }, changed = {})
        controller.start()
        await { fixture.metaCalls.get() == 1 }
        base = "https://different.fixture.test"
        controller.refreshBaseIfChanged()
        relationGate.countDown()
        await { controller.baseUrl == base && !controller.loading && fixture.metaCalls.get() == 2 }
        await { controller.entries.singleOrNull()?.id == "kitsu:13209" }
        assertEquals(listOf(BASE, base), fixture.metaHosts.map { "https://$it" })
        assertEquals(1, controller.nextSkip)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aseAggregateDeadlineCancelsMetadataAndKeepsOriginalWithoutRetry() {
        val ids = (1..4).toList()
        val fixture = Fixture(firstPage = CONTINUATION_ONLY, sourceRelations = relationships(ids),
            metaById = ids.associate { "kitsu:$it" to ROOT_META.replace("kitsu:13209", "kitsu:$it") },
            metaWaitMs = 3_000L)
        // PAUSED Android's uptime does not advance with wall time. Use one real coroutine timer
        // for this data-only deadline check; other lifecycle/binding tests use the real main looper.
        val timedScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        try {
            val controller = AnimeCatalogController(timedScope, { fixture.client }, BASE, { listOf(BASE) }, changed = {
                if (fixture.metaCalls.get() > 0) fixture.afterMetaPublication.incrementAndGet()
            })
            controller.start()
            await(12) { fixture.afterMetaPublication.get() > 0 && fixture.activeReads.get() == 0 }
            assertEquals(listOf("kitsu:50024"), controller.entries.map { it.id })
            assertEquals(3, fixture.metaCalls.get())
            assertTrue(fixture.disconnections.get() >= 3)
            runBlocking { withContext(timedScope.coroutineContext) {
                repeat(20) { controller.prioritizeVisible(controller.entries.toList()) }
            } }
            assertEquals(3, fixture.metaCalls.get())
        } finally { timedScope.cancel() }
    }

    @Test fun aseStopDisconnectsInFlightMetadataAndNeverPublishesItsCandidate() {
        val fixture = Fixture(firstPage = CONTINUATION_ONLY, relatedMeta = ROOT_META, blockMeta = true)
        val controller = fixture.controller()
        controller.start()
        await { fixture.activeReads.get() == 1 }
        controller.stop()
        await { fixture.activeReads.get() == 0 }
        assertEquals(listOf("kitsu:50024"), controller.entries.map { it.id })
        assertEquals(0, fixture.afterMetaPublication.get())
        assertEquals(1, fixture.metaCalls.get())
        assertTrue(fixture.disconnections.get() > 0)
    }

    @Test fun accumulatedPagesDeduplicateByEvidenceWithoutLosingLaterMembersOrChangingOffsets() {
        val fixture = Fixture()
        val controller = fixture.controller()
        controller.start()
        await { controller.entries.size == 2 && !controller.loading }
        controller.selectItem(controller.entries[0])
        controller.loadNextPage()
        await { fixture.relationCalls.get() >= 3 && controller.entries.size == 3 && !controller.loading }
        await { controller.membersFor(controller.entries.first()).size == 2 }
        assertEquals(listOf("kitsu:13209", "kitsu:9", "kitsu:10"), controller.entries.map { it.id })
        assertEquals(listOf("kitsu:13209", "kitsu:50024"), controller.membersFor(controller.entries.first()).map { it.id })
        assertEquals("kitsu:13209", controller.selectedId)
        assertEquals(5, controller.nextSkip)
        controller.loadNextPage()
        await { !controller.loading && controller.nextSkip == null }
        assertEquals(3, controller.entries.size)
        assertEquals(listOf(0, 2, 5), fixture.skips)
        assertEquals(4, fixture.relationCalls.get())
        assertFalse(controller.failed)
    }

    @Test fun enrichmentErrorsPreserveOriginalCardsAndDuplicatePageStopsBoundedly() {
        val fixture = Fixture(failRelations = true, duplicatePage = true)
        val controller = fixture.controller()
        controller.start()
        await { controller.entries.size == 2 && !controller.loading }
        controller.loadNextPage()
        await { controller.nextSkip == null && !controller.loading }
        assertEquals(listOf("kitsu:50024", "kitsu:9"), controller.entries.map { it.id })
        assertFalse(controller.failed)
        assertEquals(2, fixture.skips.size)
    }

    @Test fun oldEnrichmentCannotPublishIntoNewSearchStateAfterCancellation() {
        val fixture = Fixture(blockRelation = true)
        val controller = fixture.controller()
        controller.start()
        await { controller.entries.size == 2 && fixture.relationCalls.get() > 0 }
        controller.submit("new")
        await { controller.entries.singleOrNull()?.id == "kitsu:77" && !controller.loading }
        relationGate.countDown()
        await { fixture.relationsFinished.get() > 0 }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("kitsu:77"), controller.entries.map { it.id })
        assertEquals("new", controller.appliedSearch)
        assertFalse(controller.failed)
    }

    // COR-B1-06 — a query transition cancels the obsolete expansion, and returning to the same
    // continuation context performs a real discovery instead of inheriting a cached cancellation.
    @Test fun corB106QueryTransitionAndReturnRestoresValidExpansion() {
        val fixture = Fixture(firstPage = CONTINUATION_ONLY, relatedMeta = ROOT_META,
            pendingFirstRelationFor = "50024")
        val controller = fixture.controller()
        controller.start()
        await {
            fixture.pendingRelationStarted.get() == 1 &&
                controller.entries.map { it.id } == listOf("kitsu:50024")
        }
        // The user changes the query while the expansion is genuinely in flight.
        controller.submit("new")
        await { controller.entries.map { it.id } == listOf("kitsu:77") && !controller.loading }
        await { fixture.activeReads.get() == 0 }
        assertEquals("Obsolete context must publish nothing", listOf("kitsu:77"),
            controller.entries.map { it.id })
        // The user returns to the context that contains the same continuation-only record.
        controller.submit("")
        await { controller.entries.singleOrNull()?.id == "kitsu:13209" }
        assertEquals(listOf("kitsu:13209", "kitsu:50024"),
            controller.membersFor(controller.entries.single()).map { it.id })
        assertEquals("The new context must perform its own discovery", 2,
            fixture.relationIds.count { it == "50024" })
        assertEquals(1, fixture.metaCalls.get())
        val intent = controller.detailsIntent(RuntimeEnvironment.getApplication(), controller.entries.single())
        assertEquals("kitsu:13209", intent.data?.pathSegments?.getOrNull(2))
        assertEquals(listOf("kitsu:13209", "kitsu:50024"),
            intent.extras?.getStringArrayList("anime.members.ids"))
    }

    // COR-04 — one member's incomplete lookup keeps the whole component separate.
    @Test fun cor04OneMembersIncompleteEvidenceKeepsTheWholeComponentSeparate() {
        val fixture = Fixture(incompleteFor = "13209")
        val controller = fixture.controller()
        controller.start()
        await { controller.entries.size == 2 && !controller.loading }
        controller.loadNextPage()
        await { fixture.relationsFinished.get() >= 4 }
        repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(2) }
        // 50024 reports the sequel, but 13209's own evidence is incomplete: no group is published.
        assertEquals(listOf("kitsu:50024", "kitsu:9", "kitsu:13209", "kitsu:10"),
            controller.entries.map { it.id })
        assertEquals(listOf("kitsu:50024"), controller.membersFor(controller.entries.first()).map { it.id })
        assertFalse(controller.failed)
    }

    // COR-07 — grouped presentation keeps the raw member identity in the details intent.
    @Test fun cor07GroupedCardKeepsRawMemberIdentityInTheDetailsIntent() {
        val fixture = Fixture()
        val controller = fixture.controller()
        controller.start()
        await { controller.entries.size == 2 && !controller.loading }
        controller.loadNextPage()
        await { controller.membersFor(controller.entries.first()).size == 2 }
        val representative = controller.entries.first()
        assertEquals("kitsu:13209", representative.id)
        assertEquals("anime", representative.type)
        assertEquals(listOf("kitsu:13209", "kitsu:50024"),
            controller.membersFor(representative).map { it.id })
        val intent = controller.detailsIntent(RuntimeEnvironment.getApplication(), representative)
        assertEquals("kitsu:13209", intent.data?.pathSegments?.getOrNull(2))
        assertEquals(listOf("kitsu:13209", "kitsu:50024"),
            intent.extras?.getStringArrayList("anime.members.ids"))
        assertFalse(intent.data.toString().contains("anime-group:"))
        assertTrue(intent.extras?.keySet().orEmpty().none {
            intent.extras?.get(it).toString().contains("anime-group:")
        })
    }

    private inner class Fixture(
        val failRelations: Boolean = false, val duplicatePage: Boolean = false, val blockRelation: Boolean = false,
        val incompleteFor: String? = null,
        val relatedMeta: String? = null,
        val firstPage: String = FIRST,
        val secondPage: String = SECOND,
        val sourceRelations: String = KitsuRelationClientTest.PAYLOAD,
        val rootRelations: String = """{"data":[]}""",
        val metaById: Map<String, String> = emptyMap(),
        val blockMeta: Boolean = false,
        val metaWaitMs: Long = 0L,
        val metaStatus: Int = 200,
        val relationBodies: Map<String, String> = emptyMap(),
        val pendingFirstRelationFor: String? = null,
        val relationStatuses: Map<String, Int> = emptyMap(),
        val metaGates: Map<String, CountDownLatch> = emptyMap(),
        val secondSkip: Int = 2,
    ) {
        val relationCalls = AtomicInteger()
        val metaCalls = AtomicInteger()
        val afterMetaPublication = AtomicInteger()
        val metaPaths = mutableListOf<String>()
        val metaHosts = mutableListOf<String>()
        val activeReads = AtomicInteger()
        val disconnections = AtomicInteger()
        val publicationRelationCounts = mutableListOf<Int>()
        val relationsFinished = AtomicInteger()
        val pendingRelationStarted = AtomicInteger()
        val pendingGate = CountDownLatch(1)
        val relationIds = java.util.Collections.synchronizedList(mutableListOf<String>())
        val skips = mutableListOf<Int>()
        val client = StremioClient({ listOf("93.184.216.34") }) { url ->
            val path = url.path
            val relationId = path.takeIf { it.contains("media-relationships") }
                ?.substringAfter("/anime/")?.substringBefore('/')
            val pendingRelation = relationId != null && relationId == pendingFirstRelationFor &&
                synchronized(relationIds) { relationIds.count { it == relationId } } == 0
            val body = when {
                path.endsWith("manifest.json") -> MANIFEST
                path.startsWith("/meta/") -> {
                    metaCalls.incrementAndGet()
                    synchronized(metaPaths) { metaPaths += path; metaHosts += url.host }
                    val id = java.net.URLDecoder.decode(path.substringAfterLast('/').removeSuffix(".json"), "UTF-8")
                    metaById[id] ?: relatedMeta ?: "{}"
                }
                path.contains("media-relationships") -> {
                    relationIds += path.substringAfter("/anime/").substringBefore('/')
                    relationCalls.incrementAndGet()
                    if (pendingRelation) pendingRelationStarted.incrementAndGet()
                    if (blockRelation && !path.contains("/77/")) relationGate.await(3, TimeUnit.SECONDS)
                    relationsFinished.incrementAndGet()
                    when {
                        path.substringAfter("/anime/").substringBefore('/') in relationBodies ->
                            relationBodies.getValue(path.substringAfter("/anime/").substringBefore('/'))
                        failRelations -> "{}"
                        incompleteFor != null && path.contains("/$incompleteFor/") -> "{}"
                        path.contains("/50024/") -> sourceRelations
                        path.contains("/13209/") -> rootRelations
                        else -> """{"data":[]}"""
                    }
                }
                path.contains("search=new") -> """{"metas":[{"id":"kitsu:77","type":"anime","name":"New"}]}"""
                else -> {
                    val skip = path.substringAfter("skip=", "0").substringBefore(".json").toInt()
                    synchronized(skips) { skips += skip }
                    when {
                        skip == 0 || duplicatePage -> firstPage
                        skip == secondSkip || firstPage == CONTINUATION_ONLY && skip == 1 -> secondPage
                        else -> """{"metas":[]}"""
                    }
                }
            }
            val metaGate = if (path.startsWith("/meta/")) metaGates[
                java.net.URLDecoder.decode(path.substringAfterLast('/').removeSuffix(".json"), "UTF-8")
            ] else null
            JsonConnection(url, body,
                when {
                    pendingRelation -> pendingGate
                    metaGate != null -> metaGate
                    path.startsWith("/meta/") && blockMeta -> relationGate
                    path.startsWith("/meta/") && metaWaitMs > 0 -> CountDownLatch(1)
                    else -> null
                },
                when {
                    pendingRelation -> 30_000L
                    metaGate != null -> 30_000L
                    blockMeta -> 30_000L
                    else -> metaWaitMs
                }, activeReads, disconnections,
                if (path.startsWith("/meta/")) metaStatus else relationStatuses[relationId] ?: 200)
        }
        fun controller() = AnimeCatalogController(scope, { client }, BASE, { listOf(BASE) }, changed = {
            if (metaCalls.get() > 0) afterMetaPublication.incrementAndGet()
            publicationRelationCounts += relationCalls.get()
        })
    }

    private fun await(seconds: Long = 5, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
        while (!condition() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        assertTrue("Fixture condition not reached", condition())
    }

    private class JsonConnection(
        url: URL, val body: String, val readGate: CountDownLatch? = null, val waitMs: Long = 0,
        val active: AtomicInteger = AtomicInteger(), val disconnections: AtomicInteger = AtomicInteger(),
        val status: Int = 200,
    ) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() { disconnections.incrementAndGet(); readGate?.countDown() }
        override fun usingProxy() = false
        override fun setRequestProperty(key: String?, value: String?) = Unit
        override fun getResponseCode() = status
        override fun getContentType() = "application/json"
        override fun getInputStream(): ByteArrayInputStream {
            if (readGate != null) {
                active.incrementAndGet()
                try { readGate.await(waitMs, TimeUnit.MILLISECONDS) } finally { active.decrementAndGet() }
            }
            return ByteArrayInputStream(body.toByteArray())
        }
    }

    companion object {
        fun memberRecord(id: Int) =
            """{"id":"kitsu:$id","type":"anime","name":"Record $id","year":"${1900 + id}","animeType":"TV"}"""
        fun memberPage(ids: List<Int>) = """{"metas":[${ids.joinToString(",") { memberRecord(it) }}]}"""
        fun memberMeta(id: Int) = """{"meta":${memberRecord(id).dropLast(1)},
            "videos":[{"id":"opaque $id /:+% episode","season":1,"episode":1}]}}"""
        fun chain(ids: IntRange): Map<String, String> = ids.associate { id ->
            "$id" to relationPairs(listOfNotNull(
                (id - 1).takeIf { it in ids }?.let { it to "prequel" },
                (id + 1).takeIf { it in ids }?.let { it to "sequel" },
            ))
        }
        fun relationPairs(edges: List<Pair<Int, String>>): String = org.json.JSONObject().apply {
            put("data", org.json.JSONArray(edges.map { (id, role) ->
                org.json.JSONObject(relationship(id, role)).getJSONArray("data").get(0)
            }))
            put("included", org.json.JSONArray(edges.distinctBy { it.first }.map { (id, role) ->
                org.json.JSONObject(relationship(id, role)).getJSONArray("included").get(0)
            }))
        }.toString()
        const val CONTINUATION_ONLY = """{"metas":[
            {"id":"kitsu:50024","type":"anime","name":"Black Clover 2nd Season","year":"2026","animeType":"TV"}]}"""
        fun relationship(id: Int, role: String) = """{"data":[
            {"attributes":{"role":"$role"},"relationships":{"destination":{"data":{"id":"$id","type":"anime"}}}}
            ],"included":[{"id":"$id","type":"anime","attributes":{"canonicalTitle":"Fixture","subtype":"TV"}}]}"""
        fun relationships(ids: List<Int>): String = org.json.JSONObject().apply {
            put("data", org.json.JSONArray(ids.map { org.json.JSONObject(relationship(it, "sequel")).getJSONArray("data").get(0) }))
            put("included", org.json.JSONArray(ids.map { org.json.JSONObject(relationship(it, "sequel")).getJSONArray("included").get(0) }))
        }.toString()
        const val ROOT_META = """{"meta":{"id":"kitsu:13209","type":"anime","name":"Black Clover",
            "year":"2017","animeType":"TV","videos":[{"id":"opaque /:+% episode","season":1,"episode":1}]}}"""
        const val BASE = "https://catalog.fixture.test"
        const val MANIFEST = """{"id":"fixture","name":"Fixture","version":"1","resources":["catalog","meta"],
            "types":["anime"],"catalogs":[{"id":"all","type":"anime","name":"All","extra":["skip","search"]}]}"""
        const val FIRST = """{"metas":[
            {"id":"kitsu:50024","type":"anime","name":"Black Clover 2nd Season","year":"2026","animeType":"TV"},
            {"id":"kitsu:9","type":"anime","name":"Unrelated","year":"2020","animeType":"TV"}]}"""
        const val SECOND = """{"metas":[
            {"id":"kitsu:50024","type":"anime","name":"Black Clover 2nd Season","year":"2026","animeType":"TV"},
            {"id":"kitsu:13209","type":"anime","name":"Black Clover","year":"2017","animeType":"TV"},
            {"id":"kitsu:10","type":"anime","name":"Later unrelated","animeType":"TV"}]}"""
    }
}
