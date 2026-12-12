package com.example.data

import com.example.domain.AlbumCategory
import com.example.domain.ClaimRequest
import com.example.domain.ClaimStatus
import com.example.domain.DuplicateAndPanchangaEngine
import com.example.domain.FamilyMemory
import com.example.domain.FamilyTree
import com.example.domain.PersonNode
import com.example.domain.SharingCircle
import com.example.domain.StoryStatus
import com.example.domain.VoiceStory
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

class KinRootMediaRepository(
    private val db: FirebaseFirestore,
    private val treeRepo: KinRootTreeRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentActorName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }?.take(80) ?: "Family Member"

    fun observeMemories(treeId: String, userId: String): Flow<List<FamilyMemory>> = flow {
        val path = "trees/$treeId/memories"
        emitAll(
            db.collection("trees").document(treeId).collection("memories")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FamilyMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeVoiceStories(treeId: String, userId: String): Flow<List<VoiceStory>> = flow {
        val path = "trees/$treeId/voiceStories"
        emitAll(
            db.collection("trees").document(treeId).collection("voiceStories")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VoiceStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeSharingCircles(treeId: String, userId: String): Flow<List<SharingCircle>> = flow {
        val path = "trees/$treeId/sharingCircles"
        emitAll(
            db.collection("trees").document(treeId).collection("sharingCircles")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SharingCircle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name }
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

    fun observeClaimRequests(treeId: String, userId: String): Flow<List<ClaimRequest>> = flow {
        val path = "trees/$treeId/claimRequests"
        emitAll(
            db.collection("trees").document(treeId).collection("claimRequests")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ClaimRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun addMemory(
        tree: FamilyTree,
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String = ""
    ): Result<Unit> {
        val path = "trees/${tree.id}/memories"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Memory title is required." }
            val tithi = DuplicateAndPanchangaEngine.computePanchangaTithi(eventDateIso.trim())
            val docRef = db.collection("trees").document(tree.id).collection("memories").document()
            docRef.set(
                mapOf(
                    "treeId" to tree.id,
                    "memberUids" to tree.memberUids.take(50),
                    "title" to cleanTitle,
                    "caption" to caption.trim().take(500),
                    "albumCategory" to category.name,
                    "eventDateIso" to eventDateIso.trim().take(20),
                    "lunarTithi" to tithi.take(60),
                    "photoThumbBase64" to photoThumbBase64.take(120_000),
                    "taggedPersonIds" to taggedPersonIds.distinct().take(25),
                    "sharingCircleId" to sharingCircleId.take(128),
                    "createdByUid" to uid,
                    "createdByName" to currentActorName(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            treeRepo.appendAuditLog(
                tree.id,
                tree.memberUids,
                "ADD_MEMORY",
                "Shared memory '$cleanTitle' with ${taggedPersonIds.size} face tags"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        tree: FamilyTree,
        memory: FamilyMemory,
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String = ""
    ): Result<Unit> {
        val path = "trees/${tree.id}/memories/${memory.id}"
        return try {
            requireUserId()
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Memory title is required." }
            val cleanDate = eventDateIso.trim().take(20)
            val tithi = DuplicateAndPanchangaEngine.computePanchangaTithi(cleanDate)
            db.collection("trees").document(tree.id)
                .collection("memories").document(memory.id)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "caption" to caption.trim().take(500),
                        "albumCategory" to category.name,
                        "eventDateIso" to cleanDate,
                        "lunarTithi" to tithi.take(60),
                        "photoThumbBase64" to photoThumbBase64.take(120_000),
                        "taggedPersonIds" to taggedPersonIds.distinct().take(25),
                        "sharingCircleId" to sharingCircleId.take(128),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            treeRepo.appendAuditLog(
                tree.id,
                tree.memberUids,
                "UPDATE_MEMORY",
                "Updated memory '$cleanTitle'"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(
        tree: FamilyTree,
        memory: FamilyMemory
    ): Result<Unit> {
        val path = "trees/${tree.id}/memories/${memory.id}"
        return try {
            requireUserId()
            db.collection("trees").document(tree.id)
                .collection("memories").document(memory.id)
                .delete()
                .await()
            treeRepo.appendAuditLog(
                tree.id,
                tree.memberUids,
                "DELETE_MEMORY",
                "Deleted memory '${memory.title.take(100)}'"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createVoiceStory(
        tree: FamilyTree,
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ): Result<Unit> {
        val path = "trees/${tree.id}/voiceStories"
        return try {
            val uid = requireUserId()
            val cleanPrompt = promptText.trim().take(240)
            val cleanTitle = storyTitle.trim().ifBlank { cleanPrompt.take(60) }.take(120)
            require(cleanPrompt.isNotBlank()) { "Prompt text is required." }
            val docRef = db.collection("trees").document(tree.id).collection("voiceStories").document()
            docRef.set(
                mapOf(
                    "treeId" to tree.id,
                    "memberUids" to tree.memberUids.take(50),
                    "promptText" to cleanPrompt,
                    "storyTitle" to cleanTitle,
                    "subjectPersonId" to subject.id,
                    "subjectPersonName" to subject.fullName.take(100),
                    "status" to status.name,
                    "durationSec" to durationSec.coerceIn(0L, 3600L),
                    "audioBase64" to audioBase64.take(350_000),
                    "transcriptNote" to transcriptNote.trim().take(500),
                    "createdByUid" to uid,
                    "createdByName" to currentActorName(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            treeRepo.appendAuditLog(
                tree.id,
                tree.memberUids,
                "ADD_STORY",
                if (status == StoryStatus.RECORDED) {
                    "Recorded voice story '$cleanTitle' for ${subject.fullName}"
                } else {
                    "Sent Ask-an-Elder prompt to ${subject.fullName}"
                },
                subject.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun attachRecordingToPrompt(
        tree: FamilyTree,
        story: VoiceStory,
        storyTitle: String,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ): Result<Unit> {
        val path = "trees/${tree.id}/voiceStories/${story.id}"
        return try {
            requireUserId()
            db.collection("trees").document(tree.id)
                .collection("voiceStories").document(story.id)
                .update(
                    mapOf(
                        "status" to StoryStatus.RECORDED.name,
                        "storyTitle" to storyTitle.trim().ifBlank { story.storyTitle }.take(120),
                        "durationSec" to durationSec.coerceIn(1L, 3600L),
                        "audioBase64" to audioBase64.take(350_000),
                        "transcriptNote" to transcriptNote.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVoiceStory(
        tree: FamilyTree,
        story: VoiceStory,
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ): Result<Unit> {
        val path = "trees/${tree.id}/voiceStories/${story.id}"
        return try {
            requireUserId()
            val cleanPrompt = promptText.trim().take(240)
            require(cleanPrompt.isNotBlank()) { "Prompt text is required." }
            val cleanTitle = storyTitle.trim().ifBlank { cleanPrompt.take(60) }.take(120)
            db.collection("trees").document(tree.id)
                .collection("voiceStories").document(story.id)
                .update(
                    mapOf(
                        "promptText" to cleanPrompt,
                        "storyTitle" to cleanTitle,
                        "subjectPersonId" to subject.id,
                        "subjectPersonName" to subject.fullName.take(100),
                        "status" to status.name,
                        "durationSec" to durationSec.coerceIn(0L, 3600L),
                        "audioBase64" to audioBase64.take(350_000),
                        "transcriptNote" to transcriptNote.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            treeRepo.appendAuditLog(
                tree.id,
                tree.memberUids,
                "UPDATE_STORY",
                "Updated voice story '$cleanTitle' for ${subject.fullName}",
                subject.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVoiceStory(
        tree: FamilyTree,
        story: VoiceStory
    ): Result<Unit> {
        val path = "trees/${tree.id}/voiceStories/${story.id}"
        return try {
            requireUserId()
            db.collection("trees").document(tree.id)
                .collection("voiceStories").document(story.id)
                .delete()
                .await()
            treeRepo.appendAuditLog(
                tree.id,
                tree.memberUids,
                "DELETE_STORY",
                "Deleted voice story '${story.storyTitle.take(100)}'",
                story.subjectPersonId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createSharingCircle(
        tree: FamilyTree,
        name: String,
        description: String,
        personIds: List<String>
    ): Result<Unit> {
        val path = "trees/${tree.id}/sharingCircles"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotBlank()) { "Circle name is required." }
            db.collection("trees").document(tree.id).collection("sharingCircles").document().set(
                mapOf(
                    "treeId" to tree.id,
                    "memberUids" to tree.memberUids.take(50),
                    "name" to cleanName,
                    "description" to description.trim().take(200),
                    "personIds" to personIds.distinct().take(50),
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitClaimRequest(
        tree: FamilyTree,
        person: PersonNode,
        message: String
    ): Result<Unit> {
        val path = "trees/${tree.id}/claimRequests"
        return try {
            val uid = requireUserId()
            db.collection("trees").document(tree.id).collection("claimRequests").document().set(
                mapOf(
                    "treeId" to tree.id,
                    "memberUids" to tree.memberUids.take(50),
                    "personId" to person.id,
                    "personName" to person.fullName.take(100),
                    "requesterUid" to uid,
                    "requesterName" to currentActorName(),
                    "caretakerUid" to person.caretakerUid,
                    "message" to message.trim().take(240),
                    "status" to ClaimStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveClaimRequest(
        tree: FamilyTree,
        request: ClaimRequest,
        person: PersonNode?,
        approve: Boolean
    ): Result<Unit> {
        val path = "trees/${tree.id}/claimRequests/${request.id}"
        return try {
            requireUserId()
            val treeRef = db.collection("trees").document(tree.id)
            val batch = db.batch()
            val newStatus = if (approve) ClaimStatus.APPROVED.name else ClaimStatus.REJECTED.name
            batch.update(
                treeRef.collection("claimRequests").document(request.id),
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
            )
            if (approve && person != null && person.claimedByUid.isBlank()) {
                batch.update(
                    treeRef.collection("persons").document(person.id),
                    mapOf(
                        "claimedByUid" to request.requesterUid,
                        "caretakerUid" to request.requesterUid,
                        "previousCaretakerUid" to person.caretakerUid,
                        "claimedAtMillis" to System.currentTimeMillis(),
                        "rowVersion" to (person.rowVersion + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            if (approve) {
                treeRepo.appendAuditLog(
                    tree.id,
                    tree.memberUids,
                    "CLAIM_NODE",
                    "Approved ${request.requesterName}'s claim on ${request.personName}",
                    request.personId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
