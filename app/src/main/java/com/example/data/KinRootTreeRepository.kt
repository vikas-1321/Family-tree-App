package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.AddRelativeRelation
import com.example.domain.AuditLog
import com.example.domain.CityCatalog
import com.example.domain.FamilyTree
import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.GraphValidationResult
import com.example.domain.KinshipPack
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.UnionEdge
import com.example.domain.UnionType
import com.example.domain.UserSettings
import com.example.domain.VersionConflict
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.random.Random

sealed interface SavePersonResult {
    data object Saved : SavePersonResult
    data class Conflict(val conflict: VersionConflict) : SavePersonResult
    data class Failed(val error: Throwable) : SavePersonResult
}

class KinRootTreeRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun currentActorName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }?.take(80) ?: "Family Member"

    // --- USER SETTINGS & PRIVATE PII ---

    fun observeUserSettings(userId: String): Flow<UserSettings?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserSettings(displayName: String, email: String?): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Family Member" }.take(80)
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "kinshipPack" to KinshipPack.KANNADA.name,
                        "homeCity" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            if (!email.isNullOrBlank()) {
                val piiRef = docRef.collection("private").document("contact")
                val piiSnap = piiRef.get().await()
                if (!piiSnap.exists()) {
                    piiRef.set(
                        mapOf(
                            "userId" to uid,
                            "email" to email.take(120),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        kinshipPack: KinshipPack? = null,
        activeTreeId: String? = null,
        homeCity: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val createMap = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to currentActorName(),
                    "kinshipPack" to (kinshipPack?.name ?: KinshipPack.KANNADA.name),
                    "homeCity" to (homeCity?.trim()?.take(80) ?: ""),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                activeTreeId?.let { createMap["activeTreeId"] = it.take(128) }
                docRef.set(createMap).await()
            } else {
                val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                kinshipPack?.let { updates["kinshipPack"] = it.name }
                activeTreeId?.let { updates["activeTreeId"] = it.take(128) }
                homeCity?.let { updates["homeCity"] = it.trim().take(80) }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun hasAnyUserTrees(userId: String): Boolean {
        return try {
            val snap = db.collection("trees")
                .whereArrayContains("memberUids", userId)
                .limit(1)
                .get()
                .await()
            !snap.isEmpty
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "trees")
            false
        }
    }

    /**
     * Uploads a full local snapshot (tree, persons, unions, memories, voice stories,
     * sharing circles, and audit logs) into Cloud Firestore under the authenticated user.
     * Commits the tree document first so subcollection `exists()` rules pass, then writes
     * subcollection documents in chunked WriteBatches (<= 350 ops each).
     */
    suspend fun uploadLocalSnapshotToCloud(snapshot: LocalKinRootSnapshot): Result<String> {
        var path = "trees"
        return try {
            val uid = requireUserId()
            val actorName = currentActorName()

            // Pick the active local tree (or fallback to first local tree)
            val sourceTree = snapshot.settings?.activeTreeId
                ?.let { activeId -> snapshot.trees.firstOrNull { it.id == activeId } }
                ?: snapshot.trees.firstOrNull()
                ?: return Result.failure(IllegalStateException("No local family tree available to upload."))

            val sourceTreeId = sourceTree.id
            val cleanFamily = sourceTree.familyName.trim().ifBlank { "Family Heritage" }.take(80)
            val pack = KinshipPack.fromRaw(sourceTree.kinshipPack)

            // Generate a unique treeCode so multiple Google accounts never collide on treeCodes/{code}
            val prefix = cleanFamily.uppercase(Locale.US)
                .replace(Regex("[^A-Z0-9]"), "")
                .take(10)
                .ifBlank { "KINROOT" }
            val treeCode = "$prefix-${Random.nextInt(1000, 9999)}"

            val treeRef = db.collection("trees").document()
            val cloudTreeId = treeRef.id
            val members = listOf(uid)
            path = treeRef.path

            // 1. Create parent tree document first (required by subcollection security rules)
            treeRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "familyName" to cleanFamily,
                    "treeCode" to treeCode,
                    "kinshipPack" to pack.name,
                    "memberUids" to members,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Register lookup treeCode
            db.collection("treeCodes").document(treeCode).set(
                mapOf(
                    "treeId" to cloudTreeId,
                    "familyName" to cleanFamily,
                    "ownerUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Collect all subcollection writes and commit in safe batches <= 350 ops
            val pendingOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            val localPersons = snapshot.persons.filter { it.treeId == sourceTreeId }
            for (p in localPersons) {
                val docId = p.id.takeIf { it.isNotBlank() && !it.contains("/") }
                val ref = if (docId != null) {
                    treeRef.collection("persons").document(docId)
                } else {
                    treeRef.collection("persons").document()
                }
                val cleanName = p.fullName.trim().ifBlank { "Family Member" }.take(100)
                val safeGender = Gender.fromRaw(p.gender)
                val safePrivacy = PrivacyMode.fromRaw(p.privacyMode)
                val isClaimed = p.claimedByUid.isNotBlank()
                val personMap = buildPersonCreateMap(
                    treeId = cloudTreeId,
                    memberUids = members,
                    fullName = cleanName,
                    nickname = p.nickname.trim().take(60),
                    gender = safeGender,
                    birthYear = p.birthYear.coerceIn(0L, 2100L),
                    birthDateIso = p.birthDateIso.trim().take(20),
                    deceased = p.deceased,
                    deathDateIso = p.deathDateIso.trim().take(20),
                    lunarTithi = p.lunarTithi.trim().take(60),
                    city = p.city.trim().take(80),
                    cityLat = p.cityLat,
                    cityLng = p.cityLng,
                    bio = p.bio.trim().take(500),
                    avatarColorHex = p.avatarColorHex.ifBlank { "#3A1961" }.take(16),
                    avatarThumbBase64 = p.avatarThumbBase64?.take(65000),
                    contactNote = p.contactNote.trim().take(80),
                    privacyMode = safePrivacy,
                    createdByUid = uid,
                    caretakerUid = uid,
                    claimedByUid = if (isClaimed) uid else "",
                    claimedAtMillis = if (isClaimed) System.currentTimeMillis() else 0L,
                    inviteCode = p.inviteCode.ifBlank { "INV-${Random.nextInt(10000, 99999)}" }.take(32),
                    generationHint = p.generationHint.coerceIn(-10L, 10L)
                ).toMutableMap()
                personMap["sharingCircleIds"] = p.sharingCircleIds.take(20)
                personMap["rowVersion"] = p.rowVersion.coerceAtLeast(1L)
                pendingOps.add(ref to personMap)
            }

            val localUnions = snapshot.unions.filter { it.treeId == sourceTreeId && it.partnerAId.isNotBlank() }
            for (u in localUnions) {
                val docId = u.id.takeIf { it.isNotBlank() && !it.contains("/") }
                val ref = if (docId != null) {
                    treeRef.collection("unions").document(docId)
                } else {
                    treeRef.collection("unions").document()
                }
                val safeUnionType = UnionType.fromRaw(u.unionType).name
                val unionMap = mapOf(
                    "treeId" to cloudTreeId,
                    "memberUids" to members,
                    "partnerAId" to u.partnerAId.take(128),
                    "partnerBId" to u.partnerBId.take(128),
                    "childIds" to u.childIds.distinct().take(30),
                    "anniversaryIso" to u.anniversaryIso.trim().take(20),
                    "unionType" to safeUnionType,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pendingOps.add(ref to unionMap)
            }

            val localMemories = snapshot.memories.filter { it.treeId == sourceTreeId && it.title.isNotBlank() }
            for (m in localMemories) {
                val ref = treeRef.collection("memories").document()
                val safeCategory = com.example.domain.AlbumCategory.fromRaw(m.albumCategory).name
                pendingOps.add(
                    ref to mapOf(
                        "treeId" to cloudTreeId,
                        "memberUids" to members,
                        "title" to m.title.trim().take(120),
                        "caption" to m.caption.trim().take(500),
                        "albumCategory" to safeCategory,
                        "eventDateIso" to m.eventDateIso.trim().take(20),
                        "lunarTithi" to m.lunarTithi.trim().take(60),
                        "photoThumbBase64" to m.photoThumbBase64.take(120_000),
                        "taggedPersonIds" to m.taggedPersonIds.distinct().take(25),
                        "sharingCircleId" to m.sharingCircleId.take(128),
                        "createdByUid" to uid,
                        "createdByName" to m.createdByName.ifBlank { actorName }.take(80),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val localStories = snapshot.stories.filter { it.treeId == sourceTreeId && it.promptText.isNotBlank() }
            for (st in localStories) {
                val ref = treeRef.collection("voiceStories").document()
                val safeStatus = com.example.domain.StoryStatus.fromRaw(st.status).name
                pendingOps.add(
                    ref to mapOf(
                        "treeId" to cloudTreeId,
                        "memberUids" to members,
                        "promptText" to st.promptText.trim().take(240),
                        "storyTitle" to st.storyTitle.trim().take(120),
                        "subjectPersonId" to st.subjectPersonId.take(128),
                        "subjectPersonName" to st.subjectPersonName.trim().take(100),
                        "status" to safeStatus,
                        "durationSec" to st.durationSec.coerceIn(0L, 3600L),
                        "audioBase64" to st.audioBase64.take(350_000),
                        "transcriptNote" to st.transcriptNote.trim().take(500),
                        "createdByUid" to uid,
                        "createdByName" to st.createdByName.ifBlank { actorName }.take(80),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val localCircles = snapshot.circles.filter { it.treeId == sourceTreeId && it.name.isNotBlank() }
            for (c in localCircles) {
                val ref = treeRef.collection("sharingCircles").document()
                pendingOps.add(
                    ref to mapOf(
                        "treeId" to cloudTreeId,
                        "memberUids" to members,
                        "name" to c.name.trim().take(60),
                        "description" to c.description.trim().take(200),
                        "personIds" to c.personIds.distinct().take(50),
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val allowedAuditTypes = setOf(
                "CREATE_PERSON", "UPDATE_PERSON", "CLAIM_NODE", "REVOKE_CLAIM",
                "MERGE_NODES", "ADD_MEMORY", "ADD_STORY", "JOIN_TREE"
            )
            val localAudits = snapshot.audits.filter { it.treeId == sourceTreeId && it.summary.isNotBlank() }.takeLast(25)
            for (a in localAudits) {
                val ref = treeRef.collection("auditLogs").document()
                val safeAction = if (a.actionType in allowedAuditTypes) a.actionType else "UPDATE_PERSON"
                pendingOps.add(
                    ref to mapOf(
                        "treeId" to cloudTreeId,
                        "memberUids" to members,
                        "actorUid" to uid,
                        "actorName" to a.actorName.ifBlank { actorName }.take(80),
                        "actionType" to safeAction,
                        "summary" to a.summary.trim().take(240),
                        "targetPersonId" to a.targetPersonId.take(128),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Commit in chunks of 350 (safely below Firestore's 500-op WriteBatch limit)
            for (chunk in pendingOps.chunked(350)) {
                val batch = db.batch()
                for ((docRef, data) in chunk) {
                    batch.set(docRef, data)
                }
                batch.commit().await()
            }

            // 4. Record active cloud tree on user settings
            updateUserPreferences(
                kinshipPack = pack,
                activeTreeId = cloudTreeId,
                homeCity = snapshot.settings?.homeCity
            )
            appendAuditLog(
                treeId = cloudTreeId,
                memberUids = members,
                actionType = "CREATE_PERSON",
                summary = "Backed up $cleanFamily (${localPersons.size} members) to Cloud Firestore"
            )

            Result.success(cloudTreeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Creates a new Cloud Firestore family tree seeded with a person, their spouse(s),
     * and their shared children/descendants (used when flipping the circle into an external spouse's maternal tree).
     */
    suspend fun createSeededFamilyTree(
        familyName: String,
        kinshipPack: KinshipPack,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ): Result<String> {
        var path = "trees"
        return try {
            val uid = requireUserId()
            val cleanFamily = familyName.trim().ifBlank { "Family Tree" }.take(80)
            val prefix = cleanFamily.uppercase(Locale.US)
                .replace(Regex("[^A-Z0-9]"), "")
                .take(10)
                .ifBlank { "KINROOT" }
            val treeCode = "$prefix-${Random.nextInt(1000, 9999)}"

            val treeRef = db.collection("trees").document()
            val cloudTreeId = treeRef.id
            val members = listOf(uid)
            path = treeRef.path

            treeRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "familyName" to cleanFamily,
                    "treeCode" to treeCode,
                    "kinshipPack" to kinshipPack.name,
                    "memberUids" to members,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("treeCodes").document(treeCode).set(
                mapOf(
                    "treeId" to cloudTreeId,
                    "familyName" to cleanFamily,
                    "ownerUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val pendingOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
            val idMap = mutableMapOf<String, String>()

            for (p in seedPersons) {
                val safeDocId = p.id.takeIf { it.isNotBlank() && !it.contains("/") }
                val ref = if (safeDocId != null) {
                    treeRef.collection("persons").document(safeDocId)
                } else {
                    treeRef.collection("persons").document()
                }
                idMap[p.id] = ref.id
                val isSeedAnchor = p.id == seedPersonId
                val personMap = buildPersonCreateMap(
                    treeId = cloudTreeId,
                    memberUids = members,
                    fullName = p.fullName.trim().ifBlank { "Family Member" }.take(100),
                    nickname = p.nickname.trim().take(60),
                    gender = Gender.fromRaw(p.gender),
                    birthYear = p.birthYear.coerceIn(0L, 2100L),
                    birthDateIso = p.birthDateIso.trim().take(20),
                    deceased = p.deceased,
                    deathDateIso = p.deathDateIso.trim().take(20),
                    lunarTithi = p.lunarTithi.trim().take(60),
                    city = p.city.trim().ifBlank { "Tumakuru" }.take(80),
                    cityLat = p.cityLat,
                    cityLng = p.cityLng,
                    bio = p.bio.trim().take(500),
                    avatarColorHex = p.avatarColorHex.ifBlank { "#3A1961" }.take(16),
                    avatarThumbBase64 = p.avatarThumbBase64?.take(65000),
                    contactNote = p.contactNote.trim().take(80),
                    privacyMode = PrivacyMode.fromRaw(p.privacyMode),
                    createdByUid = uid,
                    caretakerUid = uid,
                    claimedByUid = if (isSeedAnchor) uid else "",
                    claimedAtMillis = if (isSeedAnchor) System.currentTimeMillis() else 0L,
                    inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                    generationHint = p.generationHint.coerceIn(-10L, 10L)
                ).toMutableMap()
                personMap["sharingCircleIds"] = emptyList<String>()
                personMap["rowVersion"] = 1L
                pendingOps.add(ref to personMap)
            }

            for (u in seedUnions) {
                val mappedA = idMap[u.partnerAId] ?: continue
                val mappedB = if (u.partnerBId.isNotBlank()) idMap[u.partnerBId].orEmpty() else ""
                val mappedChildren = u.childIds.mapNotNull { idMap[it] }.distinct().take(30)
                val safeUnionId = u.id.takeIf { it.isNotBlank() && !it.contains("/") }
                val ref = if (safeUnionId != null) {
                    treeRef.collection("unions").document(safeUnionId)
                } else {
                    treeRef.collection("unions").document()
                }
                pendingOps.add(
                    ref to mapOf(
                        "treeId" to cloudTreeId,
                        "memberUids" to members,
                        "partnerAId" to mappedA.take(128),
                        "partnerBId" to mappedB.take(128),
                        "childIds" to mappedChildren,
                        "anniversaryIso" to u.anniversaryIso.trim().take(20),
                        "unionType" to UnionType.fromRaw(u.unionType).name,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            for (chunk in pendingOps.chunked(350)) {
                val batch = db.batch()
                for ((docRef, data) in chunk) {
                    batch.set(docRef, data)
                }
                batch.commit().await()
            }

            updateUserPreferences(
                kinshipPack = kinshipPack,
                activeTreeId = cloudTreeId
            )
            appendAuditLog(
                treeId = cloudTreeId,
                memberUids = members,
                actionType = "CREATE_PERSON",
                summary = "Created $cleanFamily with ${seedPersons.size} shared family members"
            )
            Result.success(cloudTreeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Ensures an existing maternal tree also contains the spouse(s) and shared children
     * from the source tree without duplicating existing people or overwriting maternal edits.
     */
    suspend fun syncSeededRelativesToTree(
        tree: FamilyTree,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ): Result<Int> {
        val treeRef = db.collection("trees").document(tree.id)
        return try {
            val uid = requireUserId()
            val members = (tree.memberUids + uid).distinct()

            val existingPersons = treeRef.collection("persons").get().await()
                .toObjects(PersonNode::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val existingUnions = treeRef.collection("unions").get().await()
                .toObjects(UnionEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val existingById = existingPersons.associateBy { it.id }
            val existingByName = existingPersons.associateBy { it.fullName.trim().lowercase(Locale.US) }

            val idMap = mutableMapOf<String, String>()
            val pendingCreates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
            val pendingUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
            var addedCount = 0

            for (p in seedPersons) {
                val match = existingById[p.id]
                    ?: existingByName[p.fullName.trim().lowercase(Locale.US)]
                if (match != null) {
                    idMap[p.id] = match.id
                } else {
                    val safeDocId = p.id.takeIf { it.isNotBlank() && !it.contains("/") && it !in existingById }
                    val ref = if (safeDocId != null) {
                        treeRef.collection("persons").document(safeDocId)
                    } else {
                        treeRef.collection("persons").document()
                    }
                    idMap[p.id] = ref.id
                    addedCount++
                    val isSeedAnchor = p.id == seedPersonId
                    val personMap = buildPersonCreateMap(
                        treeId = tree.id,
                        memberUids = members,
                        fullName = p.fullName.trim().ifBlank { "Family Member" }.take(100),
                        nickname = p.nickname.trim().take(60),
                        gender = Gender.fromRaw(p.gender),
                        birthYear = p.birthYear.coerceIn(0L, 2100L),
                        birthDateIso = p.birthDateIso.trim().take(20),
                        deceased = p.deceased,
                        deathDateIso = p.deathDateIso.trim().take(20),
                        lunarTithi = p.lunarTithi.trim().take(60),
                        city = p.city.trim().ifBlank { "Tumakuru" }.take(80),
                        cityLat = p.cityLat,
                        cityLng = p.cityLng,
                        bio = p.bio.trim().take(500),
                        avatarColorHex = p.avatarColorHex.ifBlank { "#3A1961" }.take(16),
                        avatarThumbBase64 = p.avatarThumbBase64?.take(65000),
                        contactNote = p.contactNote.trim().take(80),
                        privacyMode = PrivacyMode.fromRaw(p.privacyMode),
                        createdByUid = uid,
                        caretakerUid = uid,
                        claimedByUid = if (isSeedAnchor) uid else "",
                        claimedAtMillis = if (isSeedAnchor) System.currentTimeMillis() else 0L,
                        inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                        generationHint = p.generationHint.coerceIn(-10L, 10L)
                    ).toMutableMap()
                    personMap["sharingCircleIds"] = emptyList<String>()
                    personMap["rowVersion"] = 1L
                    pendingCreates.add(ref to personMap)
                }
            }

            val existingUnionList = existingUnions.toMutableList()
            for (u in seedUnions) {
                val mappedA = idMap[u.partnerAId] ?: continue
                val mappedB = if (u.partnerBId.isNotBlank()) idMap[u.partnerBId].orEmpty() else ""
                val mappedChildren = u.childIds.mapNotNull { idMap[it] }.distinct()

                val existingMatch = existingUnionList.firstOrNull { eu ->
                    if (mappedB.isNotBlank()) {
                        (eu.partnerAId == mappedA && eu.partnerBId == mappedB) ||
                            (eu.partnerAId == mappedB && eu.partnerBId == mappedA) ||
                            (eu.partnerAId == mappedA && eu.partnerBId.isBlank()) ||
                            (eu.partnerBId == mappedA && eu.partnerAId.isBlank())
                    } else {
                        (eu.partnerAId == mappedA && eu.partnerBId.isBlank()) ||
                            (eu.partnerBId == mappedA && eu.partnerAId.isBlank())
                    }
                }

                if (existingMatch != null) {
                    val mergedChildren = (existingMatch.childIds + mappedChildren).distinct().take(30)
                    val needsPartnerB = mappedB.isNotBlank() && existingMatch.partnerBId.isBlank() && existingMatch.partnerAId == mappedA
                    val needsChildren = mergedChildren.size != existingMatch.childIds.size
                    if (needsPartnerB || needsChildren) {
                        val updates = mutableMapOf<String, Any>(
                            "childIds" to mergedChildren,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (needsPartnerB) {
                            updates["partnerBId"] = mappedB.take(128)
                        }
                        pendingUpdates.add(treeRef.collection("unions").document(existingMatch.id) to updates)
                    }
                } else {
                    val ref = treeRef.collection("unions").document()
                    val data = mapOf(
                        "treeId" to tree.id,
                        "memberUids" to members,
                        "partnerAId" to mappedA.take(128),
                        "partnerBId" to mappedB.take(128),
                        "childIds" to mappedChildren.take(30),
                        "anniversaryIso" to u.anniversaryIso.trim().take(20),
                        "unionType" to UnionType.fromRaw(u.unionType).name,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    pendingCreates.add(ref to data)
                    existingUnionList.add(
                        UnionEdge(
                            id = ref.id,
                            treeId = tree.id,
                            partnerAId = mappedA,
                            partnerBId = mappedB,
                            childIds = mappedChildren
                        )
                    )
                }
            }

            if (pendingCreates.isNotEmpty() || pendingUpdates.isNotEmpty()) {
                val allOps = pendingCreates.map { Triple(it.first, it.second, false) } +
                    pendingUpdates.map { Triple(it.first, it.second, true) }
                for (chunk in allOps.chunked(350)) {
                    val batch = db.batch()
                    for ((ref, data, isUpdate) in chunk) {
                        if (isUpdate) batch.update(ref, data) else batch.set(ref, data)
                    }
                    batch.commit().await()
                }
            }
            Result.success(addedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, treeRef.path)
            Result.failure(e)
        }
    }

    // --- TREES & DISCOVERY ---

    fun observeUserTrees(userId: String): Flow<List<FamilyTree>> = flow {
        val path = "trees"
        emitAll(
            db.collection("trees")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap -> snap.toObjects(FamilyTree::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createFamilyTree(
        familyName: String,
        selfName: String,
        selfGender: Gender,
        selfBirthYear: Long,
        selfCity: String,
        kinshipPack: KinshipPack
    ): Result<String> {
        var path = "trees"
        return try {
            val uid = requireUserId()
            val cleanFamily = familyName.trim().take(80)
            require(cleanFamily.isNotBlank()) { "Family name cannot be empty." }
            val cleanSelf = selfName.trim().ifBlank { currentActorName() }.take(100)
            val prefix = cleanFamily.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(8).ifBlank { "KIN" }
            val treeCode = "$prefix-${Random.nextInt(1000, 9999)}"
            val treeRef = db.collection("trees").document()
            val treeId = treeRef.id
            path = treeRef.path

            val (lat, lng) = CityCatalog.resolveCoordinates(selfCity)

            // 1. Create tree doc first so subcollection exists() checks succeed
            treeRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "familyName" to cleanFamily,
                    "treeCode" to treeCode,
                    "kinshipPack" to kinshipPack.name,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Register exact-key treeCode lookup
            db.collection("treeCodes").document(treeCode).set(
                mapOf(
                    "treeId" to treeId,
                    "familyName" to cleanFamily,
                    "ownerUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Create claimed Self node in the new tree
            val personRef = treeRef.collection("persons").document()
            val inviteCode = "INV-${Random.nextInt(10000, 99999)}"
            personRef.set(
                buildPersonCreateMap(
                    treeId = treeId,
                    memberUids = listOf(uid),
                    fullName = cleanSelf,
                    nickname = "",
                    gender = selfGender,
                    birthYear = selfBirthYear.coerceIn(0L, 2100L),
                    birthDateIso = "",
                    deceased = false,
                    deathDateIso = "",
                    lunarTithi = "",
                    city = selfCity.trim().take(80),
                    cityLat = lat,
                    cityLng = lng,
                    bio = "Founder of the $cleanFamily tree.",
                    avatarColorHex = "#3A1961",
                    avatarThumbBase64 = null,
                    contactNote = "",
                    privacyMode = PrivacyMode.TWO_HOPS,
                    createdByUid = uid,
                    caretakerUid = uid,
                    claimedByUid = uid,
                    claimedAtMillis = System.currentTimeMillis(),
                    inviteCode = inviteCode,
                    generationHint = 0L
                )
            ).await()

            // 4. Update user's active tree & write audit log
            updateUserPreferences(kinshipPack = kinshipPack, activeTreeId = treeId, homeCity = selfCity)
            appendAuditLog(treeId, listOf(uid), "CREATE_PERSON", "Created $cleanFamily tree ($treeCode)", personRef.id)

            Result.success(treeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinTreeByCode(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase(Locale.US)
        var path = "treeCodes/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 4..24 && code.matches(Regex("^[A-Z0-9\\-]+$"))) {
                "Enter a valid tree code (e.g. SHARMA-4829)."
            }
            val codeSnap = db.collection("treeCodes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No family tree found for code $code."))
            }
            val treeId = codeSnap.getString("treeId").orEmpty()
            require(treeId.isNotBlank()) { "Invalid tree code record." }
            path = "trees/$treeId"

            val treeRef = db.collection("trees").document(treeId)
            db.runTransaction { tx ->
                val snap = tx.get(treeRef)
                val existingMembers = (snap.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                if (uid !in existingMembers) {
                    tx.update(
                        treeRef,
                        mapOf(
                            "memberUids" to (existingMembers + uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            updateUserPreferences(activeTreeId = treeId)
            Result.success(treeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTreeKinshipPack(treeId: String, pack: KinshipPack): Result<Unit> {
        val path = "trees/$treeId"
        return try {
            requireUserId()
            db.collection("trees").document(treeId).update(
                mapOf(
                    "kinshipPack" to pack.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            updateUserPreferences(kinshipPack = pack)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * When a new member joins a tree, existing members sync memberUids onto subcollection docs
     * so the new member can observe all nodes without needing get() inside allow list rules.
     */
    suspend fun syncTreeMembersToSubcollections(tree: FamilyTree): Result<Unit> {
        val path = "trees/${tree.id}"
        return try {
            val uid = requireUserId()
            val treeRef = db.collection("trees").document(tree.id)
            val batch = db.batch()
            var ops = 0

            val subcollections = listOf("persons", "unions", "memories", "voiceStories", "sharingCircles", "claimRequests")
            for (sub in subcollections) {
                val snap = treeRef.collection(sub)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    val existing = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    if (!existing.containsAll(tree.memberUids)) {
                        batch.update(
                            doc.reference,
                            mapOf(
                                "memberUids" to tree.memberUids,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        ops++
                    }
                }
            }
            if (ops > 0) batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PERSONS & UNIONS ---

    fun observePersons(treeId: String, userId: String): Flow<List<PersonNode>> = flow {
        val path = "trees/$treeId/persons"
        emitAll(
            db.collection("trees").document(treeId).collection("persons")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { it.toObjects(PersonNode::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUnions(treeId: String, userId: String): Flow<List<UnionEdge>> = flow {
        val path = "trees/$treeId/unions"
        emitAll(
            db.collection("trees").document(treeId).collection("unions")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { it.toObjects(UnionEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAuditLogs(treeId: String, userId: String): Flow<List<AuditLog>> = flow {
        val path = "trees/$treeId/auditLogs"
        emitAll(
            db.collection("trees").document(treeId).collection("auditLogs")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addRelative(
        tree: FamilyTree,
        anchorPerson: PersonNode,
        relation: AddRelativeRelation,
        fullName: String,
        nickname: String,
        gender: Gender,
        birthYear: Long,
        birthDateIso: String,
        deceased: Boolean,
        deathDateIso: String,
        lunarTithi: String,
        city: String,
        bio: String,
        contactNote: String,
        privacyMode: PrivacyMode,
        avatarThumbBase64: String?,
        anniversaryIso: String,
        existingUnions: List<UnionEdge>,
        existingPersons: List<PersonNode> = emptyList(),
        coParentFullName: String = "",
        targetUnionId: String? = null,
        existingCoParentId: String? = null
    ): Result<String> {
        val path = "trees/${tree.id}/persons"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim().take(100)
            require(cleanName.isNotBlank()) { "Full name is required." }

            val personById = (existingPersons + anchorPerson).associateBy { it.id }
            val treeRef = db.collection("trees").document(tree.id)
            val newPersonRef = treeRef.collection("persons").document()
            val newPersonId = newPersonRef.id
            val (lat, lng) = CityCatalog.resolveCoordinates(city)

            val genDelta = when (relation) {
                AddRelativeRelation.PARENT -> -1L
                AddRelativeRelation.CHILD -> 1L
                AddRelativeRelation.SPOUSE, AddRelativeRelation.SIBLING -> 0L
            }
            val palette = listOf("#3A1961", "#BA7BCC", "#31A961", "#7EAF1D", "#E3A0B9", "#5E2B8C")
            val colorHex = palette[kotlin.math.abs(cleanName.hashCode()) % palette.size]

            fun buildCoParentDoc(coName: String, coGender: Gender, coGenHint: Long): Map<String, Any> {
                val cleanCoName = coName.trim().take(100)
                val coColor = palette[kotlin.math.abs(cleanCoName.hashCode()) % palette.size]
                val (coLat, coLng) = CityCatalog.resolveCoordinates(city.ifBlank { anchorPerson.city })
                return buildPersonCreateMap(
                    treeId = tree.id,
                    memberUids = tree.memberUids,
                    fullName = cleanCoName,
                    nickname = "",
                    gender = coGender,
                    birthYear = birthYear.coerceIn(0L, 2100L),
                    birthDateIso = "",
                    deceased = false,
                    deathDateIso = "",
                    lunarTithi = "",
                    city = city.ifBlank { anchorPerson.city }.trim().take(80),
                    cityLat = coLat,
                    cityLng = coLng,
                    bio = "",
                    avatarColorHex = coColor,
                    avatarThumbBase64 = null,
                    contactNote = "",
                    privacyMode = PrivacyMode.TWO_HOPS,
                    createdByUid = uid,
                    caretakerUid = uid,
                    claimedByUid = "",
                    claimedAtMillis = 0L,
                    inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                    generationHint = coGenHint.coerceIn(-10L, 10L)
                )
            }

            // Pre-validate biological parent & partner rules before writing anything
            when (relation) {
                AddRelativeRelation.SPOUSE -> {
                    val check = GraphCycleValidator.validateNewSpouseGender(anchorPerson, gender)
                    if (check is GraphValidationResult.Rejected) {
                        return Result.failure(IllegalArgumentException(check.reason))
                    }
                }
                AddRelativeRelation.PARENT -> {
                    val check = GraphCycleValidator.validateAddParent(anchorPerson, gender, existingUnions, personById)
                    if (check is GraphValidationResult.Rejected) {
                        return Result.failure(IllegalArgumentException(check.reason))
                    }
                }
                AddRelativeRelation.CHILD -> {
                    val partnerUnions = GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, existingUnions, personById)
                    val chosenUnion = targetUnionId?.let { tid -> partnerUnions.firstOrNull { it.id == tid } }
                        ?: partnerUnions.firstOrNull()
                    if (chosenUnion != null) {
                        val check = GraphCycleValidator.validateAddChildFromPartner(anchorPerson, chosenUnion, null, personById)
                        if (check is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(check.reason))
                        }
                    } else if (!existingCoParentId.isNullOrBlank()) {
                        val existingPartner = personById[existingCoParentId]
                            ?: return Result.failure(IllegalArgumentException("Selected partner could not be found."))
                        val unionCheck = GraphCycleValidator.validateUnion(anchorPerson.id, existingPartner.id, existingUnions, personById)
                        if (unionCheck is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(unionCheck.reason))
                        }
                    } else if (coParentFullName.trim().isNotBlank()) {
                        val reqPartnerGender = GraphCycleValidator.oppositeBiologicalGender(Gender.fromRaw(anchorPerson.gender))
                        val check = GraphCycleValidator.validateAddChildFromPartner(anchorPerson, null, reqPartnerGender, personById)
                        if (check is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(check.reason))
                        }
                    } else {
                        val check = GraphCycleValidator.validateAddChildFromPartner(anchorPerson, null, null, personById)
                        if (check is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(check.reason))
                        }
                    }
                }
                AddRelativeRelation.SIBLING -> Unit
            }

            val personMap = buildPersonCreateMap(
                treeId = tree.id,
                memberUids = tree.memberUids,
                fullName = cleanName,
                nickname = nickname.trim().take(60),
                gender = gender,
                birthYear = birthYear.coerceIn(0L, 2100L),
                birthDateIso = birthDateIso.trim().take(20),
                deceased = deceased,
                deathDateIso = deathDateIso.trim().take(20),
                lunarTithi = lunarTithi.trim().take(60),
                city = city.trim().take(80),
                cityLat = lat,
                cityLng = lng,
                bio = bio.trim().take(500),
                avatarColorHex = colorHex,
                avatarThumbBase64 = avatarThumbBase64?.take(65000),
                contactNote = contactNote.trim().take(80),
                privacyMode = privacyMode,
                createdByUid = uid,
                caretakerUid = uid,
                claimedByUid = "",
                claimedAtMillis = 0L,
                inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                generationHint = (anchorPerson.generationHint + genDelta).coerceIn(-10L, 10L)
            )

            val batch = db.batch()
            batch.set(newPersonRef, personMap)

            when (relation) {
                AddRelativeRelation.SPOUSE -> {
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        anchorPerson.id, Gender.fromRaw(anchorPerson.gender), newPersonId, gender
                    )
                    val existingSoloUnion = if (GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, existingUnions, personById).isEmpty()) {
                        GraphCycleValidator.singleParentUnionOf(anchorPerson.id, existingUnions)
                    } else null

                    if (existingSoloUnion != null) {
                        val updateFields = mutableMapOf<String, Any>(
                            "partnerAId" to pA,
                            "partnerBId" to pB,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        val cleanAnniv = anniversaryIso.trim().take(20)
                        if (cleanAnniv.isNotBlank()) updateFields["anniversaryIso"] = cleanAnniv
                        batch.update(
                            treeRef.collection("unions").document(existingSoloUnion.id),
                            updateFields
                        )
                    } else {
                        val unionRef = treeRef.collection("unions").document()
                        batch.set(
                            unionRef,
                            buildUnionCreateMap(
                                treeId = tree.id,
                                memberUids = tree.memberUids,
                                partnerAId = pA,
                                partnerBId = pB,
                                childIds = emptyList(),
                                anniversaryIso = anniversaryIso.trim().take(20),
                                createdByUid = uid
                            )
                        )
                    }
                }

                AddRelativeRelation.CHILD -> {
                    val partnerUnions = GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, existingUnions, personById)
                    val chosenUnion = targetUnionId?.let { tid -> partnerUnions.firstOrNull { it.id == tid } }
                        ?: partnerUnions.firstOrNull()
                    if (chosenUnion != null) {
                        val updatedChildren = (chosenUnion.childIds + newPersonId).distinct().take(30)
                        batch.update(
                            treeRef.collection("unions").document(chosenUnion.id),
                            mapOf(
                                "childIds" to updatedChildren,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else if (!existingCoParentId.isNullOrBlank()) {
                        val existingPartner = personById[existingCoParentId]!!
                        val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                            anchorPerson.id, Gender.fromRaw(anchorPerson.gender),
                            existingPartner.id, Gender.fromRaw(existingPartner.gender)
                        )
                        val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, existingUnions)
                        if (existingSoloUnion != null) {
                            val mergedChildren = (existingSoloUnion.childIds + newPersonId).distinct().take(30)
                            val updateFields = mutableMapOf<String, Any>(
                                "partnerAId" to pA,
                                "partnerBId" to pB,
                                "childIds" to mergedChildren,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            val cleanAnniv = anniversaryIso.trim().take(20)
                            if (cleanAnniv.isNotBlank()) updateFields["anniversaryIso"] = cleanAnniv
                            batch.update(treeRef.collection("unions").document(existingSoloUnion.id), updateFields)
                        } else {
                            val unionRef = treeRef.collection("unions").document()
                            batch.set(
                                unionRef,
                                buildUnionCreateMap(
                                    treeId = tree.id,
                                    memberUids = tree.memberUids,
                                    partnerAId = pA,
                                    partnerBId = pB,
                                    childIds = listOf(newPersonId),
                                    anniversaryIso = anniversaryIso.trim().take(20),
                                    createdByUid = uid
                                )
                            )
                        }
                    } else {
                        val anchorGender = Gender.fromRaw(anchorPerson.gender)
                        val partnerGender = GraphCycleValidator.oppositeBiologicalGender(anchorGender)!!
                        val partnerRef = treeRef.collection("persons").document()
                        batch.set(
                            partnerRef,
                            buildCoParentDoc(
                                coName = coParentFullName.trim(),
                                coGender = partnerGender,
                                coGenHint = anchorPerson.generationHint
                            )
                        )
                        val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                            anchorPerson.id, anchorGender, partnerRef.id, partnerGender
                        )
                        val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, existingUnions)
                        if (existingSoloUnion != null) {
                            val mergedChildren = (existingSoloUnion.childIds + newPersonId).distinct().take(30)
                            val updateFields = mutableMapOf<String, Any>(
                                "partnerAId" to pA,
                                "partnerBId" to pB,
                                "childIds" to mergedChildren,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            val cleanAnniv = anniversaryIso.trim().take(20)
                            if (cleanAnniv.isNotBlank()) updateFields["anniversaryIso"] = cleanAnniv
                            batch.update(treeRef.collection("unions").document(existingSoloUnion.id), updateFields)
                        } else {
                            val unionRef = treeRef.collection("unions").document()
                            batch.set(
                                unionRef,
                                buildUnionCreateMap(
                                    treeId = tree.id,
                                    memberUids = tree.memberUids,
                                    partnerAId = pA,
                                    partnerBId = pB,
                                    childIds = listOf(newPersonId),
                                    anniversaryIso = anniversaryIso.trim().take(20),
                                    createdByUid = uid
                                )
                            )
                        }
                    }
                }

                AddRelativeRelation.PARENT -> {
                    val parentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, existingUnions)
                    if (parentUnion != null && !GraphCycleValidator.isCompleteTwoParentUnion(parentUnion, personById)) {
                        val existingParentId = parentUnion.partnerAId.ifBlank { parentUnion.partnerBId }
                        val existingParent = personById[existingParentId]
                        val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                            existingParentId,
                            Gender.fromRaw(existingParent?.gender),
                            newPersonId,
                            gender
                        )
                        batch.update(
                            treeRef.collection("unions").document(parentUnion.id),
                            mapOf(
                                "partnerAId" to pA,
                                "partnerBId" to pB,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        // Automatically create BOTH parents (1 Male + 1 Female) linked in one union!
                        val coParentGender = GraphCycleValidator.oppositeBiologicalGender(gender)!!
                        val coName = coParentFullName.trim().ifBlank {
                            GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, coParentGender)
                        }
                        val coParentRef = treeRef.collection("persons").document()
                        batch.set(
                            coParentRef,
                            buildCoParentDoc(
                                coName = coName,
                                coGender = coParentGender,
                                coGenHint = anchorPerson.generationHint - 1L
                            )
                        )
                        val (maleId, femaleId) = GraphCycleValidator.orderPartnersMaleFirst(
                            newPersonId, gender, coParentRef.id, coParentGender
                        )
                        val unionRef = treeRef.collection("unions").document()
                        batch.set(
                            unionRef,
                            buildUnionCreateMap(
                                treeId = tree.id,
                                memberUids = tree.memberUids,
                                partnerAId = maleId,
                                partnerBId = femaleId,
                                childIds = listOf(anchorPerson.id),
                                anniversaryIso = anniversaryIso.trim().take(20),
                                createdByUid = uid
                            )
                        )
                    }
                }

                AddRelativeRelation.SIBLING -> {
                    val parentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, existingUnions)
                    if (parentUnion != null && GraphCycleValidator.isCompleteTwoParentUnion(parentUnion, personById)) {
                        val updatedChildren = (parentUnion.childIds + newPersonId).distinct().take(30)
                        batch.update(
                            treeRef.collection("unions").document(parentUnion.id),
                            mapOf(
                                "childIds" to updatedChildren,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else if (parentUnion != null) {
                        val existingParentId = parentUnion.partnerAId.ifBlank { parentUnion.partnerBId }
                        val existingParent = personById[existingParentId]
                        val existingParentGender = Gender.fromRaw(existingParent?.gender).takeIf { it != Gender.OTHER } ?: Gender.MALE
                        val missingGender = GraphCycleValidator.oppositeBiologicalGender(existingParentGender)!!
                        val coParentRef = treeRef.collection("persons").document()
                        batch.set(
                            coParentRef,
                            buildCoParentDoc(
                                coName = GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, missingGender),
                                coGender = missingGender,
                                coGenHint = anchorPerson.generationHint - 1L
                            )
                        )
                        val (maleId, femaleId) = GraphCycleValidator.orderPartnersMaleFirst(
                            existingParentId, existingParentGender, coParentRef.id, missingGender
                        )
                        val updatedChildren = (parentUnion.childIds + newPersonId).distinct().take(30)
                        batch.update(
                            treeRef.collection("unions").document(parentUnion.id),
                            mapOf(
                                "partnerAId" to maleId,
                                "partnerBId" to femaleId,
                                "childIds" to updatedChildren,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        // Automatically create BOTH parents (Father & Mother) so both siblings have 1M + 1F parents
                        val fatherRef = treeRef.collection("persons").document()
                        val motherRef = treeRef.collection("persons").document()
                        batch.set(
                            fatherRef,
                            buildCoParentDoc(
                                coName = GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.MALE),
                                coGender = Gender.MALE,
                                coGenHint = anchorPerson.generationHint - 1L
                            )
                        )
                        batch.set(
                            motherRef,
                            buildCoParentDoc(
                                coName = GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.FEMALE),
                                coGender = Gender.FEMALE,
                                coGenHint = anchorPerson.generationHint - 1L
                            )
                        )
                        val unionRef = treeRef.collection("unions").document()
                        batch.set(
                            unionRef,
                            buildUnionCreateMap(
                                treeId = tree.id,
                                memberUids = tree.memberUids,
                                partnerAId = fatherRef.id,
                                partnerBId = motherRef.id,
                                childIds = listOf(anchorPerson.id, newPersonId),
                                anniversaryIso = "",
                                createdByUid = uid
                            )
                        )
                    }
                }
            }

            batch.commit().await()
            appendAuditLog(
                tree.id,
                tree.memberUids,
                "CREATE_PERSON",
                "Added $cleanName as ${relation.label} of ${anchorPerson.fullName}",
                newPersonId
            )
            Result.success(newPersonId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun linkExistingRelative(
        tree: FamilyTree,
        anchorPerson: PersonNode,
        existingPerson: PersonNode,
        relation: AddRelativeRelation,
        existingUnions: List<UnionEdge>,
        existingPersons: List<PersonNode> = emptyList(),
        coParentFullName: String = "",
        targetUnionId: String? = null,
        existingCoParentId: String? = null
    ): Result<Unit> {
        val path = "trees/${tree.id}/unions"
        return try {
            val uid = requireUserId()
            require(anchorPerson.id != existingPerson.id) { "Cannot link a person to themselves." }
            val personById = (existingPersons + anchorPerson + existingPerson).associateBy { it.id }
            val treeRef = db.collection("trees").document(tree.id)
            val palette = listOf("#3A1961", "#BA7BCC", "#31A961", "#7EAF1D", "#E3A0B9", "#5E2B8C")

            fun buildAutoCoParent(name: String, gender: Gender, genHint: Long): Map<String, Any> {
                val cleanCo = name.trim().take(100)
                val (lat, lng) = CityCatalog.resolveCoordinates(anchorPerson.city)
                return buildPersonCreateMap(
                    treeId = tree.id,
                    memberUids = tree.memberUids,
                    fullName = cleanCo,
                    nickname = "",
                    gender = gender,
                    birthYear = 0L,
                    birthDateIso = "",
                    deceased = false,
                    deathDateIso = "",
                    lunarTithi = "",
                    city = anchorPerson.city.trim().take(80),
                    cityLat = lat,
                    cityLng = lng,
                    bio = "",
                    avatarColorHex = palette[kotlin.math.abs(cleanCo.hashCode()) % palette.size],
                    avatarThumbBase64 = null,
                    contactNote = "",
                    privacyMode = PrivacyMode.TWO_HOPS,
                    createdByUid = uid,
                    caretakerUid = uid,
                    claimedByUid = "",
                    claimedAtMillis = 0L,
                    inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                    generationHint = genHint.coerceIn(-10L, 10L)
                )
            }

            when (relation) {
                AddRelativeRelation.SPOUSE -> {
                    val check = GraphCycleValidator.validateUnion(anchorPerson.id, existingPerson.id, existingUnions, personById)
                    if (check is GraphValidationResult.Rejected) {
                        return Result.failure(IllegalArgumentException(check.reason))
                    }
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        anchorPerson.id, Gender.fromRaw(anchorPerson.gender),
                        existingPerson.id, Gender.fromRaw(existingPerson.gender)
                    )
                    val existingSoloUnion = if (GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, existingUnions, personById).isEmpty()) {
                        GraphCycleValidator.singleParentUnionOf(anchorPerson.id, existingUnions)?.takeIf { solo ->
                            solo.childIds.all { cid ->
                                GraphCycleValidator.validateParentChildLink(listOf(pA, pB), cid, existingUnions) is GraphValidationResult.Valid
                            }
                        }
                    } else null

                    if (existingSoloUnion != null) {
                        treeRef.collection("unions").document(existingSoloUnion.id).update(
                            mapOf(
                                "partnerAId" to pA,
                                "partnerBId" to pB,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        treeRef.collection("unions").document().set(
                            buildUnionCreateMap(
                                treeId = tree.id,
                                memberUids = tree.memberUids,
                                partnerAId = pA,
                                partnerBId = pB,
                                childIds = emptyList(),
                                anniversaryIso = "",
                                createdByUid = uid
                            )
                        ).await()
                    }
                }
                AddRelativeRelation.CHILD -> {
                    val existingChildParents = GraphCycleValidator.parentUnionOf(existingPerson.id, existingUnions)
                    if (existingChildParents != null && GraphCycleValidator.isCompleteTwoParentUnion(existingChildParents, personById)) {
                        return Result.failure(
                            IllegalArgumentException("${existingPerson.fullName} already has both parents in the tree.")
                        )
                    }
                    val partnerUnions = GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, existingUnions, personById)
                    val chosenUnion = targetUnionId?.let { tid -> partnerUnions.firstOrNull { it.id == tid } }
                        ?: partnerUnions.firstOrNull()

                    if (chosenUnion != null) {
                        val cycleCheck = GraphCycleValidator.validateParentChildLink(
                            listOf(chosenUnion.partnerAId, chosenUnion.partnerBId), existingPerson.id, existingUnions
                        )
                        if (cycleCheck is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(cycleCheck.reason))
                        }
                        treeRef.collection("unions").document(chosenUnion.id).update(
                            mapOf(
                                "childIds" to (chosenUnion.childIds + existingPerson.id).distinct().take(30),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else if (!existingCoParentId.isNullOrBlank()) {
                        val coPartner = personById[existingCoParentId]
                            ?: return Result.failure(IllegalArgumentException("Selected partner not found."))
                        val unionCheck = GraphCycleValidator.validateUnion(anchorPerson.id, coPartner.id, existingUnions, personById)
                        if (unionCheck is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(unionCheck.reason))
                        }
                        val cycleCheck = GraphCycleValidator.validateParentChildLink(
                            listOf(anchorPerson.id, coPartner.id), existingPerson.id, existingUnions
                        )
                        if (cycleCheck is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(cycleCheck.reason))
                        }
                        val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                            anchorPerson.id, Gender.fromRaw(anchorPerson.gender),
                            coPartner.id, Gender.fromRaw(coPartner.gender)
                        )
                        val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, existingUnions)
                        if (existingSoloUnion != null) {
                            treeRef.collection("unions").document(existingSoloUnion.id).update(
                                mapOf(
                                    "partnerAId" to pA,
                                    "partnerBId" to pB,
                                    "childIds" to (existingSoloUnion.childIds + existingPerson.id).distinct().take(30),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } else {
                            treeRef.collection("unions").document().set(
                                buildUnionCreateMap(
                                    tree.id, tree.memberUids, pA, pB, listOf(existingPerson.id), "", uid
                                )
                            ).await()
                        }
                    } else if (coParentFullName.trim().isNotBlank()) {
                        val anchorGender = Gender.fromRaw(anchorPerson.gender)
                        val partnerGender = GraphCycleValidator.oppositeBiologicalGender(anchorGender)
                            ?: return Result.failure(
                                IllegalArgumentException("Set ${anchorPerson.fullName}'s gender to Male or Female first.")
                            )
                        val cycleCheck = GraphCycleValidator.validateParentChildLink(
                            listOf(anchorPerson.id), existingPerson.id, existingUnions
                        )
                        if (cycleCheck is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(cycleCheck.reason))
                        }
                        val batch = db.batch()
                        val partnerRef = treeRef.collection("persons").document()
                        batch.set(partnerRef, buildAutoCoParent(coParentFullName.trim(), partnerGender, anchorPerson.generationHint))
                        val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                            anchorPerson.id, anchorGender, partnerRef.id, partnerGender
                        )
                        val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, existingUnions)
                        if (existingSoloUnion != null) {
                            batch.update(
                                treeRef.collection("unions").document(existingSoloUnion.id),
                                mapOf(
                                    "partnerAId" to pA,
                                    "partnerBId" to pB,
                                    "childIds" to (existingSoloUnion.childIds + existingPerson.id).distinct().take(30),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                treeRef.collection("unions").document(),
                                buildUnionCreateMap(tree.id, tree.memberUids, pA, pB, listOf(existingPerson.id), "", uid)
                            )
                        }
                        batch.commit().await()
                    } else {
                        return Result.failure(
                            IllegalArgumentException(
                                "${anchorPerson.fullName} must have an opposite-gender partner before linking a child."
                            )
                        )
                    }
                }
                AddRelativeRelation.PARENT -> {
                    val parentGender = Gender.fromRaw(existingPerson.gender)
                    val parentCheck = GraphCycleValidator.validateAddParent(anchorPerson, parentGender, existingUnions, personById)
                    if (parentCheck is GraphValidationResult.Rejected) {
                        return Result.failure(IllegalArgumentException(parentCheck.reason))
                    }
                    val cycleCheck = GraphCycleValidator.validateParentChildLink(listOf(existingPerson.id), anchorPerson.id, existingUnions)
                    if (cycleCheck is GraphValidationResult.Rejected) {
                        return Result.failure(IllegalArgumentException(cycleCheck.reason))
                    }

                    val existingParentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, existingUnions)
                    if (existingParentUnion != null) {
                        val otherId = existingParentUnion.partnerAId.ifBlank { existingParentUnion.partnerBId }
                        val unionCheck = GraphCycleValidator.validateUnion(otherId, existingPerson.id, existingUnions, personById)
                        if (unionCheck is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(unionCheck.reason))
                        }
                        val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                            otherId, Gender.fromRaw(personById[otherId]?.gender), existingPerson.id, parentGender
                        )
                        treeRef.collection("unions").document(existingParentUnion.id).update(
                            mapOf(
                                "partnerAId" to pA,
                                "partnerBId" to pB,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        // Reuse existingPerson's existing 1M+1F partner union if available so child gets both parents!
                        val existingCoupleUnion = GraphCycleValidator.validPartnerUnionsOf(existingPerson.id, existingUnions, personById)
                            .firstOrNull { u ->
                                GraphCycleValidator.validateParentChildLink(
                                    listOf(u.partnerAId, u.partnerBId), anchorPerson.id, existingUnions
                                ) is GraphValidationResult.Valid
                            }
                        if (existingCoupleUnion != null) {
                            treeRef.collection("unions").document(existingCoupleUnion.id).update(
                                mapOf(
                                    "childIds" to (existingCoupleUnion.childIds + anchorPerson.id).distinct().take(30),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } else {
                            // Auto-create the missing opposite-gender co-parent so anchor has 1 Male + 1 Female parent
                            val coGender = GraphCycleValidator.oppositeBiologicalGender(parentGender)!!
                            val coName = coParentFullName.trim().ifBlank {
                                GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, coGender)
                            }
                            val batch = db.batch()
                            val coRef = treeRef.collection("persons").document()
                            batch.set(coRef, buildAutoCoParent(coName, coGender, anchorPerson.generationHint - 1L))
                            val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                                existingPerson.id, parentGender, coRef.id, coGender
                            )
                            batch.set(
                                treeRef.collection("unions").document(),
                                buildUnionCreateMap(tree.id, tree.memberUids, pA, pB, listOf(anchorPerson.id), "", uid)
                            )
                            batch.commit().await()
                        }
                    }
                }
                AddRelativeRelation.SIBLING -> {
                    val parentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, existingUnions)
                    if (parentUnion != null && GraphCycleValidator.isCompleteTwoParentUnion(parentUnion, personById)) {
                        val cycleCheck = GraphCycleValidator.validateParentChildLink(
                            listOf(parentUnion.partnerAId, parentUnion.partnerBId), existingPerson.id, existingUnions
                        )
                        if (cycleCheck is GraphValidationResult.Rejected) {
                            return Result.failure(IllegalArgumentException(cycleCheck.reason))
                        }
                        treeRef.collection("unions").document(parentUnion.id).update(
                            mapOf(
                                "childIds" to (parentUnion.childIds + existingPerson.id).distinct().take(30),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        val batch = db.batch()
                        val fatherRef = treeRef.collection("persons").document()
                        val motherRef = treeRef.collection("persons").document()
                        batch.set(
                            fatherRef,
                            buildAutoCoParent(
                                GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.MALE),
                                Gender.MALE,
                                anchorPerson.generationHint - 1L
                            )
                        )
                        batch.set(
                            motherRef,
                            buildAutoCoParent(
                                GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.FEMALE),
                                Gender.FEMALE,
                                anchorPerson.generationHint - 1L
                            )
                        )
                        batch.set(
                            treeRef.collection("unions").document(),
                            buildUnionCreateMap(
                                tree.id, tree.memberUids, fatherRef.id, motherRef.id,
                                listOf(anchorPerson.id, existingPerson.id), "", uid
                            )
                        )
                        batch.commit().await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Optimistic Concurrency Update using Firestore Transaction on `rowVersion`.
     * Surfaces VersionConflict (409 equivalent) if another relative edited concurrently!
     */
    suspend fun updatePersonWithOptimisticLock(
        tree: FamilyTree,
        draft: PersonNode,
        expectedRowVersion: Long,
        forceOverride: Boolean = false
    ): SavePersonResult {
        val path = "trees/${tree.id}/persons/${draft.id}"
        return try {
            requireUserId()
            require(draft.id.isNotBlank()) { "Person ID required." }
            require(draft.fullName.trim().isNotBlank()) { "Name is required." }

            val docRef = db.collection("trees").document(tree.id)
                .collection("persons").document(draft.id)
            val (lat, lng) = CityCatalog.resolveCoordinates(draft.city)

            var detectedConflict: VersionConflict? = null

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val serverNode = snap.toObject(PersonNode::class.java)
                    ?: throw IllegalStateException("Person node no longer exists.")
                val currentVersion = serverNode.rowVersion
                if (!forceOverride && currentVersion != expectedRowVersion) {
                    detectedConflict = VersionConflict(
                        personId = draft.id,
                        localDraft = draft,
                        serverLatest = serverNode
                    )
                    return@runTransaction
                }

                val updatePayload = mutableMapOf<String, Any?>(
                    "fullName" to draft.fullName.trim().take(100),
                    "nickname" to draft.nickname.trim().take(60),
                    "gender" to draft.gender,
                    "birthYear" to draft.birthYear.coerceIn(0L, 2100L),
                    "birthDateIso" to draft.birthDateIso.trim().take(20),
                    "deceased" to draft.deceased,
                    "deathDateIso" to draft.deathDateIso.trim().take(20),
                    "lunarTithi" to draft.lunarTithi.trim().take(60),
                    "city" to draft.city.trim().take(80),
                    "cityLat" to lat,
                    "cityLng" to lng,
                    "bio" to draft.bio.trim().take(500),
                    "avatarThumbBase64" to draft.avatarThumbBase64?.take(65000),
                    "contactNote" to draft.contactNote.trim().take(80),
                    "privacyMode" to draft.privacyMode,
                    "sharingCircleIds" to draft.sharingCircleIds.take(20),
                    "rowVersion" to (currentVersion + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                tx.update(docRef, updatePayload)
            }.await()

            detectedConflict?.let { return SavePersonResult.Conflict(it) }

            appendAuditLog(
                tree.id,
                tree.memberUids,
                "UPDATE_PERSON",
                "Updated profile of ${draft.fullName.trim()}",
                draft.id
            )
            SavePersonResult.Saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            SavePersonResult.Failed(e)
        }
    }

    /**
     * Atomic Caretaker Claim Transfer ("This is me").
     * Transfers claimedByUid and caretakerUid to the claiming user and records 24h revoke window.
     */
    suspend fun claimPersonNode(tree: FamilyTree, person: PersonNode): Result<Unit> {
        val path = "trees/${tree.id}/persons/${person.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("trees").document(tree.id)
                .collection("persons").document(person.id)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existingClaimed = snap.getString("claimedByUid").orEmpty()
                if (existingClaimed.isNotBlank()) {
                    throw IllegalStateException("This profile has already been claimed.")
                }
                val prevCaretaker = snap.getString("caretakerUid").orEmpty()
                val currVer = snap.getLong("rowVersion") ?: 1L
                tx.update(
                    docRef,
                    mapOf(
                        "claimedByUid" to uid,
                        "caretakerUid" to uid,
                        "previousCaretakerUid" to prevCaretaker,
                        "claimedAtMillis" to System.currentTimeMillis(),
                        "rowVersion" to (currVer + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            appendAuditLog(
                tree.id,
                tree.memberUids,
                "CLAIM_NODE",
                "${currentActorName()} claimed ${person.fullName} (24h revoke active)",
                person.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * 24-Hour Revoke Guardrail: previous caretaker reverts an erroneous claim.
     */
    suspend fun revokePersonClaim(tree: FamilyTree, person: PersonNode): Result<Unit> {
        val path = "trees/${tree.id}/persons/${person.id}"
        return try {
            val uid = requireUserId()
            require(person.previousCaretakerUid == uid) { "Only the previous caretaker can revert this claim." }
            require(person.withinRevokeWindow()) { "The 24-hour revoke window has expired." }

            val docRef = db.collection("trees").document(tree.id)
                .collection("persons").document(person.id)
            docRef.update(
                mapOf(
                    "claimedByUid" to "",
                    "caretakerUid" to uid,
                    "previousCaretakerUid" to "",
                    "claimedAtMillis" to 0L,
                    "rowVersion" to (person.rowVersion + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditLog(
                tree.id,
                tree.memberUids,
                "REVOKE_CLAIM",
                "Reverted claim on ${person.fullName} within 24h guardrail",
                person.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomic Transactional Duplicate Node Merge:
     * Consolidates unions & metadata from duplicateNode into primaryNode and removes duplicateNode.
     */
    suspend fun mergeDuplicateNodes(
        tree: FamilyTree,
        primaryNode: PersonNode,
        duplicateNode: PersonNode,
        unions: List<UnionEdge>
    ): Result<Unit> {
        val path = "trees/${tree.id}/persons/${duplicateNode.id}"
        return try {
            requireUserId()
            require(primaryNode.id != duplicateNode.id) { "Select two different profiles to merge." }
            val treeRef = db.collection("trees").document(tree.id)
            val batch = db.batch()

            // Rewire all unions referencing duplicateNode -> primaryNode
            for (u in unions) {
                val touchesA = u.partnerAId == duplicateNode.id
                val touchesB = u.partnerBId == duplicateNode.id
                val touchesChild = duplicateNode.id in u.childIds
                if (touchesA || touchesB || touchesChild) {
                    val newA = if (touchesA) primaryNode.id else u.partnerAId
                    val newB = if (touchesB) primaryNode.id else u.partnerBId
                    val newChildren = u.childIds.map { if (it == duplicateNode.id) primaryNode.id else it }.distinct()
                    if (newA == newB && newChildren.isEmpty()) {
                        batch.delete(treeRef.collection("unions").document(u.id))
                    } else {
                        batch.update(
                            treeRef.collection("unions").document(u.id),
                            mapOf(
                                "partnerAId" to newA,
                                "partnerBId" to if (newB == newA) "" else newB,
                                "childIds" to newChildren.take(30),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            // Fill missing fields on primary from duplicate
            val mergedBio = primaryNode.bio.ifBlank { duplicateNode.bio }
            val mergedCity = primaryNode.city.ifBlank { duplicateNode.city }
            val mergedBirthYear = if (primaryNode.birthYear > 0L) primaryNode.birthYear else duplicateNode.birthYear
            batch.update(
                treeRef.collection("persons").document(primaryNode.id),
                mapOf(
                    "bio" to mergedBio.take(500),
                    "city" to mergedCity.take(80),
                    "birthYear" to mergedBirthYear,
                    "rowVersion" to (primaryNode.rowVersion + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(treeRef.collection("persons").document(duplicateNode.id))
            batch.commit().await()

            appendAuditLog(
                tree.id,
                tree.memberUids,
                "MERGE_NODES",
                "Merged duplicate '${duplicateNode.fullName}' into '${primaryNode.fullName}'",
                primaryNode.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePersonNode(
        tree: FamilyTree,
        person: PersonNode,
        unions: List<UnionEdge>
    ): Result<Unit> {
        val path = "trees/${tree.id}/persons/${person.id}"
        return try {
            val uid = requireUserId()
            require(person.id.isNotBlank()) { "Person ID is required." }
            require(person.caretakerUid == uid || person.createdByUid == uid) {
                "Only the caretaker or creator of this profile can delete it."
            }

            val treeRef = db.collection("trees").document(tree.id)
            val batch = db.batch()

            // Cleanly update or remove any unions referencing this person
            for (u in unions) {
                val touchesA = u.partnerAId == person.id
                val touchesB = u.partnerBId == person.id
                val touchesChild = person.id in u.childIds
                if (!touchesA && !touchesB && !touchesChild) continue

                val remainingChildren = u.childIds.filterNot { it == person.id }
                val unionDoc = treeRef.collection("unions").document(u.id)

                if (touchesA || touchesB) {
                    val otherPartner = if (touchesA) u.partnerBId else u.partnerAId
                    if (otherPartner.isBlank() || remainingChildren.isEmpty()) {
                        batch.delete(unionDoc)
                    } else {
                        batch.update(
                            unionDoc,
                            mapOf(
                                "partnerAId" to otherPartner,
                                "partnerBId" to "",
                                "childIds" to remainingChildren.take(30),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    if (u.partnerBId.isBlank() && remainingChildren.isEmpty()) {
                        batch.delete(unionDoc)
                    } else {
                        batch.update(
                            unionDoc,
                            mapOf(
                                "childIds" to remainingChildren.take(30),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            batch.delete(treeRef.collection("persons").document(person.id))
            batch.commit().await()

            appendAuditLog(
                tree.id,
                tree.memberUids,
                "UPDATE_PERSON",
                "Removed '${person.fullName}' from the family tree",
                person.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun consolidateSingleParentUnions(
        tree: FamilyTree,
        merges: List<GraphCycleValidator.SingleParentUnionMerge>
    ): Result<Unit> {
        if (merges.isEmpty()) return Result.success(Unit)
        val path = "trees/${tree.id}/unions"
        return try {
            requireUserId()
            val treeRef = db.collection("trees").document(tree.id)
            val batch = db.batch()
            for (merge in merges) {
                batch.update(
                    treeRef.collection("unions").document(merge.targetCoupleUnion.id),
                    mapOf(
                        "childIds" to merge.mergedChildIds.distinct().take(30),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                for (redundantId in merge.redundantSingleUnionIds) {
                    if (redundantId.isNotBlank() && redundantId != merge.targetCoupleUnion.id) {
                        batch.delete(treeRef.collection("unions").document(redundantId))
                    }
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun appendAuditLog(
        treeId: String,
        memberUids: List<String>,
        actionType: String,
        summary: String,
        targetPersonId: String = ""
    ) {
        val uid = auth.currentUser?.uid ?: return
        val path = "trees/$treeId/auditLogs"
        try {
            db.collection("trees").document(treeId).collection("auditLogs").document().set(
                mapOf(
                    "treeId" to treeId,
                    "memberUids" to memberUids.take(50),
                    "actorUid" to uid,
                    "actorName" to currentActorName(),
                    "actionType" to actionType,
                    "summary" to summary.take(240),
                    "targetPersonId" to targetPersonId.take(128),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun buildPersonCreateMap(
        treeId: String,
        memberUids: List<String>,
        fullName: String,
        nickname: String,
        gender: Gender,
        birthYear: Long,
        birthDateIso: String,
        deceased: Boolean,
        deathDateIso: String,
        lunarTithi: String,
        city: String,
        cityLat: Double,
        cityLng: Double,
        bio: String,
        avatarColorHex: String,
        avatarThumbBase64: String?,
        contactNote: String,
        privacyMode: PrivacyMode,
        createdByUid: String,
        caretakerUid: String,
        claimedByUid: String,
        claimedAtMillis: Long,
        inviteCode: String,
        generationHint: Long
    ): Map<String, Any> = mapOf(
        "treeId" to treeId,
        "memberUids" to memberUids.take(50),
        "fullName" to fullName,
        "nickname" to nickname,
        "gender" to gender.name,
        "birthYear" to birthYear,
        "birthDateIso" to birthDateIso,
        "deceased" to deceased,
        "deathDateIso" to deathDateIso,
        "lunarTithi" to lunarTithi,
        "city" to city,
        "cityLat" to cityLat,
        "cityLng" to cityLng,
        "bio" to bio,
        "avatarColorHex" to avatarColorHex,
        "avatarThumbBase64" to avatarThumbBase64,
        "contactNote" to contactNote,
        "privacyMode" to privacyMode.name,
        "sharingCircleIds" to emptyList<String>(),
        "createdByUid" to createdByUid,
        "caretakerUid" to caretakerUid,
        "claimedByUid" to claimedByUid,
        "previousCaretakerUid" to "",
        "claimedAtMillis" to claimedAtMillis,
        "inviteCode" to inviteCode,
        "generationHint" to generationHint,
        "rowVersion" to 1L,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null } as Map<String, Any>

    private fun buildUnionCreateMap(
        treeId: String,
        memberUids: List<String>,
        partnerAId: String,
        partnerBId: String,
        childIds: List<String>,
        anniversaryIso: String,
        createdByUid: String
    ): Map<String, Any> = mapOf(
        "treeId" to treeId,
        "memberUids" to memberUids.take(50),
        "partnerAId" to partnerAId,
        "partnerBId" to partnerBId,
        "childIds" to childIds.take(30),
        "anniversaryIso" to anniversaryIso,
        "unionType" to UnionType.MARRIED.name,
        "createdByUid" to createdByUid,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
