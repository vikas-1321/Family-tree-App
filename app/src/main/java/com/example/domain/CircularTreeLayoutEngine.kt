package com.example.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * O(n) Concentric Circular Family Tree Layout Engine.
 *
 * Implements the 6-step radial algorithm directly over the live [PersonNode] + [UnionEdge] graph:
 * 1. Prepare: identify root lineage, separate married-in spouses from blood descendants,
 *    deduplicate within-family (cross-branch) marriages onto one parent, and auto-order
 *    siblings so cross-married partners sit adjacent across branch boundaries.
 * 2. Bottom-up wedge measurement: compute each subtree's angular weight with Gen 3 minimum
 *    wedge, Gen 4/5 breathing padding, and +0.3 extra space for within-family married nodes.
 * 3. Top-down polar placement: sweep (360° - 16° top gap) clockwise from -82° so Gen 1..N
 *    labels stack cleanly along 12 o'clock; place single/multi spouses side-by-side.
 * 4. Connectors: radial-arc-radial parent-to-child branches, short couple arcs, dashed
 *    inward-curved within-family links (♥1..♥N), and outer colored branch arcs.
 * 5. Drawing (handled in CircularTreeCanvasDrawing.kt).
 * 6. Find Yourself: trace parents[0] to root + close family + mother's lineage for children
 *    of within-family marriages.
 */
object CircularTreeLayoutEngine {

    private const val TOP_GAP_DEG = 16f
    private const val START_ANGLE_DEG = -90f + TOP_GAP_DEG / 2f // -82° (just right of 12 o'clock)
    private const val TOTAL_SWEEP_DEG = 360f - TOP_GAP_DEG      // 344°

    private data class RadialMarriage(
        val unionId: String,
        val spouse: PersonNode,
        val children: MutableList<RadialNode> = mutableListOf()
    )

    private data class RadialNode(
        val person: PersonNode,
        val gen: Int, // 1-based generation
        val primaryParentId: String? = null,
        val secondaryParentId: String? = null,
        val marriages: MutableList<RadialMarriage> = mutableListOf(),
        val singleChildren: MutableList<RadialNode> = mutableListOf(),
        var singleUnionId: String? = null,
        var isCrossMarried: Boolean = false,
        var crossLinkNumber: Int? = null,
        var width: Float = 1f,
        var startAngle: Float = 0f,
        var endAngle: Float = 0f,
        var branchId: String = "",
        var branchColorIndex: Int = 0
    ) {
        fun allChildren(): List<RadialNode> = buildList {
            marriages.forEach { addAll(it.children) }
            addAll(singleChildren)
        }
    }

    private data class DetectedCrossUnion(
        val union: UnionEdge,
        val holderId: String, // Partner who keeps the shared children in their wedge
        val linkedId: String  // Partner linked by dashed inward curve
    )

    fun computeLayout(
        persons: List<PersonNode>,
        unions: List<UnionEdge>
    ): CircularTreeLayout {
        if (persons.isEmpty()) return CircularTreeLayout.EMPTY
        val personById = persons.associateBy { it.id }
        val normalizedUnions = GraphCycleValidator.consolidateSingleParentUnions(unions, personById)
        return computeLayoutInternal(persons, personById, normalizedUnions)
    }

    private fun computeLayoutInternal(
        persons: List<PersonNode>,
        personById: Map<String, PersonNode>,
        unions: List<UnionEdge>
    ): CircularTreeLayout {
        val validIds = personById.keys
        val personOrderIndex = persons.mapIndexed { idx, p -> p.id to idx }.toMap()

        // Step 1a: Identify all blood-lineage children and choose the root ancestor
        val parentUnionsByChild = mutableMapOf<String, MutableList<UnionEdge>>()
        for (u in unions) {
            for (cid in u.childIds) {
                if (cid in validIds) {
                    parentUnionsByChild.getOrPut(cid) { mutableListOf() }.add(u)
                }
            }
        }

        val birthGens = TreeLayoutEngine.computeBirthLineageGenerations(persons, unions)
        val minBirthGen = birthGens.values.minOrNull() ?: 0

        val rootPerson = selectRootPerson(persons, unions, parentUnionsByChild, birthGens, minBirthGen)
            ?: return CircularTreeLayout.EMPTY

        // Compute blood-lineage reachability from root via child edges
        val bloodLineageIds = mutableSetOf<String>()
        fun markBlood(pid: String) {
            if (!bloodLineageIds.add(pid)) return
            unions.forEach { u ->
                if (u.partnerAId == pid || u.partnerBId == pid) {
                    u.childIds.forEach { cid ->
                        if (cid in validIds) markBlood(cid)
                    }
                }
            }
        }
        markBlood(rootPerson.id)

        // Step 1b: Detect within-family (cross-branch) marriages where BOTH partners are blood descendants
        val crossUnionsById = linkedMapOf<String, DetectedCrossUnion>()
        val crossPartnersOf = mutableMapOf<String, MutableList<DetectedCrossUnion>>()
        for (u in unions) {
            val a = u.partnerAId
            val b = u.partnerBId
            if (a.isNotBlank() && b.isNotBlank() && a != b && a in bloodLineageIds && b in bloodLineageIds) {
                val pA = personById[a] ?: continue
                val pB = personById[b] ?: continue
                // Prefer Male partner as child holder (matching standard Narasanna circular chart),
                // falling back to whichever partner appears first in person order.
                val holder = when {
                    Gender.fromRaw(pA.gender) == Gender.MALE && Gender.fromRaw(pB.gender) != Gender.MALE -> a
                    Gender.fromRaw(pB.gender) == Gender.MALE && Gender.fromRaw(pA.gender) != Gender.MALE -> b
                    (personOrderIndex[a] ?: 0) <= (personOrderIndex[b] ?: 0) -> a
                    else -> b
                }
                val linked = if (holder == a) b else a
                val detected = DetectedCrossUnion(u, holderId = holder, linkedId = linked)
                crossUnionsById[u.id] = detected
                crossPartnersOf.getOrPut(a) { mutableListOf() }.add(detected)
                crossPartnersOf.getOrPut(b) { mutableListOf() }.add(detected)
            }
        }

        // Step 1c: Build radial hierarchy tree (each blood person visited once)
        val placedInTree = mutableSetOf<String>()
        val radialById = mutableMapOf<String, RadialNode>()

        fun buildSubtree(
            personId: String,
            gen: Int,
            primaryParentId: String?,
            secondaryParentId: String?
        ): RadialNode? {
            if (!placedInTree.add(personId)) return null
            val person = personById[personId] ?: return null
            val node = RadialNode(
                person = person,
                gen = gen,
                primaryParentId = primaryParentId,
                secondaryParentId = secondaryParentId,
                isCrossMarried = crossPartnersOf.containsKey(personId)
            )
            radialById[personId] = node

            val personUnions = unions.filter { it.partnerAId == personId || it.partnerBId == personId }
            for (u in personUnions) {
                val cross = crossUnionsById[u.id]
                if (cross != null) {
                    // Within-family marriage: only the designated holder attaches shared children
                    if (cross.holderId == personId) {
                        val otherId = cross.linkedId
                        if (node.singleUnionId == null) node.singleUnionId = u.id
                        u.childIds.forEach { cid ->
                            if (cid in validIds && cid !in placedInTree) {
                                buildSubtree(cid, gen + 1, personId, otherId)?.let {
                                    node.singleChildren.add(it)
                                }
                            }
                        }
                    }
                    continue
                }

                val otherId = when {
                    u.partnerAId == personId -> u.partnerBId
                    u.partnerBId == personId -> u.partnerAId
                    else -> ""
                }
                val spouse = otherId.takeIf { it.isNotBlank() && it in validIds && it !in bloodLineageIds }
                    ?.let { personById[it] }

                if (spouse != null) {
                    val existingMarriage = node.marriages.firstOrNull { it.spouse.id == spouse.id }
                    val marriage = existingMarriage ?: RadialMarriage(u.id, spouse).also {
                        node.marriages.add(it)
                    }
                    u.childIds.forEach { cid ->
                        if (cid in validIds && cid !in placedInTree) {
                            buildSubtree(cid, gen + 1, personId, spouse.id)?.let {
                                marriage.children.add(it)
                            }
                        }
                    }
                } else {
                    if (node.singleUnionId == null) node.singleUnionId = u.id
                    u.childIds.forEach { cid ->
                        if (cid in validIds && cid !in placedInTree) {
                            buildSubtree(cid, gen + 1, personId, null)?.let {
                                node.singleChildren.add(it)
                            }
                        }
                    }
                }
            }
            return node
        }

        val root = buildSubtree(rootPerson.id, gen = 1, primaryParentId = null, secondaryParentId = null)
            ?: return CircularTreeLayout.EMPTY

        // Step 1d: Auto-order sibling groups so within-family married partners sit right next to each other
        reorderSiblingsForCrossLinks(root, crossUnionsById.values.toList())

        // Determine max generation and assign major branch IDs + color indices
        var maxGen = 1
        fun findMaxGen(n: RadialNode) {
            if (n.gen > maxGen) maxGen = n.gen
            n.allChildren().forEach { findMaxGen(it) }
        }
        findMaxGen(root)

        val branchGen = chooseBranchArcGeneration(root, maxGen)
        val branchColorByBranchId = linkedMapOf<String, Int>()
        val branchNodesInOrder = mutableListOf<RadialNode>()
        fun assignBranches(node: RadialNode, inheritedBranchId: String, inheritedColor: Int) {
            val (bId, bColor) = if (node.gen == branchGen) {
                val colorIdx = branchColorByBranchId.getOrPut(node.person.id) { branchColorByBranchId.size }
                branchNodesInOrder.add(node)
                node.person.id to colorIdx
            } else {
                inheritedBranchId to inheritedColor
            }
            node.branchId = bId
            node.branchColorIndex = bColor
            node.allChildren().forEach { assignBranches(it, bId, bColor) }
        }
        assignBranches(root, root.person.id, 0)

        // Step 2: Bottom-up wedge width measurement
        fun measure(node: RadialNode): Float {
            node.marriages.forEach { m -> m.children.forEach { measure(it) } }
            node.singleChildren.forEach { measure(it) }

            val own = 1f + node.marriages.size.toFloat() + (if (node.isCrossMarried) 0.3f else 0f)
            val childSum = node.allChildren().sumOf { it.width.toDouble() }.toFloat()
            val genMin = if (node.gen == 3) 3.0f else 0f
            val genPad = when (node.gen) {
                4 -> 0.55f
                5 -> 0.25f
                else -> 0f
            }
            node.width = max(max(own, childSum), genMin) + genPad
            return node.width
        }
        val totalWidth = measure(root).coerceAtLeast(1f)

        // Build concentric generation rings tuned for ~106 people (and scalable to any depth)
        val rings = buildGenerationRings(maxGen, rootHasSpouse = root.marriages.isNotEmpty())
        val ringByGen = rings.associateBy { it.generationNumber }

        // Number within-family links clockwise once we know angular positions, so collect them after Step 3
        val stepDeg = TOTAL_SWEEP_DEG / totalWidth

        val placedNodes = mutableListOf<CircularPersonNode>()
        val coupleLinks = mutableListOf<CircularCoupleLink>()
        val branchConnectors = mutableListOf<CircularBranchConnector>()

        // Step 3 & Step 4: Top-down polar placement + radial-arc-radial connectors
        fun place(node: RadialNode, startDeg: Float) {
            val sweep = node.width * stepDeg
            val midDeg = startDeg + sweep / 2f
            node.startAngle = startDeg
            node.endAngle = startDeg + sweep

            val ring = ringByGen[node.gen] ?: rings.last()
            val r = ring.nodeRadius

            // Compute side-by-side angular offset for spouses so avatars stay nicely spaced on every ring
            val desiredCoupleArcPx = when {
                node.gen <= 2 -> 64f
                node.gen == 3 -> 64f
                node.gen == 4 -> 54f
                else -> 40f
            }
            val coupleDeltaDeg = if (r > 12f) {
                ((desiredCoupleArcPx / r) * (180.0 / PI)).toFloat().coerceIn(2.6f, 22f)
            } else {
                0f
            }

            // Place person + spouses centered on midDeg:
            // - 0 spouses: person at midDeg
            // - 1 spouse: person slightly CCW, spouse slightly CW (centered on midDeg)
            // - 2+ spouses (remarriages like Ammanni — Siddappa — Jayamma): shared person in middle,
            //   1st spouse on CCW side, 2nd+ spouses on CW side!
            val marriageMidAngles = mutableMapOf<String, Float>()
            val spouseAngles = mutableMapOf<String, Float>()
            val personAngle: Float

            when (node.marriages.size) {
                0 -> {
                    personAngle = midDeg
                }
                1 -> {
                    val m = node.marriages[0]
                    if (r <= 12f) {
                        // Root couple near center: place left & right
                        personAngle = 180f
                        spouseAngles[m.spouse.id] = 0f
                        marriageMidAngles[m.unionId] = 90f
                    } else {
                        personAngle = midDeg - coupleDeltaDeg * 0.5f
                        val sAngle = midDeg + coupleDeltaDeg * 0.5f
                        spouseAngles[m.spouse.id] = sAngle
                        marriageMidAngles[m.unionId] = midDeg
                    }
                }
                else -> {
                    // Multi-marriage (e.g. Siddappa with Ammanni & Jayamma):
                    // Put shared person in the center, 1st spouse CCW, 2nd+ spouses CW.
                    personAngle = midDeg
                    node.marriages.forEachIndexed { idx, m ->
                        val sAngle = if (idx == 0) {
                            midDeg - coupleDeltaDeg
                        } else {
                            midDeg + coupleDeltaDeg * idx
                        }
                        spouseAngles[m.spouse.id] = sAngle
                        marriageMidAngles[m.unionId] = (personAngle + sAngle) * 0.5f
                    }
                }
            }

            val personRadius = if (node.gen == 1 && node.marriages.isNotEmpty()) 44f else r
            val personXY = polarToCartesian(personRadius, personAngle)
            val allChildIds = node.allChildren().map { it.person.id }
            val partnerIds = buildList {
                node.marriages.forEach { add(it.spouse.id) }
                crossPartnersOf[node.person.id]?.forEach { cross ->
                    val other = if (cross.holderId == node.person.id) cross.linkedId else cross.holderId
                    if (other !in this) add(other)
                }
            }

            placedNodes.add(
                CircularPersonNode(
                    person = node.person,
                    generationNumber = node.gen,
                    angleDeg = personAngle,
                    radius = personRadius,
                    x = personXY.first,
                    y = personXY.second,
                    branchId = node.branchId,
                    branchColorIndex = node.branchColorIndex,
                    isMarriedInSpouse = false,
                    crossLinkNumber = null,
                    primaryParentId = node.primaryParentId,
                    secondaryParentId = node.secondaryParentId,
                    partnerIds = partnerIds,
                    childIds = allChildIds
                )
            )

            // Emit married-in spouse nodes & short solid couple link bars
            node.marriages.forEach { m ->
                val sAngle = spouseAngles[m.spouse.id] ?: midDeg
                val sXY = polarToCartesian(personRadius, sAngle)
                placedNodes.add(
                    CircularPersonNode(
                        person = m.spouse,
                        generationNumber = node.gen,
                        angleDeg = sAngle,
                        radius = personRadius,
                        x = sXY.first,
                        y = sXY.second,
                        branchId = node.branchId,
                        branchColorIndex = node.branchColorIndex,
                        isMarriedInSpouse = true,
                        crossLinkNumber = null,
                        primaryParentId = null,
                        secondaryParentId = null,
                        partnerIds = listOf(node.person.id),
                        childIds = m.children.map { it.person.id }
                    )
                )
                coupleLinks.add(
                    CircularCoupleLink(
                        unionId = m.unionId,
                        partnerAId = node.person.id,
                        partnerBId = m.spouse.id,
                        radius = personRadius,
                        startAngleDeg = min(personAngle, sAngle),
                        endAngleDeg = max(personAngle, sAngle),
                        branchColorIndex = node.branchColorIndex
                    )
                )
            }

            // Place children cleanly inside centered sub-wedge
            val allKids = node.allChildren()
            val childSum = allKids.sumOf { it.width.toDouble() }.toFloat()
            var cursor = startDeg + ((node.width - childSum) * stepDeg) / 2f

            val childAngleById = mutableMapOf<String, Pair<Float, Float>>()

            fun placeChildList(kids: List<RadialNode>) {
                for (c in kids) {
                    place(c, cursor)
                    cursor += c.width * stepDeg
                    val placedChild = placedNodes.lastOrNull { it.person.id == c.person.id }
                    if (placedChild != null) {
                        childAngleById[c.person.id] = placedChild.angleDeg to placedChild.radius
                    }
                }
            }

            // Place marriage children first (in marriage order so Ammanni's kids stay on CCW side
            // and Jayamma's kids stay on CW side!), then single/cross-held children.
            node.marriages.forEach { m ->
                placeChildList(m.children)
                if (m.children.isNotEmpty()) {
                    val nextRing = ringByGen[node.gen + 1] ?: rings.last()
                    val targets = m.children.mapNotNull { c ->
                        childAngleById[c.person.id]?.let { (ang, rad) ->
                            CircularChildTarget(c.person.id, ang, rad)
                        }
                    }
                    if (targets.isNotEmpty()) {
                        val arcR = computeArcRadius(personRadius, nextRing.nodeRadius, node.gen)
                        val parentMid = marriageMidAngles[m.unionId] ?: midDeg
                        branchConnectors.add(
                            CircularBranchConnector(
                                unionId = m.unionId,
                                parentIds = listOf(node.person.id, m.spouse.id),
                                parentAngleDeg = parentMid,
                                parentRadius = personRadius,
                                isSingleParent = false,
                                arcRadius = arcR,
                                childTargets = targets,
                                branchColorIndex = if (node.gen + 1 == branchGen) {
                                    // Gen 3 -> Gen 4 root trunk uses neutral/inherited color;
                                    // individual Gen 4 targets keep branch color in drawing or root tone
                                    node.branchColorIndex
                                } else {
                                    node.branchColorIndex
                                }
                            )
                        )
                    }
                }
            }

            if (node.singleChildren.isNotEmpty()) {
                placeChildList(node.singleChildren)
                val nextRing = ringByGen[node.gen + 1] ?: rings.last()
                val targets = node.singleChildren.mapNotNull { c ->
                    childAngleById[c.person.id]?.let { (ang, rad) ->
                        CircularChildTarget(c.person.id, ang, rad)
                    }
                }
                if (targets.isNotEmpty()) {
                    val arcR = computeArcRadius(personRadius, nextRing.nodeRadius, node.gen)
                    val unionId = node.singleUnionId ?: "single_${node.person.id}"
                    // Step single-parent radial line slightly sideways to avoid overlapping the name
                    val sideStepDeg = if (personRadius > 30f && node.gen >= 4) 0.55f else 0f
                    branchConnectors.add(
                        CircularBranchConnector(
                            unionId = unionId,
                            parentIds = listOf(node.person.id),
                            parentAngleDeg = personAngle + sideStepDeg,
                            parentRadius = personRadius,
                            isSingleParent = true,
                            arcRadius = arcR,
                            childTargets = targets,
                            branchColorIndex = node.branchColorIndex
                        )
                    )
                }
            }
        }

        place(root, START_ANGLE_DEG)

        // Build within-family cross-marriage links ordered clockwise and numbered ♥1..♥N
        val nodesByIdMutable = placedNodes.associateBy { it.person.id }.toMutableMap()
        val rawCrossLinks = crossUnionsById.values.mapNotNull { cross ->
            val nodeA = nodesByIdMutable[cross.holderId] ?: return@mapNotNull null
            val nodeB = nodesByIdMutable[cross.linkedId] ?: return@mapNotNull null
            val sortAngle = min(nodeA.angleDeg, nodeB.angleDeg)
            sortAngle to Triple(cross, nodeA, nodeB)
        }.sortedBy { it.first }

        val crossLinks = mutableListOf<CircularCrossLink>()
        rawCrossLinks.forEachIndexed { idx, (_, triple) ->
            val (cross, nodeA, nodeB) = triple
            val linkNum = idx + 1
            crossLinks.add(
                CircularCrossLink(
                    unionId = cross.union.id,
                    linkNumber = linkNum,
                    partnerAId = nodeA.person.id,
                    partnerBId = nodeB.person.id,
                    angleADeg = nodeA.angleDeg,
                    radiusA = nodeA.radius,
                    angleBDeg = nodeB.angleDeg,
                    radiusB = nodeB.radius,
                    childIds = cross.union.childIds.filter { it in nodesByIdMutable }
                )
            )
            nodesByIdMutable[nodeA.person.id] = nodeA.copy(crossLinkNumber = linkNum)
            nodesByIdMutable[nodeB.person.id] = nodeB.copy(crossLinkNumber = linkNum)
        }

        val finalNodes = placedNodes.map { nodesByIdMutable[it.person.id] ?: it }
        val finalNodesById = finalNodes.associateBy { it.person.id }

        // Build colored outer branch arcs around the perimeter (e.g. Siddappa, Anjarappa, ...)
        val outermostRingRadius = rings.lastOrNull()?.outerRadius ?: 400f
        val branchArcRadius = outermostRingRadius + 34f
        val branchArcs = branchNodesInOrder.mapNotNull { bNode ->
            val sweep = bNode.endAngle - bNode.startAngle
            if (sweep < 2f) return@mapNotNull null
            val pad = min(1.4f, sweep * 0.08f)
            CircularBranchArc(
                branchId = bNode.person.id,
                label = bNode.person.fullName.substringBefore(" (").trim(),
                startAngleDeg = bNode.startAngle + pad,
                endAngleDeg = bNode.endAngle - pad,
                radius = branchArcRadius,
                colorIndex = bNode.branchColorIndex
            )
        }

        return CircularTreeLayout(
            rootPersonId = root.person.id,
            rings = rings,
            nodes = finalNodes,
            nodesById = finalNodesById,
            coupleLinks = coupleLinks,
            branchConnectors = branchConnectors,
            crossLinks = crossLinks,
            branchArcs = branchArcs,
            outerRadius = max(outermostRingRadius, 220f),
            gapCenterAngleDeg = -90f,
            gapSweepDeg = TOP_GAP_DEG
        )
    }

    /**
     * Step 6: "Find Yourself" lineage spotlight.
     *
     * Follows primary parent (`parents[0]`) from the selected person (or their blood-lineage
     * spouse if a married-in spouse was tapped) all the way to the root, includes close family
     * (spouses, children, parents, siblings), AND traces the mother's / secondary parent's
     * lineage to the root when the person (or an ancestor) is the child of a within-family marriage.
     */
    fun computeLineageHighlight(
        focusPersonId: String,
        layout: CircularTreeLayout
    ): CircularLineageHighlight? {
        val focusNode = layout.nodesById[focusPersonId] ?: return null

        val primaryPath = mutableSetOf<String>()
        val highlightedPeople = mutableSetOf<String>()
        val highlightedUnions = mutableSetOf<String>()
        val highlightedCrossLinks = mutableSetOf<String>()

        highlightedPeople.add(focusPersonId)
        primaryPath.add(focusPersonId)

        // If the tapped person is a married-in spouse, anchor the root-path trace on their blood partner
        val traceStartId = if (focusNode.isMarriedInSpouse) {
            focusNode.partnerIds.firstOrNull { id ->
                layout.nodesById[id]?.isMarriedInSpouse == false
            } ?: focusPersonId
        } else {
            focusPersonId
        }

        // Trace primary lineage to root AND also trace secondary blood parent's lineage for within-family marriages
        fun traceAncestors(startId: String) {
            val visited = mutableSetOf<String>()
            val queue = ArrayDeque<String>()
            queue.add(startId)
            while (queue.isNotEmpty()) {
                val currId = queue.removeFirst()
                if (!visited.add(currId)) continue
                primaryPath.add(currId)
                highlightedPeople.add(currId)
                val curr = layout.nodesById[currId] ?: continue

                // Include married-in spouse(s) of ancestors along the lineage path so couples stay whole
                curr.partnerIds.forEach { pid ->
                    val pNode = layout.nodesById[pid]
                    if (pNode != null && (pNode.isMarriedInSpouse || currId == focusPersonId)) {
                        highlightedPeople.add(pid)
                    }
                }

                val p1 = curr.primaryParentId
                val p2 = curr.secondaryParentId
                if (p1 != null && p1 in layout.nodesById) {
                    queue.add(p1)
                }
                // Children of a within-family marriage also show the mother's / second blood parent's side!
                if (p2 != null && p2 in layout.nodesById) {
                    val p2Node = layout.nodesById[p2]
                    highlightedPeople.add(p2)
                    if (p2Node != null && !p2Node.isMarriedInSpouse) {
                        queue.add(p2)
                    }
                }
            }
        }

        traceAncestors(traceStartId)

        // Close family of the focused person: spouses, children, parents, and siblings
        focusNode.partnerIds.forEach { pid ->
            highlightedPeople.add(pid)
            val partner = layout.nodesById[pid]
            if (partner != null && !partner.isMarriedInSpouse && partner.crossLinkNumber != null) {
                // If focused person is married within family, also show their cross-married partner's lineage
                traceAncestors(pid)
            }
        }
        focusNode.childIds.forEach { cid ->
            highlightedPeople.add(cid)
            // Also include child's spouse if any? Keep close family clean: immediate children + their spouses optional
        }
        // Include siblings (other children of focusNode's primary parent)
        val focusParentId = focusNode.primaryParentId
        if (focusParentId != null) {
            layout.nodesById[focusParentId]?.childIds?.forEach { sibId ->
                highlightedPeople.add(sibId)
            }
        }

        // Highlight all couple links, branch connectors, and cross-links connecting highlighted relatives
        layout.coupleLinks.forEach { link ->
            if (link.partnerAId in highlightedPeople && link.partnerBId in highlightedPeople) {
                highlightedUnions.add(link.unionId)
            }
        }
        layout.branchConnectors.forEach { conn ->
            val parentIn = conn.parentIds.any { it in highlightedPeople }
            val childIn = conn.childTargets.any { it.personId in highlightedPeople }
            if (parentIn && childIn) {
                highlightedUnions.add(conn.unionId)
            }
        }
        layout.crossLinks.forEach { cross ->
            val bothPartnersIn = cross.partnerAId in highlightedPeople && cross.partnerBId in highlightedPeople
            val childOfCrossIn = cross.childIds.any { it in primaryPath }
            if (bothPartnersIn || childOfCrossIn) {
                highlightedCrossLinks.add(cross.unionId)
                highlightedPeople.add(cross.partnerAId)
                highlightedPeople.add(cross.partnerBId)
            }
        }

        return CircularLineageHighlight(
            focusPersonId = focusPersonId,
            highlightedPersonIds = highlightedPeople,
            primaryPathPersonIds = primaryPath,
            highlightedUnionIds = highlightedUnions,
            highlightedCrossLinkIds = highlightedCrossLinks,
            bothBranchesMode = false
        )
    }

    /**
     * Highlights BOTH branches of an internal (within-family / cross-branch) marriage:
     * traces both spouses' full ancestral paths up to the root, includes both spouses'
     * full branch families + shared children & descendants, and illuminates the heart cross-link.
     */
    fun computeBothBranchesHighlight(
        crossLink: CircularCrossLink,
        layout: CircularTreeLayout,
        focusPersonId: String = crossLink.partnerAId
    ): CircularLineageHighlight {
        val primaryPath = mutableSetOf<String>()
        val highlightedPeople = mutableSetOf<String>()
        val highlightedUnions = mutableSetOf<String>()
        val highlightedCrossLinks = mutableSetOf(crossLink.unionId)

        fun traceAncestors(startId: String) {
            val visited = mutableSetOf<String>()
            val queue = ArrayDeque<String>()
            queue.add(startId)
            while (queue.isNotEmpty()) {
                val currId = queue.removeFirst()
                if (!visited.add(currId)) continue
                primaryPath.add(currId)
                highlightedPeople.add(currId)
                val curr = layout.nodesById[currId] ?: continue
                curr.partnerIds.forEach { pid ->
                    val pNode = layout.nodesById[pid]
                    if (pNode != null && pNode.isMarriedInSpouse) {
                        highlightedPeople.add(pid)
                    }
                }
                curr.primaryParentId?.takeIf { it in layout.nodesById }?.let { queue.add(it) }
                curr.secondaryParentId?.takeIf { it in layout.nodesById }?.let { p2 ->
                    highlightedPeople.add(p2)
                    if (layout.nodesById[p2]?.isMarriedInSpouse == false) {
                        queue.add(p2)
                    }
                }
            }
        }

        fun traceDescendants(startId: String) {
            val visited = mutableSetOf<String>()
            val queue = ArrayDeque<String>()
            queue.add(startId)
            while (queue.isNotEmpty()) {
                val currId = queue.removeFirst()
                if (!visited.add(currId)) continue
                highlightedPeople.add(currId)
                val curr = layout.nodesById[currId] ?: continue
                curr.partnerIds.forEach { pid ->
                    if (layout.nodesById[pid]?.isMarriedInSpouse == true) {
                        highlightedPeople.add(pid)
                    }
                }
                curr.childIds.forEach { cid ->
                    if (cid in layout.nodesById) queue.add(cid)
                }
            }
        }

        traceAncestors(crossLink.partnerAId)
        traceAncestors(crossLink.partnerBId)

        // Include both spouses' entire outer branch families when they belong to named branches
        val branchIds = setOfNotNull(
            layout.nodesById[crossLink.partnerAId]?.branchId,
            layout.nodesById[crossLink.partnerBId]?.branchId
        )
        val rootId = layout.rootPersonId
        layout.nodes.forEach { node ->
            if (node.branchId in branchIds && node.branchId != rootId) {
                highlightedPeople.add(node.person.id)
            }
        }

        // Include both spouses' immediate siblings and shared children + descendants
        listOf(crossLink.partnerAId, crossLink.partnerBId).forEach { pid ->
            val pNode = layout.nodesById[pid]
            pNode?.primaryParentId?.let { parentId ->
                layout.nodesById[parentId]?.childIds?.forEach { sibId ->
                    highlightedPeople.add(sibId)
                }
            }
        }
        crossLink.childIds.forEach { cid ->
            primaryPath.add(cid)
            traceDescendants(cid)
        }

        layout.coupleLinks.forEach { link ->
            if (link.partnerAId in highlightedPeople && link.partnerBId in highlightedPeople) {
                highlightedUnions.add(link.unionId)
            }
        }
        layout.branchConnectors.forEach { conn ->
            val parentIn = conn.parentIds.any { it in highlightedPeople }
            val childIn = conn.childTargets.any { it.personId in highlightedPeople }
            if (parentIn && childIn) {
                highlightedUnions.add(conn.unionId)
            }
        }
        layout.crossLinks.forEach { cross ->
            if (cross.partnerAId in highlightedPeople && cross.partnerBId in highlightedPeople) {
                highlightedCrossLinks.add(cross.unionId)
            }
        }

        return CircularLineageHighlight(
            focusPersonId = focusPersonId,
            highlightedPersonIds = highlightedPeople,
            primaryPathPersonIds = primaryPath,
            highlightedUnionIds = highlightedUnions,
            highlightedCrossLinkIds = highlightedCrossLinks,
            bothBranchesMode = true
        )
    }

    private fun selectRootPerson(
        persons: List<PersonNode>,
        unions: List<UnionEdge>,
        parentUnionsByChild: Map<String, List<UnionEdge>>,
        birthGens: Map<String, Int>,
        minBirthGen: Int
    ): PersonNode? {
        val validIds = persons.map { it.id }.toSet()
        // Prefer root ancestor with no parents, minimum birth generation, and largest descendant reach
        val candidates = persons.filter { p ->
            parentUnionsByChild[p.id].isNullOrEmpty() && (birthGens[p.id] ?: minBirthGen) == minBirthGen
        }.ifEmpty {
            persons.filter { parentUnionsByChild[it.id].isNullOrEmpty() }.ifEmpty { persons }
        }

        fun descendantReach(startId: String): Int {
            val visited = mutableSetOf<String>()
            val queue = ArrayDeque<String>()
            queue.add(startId)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                if (!visited.add(curr)) continue
                unions.forEach { u ->
                    if (u.partnerAId == curr || u.partnerBId == curr) {
                        u.childIds.forEach { cid ->
                            if (cid in validIds && cid !in visited) queue.add(cid)
                        }
                    }
                }
            }
            return visited.size
        }

        return candidates.maxWithOrNull(
            compareBy<PersonNode> { descendantReach(it.id) }
                .thenBy { it.claimedByUid.isNotBlank() }
                .thenBy { unions.any { u -> u.partnerAId == it.id && u.partnerBId.isNotBlank() } }
                .thenByDescending { Gender.fromRaw(it.gender) == Gender.MALE }
                .thenBy { persons.indexOf(it) * -1 }
        )
    }

    /**
     * Identifies all person IDs who married into this tree from an external family
     * (not part of the root blood lineage, have no parents in this tree, and are married
     * to a member of the root blood lineage).
     *
     * Shared by both Circular and Linear (Classic) tree views so flip eligibility is 100% consistent.
     */
    fun computeExternalSpouseIds(
        persons: List<PersonNode>,
        unions: List<UnionEdge>
    ): Set<String> {
        if (persons.isEmpty()) return emptySet()
        val personById = persons.associateBy { it.id }
        val normalizedUnions = GraphCycleValidator.consolidateSingleParentUnions(unions, personById)
        val validIds = personById.keys

        val parentUnionsByChild = mutableMapOf<String, MutableList<UnionEdge>>()
        for (u in normalizedUnions) {
            for (cid in u.childIds) {
                if (cid in validIds) {
                    parentUnionsByChild.getOrPut(cid) { mutableListOf() }.add(u)
                }
            }
        }

        val birthGens = TreeLayoutEngine.computeBirthLineageGenerations(persons, normalizedUnions)
        val minBirthGen = birthGens.values.minOrNull() ?: 0
        val rootPerson = selectRootPerson(persons, normalizedUnions, parentUnionsByChild, birthGens, minBirthGen)
            ?: return emptySet()

        val bloodLineageIds = mutableSetOf<String>()
        fun markBlood(pid: String) {
            if (!bloodLineageIds.add(pid)) return
            normalizedUnions.forEach { u ->
                if (u.partnerAId == pid || u.partnerBId == pid) {
                    u.childIds.forEach { cid ->
                        if (cid in validIds) markBlood(cid)
                    }
                }
            }
        }
        markBlood(rootPerson.id)

        val externalIds = linkedSetOf<String>()
        for (u in normalizedUnions) {
            val a = u.partnerAId
            val b = u.partnerBId
            if (a.isBlank() || b.isBlank() || a == b) continue
            if (a !in validIds || b !in validIds) continue
            // Internal / cross-branch marriage: both partners belong to the tree's blood lineage
            if (a in bloodLineageIds && b in bloodLineageIds) continue

            if (a in bloodLineageIds && b !in bloodLineageIds && parentUnionsByChild[b].isNullOrEmpty()) {
                externalIds.add(b)
            } else if (b in bloodLineageIds && a !in bloodLineageIds && parentUnionsByChild[a].isNullOrEmpty()) {
                externalIds.add(a)
            }
        }
        return externalIds
    }

    /**
     * Resolves the maternal/external-family flip target for [person] in either Circular or Linear view:
     * 1. If [person] is themselves an external married-in spouse -> flips to their own family tree ([MaternalFlipTarget.isSelf] = true).
     * 2. Otherwise, if [person] has an external married-in parent (prioritizing mother / [Gender.FEMALE]) ->
     *    flips to that parent's side family tree ([MaternalFlipTarget.isSelf] = false).
     * 3. Returns `null` for root ancestors or children of internal within-family marriages.
     */
    fun resolveMaternalFlipTarget(
        person: PersonNode,
        persons: List<PersonNode>,
        unions: List<UnionEdge>
    ): MaternalFlipTarget? {
        if (persons.isEmpty()) return null
        val personById = persons.associateBy { it.id }
        val normalizedUnions = GraphCycleValidator.consolidateSingleParentUnions(unions, personById)
        val externalSpouseIds = computeExternalSpouseIds(persons, normalizedUnions)
        if (externalSpouseIds.isEmpty()) return null

        // Case 1: The person themselves married into this tree from another family
        if (person.id in externalSpouseIds) {
            return MaternalFlipTarget(
                targetPerson = person,
                isSelf = true,
                parentRelationLabel = null
            )
        }

        // Case 2: Child of an external married-in mother (or external married-in father)
        val externalParents = normalizedUnions
            .filter { person.id in it.childIds }
            .flatMap { listOf(it.partnerAId, it.partnerBId) }
            .distinct()
            .filter { it in externalSpouseIds }
            .mapNotNull { personById[it] }

        if (externalParents.isEmpty()) return null

        val chosenParent = externalParents.firstOrNull { Gender.fromRaw(it.gender) == Gender.FEMALE }
            ?: externalParents.first()

        val parentLabel = when (Gender.fromRaw(chosenParent.gender)) {
            Gender.FEMALE -> "Mother"
            Gender.MALE -> "Father"
            Gender.OTHER -> "Parent"
        }

        return MaternalFlipTarget(
            targetPerson = chosenParent,
            isSelf = false,
            parentRelationLabel = parentLabel
        )
    }

    data class MaternalSeedSubgraph(
        val seedPersonId: String,
        val persons: List<PersonNode>,
        val unions: List<UnionEdge>
    )

    /**
     * Extracts the shared nuclear & descendant family of an external married-in spouse
     * when flipping into their maternal/origin tree:
     * - The flipped person herself (placed first, generationHint = 0)
     * - Her spouse(s) from unions she participates in (generationHint = 0, NEVER pulling in the husband's parents/siblings/other marriages)
     * - All children of her union(s) and their downward spouses/descendants (generationHint = 1, 2, ...)
     * In her own union(s), partnerAId is normalized to seedPerson so she is anchored on the blood side of her maternal tree.
     */
    fun extractMaternalSeedSubgraph(
        seedPerson: PersonNode,
        allPersons: List<PersonNode>,
        allUnions: List<UnionEdge>
    ): MaternalSeedSubgraph {
        val personById = allPersons.associateBy { it.id }
        val includedPersonOrder = LinkedHashMap<String, PersonNode>()
        val includedUnionOrder = LinkedHashMap<String, UnionEdge>()
        val depthByPersonId = mutableMapOf<String, Long>()

        fun includePerson(p: PersonNode, genDepth: Long) {
            if (p.id !in includedPersonOrder) {
                includedPersonOrder[p.id] = p.copy(generationHint = genDepth)
                depthByPersonId[p.id] = genDepth
            }
        }

        includePerson(seedPerson, 0L)

        // Queue holds blood-line descendants whose own unions we traverse downward (starting with seedPerson)
        val visitedDescendantIds = mutableSetOf(seedPerson.id)
        val queue = ArrayDeque<Pair<String, Long>>()

        // 1. Direct unions of seedPerson (her husband(s) + their shared children)
        val directUnions = allUnions.filter { u ->
            u.partnerAId == seedPerson.id || u.partnerBId == seedPerson.id
        }
        for (u in directUnions) {
            val spouseId = if (u.partnerAId == seedPerson.id) u.partnerBId else u.partnerAId
            val spouse = spouseId.takeIf { it.isNotBlank() }?.let { personById[it] }
            if (spouse != null) {
                includePerson(spouse, 0L)
            }
            val validChildIds = u.childIds.filter { it in personById }.distinct()
            val normalizedUnion = u.copy(
                partnerAId = seedPerson.id,
                partnerBId = spouse?.id.orEmpty(),
                childIds = validChildIds
            )
            includedUnionOrder[u.id] = normalizedUnion
            for (cid in validChildIds) {
                val child = personById[cid] ?: continue
                includePerson(child, 1L)
                if (visitedDescendantIds.add(cid)) {
                    queue.add(cid to 1L)
                }
            }
        }

        // 2. Recursively carry downward descendants (children's spouses + grandchildren, etc.)
        while (queue.isNotEmpty()) {
            val (currId, currDepth) = queue.removeFirst()
            val childUnions = allUnions.filter { u ->
                (u.partnerAId == currId || u.partnerBId == currId) && u.id !in includedUnionOrder
            }
            for (u in childUnions) {
                val otherId = if (u.partnerAId == currId) u.partnerBId else u.partnerAId
                val other = otherId.takeIf { it.isNotBlank() }?.let { personById[it] }
                if (other != null) {
                    includePerson(other, currDepth)
                }
                val validChildIds = u.childIds.filter { it in personById }.distinct()
                val normalizedUnion = u.copy(
                    partnerAId = currId,
                    partnerBId = other?.id.orEmpty(),
                    childIds = validChildIds
                )
                includedUnionOrder[u.id] = normalizedUnion
                for (cid in validChildIds) {
                    val child = personById[cid] ?: continue
                    includePerson(child, currDepth + 1L)
                    if (visitedDescendantIds.add(cid)) {
                        queue.add(cid to (currDepth + 1L))
                    }
                }
            }
        }

        return MaternalSeedSubgraph(
            seedPersonId = seedPerson.id,
            persons = includedPersonOrder.values.toList(),
            unions = includedUnionOrder.values.toList()
        )
    }

    /**
     * Automatically orders sibling groups so cross-married partners sit adjacent to each other
     * across neighboring wedges (e.g., Suma next to Anil, Sarojamma next to Ranganath,
     * Srinivas next to Savithramma, Ramanjinappa next to Renukamma, Parvathamma next to Shivakumar).
     */
    private fun reorderSiblingsForCrossLinks(
        root: RadialNode,
        crossUnions: List<DetectedCrossUnion>
    ) {
        if (crossUnions.isEmpty()) return

        // Map each node to its path of ancestor IDs from root down to itself
        val pathById = mutableMapOf<String, List<String>>()
        fun indexPaths(node: RadialNode, prefix: List<String>) {
            val path = prefix + node.person.id
            pathById[node.person.id] = path
            node.allChildren().forEach { indexPaths(it, path) }
        }
        indexPaths(root, emptyList())

        // Collect directed cross-pairs between subtrees
        val crossPairs = crossUnions.map { it.holderId to it.linkedId }

        // First pass: keep sibling branches with cross-links adjacent under their LCA while preserving natural order
        fun orderSiblingListByAdjacency(siblings: MutableList<RadialNode>) {
            if (siblings.size <= 2) return
            val sibIds = siblings.map { it.person.id }.toSet()
            val adjacency = mutableMapOf<String, MutableSet<String>>()
            for ((a, b) in crossPairs) {
                val pathA = pathById[a] ?: continue
                val pathB = pathById[b] ?: continue
                val ancA = pathA.firstOrNull { it in sibIds }
                val ancB = pathB.firstOrNull { it in sibIds }
                if (ancA != null && ancB != null && ancA != ancB) {
                    adjacency.getOrPut(ancA) { mutableSetOf() }.add(ancB)
                    adjacency.getOrPut(ancB) { mutableSetOf() }.add(ancA)
                }
            }
            if (adjacency.isEmpty()) return

            // Check if every linked pair is already adjacent in original order; if so, preserve exact order!
            val posMap = siblings.mapIndexed { idx, n -> n.person.id to idx }.toMap()
            val alreadyAdjacent = adjacency.all { (u, neighbors) ->
                val pu = posMap[u] ?: return@all true
                neighbors.all { v -> abs(pu - (posMap[v] ?: pu)) == 1 }
            }
            if (alreadyAdjacent) return

            // Otherwise greedily build chains of linked siblings starting from endpoints (degree 1)
            val nodeById = siblings.associateBy { it.person.id }
            val originalOrder = siblings.map { it.person.id }
            val visited = mutableSetOf<String>()
            val result = mutableListOf<RadialNode>()

            for (seedId in originalOrder) {
                if (seedId in visited) continue
                val neighbors = adjacency[seedId]
                if (neighbors.isNullOrEmpty()) {
                    visited.add(seedId)
                    nodeById[seedId]?.let { result.add(it) }
                } else if (neighbors.size == 1) {
                    var curr: String? = seedId
                    while (curr != null && visited.add(curr)) {
                        nodeById[curr]?.let { result.add(it) }
                        curr = adjacency[curr]?.firstOrNull { it !in visited }
                    }
                }
            }
            // Append any remaining nodes (e.g. cycles)
            for (seedId in originalOrder) {
                if (visited.add(seedId)) {
                    nodeById[seedId]?.let { result.add(it) }
                }
            }
            if (result.size == siblings.size) {
                siblings.clear()
                siblings.addAll(result)
            }
        }

        fun applyAdjacencyPass(node: RadialNode) {
            node.marriages.forEach { m ->
                orderSiblingListByAdjacency(m.children)
                m.children.forEach { applyAdjacencyPass(it) }
            }
            orderSiblingListByAdjacency(node.singleChildren)
            node.singleChildren.forEach { applyAdjacencyPass(it) }
        }
        applyAdjacencyPass(root)

        // Compute deterministic DFS rank (pre-order position) so we know which branch is CCW vs CW
        val dfsRank = mutableMapOf<String, Int>()
        var counter = 0
        fun computeRank(node: RadialNode) {
            dfsRank[node.person.id] = counter++
            node.allChildren().forEach { computeRank(it) }
        }
        computeRank(root)

        // Second pass: inside every sibling list, push children whose subtree links CCW to the
        // start (-1) and children whose subtree links CW to the end (+1) so partners kiss across edges!
        fun subtreeMemberIds(node: RadialNode): Set<String> {
            val out = mutableSetOf<String>()
            fun collect(n: RadialNode) {
                out.add(n.person.id)
                n.allChildren().forEach { collect(it) }
            }
            collect(node)
            return out
        }

        fun pushLinkedEdges(siblings: MutableList<RadialNode>) {
            if (siblings.size <= 1) return
            val originalIdx = siblings.mapIndexed { i, n -> n.person.id to i }.toMap()
            val membersByChild = siblings.associate { it.person.id to subtreeMemberIds(it) }
            val groupMemberIds = membersByChild.values.flatten().toSet()

            val biasByChild = siblings.associate { child ->
                val members = membersByChild[child.person.id].orEmpty()
                val childRank = dfsRank[child.person.id] ?: 0
                var ccwPull = 0
                var cwPull = 0
                for ((a, b) in crossPairs) {
                    val partnerOutside = when {
                        a in members && b !in groupMemberIds -> b
                        b in members && a !in groupMemberIds -> a
                        else -> null
                    }
                    if (partnerOutside != null) {
                        val partnerRank = dfsRank[partnerOutside] ?: childRank
                        if (partnerRank < childRank) ccwPull++ else if (partnerRank > childRank) cwPull++
                    }
                }
                val bias = when {
                    ccwPull > cwPull -> -1
                    cwPull > ccwPull -> 1
                    else -> 0
                }
                child.person.id to bias
            }
            siblings.sortWith(
                compareBy<RadialNode> { biasByChild[it.person.id] ?: 0 }
                    .thenBy { originalIdx[it.person.id] ?: 0 }
            )
        }

        fun applyEdgePushPass(node: RadialNode) {
            node.marriages.forEach { m ->
                pushLinkedEdges(m.children)
                m.children.forEach { applyEdgePushPass(it) }
            }
            pushLinkedEdges(node.singleChildren)
            node.singleChildren.forEach { applyEdgePushPass(it) }
        }
        applyEdgePushPass(root)
    }

    private fun chooseBranchArcGeneration(root: RadialNode, maxGen: Int): Int {
        // Count how many nodes exist at each generation; for 5+ gen trees like Narasanna,
        // Gen 4 has the 8 major family branches (Siddappa..Krishnappa). For smaller trees,
        // pick the first generation below root that splits into >= 2 branches.
        val countByGen = mutableMapOf<Int, Int>()
        fun count(n: RadialNode) {
            countByGen[n.gen] = (countByGen[n.gen] ?: 0) + 1
            n.allChildren().forEach { count(it) }
        }
        count(root)
        if (maxGen >= 5 && (countByGen[4] ?: 0) >= 3) return 4
        for (g in 2..maxGen) {
            if ((countByGen[g] ?: 0) >= 2) return g
        }
        return min(2, maxGen)
    }

    private fun buildGenerationRings(
        maxGen: Int,
        rootHasSpouse: Boolean
    ): List<CircularGenerationRing> {
        val count = max(1, maxGen)
        val rings = mutableListOf<CircularGenerationRing>()

        // Tuned concentric radii for ~106 people across 7 generations with generous radial text space
        val presetOuter = floatArrayOf(
            0f,      // unused 0
            98f,     // Gen 1
            208f,    // Gen 2
            352f,    // Gen 3
            584f,    // Gen 4
            876f,    // Gen 5
            1178f,   // Gen 6
            1468f    // Gen 7
        )
        val presetNode = floatArrayOf(
            0f,
            if (rootHasSpouse) 44f else 0f, // Gen 1
            152f,                           // Gen 2
            278f,                           // Gen 3
            458f,                           // Gen 4
            712f,                           // Gen 5
            1008f,                          // Gen 6
            1298f                           // Gen 7
        )

        var prevOuter = 0f
        for (g in 1..count) {
            val outer = if (g < presetOuter.size) presetOuter[g] else prevOuter + 285f
            val nodeR = if (g < presetNode.size) presetNode[g] else prevOuter + 122f
            rings.add(
                CircularGenerationRing(
                    generationNumber = g,
                    innerRadius = prevOuter,
                    outerRadius = outer,
                    nodeRadius = nodeR
                )
            )
            prevOuter = outer
        }
        return rings
    }

    private fun computeArcRadius(parentRadius: Float, childRadius: Float, parentGen: Int): Float {
        if (parentRadius < 10f) return childRadius * 0.45f
        val fraction = when {
            parentGen <= 3 -> 0.42f
            else -> 0.44f
        }
        return parentRadius + (childRadius - parentRadius) * fraction
    }

    internal fun polarToCartesian(radius: Float, angleDeg: Float): Pair<Float, Float> {
        val rad = angleDeg * (PI / 180.0)
        return (radius * cos(rad)).toFloat() to (radius * sin(rad)).toFloat()
    }
}
