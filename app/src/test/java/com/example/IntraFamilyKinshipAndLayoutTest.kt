package com.example

import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.GraphValidationResult
import com.example.domain.KinshipEngine
import com.example.domain.KinshipPack
import com.example.domain.PersonNode
import com.example.domain.TreeLayoutEngine
import com.example.domain.UnionEdge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Unit tests for Consanguineous / Intra-Family Marriages & Multi-Path Kinship Engine
 * on a 4-generation Indian family graph (2+ children per union) containing both:
 *  - Case A: Same-generation cross-cousin marriage (Aarav [Gen 3] + Shreya [Gen 3])
 *  - Case B: Cross-generation uncle-niece (Mama-Niece) marriage (Kiran [Gen 2] + Diya [Gen 3])
 */
class IntraFamilyKinshipAndLayoutTest {

    private data class FourGenFixture(
        val persons: List<PersonNode>,
        val unions: List<UnionEdge>
    )

    private fun buildFourGenerationIndianFamily(): FourGenFixture {
        fun person(id: String, name: String, gender: Gender, birthYear: Long): PersonNode =
            PersonNode(
                id = id,
                treeId = "test_tree",
                fullName = name,
                gender = gender.name,
                birthYear = birthYear
            )

        // Generation 1 (Paternal & Maternal Grandparents)
        val raghavendra = person("p_raghavendra", "Raghavendra Rao", Gender.MALE, 1938)
        val lakshmi = person("p_lakshmi", "Lakshmi Devi", Gender.FEMALE, 1942)
        val venkatesh = person("p_venkatesh", "Venkatesh Murthy", Gender.MALE, 1940)
        val sarada = person("p_sarada", "Sarada Murthy", Gender.FEMALE, 1945)

        // Generation 2 (Parents, Uncles & Aunts — 2+ children per Gen 1 union)
        val prakash = person("p_prakash", "Prakash Rao", Gender.MALE, 1962)
        val rekha = person("p_rekha", "Rekha Rao", Gender.FEMALE, 1966)
        val suresh = person("p_suresh", "Suresh Rao", Gender.MALE, 1966)
        val nandini = person("p_nandini", "Nandini Hegde", Gender.FEMALE, 1969)
        val mohan = person("p_mohan", "Mohan Hegde", Gender.MALE, 1965)

        val kavitha = person("p_kavitha", "Kavitha Rao", Gender.FEMALE, 1970)
        val kiran = person("p_kiran", "Kiran Murthy", Gender.MALE, 1974) // Maternal Uncle (Mama)

        // Generation 3 (Viewer, Siblings & Cousins — 2+ children per Gen 2 union)
        val rohan = person("p_rohan", "Rohan Rao", Gender.MALE, 1989)
        val meera = person("p_meera", "Meera Rao", Gender.FEMALE, 1992)

        val aarav = person("p_aarav", "Aarav Rao", Gender.MALE, 1994) // Viewer
        val diya = person("p_diya", "Diya Rao", Gender.FEMALE, 1997)   // Aarav's younger sister (marries Mama Kiran)

        val shreya = person("p_shreya", "Shreya Hegde", Gender.FEMALE, 1996) // Atte's daughter (marries cross-cousin Aarav)
        val karan = person("p_karan", "Karan Hegde", Gender.MALE, 1999)      // Atte's son (3-hop blood cousin)

        // Generation 4 (Children of intra-family unions — 2 children each)
        val ved = person("p_ved", "Ved Rao", Gender.MALE, 2021)
        val ira = person("p_ira", "Ira Rao", Gender.FEMALE, 2024)
        val anvi = person("p_anvi", "Anvi Murthy", Gender.FEMALE, 2023)
        val dev = person("p_dev", "Dev Murthy", Gender.MALE, 2025)

        val persons = listOf(
            raghavendra, lakshmi, venkatesh, sarada,
            prakash, rekha, suresh, nandini, mohan, kavitha, kiran,
            rohan, meera, aarav, diya, shreya, karan,
            ved, ira, anvi, dev
        )

        val unions = listOf(
            // Gen 1 -> Gen 2 (3 children on paternal side, 2 children on maternal side)
            UnionEdge(
                id = "u_pat_gp",
                treeId = "test_tree",
                partnerAId = raghavendra.id,
                partnerBId = lakshmi.id,
                childIds = listOf(prakash.id, suresh.id, nandini.id)
            ),
            UnionEdge(
                id = "u_mat_gp",
                treeId = "test_tree",
                partnerAId = venkatesh.id,
                partnerBId = sarada.id,
                childIds = listOf(kavitha.id, kiran.id)
            ),
            // Gen 2 -> Gen 3 (2 children per union)
            UnionEdge(
                id = "u_doddappa",
                treeId = "test_tree",
                partnerAId = prakash.id,
                partnerBId = rekha.id,
                childIds = listOf(rohan.id, meera.id)
            ),
            UnionEdge(
                id = "u_parents",
                treeId = "test_tree",
                partnerAId = suresh.id,
                partnerBId = kavitha.id,
                childIds = listOf(aarav.id, diya.id)
            ),
            UnionEdge(
                id = "u_atte",
                treeId = "test_tree",
                partnerAId = nandini.id,
                partnerBId = mohan.id,
                childIds = listOf(shreya.id, karan.id)
            ),
            // Case A — Same-Generation Cross-Cousin Union (Gen 3 + Gen 3 -> Gen 4)
            UnionEdge(
                id = "u_cousin_marriage",
                treeId = "test_tree",
                partnerAId = aarav.id,
                partnerBId = shreya.id,
                childIds = listOf(ved.id, ira.id)
            ),
            // Case B — Cross-Generation Mama-Niece Union (Gen 2 + Gen 3 -> Gen 4)
            UnionEdge(
                id = "u_mama_niece_marriage",
                treeId = "test_tree",
                partnerAId = kiran.id,
                partnerBId = diya.id,
                childIds = listOf(anvi.id, dev.id)
            )
        )

        return FourGenFixture(persons, unions)
    }

    // -------------------------------------------------------------------------
    // 1. Graph Data Integrity & Cycle Prevention Tests
    // -------------------------------------------------------------------------

    @Test
    fun cycleValidator_allowsCollateralIntraFamilyUnions_andRejectsLinealLoops() {
        val fixture = buildFourGenerationIndianFamily()
        val baseUnions = fixture.unions.filterNot {
            it.id == "u_cousin_marriage" || it.id == "u_mama_niece_marriage"
        }

        // Collateral intra-family unions MUST be allowed
        assertEquals(
            GraphValidationResult.Valid,
            GraphCycleValidator.validateUnion("p_aarav", "p_shreya", baseUnions)
        )
        assertEquals(
            GraphValidationResult.Valid,
            GraphCycleValidator.validateUnion("p_kiran", "p_diya", baseUnions)
        )

        // Self-union MUST be rejected
        assertTrue(
            GraphCycleValidator.validateUnion("p_aarav", "p_aarav", fixture.unions) is GraphValidationResult.Rejected
        )

        // Duplicate union (in either partner order) MUST be rejected
        assertTrue(
            GraphCycleValidator.validateUnion("p_shreya", "p_aarav", fixture.unions) is GraphValidationResult.Rejected
        )

        // Direct lineal ancestor-descendant marriages MUST be rejected:
        // Parent <-> Child
        assertTrue(
            GraphCycleValidator.validateUnion("p_suresh", "p_aarav", fixture.unions) is GraphValidationResult.Rejected
        )
        assertTrue(
            GraphCycleValidator.validateUnion("p_aarav", "p_kavitha", fixture.unions) is GraphValidationResult.Rejected
        )
        // Grandparent <-> Grandchild
        assertTrue(
            GraphCycleValidator.validateUnion("p_raghavendra", "p_aarav", fixture.unions) is GraphValidationResult.Rejected
        )
        assertTrue(
            GraphCycleValidator.validateUnion("p_diya", "p_sarada", fixture.unions) is GraphValidationResult.Rejected
        )
        // Great-grandparent <-> Great-grandchild
        assertTrue(
            GraphCycleValidator.validateUnion("p_raghavendra", "p_ved", fixture.unions) is GraphValidationResult.Rejected
        )
        assertTrue(
            GraphCycleValidator.validateUnion("p_anvi", "p_venkatesh", fixture.unions) is GraphValidationResult.Rejected
        )

        // Parent-child cycle MUST be rejected (e.g., making Raghavendra a child of his descendant Ved)
        assertTrue(
            GraphCycleValidator.validateParentChildLink(
                parentIds = listOf("p_ved"),
                childId = "p_raghavendra",
                existingUnions = fixture.unions
            ) is GraphValidationResult.Rejected
        )
    }

    // -------------------------------------------------------------------------
    // 2. Hybrid 2D Generation-Layered DAG Layout Tests
    // -------------------------------------------------------------------------

    @Test
    fun treeLayout_preservesSingleSourceOfTruth_birthLineage_innerEdgeCousins_andPortalNodes() {
        val fixture = buildFourGenerationIndianFamily()
        val layout = TreeLayoutEngine.computeLayout(
            persons = fixture.persons,
            unions = fixture.unions,
            mePersonId = "p_aarav"
        )

        // Single Source of Truth: exactly one primary NodeLayout per person
        assertEquals(fixture.persons.size, layout.nodes.size)
        assertEquals(fixture.persons.size, layout.totalPersonCount)

        // Verify 4 birth-lineage generation tiers (0, 1, 2, 3)
        assertEquals(0, layout.nodes["p_raghavendra"]!!.generation)
        assertEquals(0, layout.nodes["p_venkatesh"]!!.generation)
        assertEquals(1, layout.nodes["p_suresh"]!!.generation)
        assertEquals(1, layout.nodes["p_kavitha"]!!.generation)
        assertEquals(1, layout.nodes["p_kiran"]!!.generation) // Mama stays in Gen 2 (index 1)
        assertEquals(1, layout.nodes["p_nandini"]!!.generation)
        assertEquals(2, layout.nodes["p_aarav"]!!.generation) // Gen 3 (index 2)
        assertEquals(2, layout.nodes["p_diya"]!!.generation)  // Niece stays in Gen 3 (index 2)
        assertEquals(2, layout.nodes["p_shreya"]!!.generation)
        assertEquals(2, layout.nodes["p_karan"]!!.generation)
        assertEquals(3, layout.nodes["p_ved"]!!.generation)   // Gen 4 (index 3)
        assertEquals(3, layout.nodes["p_ira"]!!.generation)
        assertEquals(3, layout.nodes["p_anvi"]!!.generation)
        assertEquals(3, layout.nodes["p_dev"]!!.generation)

        // Intra-family union IDs must include both cross-cousin and Mama-Niece unions
        assertTrue("u_cousin_marriage" in layout.intraFamilyUnionIds)
        assertTrue("u_mama_niece_marriage" in layout.intraFamilyUnionIds)

        // Case A: Same-Generation Cross-Cousin Union (Aarav + Shreya)
        val aaravNode = layout.nodes["p_aarav"]!!
        val shreyaNode = layout.nodes["p_shreya"]!!
        assertEquals(aaravNode.y, shreyaNode.y, 0.5f) // Aligned horizontally on same generation band

        // Verify Aarav and Shreya are strictly adjacent at the inner edges of their sibling groups
        // (no other Gen 3 node or portal card lies between them horizontally)
        val minCousinX = minOf(aaravNode.x, shreyaNode.x)
        val maxCousinX = maxOf(aaravNode.x, shreyaNode.x)
        val gen3PrimaryOthers = layout.nodes.values.filter {
            it.generation == 2 && it.person.id != "p_aarav" && it.person.id != "p_shreya"
        }
        val gen3Portals = layout.portalNodes.filter { it.generation == 2 }
        assertTrue(
            "No Gen 3 primary node should lie between marrying cross-cousins Aarav and Shreya",
            gen3PrimaryOthers.none { it.x > minCousinX && it.x < maxCousinX }
        )
        assertTrue(
            "No Gen 3 portal card should lie between marrying cross-cousins Aarav and Shreya",
            gen3Portals.none { it.x > minCousinX && it.x < maxCousinX }
        )

        val cousinUnionBar = layout.unionBars.firstOrNull { it.union.id == "u_cousin_marriage" }
        assertNotNull("Cross-cousin union bar must be rendered", cousinUnionBar)
        assertEquals(aaravNode.y, cousinUnionBar!!.y, 0.5f)
        assertEquals(2, cousinUnionBar.childCenters.size)

        // Case B: Cross-Generation Mama-Niece Union (Kiran [Gen 2] + Diya [Gen 3])
        assertEquals(1, layout.portalNodes.size)
        val kiranPortal = layout.portalNodes.first()
        assertEquals("p_kiran", kiranPortal.person.id)
        assertEquals("p_diya", kiranPortal.partnerPersonId)
        assertEquals("u_mama_niece_marriage", kiranPortal.unionId)
        assertEquals(2, kiranPortal.generation) // Placed in Gen 3 alongside Diya
        assertEquals(2, kiranPortal.primaryGenerationNumber) // 1-based Gen 2 badge
        assertEquals("Linked Profile (Gen 2)", kiranPortal.badgeLabel)

        val diyaNode = layout.nodes["p_diya"]!!
        assertEquals(diyaNode.y, kiranPortal.y, 0.5f) // Horizontal marriage alignment
        val kiranPrimary = layout.nodes["p_kiran"]!!
        assertTrue(
            "Primary Mama card must stay above Portal card",
            kiranPrimary.y < kiranPortal.y
        )

        // Bridge Arc must link Primary Kiran <-> Portal Kiran
        assertEquals(1, layout.bridgeArcs.size)
        val bridgeArc = layout.bridgeArcs.first()
        assertEquals("u_mama_niece_marriage", bridgeArc.unionId)
        assertEquals("p_kiran", bridgeArc.primaryPersonId)
        assertEquals("p_diya", bridgeArc.partnerPersonId)
        assertEquals(kiranPrimary.x, bridgeArc.startX, 0.5f)
        assertEquals(kiranPrimary.y, bridgeArc.startY, 0.5f)
        assertEquals(kiranPortal.x, bridgeArc.endX, 0.5f)
        assertEquals(kiranPortal.y, bridgeArc.endY, 0.5f)

        // Portal union bar must stay horizontal on Gen 3 and connect to both Gen 4 children
        val portalUnionBar = layout.unionBars.firstOrNull { it.union.id == "u_mama_niece_marriage" }
        assertNotNull(portalUnionBar)
        assertEquals(diyaNode.y, portalUnionBar!!.y, 0.5f)
        assertEquals(2, portalUnionBar.childCenters.size)

        // Non-overlap invariant: No two cards (primary or portal) on the same generation row overlap
        val cardWidth = TreeLayoutEngine.NODE_CARD_WIDTH
        val allCardsByGen = mutableMapOf<Int, MutableList<Pair<String, Float>>>()
        layout.nodes.values.forEach { n ->
            allCardsByGen.getOrPut(n.generation) { mutableListOf() }.add(n.person.id to n.x)
        }
        layout.portalNodes.forEach { p ->
            allCardsByGen.getOrPut(p.generation) { mutableListOf() }.add(p.portalId to p.x)
        }
        allCardsByGen.forEach { (gen, cards) ->
            val sorted = cards.sortedBy { it.second }
            for (i in 0 until sorted.lastIndex) {
                val gap = abs(sorted[i + 1].second - sorted[i].second)
                assertTrue(
                    "Cards ${sorted[i].first} and ${sorted[i + 1].first} overlap in gen $gen (center delta=$gap, cardWidth=$cardWidth)",
                    gap >= cardWidth + 16f
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Multi-Path Regional Kinship Resolver & Privacy Hop Distance Tests
    // -------------------------------------------------------------------------

    @Test
    fun kinshipResolver_returnsDualCulturalTitles_forMamaNieceUnion_acrossRegionalPacks() {
        val fixture = buildFourGenerationIndianFamily()

        // Viewer: Aarav -> Target: Kiran (Mother's brother [Mama] who married Aarav's sister [Bhava])
        val kannada = KinshipEngine.resolveKinship("p_aarav", "p_kiran", fixture.persons, fixture.unions, KinshipPack.KANNADA)
        assertEquals("Bhava (also Mama)", kannada.formattedTerm)
        assertEquals("Bhava", kannada.regionalTerm)
        assertEquals("Mama", kannada.secondaryRegionalTerm)
        assertEquals(2, kannada.hopDistance)
        assertTrue(kannada.withinTwoHops)

        val telugu = KinshipEngine.resolveKinship("p_aarav", "p_kiran", fixture.persons, fixture.unions, KinshipPack.TELUGU)
        assertEquals("Bava (also Mamayya)", telugu.formattedTerm)
        assertEquals(2, telugu.hopDistance)

        val tamil = KinshipEngine.resolveKinship("p_aarav", "p_kiran", fixture.persons, fixture.unions, KinshipPack.TAMIL)
        assertEquals("Machan (also Mama)", tamil.formattedTerm)
        assertEquals(2, tamil.hopDistance)

        val hindi = KinshipEngine.resolveKinship("p_aarav", "p_kiran", fixture.persons, fixture.unions, KinshipPack.HINDI)
        assertEquals("Jija (also Mama)", hindi.formattedTerm)
        assertEquals(2, hindi.hopDistance)
    }

    @Test
    fun kinshipResolver_returnsDualTitles_andMinimumHopPrivacy_forCrossCousinMarriage() {
        val fixture = buildFourGenerationIndianFamily()

        // Viewer: Aarav -> Target: Shreya (Cross-cousin by blood [3 hops], Spouse by marriage [1 hop])
        val shreyaFromAarav = KinshipEngine.resolveKinship(
            viewerId = "p_aarav",
            targetId = "p_shreya",
            persons = fixture.persons,
            unions = fixture.unions,
            pack = KinshipPack.KANNADA
        )
        assertEquals("Hendathi", shreyaFromAarav.regionalTerm)
        assertNotNull("Cross-cousin spouse should retain secondary blood kinship title", shreyaFromAarav.secondaryRegionalTerm)
        assertTrue(
            "Formatted term should show dual relationship: ${shreyaFromAarav.formattedTerm}",
            shreyaFromAarav.formattedTerm.contains("(also ")
        )
        // Minimum hop distance across marriage (1 hop) and blood (3 hops) unlocks <= 2 hop privacy
        assertEquals(1, shreyaFromAarav.hopDistance)
        assertTrue(shreyaFromAarav.withinTwoHops)

        // Contrast with Shreya's unmarried brother Karan (3-hop blood cousin -> outside 2-hop privacy circle)
        val karanFromAarav = KinshipEngine.resolveKinship(
            viewerId = "p_aarav",
            targetId = "p_karan",
            persons = fixture.persons,
            unions = fixture.unions,
            pack = KinshipPack.KANNADA
        )
        // Shortest path Aarav -> SPOUSE(Shreya) -> SIBLING(Karan) is 2 hops (Brother-in-law + Cousin!)
        assertEquals(2, karanFromAarav.hopDistance)
        assertTrue(karanFromAarav.withinTwoHops)
        assertNotNull("Wife's brother who is also cross-cousin should expose dual title", karanFromAarav.secondaryRegionalTerm)

        // Unmarried distant cousin Rohan (Doddappa's son, no marriage shortcut) remains at 3 hops (> 2 hops)
        val rohanFromAarav = KinshipEngine.resolveKinship(
            viewerId = "p_aarav",
            targetId = "p_rohan",
            persons = fixture.persons,
            unions = fixture.unions,
            pack = KinshipPack.KANNADA
        )
        assertEquals(3, rohanFromAarav.hopDistance)
        assertFalse(rohanFromAarav.withinTwoHops)

        // Viewer: Diya -> Target: Shreya (Brother's wife [Attige, 2 hops] who is also Cross-cousin [3 hops])
        val shreyaFromDiya = KinshipEngine.resolveKinship(
            viewerId = "p_diya",
            targetId = "p_shreya",
            persons = fixture.persons,
            unions = fixture.unions,
            pack = KinshipPack.KANNADA
        )
        assertEquals("Attige", shreyaFromDiya.regionalTerm)
        assertNotNull("Brother's cross-cousin wife should also show cousin title", shreyaFromDiya.secondaryRegionalTerm)
        assertTrue(shreyaFromDiya.formattedTerm.startsWith("Attige (also "))
        assertEquals(2, shreyaFromDiya.hopDistance)
        assertTrue(shreyaFromDiya.withinTwoHops)
    }
}
