package com.example.domain

/**
 * Immutable data models produced by [CircularTreeLayoutEngine] for rendering the
 * concentric radial family tree without altering the existing top-down tree layout.
 */
data class CircularGenerationRing(
    val generationNumber: Int, // 1-based (Gen 1 at center .. Gen 7 at perimeter)
    val innerRadius: Float,
    val outerRadius: Float,
    val nodeRadius: Float
)

data class CircularPersonNode(
    val person: PersonNode,
    val generationNumber: Int,
    val angleDeg: Float,
    val radius: Float,
    val x: Float,
    val y: Float,
    val branchId: String,
    val branchColorIndex: Int,
    val isMarriedInSpouse: Boolean,
    val crossLinkNumber: Int? = null, // 1..N for within-family marriages (♥1..♥5)
    val primaryParentId: String? = null,
    val secondaryParentId: String? = null,
    val partnerIds: List<String> = emptyList(),
    val childIds: List<String> = emptyList()
) {
    /**
     * True when this person married into the current family tree from an external family
     * (not born inside the current tree and not part of an internal/cross-branch marriage).
     * Eligible for "Flip the Circle" to view or build their maternal/origin family tree.
     */
    val isExternalFlipEligible: Boolean
        get() = isMarriedInSpouse && crossLinkNumber == null && primaryParentId == null && partnerIds.isNotEmpty()
}

/**
 * Describes a valid target for flipping into a married-in spouse's or parent's side family tree.
 *
 * - [isSelf] = `true`: the tapped person themselves married in from an external family
 *   (e.g., Kavitha married into Chidananda's tree).
 * - [isSelf] = `false`: the tapped person is a child of an external married-in parent
 *   (e.g., Vikas or Ullas -> mother Kavitha), allowing children to view their mother's
 *   (or external father's) side family tree directly.
 */
data class MaternalFlipTarget(
    val targetPerson: PersonNode,
    val isSelf: Boolean,
    val parentRelationLabel: String? = null
) {
    val targetFirstName: String
        get() = targetPerson.fullName.substringBefore(" ").ifBlank { targetPerson.fullName }
}

data class CircularCoupleLink(
    val unionId: String,
    val partnerAId: String,
    val partnerBId: String,
    val radius: Float,
    val startAngleDeg: Float,
    val endAngleDeg: Float,
    val branchColorIndex: Int
)

data class CircularBranchConnector(
    val unionId: String,
    val parentIds: List<String>,
    val parentAngleDeg: Float,
    val parentRadius: Float,
    val isSingleParent: Boolean,
    val arcRadius: Float,
    val childTargets: List<CircularChildTarget>,
    val branchColorIndex: Int
)

data class CircularChildTarget(
    val personId: String,
    val angleDeg: Float,
    val radius: Float
)

data class CircularCrossLink(
    val unionId: String,
    val linkNumber: Int,
    val partnerAId: String,
    val partnerBId: String,
    val angleADeg: Float,
    val radiusA: Float,
    val angleBDeg: Float,
    val radiusB: Float,
    val childIds: List<String>
)

data class CircularBranchArc(
    val branchId: String,
    val label: String,
    val startAngleDeg: Float,
    val endAngleDeg: Float,
    val radius: Float,
    val colorIndex: Int
)

data class CircularLineageHighlight(
    val focusPersonId: String,
    val highlightedPersonIds: Set<String>,
    val primaryPathPersonIds: Set<String>,
    val highlightedUnionIds: Set<String>,
    val highlightedCrossLinkIds: Set<String>,
    val bothBranchesMode: Boolean = false
)

data class CircularTreeLayout(
    val rootPersonId: String?,
    val rings: List<CircularGenerationRing>,
    val nodes: List<CircularPersonNode>,
    val nodesById: Map<String, CircularPersonNode>,
    val coupleLinks: List<CircularCoupleLink>,
    val branchConnectors: List<CircularBranchConnector>,
    val crossLinks: List<CircularCrossLink>,
    val branchArcs: List<CircularBranchArc>,
    val outerRadius: Float,
    val gapCenterAngleDeg: Float = -90f,
    val gapSweepDeg: Float = 16f
) {
    fun crossLinkForPerson(personId: String): CircularCrossLink? =
        crossLinks.firstOrNull { it.partnerAId == personId || it.partnerBId == personId }

    companion object {
        val EMPTY = CircularTreeLayout(
            rootPersonId = null,
            rings = emptyList(),
            nodes = emptyList(),
            nodesById = emptyMap(),
            coupleLinks = emptyList(),
            branchConnectors = emptyList(),
            crossLinks = emptyList(),
            branchArcs = emptyList(),
            outerRadius = 400f
        )
    }
}
