package com.beswatch.app.data.stremio

import org.junit.Assert.*
import org.junit.Test

class AnimeSeriesGroupingTest {
    private fun item(id: Int, year: String? = null, name: String = "Same title", animeType: String? = "TV") =
        StremioCatalogItem("kitsu:$id", "series", name, year, "https://images.test/$id.jpg", animeType)
    private fun edge(to: Int, role: String, subtype: String? = null) =
        KitsuRelation("kitsu:$to", role, subtype = subtype)
    private fun complete(vararg relations: KitsuRelation) = RelationEvidence.Complete(relations.toList())
    private fun complete(relations: List<KitsuRelation>) = RelationEvidence.Complete(relations)
    private val empty = RelationEvidence.Complete(emptyList())

    @Test fun mhClosedExpandedFourMemberPathHasDirectionalRootAndStableOpaqueMemberSet() {
        val members = (101..104).map { item(it, "${2105 - it}") }
        val evidence = (101..104).associate { id -> "kitsu:$id" to complete(listOfNotNull(
            (id - 1).takeIf { it >= 101 }?.let { edge(it, "prequel", "TV") },
            (id + 1).takeIf { it <= 104 }?.let { edge(it, "sequel", "TV") },
        )) }
        val cards = members.map { seed ->
            AnimeSeriesGrouping.cards(listOf(seed), evidence, members.filter { it != seed }).single()
        }
        assertEquals(1, cards.map { it.presentationId }.distinct().size)
        cards.forEach {
            assertEquals("kitsu:101", it.representative.id) // direction, not earliest year
            assertEquals(members.toSet(), it.members.toSet())
            assertEquals(List(4) { "series" }, it.members.map { member -> member.type })
        }
        assertTrue(AnimeSeriesGrouping.cards(emptyList(), evidence, members).isEmpty())
    }

    @Test fun mhExpandedLaterHopVetoAndOpenEndpointCannotPublishAPartialPositiveGroup() {
        val members = (101..104).map { item(it) }
        val proof = (101..103).associate { "kitsu:$it" to complete(edge(it + 1, "sequel")) } +
            ("kitsu:104" to empty)
        for (last in listOf(RelationEvidence.Failed, RelationEvidence.Incomplete,
            complete(edge(105, "sequel")), complete(edge(102, "sequel")),
            complete(edge(101, "side_story")), complete(edge(104, "sequel")))) {
            assertEquals(listOf(listOf(members[1])), AnimeSeriesGrouping.cards(
                listOf(members[1]), proof + ("kitsu:104" to last), members.filter { it != members[1] },
            ).map { it.members })
        }
        assertEquals(listOf(listOf(members[1])), AnimeSeriesGrouping.cards(
            listOf(members[1]), proof, members.filter { it != members[1] }, setOf("kitsu:104"),
        ).map { it.members })
    }

    @Test fun aseRootDirectionWinsEvenWhenContinuationHasEarlierOrMissingYear() {
        val root = item(99, "2026")
        val continuation = item(1, "2000")
        val card = AnimeSeriesGrouping.cards(listOf(continuation, root), mapOf(
            continuation.id to complete(edge(99, "prequel")), root.id to empty,
        )).single()
        assertEquals(root, card.representative)
    }

    @Test fun aseDiscoveredMembersNeverBecomeExtraCardsAndReconcileExactLaterPageRecords() {
        val continuation = item(2, "2000")
        val root = item(1, "2026")
        val proof = mapOf(continuation.id to complete(edge(1, "prequel")), root.id to empty)
        val expanded = AnimeSeriesGrouping.cards(listOf(continuation), proof, listOf(root)).single()
        assertEquals(listOf(root, continuation), expanded.members)
        val pageRoot = root.copy(name = "Current catalog label")
        val reconciled = AnimeSeriesGrouping.cards(listOf(continuation, pageRoot), proof, listOf(root)).single()
        assertEquals(listOf(pageRoot, continuation), reconciled.members)
        assertEquals(expanded.presentationId, reconciled.presentationId)
        assertTrue(AnimeSeriesGrouping.cards(emptyList(), proof, listOf(root)).isEmpty())
    }

    @Test fun aseExpandedCandidateRequiresClosedCompleteUnambiguousSupportedComponent() {
        val original = item(2)
        val root = item(1)
        val base = mapOf(original.id to complete(edge(1, "prequel")), root.id to empty)
        val rejected = listOf(
            base + (root.id to RelationEvidence.Failed),
            base + (root.id to RelationEvidence.Incomplete),
            base + (root.id to complete(edge(3, "prequel"))), // depth two cannot be truncated
            base + (root.id to complete(edge(2, "prequel"))), // cycle/conflicting direction
            base + (root.id to complete(edge(2, "side_story"))),
            base + (root.id to complete(edge(3, "sequel"))), // unresolved branch
            base + (root.id to complete(edge(1, "sequel"))), // self cycle
        )
        rejected.forEach { evidence ->
            assertEquals(listOf(listOf(original)),
                AnimeSeriesGrouping.cards(listOf(original), evidence, listOf(root)).map { it.members })
        }
        for (invalid in listOf(root.copy(animeType = "Movie"), root.copy(type = "movie"),
            root.copy(id = "imdb:1"), root.copy(animeType = null))) {
            assertEquals(listOf(listOf(original)),
                AnimeSeriesGrouping.cards(listOf(original), base, listOf(invalid)).map { it.members })
        }
        val many = (1..6).map { item(it) }
        val chain = (1..5).associate { "kitsu:$it" to complete(edge(it + 1, "sequel")) } +
            ("kitsu:6" to empty)
        assertEquals(listOf(listOf(many.first())), AnimeSeriesGrouping.cards(
            many.take(1), chain, many.drop(1),
        ).map { it.members })
    }

    // COR-01 — eligible unambiguous continuation with complete evidence groups.
    @Test fun cor01EligibleUnambiguousContinuationWithCompleteEvidenceGroups() {
        val later = item(50024, "2026", "Black Clover 2nd Season")
        val first = item(13209, "2017", "Black Clover")
        val unrelated = item(7)
        val cards = AnimeSeriesGrouping.cards(listOf(later, unrelated, first), mapOf(
            later.id to complete(edge(13209, "prequel")),
            first.id to complete(edge(50024, "sequel")),
            unrelated.id to empty,
        ))
        assertEquals(2, cards.size)
        assertEquals(first, cards[0].representative)
        assertEquals(listOf(first.id, later.id), cards[0].members.map { it.id })
        assertEquals(unrelated, cards[1].representative)
    }

    @Test fun cor01SingleNonContradictoryDirectionIsSufficient() {
        val a = item(1, "2000")
        val b = item(2, "2001")
        val cards = AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
            a.id to complete(edge(2, "sequel")),
            b.id to empty,
        ))
        assertEquals(1, cards.size)
        assertEquals(listOf(a.id, b.id), cards.single().members.map { it.id })
    }

    // COR-02 — parent-only, ambiguous branch, incompatible/unknown format and unrelated production.
    @Test fun cor02ParentStoryAloneNeverAuthorizesAMerge() {
        val a = item(1)
        val b = item(2)
        val cards = AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
            a.id to complete(edge(2, "parent_story")),
            b.id to complete(edge(1, "parent_story")),
        ))
        assertEquals(listOf(listOf(a), listOf(b)), cards.map { it.members })
    }

    @Test fun cor02AmbiguousBranchingContinuationStaysSeparate() {
        val a = item(1, "2000")
        val b = item(2, "2001")
        val c = item(3, "2002")
        val cards = AnimeSeriesGrouping.cards(listOf(a, b, c), mapOf(
            a.id to complete(edge(2, "sequel"), edge(3, "sequel")),
            b.id to empty,
            c.id to empty,
        ))
        assertEquals(3, cards.size)
        assertEquals(listOf(listOf(a), listOf(b), listOf(c)), cards.map { it.members })
    }

    @Test fun cor02IncompatibleOrUnknownFormatNeverJoins() {
        for (format in listOf("Movie", "OVA", "Special", "music", "TV Special", "remake", null)) {
            val a = item(1, "2000")
            val b = item(2, "2001", animeType = format)
            val cards = AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
                a.id to complete(edge(2, "sequel")),
                b.id to empty,
            ))
            assertEquals("format=$format", 2, cards.size)
        }
        // An unknown source format fails closed even when the destination is verified.
        val unknown = item(1, "2000", animeType = null)
        val known = item(2, "2001")
        assertEquals(2, AnimeSeriesGrouping.cards(listOf(unknown, known), mapOf(
            unknown.id to complete(edge(2, "sequel")),
            known.id to empty,
        )).size)
    }

    @Test fun cor02UnrelatedProductionRolesStaySeparate() {
        for (role in listOf("side_story", "spin_off", "alternative", "adaptation", "summary",
            "full_story", "remake", "", "ambiguous")) {
            val a = item(1)
            val b = item(2)
            val cards = AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
                a.id to complete(edge(2, role)),
                b.id to empty,
            ))
            assertEquals(role, 2, cards.size)
        }
        assertEquals(2, AnimeSeriesGrouping.cards(listOf(item(1), item(2)), emptyMap()).size)
    }

    // COR-03 — a verified serialized ONA/Donghua continuation is not rejected for being ONA.
    @Test fun cor03VerifiedSerializedOnaContinuationIsEligible() {
        val donghua = item(1, "2018", "Donghua", animeType = "ONA")
        val sequel = item(2, "2020", "Donghua 2", animeType = "ONA")
        val cards = AnimeSeriesGrouping.cards(listOf(donghua, sequel), mapOf(
            donghua.id to complete(edge(2, "sequel")),
            sequel.id to empty,
        ))
        assertEquals(1, cards.size)
        assertEquals(listOf(donghua.id, sequel.id), cards.single().members.map { it.id })

        // Kitsu's own declared subtype is equally valid format evidence for both endpoints.
        val tv = item(3, "2021", animeType = null)
        val ona = item(4, "2022", animeType = null)
        val viaKitsu = AnimeSeriesGrouping.cards(listOf(tv, ona), mapOf(
            tv.id to complete(edge(4, "sequel", subtype = "ONA")),
            ona.id to complete(edge(3, "prequel", subtype = "TV")),
        ))
        assertEquals(1, viaKitsu.size)
        assertEquals(listOf(tv.id, ona.id), viaKitsu.single().members.map { it.id })
    }

    // COR-04 — one member's failed/incomplete lookup keeps the whole component separate.
    @Test fun cor04FailedOrIncompleteMemberEvidenceKeepsTheComponentSeparate() {
        val a = item(1, "2000")
        val b = item(2, "2001")
        for (failure in listOf(RelationEvidence.Failed, RelationEvidence.Incomplete)) {
            val cards = AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
                a.id to complete(edge(2, "sequel")),
                b.id to failure,
            ))
            assertEquals(failure.toString(), listOf(listOf(a), listOf(b)), cards.map { it.members })
        }
        // Missing evidence is not an implicit success either.
        assertEquals(2, AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
            a.id to complete(edge(2, "sequel")),
        )).size)
    }

    // COR-05 — a genuinely empty complete answer is not a failure and never vetoes a real pair.
    @Test fun cor05CompleteEmptyIsARealAnswerWhileFailuresNeverGroup() {
        val a = item(1, "2000")
        val b = item(2, "2001")
        assertEquals(2, AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
            a.id to empty,
            b.id to empty,
        )).size)
        assertEquals(1, AnimeSeriesGrouping.cards(listOf(a, b), mapOf(
            a.id to complete(edge(2, "sequel")),
            b.id to empty,
        )).size)
    }

    // COR-07 — raw provider identity and truthful labels survive grouping.
    @Test fun cor07RawProviderIdentityAndTruthfulLabelsArePreserved() {
        val first = item(13209, "2017", "Black Clover")
        val later = item(50024, "2026", "Black Clover 2nd Season")
        val card = AnimeSeriesGrouping.cards(listOf(later, first), mapOf(
            later.id to complete(edge(13209, "prequel")),
            first.id to complete(edge(50024, "sequel")),
        )).single()
        assertEquals(listOf("kitsu:13209", "kitsu:50024"), card.members.map { it.id })
        assertEquals(listOf("series", "series"), card.members.map { it.type })
        assertEquals(listOf("Black Clover", "Black Clover 2nd Season"), card.members.map { it.name })
        assertEquals(listOf("2017", "2026"), card.members.map { it.releaseInfo })
        assertEquals(listOf("TV", "TV"), card.members.map { it.animeType })
        assertEquals(first, card.representative)
        assertTrue(card.presentationId.startsWith("anime-group:"))
        assertTrue(card.members.none { it.id.startsWith("anime-group:") })
    }

    // COR-08 — conflict veto, cycles, MAX_MEMBERS and pagination stay correct.
    @Test fun cor08ConflictVetoCyclesAndOversizedComponentsFailSafely() {
        assertEquals(3, AnimeSeriesGrouping.cards(listOf(item(1), item(2), item(3)), mapOf(
            "kitsu:1" to complete(edge(2, "sequel"), edge(3, "sequel")),
            "kitsu:2" to complete(edge(1, "sequel"), edge(3, "sequel")),
            "kitsu:3" to empty,
        )).size)
        assertEquals(3, AnimeSeriesGrouping.cards(listOf(item(1), item(2), item(3)), mapOf(
            "kitsu:1" to complete(edge(2, "sequel")),
            "kitsu:2" to complete(edge(3, "sequel")),
            "kitsu:3" to complete(edge(1, "sequel")),
        )).size)
        val items = (1..65).map { item(it) }
        val evidence = (1..64).associate { "kitsu:$it" to complete(edge(it + 1, "sequel")) } +
            ("kitsu:65" to empty)
        assertEquals(items, AnimeSeriesGrouping.cards(items, evidence).map { it.representative })
    }

    @Test fun cor08LaterPagesAndDuplicatesRecomputeWithoutLosingAnyUngroupedEntries() {
        val a = item(1, "2000"); val b = item(2, "2001"); val c = item(3)
        val proof = mapOf(a.id to complete(edge(2, "sequel")), b.id to empty)
        assertEquals(listOf(a, c), AnimeSeriesGrouping.cards(listOf(a, c), proof).map { it.representative })
        val cards = AnimeSeriesGrouping.cards(listOf(a, c, a, b, item(4)), proof)
        assertEquals(listOf(a, c, item(4)), cards.map { it.representative })
        assertEquals(setOf(a, b, c, item(4)), cards.flatMap { it.members }.toSet())
    }

    @Test fun cor08ReleaseYearThenRawIdOrderIsDeterministicWithoutInferringSeasons() {
        val originals = listOf(item(3, null), item(2, "2001–2002"), item(1, "2001"))
        val cards = AnimeSeriesGrouping.cards(originals, mapOf(
            "kitsu:1" to complete(edge(2, "sequel")),
            "kitsu:2" to complete(edge(3, "sequel")),
            "kitsu:3" to empty,
        ))
        assertEquals(listOf("kitsu:1", "kitsu:2", "kitsu:3"), cards.single().members.map { it.id })
    }

    @Test fun presentationIdUsesOnlySortedMemberSetAndNeverReplacesProviderIdentity() {
        val a = item(1, "2000")
        val b = item(2, "2001")
        val evidence = mapOf(a.id to complete(edge(2, "sequel")), b.id to empty)
        val first = AnimeSeriesGrouping.cards(listOf(a, b), evidence).single()
        val reversed = AnimeSeriesGrouping.cards(listOf(b.copy(name = "Renamed"), a), evidence).single()
        assertEquals(first.presentationId, reversed.presentationId)
        assertTrue(first.presentationId.startsWith("anime-group:"))
        assertEquals(listOf("kitsu:1", "kitsu:2"), first.members.map { it.id })
        assertEquals("kitsu:1", first.representative.id)
        assertNotEquals(first.presentationId, AnimeSeriesCard(listOf(a)).presentationId)
    }

    @Test fun conflictingDirectionsAndExcludedProofsVetoGroupingEvenViaAnotherPath() {
        for (conflict in listOf("sequel", "side_story", "unknown")) {
            val cards = AnimeSeriesGrouping.cards(listOf(item(1), item(2), item(3)), mapOf(
                "kitsu:1" to complete(edge(2, "sequel"), edge(3, "sequel")),
                "kitsu:2" to complete(edge(1, conflict), edge(3, "sequel")),
                "kitsu:3" to empty,
            ))
            assertEquals(conflict, 3, cards.size)
        }
    }

    @Test fun sideStoryAcrossSequelChainLeavesThreeSeparateOriginalEntries() {
        val originals = listOf(item(1), item(2), item(3))
        val cards = AnimeSeriesGrouping.cards(originals, mapOf(
            "kitsu:1" to complete(edge(2, "sequel"), edge(3, "side_story")),
            "kitsu:2" to complete(edge(3, "sequel")),
            "kitsu:3" to empty,
        ))
        assertEquals(3, cards.size)
        assertEquals(originals.map { listOf(it) }, cards.map { it.members })
    }

    @Test fun sequelChainWithoutSideStoryStillGroupsAllThreeEntries() {
        val originals = listOf(item(1), item(2), item(3))
        val cards = AnimeSeriesGrouping.cards(originals, mapOf(
            "kitsu:1" to complete(edge(2, "sequel")),
            "kitsu:2" to complete(edge(3, "sequel")),
            "kitsu:3" to empty,
        ))
        assertEquals(1, cards.size)
        assertEquals(originals, cards.single().members)
    }

    @Test fun conflictPairsOutsideComponentDoNotVetoUnrelatedGrouping() {
        val originals = (1..4).map { item(it) }
        val cards = AnimeSeriesGrouping.cards(originals, mapOf(
            "kitsu:1" to complete(edge(2, "sequel")),
            "kitsu:2" to complete(edge(3, "side_story")),
            "kitsu:3" to complete(edge(4, "spin_off")),
            "kitsu:4" to empty,
        ))
        assertEquals(listOf(originals.take(2), listOf(originals[2]), listOf(originals[3])),
            cards.map { it.members })
    }

    @Test fun conflictVetoPreservesEveryEntryAndUnrelatedGroupedComponent() {
        val originals = listOf(item(3), item(4), item(1), item(5), item(2))
        val cards = AnimeSeriesGrouping.cards(originals, mapOf(
            "kitsu:1" to complete(edge(2, "sequel"), edge(3, "side_story")),
            "kitsu:2" to complete(edge(3, "sequel")),
            "kitsu:3" to empty,
            "kitsu:4" to complete(edge(5, "sequel")),
            "kitsu:5" to empty,
        ))
        assertEquals(listOf(listOf(item(3)), listOf(item(4), item(5)), listOf(item(1)), listOf(item(2))),
            cards.map { it.members })
        val members = cards.flatMap { it.members }
        assertEquals(originals.size, members.size)
        assertEquals(originals.toSet(), members.toSet())
    }

    @Test fun everyNonMainRoleVetoesIndirectGroupingInEitherDirection() {
        val originals = listOf(item(1), item(2), item(3))
        for (role in listOf("side_story", "spin_off", "alternative", "adaptation", "summary",
            "full_story", "unknown", "remake", "", "ambiguous")) {
            for (reversed in listOf(false, true)) {
                val first = listOf(edge(2, "sequel")) + if (reversed) emptyList() else listOf(edge(3, role))
                val evidence = mapOf(
                    "kitsu:1" to complete(first),
                    "kitsu:2" to complete(edge(3, "sequel")),
                    "kitsu:3" to if (reversed) complete(edge(1, role)) else empty,
                )
                val cards = AnimeSeriesGrouping.cards(originals, evidence)
                assertEquals("$role reversed=$reversed", originals.map { listOf(it) }, cards.map { it.members })
            }
        }
    }

    @Test fun moviesForeignIdsAndMissingDestinationsCannotBecomeMembers() {
        val originals = listOf(item(1), item(2).copy(animeType = "Movie"), item(3).copy(type = "movie"),
            item(4).copy(id = "imdb:4"))
        val evidence = mapOf("kitsu:1" to complete(edge(2, "sequel"), edge(3, "sequel"), edge(99, "sequel"),
            KitsuRelation("imdb:4", "sequel")))
        assertEquals(originals, AnimeSeriesGrouping.cards(originals, evidence).map { it.representative })
        assertEquals(2, AnimeSeriesGrouping.cards(listOf(item(1), item(2)),
            mapOf("kitsu:1" to complete(KitsuRelation("kitsu:2", "sequel", movie = true)))).size)
    }

    @Test fun cyclesSelfEdgesAndConflictingRawTypesFailSafely() {
        assertEquals(3, AnimeSeriesGrouping.cards(listOf(item(1), item(2), item(3)), mapOf(
            "kitsu:1" to complete(edge(2, "sequel"), edge(1, "prequel")),
            "kitsu:2" to complete(edge(3, "sequel")),
            "kitsu:3" to complete(edge(1, "sequel")),
        )).size)
        assertEquals(1, AnimeSeriesGrouping.cards(listOf(item(1)),
            mapOf("kitsu:1" to complete(edge(1, "sequel")))).size)
        assertEquals(3, AnimeSeriesGrouping.cards(listOf(item(1), item(1).copy(type = "anime"), item(2)),
            mapOf("kitsu:1" to complete(edge(2, "sequel")), "kitsu:2" to empty)).size)
    }

    @Test fun oversizedComponentLeavesEveryOriginalCardVisible() {
        val items = (1..65).map { item(it) }
        val evidence = (1..64).associate { "kitsu:$it" to complete(edge(it + 1, "sequel")) } +
            ("kitsu:65" to empty)
        assertEquals(items, AnimeSeriesGrouping.cards(items, evidence).map { it.representative })
    }
}
