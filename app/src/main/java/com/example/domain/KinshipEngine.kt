package com.example.domain

import java.util.ArrayDeque

/**
 * Multi-Path Regional Kinship Resolver.
 *
 * Handles consanguineous / intra-family marriages (same-generation cross-cousins and
 * cross-generation uncle-niece / Mama-Niece unions) by extracting BOTH:
 *  1. The shortest blood-only path (PARENT / CHILD / SIBLING edges only)
 *  2. The shortest marriage-inclusive path (using at least one SPOUSE edge)
 *
 * When two distinct cultural titles exist, formats them as `<Primary> (also <Secondary>)`
 * (e.g. "Bhava (also Mama)" or "Attige (also Thangi)") and calculates privacy hop distance
 * as the minimum across both blood and marriage edges.
 */
object KinshipEngine {

    private enum class StepType {
        PARENT,
        CHILD,
        SPOUSE,
        SIBLING
    }

    private data class GraphStep(
        val type: StepType,
        val toId: String
    )

    private data class ResolvedTerm(
        val regional: String,
        val english: String,
        val hops: Int,
        val pathNodeIds: List<String>,
        val steps: List<StepType>,
        val isGenericFallback: Boolean = false
    )

    /**
     * Resolves the multi-path regional kinship between [viewerId] and [targetId].
     */
    fun resolveKinship(
        viewerId: String,
        targetId: String,
        persons: List<PersonNode>,
        unions: List<UnionEdge>,
        pack: KinshipPack
    ): KinshipResult {
        val all = resolveAllKinships(viewerId, persons, unions, pack)
        return all[targetId] ?: KinshipResult(
            regionalTerm = "Extended Kin",
            englishFallback = "Not yet linked",
            hopDistance = 99,
            pathSummary = "Connect via parent, spouse, or sibling",
            withinTwoHops = false
        )
    }

    /**
     * Resolves multi-path regional kinship from [mePersonId] to every person in the family graph.
     */
    fun resolveAllKinships(
        mePersonId: String?,
        persons: List<PersonNode>,
        unions: List<UnionEdge>,
        pack: KinshipPack
    ): Map<String, KinshipResult> {
        if (mePersonId.isNullOrBlank()) return emptyMap()
        val personById = persons.associateBy { it.id }
        val me = personById[mePersonId] ?: return emptyMap()

        val allAdj = buildAdjacency(persons, unions, includeSpouse = true)
        val bloodAdj = buildAdjacency(persons, unions, includeSpouse = false)

        // 1. Shortest true blood-only paths from `me` (monotone genealogical: UP* -> [SIBLING] -> DOWN*,
        //    never stepping CHILD -> PARENT across a marriage via a shared child)
        val bloodPaths = bfsShortestBloodPaths(me.id, bloodAdj)

        // 2. Shortest paths using at least one SPOUSE edge (2-state BFS: (nodeId, usedSpouse))
        val marriageUsingPaths = bfsShortestMarriageUsingPaths(me.id, allAdj)

        // 3. Shortest overall marriage-inclusive paths from `me`
        val overallPaths = bfsShortestPaths(me.id, allAdj)

        val result = mutableMapOf<String, KinshipResult>()
        result[me.id] = KinshipResult(
            regionalTerm = when (pack) {
                KinshipPack.KANNADA -> "Naanu (Me)"
                KinshipPack.TELUGU -> "Nenu (Me)"
                KinshipPack.TAMIL -> "Naan (Me)"
                KinshipPack.HINDI -> "Main (Me)"
                KinshipPack.ENGLISH -> "You"
            },
            englishFallback = "You",
            hopDistance = 0,
            pathSummary = "Your profile",
            withinTwoHops = true,
            pathNodeIds = listOf(me.id)
        )

        for (target in persons) {
            if (target.id == me.id) continue

            val bloodPath = bloodPaths[target.id]
            val marriagePath = marriageUsingPaths[target.id]
            val overallPath = overallPaths[target.id]

            if (bloodPath == null && overallPath == null) {
                result[target.id] = KinshipResult(
                    regionalTerm = "Extended Kin",
                    englishFallback = "Not yet linked",
                    hopDistance = 99,
                    pathSummary = "Connect via parent, spouse, or sibling",
                    withinTwoHops = false
                )
                continue
            }

            val resolvedBlood = bloodPath?.let { resolvePathToTerm(me, target, it, personById, pack) }
            val resolvedMarriage = marriagePath
                ?.takeIf { isMeaningfulSecondaryMarriagePath(it, bloodPath) }
                ?.let { resolvePathToTerm(me, target, it, personById, pack) }
            val resolvedOverall = overallPath?.let { resolvePathToTerm(me, target, it, personById, pack) }

            val minHops = listOfNotNull(bloodPath?.size, marriagePath?.size, overallPath?.size).minOrNull() ?: 99

            // Choose primary and optional secondary distinct cultural titles
            val primary: ResolvedTerm
            val secondary: ResolvedTerm?

            if (resolvedBlood != null && resolvedMarriage != null &&
                !resolvedBlood.isGenericFallback && !resolvedMarriage.isGenericFallback &&
                !resolvedBlood.regional.equals(resolvedMarriage.regional, ignoreCase = true)
            ) {
                // Both a valid blood kinship AND a distinct marriage kinship exist (intra-family marriage!)
                if (resolvedMarriage.hops <= resolvedBlood.hops) {
                    primary = resolvedMarriage
                    secondary = resolvedBlood
                } else {
                    primary = resolvedBlood
                    secondary = resolvedMarriage
                }
            } else {
                primary = resolvedOverall ?: resolvedBlood ?: resolvedMarriage!!
                secondary = null
            }

            val hopText = if (minHops == 1) "1 hop" else "$minHops hops"
            val summary = if (secondary != null) {
                "${primary.english} & ${secondary.english} · $hopText"
            } else {
                "${primary.english} · $hopText"
            }

            result[target.id] = KinshipResult(
                regionalTerm = primary.regional,
                englishFallback = primary.english,
                hopDistance = minHops,
                pathSummary = summary,
                withinTwoHops = minHops <= 2,
                pathNodeIds = primary.pathNodeIds,
                secondaryRegionalTerm = secondary?.regional,
                secondaryEnglishFallback = secondary?.english,
                secondaryPathNodeIds = secondary?.pathNodeIds.orEmpty()
            )
        }

        return result
    }

    /**
     * Filters out trivial redundant spouse detours (such as reaching your own biological parent
     * via `Mother -> Spouse -> Father` or your own child via `Spouse -> Child`), while preserving
     * genuine dual-kinship paths created by intra-family marriages.
     */
    private fun isMeaningfulSecondaryMarriagePath(
        marriagePath: List<GraphStep>,
        bloodPath: List<GraphStep>?
    ): Boolean {
        if (marriagePath.isEmpty() || marriagePath.size > 4) return false
        val mSteps = marriagePath.map { it.type }
        val bSteps = bloodPath?.map { it.type } ?: return true

        // Ignore Mother -> Spouse -> Father when target is already 1-hop Parent
        if (bSteps == listOf(StepType.PARENT) && mSteps == listOf(StepType.PARENT, StepType.SPOUSE)) return false
        // Ignore Spouse -> Child when target is already 1-hop Child
        if (bSteps == listOf(StepType.CHILD) && mSteps == listOf(StepType.SPOUSE, StepType.CHILD)) return false
        // Ignore Parent -> Parent -> Spouse when target is already 2-hop Grandparent
        if (bSteps == listOf(StepType.PARENT, StepType.PARENT) &&
            mSteps == listOf(StepType.PARENT, StepType.PARENT, StepType.SPOUSE)
        ) return false
        // Ignore Spouse -> Parent -> Parent or Child -> Child -> Spouse trivialities if 1 hop blood
        if (bSteps == listOf(StepType.PARENT) && mSteps.size > 2) return false
        if (bSteps == listOf(StepType.CHILD) && mSteps.size > 2) return false
        return true
    }

    /**
     * Finds the shortest true consanguineous (blood) paths from [startId].
     * Enforces canonical genealogical monotonicity: zero or more upward [StepType.PARENT] steps,
     * optionally one [StepType.SIBLING] step, then zero or more downward [StepType.CHILD] steps.
     * This prevents jumping across a marriage via `CHILD -> PARENT` (co-parent shortcut).
     */
    private fun bfsShortestBloodPaths(
        startId: String,
        bloodAdj: Map<String, List<GraphStep>>
    ): Map<String, List<GraphStep>> {
        // phase 0 = ascending (PARENT allowed, can transition to SIBLING or CHILD)
        // phase 1 = descending (only CHILD allowed)
        val results = mutableMapOf<String, List<GraphStep>>()
        val visited = HashSet<Pair<String, Int>>().apply { add(startId to 0) }
        val queue = ArrayDeque<Triple<String, Int, List<GraphStep>>>()
        queue.add(Triple(startId, 0, emptyList()))

        while (queue.isNotEmpty()) {
            val (currId, phase, path) = queue.removeFirst()
            if (path.isNotEmpty() && !results.containsKey(currId)) {
                results[currId] = path
            }
            for (step in bloodAdj[currId].orEmpty()) {
                val nextPhase = when {
                    phase == 0 && step.type == StepType.PARENT -> 0
                    phase == 0 && (step.type == StepType.SIBLING || step.type == StepType.CHILD) -> 1
                    phase == 1 && step.type == StepType.CHILD -> 1
                    else -> continue
                }
                if (step.toId == startId || path.any { it.toId == step.toId }) continue
                val state = step.toId to nextPhase
                if (visited.add(state)) {
                    queue.add(Triple(step.toId, nextPhase, path + step))
                }
            }
        }
        return results
    }

    private fun bfsShortestPaths(
        startId: String,
        adj: Map<String, List<GraphStep>>
    ): Map<String, List<GraphStep>> {
        val paths = mutableMapOf<String, List<GraphStep>>()
        val visited = HashSet<String>().apply { add(startId) }
        val queue = ArrayDeque<Pair<String, List<GraphStep>>>()
        queue.add(startId to emptyList())

        while (queue.isNotEmpty()) {
            val (currId, path) = queue.removeFirst()
            if (path.isNotEmpty()) {
                paths[currId] = path
            }
            for (step in adj[currId].orEmpty()) {
                if (visited.add(step.toId)) {
                    queue.add(step.toId to (path + step))
                }
            }
        }
        return paths
    }

    /**
     * Finds the shortest simple path from [startId] to every reachable node that uses
     * at least one [StepType.SPOUSE] edge.
     */
    private fun bfsShortestMarriageUsingPaths(
        startId: String,
        adj: Map<String, List<GraphStep>>
    ): Map<String, List<GraphStep>> {
        val results = mutableMapOf<String, List<GraphStep>>()
        val visited = HashSet<Pair<String, Boolean>>().apply { add(startId to false) }
        val queue = ArrayDeque<Triple<String, Boolean, List<GraphStep>>>()
        queue.add(Triple(startId, false, emptyList()))

        while (queue.isNotEmpty()) {
            val (currId, usedSpouse, path) = queue.removeFirst()
            if (usedSpouse && currId != startId && !results.containsKey(currId)) {
                results[currId] = path
            }
            if (path.size >= 4) continue
            for (step in adj[currId].orEmpty()) {
                // Keep path simple (no revisiting nodes already on this path)
                if (step.toId == startId || path.any { it.toId == step.toId }) continue
                val nextUsedSpouse = usedSpouse || (step.type == StepType.SPOUSE)
                val state = step.toId to nextUsedSpouse
                if (visited.add(state)) {
                    queue.add(Triple(step.toId, nextUsedSpouse, path + step))
                }
            }
        }
        return results
    }

    private fun buildAdjacency(
        persons: List<PersonNode>,
        unions: List<UnionEdge>,
        includeSpouse: Boolean
    ): Map<String, List<GraphStep>> {
        val adj = mutableMapOf<String, MutableList<GraphStep>>()
        fun addEdge(from: String, type: StepType, to: String) {
            if (from.isBlank() || to.isBlank() || from == to) return
            val list = adj.getOrPut(from) { mutableListOf() }
            if (list.none { it.toId == to && it.type == type }) {
                list.add(GraphStep(type, to))
            }
        }

        val validIds = persons.map { it.id }.toSet()

        for (u in unions) {
            val a = u.partnerAId.takeIf { it in validIds }.orEmpty()
            val b = u.partnerBId.takeIf { it in validIds }.orEmpty()
            if (includeSpouse && a.isNotBlank() && b.isNotBlank()) {
                addEdge(a, StepType.SPOUSE, b)
                addEdge(b, StepType.SPOUSE, a)
            }
            val validChildren = u.childIds.filter { it in validIds }
            for (c in validChildren) {
                if (a.isNotBlank()) {
                    addEdge(a, StepType.CHILD, c)
                    addEdge(c, StepType.PARENT, a)
                }
                if (b.isNotBlank()) {
                    addEdge(b, StepType.CHILD, c)
                    addEdge(c, StepType.PARENT, b)
                }
            }
            for (i in validChildren.indices) {
                for (j in i + 1 until validChildren.size) {
                    addEdge(validChildren[i], StepType.SIBLING, validChildren[j])
                    addEdge(validChildren[j], StepType.SIBLING, validChildren[i])
                }
            }
        }
        return adj
    }

    private fun isOlderThan(a: PersonNode?, b: PersonNode?): Boolean {
        val ya = a?.birthYear ?: 0L
        val yb = b?.birthYear ?: 0L
        if (ya <= 0L || yb <= 0L) return true
        return ya < yb
    }

    private fun resolvePathToTerm(
        me: PersonNode,
        target: PersonNode,
        path: List<GraphStep>,
        personById: Map<String, PersonNode>,
        pack: KinshipPack
    ): ResolvedTerm {
        val hops = path.size
        val targetGender = Gender.fromRaw(target.gender)
        val steps = path.map { it.type }
        val nodeIds = listOf(me.id) + path.map { it.toId }
        var isGeneric = false

        val (regional, english) = when (steps) {
            // 1 HOP
            listOf(StepType.PARENT) -> when (targetGender) {
                Gender.MALE -> term(pack, "Appa", "Nanna", "Appa", "Papa", "Father") to "Father"
                Gender.FEMALE -> term(pack, "Amma", "Amma", "Amma", "Maa", "Mother") to "Mother"
                Gender.OTHER -> "Parent" to "Parent"
            }

            listOf(StepType.CHILD) -> when (targetGender) {
                Gender.MALE -> term(pack, "Maga", "Koduku", "Magan", "Beta", "Son") to "Son"
                Gender.FEMALE -> term(pack, "Magalu", "Koothuru", "Magal", "Beti", "Daughter") to "Daughter"
                Gender.OTHER -> "Child" to "Child"
            }

            listOf(StepType.SPOUSE) -> when (targetGender) {
                Gender.MALE -> term(pack, "Ganda", "Bhartha", "Kanavan", "Pati", "Husband") to "Husband"
                Gender.FEMALE -> term(pack, "Hendathi", "Bharya", "Manaivi", "Patni", "Wife") to "Wife"
                Gender.OTHER -> "Partner" to "Partner"
            }

            listOf(StepType.SIBLING) -> {
                val elder = isOlderThan(target, me)
                when {
                    targetGender == Gender.MALE && elder ->
                        term(pack, "Anna", "Annayya", "Anna", "Bhaiya", "Elder Brother") to "Elder Brother"
                    targetGender == Gender.MALE && !elder ->
                        term(pack, "Thamma", "Thammudu", "Thambi", "Chhota Bhai", "Younger Brother") to "Younger Brother"
                    targetGender == Gender.FEMALE && elder ->
                        term(pack, "Akka", "Akka", "Akka", "Didi", "Elder Sister") to "Elder Sister"
                    targetGender == Gender.FEMALE && !elder ->
                        term(pack, "Thangi", "Chelli", "Thangai", "Chhoti Behen", "Younger Sister") to "Younger Sister"
                    else -> "Sibling" to "Sibling"
                }
            }

            // 2 HOPS: Grandparents
            listOf(StepType.PARENT, StepType.PARENT) -> {
                val parent = personById[path[0].toId]
                val paternal = Gender.fromRaw(parent?.gender) == Gender.MALE
                when {
                    targetGender == Gender.MALE && paternal ->
                        term(pack, "Ajja", "Thatha", "Thatha", "Dada", "Paternal Grandfather") to "Paternal Grandfather"
                    targetGender == Gender.MALE && !paternal ->
                        term(pack, "Ajja", "Thatha", "Thatha", "Nana", "Maternal Grandfather") to "Maternal Grandfather"
                    targetGender == Gender.FEMALE && paternal ->
                        term(pack, "Ajji", "Nayanamma", "Paati", "Dadi", "Paternal Grandmother") to "Paternal Grandmother"
                    targetGender == Gender.FEMALE && !paternal ->
                        term(pack, "Ajji", "Ammamma", "Paati", "Nani", "Maternal Grandmother") to "Maternal Grandmother"
                    else -> "Grandparent" to "Grandparent"
                }
            }

            // 2 HOPS: Uncles & Aunts (Parent -> Sibling)
            listOf(StepType.PARENT, StepType.SIBLING) -> {
                val parent = personById[path[0].toId]
                val paternal = Gender.fromRaw(parent?.gender) == Gender.MALE
                val elderThanParent = isOlderThan(target, parent)
                when {
                    paternal && targetGender == Gender.MALE && elderThanParent ->
                        term(pack, "Doddappa", "Peddananna", "Periyappa", "Tauji", "Father's Elder Brother") to "Father's Elder Brother"
                    paternal && targetGender == Gender.MALE && !elderThanParent ->
                        term(pack, "Chikkappa", "Babai", "Chithappa", "Chacha", "Father's Younger Brother") to "Father's Younger Brother"
                    paternal && targetGender == Gender.FEMALE ->
                        term(pack, "Atte", "Attayya", "Athai", "Bua", "Father's Sister") to "Father's Sister"
                    !paternal && targetGender == Gender.MALE ->
                        term(pack, "Mama", "Mamayya", "Mama", "Mama", "Mother's Brother") to "Mother's Brother"
                    !paternal && targetGender == Gender.FEMALE && elderThanParent ->
                        term(pack, "Doddamma", "Peddamma", "Periyamma", "Mausi", "Mother's Elder Sister") to "Mother's Elder Sister"
                    !paternal && targetGender == Gender.FEMALE && !elderThanParent ->
                        term(pack, "Chikkamma", "Pinni", "Chithi", "Mausi", "Mother's Younger Sister") to "Mother's Younger Sister"
                    else -> "Aunt / Uncle" to "Aunt / Uncle"
                }
            }

            // 2 HOPS: Grandchildren
            listOf(StepType.CHILD, StepType.CHILD) -> when (targetGender) {
                Gender.MALE -> term(pack, "Mommaga", "Manavadu", "Peran", "Pota", "Grandson") to "Grandson"
                Gender.FEMALE -> term(pack, "Mommagalu", "Manavaralu", "Pethi", "Poti", "Granddaughter") to "Granddaughter"
                Gender.OTHER -> "Grandchild" to "Grandchild"
            }

            // 2 HOPS: Nephew / Niece
            listOf(StepType.SIBLING, StepType.CHILD) -> when (targetGender) {
                Gender.MALE -> term(pack, "Aliya", "Menalludu", "Marumagan", "Bhatija", "Nephew") to "Nephew"
                Gender.FEMALE -> term(pack, "Sose", "Menakodalu", "Marumagal", "Bhatiji", "Niece") to "Niece"
                Gender.OTHER -> "Nibling" to "Nephew / Niece"
            }

            // 2 HOPS: Parents-in-law
            listOf(StepType.SPOUSE, StepType.PARENT) -> when (targetGender) {
                Gender.MALE -> term(pack, "Mava", "Mamayya", "Mamanar", "Sasur", "Father-in-law") to "Father-in-law"
                Gender.FEMALE -> term(pack, "Atte", "Attayya", "Mamiyar", "Saas", "Mother-in-law") to "Mother-in-law"
                Gender.OTHER -> "Parent-in-law" to "Parent-in-law"
            }

            // 2 HOPS: Sibling-in-law (age-aware Attige vs Nadini / Bhava vs Maiduna)
            listOf(StepType.SIBLING, StepType.SPOUSE),
            listOf(StepType.SPOUSE, StepType.SIBLING) -> {
                val elder = isOlderThan(target, me)
                when {
                    targetGender == Gender.MALE && elder ->
                        term(pack, "Bhava", "Bava", "Machan", "Jija", "Brother-in-law") to "Brother-in-law"
                    targetGender == Gender.MALE && !elder ->
                        term(pack, "Bhava", "Bava", "Machan", "Sala", "Brother-in-law") to "Brother-in-law"
                    targetGender == Gender.FEMALE && elder ->
                        term(pack, "Attige", "Vadina", "Anni", "Bhabhi", "Sister-in-law") to "Sister-in-law"
                    targetGender == Gender.FEMALE && !elder ->
                        term(pack, "Nadini", "Maradalu", "Maithuni", "Sali", "Sister-in-law") to "Sister-in-law"
                    else -> "Sibling-in-law" to "Sibling-in-law"
                }
            }

            // 2 HOPS: Child-in-law
            listOf(StepType.CHILD, StepType.SPOUSE) -> when (targetGender) {
                Gender.MALE -> term(pack, "Aliya", "Alludu", "Marumagan", "Damad", "Son-in-law") to "Son-in-law"
                Gender.FEMALE -> term(pack, "Sose", "Kodalu", "Marumagal", "Bahu", "Daughter-in-law") to "Daughter-in-law"
                Gender.OTHER -> "Child-in-law" to "Child-in-law"
            }

            // 3 HOPS: Cousins (distinguish parallel vs cross-cousin nuances gracefully)
            listOf(StepType.PARENT, StepType.SIBLING, StepType.CHILD) -> {
                val elder = isOlderThan(target, me)
                when {
                    targetGender == Gender.MALE && elder ->
                        term(pack, "Anna (Cousin)", "Annayya (Cousin)", "Anna (Cousin)", "Bhaiya (Cousin)", "Elder Cousin") to "Elder Cousin"
                    targetGender == Gender.MALE && !elder ->
                        term(pack, "Thamma (Cousin)", "Thammudu (Cousin)", "Thambi (Cousin)", "Chhota Bhai (Cousin)", "Younger Cousin") to "Younger Cousin"
                    targetGender == Gender.FEMALE && elder ->
                        term(pack, "Akka (Cousin)", "Akka (Cousin)", "Akka (Cousin)", "Didi (Cousin)", "Elder Cousin") to "Elder Cousin"
                    else ->
                        term(pack, "Thangi (Cousin)", "Chelli (Cousin)", "Thangai (Cousin)", "Behen (Cousin)", "Younger Cousin") to "Younger Cousin"
                }
            }

            // 3 HOPS: Uncle / Aunt Spouses
            listOf(StepType.PARENT, StepType.SIBLING, StepType.SPOUSE) -> {
                val parent = personById[path[0].toId]
                val uncleOrAunt = personById[path[1].toId]
                val paternal = Gender.fromRaw(parent?.gender) == Gender.MALE
                val elderThanParent = isOlderThan(uncleOrAunt, parent)
                when {
                    paternal && targetGender == Gender.FEMALE && elderThanParent ->
                        term(pack, "Doddamma", "Peddamma", "Periyamma", "Taiji", "Aunt (Uncle's Wife)") to "Aunt (Uncle's Wife)"
                    paternal && targetGender == Gender.FEMALE && !elderThanParent ->
                        term(pack, "Chikkamma", "Pinni", "Chithi", "Chachi", "Aunt (Uncle's Wife)") to "Aunt (Uncle's Wife)"
                    !paternal && targetGender == Gender.FEMALE ->
                        term(pack, "Atte", "Attayya", "Athai", "Mami", "Maternal Aunt") to "Maternal Aunt"
                    targetGender == Gender.MALE ->
                        term(pack, "Mama", "Mamayya", "Mama", "Fufa / Mausa", "Uncle (Aunt's Husband)") to "Uncle (Aunt's Husband)"
                    else -> "Aunt / Uncle" to "Aunt / Uncle"
                }
            }

            // 3 HOPS: Great-Grandparents
            listOf(StepType.PARENT, StepType.PARENT, StepType.PARENT) -> when (targetGender) {
                Gender.MALE -> term(pack, "Muttajja", "Muthatha", "Kollu Thatha", "Pardada", "Great-Grandfather") to "Great-Grandfather"
                Gender.FEMALE -> term(pack, "Muttajji", "Muthavva", "Kollu Paati", "Pardadi", "Great-Grandmother") to "Great-Grandmother"
                Gender.OTHER -> "Great-Grandparent" to "Great-Grandparent"
            }

            // 3 HOPS: Great-Grandchildren
            listOf(StepType.CHILD, StepType.CHILD, StepType.CHILD) -> when (targetGender) {
                Gender.MALE -> term(pack, "Marimommaga", "Muni Manavadu", "Kollu Peran", "Parpota", "Great-Grandson") to "Great-Grandson"
                Gender.FEMALE -> term(pack, "Marimommagalu", "Muni Manavaralu", "Kollu Pethi", "Parpoti", "Great-Granddaughter") to "Great-Granddaughter"
                Gender.OTHER -> "Great-Grandchild" to "Great-Grandchild"
            }

            // 3 HOPS: Spouse's Aunt / Uncle or Nephew / Niece
            listOf(StepType.SPOUSE, StepType.SIBLING, StepType.CHILD),
            listOf(StepType.SIBLING, StepType.SPOUSE, StepType.CHILD) -> when (targetGender) {
                Gender.MALE -> term(pack, "Aliya", "Menalludu", "Marumagan", "Bhanja", "Nephew") to "Nephew"
                Gender.FEMALE -> term(pack, "Sose", "Menakodalu", "Marumagal", "Bhanji", "Niece") to "Niece"
                Gender.OTHER -> "Nibling" to "Nephew / Niece"
            }

            // 4 HOPS: Cousin's Spouse or Cousin's Child
            listOf(StepType.PARENT, StepType.SIBLING, StepType.CHILD, StepType.SPOUSE) -> when (targetGender) {
                Gender.MALE -> term(pack, "Bhava", "Bava", "Machan", "Jija", "Cousin-in-law") to "Cousin-in-law"
                Gender.FEMALE -> term(pack, "Attige", "Vadina", "Anni", "Bhabhi", "Cousin-in-law") to "Cousin-in-law"
                Gender.OTHER -> "Cousin-in-law" to "Cousin-in-law"
            }

            else -> {
                isGeneric = true
                val generic = when {
                    hops <= 2 -> "Close Relative"
                    hops == 3 -> "Extended Kin (3 hops)"
                    else -> "Extended Kin ($hops hops)"
                }
                generic to generic
            }
        }

        return ResolvedTerm(
            regional = regional,
            english = english,
            hops = hops,
            pathNodeIds = nodeIds,
            steps = steps,
            isGenericFallback = isGeneric
        )
    }

    private fun term(
        pack: KinshipPack,
        kannada: String,
        telugu: String,
        tamil: String,
        hindi: String,
        english: String
    ): String = when (pack) {
        KinshipPack.KANNADA -> kannada
        KinshipPack.TELUGU -> telugu
        KinshipPack.TAMIL -> tamil
        KinshipPack.HINDI -> hindi
        KinshipPack.ENGLISH -> english
    }
}
