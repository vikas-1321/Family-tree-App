package com.example

import com.example.data.NarasannaFamilyTreeBuilder
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.Gender
import com.example.domain.PersonNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CircularTreeLayoutTest {

    @Test
    fun narasannaCircularTreePlacesAllMembersInSevenRingsWithAdjacentCrossLinks() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val layout = CircularTreeLayoutEngine.computeLayout(bundle.persons, bundle.unions)

        assertEquals("p_narasanna", layout.rootPersonId)
        assertEquals(7, layout.rings.size)
        assertEquals(
            "Every person in the 108-member Narasanna dataset must appear exactly once",
            bundle.persons.size,
            layout.nodes.size
        )
        assertEquals(layout.nodes.size, layout.nodesById.size)
        assertEquals(5, layout.nodesById["p_chidananda"]!!.generationNumber)
        assertEquals(5, layout.nodesById["p_kavitha_chidananda"]!!.generationNumber)
        assertEquals(6, layout.nodesById["p_vikas"]!!.generationNumber)
        assertEquals(6, layout.nodesById["p_ullas"]!!.generationNumber)

        // Root sits at center of Gen 1
        val rootNode = layout.nodesById["p_narasanna"]
        assertNotNull(rootNode)
        assertEquals(1, rootNode!!.generationNumber)
        assertEquals(0f, rootNode.radius, 0.01f)

        // 8 major Gen 4 branch arcs around the outer perimeter
        assertEquals(8, layout.branchArcs.size)
        for (i in 0 until layout.branchArcs.lastIndex) {
            assertTrue(
                "Outer branch arcs must be strictly ordered clockwise without overlap",
                layout.branchArcs[i].endAngleDeg <= layout.branchArcs[i + 1].startAngleDeg + 0.01f
            )
        }

        // All 5 within-family marriages detected, numbered 1..5, and placed near each other
        assertEquals(5, layout.crossLinks.size)
        assertEquals(listOf(1, 2, 3, 4, 5), layout.crossLinks.map { it.linkNumber })
        for (cross in layout.crossLinks) {
            val angularGap = abs(cross.angleADeg - cross.angleBDeg)
            assertTrue(
                "Cross-married partners (${cross.partnerAId} & ${cross.partnerBId}) should sit close together, gap=$angularGap°",
                angularGap < 55f
            )
        }

        // Remarriage check: Ammanni (CCW) — Siddappa (center) — Jayamma (CW)
        val ammanni = layout.nodesById["p_ammanni"]!!
        val siddappa = layout.nodesById["p_siddappa_g4"]!!
        val jayamma = layout.nodesById["p_jayamma"]!!
        assertTrue(
            "Ammanni should sit counter-clockwise of Siddappa, and Jayamma clockwise of Siddappa",
            ammanni.angleDeg < siddappa.angleDeg && siddappa.angleDeg < jayamma.angleDeg
        )

        // Verify all non-root nodes stay outside the 16-degree 12-o'clock gap [-98°, -82°]
        for (node in layout.nodes) {
            if (node.generationNumber == 1) continue
            assertTrue(
                "Node ${node.person.fullName} at ${node.angleDeg}° should stay within [-82°, 262°]",
                node.angleDeg >= -82.5f && node.angleDeg <= 262.5f
            )
        }
    }

    @Test
    fun findYourselfTracesBothParentsForWithinFamilyMarriageChildren() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val layout = CircularTreeLayoutEngine.computeLayout(bundle.persons, bundle.unions)

        // Anusha is the child of Shivakumar (Krishnappa's branch) & Parvathamma (Kenchamma's branch)
        val anushaNode = layout.nodes.firstOrNull { it.person.fullName.equals("Anusha", ignoreCase = true) }
        assertNotNull("Anusha must exist in circular layout", anushaNode)

        val highlight = CircularTreeLayoutEngine.computeLineageHighlight(anushaNode!!.person.id, layout)
        assertNotNull(highlight)
        val highlightedNames = highlight!!.highlightedPersonIds.mapNotNull {
            layout.nodesById[it]?.person?.fullName
        }.toSet()

        assertTrue("Must trace up to root Narasanna", "Narasanna" in highlightedNames)
        assertTrue("Must include father Shivakumar", "Shivakumar" in highlightedNames)
        assertTrue("Must include mother Parvathamma", "Parvathamma" in highlightedNames)
        assertTrue("Must include father's branch founder Krishnappa", highlightedNames.any { it.startsWith("Krishnappa") })
        assertTrue("Must include mother's branch founder Kenchamma", "Kenchamma" in highlightedNames)
        assertTrue("Must highlight within-family cross-link", highlight.highlightedCrossLinkIds.isNotEmpty())
    }

    @Test
    fun externalSpousesAllowFlipCircleWhileInternalMarriagesHighlightBothBranches() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val layout = CircularTreeLayoutEngine.computeLayout(bundle.persons, bundle.unions)

        // Kavitha (married to Chidananda) is an external married-in spouse -> Flip Circle enabled
        val kavitha = layout.nodesById["p_kavitha_chidananda"]!!
        assertTrue("External spouse Kavitha must be flip-eligible", kavitha.isExternalFlipEligible)
        assertNull("External spouse Kavitha must not have an internal cross-link", layout.crossLinkForPerson(kavitha.person.id))

        // Gangamma (married to Ajjappa) is also an external spouse -> Flip Circle enabled
        val gangamma = layout.nodes.first { it.person.fullName.equals("Gangamma", ignoreCase = true) }
        assertTrue("External spouse Gangamma must be flip-eligible", gangamma.isExternalFlipEligible)

        // Parvathamma (married to Shivakumar) is born inside Narasanna's tree -> NO Flip Circle, YES Both Branches!
        val parvathamma = layout.nodes.first { it.person.fullName.equals("Parvathamma", ignoreCase = true) }
        assertFalse("Internal spouse Parvathamma must NOT be flip-eligible", parvathamma.isExternalFlipEligible)
        val crossLink = layout.crossLinkForPerson(parvathamma.person.id)
        assertNotNull("Internal spouse Parvathamma must have a cross-link", crossLink)

        val bothBranches = CircularTreeLayoutEngine.computeBothBranchesHighlight(
            crossLink = crossLink!!,
            layout = layout,
            focusPersonId = parvathamma.person.id
        )
        assertTrue("bothBranchesMode flag must be true", bothBranches.bothBranchesMode)
        assertTrue(crossLink.unionId in bothBranches.highlightedCrossLinkIds)
        val names = bothBranches.highlightedPersonIds.mapNotNull { layout.nodesById[it]?.person?.fullName }.toSet()
        assertTrue("Must include Narasanna root", "Narasanna" in names)
        assertTrue("Must include Shivakumar", "Shivakumar" in names)
        assertTrue("Must include Parvathamma", "Parvathamma" in names)
        assertTrue("Must include Krishnappa branch", names.any { it.startsWith("Krishnappa") })
        assertTrue("Must include Kenchamma branch", "Kenchamma" in names)
        assertTrue("Must include shared child Anusha", "Anusha" in names)
    }

    @Test
    fun starterMaternalCircularTreeWithSingleSeedPersonRendersCleanly() {
        val kavithaSeed = PersonNode(
            id = "p_seed_kavitha",
            treeId = "tree_kavitha_maternal",
            fullName = "Kavitha",
            gender = Gender.FEMALE.name
        )
        val layout = CircularTreeLayoutEngine.computeLayout(listOf(kavithaSeed), emptyList())
        assertEquals("p_seed_kavitha", layout.rootPersonId)
        assertEquals(1, layout.nodes.size)
        assertEquals(0f, layout.nodes.first().radius, 0.01f)
        assertTrue("Starter circular layout should have comfortable framing outerRadius", layout.outerRadius >= 220f)
    }

    @Test
    fun flippingKavithaPreservesHusbandAndSharedChildrenWithoutHusbandAncestors() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val kavitha = bundle.persons.first { it.id == "p_kavitha_chidananda" }

        val seed = CircularTreeLayoutEngine.extractMaternalSeedSubgraph(
            seedPerson = kavitha,
            allPersons = bundle.persons,
            allUnions = bundle.unions
        )

        val names = seed.persons.map { it.fullName }.toSet()
        assertEquals(setOf("Kavitha", "Chidananda", "Vikas", "Ullas"), names)
        assertFalse("Must NOT pull in husband's father Ajjappa", "Ajjappa" in names)
        assertFalse("Must NOT pull in husband's mother Gangamma", "Gangamma" in names)
        assertEquals(1, seed.unions.size)
        assertEquals("p_kavitha_chidananda", seed.unions.first().partnerAId)
        assertEquals("p_chidananda", seed.unions.first().partnerBId)
        assertEquals(setOf("p_vikas", "p_ullas"), seed.unions.first().childIds.toSet())

        // Verify circular layout anchors Kavitha on the blood side with Chidananda as spouse and children on Gen 2
        val claimedSeedPersons = seed.persons.map {
            if (it.id == seed.seedPersonId) it.copy(claimedByUid = "test_owner") else it.copy(claimedByUid = "")
        }
        val flippedLayout = CircularTreeLayoutEngine.computeLayout(claimedSeedPersons, seed.unions)
        assertEquals("p_kavitha_chidananda", flippedLayout.rootPersonId)
        assertFalse(flippedLayout.nodesById["p_kavitha_chidananda"]!!.isMarriedInSpouse)
        assertTrue(flippedLayout.nodesById["p_chidananda"]!!.isMarriedInSpouse)
        assertEquals(2, flippedLayout.nodesById["p_vikas"]!!.generationNumber)
        assertEquals(2, flippedLayout.nodesById["p_ullas"]!!.generationNumber)
    }

    @Test
    fun flippingRemarriedWifeExcludesHusbandsOtherWifeAndHalfSiblings() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")
        val ammanni = bundle.persons.first { it.id == "p_ammanni" }

        val seed = CircularTreeLayoutEngine.extractMaternalSeedSubgraph(
            seedPerson = ammanni,
            allPersons = bundle.persons,
            allUnions = bundle.unions
        )

        val names = seed.persons.map { it.fullName }.toSet()
        assertTrue("Must include Ammanni", "Ammanni" in names)
        assertTrue("Must include husband Siddappa", names.any { it.startsWith("Siddappa") })
        assertFalse("Must NOT include Siddappa's second wife Jayamma", "Jayamma" in names)
        assertFalse("Must NOT include Siddappa's grandfather Narasanna", "Narasanna" in names)
    }

    @Test
    fun maternalFlipTargetResolvesForExternalSpousesAndTheirChildren() {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "test_owner")

        // 1. External wife Kavitha resolves to herself
        val kavitha = bundle.persons.first { it.id == "p_kavitha_chidananda" }
        val kavithaTarget = CircularTreeLayoutEngine.resolveMaternalFlipTarget(
            person = kavitha,
            persons = bundle.persons,
            unions = bundle.unions
        )
        assertNotNull("Kavitha must resolve a maternal flip target", kavithaTarget)
        assertEquals("p_kavitha_chidananda", kavithaTarget!!.targetPerson.id)
        assertTrue("Kavitha flip target must be self", kavithaTarget.isSelf)
        assertNull(kavithaTarget.parentRelationLabel)

        // 2. Kavitha's children (Vikas & Ullas) resolve to their mother Kavitha
        for (childId in listOf("p_vikas", "p_ullas")) {
            val child = bundle.persons.first { it.id == childId }
            val childTarget = CircularTreeLayoutEngine.resolveMaternalFlipTarget(
                person = child,
                persons = bundle.persons,
                unions = bundle.unions
            )
            assertNotNull("Child $childId must resolve mother's family flip target", childTarget)
            assertEquals("p_kavitha_chidananda", childTarget!!.targetPerson.id)
            assertFalse("Child flip target must not be self", childTarget.isSelf)
            assertEquals("Mother", childTarget.parentRelationLabel)
        }

        // 3. Devanath (son of Ajjappa & external wife Gangamma) resolves to mother Gangamma
        val devanath = bundle.persons.first { it.id == "p_devanath" }
        val devanathTarget = CircularTreeLayoutEngine.resolveMaternalFlipTarget(
            person = devanath,
            persons = bundle.persons,
            unions = bundle.unions
        )
        assertNotNull("Devanath must resolve mother Gangamma's flip target", devanathTarget)
        assertEquals("Gangamma", devanathTarget!!.targetPerson.fullName)
        assertFalse(devanathTarget.isSelf)
        assertEquals("Mother", devanathTarget.parentRelationLabel)

        // 4. Child of internal within-family marriage (Anusha = child of Shivakumar & Parvathamma) resolves null
        val anusha = bundle.persons.first { it.fullName.equals("Anusha", ignoreCase = true) }
        val anushaTarget = CircularTreeLayoutEngine.resolveMaternalFlipTarget(
            person = anusha,
            persons = bundle.persons,
            unions = bundle.unions
        )
        assertNull("Child of internal within-family marriage must not have an external maternal flip target", anushaTarget)

        // 5. Root ancestor Narasanna has no parents and is not an external spouse -> null
        val narasanna = bundle.persons.first { it.id == "p_narasanna" }
        val rootTarget = CircularTreeLayoutEngine.resolveMaternalFlipTarget(
            person = narasanna,
            persons = bundle.persons,
            unions = bundle.unions
        )
        assertNull("Root ancestor must not have a maternal flip target", rootTarget)
    }

    @Test
    fun maternalFlipTargetResolvesExternalFatherForDaughterChild() {
        val grandfather = PersonNode(id = "p_gf", treeId = "t1", fullName = "Rama", gender = Gender.MALE.name)
        val daughter = PersonNode(id = "p_daughter", treeId = "t1", fullName = "Sita", gender = Gender.FEMALE.name)
        val externalHusband = PersonNode(id = "p_husband", treeId = "t1", fullName = "Arjun", gender = Gender.MALE.name)
        val child = PersonNode(id = "p_child", treeId = "t1", fullName = "Kiran", gender = Gender.MALE.name)

        val persons = listOf(grandfather, daughter, externalHusband, child)
        val unions = listOf(
            com.example.domain.UnionEdge(id = "u_root", treeId = "t1", partnerAId = "p_gf", partnerBId = "", childIds = listOf("p_daughter")),
            com.example.domain.UnionEdge(id = "u_mar", treeId = "t1", partnerAId = "p_daughter", partnerBId = "p_husband", childIds = listOf("p_child"))
        )

        val childTarget = CircularTreeLayoutEngine.resolveMaternalFlipTarget(child, persons, unions)
        assertNotNull("Child of daughter & external husband should resolve father's family tree", childTarget)
        assertEquals("p_husband", childTarget!!.targetPerson.id)
        assertFalse(childTarget.isSelf)
        assertEquals("Father", childTarget.parentRelationLabel)
    }
}
