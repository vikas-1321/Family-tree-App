package com.example.domain

import java.util.ArrayDeque
import kotlin.math.max
import kotlin.math.min

/**
 * Hybrid Generation-Layered DAG Family Tree Layout Engine.
 *
 * Handles complex 4+ generation Indian family graphs containing intra-family marriages
 * without duplicating person records or creating tangled lines:
 *
 * 1. Birth-Lineage Generation Assignment (`gen_index`):
 *    Computes longest path from root ancestors strictly over parent -> child edges so
 *    siblings always align horizontally on the same generation tier.
 * 2. Case A — Same-Generation Cross-Cousin Unions (`gen(A) == gen(B)`):
 *    Runs an inner-edge sibling ordering pass so marrying cousins are sorted to the
 *    adjacent inner edges of their respective sibling groups and joined by a short
 *    horizontal marriage bar with children centered cleanly beneath.
 * 3. Case B — Cross-Generation Unions (`gen(A) != gen(B)`, e.g. Mama-Niece):
 *    Keeps the older-generation spouse as a Primary Node in their birth generation and
 *    emits a lightweight Linked Portal Card (`PortalNodeLayout`) directly beside the
 *    younger-generation spouse, with a horizontal marriage bar, children underneath,
 *    and a `BridgeArcLayout` linking Primary <-> Portal.
 */
object TreeLayoutEngine {

    const val NODE_CARD_WIDTH = 228f
    const val NODE_CARD_HEIGHT = 114f
    const val COUPLE_GAP = 84f
    const val SUBTREE_GAP = 86f
    const val GENERATION_SPACING = 380f
    const val GROUP_PAD_X = 30f
    const val GROUP_PAD_TOP = 48f
    const val GROUP_PAD_BOTTOM = 28f

    private enum class UnionKind {
        STANDARD,
        SAME_GEN_COUSIN,
        CROSS_GEN_PORTAL
    }

    private data class RowSlot(
        val id: String,
        val primaryPerson: PersonNode,
        val leftSpouse: PersonNode? = null,
        val sidePerson: PersonNode? = null,
        val extraRightSpouses: List<PersonNode> = emptyList(),
        val sideIsPortal: Boolean = false,
        val portalUnionId: String? = null,
        val portalPrimaryGenNumber: Int = 1,
        val parentUnionId: String? = null,
        val width: Float,
        var centerX: Float = 0f,
        val generation: Int
    ) {
        fun containsPerson(personId: String): Boolean =
            primaryPerson.id == personId ||
                leftSpouse?.id == personId ||
                sidePerson?.id == personId ||
                extraRightSpouses.any { it.id == personId }
    }

    /**
     * Returns the initial collapsed union IDs for large multi-generation trees so only
     * Generations 1–4 (`0..maxVisibleGeneration`) are shown on load, with clean expand pills
     * on every Gen 4 couple (e.g., "6 children ▾"). Small trees (<= 24 members) start fully expanded.
     */
    fun defaultCollapsedBranchIds(
        persons: List<PersonNode>,
        unions: List<UnionEdge>,
        maxVisibleGeneration: Int = 3
    ): Set<String> {
        if (persons.size <= 24 || unions.isEmpty()) return emptySet()
        val validIds = persons.map { it.id }.toSet()
        val rawGen = computeBirthLineageGenerations(persons, unions)
        val minGen = rawGen.values.minOrNull() ?: 0
        val normalizedGen = rawGen.mapValues { (_, g) -> g - minGen }

        return unions.mapNotNull { u ->
            if (u.childIds.none { it in validIds }) return@mapNotNull null
            val gA = normalizedGen[u.partnerAId]
            val gB = normalizedGen[u.partnerBId]
            val parentGen = listOfNotNull(gA, gB).maxOrNull() ?: return@mapNotNull null
            if (parentGen >= maxVisibleGeneration) u.id else null
        }.toSet()
    }

    /**
     * Computes all ancestor union IDs along blood lineage paths leading down to [personId],
     * used to smoothly reveal a target relative when jumping from Directory or a Portal Badge.
     */
    fun ancestorUnionIdsOf(
        personId: String,
        persons: List<PersonNode>,
        unions: List<UnionEdge>
    ): Set<String> {
        val validIds = persons.map { it.id }.toSet()
        if (personId !in validIds) return emptySet()
        val parentUnionByChild = mutableMapOf<String, UnionEdge>()
        for (u in unions) {
            for (cid in u.childIds) {
                if (cid in validIds && !parentUnionByChild.containsKey(cid)) {
                    parentUnionByChild[cid] = u
                }
            }
        }
        // If person is a married-in outsider spouse with no parent union, reveal via their partner's lineage
        val seedIds = mutableListOf(personId)
        if (!parentUnionByChild.containsKey(personId)) {
            unions.forEach { u ->
                if (u.partnerAId == personId && u.partnerBId in validIds) seedIds.add(u.partnerBId)
                if (u.partnerBId == personId && u.partnerAId in validIds) seedIds.add(u.partnerAId)
            }
        }

        val ancestorUnions = HashSet<String>()
        val visited = HashSet<String>()
        val queue = ArrayDeque<String>()
        seedIds.forEach {
            if (visited.add(it)) queue.add(it)
        }
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            val pUnion = parentUnionByChild[curr] ?: continue
            ancestorUnions.add(pUnion.id)
            if (pUnion.partnerAId in validIds && visited.add(pUnion.partnerAId)) {
                queue.add(pUnion.partnerAId)
            }
            if (pUnion.partnerBId in validIds && visited.add(pUnion.partnerBId)) {
                queue.add(pUnion.partnerBId)
            }
        }
        return ancestorUnions
    }

    fun computeLayout(
        persons: List<PersonNode>,
        unions: List<UnionEdge>,
        collapsedBranchIds: Set<String> = emptySet(),
        mePersonId: String? = null
    ): TreeLayoutResult {
        if (persons.isEmpty()) {
            return TreeLayoutResult(
                nodes = emptyMap(),
                unionBars = emptyList(),
                minX = -320f,
                maxX = 320f,
                minY = -220f,
                maxY = 220f,
                totalPersonCount = 0,
                hiddenPersonCount = 0
            )
        }
        val personById = persons.associateBy { it.id }
        val normalizedUnions = GraphCycleValidator.consolidateSingleParentUnions(unions, personById)
        return computeLayoutInternal(
            persons = persons,
            personById = personById,
            unions = normalizedUnions,
            collapsedBranchIds = collapsedBranchIds,
            mePersonId = mePersonId
        )
    }

    private fun computeLayoutInternal(
        persons: List<PersonNode>,
        personById: Map<String, PersonNode>,
        unions: List<UnionEdge>,
        collapsedBranchIds: Set<String>,
        mePersonId: String?
    ): TreeLayoutResult {

        // 1. Assign birth-lineage generation index (0-based from eldest root ancestor)
        val genIndex = computeBirthLineageGenerations(persons, unions)
        val minGen = genIndex.values.minOrNull() ?: 0
        val normalizedGen = genIndex.mapValues { (_, g) -> g - minGen }

        // Build parent-union lookup per child
        val parentUnionOfChild = mutableMapOf<String, UnionEdge>()
        val unionsByPartner = mutableMapOf<String, MutableList<UnionEdge>>()
        for (u in unions) {
            val aValid = u.partnerAId in personById
            val bValid = u.partnerBId in personById
            if (aValid) unionsByPartner.getOrPut(u.partnerAId) { mutableListOf() }.add(u)
            if (bValid && u.partnerBId != u.partnerAId) {
                unionsByPartner.getOrPut(u.partnerBId) { mutableListOf() }.add(u)
            }
            for (cid in u.childIds) {
                if (cid in personById && !parentUnionOfChild.containsKey(cid)) {
                    parentUnionOfChild[cid] = u
                }
            }
        }

        // 2. Classify every union (Standard, Same-Gen Cross-Cousin, Cross-Gen Portal)
        val unionKindMap = mutableMapOf<String, UnionKind>()
        val intraFamilyUnionIds = HashSet<String>()
        // Map youngerSpouseId -> Pair(union, olderSpouse) for Case B cross-gen portals
        val crossGenPortalForSpouse = mutableMapOf<String, Pair<UnionEdge, PersonNode>>()
        // Map cousinAId -> cousinBId for Case A same-gen intra-family marriages
        val sameGenCousinPartner = mutableMapOf<String, Pair<UnionEdge, String>>()
        // Map bloodPersonId -> ordered list of (union, outsiderSpouseId) to support multi-marriage anchors (e.g. 2 wives)
        val standardSpousesMap = mutableMapOf<String, MutableList<Pair<UnionEdge, String>>>()
        val claimedSidePartnerIds = HashSet<String>()

        for (u in unions) {
            val pA = personById[u.partnerAId]
            val pB = personById[u.partnerBId]
            if (pA == null || pB == null || pA.id == pB.id) {
                unionKindMap[u.id] = UnionKind.STANDARD
                continue
            }
            val gA = normalizedGen[pA.id] ?: 0
            val gB = normalizedGen[pB.id] ?: 0

            when {
                gA != gB -> {
                    // Case B: Cross-generation intra-family union (e.g. Mama in Gen 1 marrying Niece in Gen 2/3)
                    unionKindMap[u.id] = UnionKind.CROSS_GEN_PORTAL
                    intraFamilyUnionIds.add(u.id)
                    val (older, younger) = if (gA < gB) pA to pB else pB to pA
                    if (!crossGenPortalForSpouse.containsKey(younger.id)) {
                        crossGenPortalForSpouse[younger.id] = u to older
                    }
                }
                parentUnionOfChild.containsKey(pA.id) && parentUnionOfChild.containsKey(pB.id) &&
                    parentUnionOfChild[pA.id]?.id != parentUnionOfChild[pB.id]?.id -> {
                    // Case A: Same-generation dual-lineage union (both have birth lineages in the tree)
                    unionKindMap[u.id] = UnionKind.SAME_GEN_COUSIN
                    if (hasCommonBloodAncestor(pA.id, pB.id, unions)) {
                        intraFamilyUnionIds.add(u.id)
                    }
                    sameGenCousinPartner[pA.id] = u to pB.id
                    sameGenCousinPartner[pB.id] = u to pA.id
                }
                else -> {
                    unionKindMap[u.id] = UnionKind.STANDARD
                    // Anchor on whichever partner has birth lineage in the tree (or already anchors another marriage)
                    val aHasParents = parentUnionOfChild.containsKey(pA.id)
                    val bHasParents = parentUnionOfChild.containsKey(pB.id)
                    val (anchor, side) = when {
                        aHasParents && !bHasParents -> pA to pB
                        bHasParents && !aHasParents -> pB to pA
                        standardSpousesMap.containsKey(pB.id) && !standardSpousesMap.containsKey(pA.id) -> pB to pA
                        else -> pA to pB
                    }
                    if (side.id !in claimedSidePartnerIds && !standardSpousesMap.containsKey(side.id)) {
                        standardSpousesMap.getOrPut(anchor.id) { mutableListOf() }.add(u to side.id)
                        claimedSidePartnerIds.add(side.id)
                    }
                }
            }
        }

        // 3. Respect collapsed branches using top-down visibility reachability
        val marriageOrderByUnionId = mutableMapOf<String, Int>()
        for ((_, spousePairs) in standardSpousesMap) {
            if (spousePairs.size >= 2) {
                spousePairs.forEachIndexed { idx, (u, _) ->
                    marriageOrderByUnionId[u.id] = idx + 1
                }
            }
        }

        val hiddenPersonIds = HashSet<String>()
        val hiddenCountByUnion = mutableMapOf<String, Int>()
        if (collapsedBranchIds.isNotEmpty()) {
            val reachableVisible = HashSet<String>()
            val queue = ArrayDeque<String>()

            fun markVisibleWithOutsiderSpouses(personId: String) {
                if (personId !in personById) return
                if (reachableVisible.add(personId)) {
                    queue.add(personId)
                    for ((_, spId) in standardSpousesMap[personId].orEmpty()) {
                        if (spId in personById && !parentUnionOfChild.containsKey(spId) && reachableVisible.add(spId)) {
                            queue.add(spId)
                        }
                    }
                }
            }

            // Seed with top-level root individuals (no parent union and not an outsider spouse of a hidden descendant)
            for (p in persons) {
                val hasParents = parentUnionOfChild.containsKey(p.id)
                val isOutsiderSpouse = p.id in claimedSidePartnerIds
                if (!hasParents && !isOutsiderSpouse) {
                    markVisibleWithOutsiderSpouses(p.id)
                }
            }
            // Fallback in case of cycles or isolated spouse-only components
            if (reachableVisible.isEmpty()) {
                persons.firstOrNull()?.let { markVisibleWithOutsiderSpouses(it.id) }
            }

            while (queue.isNotEmpty()) {
                val currId = queue.removeFirst()
                val currGen = normalizedGen[currId] ?: 0
                for (u in unionsByPartner[currId].orEmpty()) {
                    if (u.id in collapsedBranchIds) continue
                    for (cid in u.childIds) {
                        if (cid in personById && (normalizedGen[cid] ?: 0) >= currGen) {
                            markVisibleWithOutsiderSpouses(cid)
                        }
                    }
                }
            }

            for (p in persons) {
                if (p.id !in reachableVisible) hiddenPersonIds.add(p.id)
            }

            fun countDescendantsUnder(union: UnionEdge, acc: MutableSet<String>) {
                for (cid in union.childIds) {
                    if (cid !in personById) continue
                    if (acc.add(cid)) {
                        for ((_, spId) in standardSpousesMap[cid].orEmpty()) {
                            if (spId in personById && !parentUnionOfChild.containsKey(spId)) acc.add(spId)
                        }
                        val cGen = normalizedGen[cid] ?: 0
                        for (cu in unionsByPartner[cid].orEmpty()) {
                            if (cu.childIds.any { (normalizedGen[it] ?: 0) > cGen }) {
                                countDescendantsUnder(cu, acc)
                            }
                        }
                    }
                }
            }

            for (u in unions) {
                if (u.id in collapsedBranchIds) {
                    val descendants = HashSet<String>()
                    countDescendantsUnder(u, descendants)
                    hiddenCountByUnion[u.id] = descendants.count { it in hiddenPersonIds }
                }
            }
        }

        val visiblePersons = persons.filter { it.id !in hiddenPersonIds }
        val visibleIds = visiblePersons.map { it.id }.toSet()

        // 4. Identify Same-Gen Dual-Lineage / Cross-Cousin Unions for Dynamic Inner-Edge Sorting
        val cousinUnions = unions.filter { unionKindMap[it.id] == UnionKind.SAME_GEN_COUSIN }

        // 5. Build RowSlots per generation
        val slotsByGen = mutableMapOf<Int, MutableList<RowSlot>>()
        val sortedGens = visiblePersons.map { normalizedGen[it.id] ?: 0 }.distinct().sorted()

        for (gen in sortedGens) {
            val genPersons = visiblePersons.filter { (normalizedGen[it.id] ?: 0) == gen }
            val consumed = HashSet<String>()
            val slots = mutableListOf<RowSlot>()

            for (p in genPersons) {
                if (p.id in consumed) continue
                // Skip outsider spouse if they will be paired beside their anchor partner
                if (p.id in claimedSidePartnerIds &&
                    standardSpousesMap.entries.any { (anchorId, spList) ->
                        anchorId in visibleIds && spList.any { it.second == p.id }
                    }
                ) {
                    continue
                }
                consumed.add(p.id)

                val pParentUnionId = parentUnionOfChild[p.id]?.id
                val crossGenEntry = crossGenPortalForSpouse[p.id]
                val standardSpouses = standardSpousesMap[p.id].orEmpty()
                    .mapNotNull { (_, spId) ->
                        if (spId in visibleIds && spId !in consumed) personById[spId] else null
                    }

                when {
                    crossGenEntry != null && crossGenEntry.second.id in visibleIds -> {
                        // Case B: Render younger spouse paired with a Linked Portal Card of the older spouse!
                        val (union, olderSpouse) = crossGenEntry
                        val olderGenNum = (normalizedGen[olderSpouse.id] ?: 0) + 1
                        slots.add(
                            RowSlot(
                                id = "slot_portal_${p.id}_${union.id}",
                                primaryPerson = p,
                                sidePerson = olderSpouse,
                                sideIsPortal = true,
                                portalUnionId = union.id,
                                portalPrimaryGenNumber = olderGenNum,
                                parentUnionId = pParentUnionId,
                                width = NODE_CARD_WIDTH * 2f + COUPLE_GAP,
                                generation = gen
                            )
                        )
                    }
                    standardSpouses.size >= 2 -> {
                        // Multi-marriage anchor: place 1st spouse on LEFT, anchor in CENTER, 2nd+ spouse(s) on RIGHT
                        standardSpouses.forEach { consumed.add(it.id) }
                        val firstSpouse = standardSpouses[0]
                        val secondSpouse = standardSpouses[1]
                        val extraSpouses = standardSpouses.drop(2)
                        val totalCards = 1 + standardSpouses.size
                        slots.add(
                            RowSlot(
                                id = "slot_multi_${p.id}",
                                primaryPerson = p,
                                leftSpouse = firstSpouse,
                                sidePerson = secondSpouse,
                                extraRightSpouses = extraSpouses,
                                sideIsPortal = false,
                                parentUnionId = pParentUnionId,
                                width = NODE_CARD_WIDTH * totalCards + COUPLE_GAP * (totalCards - 1),
                                generation = gen
                            )
                        )
                    }
                    standardSpouses.size == 1 -> {
                        val spouse = standardSpouses[0]
                        consumed.add(spouse.id)
                        slots.add(
                            RowSlot(
                                id = "slot_couple_${p.id}_${spouse.id}",
                                primaryPerson = p,
                                sidePerson = spouse,
                                sideIsPortal = false,
                                parentUnionId = pParentUnionId,
                                width = NODE_CARD_WIDTH * 2f + COUPLE_GAP,
                                generation = gen
                            )
                        )
                    }
                    else -> {
                        slots.add(
                            RowSlot(
                                id = "slot_single_${p.id}",
                                primaryPerson = p,
                                sidePerson = null,
                                sideIsPortal = false,
                                parentUnionId = pParentUnionId,
                                width = NODE_CARD_WIDTH,
                                generation = gen
                            )
                        )
                    }
                }
            }
            slotsByGen[gen] = slots
        }

        // 6. Top-Down Generation Placement with Inner-Edge Adjacency & Non-Overlap Sweep
        val positions = mutableMapOf<String, PersonNodePosition>()
        val portalLocations = mutableMapOf<String, Pair<Float, Float>>() // unionId -> (portalX, portalY)
        val unionCenterX = mutableMapOf<String, Float>()

        fun updateUnionCentersForRow(gen: Int) {
            for (u in unions) {
                val pA = positions[u.partnerAId]
                val pB = positions[u.partnerBId]
                val portalXY = portalLocations[u.id]
                val cx = when {
                    unionKindMap[u.id] == UnionKind.CROSS_GEN_PORTAL && portalXY != null -> {
                        val youngerPos = if ((normalizedGen[u.partnerAId] ?: 0) == gen) pA else pB
                        if (youngerPos != null) (youngerPos.x + portalXY.first) / 2f else portalXY.first
                    }
                    pA != null && pB != null && pA.generation == gen && pB.generation == gen -> (pA.x + pB.x) / 2f
                    pA != null && pA.generation == gen -> pA.x
                    pB != null && pB.generation == gen -> pB.x
                    else -> null
                }
                if (cx != null) {
                    unionCenterX[u.id] = cx
                }
            }
        }

        for (gen in sortedGens) {
            val slots = slotsByGen[gen] ?: continue
            if (slots.isEmpty()) continue

            // Dynamic Inner-Edge Sibling Ordering Pass for this generation row:
            // Step A: For marrying pairs in THIS generation, pull them to the inner adjacent edges
            //         based on the ACTUAL placed X positions of their parent unions in gen - 1!
            val rowInnerEdgeRank = mutableMapOf<String, Int>()
            val rowBranchPairOrder = mutableMapOf<String, Int>()

            for (cu in cousinUnions) {
                val aId = cu.partnerAId
                val bId = cu.partnerBId
                if ((normalizedGen[aId] ?: -1) != gen || (normalizedGen[bId] ?: -1) != gen) continue
                val pUnionA = parentUnionOfChild[aId] ?: continue
                val pUnionB = parentUnionOfChild[bId] ?: continue
                if (pUnionA.id == pUnionB.id) continue

                val cxA = unionCenterX[pUnionA.id]
                val cxB = unionCenterX[pUnionB.id]
                val aOnLeft = when {
                    cxA != null && cxB != null && cxA != cxB -> cxA < cxB
                    else -> {
                        val bA = personById[pUnionA.partnerAId]?.birthYear?.takeIf { it > 0L } ?: 9999L
                        val bB = personById[pUnionB.partnerAId]?.birthYear?.takeIf { it > 0L } ?: 9999L
                        bA <= bB
                    }
                }
                if (aOnLeft) {
                    rowInnerEdgeRank[aId] = 2   // Rightmost inner edge of left sibling group
                    rowInnerEdgeRank[bId] = -2  // Leftmost inner edge of right sibling group
                } else {
                    rowInnerEdgeRank[bId] = 2
                    rowInnerEdgeRank[aId] = -2
                }
            }

            // Step B: Look ahead to gen + 1 cousin unions and order connected sibling branch chains
            //         (e.g., Anjarappa -- Lakshmamma -- Ajjappa and Narasappa -- Kenchamma -- Krishnappa)
            //         so inter-branch cross-cousin unions stay adjacent with zero line crossings!
            val siblingBranchAdj = mutableMapOf<String, MutableSet<String>>()
            for (cu in cousinUnions) {
                val aId = cu.partnerAId
                val bId = cu.partnerBId
                if ((normalizedGen[aId] ?: -1) != gen + 1 || (normalizedGen[bId] ?: -1) != gen + 1) continue
                val pUnionA = parentUnionOfChild[aId] ?: continue
                val pUnionB = parentUnionOfChild[bId] ?: continue
                if (pUnionA.id == pUnionB.id) continue

                val slotA = slots.firstOrNull { s ->
                    s.containsPerson(pUnionA.partnerAId) || s.containsPerson(pUnionA.partnerBId)
                }
                val slotB = slots.firstOrNull { s ->
                    s.containsPerson(pUnionB.partnerAId) || s.containsPerson(pUnionB.partnerBId)
                }
                if (slotA != null && slotB != null && slotA.id != slotB.id &&
                    slotA.parentUnionId == slotB.parentUnionId
                ) {
                    val idA = slotA.primaryPerson.id
                    val idB = slotB.primaryPerson.id
                    siblingBranchAdj.getOrPut(idA) { LinkedHashSet() }.add(idB)
                    siblingBranchAdj.getOrPut(idB) { LinkedHashSet() }.add(idA)

                    val rankA = rowInnerEdgeRank[idA] ?: 0
                    val rankB = rowInnerEdgeRank[idB] ?: 0
                    when {
                        rankA == 2 && rankB == 0 -> rowInnerEdgeRank[idB] = 1
                        rankA == -2 && rankB == 0 -> rowInnerEdgeRank[idB] = -1
                        rankB == 2 && rankA == 0 -> rowInnerEdgeRank[idA] = 1
                        rankB == -2 && rankA == 0 -> rowInnerEdgeRank[idA] = -1
                    }
                }
            }

            if (siblingBranchAdj.isNotEmpty()) {
                val slotOrderIndex = slots.mapIndexed { idx, s -> s.primaryPerson.id to idx }.toMap()
                val visitedComp = HashSet<String>()
                var nextChainRank = 60
                // Walk connected components from degree-1 chain endpoints so hub branches sit between their linked siblings
                val candidates = siblingBranchAdj.keys.sortedWith(
                    compareBy<String> { siblingBranchAdj[it]?.size ?: 0 }
                        .thenBy { slotOrderIndex[it] ?: Int.MAX_VALUE }
                )
                for (startId in candidates) {
                    if (startId in visitedComp) continue
                    val queue = ArrayDeque<String>()
                    queue.add(startId)
                    visitedComp.add(startId)
                    while (queue.isNotEmpty()) {
                        val curr = queue.removeFirst()
                        if ((rowInnerEdgeRank[curr] ?: 0) == 0) {
                            rowBranchPairOrder[curr] = nextChainRank++
                        }
                        val nextNeighbors = siblingBranchAdj[curr].orEmpty()
                            .filter { it !in visitedComp }
                            .sortedBy { slotOrderIndex[it] ?: Int.MAX_VALUE }
                        for (nb in nextNeighbors) {
                            visitedComp.add(nb)
                            queue.add(nb)
                        }
                    }
                    nextChainRank += 10
                }
            }

            // Sort slots by:
            // 1. Parent union horizontal anchor X (so children stay directly under their parents)
            // 2. Inner-edge rank (-2 = far left edge, -1 = near left, 0 = middle, +1 = near right, +2 = far right)
            // 3. Connected-component branch chain rank (non-linked siblings stay first in natural order)
            // 4. Birth year & original person order
            val originalIndex = persons.mapIndexed { idx, p -> p.id to idx }.toMap()
            slots.sortWith(
                compareBy<RowSlot> { slot ->
                    slot.parentUnionId?.let { unionCenterX[it] } ?: Float.MAX_VALUE / 2f
                }
                    .thenBy { slot -> rowInnerEdgeRank[slot.primaryPerson.id] ?: 0 }
                    .thenBy { slot -> rowBranchPairOrder[slot.primaryPerson.id] ?: 0 }
                    .thenBy { slot -> slot.primaryPerson.birthYear.takeIf { it > 0L } ?: 9999L }
                    .thenBy { slot -> originalIndex[slot.primaryPerson.id] ?: Int.MAX_VALUE }
            )

            // Assign desired centerX based on parent center, then sweep to guarantee zero overlap
            val y = gen * GENERATION_SPACING
            val desiredCenters = slots.map { slot ->
                slot.parentUnionId?.let { unionCenterX[it] } ?: 0f
            }

            // Determine inter-slot gaps: tighten to COUPLE_GAP if two adjacent slots are Case A marrying cousins!
            val gaps = FloatArray(max(0, slots.size - 1)) { idx ->
                val leftP = slots[idx].primaryPerson.id
                val rightP = slots[idx + 1].primaryPerson.id
                val areMarryingCousins = sameGenCousinPartner[leftP]?.second == rightP
                if (areMarryingCousins) COUPLE_GAP else SUBTREE_GAP
            }

            // Place sequentially from desired anchors while preventing overlap
            val placedCenters = FloatArray(slots.size)
            for (i in slots.indices) {
                if (i == 0) {
                    placedCenters[i] = desiredCenters[i]
                } else {
                    val leftP = slots[i - 1].primaryPerson.id
                    val rightP = slots[i].primaryPerson.id
                    val areMarryingCousins = sameGenCousinPartner[leftP]?.second == rightP
                    val minAllowed = placedCenters[i - 1] + slots[i - 1].width / 2f + gaps[i - 1] + slots[i].width / 2f
                    val target = if (desiredCenters[i] != 0f) desiredCenters[i] else minAllowed
                    placedCenters[i] = if (areMarryingCousins) minAllowed else max(minAllowed, target)
                }
            }

            // Re-center the entire row around x = 0 if it drifted far off-center (when root gen or unanchored)
            val rowLeft = placedCenters.first() - slots.first().width / 2f
            val rowRight = placedCenters.last() + slots.last().width / 2f
            val rowMid = (rowLeft + rowRight) / 2f
            val shift = if (gen == sortedGens.first()) -rowMid else 0f

            for (i in slots.indices) {
                val slot = slots[i]
                val cx = placedCenters[i] + shift
                slot.centerX = cx
                writeSlotPositions(slot, cx, y, positions, portalLocations)
            }

            updateUnionCentersForRow(gen)
        }

        // 7. Bottom-Up Centering Refinement: gently align parent slots over their children's span
        for (gen in sortedGens.reversed()) {
            val slots = slotsByGen[gen].orEmpty()
            if (slots.isEmpty()) continue
            val y = gen * GENERATION_SPACING

            val targetCenters = FloatArray(slots.size) { i ->
                val slot = slots[i]
                val childXs = unionsByPartner[slot.primaryPerson.id].orEmpty()
                    .filter { unionKindMap[it.id] != UnionKind.CROSS_GEN_PORTAL || slot.sideIsPortal }
                    .flatMap { it.childIds }
                    .mapNotNull { positions[it]?.x }
                if (childXs.isNotEmpty()) {
                    (childXs.min() + childXs.max()) / 2f
                } else {
                    slot.centerX
                }
            }

            // Center adjacent marrying cross-cousin pairs symmetrically over their shared children
            val gaps = FloatArray(max(0, slots.size - 1)) { idx ->
                val leftP = slots[idx].primaryPerson.id
                val rightP = slots[idx + 1].primaryPerson.id
                if (sameGenCousinPartner[leftP]?.second == rightP) COUPLE_GAP else SUBTREE_GAP
            }
            for (i in 0 until slots.size - 1) {
                val leftP = slots[i].primaryPerson.id
                val rightP = slots[i + 1].primaryPerson.id
                val sharedUnion = sameGenCousinPartner[leftP]?.takeIf { it.second == rightP }?.first
                if (sharedUnion != null) {
                    val sharedChildXs = sharedUnion.childIds.mapNotNull { positions[it]?.x }
                    if (sharedChildXs.isNotEmpty()) {
                        val mid = (sharedChildXs.min() + sharedChildXs.max()) / 2f
                        val halfSpan = (slots[i].width / 2f + COUPLE_GAP + slots[i + 1].width / 2f) / 2f
                        targetCenters[i] = mid - halfSpan
                        targetCenters[i + 1] = mid + halfSpan
                    }
                }
            }

            // Enforce non-overlap left-to-right on targetCenters (and keep marrying cousins snugly paired)
            for (i in 1 until slots.size) {
                val leftP = slots[i - 1].primaryPerson.id
                val rightP = slots[i].primaryPerson.id
                val areMarryingCousins = sameGenCousinPartner[leftP]?.second == rightP
                val minAllowed = targetCenters[i - 1] + slots[i - 1].width / 2f + gaps[i - 1] + slots[i].width / 2f
                if (areMarryingCousins || targetCenters[i] < minAllowed) {
                    targetCenters[i] = minAllowed
                }
            }

            for (i in slots.indices) {
                val slot = slots[i]
                slot.centerX = targetCenters[i]
                writeSlotPositions(slot, targetCenters[i], y, positions, portalLocations)
            }
            updateUnionCentersForRow(gen)
        }

        // 8. Build PortalNodeLayouts & BridgeArcLayouts for Case B Cross-Generation Unions
        val portalNodes = mutableListOf<PortalNodeLayout>()
        val bridgeArcs = mutableListOf<BridgeArcLayout>()

        for (gen in sortedGens) {
            for (slot in slotsByGen[gen].orEmpty()) {
                if (slot.sideIsPortal && slot.sidePerson != null && slot.portalUnionId != null) {
                    val primaryPos = positions[slot.sidePerson.id] ?: continue
                    val portalXY = portalLocations[slot.portalUnionId] ?: continue
                    val portalId = "portal_${slot.portalUnionId}_${slot.sidePerson.id}"
                    portalNodes.add(
                        PortalNodeLayout(
                            portalId = portalId,
                            person = slot.sidePerson,
                            primaryPersonId = slot.sidePerson.id,
                            primaryGenerationNumber = slot.portalPrimaryGenNumber,
                            primaryX = primaryPos.x,
                            primaryY = primaryPos.y,
                            x = portalXY.first,
                            y = portalXY.second,
                            generation = gen,
                            partnerPersonId = slot.primaryPerson.id,
                            unionId = slot.portalUnionId
                        )
                    )
                    bridgeArcs.add(
                        BridgeArcLayout(
                            unionId = slot.portalUnionId,
                            primaryPersonId = slot.sidePerson.id,
                            portalId = portalId,
                            partnerPersonId = slot.primaryPerson.id,
                            startX = primaryPos.x,
                            startY = primaryPos.y,
                            endX = portalXY.first,
                            endY = portalXY.second
                        )
                    )
                }
            }
        }

        // 9. Build UnionBars, BranchToggles, and Cross-Branch Portal Badges (no cluttered family background boxes)
        val unionBars = mutableListOf<UnionBarLayout>()
        val branchToggles = mutableListOf<BranchToggleAnchor>()
        val crossBranchBadges = mutableListOf<CrossBranchPortalBadge>()

        fun branchLabelOf(personId: String): String {
            val pUnion = parentUnionOfChild[personId] ?: return "Extended Branch"
            val pA = personById[pUnion.partnerAId]?.fullName?.substringBefore(" ")
            val pB = personById[pUnion.partnerBId]?.fullName?.substringBefore(" ")
            return when {
                pA != null && pB != null -> "$pA & $pB"
                pA != null -> "$pA's branch"
                pB != null -> "$pB's branch"
                else -> "Extended Branch"
            }
        }

        for (u in unions) {
            val kind = unionKindMap[u.id] ?: UnionKind.STANDARD
            val posA = positions[u.partnerAId]
            val posB = positions[u.partnerBId]
            val portalXY = portalLocations[u.id]
            val directChildCount = u.childIds.count { it in personById }
            val isCollapsed = u.id in collapsedBranchIds
            val hiddenCount = hiddenCountByUnion[u.id] ?: 0
            val marriageOrder = marriageOrderByUnionId[u.id] ?: 0
            val isIntraFamily = u.id in intraFamilyUnionIds

            // Solve cross-branch marriages cleanly without long crossing lines across boxes:
            // If a same-gen cross-branch marriage has a hidden partner OR another card sits between
            // the two partners horizontally, emit local Portal Badges instead of a long horizontal line!
            if (kind == UnionKind.SAME_GEN_COUSIN) {
                val pAObj = personById[u.partnerAId]
                val pBObj = personById[u.partnerBId]
                val bothVisible = posA != null && posB != null
                val hasBlockingCardBetween = if (bothVisible) {
                    val loX = min(posA!!.x, posB!!.x)
                    val hiX = max(posA.x, posB.x)
                    val tooWide = (hiX - loX) > (NODE_CARD_WIDTH + COUPLE_GAP + 52f)
                    val cardInBetween = positions.values.any { other ->
                        other.generation == posA.generation &&
                            other.person.id != posA.person.id &&
                            other.person.id != posB.person.id &&
                            other.x > loX && other.x < hiX
                    }
                    tooWide || cardInBetween
                } else {
                    true
                }

                if (hasBlockingCardBetween) {
                    // Emit clean local Portal Badges on whichever spouse(s) are currently visible
                    if (posA != null && pBObj != null) {
                        crossBranchBadges.add(
                            CrossBranchPortalBadge(
                                badgeId = "cb_${u.id}_${posA.person.id}",
                                unionId = u.id,
                                ownerPersonId = posA.person.id,
                                spousePersonId = pBObj.id,
                                spouseName = pBObj.fullName,
                                spouseBranchLabel = branchLabelOf(pBObj.id),
                                childCount = directChildCount,
                                x = posA.x,
                                y = posA.y + NODE_CARD_HEIGHT * 0.5f + 22f,
                                spouseIsVisible = posB != null,
                                isCompactUnionTag = false
                            )
                        )
                    }
                    if (posB != null && pAObj != null) {
                        crossBranchBadges.add(
                            CrossBranchPortalBadge(
                                badgeId = "cb_${u.id}_${posB.person.id}",
                                unionId = u.id,
                                ownerPersonId = posB.person.id,
                                spousePersonId = pAObj.id,
                                spouseName = pAObj.fullName,
                                spouseBranchLabel = branchLabelOf(pAObj.id),
                                childCount = directChildCount,
                                x = posB.x,
                                y = posB.y + NODE_CARD_HEIGHT * 0.5f + 22f,
                                spouseIsVisible = posA != null,
                                isCompactUnionTag = false
                            )
                        )
                    }
                    // If shared children are expanded while only one partner is visible, draw a clean local drop stem
                    val visibleChildren = if (isCollapsed) emptyList()
                    else u.childIds.mapNotNull { cid -> positions[cid]?.let { cid to (it.x to it.y) } }
                    val localAnchor = posA ?: posB
                    if (localAnchor != null && visibleChildren.isNotEmpty()) {
                        unionBars.add(
                            UnionBarLayout(
                                union = u,
                                startX = localAnchor.x,
                                endX = localAnchor.x,
                                centerX = localAnchor.x,
                                y = localAnchor.y + NODE_CARD_HEIGHT * 0.5f + 34f,
                                childCenters = visibleChildren.map { it.second },
                                childPersonIds = visibleChildren.map { it.first },
                                branchKey = u.id,
                                isCollapsed = false,
                                hiddenDescendantCount = 0,
                                marriageOrder = 0,
                                isCrossBranch = true
                            )
                        )
                    }
                    continue
                }
            }

            val startX: Float
            val endX: Float
            val barY: Float

            if (kind == UnionKind.CROSS_GEN_PORTAL && portalXY != null) {
                val youngerPos = when {
                    posA != null && (posA.generation == (normalizedGen[u.partnerAId] ?: 0)) &&
                        (normalizedGen[u.partnerAId] ?: 0) > (normalizedGen[u.partnerBId] ?: 0) -> posA
                    posB != null -> posB
                    else -> posA
                } ?: continue
                startX = min(youngerPos.x, portalXY.first)
                endX = max(youngerPos.x, portalXY.first)
                barY = youngerPos.y
            } else if (posA != null && posB != null) {
                startX = min(posA.x, posB.x)
                endX = max(posA.x, posB.x)
                barY = (posA.y + posB.y) / 2f
            } else if (posA != null || posB != null) {
                val single = posA ?: posB!!
                startX = single.x
                endX = single.x
                barY = single.y + NODE_CARD_HEIGHT * 0.5f
            } else {
                continue
            }

            val centerX = (startX + endX) / 2f
            val visibleChildren = if (isCollapsed) {
                emptyList()
            } else {
                u.childIds.mapNotNull { cid -> positions[cid]?.let { cid to (it.x to it.y) } }
            }

            unionBars.add(
                UnionBarLayout(
                    union = u,
                    startX = startX,
                    endX = endX,
                    centerX = centerX,
                    y = barY,
                    childCenters = visibleChildren.map { it.second },
                    childPersonIds = visibleChildren.map { it.first },
                    branchKey = u.id,
                    isCollapsed = isCollapsed,
                    hiddenDescendantCount = hiddenCount,
                    marriageOrder = marriageOrder,
                    isCrossBranch = isIntraFamily
                )
            )

            // For adjacent same-gen cross-branch couples, place a crisp compact Portal Badge above the heart
            // so the user can still open the Focused Cross-Branch Family Mini-View at any time!
            if (kind == UnionKind.SAME_GEN_COUSIN && isIntraFamily && posA != null && posB != null) {
                crossBranchBadges.add(
                    CrossBranchPortalBadge(
                        badgeId = "cb_union_${u.id}",
                        unionId = u.id,
                        ownerPersonId = posA.person.id,
                        spousePersonId = posB.person.id,
                        spouseName = posB.person.fullName,
                        spouseBranchLabel = branchLabelOf(posB.person.id),
                        childCount = directChildCount,
                        x = centerX,
                        y = barY - 34f,
                        spouseIsVisible = true,
                        isCompactUnionTag = true
                    )
                )
            }

            // Add clean "N children ▾" / "Hide ▴" branch expand/collapse pill if this union has children
            if (directChildCount > 0) {
                val toggleY = if (endX > startX + 4f) barY + 46f else barY + 24f
                branchToggles.add(
                    BranchToggleAnchor(
                        branchKey = u.id,
                        x = centerX,
                        y = toggleY,
                        isCollapsed = isCollapsed,
                        hiddenDescendantCount = hiddenCount,
                        directChildCount = directChildCount
                    )
                )
            }
        }

        // 10. Compute Generation Bands & World Bounds
        val meGen = mePersonId?.let { positions[it]?.generation ?: normalizedGen[it] }
        val genBuckets = positions.values.groupBy { it.generation }
        val generationBands = genBuckets.keys.sorted().map { gen ->
            val members = genBuckets[gen].orEmpty()
            val years = members.map { it.person.birthYear }.filter { it > 0L }
            val era = when {
                years.isEmpty() -> "Gen ${gen + 1}"
                years.min() == years.max() -> "${years.min()}"
                else -> "${years.min()}–${years.max()}"
            }
            val title = if (meGen != null) {
                when (gen - meGen) {
                    -3 -> "Great-Grandparents"
                    -2 -> "Grandparents"
                    -1 -> "Parents & Elders"
                    0 -> "Your Generation"
                    1 -> "Children & Next Gen"
                    else -> "Gen ${gen + 1}"
                }
            } else {
                "Gen ${gen + 1}"
            }
            GenerationBand(gen, title, era, gen * GENERATION_SPACING, members.size)
        }

        val allX = positions.values.map { it.x } + portalNodes.map { it.x }
        val allY = positions.values.map { it.y } + portalNodes.map { it.y } + crossBranchBadges.map { it.y }
        val padX = NODE_CARD_WIDTH * 1.4f
        val padY = NODE_CARD_HEIGHT * 1.8f

        return TreeLayoutResult(
            nodes = positions,
            unionBars = unionBars,
            minX = (allX.minOrNull() ?: 0f) - padX,
            maxX = (allX.maxOrNull() ?: 0f) + padX,
            minY = (allY.minOrNull() ?: 0f) - padY,
            maxY = (allY.maxOrNull() ?: 0f) + padY,
            nestedGroups = emptyList(),
            generationBands = generationBands,
            branchToggles = branchToggles,
            portalNodes = portalNodes,
            bridgeArcs = bridgeArcs,
            crossBranchBadges = crossBranchBadges,
            intraFamilyUnionIds = intraFamilyUnionIds,
            totalPersonCount = persons.size,
            hiddenPersonCount = max(0, persons.size - positions.size)
        )
    }

    private fun writeSlotPositions(
        slot: RowSlot,
        cx: Float,
        y: Float,
        positions: MutableMap<String, PersonNodePosition>,
        portalLocations: MutableMap<String, Pair<Float, Float>>
    ) {
        val cards = buildList<Pair<PersonNode, Boolean>> {
            slot.leftSpouse?.let { add(it to false) }
            add(slot.primaryPerson to false)
            slot.sidePerson?.let { add(it to slot.sideIsPortal) }
            for (extra in slot.extraRightSpouses) {
                add(extra to false)
            }
        }
        if (cards.size == 1) {
            positions[slot.primaryPerson.id] = PersonNodePosition(
                person = slot.primaryPerson,
                x = cx,
                y = y,
                generation = slot.generation,
                depth = slot.generation
            )
            return
        }

        val step = NODE_CARD_WIDTH + COUPLE_GAP
        val firstCenterX = cx - slot.width / 2f + NODE_CARD_WIDTH / 2f
        cards.forEachIndexed { idx, (person, isPortal) ->
            val cardX = firstCenterX + idx * step
            if (isPortal && slot.portalUnionId != null) {
                portalLocations[slot.portalUnionId] = cardX to y
            } else {
                positions[person.id] = PersonNodePosition(
                    person = person,
                    x = cardX,
                    y = y,
                    generation = slot.generation,
                    depth = slot.generation
                )
            }
        }
    }

    /**
     * Computes birth-lineage generation index (`gen_index`) via longest path from root ancestors
     * strictly along parent -> child edges, then aligns married-in outsider spouses (those with
     * no parents in the tree) to their partner's generation without distorting intra-family spouses.
     */
    internal fun computeBirthLineageGenerations(
        persons: List<PersonNode>,
        unions: List<UnionEdge>
    ): Map<String, Int> {
        val validIds = persons.map { it.id }.toSet()
        val childrenOf = mutableMapOf<String, MutableSet<String>>()
        val parentsOf = mutableMapOf<String, MutableSet<String>>()

        for (u in unions) {
            val parents = listOf(u.partnerAId, u.partnerBId).filter { it in validIds }
            for (cid in u.childIds) {
                if (cid !in validIds) continue
                for (pid in parents) {
                    if (pid == cid) continue
                    childrenOf.getOrPut(pid) { LinkedHashSet() }.add(cid)
                    parentsOf.getOrPut(cid) { LinkedHashSet() }.add(pid)
                }
            }
        }

        // Longest path from roots via topological Kahn relaxation (safe against accidental cycles)
        val inDegree = mutableMapOf<String, Int>()
        for (id in validIds) {
            inDegree[id] = parentsOf[id]?.size ?: 0
        }

        val gen = mutableMapOf<String, Int>()
        val queue = ArrayDeque<String>()
        for (id in validIds) {
            if ((inDegree[id] ?: 0) == 0) {
                gen[id] = 0
                queue.add(id)
            }
        }

        var processed = 0
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            processed++
            val currGen = gen[curr] ?: 0
            for (child in childrenOf[curr].orEmpty()) {
                val candidateGen = currGen + 1
                gen[child] = max(gen[child] ?: 0, candidateGen)
                val nextDeg = (inDegree[child] ?: 1) - 1
                inDegree[child] = nextDeg
                if (nextDeg == 0) {
                    queue.add(child)
                }
            }
        }

        // Fallback for any disconnected/cyclic nodes
        if (processed < validIds.size) {
            for (p in persons) {
                gen.putIfAbsent(p.id, p.generationHint.toInt())
            }
        }

        // Align married-in outsider spouses (who have NO parents in the tree) to their partner's generation,
        // then re-relax their children so children always sit at max(parentA, parentB) + 1.
        var changed = true
        var guard = 0
        while (changed && guard < 12) {
            changed = false
            guard++
            for (u in unions) {
                val a = u.partnerAId.takeIf { it in validIds } ?: continue
                val b = u.partnerBId.takeIf { it in validIds } ?: continue
                val aHasParents = !parentsOf[a].isNullOrEmpty()
                val bHasParents = !parentsOf[b].isNullOrEmpty()
                val gA = gen[a] ?: 0
                val gB = gen[b] ?: 0

                if (aHasParents && !bHasParents && gB != gA) {
                    gen[b] = gA
                    changed = true
                } else if (bHasParents && !aHasParents && gA != gB) {
                    gen[a] = gB
                    changed = true
                }
            }
            for (u in unions) {
                val parents = listOf(u.partnerAId, u.partnerBId).filter { it in validIds }
                val maxParentGen = parents.mapNotNull { gen[it] }.maxOrNull() ?: continue
                for (cid in u.childIds) {
                    if (cid !in validIds) continue
                    val target = maxParentGen + 1
                    if ((gen[cid] ?: 0) < target) {
                        gen[cid] = target
                        changed = true
                    }
                }
            }
        }

        return gen
    }

    /**
     * Returns true when [personAId] and [personBId] share at least one common lineal ancestor
     * via parent -> child edges (distinguishing consanguineous cross-cousin unions from two
     * unrelated families joining at the parent generation).
     */
    private fun hasCommonBloodAncestor(
        personAId: String,
        personBId: String,
        unions: List<UnionEdge>
    ): Boolean {
        val parentsOf = mutableMapOf<String, MutableSet<String>>()
        for (u in unions) {
            for (cid in u.childIds) {
                if (cid.isBlank()) continue
                val set = parentsOf.getOrPut(cid) { LinkedHashSet() }
                if (u.partnerAId.isNotBlank()) set.add(u.partnerAId)
                if (u.partnerBId.isNotBlank()) set.add(u.partnerBId)
            }
        }
        fun ancestorsOf(start: String): Set<String> {
            val visited = HashSet<String>()
            val queue = ArrayDeque<String>()
            queue.add(start)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                for (parent in parentsOf[curr].orEmpty()) {
                    if (visited.add(parent)) queue.add(parent)
                }
            }
            return visited
        }
        val ancA = ancestorsOf(personAId)
        if (ancA.isEmpty()) return false
        val ancB = ancestorsOf(personBId)
        return ancA.any { it in ancB }
    }
}
