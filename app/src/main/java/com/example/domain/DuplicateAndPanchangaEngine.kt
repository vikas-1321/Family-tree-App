package com.example.domain

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object DuplicateAndPanchangaEngine {

    private val lunarMasas = listOf(
        "Chaitra", "Vaishakha", "Jyeshtha", "Ashadha",
        "Shravana", "Bhadrapada", "Ashwina", "Kartika",
        "Margashirsha", "Pausha", "Magha", "Phalguna"
    )

    private val tithiNames = listOf(
        "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami",
        "Shashthi", "Saptami", "Ashtami", "Navami", "Dashami",
        "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi", "Purnima",
        "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami",
        "Shashthi", "Saptami", "Ashtami", "Navami", "Dashami",
        "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi", "Amavasya"
    )

    /**
     * Pre-creation fuzzy duplicate detector using trigram Jaccard + Levenshtein similarity
     * plus birth-year proximity (mirrors PostgreSQL pg_trgm check).
     */
    fun findDuplicateCandidates(
        candidateName: String,
        candidateBirthYear: Long,
        existingPersons: List<PersonNode>
    ): List<DuplicateCandidate> {
        val cleanInput = normalize(candidateName)
        if (cleanInput.length < 3) return emptyList()

        return existingPersons.mapNotNull { person ->
            val targetName = normalize(person.fullName)
            val targetNick = normalize(person.nickname)
            val nameScore = max(
                combinedSimilarity(cleanInput, targetName),
                if (targetNick.length >= 2) combinedSimilarity(cleanInput, targetNick) * 0.9f else 0f
            )
            val yearClose = candidateBirthYear > 0L && person.birthYear > 0L &&
                abs(candidateBirthYear - person.birthYear) <= 3L
            val boosted = if (yearClose) min(1f, nameScore + 0.14f) else nameScore

            if (boosted >= 0.56f) {
                val reason = when {
                    boosted >= 0.88f && yearClose -> "Very close name & birth year match"
                    boosted >= 0.85f -> "Very close name match"
                    yearClose -> "Similar name & birth year (${person.birthYear})"
                    else -> "Similar name in tree"
                }
                DuplicateCandidate(person, boosted, reason)
            } else {
                null
            }
        }.sortedByDescending { it.similarityScore }.take(3)
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.US).replace(Regex("[^a-z0-9 ]"), "").trim()

    private fun combinedSimilarity(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        val trigram = trigramJaccard(a, b)
        val lev = levenshteinSimilarity(a, b)
        return (trigram * 0.55f + lev * 0.45f)
    }

    private fun trigrams(s: String): Set<String> {
        val padded = "  $s "
        val set = HashSet<String>()
        for (i in 0..(padded.length - 3)) {
            set.add(padded.substring(i, i + 3))
        }
        return set
    }

    private fun trigramJaccard(a: String, b: String): Float {
        val ta = trigrams(a)
        val tb = trigrams(b)
        val union = (ta + tb).size
        if (union == 0) return 0f
        return ta.intersect(tb).size.toFloat() / union.toFloat()
    }

    private fun levenshteinSimilarity(a: String, b: String): Float {
        val m = a.length
        val n = b.length
        val dp = IntArray(n + 1) { it }
        for (i in 1..m) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..n) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return 1f - (dp[n].toFloat() / max(m, n).toFloat())
    }

    /**
     * Computes an approximate Hindu Panchanga Lunar Masa + Paksha + Tithi label from YYYY-MM-DD.
     */
    fun computePanchangaTithi(isoDate: String): String {
        val parts = isoDate.split("-")
        if (parts.size != 3) return ""
        val year = parts[0].toIntOrNull() ?: return ""
        val month = parts[1].toIntOrNull() ?: return ""
        val day = parts[2].toIntOrNull() ?: return ""
        if (month !in 1..12 || day !in 1..31) return ""

        val cal = Calendar.getInstance().apply {
            set(year, month - 1, day, 12, 0, 0)
        }
        // Synodic lunar reference epoch: Jan 6, 2000 18:14 UTC (New Moon)
        val refMillis = 947182440000L
        val synodicMonthDays = 29.530588853
        val diffDays = (cal.timeInMillis - refMillis) / 86400000.0
        var phaseDays = diffDays % synodicMonthDays
        if (phaseDays < 0) phaseDays += synodicMonthDays

        val tithiIndex = ((phaseDays / synodicMonthDays) * 30.0).toInt().coerceIn(0, 29)
        val paksha = if (tithiIndex < 15) "Shukla" else "Krishna"
        val tithi = tithiNames[tithiIndex]
        val masaIndex = (month + 8) % 12
        return "${lunarMasas[masaIndex]} $paksha $tithi"
    }

    /**
     * Generates Smart Milestone Reminders (Birthdays, Anniversaries, Memorial Tithis, and "On This Day").
     */
    fun computeMilestones(
        persons: List<PersonNode>,
        unions: List<UnionEdge>,
        memories: List<FamilyMemory>,
        nowCal: Calendar = Calendar.getInstance()
    ): List<MilestoneItem> {
        val todayMonth = nowCal.get(Calendar.MONTH) + 1
        val todayDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val todayYear = nowCal.get(Calendar.YEAR)
        val personById = persons.associateBy { it.id }

        val items = mutableListOf<MilestoneItem>()

        // 1. Birthdays & Memorial Tithis
        for (p in persons) {
            if (!p.deceased && p.birthDateIso.isNotBlank()) {
                val (m, d, y) = parseIso(p.birthDateIso)
                if (m > 0 && d > 0) {
                    val daysAway = daysUntil(todayMonth, todayDay, m, d)
                    if (daysAway <= 45) {
                        val age = if (y > 0) todayYear - y else 0
                        val sub = when {
                            daysAway == 0 && age > 0 -> "Turns $age today!"
                            daysAway == 0 -> "Birthday today!"
                            age > 0 -> "Turns $age in $daysAway d"
                            else -> "In $daysAway days"
                        }
                        items.add(
                            MilestoneItem(
                                id = "bday_${p.id}_$todayYear",
                                kind = MilestoneKind.BIRTHDAY,
                                title = "${p.fullName}'s Birthday",
                                subtitle = sub,
                                calendarTag = formatMonthDay(m, d),
                                daysAway = daysAway,
                                personId = p.id
                            )
                        )
                    }
                }
            }
            if (p.deceased && (p.deathDateIso.isNotBlank() || p.lunarTithi.isNotBlank())) {
                val (m, d, _) = parseIso(p.deathDateIso)
                val daysAway = if (m > 0 && d > 0) daysUntil(todayMonth, todayDay, m, d) else 7
                if (daysAway <= 45) {
                    val tithi = p.lunarTithi.ifBlank { computePanchangaTithi(p.deathDateIso) }
                    items.add(
                        MilestoneItem(
                            id = "tithi_${p.id}_$todayYear",
                            kind = MilestoneKind.MEMORIAL_TITHI,
                            title = "In Memory: ${p.fullName}",
                            subtitle = if (daysAway == 0) "Memorial today" else "In $daysAway days",
                            calendarTag = tithi.ifBlank { formatMonthDay(m, d) },
                            daysAway = daysAway,
                            personId = p.id
                        )
                    )
                }
            }
        }

        // 2. Wedding / Union Anniversaries
        for (u in unions) {
            if (u.anniversaryIso.isBlank()) continue
            val (m, d, y) = parseIso(u.anniversaryIso)
            if (m <= 0 || d <= 0) continue
            val daysAway = daysUntil(todayMonth, todayDay, m, d)
            if (daysAway <= 45) {
                val pA = personById[u.partnerAId]?.fullName?.substringBefore(" ") ?: "Partner"
                val pB = personById[u.partnerBId]?.fullName?.substringBefore(" ") ?: "Partner"
                val years = if (y > 0) todayYear - y else 0
                items.add(
                    MilestoneItem(
                        id = "anniv_${u.id}_$todayYear",
                        kind = MilestoneKind.ANNIVERSARY,
                        title = "$pA & $pB Anniversary",
                        subtitle = if (years > 0) "$years years together" else "Anniversary",
                        calendarTag = formatMonthDay(m, d),
                        daysAway = daysAway,
                        personId = u.partnerAId
                    )
                )
            }
        }

        // 3. "On This Day" Memory Cards
        for (mem in memories) {
            val (m, d, y) = parseIso(mem.eventDateIso)
            if (m > 0 && d > 0) {
                val daysAway = daysUntil(todayMonth, todayDay, m, d)
                if (daysAway <= 10 || (m == todayMonth && abs(d - todayDay) <= 7)) {
                    val yearsAgo = if (y in 1900 until todayYear) "${todayYear - y} yrs ago" else "Family Memory"
                    items.add(
                        MilestoneItem(
                            id = "otd_${mem.id}",
                            kind = MilestoneKind.ON_THIS_DAY,
                            title = mem.title,
                            subtitle = "On This Day · $yearsAgo",
                            calendarTag = mem.lunarTithi.ifBlank { formatMonthDay(m, d) },
                            daysAway = daysAway,
                            memoryId = mem.id
                        )
                    )
                }
            }
        }

        return items.sortedBy { it.daysAway }
    }

    private fun parseIso(iso: String): Triple<Int, Int, Int> {
        val parts = iso.split("-")
        if (parts.size != 3) return Triple(0, 0, 0)
        val y = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
        val d = parts[2].toIntOrNull() ?: 0
        return Triple(m, d, y)
    }

    private fun daysUntil(currM: Int, currD: Int, targetM: Int, targetD: Int): Int {
        val currDayOfYear = (currM - 1) * 30 + currD
        val targetDayOfYear = (targetM - 1) * 30 + targetD
        val diff = targetDayOfYear - currDayOfYear
        return if (diff >= 0) diff else diff + 365
    }

    private fun formatMonthDay(m: Int, d: Int): String {
        val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val label = months.getOrNull(m - 1) ?: return ""
        return "$label $d"
    }
}
