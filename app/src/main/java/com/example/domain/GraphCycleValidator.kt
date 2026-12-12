package com.example.domain

import java.util.ArrayDeque

/**
 * Result of validating a proposed union, parent-child link, or gender change
 * against graph integrity and biological family rules.
 */
sealed class GraphValidationResult {
    data object Valid : GraphValidationResult()
    data class Rejected(val reason: String) : GraphValidationResult()
}

/**
 * Enforces single-source-of-truth graph integrity, cycle prevention, and biological family rules:
 * - Permits intra-family marriages between any two collateral relatives
 *   (e.g., same-generation cross-cousins, cross-generation uncle-niece / Mama-Niece unions).
 * - Rejects marriages between direct lineal ancestors and descendants (and self-unions)
 *   to prevent impossible biological ancestor cycles.
 * - Enforces that every child has 2 biological parents: 1 Male and 1 Female.
 * - Enforces that creating a child for a person requires an opposite-gender partner (1 Male & 1 Female),
 *   and attaches the child directly to that partner union link.
 */
object GraphCycleValidator {

    fun oppositeBiologicalGender(gender: Gender): Gender? = when (gender) {
        Gender.MALE -> Gender.FEMALE
        Gender.FEMALE -> Gender.MALE
        Gender.OTHER -> null
    }

    fun defaultCoParentName(anchorFullName: String, coParentGender: Gender): String {
        val firstName = anchorFullName.trim().substringBefore(" ").ifBlank { "Member" }
        val role = if (coParentGender == Gender.MALE) "Father" else "Mother"
        return "$role of $firstName"
    }

    fun parentUnionOf(personId: String, unions: List<UnionEdge>): UnionEdge? =
        unions.firstOrNull { personId in it.childIds }

    /**
     * Returns true if [union] has two distinct existing partners where one is MALE and one is FEMALE.
     */
    fun isCompleteTwoParentUnion(
        union: UnionEdge,
        personById: Map<String, PersonNode>
    ): Boolean {
        if (union.partnerAId.isBlank() || union.partnerBId.isBlank()) return false
        if (union.partnerAId == union.partnerBId) return false
        val pA = personById[union.partnerAId] ?: return false
        val pB = personById[union.partnerBId] ?: return false
        val gA = Gender.fromRaw(pA.gender)
        val gB = Gender.fromRaw(pB.gender)
        return (gA == Gender.MALE && gB == Gender.FEMALE) || (gA == Gender.FEMALE && gB == Gender.MALE)
    }

    /**
     * Returns all complete opposite-gender (1 Male + 1 Female) partner unions belonging to [personId].
     */
    fun validPartnerUnionsOf(
        personId: String,
        unions: List<UnionEdge>,
        personById: Map<String, PersonNode>
    ): List<UnionEdge> = unions.filter { u ->
        (u.partnerAId == personId || u.partnerBId == personId) &&
            isCompleteTwoParentUnion(u, personById)
    }

    /**
     * Returns an existing incomplete single-parent union belonging to [personId]
     * (one partner is [personId] and the other partner is blank/missing).
     */
    fun singleParentUnionOf(
        personId: String,
        unions: List<UnionEdge>
    ): UnionEdge? = unions.firstOrNull { u ->
        (u.partnerAId == personId && u.partnerBId.isBlank()) ||
            (u.partnerBId == personId && u.partnerAId.isBlank())
    }

    /**
     * Represents consolidating one or more incomplete single-parent unions into
     * that parent's sole complete 2-parent couple union so all children drop from ONE couple line.
     */
    data class SingleParentUnionMerge(
        val targetCoupleUnion: UnionEdge,
        val mergedChildIds: List<String>,
        val redundantSingleUnionIds: List<String>
    )

    /**
     * Detects any parent who has BOTH an incomplete single-parent union (blank partner)
     * AND a single complete 2-parent couple union, returning the merges needed so all
     * children attach cleanly to the couple union with a single connector line.
     */
    fun findSingleParentConsolidations(
        unions: List<UnionEdge>,
        personById: Map<String, PersonNode>
    ): List<SingleParentUnionMerge> {
        val singleUnionsByParent = mutableMapOf<String, MutableList<UnionEdge>>()
        for (u in unions) {
            val soleParentId = when {
                u.partnerAId.isNotBlank() && u.partnerBId.isBlank() -> u.partnerAId
                u.partnerBId.isNotBlank() && u.partnerAId.isBlank() -> u.partnerBId
                else -> null
            } ?: continue
            singleUnionsByParent.getOrPut(soleParentId) { mutableListOf() }.add(u)
        }
        if (singleUnionsByParent.isEmpty()) return emptyList()

        val merges = mutableListOf<SingleParentUnionMerge>()
        val claimedCoupleIds = mutableSetOf<String>()
        for ((parentId, soloUnions) in singleUnionsByParent) {
            val completeUnions = validPartnerUnionsOf(parentId, unions, personById)
            // Only auto-merge when there is unambiguously ONE complete couple union for this parent
            if (completeUnions.size == 1) {
                val target = completeUnions.first()
                if (target.id in claimedCoupleIds) continue
                val combinedChildren = (soloUnions.flatMap { it.childIds } + target.childIds)
                    .distinct()
                    .take(30)
                merges.add(
                    SingleParentUnionMerge(
                        targetCoupleUnion = target,
                        mergedChildIds = combinedChildren,
                        redundantSingleUnionIds = soloUnions.map { it.id }
                    )
                )
                claimedCoupleIds.add(target.id)
            }
        }
        return merges
    }

    /**
     * Returns a normalized list of unions where any parent's redundant single-parent unions
     * are folded into their complete couple union so only ONE line drops from the couple.
     */
    fun consolidateSingleParentUnions(
        unions: List<UnionEdge>,
        personById: Map<String, PersonNode>
    ): List<UnionEdge> {
        val merges = findSingleParentConsolidations(unions, personById)
        if (merges.isEmpty()) return unions

        val removeIds = merges.flatMap { it.redundantSingleUnionIds }.toSet()
        val updatedChildrenByUnionId = merges.associate { it.targetCoupleUnion.id to it.mergedChildIds }

        return unions.mapNotNull { u ->
            if (u.id in removeIds) {
                null
            } else {
                val merged = updatedChildrenByUnionId[u.id]
                if (merged != null) u.copy(childIds = merged) else u
            }
        }
    }

    /**
     * If [childId] currently belongs to an incomplete single-parent union, returns the required
     * opposite biological gender of the missing second parent; otherwise null.
     */
    fun missingParentGenderFor(
        childId: String,
        unions: List<UnionEdge>,
        personById: Map<String, PersonNode>
    ): Gender? {
        val u = parentUnionOf(childId, unions) ?: return null
        if (isCompleteTwoParentUnion(u, personById)) return null
        val existingParentId = when {
            u.partnerAId.isNotBlank() && u.partnerBId.isBlank() -> u.partnerAId
            u.partnerBId.isNotBlank() && u.partnerAId.isBlank() -> u.partnerBId
            else -> return null
        }
        val existingParent = personById[existingParentId] ?: return null
        return oppositeBiologicalGender(Gender.fromRaw(existingParent.gender))
    }

    /**
     * Orders two partner IDs consistently as (maleId, femaleId) when genders are known.
     */
    fun orderPartnersMaleFirst(
        idA: String,
        genderA: Gender,
        idB: String,
        genderB: Gender
    ): Pair<String, String> = when {
        genderA == Gender.MALE && genderB == Gender.FEMALE -> idA to idB
        genderB == Gender.MALE && genderA == Gender.FEMALE -> idB to idA
        else -> idA to idB
    }

    /**
     * Validates creating a marriage/partnership union between [partnerAId] and [partnerBId].
     * When [personById] contains both partners, also enforces 1 Male + 1 Female biological pairing.
     */
    fun validateUnion(
        partnerAId: String,
        partnerBId: String,
        existingUnions: List<UnionEdge>,
        personById: Map<String, PersonNode> = emptyMap()
    ): GraphValidationResult {
        if (partnerAId.isBlank() || partnerBId.isBlank()) {
            return GraphValidationResult.Valid
        }
        if (partnerAId == partnerBId) {
            return GraphValidationResult.Rejected("A person cannot be linked as their own spouse.")
        }

        val duplicateExists = existingUnions.any { u ->
            (u.partnerAId == partnerAId && u.partnerBId == partnerBId) ||
                (u.partnerAId == partnerBId && u.partnerBId == partnerAId)
        }
        if (duplicateExists) {
            return GraphValidationResult.Rejected("These two relatives are already linked in a union.")
        }

        // Enforce 1 Male + 1 Female biological partnership when person records are available
        val pA = personById[partnerAId]
        val pB = personById[partnerBId]
        if (pA != null && pB != null) {
            val gA = Gender.fromRaw(pA.gender)
            val gB = Gender.fromRaw(pB.gender)
            if (gA == Gender.OTHER || gB == Gender.OTHER) {
                return GraphValidationResult.Rejected(
                    "Both partners must have Male or Female gender set before creating a union."
                )
            }
            if (gA == gB) {
                return GraphValidationResult.Rejected(
                    "A partner union must link 1 Male and 1 Female member."
                )
            }
        }

        val parentsOf = buildParentMap(existingUnions)
        val ancestorsOfA = collectAllAncestors(partnerAId, parentsOf)
        if (partnerBId in ancestorsOfA) {
            return GraphValidationResult.Rejected(
                "Invalid union: a person cannot marry their direct lineal ancestor."
            )
        }

        val ancestorsOfB = collectAllAncestors(partnerBId, parentsOf)
        if (partnerAId in ancestorsOfB) {
            return GraphValidationResult.Rejected(
                "Invalid union: a person cannot marry their direct lineal descendant."
            )
        }

        return GraphValidationResult.Valid
    }

    /**
     * Validates adding a new spouse of [newSpouseGender] to [anchorPerson].
     */
    fun validateNewSpouseGender(
        anchorPerson: PersonNode,
        newSpouseGender: Gender
    ): GraphValidationResult {
        val anchorGender = Gender.fromRaw(anchorPerson.gender)
        val required = oppositeBiologicalGender(anchorGender)
            ?: return GraphValidationResult.Rejected(
                "Set ${anchorPerson.fullName}'s gender to Male or Female before adding a partner."
            )
        if (newSpouseGender != required) {
            return GraphValidationResult.Rejected(
                "A partner for ${anchorPerson.fullName} (${anchorGender.label}) must be ${required.label}."
            )
        }
        return GraphValidationResult.Valid
    }

    /**
     * Validates adding a parent of [newParentGender] to [anchorPerson]:
     * - Rejects if [anchorPerson] already has both parents (1 Male & 1 Female).
     * - Rejects non-binary/OTHER gender for biological parents.
     * - If 1 parent already exists, enforces that [newParentGender] is the opposite biological gender.
     */
    fun validateAddParent(
        anchorPerson: PersonNode,
        newParentGender: Gender,
        existingUnions: List<UnionEdge>,
        personById: Map<String, PersonNode>
    ): GraphValidationResult {
        if (newParentGender == Gender.OTHER) {
            return GraphValidationResult.Rejected(
                "A parent must be Male (Father) or Female (Mother)."
            )
        }
        val existingParentUnion = parentUnionOf(anchorPerson.id, existingUnions)
        if (existingParentUnion != null) {
            if (isCompleteTwoParentUnion(existingParentUnion, personById)) {
                return GraphValidationResult.Rejected(
                    "${anchorPerson.fullName} already has both parents (1 Male and 1 Female)."
                )
            }
            val missingGender = missingParentGenderFor(anchorPerson.id, existingUnions, personById)
            if (missingGender != null && newParentGender != missingGender) {
                val role = if (missingGender == Gender.MALE) "Father (Male)" else "Mother (Female)"
                return GraphValidationResult.Rejected(
                    "${anchorPerson.fullName} already has one ${newParentGender.label} parent. Please add the missing $role."
                )
            }
        }
        return GraphValidationResult.Valid
    }

    /**
     * Validates creating/linking a child for [anchorPerson]:
     * - [anchorPerson] must be Male or Female.
     * - Must either attach to a valid 1-Male + 1-Female [targetUnion] belonging to [anchorPerson],
     *   OR supply an opposite-gender co-parent ([coParentGender]) to form the partner union first.
     */
    fun validateAddChildFromPartner(
        anchorPerson: PersonNode,
        targetUnion: UnionEdge?,
        coParentGender: Gender?,
        personById: Map<String, PersonNode>
    ): GraphValidationResult {
        val anchorGender = Gender.fromRaw(anchorPerson.gender)
        val requiredPartnerGender = oppositeBiologicalGender(anchorGender)
            ?: return GraphValidationResult.Rejected(
                "Set ${anchorPerson.fullName}'s gender to Male or Female before adding a child."
            )

        if (targetUnion != null) {
            val belongsToAnchor = targetUnion.partnerAId == anchorPerson.id || targetUnion.partnerBId == anchorPerson.id
            if (!belongsToAnchor) {
                return GraphValidationResult.Rejected("Selected partner union does not include ${anchorPerson.fullName}.")
            }
            if (!isCompleteTwoParentUnion(targetUnion, personById)) {
                return GraphValidationResult.Rejected(
                    "A child must be created from a partner link with 1 Male and 1 Female parent."
                )
            }
            return GraphValidationResult.Valid
        }

        if (coParentGender == null) {
            return GraphValidationResult.Rejected(
                "${anchorPerson.fullName} needs a ${requiredPartnerGender.label} partner before adding a child."
            )
        }
        if (coParentGender != requiredPartnerGender) {
            return GraphValidationResult.Rejected(
                "The co-parent for ${anchorPerson.fullName} (${anchorGender.label}) must be ${requiredPartnerGender.label}."
            )
        }
        return GraphValidationResult.Valid
    }

    /**
     * Validates editing [person]'s gender so existing partner/parent unions never violate 1 Male + 1 Female.
     */
    fun validateGenderChange(
        person: PersonNode,
        newGender: Gender,
        existingUnions: List<UnionEdge>,
        personById: Map<String, PersonNode>
    ): GraphValidationResult {
        val currentGender = Gender.fromRaw(person.gender)
        if (currentGender == newGender) return GraphValidationResult.Valid

        val myPartnerUnions = existingUnions.filter { it.partnerAId == person.id || it.partnerBId == person.id }
        if (myPartnerUnions.isEmpty()) return GraphValidationResult.Valid

        if (newGender == Gender.OTHER) {
            return GraphValidationResult.Rejected(
                "Cannot change gender to Other while ${person.fullName} is linked in a partner or parent union."
            )
        }
        for (u in myPartnerUnions) {
            val otherId = if (u.partnerAId == person.id) u.partnerBId else u.partnerAId
            val other = personById[otherId] ?: continue
            if (Gender.fromRaw(other.gender) == newGender) {
                return GraphValidationResult.Rejected(
                    "Cannot change ${person.fullName} to ${newGender.label} because partner ${other.fullName} is also ${newGender.label}."
                )
            }
        }
        return GraphValidationResult.Valid
    }

    /**
     * Validates adding [childId] as a child of [parentIds] so no parent-child cycle is created.
     */
    fun validateParentChildLink(
        parentIds: List<String>,
        childId: String,
        existingUnions: List<UnionEdge>
    ): GraphValidationResult {
        val validParents = parentIds.filter { it.isNotBlank() }
        if (childId.isBlank() || validParents.isEmpty()) return GraphValidationResult.Valid
        if (childId in validParents) {
            return GraphValidationResult.Rejected("A person cannot be their own parent or child.")
        }

        val parentsOf = buildParentMap(existingUnions)
        for (parentId in validParents) {
            val ancestorsOfParent = collectAllAncestors(parentId, parentsOf)
            if (childId in ancestorsOfParent) {
                return GraphValidationResult.Rejected(
                    "Invalid lineage link: this would create an ancestor-descendant cycle."
                )
            }
        }
        return GraphValidationResult.Valid
    }

    /**
     * Returns true if [candidateAncestorId] is a lineal ancestor of [personId] via parent-child edges.
     */
    fun isLinealAncestor(
        candidateAncestorId: String,
        personId: String,
        existingUnions: List<UnionEdge>
    ): Boolean {
        if (candidateAncestorId.isBlank() || personId.isBlank() || candidateAncestorId == personId) return false
        return candidateAncestorId in collectAllAncestors(personId, buildParentMap(existingUnions))
    }

    private fun buildParentMap(unions: List<UnionEdge>): Map<String, Set<String>> {
        val parentsOf = mutableMapOf<String, MutableSet<String>>()
        for (u in unions) {
            for (childId in u.childIds) {
                if (childId.isBlank()) continue
                val set = parentsOf.getOrPut(childId) { LinkedHashSet() }
                if (u.partnerAId.isNotBlank()) set.add(u.partnerAId)
                if (u.partnerBId.isNotBlank()) set.add(u.partnerBId)
            }
        }
        return parentsOf
    }

    private fun collectAllAncestors(
        startPersonId: String,
        parentsOf: Map<String, Set<String>>
    ): Set<String> {
        val visited = HashSet<String>()
        val queue = ArrayDeque<String>()
        queue.add(startPersonId)

        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            for (parent in parentsOf[curr].orEmpty()) {
                if (visited.add(parent)) {
                    queue.add(parent)
                }
            }
        }
        return visited
    }
}
