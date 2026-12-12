package com.example

import com.example.data.NarasannaFamilyTreeBuilder
import com.example.domain.Gender
import com.example.domain.KinshipEngine
import com.example.domain.KinshipPack
import com.example.domain.TreeLayoutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NarasannaFamilyTreeTest {

    @Test
    fun datasetIntegrity_deduplicatesSharedChildren_andPreservesDistinctSameNameRelatives() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val persons = bundle.persons
        val unions = bundle.unions
        val personById = persons.associateBy { it.id }

        // Exact unique node count & unique IDs (108: Devanath spouse unknown, Chidananda + Kavitha -> Vikas, Ullas)
        assertEquals(108, persons.size)
        assertEquals(persons.size, personById.size)
        assertEquals(unions.size, unions.map { it.id }.toSet().size)

        // Verify Devanath's spouse is unknown (Kavitha removed from Devanath)
        val devanathUnion = unions.firstOrNull { it.partnerAId == "p_devanath" || it.partnerBId == "p_devanath" }
        assertNotNull("Devanath must still have his children union", devanathUnion)
        assertEquals("Devanath's spouse name is not known", "", devanathUnion!!.partnerBId)
        assertEquals(listOf("p_priyanka", "p_ambika", "p_deepika"), devanathUnion.childIds)

        // Verify Chidananda's wife is Kavitha with children Vikas and Ullas
        val kavitha = personById["p_kavitha_chidananda"]
        assertNotNull("Kavitha must exist as Chidananda's wife", kavitha)
        assertEquals("Kavitha", kavitha!!.fullName)
        assertEquals(Gender.FEMALE.name, kavitha.gender)
        val vikas = personById["p_vikas"]
        val ullas = personById["p_ullas"]
        assertNotNull("Vikas must exist as Chidananda & Kavitha's child", vikas)
        assertNotNull("Ullas must exist as Chidananda & Kavitha's child", ullas)
        assertEquals("Vikas", vikas!!.fullName)
        assertEquals("Ullas", ullas!!.fullName)
        val chidanandaUnion = unions.firstOrNull { it.id == "u_chidananda_kavitha" }
        assertNotNull("Chidananda & Kavitha union must exist", chidanandaUnion)
        assertEquals("p_chidananda", chidanandaUnion!!.partnerAId)
        assertEquals("p_kavitha_chidananda", chidanandaUnion.partnerBId)
        assertEquals(listOf("p_vikas", "p_ullas"), chidanandaUnion.childIds)

        // Every person must have explicit MALE or FEMALE gender and no placeholder "Deceased" person
        assertTrue(
            "All nodes must have explicit MALE or FEMALE gender",
            persons.none { Gender.fromRaw(it.gender) == Gender.OTHER }
        )
        assertTrue(
            "Prakash's 'spouse: Deceased' must be bio metadata, not a PersonNode",
            persons.none { it.fullName.equals("Deceased", ignoreCase = true) }
        )
        assertTrue(
            personById["p_prakash"]!!.bio.contains("Spouse deceased", ignoreCase = true)
        )

        // Every union reference must point to valid person IDs
        for (union in unions) {
            assertTrue("Missing partnerA ${union.partnerAId}", union.partnerAId in personById)
            if (union.partnerBId.isNotBlank()) {
                assertTrue("Missing partnerB ${union.partnerBId}", union.partnerBId in personById)
            }
            for (cid in union.childIds) {
                assertTrue("Missing child $cid in union ${union.id}", cid in personById)
            }
        }

        // Every person has at most ONE parent union (zero duplicate child links across inter-branch marriages)
        val childParentUnionCount = mutableMapOf<String, Int>()
        for (union in unions) {
            for (cid in union.childIds) {
                childParentUnionCount[cid] = (childParentUnionCount[cid] ?: 0) + 1
            }
        }
        val duplicateChildren = childParentUnionCount.filterValues { it > 1 }
        assertTrue("No child may appear in multiple parent unions: $duplicateChildren", duplicateChildren.isEmpty())

        // Shared cross-cousin children appear strictly once by name
        for (sharedName in listOf("Bhavya", "Chandrika", "Harish", "Niveditha", "Ajay", "Anusha")) {
            val matches = persons.filter { it.fullName == sharedName }
            assertEquals("Shared cross-cousin child '$sharedName' must be deduplicated to 1 node", 1, matches.size)
        }

        // Distinct same-name relatives remain separate nodes
        assertEquals(2, persons.count { it.fullName == "Kenchamma" })
        assertEquals(3, persons.count { it.fullName == "Siddappa" })
        assertEquals(2, persons.count { it.fullName == "Lakshmamma" })
        assertEquals(2, persons.count { it.fullName == "Ramu" })
        assertEquals(2, persons.count { it.fullName == "Anil" })
        assertEquals(2, persons.count { it.fullName == "Srinivas" })
        assertEquals(2, persons.count { it.fullName == "Renukamma" })
        assertEquals(2, persons.count { it.fullName == "Babu" })
    }

    @Test
    fun layoutEngine_places7Generations_multiSpouseSiddappa_andAll5CrossCousinsPlanarWithZeroOverlap() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val layout = TreeLayoutEngine.computeLayout(
            persons = bundle.persons,
            unions = bundle.unions,
            mePersonId = NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID
        )

        // All 106 persons placed, zero cross-generation portals needed
        assertEquals(bundle.persons.size, layout.nodes.size)
        assertEquals(bundle.persons.size, layout.totalPersonCount)
        assertEquals(0, layout.portalNodes.size)

        // Verify all 7 generation tiers (0..6)
        val generations = layout.nodes.values.map { it.generation }.toSet()
        assertEquals(setOf(0, 1, 2, 3, 4, 5, 6), generations)
        assertEquals(0, layout.nodes["p_narasanna"]!!.generation)
        assertEquals(1, layout.nodes["p_eerappa"]!!.generation)
        assertEquals(2, layout.nodes["p_chikkamurukannappa"]!!.generation)
        assertEquals(2, layout.nodes["p_puttappa"]!!.generation)
        assertEquals(3, layout.nodes["p_siddappa_g4"]!!.generation)
        assertEquals(4, layout.nodes["p_chidananda"]!!.generation)
        assertEquals(5, layout.nodes["p_harish"]!!.generation)
        assertEquals(6, layout.nodes["p_bhanu"]!!.generation)
        assertEquals(6, layout.nodes["p_harshitha"]!!.generation)

        // Verify Siddappa's two marriages: [Ammanni] -- [Siddappa] -- [Jayamma]
        val ammanniNode = layout.nodes["p_ammanni"]!!
        val siddappaNode = layout.nodes["p_siddappa_g4"]!!
        val jayammaNode = layout.nodes["p_jayamma"]!!
        assertEquals(3, ammanniNode.generation)
        assertEquals(3, jayammaNode.generation)
        assertTrue("Ammanni (1st wife) should be to the left of Siddappa", ammanniNode.x < siddappaNode.x)
        assertTrue("Jayamma (2nd wife) should be to the right of Siddappa", jayammaNode.x > siddappaNode.x)
        assertNotNull(layout.unionBars.firstOrNull { it.union.id == "u_siddappa_ammanni" })
        assertNotNull(layout.unionBars.firstOrNull { it.union.id == "u_siddappa_jayamma" })

        // Verify all 5 inter-branch cross-cousin marriages are detected, aligned, and strictly adjacent
        val expectedCrossUnions = listOf(
            Triple("u_cross_anil_suma", "p_anil_suvarnamma", "p_suma"),
            Triple("u_cross_ranganath_sarojamma", "p_tl_ranganath", "p_sarojamma"),
            Triple("u_cross_srinivas_savithramma", "p_srinivas_lakshmamma", "p_savithramma"),
            Triple("u_cross_ramanjinappa_renukamma", "p_ramanjinappa", "p_renukamma_kenchamma"),
            Triple("u_cross_shivakumar_parvathamma", "p_shivakumar", "p_parvathamma")
        )

        for ((unionId, partnerAId, partnerBId) in expectedCrossUnions) {
            assertTrue("Cross-cousin union $unionId must be in intraFamilyUnionIds", unionId in layout.intraFamilyUnionIds)
            val nodeA = layout.nodes[partnerAId]!!
            val nodeB = layout.nodes[partnerBId]!!
            assertEquals("Cross-cousin spouses $partnerAId & $partnerBId must share generation", nodeA.generation, nodeB.generation)
            assertEquals("Cross-cousin spouses $partnerAId & $partnerBId must share Y", nodeA.y, nodeB.y, 0.5f)

            val minX = minOf(nodeA.x, nodeB.x)
            val maxX = maxOf(nodeA.x, nodeB.x)
            val blockers = layout.nodes.values.filter {
                it.generation == nodeA.generation &&
                    it.person.id != partnerAId &&
                    it.person.id != partnerBId &&
                    it.x > minX && it.x < maxX
            }
            assertTrue(
                "Cross-cousin union $unionId ($partnerAId + $partnerBId) must be directly adjacent without cards between them; blockers=${blockers.map { it.person.id }}",
                blockers.isEmpty()
            )
            assertNotNull("Union bar for $unionId must be rendered", layout.unionBars.firstOrNull { it.union.id == unionId })
        }

        // Non-overlap invariant across ALL 106 cards in all 7 generations
        val cardWidth = TreeLayoutEngine.NODE_CARD_WIDTH
        val byGen = layout.nodes.values.groupBy { it.generation }
        for ((gen, nodesInGen) in byGen) {
            val sorted = nodesInGen.sortedBy { it.x }
            for (i in 0 until sorted.lastIndex) {
                val gap = abs(sorted[i + 1].x - sorted[i].x)
                assertTrue(
                    "Cards ${sorted[i].person.id} and ${sorted[i + 1].person.id} overlap in gen $gen (delta=$gap, cardWidth=$cardWidth)",
                    gap >= cardWidth + 16f
                )
            }
        }
    }

    @Test
    fun kinshipEngine_resolvesKannadaRelationshipsAcrossAll7Generations() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val kinships = KinshipEngine.resolveAllKinships(
            mePersonId = NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID,
            persons = bundle.persons,
            unions = bundle.unions,
            pack = KinshipPack.KANNADA
        )

        assertEquals(bundle.persons.size, kinships.size)
        assertEquals("Appa", kinships["p_kenchappa"]?.regionalTerm)
        assertEquals("Amma", kinships["p_marakka"]?.regionalTerm)
        assertEquals("Ajja", kinships["p_chikkamurukannappa"]?.regionalTerm)
        assertEquals("Ajji", kinships["p_kenchamma_g3"]?.regionalTerm)
        assertFalse(kinships["p_narasanna"]?.regionalTerm.isNullOrBlank())
        assertFalse(kinships["p_harish"]?.regionalTerm.isNullOrBlank())
        assertFalse(kinships["p_bhanu"]?.regionalTerm.isNullOrBlank())
    }

    @Test
    fun defaultGen1To4Collapse_shows23Members_noBackgroundBoxes_andCleanCoupleExpandPills() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val defaultCollapsed = TreeLayoutEngine.defaultCollapsedBranchIds(bundle.persons, bundle.unions)
        val layout = TreeLayoutEngine.computeLayout(
            persons = bundle.persons,
            unions = bundle.unions,
            collapsedBranchIds = defaultCollapsed,
            mePersonId = NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID
        )

        // Zero background family enclosure boxes
        assertTrue("Family background enclosure boxes must be removed", layout.nestedGroups.isEmpty())

        // Only Generations 1–4 (0..3) visible on initial load: 1 + 1 + 4 + 17 = 23 people
        assertEquals(23, layout.nodes.size)
        assertEquals(setOf(0, 1, 2, 3), layout.nodes.values.map { it.generation }.toSet())
        assertEquals(108 - 23, layout.hiddenPersonCount)

        // Verify Gen 4 couple expand pills show accurate direct child counts
        val toggleByBranch = layout.branchToggles.associateBy { it.branchKey }
        assertTrue(toggleByBranch["u_ajjappa_gangamma"]!!.isCollapsed)
        assertEquals(6, toggleByBranch["u_ajjappa_gangamma"]!!.directChildCount)
        assertEquals(2, toggleByBranch["u_siddappa_ammanni"]!!.directChildCount)
        assertEquals(4, toggleByBranch["u_siddappa_jayamma"]!!.directChildCount)
        assertEquals(4, toggleByBranch["u_lakshmamma_thammanna"]!!.directChildCount)
        assertEquals(6, toggleByBranch["u_kenchamma_siddappa"]!!.directChildCount)

        // Verify side-by-side remarriage order on Siddappa's two union bars
        val u1 = layout.unionBars.first { it.union.id == "u_siddappa_ammanni" }
        val u2 = layout.unionBars.first { it.union.id == "u_siddappa_jayamma" }
        assertEquals(1, u1.marriageOrder)
        assertEquals(2, u2.marriageOrder)
    }

    @Test
    fun partialBranchExpand_revealsOnlyThatBranch_emitsCrossBranchPortalBadge_andIsolatesRemarriageHalfSiblings() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val defaultCollapsed = TreeLayoutEngine.defaultCollapsedBranchIds(bundle.persons, bundle.unions)

        // 1. Expand ONLY Ajjappa & Gangamma
        val ajjappaExpanded = TreeLayoutEngine.computeLayout(
            persons = bundle.persons,
            unions = bundle.unions,
            collapsedBranchIds = defaultCollapsed - "u_ajjappa_gangamma",
            mePersonId = NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID
        )
        assertTrue("Savithramma should become visible under Ajjappa", "p_savithramma" in ajjappaExpanded.nodes)
        assertFalse("Srinivas (under collapsed Lakshmamma) stays hidden", "p_srinivas_lakshmamma" in ajjappaExpanded.nodes)
        assertFalse("Gen 6 grandchildren stay folded until clicked", "p_harish" in ajjappaExpanded.nodes)

        // Savithramma must carry a local Cross-Branch Portal Badge linking to Srinivas (3 children) with NO crossing bar
        val savithrammaBadge = ajjappaExpanded.crossBranchBadges.firstOrNull {
            it.ownerPersonId == "p_savithramma" && it.unionId == "u_cross_srinivas_savithramma"
        }
        assertNotNull("Expected CrossBranchPortalBadge on Savithramma", savithrammaBadge)
        assertEquals("p_srinivas_lakshmamma", savithrammaBadge!!.spousePersonId)
        assertEquals(3, savithrammaBadge.childCount)
        assertFalse(savithrammaBadge.spouseIsVisible)
        assertFalse(savithrammaBadge.isCompactUnionTag)
        assertTrue(
            "No long crossing horizontal union bar should be drawn for u_cross_srinivas_savithramma",
            ajjappaExpanded.unionBars.none { it.union.id == "u_cross_srinivas_savithramma" && it.endX > it.startX + 4f }
        )

        // 2. Expand ONLY Siddappa's 1st marriage (Ammanni) — Jayamma's children remain collapsed!
        val ammanniOnly = TreeLayoutEngine.computeLayout(
            persons = bundle.persons,
            unions = bundle.unions,
            collapsedBranchIds = defaultCollapsed - "u_siddappa_ammanni",
            mePersonId = NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID
        )
        assertTrue("Maranna (Ammanni's son) should be visible", "p_maranna" in ammanniOnly.nodes)
        assertTrue("Suvarnamma (Ammanni's daughter) should be visible", "p_suvarnamma" in ammanniOnly.nodes)
        assertFalse("Manjula (Jayamma's daughter) must stay collapsed", "p_manjula" in ammanniOnly.nodes)
        assertFalse("Prakash (Jayamma's son) must stay collapsed", "p_prakash" in ammanniOnly.nodes)

        // 3. Ancestor reveal helper finds exact unions to reveal Harish (Gen 6)
        val ancestorsOfHarish = TreeLayoutEngine.ancestorUnionIdsOf("p_harish", bundle.persons, bundle.unions)
        assertTrue("u_cross_srinivas_savithramma" in ancestorsOfHarish)
        assertTrue("u_lakshmamma_thammanna" in ancestorsOfHarish)
        assertTrue("u_ajjappa_gangamma" in ancestorsOfHarish)
    }
}
