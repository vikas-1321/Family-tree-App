package com.example.data

import android.content.Context
import android.util.Log
import com.example.domain.AuditLog
import com.example.domain.CityCatalog
import com.example.domain.ClaimRequest
import com.example.domain.FamilyMemory
import com.example.domain.FamilyTree
import com.example.domain.Gender
import com.example.domain.KinshipPack
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.SharingCircle
import com.example.domain.UnionEdge
import com.example.domain.UnionType
import com.example.domain.UserSettings
import com.example.domain.VoiceStory
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LocalKinRootSnapshot(
    val dataPatchVersion: Int = CURRENT_DATA_PATCH_VERSION,
    val lastModifiedMillis: Long = System.currentTimeMillis(),
    val settings: UserSettings?,
    val trees: List<FamilyTree>,
    val persons: List<PersonNode>,
    val unions: List<UnionEdge>,
    val memories: List<FamilyMemory>,
    val stories: List<VoiceStory>,
    val circles: List<SharingCircle>,
    val claims: List<ClaimRequest>,
    val audits: List<AuditLog>
) {
    companion object {
        const val CURRENT_DATA_PATCH_VERSION = 2
    }
}

/**
 * Atomic JSON disk store for durable on-device persistence in Local Mode
 * and seamless migration to Cloud Firestore on Google Sign-In.
 */
class LocalKinRootDiskStore(private val storageFile: File) {

    constructor(context: Context) : this(
        File(context.applicationContext.filesDir, DEFAULT_FILE_NAME)
    )

    private val ioLock = Any()

    fun hasSavedSnapshot(): Boolean = synchronized(ioLock) {
        storageFile.exists() && storageFile.length() > 0L
    }

    fun save(snapshot: LocalKinRootSnapshot): Boolean = synchronized(ioLock) {
        return try {
            storageFile.parentFile?.mkdirs()
            val payload = encodeSnapshot(snapshot).toString()
            val tmpFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
            tmpFile.writeText(payload, Charsets.UTF_8)
            if (!tmpFile.renameTo(storageFile)) {
                storageFile.writeText(payload, Charsets.UTF_8)
                tmpFile.delete()
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist local snapshot to ${storageFile.absolutePath}", e)
            false
        }
    }

    fun load(): LocalKinRootSnapshot? = synchronized(ioLock) {
        if (!storageFile.exists() || storageFile.length() == 0L) return null
        return try {
            val raw = storageFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            decodeSnapshot(JSONObject(raw))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read local snapshot from ${storageFile.absolutePath}", e)
            null
        }
    }

    private fun maternalLinksFile(): File =
        File(storageFile.parentFile, "${storageFile.nameWithoutExtension}_maternal_links.json")

    fun loadMaternalLinks(): Map<String, String> = synchronized(ioLock) {
        val file = maternalLinksFile()
        if (!file.exists() || file.length() == 0L) return emptyMap()
        return try {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k, "")
                    if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read maternal tree links", e)
            emptyMap()
        }
    }

    fun saveMaternalLink(sourceKey: String, targetTreeId: String): Boolean = synchronized(ioLock) {
        return try {
            val current = loadMaternalLinks().toMutableMap()
            current[sourceKey] = targetTreeId
            val obj = JSONObject()
            current.forEach { (k, v) -> obj.put(k, v) }
            val file = maternalLinksFile()
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(obj.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(obj.toString(), Charsets.UTF_8)
                tmp.delete()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save maternal tree link", e)
            false
        }
    }

    /**
     * Non-destructively applies the Devanath / Chidananda-Kavitha-Vikas-Ullas correction
     * to snapshots created before patch v2 while preserving all user edits.
     */
    fun applyHeritagePatchIfNeeded(
        snapshot: LocalKinRootSnapshot,
        localUserId: String
    ): Pair<LocalKinRootSnapshot, Boolean> {
        if (snapshot.dataPatchVersion >= LocalKinRootSnapshot.CURRENT_DATA_PATCH_VERSION) {
            return snapshot to false
        }

        val nowTs = Timestamp.now()
        val heritageTree = snapshot.trees.firstOrNull { it.id == NarasannaFamilyTreeBuilder.DEFAULT_TREE_ID }
            ?: return snapshot.copy(dataPatchVersion = LocalKinRootSnapshot.CURRENT_DATA_PATCH_VERSION) to true

        val memberUids = heritageTree.memberUids.ifEmpty { listOf(localUserId) }
        val updatedPersons = snapshot.persons.toMutableList()
        val updatedUnions = snapshot.unions.toMutableList()

        // 1. Remove incorrect Kavitha attached to Devanath and convert u_devanath_kavitha -> u_devanath
        val oldWrongUnionIdx = updatedUnions.indexOfFirst {
            it.treeId == heritageTree.id && it.id == "u_devanath_kavitha"
        }
        if (oldWrongUnionIdx >= 0) {
            val oldU = updatedUnions[oldWrongUnionIdx]
            updatedUnions[oldWrongUnionIdx] = oldU.copy(
                id = "u_devanath",
                partnerAId = "p_devanath",
                partnerBId = "",
                updatedAt = nowTs
            )
            updatedPersons.removeAll { it.treeId == heritageTree.id && it.id == "p_kavitha" }
        }

        // Update Devanath & Priyanka bios if still holding old placeholder text
        for (i in updatedPersons.indices) {
            val p = updatedPersons[i]
            if (p.treeId != heritageTree.id) continue
            if (p.id == "p_devanath" && p.bio.isBlank()) {
                updatedPersons[i] = p.copy(
                    bio = "Son of Ajjappa & Gangamma (spouse name not known).",
                    updatedAt = nowTs
                )
            } else if (p.id == "p_priyanka" && p.bio.contains("Devanath & Kavitha", ignoreCase = true)) {
                updatedPersons[i] = p.copy(
                    bio = "Eldest daughter of Devanath.",
                    updatedAt = nowTs
                )
            }
        }

        // 2. Add Kavitha as Chidananda's wife + children Vikas and Ullas if missing
        val hasChidananda = updatedPersons.any {
            it.treeId == heritageTree.id && it.id == NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID
        }
        if (hasChidananda) {
            val (lat, lng) = CityCatalog.resolveCoordinates("Tumakuru")
            fun ensurePerson(id: String, name: String, gender: Gender, genHint: Long, bio: String, color: String) {
                if (updatedPersons.none { it.treeId == heritageTree.id && it.id == id }) {
                    updatedPersons.add(
                        PersonNode(
                            id = id,
                            treeId = heritageTree.id,
                            memberUids = memberUids,
                            fullName = name,
                            gender = gender.name,
                            city = "Tumakuru",
                            cityLat = lat,
                            cityLng = lng,
                            bio = bio,
                            avatarColorHex = color,
                            privacyMode = PrivacyMode.TWO_HOPS.name,
                            createdByUid = localUserId,
                            caretakerUid = localUserId,
                            inviteCode = "NAR-${(10000 + updatedPersons.size)}",
                            generationHint = genHint,
                            rowVersion = 1L,
                            createdAt = nowTs,
                            updatedAt = nowTs
                        )
                    )
                }
            }

            ensurePerson(
                id = "p_kavitha_chidananda",
                name = "Kavitha",
                gender = Gender.FEMALE,
                genHint = 4L,
                bio = "Wife of Chidananda.",
                color = "#BA7BCC"
            )
            ensurePerson(
                id = "p_vikas",
                name = "Vikas",
                gender = Gender.MALE,
                genHint = 5L,
                bio = "Son of Chidananda & Kavitha.",
                color = "#31A961"
            )
            ensurePerson(
                id = "p_ullas",
                name = "Ullas",
                gender = Gender.MALE,
                genHint = 5L,
                bio = "Son of Chidananda & Kavitha.",
                color = "#5E2B8C"
            )

            val existingUnionIdx = updatedUnions.indexOfFirst {
                it.treeId == heritageTree.id &&
                    (it.id == "u_chidananda_kavitha" ||
                        (it.partnerAId == NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID && it.partnerBId == "p_kavitha_chidananda"))
            }
            if (existingUnionIdx < 0) {
                updatedUnions.add(
                    UnionEdge(
                        id = "u_chidananda_kavitha",
                        treeId = heritageTree.id,
                        memberUids = memberUids,
                        partnerAId = NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID,
                        partnerBId = "p_kavitha_chidananda",
                        childIds = listOf("p_vikas", "p_ullas"),
                        unionType = UnionType.MARRIED.name,
                        createdByUid = localUserId,
                        createdAt = nowTs,
                        updatedAt = nowTs
                    )
                )
            } else {
                val u = updatedUnions[existingUnionIdx]
                updatedUnions[existingUnionIdx] = u.copy(
                    childIds = (u.childIds + listOf("p_vikas", "p_ullas")).distinct(),
                    updatedAt = nowTs
                )
            }
        }

        val patched = snapshot.copy(
            dataPatchVersion = LocalKinRootSnapshot.CURRENT_DATA_PATCH_VERSION,
            lastModifiedMillis = System.currentTimeMillis(),
            persons = updatedPersons,
            unions = updatedUnions
        )
        return patched to true
    }

    private fun encodeSnapshot(s: LocalKinRootSnapshot): JSONObject = JSONObject().apply {
        put("dataPatchVersion", s.dataPatchVersion)
        put("lastModifiedMillis", s.lastModifiedMillis)
        s.settings?.let { put("settings", encodeSettings(it)) }
        put("trees", JSONArray().apply { s.trees.forEach { put(encodeTree(it)) } })
        put("persons", JSONArray().apply { s.persons.forEach { put(encodePerson(it)) } })
        put("unions", JSONArray().apply { s.unions.forEach { put(encodeUnion(it)) } })
        put("memories", JSONArray().apply { s.memories.forEach { put(encodeMemory(it)) } })
        put("stories", JSONArray().apply { s.stories.forEach { put(encodeStory(it)) } })
        put("circles", JSONArray().apply { s.circles.forEach { put(encodeCircle(it)) } })
        put("claims", JSONArray().apply { s.claims.forEach { put(encodeClaim(it)) } })
        put("audits", JSONArray().apply { s.audits.forEach { put(encodeAudit(it)) } })
    }

    private fun decodeSnapshot(obj: JSONObject): LocalKinRootSnapshot {
        val settingsObj = obj.optJSONObject("settings")
        return LocalKinRootSnapshot(
            dataPatchVersion = obj.optInt("dataPatchVersion", 1),
            lastModifiedMillis = obj.optLong("lastModifiedMillis", System.currentTimeMillis()),
            settings = settingsObj?.let { decodeSettings(it) },
            trees = decodeList(obj.optJSONArray("trees"), ::decodeTree),
            persons = decodeList(obj.optJSONArray("persons"), ::decodePerson),
            unions = decodeList(obj.optJSONArray("unions"), ::decodeUnion),
            memories = decodeList(obj.optJSONArray("memories"), ::decodeMemory),
            stories = decodeList(obj.optJSONArray("stories"), ::decodeStory),
            circles = decodeList(obj.optJSONArray("circles"), ::decodeCircle),
            claims = decodeList(obj.optJSONArray("claims"), ::decodeClaim),
            audits = decodeList(obj.optJSONArray("audits"), ::decodeAudit)
        )
    }

    private fun encodeTimestamp(ts: Timestamp?): Long = ts?.seconds ?: 0L
    private fun decodeTimestamp(seconds: Long): Timestamp? =
        if (seconds > 0L) Timestamp(seconds, 0) else null

    private fun encodeStringList(list: List<String>): JSONArray = JSONArray().apply {
        list.forEach { put(it) }
    }

    private fun decodeStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val result = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.optString(i, "")
            if (v.isNotEmpty()) result.add(v)
        }
        return result
    }

    private fun <T> decodeList(arr: JSONArray?, mapper: (JSONObject) -> T): List<T> {
        if (arr == null) return emptyList()
        val result = ArrayList<T>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { result.add(mapper(it)) }
        }
        return result
    }

    private fun encodeSettings(u: UserSettings) = JSONObject().apply {
        put("id", u.id)
        put("userId", u.userId)
        put("displayName", u.displayName)
        put("kinshipPack", u.kinshipPack)
        put("homeCity", u.homeCity)
        if (u.activeTreeId != null) put("activeTreeId", u.activeTreeId)
        put("createdAtSec", encodeTimestamp(u.createdAt))
        put("updatedAtSec", encodeTimestamp(u.updatedAt))
    }

    private fun decodeSettings(o: JSONObject) = UserSettings(
        id = o.optString("id", ""),
        userId = o.optString("userId", ""),
        displayName = o.optString("displayName", ""),
        kinshipPack = o.optString("kinshipPack", KinshipPack.KANNADA.name),
        homeCity = o.optString("homeCity", ""),
        activeTreeId = o.optString("activeTreeId", "").takeIf { it.isNotBlank() },
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodeTree(t: FamilyTree) = JSONObject().apply {
        put("id", t.id)
        put("ownerUid", t.ownerUid)
        put("familyName", t.familyName)
        put("treeCode", t.treeCode)
        put("kinshipPack", t.kinshipPack)
        put("memberUids", encodeStringList(t.memberUids))
        put("createdAtSec", encodeTimestamp(t.createdAt))
        put("updatedAtSec", encodeTimestamp(t.updatedAt))
    }

    private fun decodeTree(o: JSONObject) = FamilyTree(
        id = o.optString("id", ""),
        ownerUid = o.optString("ownerUid", ""),
        familyName = o.optString("familyName", ""),
        treeCode = o.optString("treeCode", ""),
        kinshipPack = o.optString("kinshipPack", KinshipPack.KANNADA.name),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodePerson(p: PersonNode) = JSONObject().apply {
        put("id", p.id)
        put("treeId", p.treeId)
        put("memberUids", encodeStringList(p.memberUids))
        put("fullName", p.fullName)
        put("nickname", p.nickname)
        put("gender", p.gender)
        put("birthYear", p.birthYear)
        put("birthDateIso", p.birthDateIso)
        put("deceased", p.deceased)
        put("deathDateIso", p.deathDateIso)
        put("lunarTithi", p.lunarTithi)
        put("city", p.city)
        put("cityLat", p.cityLat)
        put("cityLng", p.cityLng)
        put("bio", p.bio)
        put("avatarColorHex", p.avatarColorHex)
        if (p.avatarThumbBase64 != null) put("avatarThumbBase64", p.avatarThumbBase64)
        put("contactNote", p.contactNote)
        put("privacyMode", p.privacyMode)
        put("sharingCircleIds", encodeStringList(p.sharingCircleIds))
        put("createdByUid", p.createdByUid)
        put("caretakerUid", p.caretakerUid)
        put("claimedByUid", p.claimedByUid)
        put("previousCaretakerUid", p.previousCaretakerUid)
        put("claimedAtMillis", p.claimedAtMillis)
        put("inviteCode", p.inviteCode)
        put("generationHint", p.generationHint)
        put("rowVersion", p.rowVersion)
        put("createdAtSec", encodeTimestamp(p.createdAt))
        put("updatedAtSec", encodeTimestamp(p.updatedAt))
    }

    private fun decodePerson(o: JSONObject) = PersonNode(
        id = o.optString("id", ""),
        treeId = o.optString("treeId", ""),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        fullName = o.optString("fullName", ""),
        nickname = o.optString("nickname", ""),
        gender = o.optString("gender", Gender.OTHER.name),
        birthYear = o.optLong("birthYear", 0L),
        birthDateIso = o.optString("birthDateIso", ""),
        deceased = o.optBoolean("deceased", false),
        deathDateIso = o.optString("deathDateIso", ""),
        lunarTithi = o.optString("lunarTithi", ""),
        city = o.optString("city", ""),
        cityLat = o.optDouble("cityLat", 0.0),
        cityLng = o.optDouble("cityLng", 0.0),
        bio = o.optString("bio", ""),
        avatarColorHex = o.optString("avatarColorHex", "#3A1961"),
        avatarThumbBase64 = if (o.has("avatarThumbBase64") && !o.isNull("avatarThumbBase64")) {
            o.optString("avatarThumbBase64", "").takeIf { it.isNotEmpty() }
        } else null,
        contactNote = o.optString("contactNote", ""),
        privacyMode = o.optString("privacyMode", PrivacyMode.TWO_HOPS.name),
        sharingCircleIds = decodeStringList(o.optJSONArray("sharingCircleIds")),
        createdByUid = o.optString("createdByUid", ""),
        caretakerUid = o.optString("caretakerUid", ""),
        claimedByUid = o.optString("claimedByUid", ""),
        previousCaretakerUid = o.optString("previousCaretakerUid", ""),
        claimedAtMillis = o.optLong("claimedAtMillis", 0L),
        inviteCode = o.optString("inviteCode", ""),
        generationHint = o.optLong("generationHint", 0L),
        rowVersion = o.optLong("rowVersion", 1L),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodeUnion(u: UnionEdge) = JSONObject().apply {
        put("id", u.id)
        put("treeId", u.treeId)
        put("memberUids", encodeStringList(u.memberUids))
        put("partnerAId", u.partnerAId)
        put("partnerBId", u.partnerBId)
        put("childIds", encodeStringList(u.childIds))
        put("anniversaryIso", u.anniversaryIso)
        put("unionType", u.unionType)
        put("createdByUid", u.createdByUid)
        put("createdAtSec", encodeTimestamp(u.createdAt))
        put("updatedAtSec", encodeTimestamp(u.updatedAt))
    }

    private fun decodeUnion(o: JSONObject) = UnionEdge(
        id = o.optString("id", ""),
        treeId = o.optString("treeId", ""),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        partnerAId = o.optString("partnerAId", ""),
        partnerBId = o.optString("partnerBId", ""),
        childIds = decodeStringList(o.optJSONArray("childIds")),
        anniversaryIso = o.optString("anniversaryIso", ""),
        unionType = o.optString("unionType", UnionType.MARRIED.name),
        createdByUid = o.optString("createdByUid", ""),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodeMemory(m: FamilyMemory) = JSONObject().apply {
        put("id", m.id)
        put("treeId", m.treeId)
        put("memberUids", encodeStringList(m.memberUids))
        put("title", m.title)
        put("caption", m.caption)
        put("albumCategory", m.albumCategory)
        put("eventDateIso", m.eventDateIso)
        put("lunarTithi", m.lunarTithi)
        put("photoThumbBase64", m.photoThumbBase64)
        put("taggedPersonIds", encodeStringList(m.taggedPersonIds))
        put("sharingCircleId", m.sharingCircleId)
        put("createdByUid", m.createdByUid)
        put("createdByName", m.createdByName)
        put("createdAtSec", encodeTimestamp(m.createdAt))
        put("updatedAtSec", encodeTimestamp(m.updatedAt))
    }

    private fun decodeMemory(o: JSONObject) = FamilyMemory(
        id = o.optString("id", ""),
        treeId = o.optString("treeId", ""),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        title = o.optString("title", ""),
        caption = o.optString("caption", ""),
        albumCategory = o.optString("albumCategory", "EVERYDAY"),
        eventDateIso = o.optString("eventDateIso", ""),
        lunarTithi = o.optString("lunarTithi", ""),
        photoThumbBase64 = o.optString("photoThumbBase64", ""),
        taggedPersonIds = decodeStringList(o.optJSONArray("taggedPersonIds")),
        sharingCircleId = o.optString("sharingCircleId", ""),
        createdByUid = o.optString("createdByUid", ""),
        createdByName = o.optString("createdByName", ""),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodeStory(s: VoiceStory) = JSONObject().apply {
        put("id", s.id)
        put("treeId", s.treeId)
        put("memberUids", encodeStringList(s.memberUids))
        put("promptText", s.promptText)
        put("storyTitle", s.storyTitle)
        put("subjectPersonId", s.subjectPersonId)
        put("subjectPersonName", s.subjectPersonName)
        put("status", s.status)
        put("durationSec", s.durationSec)
        put("audioBase64", s.audioBase64)
        put("transcriptNote", s.transcriptNote)
        put("createdByUid", s.createdByUid)
        put("createdByName", s.createdByName)
        put("createdAtSec", encodeTimestamp(s.createdAt))
        put("updatedAtSec", encodeTimestamp(s.updatedAt))
    }

    private fun decodeStory(o: JSONObject) = VoiceStory(
        id = o.optString("id", ""),
        treeId = o.optString("treeId", ""),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        promptText = o.optString("promptText", ""),
        storyTitle = o.optString("storyTitle", ""),
        subjectPersonId = o.optString("subjectPersonId", ""),
        subjectPersonName = o.optString("subjectPersonName", ""),
        status = o.optString("status", "PROMPTED"),
        durationSec = o.optLong("durationSec", 0L),
        audioBase64 = o.optString("audioBase64", ""),
        transcriptNote = o.optString("transcriptNote", ""),
        createdByUid = o.optString("createdByUid", ""),
        createdByName = o.optString("createdByName", ""),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodeCircle(c: SharingCircle) = JSONObject().apply {
        put("id", c.id)
        put("treeId", c.treeId)
        put("memberUids", encodeStringList(c.memberUids))
        put("name", c.name)
        put("description", c.description)
        put("personIds", encodeStringList(c.personIds))
        put("createdByUid", c.createdByUid)
        put("createdAtSec", encodeTimestamp(c.createdAt))
        put("updatedAtSec", encodeTimestamp(c.updatedAt))
    }

    private fun decodeCircle(o: JSONObject) = SharingCircle(
        id = o.optString("id", ""),
        treeId = o.optString("treeId", ""),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        name = o.optString("name", ""),
        description = o.optString("description", ""),
        personIds = decodeStringList(o.optJSONArray("personIds")),
        createdByUid = o.optString("createdByUid", ""),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodeClaim(c: ClaimRequest) = JSONObject().apply {
        put("id", c.id)
        put("treeId", c.treeId)
        put("memberUids", encodeStringList(c.memberUids))
        put("personId", c.personId)
        put("personName", c.personName)
        put("requesterUid", c.requesterUid)
        put("requesterName", c.requesterName)
        put("caretakerUid", c.caretakerUid)
        put("message", c.message)
        put("status", c.status)
        put("createdAtSec", encodeTimestamp(c.createdAt))
        put("updatedAtSec", encodeTimestamp(c.updatedAt))
    }

    private fun decodeClaim(o: JSONObject) = ClaimRequest(
        id = o.optString("id", ""),
        treeId = o.optString("treeId", ""),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        personId = o.optString("personId", ""),
        personName = o.optString("personName", ""),
        requesterUid = o.optString("requesterUid", ""),
        requesterName = o.optString("requesterName", ""),
        caretakerUid = o.optString("caretakerUid", ""),
        message = o.optString("message", ""),
        status = o.optString("status", "PENDING"),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L)),
        updatedAt = decodeTimestamp(o.optLong("updatedAtSec", 0L))
    )

    private fun encodeAudit(a: AuditLog) = JSONObject().apply {
        put("id", a.id)
        put("treeId", a.treeId)
        put("memberUids", encodeStringList(a.memberUids))
        put("actorUid", a.actorUid)
        put("actorName", a.actorName)
        put("actionType", a.actionType)
        put("summary", a.summary)
        put("targetPersonId", a.targetPersonId)
        put("createdAtSec", encodeTimestamp(a.createdAt))
    }

    private fun decodeAudit(o: JSONObject) = AuditLog(
        id = o.optString("id", ""),
        treeId = o.optString("treeId", ""),
        memberUids = decodeStringList(o.optJSONArray("memberUids")),
        actorUid = o.optString("actorUid", ""),
        actorName = o.optString("actorName", ""),
        actionType = o.optString("actionType", "UPDATE_PERSON"),
        summary = o.optString("summary", ""),
        targetPersonId = o.optString("targetPersonId", ""),
        createdAt = decodeTimestamp(o.optLong("createdAtSec", 0L))
    )

    companion object {
        private const val TAG = "KinRootDiskStore"
        private const val DEFAULT_FILE_NAME = "kinroot_local_snapshot.json"
    }
}
