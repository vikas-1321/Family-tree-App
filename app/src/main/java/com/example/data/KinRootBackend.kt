package com.example.data

import com.example.domain.AddRelativeRelation
import com.example.domain.AlbumCategory
import com.example.domain.AuditLog
import com.example.domain.CityCatalog
import com.example.domain.ClaimRequest
import com.example.domain.ClaimStatus
import com.example.domain.DuplicateAndPanchangaEngine
import com.example.domain.FamilyMemory
import com.example.domain.FamilyTree
import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.GraphValidationResult
import com.example.domain.KinshipPack
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.SharingCircle
import com.example.domain.StoryStatus
import com.example.domain.UnionEdge
import com.example.domain.UnionType
import com.example.domain.UserSettings
import com.example.domain.VoiceStory
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

interface KinRootBackend {
    fun observeUserSettings(userId: String): Flow<UserSettings?>
    suspend fun ensureUserSettings(displayName: String, email: String?): Result<Unit>
    suspend fun updateUserPreferences(
        kinshipPack: KinshipPack? = null,
        activeTreeId: String? = null,
        homeCity: String? = null
    ): Result<Unit>

    fun observeUserTrees(userId: String): Flow<List<FamilyTree>>
    suspend fun createFamilyTree(
        familyName: String,
        selfName: String,
        selfGender: Gender,
        selfBirthYear: Long,
        selfCity: String,
        kinshipPack: KinshipPack
    ): Result<String>

    suspend fun createSeededFamilyTree(
        familyName: String,
        kinshipPack: KinshipPack,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ): Result<String>

    suspend fun syncSeededRelativesToTree(
        tree: FamilyTree,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ): Result<Int>

    suspend fun joinTreeByCode(rawCode: String): Result<String>
    suspend fun updateTreeKinshipPack(treeId: String, pack: KinshipPack): Result<Unit>
    suspend fun syncTreeMembersToSubcollections(tree: FamilyTree): Result<Unit>

    fun observePersons(treeId: String, userId: String): Flow<List<PersonNode>>
    fun observeUnions(treeId: String, userId: String): Flow<List<UnionEdge>>
    fun observeAuditLogs(treeId: String, userId: String): Flow<List<AuditLog>>
    fun observeMemories(treeId: String, userId: String): Flow<List<FamilyMemory>>
    fun observeVoiceStories(treeId: String, userId: String): Flow<List<VoiceStory>>
    fun observeSharingCircles(treeId: String, userId: String): Flow<List<SharingCircle>>
    fun observeClaimRequests(treeId: String, userId: String): Flow<List<ClaimRequest>>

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
    ): Result<String>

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
    ): Result<Unit>

    suspend fun updatePersonWithOptimisticLock(
        tree: FamilyTree,
        draft: PersonNode,
        expectedRowVersion: Long,
        forceOverride: Boolean = false
    ): SavePersonResult

    suspend fun claimPersonNode(tree: FamilyTree, person: PersonNode): Result<Unit>
    suspend fun revokePersonClaim(tree: FamilyTree, person: PersonNode): Result<Unit>
    suspend fun mergeDuplicateNodes(
        tree: FamilyTree,
        primaryNode: PersonNode,
        duplicateNode: PersonNode,
        unions: List<UnionEdge>
    ): Result<Unit>

    suspend fun deletePersonNode(
        tree: FamilyTree,
        person: PersonNode,
        unions: List<UnionEdge>
    ): Result<Unit>

    suspend fun addMemory(
        tree: FamilyTree,
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String = ""
    ): Result<Unit>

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
    ): Result<Unit>

    suspend fun deleteMemory(
        tree: FamilyTree,
        memory: FamilyMemory
    ): Result<Unit>

    suspend fun createVoiceStory(
        tree: FamilyTree,
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ): Result<Unit>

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
    ): Result<Unit>

    suspend fun deleteVoiceStory(
        tree: FamilyTree,
        story: VoiceStory
    ): Result<Unit>

    suspend fun attachRecordingToPrompt(
        tree: FamilyTree,
        story: VoiceStory,
        storyTitle: String,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ): Result<Unit>

    suspend fun createSharingCircle(
        tree: FamilyTree,
        name: String,
        description: String,
        personIds: List<String>
    ): Result<Unit>

    suspend fun submitClaimRequest(
        tree: FamilyTree,
        person: PersonNode,
        message: String
    ): Result<Unit>

    suspend fun resolveClaimRequest(
        tree: FamilyTree,
        request: ClaimRequest,
        person: PersonNode?,
        approve: Boolean
    ): Result<Unit>

    suspend fun hasAnyCloudTrees(userId: String): Boolean = true

    suspend fun uploadLocalSnapshotToCloud(snapshot: LocalKinRootSnapshot): Result<String> =
        Result.failure(UnsupportedOperationException("Cloud upload requires signing in with Google."))

    suspend fun consolidateSingleParentUnions(
        tree: FamilyTree,
        merges: List<GraphCycleValidator.SingleParentUnionMerge>
    ): Result<Unit> = Result.success(Unit)
}

/**
 * Authenticated Firebase Firestore backend adapter.
 */
class FirestoreKinRootBackend(
    private val treeRepo: KinRootTreeRepository,
    private val mediaRepo: KinRootMediaRepository
) : KinRootBackend {
    override fun observeUserSettings(userId: String) = treeRepo.observeUserSettings(userId)
    override suspend fun ensureUserSettings(displayName: String, email: String?) =
        treeRepo.ensureUserSettings(displayName, email)
    override suspend fun updateUserPreferences(kinshipPack: KinshipPack?, activeTreeId: String?, homeCity: String?) =
        treeRepo.updateUserPreferences(kinshipPack, activeTreeId, homeCity)

    override fun observeUserTrees(userId: String) = treeRepo.observeUserTrees(userId)
    override suspend fun createFamilyTree(
        familyName: String, selfName: String, selfGender: Gender,
        selfBirthYear: Long, selfCity: String, kinshipPack: KinshipPack
    ) = treeRepo.createFamilyTree(familyName, selfName, selfGender, selfBirthYear, selfCity, kinshipPack)

    override suspend fun createSeededFamilyTree(
        familyName: String,
        kinshipPack: KinshipPack,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ) = treeRepo.createSeededFamilyTree(familyName, kinshipPack, seedPersonId, seedPersons, seedUnions)

    override suspend fun syncSeededRelativesToTree(
        tree: FamilyTree,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ) = treeRepo.syncSeededRelativesToTree(tree, seedPersonId, seedPersons, seedUnions)

    override suspend fun joinTreeByCode(rawCode: String) = treeRepo.joinTreeByCode(rawCode)
    override suspend fun updateTreeKinshipPack(treeId: String, pack: KinshipPack) =
        treeRepo.updateTreeKinshipPack(treeId, pack)
    override suspend fun syncTreeMembersToSubcollections(tree: FamilyTree) =
        treeRepo.syncTreeMembersToSubcollections(tree)

    override fun observePersons(treeId: String, userId: String) = treeRepo.observePersons(treeId, userId)
    override fun observeUnions(treeId: String, userId: String) = treeRepo.observeUnions(treeId, userId)
    override fun observeAuditLogs(treeId: String, userId: String) = treeRepo.observeAuditLogs(treeId, userId)
    override fun observeMemories(treeId: String, userId: String) = mediaRepo.observeMemories(treeId, userId)
    override fun observeVoiceStories(treeId: String, userId: String) = mediaRepo.observeVoiceStories(treeId, userId)
    override fun observeSharingCircles(treeId: String, userId: String) = mediaRepo.observeSharingCircles(treeId, userId)
    override fun observeClaimRequests(treeId: String, userId: String) = mediaRepo.observeClaimRequests(treeId, userId)

    override suspend fun addRelative(
        tree: FamilyTree, anchorPerson: PersonNode, relation: AddRelativeRelation,
        fullName: String, nickname: String, gender: Gender, birthYear: Long,
        birthDateIso: String, deceased: Boolean, deathDateIso: String, lunarTithi: String,
        city: String, bio: String, contactNote: String, privacyMode: PrivacyMode,
        avatarThumbBase64: String?, anniversaryIso: String, existingUnions: List<UnionEdge>,
        existingPersons: List<PersonNode>, coParentFullName: String, targetUnionId: String?,
        existingCoParentId: String?
    ) = treeRepo.addRelative(
        tree, anchorPerson, relation, fullName, nickname, gender, birthYear,
        birthDateIso, deceased, deathDateIso, lunarTithi, city, bio, contactNote,
        privacyMode, avatarThumbBase64, anniversaryIso, existingUnions,
        existingPersons, coParentFullName, targetUnionId, existingCoParentId
    )

    override suspend fun linkExistingRelative(
        tree: FamilyTree, anchorPerson: PersonNode, existingPerson: PersonNode,
        relation: AddRelativeRelation, existingUnions: List<UnionEdge>,
        existingPersons: List<PersonNode>, coParentFullName: String, targetUnionId: String?,
        existingCoParentId: String?
    ) = treeRepo.linkExistingRelative(
        tree, anchorPerson, existingPerson, relation, existingUnions,
        existingPersons, coParentFullName, targetUnionId, existingCoParentId
    )

    override suspend fun updatePersonWithOptimisticLock(
        tree: FamilyTree, draft: PersonNode, expectedRowVersion: Long, forceOverride: Boolean
    ) = treeRepo.updatePersonWithOptimisticLock(tree, draft, expectedRowVersion, forceOverride)

    override suspend fun claimPersonNode(tree: FamilyTree, person: PersonNode) =
        treeRepo.claimPersonNode(tree, person)
    override suspend fun revokePersonClaim(tree: FamilyTree, person: PersonNode) =
        treeRepo.revokePersonClaim(tree, person)
    override suspend fun mergeDuplicateNodes(
        tree: FamilyTree, primaryNode: PersonNode, duplicateNode: PersonNode, unions: List<UnionEdge>
    ) = treeRepo.mergeDuplicateNodes(tree, primaryNode, duplicateNode, unions)

    override suspend fun deletePersonNode(
        tree: FamilyTree, person: PersonNode, unions: List<UnionEdge>
    ) = treeRepo.deletePersonNode(tree, person, unions)

    override suspend fun addMemory(
        tree: FamilyTree, title: String, caption: String, category: AlbumCategory,
        eventDateIso: String, photoThumbBase64: String, taggedPersonIds: List<String>,
        sharingCircleId: String
    ) = mediaRepo.addMemory(tree, title, caption, category, eventDateIso, photoThumbBase64, taggedPersonIds, sharingCircleId)

    override suspend fun updateMemory(
        tree: FamilyTree, memory: FamilyMemory, title: String, caption: String,
        category: AlbumCategory, eventDateIso: String, photoThumbBase64: String,
        taggedPersonIds: List<String>, sharingCircleId: String
    ) = mediaRepo.updateMemory(tree, memory, title, caption, category, eventDateIso, photoThumbBase64, taggedPersonIds, sharingCircleId)

    override suspend fun deleteMemory(tree: FamilyTree, memory: FamilyMemory) =
        mediaRepo.deleteMemory(tree, memory)

    override suspend fun createVoiceStory(
        tree: FamilyTree, subject: PersonNode, promptText: String, storyTitle: String,
        status: StoryStatus, durationSec: Long, audioBase64: String, transcriptNote: String
    ) = mediaRepo.createVoiceStory(tree, subject, promptText, storyTitle, status, durationSec, audioBase64, transcriptNote)

    override suspend fun updateVoiceStory(
        tree: FamilyTree, story: VoiceStory, subject: PersonNode, promptText: String,
        storyTitle: String, status: StoryStatus, durationSec: Long, audioBase64: String,
        transcriptNote: String
    ) = mediaRepo.updateVoiceStory(tree, story, subject, promptText, storyTitle, status, durationSec, audioBase64, transcriptNote)

    override suspend fun deleteVoiceStory(tree: FamilyTree, story: VoiceStory) =
        mediaRepo.deleteVoiceStory(tree, story)

    override suspend fun attachRecordingToPrompt(
        tree: FamilyTree, story: VoiceStory, storyTitle: String,
        durationSec: Long, audioBase64: String, transcriptNote: String
    ) = mediaRepo.attachRecordingToPrompt(tree, story, storyTitle, durationSec, audioBase64, transcriptNote)

    override suspend fun createSharingCircle(
        tree: FamilyTree, name: String, description: String, personIds: List<String>
    ) = mediaRepo.createSharingCircle(tree, name, description, personIds)

    override suspend fun submitClaimRequest(tree: FamilyTree, person: PersonNode, message: String) =
        mediaRepo.submitClaimRequest(tree, person, message)

    override suspend fun resolveClaimRequest(
        tree: FamilyTree, request: ClaimRequest, person: PersonNode?, approve: Boolean
    ) = mediaRepo.resolveClaimRequest(tree, request, person, approve)

    override suspend fun hasAnyCloudTrees(userId: String): Boolean =
        treeRepo.hasAnyUserTrees(userId)

    override suspend fun uploadLocalSnapshotToCloud(snapshot: LocalKinRootSnapshot): Result<String> =
        treeRepo.uploadLocalSnapshotToCloud(snapshot)

    override suspend fun consolidateSingleParentUnions(
        tree: FamilyTree,
        merges: List<GraphCycleValidator.SingleParentUnionMerge>
    ): Result<Unit> = treeRepo.consolidateSingleParentUnions(tree, merges)
}

/**
 * Pure on-device local backend used when the user skips Google Sign-In.
 * Makes ZERO Firestore calls while keeping all tree canvas, kinship, media, and governance features interactive.
 */
class LocalKinRootBackend(
    private val localUserId: String = "local_guest_user",
    private val localDisplayName: String = "Guest Explorer",
    private val diskStore: LocalKinRootDiskStore? = null
) : KinRootBackend {

    private val nowTs get() = Timestamp.now()
    private fun nextId(prefix: String) = "${prefix}_${UUID.randomUUID().toString().take(8)}"

    private val settingsFlow = MutableStateFlow<UserSettings?>(
        UserSettings(
            id = localUserId,
            userId = localUserId,
            displayName = localDisplayName,
            kinshipPack = KinshipPack.KANNADA.name,
            homeCity = "Tumakuru",
            activeTreeId = NarasannaFamilyTreeBuilder.DEFAULT_TREE_ID,
            createdAt = nowTs,
            updatedAt = nowTs
        )
    )
    private val treesFlow = MutableStateFlow<List<FamilyTree>>(emptyList())
    private val personsFlow = MutableStateFlow<List<PersonNode>>(emptyList())
    private val unionsFlow = MutableStateFlow<List<UnionEdge>>(emptyList())
    private val memoriesFlow = MutableStateFlow<List<FamilyMemory>>(emptyList())
    private val storiesFlow = MutableStateFlow<List<VoiceStory>>(emptyList())
    private val circlesFlow = MutableStateFlow<List<SharingCircle>>(emptyList())
    private val claimsFlow = MutableStateFlow<List<ClaimRequest>>(emptyList())
    private val auditsFlow = MutableStateFlow<List<AuditLog>>(emptyList())

    init {
        val saved = diskStore?.load()
        if (saved != null && saved.trees.isNotEmpty() && saved.persons.isNotEmpty()) {
            val (effectiveSnapshot, wasPatched) = diskStore.applyHeritagePatchIfNeeded(saved, localUserId)
            settingsFlow.value = effectiveSnapshot.settings ?: settingsFlow.value
            treesFlow.value = effectiveSnapshot.trees
            personsFlow.value = effectiveSnapshot.persons
            unionsFlow.value = effectiveSnapshot.unions
            memoriesFlow.value = effectiveSnapshot.memories
            storiesFlow.value = effectiveSnapshot.stories
            circlesFlow.value = effectiveSnapshot.circles
            claimsFlow.value = effectiveSnapshot.claims
            auditsFlow.value = effectiveSnapshot.audits
            if (wasPatched) {
                persistToDisk()
            }
        } else {
            seedInteractiveLocalHeritageTree()
            persistToDisk()
        }
    }

    fun currentSnapshot(): LocalKinRootSnapshot = LocalKinRootSnapshot(
        dataPatchVersion = LocalKinRootSnapshot.CURRENT_DATA_PATCH_VERSION,
        lastModifiedMillis = System.currentTimeMillis(),
        settings = settingsFlow.value,
        trees = treesFlow.value,
        persons = personsFlow.value,
        unions = unionsFlow.value,
        memories = memoriesFlow.value,
        stories = storiesFlow.value,
        circles = circlesFlow.value,
        claims = claimsFlow.value,
        audits = auditsFlow.value
    )

    private fun persistToDisk() {
        diskStore?.save(currentSnapshot())
    }

    private fun seedInteractiveLocalHeritageTree() {
        val bundle = NarasannaFamilyTreeBuilder.build(
            ownerUid = localUserId,
            treeId = NarasannaFamilyTreeBuilder.DEFAULT_TREE_ID,
            timestamp = nowTs
        )
        treesFlow.value = listOf(bundle.tree)
        personsFlow.value = bundle.persons
        unionsFlow.value = bundle.unions
        storiesFlow.value = bundle.stories
        circlesFlow.value = bundle.circles
        auditsFlow.value = bundle.audits
    }

    override fun observeUserSettings(userId: String): Flow<UserSettings?> = settingsFlow

    override suspend fun ensureUserSettings(displayName: String, email: String?): Result<Unit> =
        Result.success(Unit)

    override suspend fun updateUserPreferences(
        kinshipPack: KinshipPack?,
        activeTreeId: String?,
        homeCity: String?
    ): Result<Unit> {
        settingsFlow.update { curr ->
            (curr ?: UserSettings(id = localUserId, userId = localUserId, displayName = localDisplayName)).copy(
                kinshipPack = kinshipPack?.name ?: curr?.kinshipPack ?: KinshipPack.KANNADA.name,
                activeTreeId = activeTreeId ?: curr?.activeTreeId,
                homeCity = homeCity ?: curr?.homeCity.orEmpty(),
                updatedAt = nowTs
            )
        }
        persistToDisk()
        return Result.success(Unit)
    }

    override fun observeUserTrees(userId: String): Flow<List<FamilyTree>> = treesFlow

    override suspend fun createFamilyTree(
        familyName: String,
        selfName: String,
        selfGender: Gender,
        selfBirthYear: Long,
        selfCity: String,
        kinshipPack: KinshipPack
    ): Result<String> {
        val cleanFamily = familyName.trim().ifBlank { "My Family" }.take(80)
        val cleanSelf = selfName.trim().ifBlank { localDisplayName }.take(100)
        val prefix = cleanFamily.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(8).ifBlank { "KIN" }
        val treeCode = "$prefix-${Random.nextInt(1000, 9999)}"
        val treeId = nextId("tree")
        val (lat, lng) = CityCatalog.resolveCoordinates(selfCity)

        val tree = FamilyTree(
            id = treeId,
            ownerUid = localUserId,
            familyName = cleanFamily,
            treeCode = treeCode,
            kinshipPack = kinshipPack.name,
            memberUids = listOf(localUserId),
            createdAt = nowTs,
            updatedAt = nowTs
        )
        val selfPerson = PersonNode(
            id = nextId("person"),
            treeId = treeId,
            memberUids = listOf(localUserId),
            fullName = cleanSelf,
            gender = selfGender.name,
            birthYear = selfBirthYear.coerceIn(0L, 2100L),
            city = selfCity.trim().take(80),
            cityLat = lat,
            cityLng = lng,
            bio = "Founder of the $cleanFamily tree (Local Preview Mode).",
            avatarColorHex = "#3A1961",
            privacyMode = PrivacyMode.TWO_HOPS.name,
            createdByUid = localUserId,
            caretakerUid = localUserId,
            claimedByUid = localUserId,
            claimedAtMillis = System.currentTimeMillis(),
            inviteCode = "INV-${Random.nextInt(10000, 99999)}",
            generationHint = 0L,
            rowVersion = 1L,
            createdAt = nowTs,
            updatedAt = nowTs
        )

        treesFlow.update { it + tree }
        personsFlow.update { it + selfPerson }
        updateUserPreferences(kinshipPack = kinshipPack, activeTreeId = treeId, homeCity = selfCity)
        logLocal(treeId, "CREATE_PERSON", "Created $cleanFamily tree ($treeCode)", selfPerson.id)
        return Result.success(treeId)
    }

    override suspend fun createSeededFamilyTree(
        familyName: String,
        kinshipPack: KinshipPack,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ): Result<String> {
        val cleanFamily = familyName.trim().ifBlank { "Family Tree" }.take(80)
        val prefix = cleanFamily.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(8).ifBlank { "KIN" }
        val treeCode = "$prefix-${Random.nextInt(1000, 9999)}"
        val treeId = nextId("tree")

        val tree = FamilyTree(
            id = treeId,
            ownerUid = localUserId,
            familyName = cleanFamily,
            treeCode = treeCode,
            kinshipPack = kinshipPack.name,
            memberUids = listOf(localUserId),
            createdAt = nowTs,
            updatedAt = nowTs
        )

        val idMap = mutableMapOf<String, String>()
        val clonedPersons = seedPersons.map { p ->
            val newId = nextId("person")
            idMap[p.id] = newId
            val isSeedAnchor = p.id == seedPersonId
            val city = p.city.trim().ifBlank { "Tumakuru" }.take(80)
            val (lat, lng) = if (p.cityLat != 0.0 || p.cityLng != 0.0) {
                p.cityLat to p.cityLng
            } else {
                CityCatalog.resolveCoordinates(city)
            }
            p.copy(
                id = newId,
                treeId = treeId,
                memberUids = listOf(localUserId),
                city = city,
                cityLat = lat,
                cityLng = lng,
                sharingCircleIds = emptyList(),
                createdByUid = localUserId,
                caretakerUid = localUserId,
                claimedByUid = if (isSeedAnchor) localUserId else "",
                claimedAtMillis = if (isSeedAnchor) System.currentTimeMillis() else 0L,
                inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                rowVersion = 1L,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }

        val clonedUnions = seedUnions.mapNotNull { u ->
            val mappedA = idMap[u.partnerAId] ?: return@mapNotNull null
            val mappedB = if (u.partnerBId.isNotBlank()) idMap[u.partnerBId].orEmpty() else ""
            val mappedChildren = u.childIds.mapNotNull { idMap[it] }.distinct()
            u.copy(
                id = nextId("union"),
                treeId = treeId,
                memberUids = listOf(localUserId),
                partnerAId = mappedA,
                partnerBId = mappedB,
                childIds = mappedChildren,
                createdByUid = localUserId,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }

        treesFlow.update { it + tree }
        personsFlow.update { it + clonedPersons }
        unionsFlow.update { it + clonedUnions }
        updateUserPreferences(kinshipPack = kinshipPack, activeTreeId = treeId)
        logLocal(treeId, "CREATE_PERSON", "Created $cleanFamily with ${clonedPersons.size} shared relatives", idMap[seedPersonId].orEmpty())
        return Result.success(treeId)
    }

    override suspend fun syncSeededRelativesToTree(
        tree: FamilyTree,
        seedPersonId: String,
        seedPersons: List<PersonNode>,
        seedUnions: List<UnionEdge>
    ): Result<Int> {
        val existingPersons = personsFlow.value.filter { it.treeId == tree.id }
        val existingUnions = unionsFlow.value.filter { it.treeId == tree.id }.toMutableList()
        val existingByName = existingPersons.associateBy { it.fullName.trim().lowercase(Locale.US) }

        val idMap = mutableMapOf<String, String>()
        val newPersons = mutableListOf<PersonNode>()

        for (p in seedPersons) {
            val match = existingPersons.firstOrNull { it.id == p.id }
                ?: existingByName[p.fullName.trim().lowercase(Locale.US)]
            if (match != null) {
                idMap[p.id] = match.id
            } else {
                val newId = nextId("person")
                idMap[p.id] = newId
                val isSeedAnchor = p.id == seedPersonId
                val city = p.city.trim().ifBlank { "Tumakuru" }.take(80)
                val (lat, lng) = if (p.cityLat != 0.0 || p.cityLng != 0.0) {
                    p.cityLat to p.cityLng
                } else {
                    CityCatalog.resolveCoordinates(city)
                }
                newPersons.add(
                    p.copy(
                        id = newId,
                        treeId = tree.id,
                        memberUids = tree.memberUids.ifEmpty { listOf(localUserId) },
                        city = city,
                        cityLat = lat,
                        cityLng = lng,
                        sharingCircleIds = emptyList(),
                        createdByUid = localUserId,
                        caretakerUid = localUserId,
                        claimedByUid = if (isSeedAnchor) localUserId else "",
                        claimedAtMillis = if (isSeedAnchor) System.currentTimeMillis() else 0L,
                        inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                        rowVersion = 1L,
                        createdAt = nowTs,
                        updatedAt = nowTs
                    )
                )
            }
        }

        val updatedUnionMap = mutableMapOf<String, UnionEdge>()
        val createdUnions = mutableListOf<UnionEdge>()

        for (u in seedUnions) {
            val mappedA = idMap[u.partnerAId] ?: continue
            val mappedB = if (u.partnerBId.isNotBlank()) idMap[u.partnerBId].orEmpty() else ""
            val mappedChildren = u.childIds.mapNotNull { idMap[it] }.distinct()

            val matchIdx = existingUnions.indexOfFirst { eu ->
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

            if (matchIdx >= 0) {
                val existing = existingUnions[matchIdx]
                val mergedChildren = (existing.childIds + mappedChildren).distinct()
                val upgradedPartnerB = if (mappedB.isNotBlank() && existing.partnerBId.isBlank() && existing.partnerAId == mappedA) {
                    mappedB
                } else {
                    existing.partnerBId
                }
                if (mergedChildren != existing.childIds || upgradedPartnerB != existing.partnerBId) {
                    val updated = existing.copy(
                        partnerBId = upgradedPartnerB,
                        childIds = mergedChildren,
                        updatedAt = nowTs
                    )
                    existingUnions[matchIdx] = updated
                    updatedUnionMap[updated.id] = updated
                }
            } else {
                val created = u.copy(
                    id = nextId("union"),
                    treeId = tree.id,
                    memberUids = tree.memberUids.ifEmpty { listOf(localUserId) },
                    partnerAId = mappedA,
                    partnerBId = mappedB,
                    childIds = mappedChildren,
                    createdByUid = localUserId,
                    createdAt = nowTs,
                    updatedAt = nowTs
                )
                existingUnions.add(created)
                createdUnions.add(created)
            }
        }

        if (newPersons.isNotEmpty() || updatedUnionMap.isNotEmpty() || createdUnions.isNotEmpty()) {
            if (newPersons.isNotEmpty()) {
                personsFlow.update { it + newPersons }
            }
            if (updatedUnionMap.isNotEmpty() || createdUnions.isNotEmpty()) {
                unionsFlow.update { list ->
                    list.map { updatedUnionMap[it.id] ?: it } + createdUnions
                }
            }
            persistToDisk()
        }
        return Result.success(newPersons.size)
    }

    override suspend fun joinTreeByCode(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase(Locale.US)
        val localMatch = treesFlow.value.firstOrNull { it.treeCode.equals(code, ignoreCase = true) }
        return if (localMatch != null) {
            updateUserPreferences(activeTreeId = localMatch.id)
            Result.success(localMatch.id)
        } else {
            Result.failure(
                IllegalStateException("Sign in with Google from the Family Hub to join shared cloud trees by code.")
            )
        }
    }

    override suspend fun updateTreeKinshipPack(treeId: String, pack: KinshipPack): Result<Unit> {
        treesFlow.update { list ->
            list.map { if (it.id == treeId) it.copy(kinshipPack = pack.name, updatedAt = nowTs) else it }
        }
        updateUserPreferences(kinshipPack = pack)
        return Result.success(Unit)
    }

    override suspend fun syncTreeMembersToSubcollections(tree: FamilyTree): Result<Unit> =
        Result.success(Unit)

    override fun observePersons(treeId: String, userId: String): Flow<List<PersonNode>> =
        personsFlow.map { list -> list.filter { it.treeId == treeId } }

    override fun observeUnions(treeId: String, userId: String): Flow<List<UnionEdge>> =
        unionsFlow.map { list -> list.filter { it.treeId == treeId } }

    override fun observeAuditLogs(treeId: String, userId: String): Flow<List<AuditLog>> =
        auditsFlow.map { list -> list.filter { it.treeId == treeId }.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    override fun observeMemories(treeId: String, userId: String): Flow<List<FamilyMemory>> =
        memoriesFlow.map { list -> list.filter { it.treeId == treeId }.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    override fun observeVoiceStories(treeId: String, userId: String): Flow<List<VoiceStory>> =
        storiesFlow.map { list -> list.filter { it.treeId == treeId }.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    override fun observeSharingCircles(treeId: String, userId: String): Flow<List<SharingCircle>> =
        circlesFlow.map { list -> list.filter { it.treeId == treeId }.sortedBy { it.name } }

    override fun observeClaimRequests(treeId: String, userId: String): Flow<List<ClaimRequest>> =
        claimsFlow.map { list -> list.filter { it.treeId == treeId } }

    override suspend fun addRelative(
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
        existingPersons: List<PersonNode>,
        coParentFullName: String,
        targetUnionId: String?,
        existingCoParentId: String?
    ): Result<String> {
        val cleanName = fullName.trim().take(100)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Full name is required."))

        val treeUnions = unionsFlow.value.filter { it.treeId == tree.id }
        val treePersons = personsFlow.value.filter { it.treeId == tree.id }
        val personById = (treePersons + existingPersons + anchorPerson).associateBy { it.id }
        val palette = listOf("#3A1961", "#BA7BCC", "#31A961", "#7EAF1D", "#E3A0B9", "#5E2B8C")

        fun createLocalCoParentNode(coName: String, coGender: Gender, coGenHint: Long): PersonNode {
            val cleanCo = coName.trim().take(100)
            val coCity = city.ifBlank { anchorPerson.city }.trim().take(80)
            val (cLat, cLng) = CityCatalog.resolveCoordinates(coCity)
            return PersonNode(
                id = nextId("person"),
                treeId = tree.id,
                memberUids = tree.memberUids,
                fullName = cleanCo,
                gender = coGender.name,
                birthYear = birthYear.coerceIn(0L, 2100L),
                city = coCity,
                cityLat = cLat,
                cityLng = cLng,
                avatarColorHex = palette[kotlin.math.abs(cleanCo.hashCode()) % palette.size],
                privacyMode = PrivacyMode.TWO_HOPS.name,
                createdByUid = localUserId,
                caretakerUid = localUserId,
                inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                generationHint = coGenHint.coerceIn(-10L, 10L),
                rowVersion = 1L,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }

        // Validate biological rules before mutating state
        when (relation) {
            AddRelativeRelation.SPOUSE -> {
                val check = GraphCycleValidator.validateNewSpouseGender(anchorPerson, gender)
                if (check is GraphValidationResult.Rejected) {
                    return Result.failure(IllegalArgumentException(check.reason))
                }
            }
            AddRelativeRelation.PARENT -> {
                val check = GraphCycleValidator.validateAddParent(anchorPerson, gender, treeUnions, personById)
                if (check is GraphValidationResult.Rejected) {
                    return Result.failure(IllegalArgumentException(check.reason))
                }
            }
            AddRelativeRelation.CHILD -> {
                val partnerUnions = GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, treeUnions, personById)
                val chosenUnion = targetUnionId?.let { tid -> partnerUnions.firstOrNull { it.id == tid } }
                    ?: partnerUnions.firstOrNull()
                if (chosenUnion != null) {
                    val check = GraphCycleValidator.validateAddChildFromPartner(anchorPerson, chosenUnion, null, personById)
                    if (check is GraphValidationResult.Rejected) {
                        return Result.failure(IllegalArgumentException(check.reason))
                    }
                } else if (!existingCoParentId.isNullOrBlank()) {
                    val coPartner = personById[existingCoParentId]
                        ?: return Result.failure(IllegalArgumentException("Selected partner could not be found."))
                    val uCheck = GraphCycleValidator.validateUnion(anchorPerson.id, coPartner.id, treeUnions, personById)
                    if (uCheck is GraphValidationResult.Rejected) {
                        return Result.failure(IllegalArgumentException(uCheck.reason))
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

        val newId = nextId("person")
        val (lat, lng) = CityCatalog.resolveCoordinates(city)
        val genDelta = when (relation) {
            AddRelativeRelation.PARENT -> -1L
            AddRelativeRelation.CHILD -> 1L
            AddRelativeRelation.SPOUSE, AddRelativeRelation.SIBLING -> 0L
        }
        val person = PersonNode(
            id = newId,
            treeId = tree.id,
            memberUids = tree.memberUids,
            fullName = cleanName,
            nickname = nickname.trim().take(60),
            gender = gender.name,
            birthYear = birthYear.coerceIn(0L, 2100L),
            birthDateIso = birthDateIso.trim().take(20),
            deceased = deceased,
            deathDateIso = deathDateIso.trim().take(20),
            lunarTithi = lunarTithi.trim().take(60),
            city = city.trim().take(80),
            cityLat = lat,
            cityLng = lng,
            bio = bio.trim().take(500),
            avatarColorHex = palette[kotlin.math.abs(cleanName.hashCode()) % palette.size],
            avatarThumbBase64 = avatarThumbBase64,
            contactNote = contactNote.trim().take(80),
            privacyMode = privacyMode.name,
            createdByUid = localUserId,
            caretakerUid = localUserId,
            claimedByUid = "",
            inviteCode = "INV-${Random.nextInt(10000, 99999)}",
            generationHint = (anchorPerson.generationHint + genDelta).coerceIn(-10L, 10L),
            rowVersion = 1L,
            createdAt = nowTs,
            updatedAt = nowTs
        )

        val extraNodes = mutableListOf<PersonNode>()
        when (relation) {
            AddRelativeRelation.SPOUSE -> {
                val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                    anchorPerson.id, Gender.fromRaw(anchorPerson.gender), newId, gender
                )
                personsFlow.update { it + person }
                val existingSoloUnion = if (GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, treeUnions, personById).isEmpty()) {
                    GraphCycleValidator.singleParentUnionOf(anchorPerson.id, treeUnions)
                } else null
                if (existingSoloUnion != null) {
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == existingSoloUnion.id) {
                                u.copy(
                                    partnerAId = pA,
                                    partnerBId = pB,
                                    anniversaryIso = anniversaryIso.ifBlank { u.anniversaryIso },
                                    updatedAt = nowTs
                                )
                            } else u
                        }
                    }
                } else {
                    unionsFlow.update { list ->
                        list + UnionEdge(
                            id = nextId("union"),
                            treeId = tree.id,
                            memberUids = tree.memberUids,
                            partnerAId = pA,
                            partnerBId = pB,
                            anniversaryIso = anniversaryIso,
                            unionType = UnionType.MARRIED.name,
                            createdByUid = localUserId,
                            createdAt = nowTs,
                            updatedAt = nowTs
                        )
                    }
                }
            }

            AddRelativeRelation.CHILD -> {
                val partnerUnions = GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, treeUnions, personById)
                val chosenUnion = targetUnionId?.let { tid -> partnerUnions.firstOrNull { it.id == tid } }
                    ?: partnerUnions.firstOrNull()
                if (chosenUnion != null) {
                    personsFlow.update { it + person }
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == chosenUnion.id) {
                                u.copy(childIds = (u.childIds + newId).distinct(), updatedAt = nowTs)
                            } else u
                        }
                    }
                } else if (!existingCoParentId.isNullOrBlank()) {
                    val coPartner = personById[existingCoParentId]!!
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        anchorPerson.id, Gender.fromRaw(anchorPerson.gender),
                        coPartner.id, Gender.fromRaw(coPartner.gender)
                    )
                    personsFlow.update { it + person }
                    val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, treeUnions)
                    if (existingSoloUnion != null) {
                        unionsFlow.update { list ->
                            list.map { u ->
                                if (u.id == existingSoloUnion.id) {
                                    u.copy(
                                        partnerAId = pA,
                                        partnerBId = pB,
                                        childIds = (u.childIds + newId).distinct(),
                                        anniversaryIso = anniversaryIso.ifBlank { u.anniversaryIso },
                                        updatedAt = nowTs
                                    )
                                } else u
                            }
                        }
                    } else {
                        unionsFlow.update { list ->
                            list + UnionEdge(
                                id = nextId("union"),
                                treeId = tree.id,
                                memberUids = tree.memberUids,
                                partnerAId = pA,
                                partnerBId = pB,
                                childIds = listOf(newId),
                                anniversaryIso = anniversaryIso,
                                unionType = UnionType.MARRIED.name,
                                createdByUid = localUserId,
                                createdAt = nowTs,
                                updatedAt = nowTs
                            )
                        }
                    }
                } else {
                    val anchorGender = Gender.fromRaw(anchorPerson.gender)
                    val partnerGender = GraphCycleValidator.oppositeBiologicalGender(anchorGender)!!
                    val partnerNode = createLocalCoParentNode(coParentFullName.trim(), partnerGender, anchorPerson.generationHint)
                    extraNodes.add(partnerNode)
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        anchorPerson.id, anchorGender, partnerNode.id, partnerGender
                    )
                    personsFlow.update { it + person + partnerNode }
                    val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, treeUnions)
                    if (existingSoloUnion != null) {
                        unionsFlow.update { list ->
                            list.map { u ->
                                if (u.id == existingSoloUnion.id) {
                                    u.copy(
                                        partnerAId = pA,
                                        partnerBId = pB,
                                        childIds = (u.childIds + newId).distinct(),
                                        anniversaryIso = anniversaryIso.ifBlank { u.anniversaryIso },
                                        updatedAt = nowTs
                                    )
                                } else u
                            }
                        }
                    } else {
                        unionsFlow.update { list ->
                            list + UnionEdge(
                                id = nextId("union"),
                                treeId = tree.id,
                                memberUids = tree.memberUids,
                                partnerAId = pA,
                                partnerBId = pB,
                                childIds = listOf(newId),
                                anniversaryIso = anniversaryIso,
                                unionType = UnionType.MARRIED.name,
                                createdByUid = localUserId,
                                createdAt = nowTs,
                                updatedAt = nowTs
                            )
                        }
                    }
                }
            }

            AddRelativeRelation.PARENT -> {
                val existingParentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, treeUnions)
                if (existingParentUnion != null && !GraphCycleValidator.isCompleteTwoParentUnion(existingParentUnion, personById)) {
                    val existingParentId = existingParentUnion.partnerAId.ifBlank { existingParentUnion.partnerBId }
                    val existingParent = personById[existingParentId]
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        existingParentId, Gender.fromRaw(existingParent?.gender), newId, gender
                    )
                    personsFlow.update { it + person }
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == existingParentUnion.id) {
                                u.copy(partnerAId = pA, partnerBId = pB, updatedAt = nowTs)
                            } else u
                        }
                    }
                } else {
                    // Automatically create BOTH parents (1 Male + 1 Female) and link them in one union!
                    val coGender = GraphCycleValidator.oppositeBiologicalGender(gender)!!
                    val coName = coParentFullName.trim().ifBlank {
                        GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, coGender)
                    }
                    val coParentNode = createLocalCoParentNode(coName, coGender, anchorPerson.generationHint - 1L)
                    extraNodes.add(coParentNode)
                    val (maleId, femaleId) = GraphCycleValidator.orderPartnersMaleFirst(
                        newId, gender, coParentNode.id, coGender
                    )
                    personsFlow.update { it + person + coParentNode }
                    unionsFlow.update { list ->
                        list + UnionEdge(
                            id = nextId("union"),
                            treeId = tree.id,
                            memberUids = tree.memberUids,
                            partnerAId = maleId,
                            partnerBId = femaleId,
                            childIds = listOf(anchorPerson.id),
                            anniversaryIso = anniversaryIso,
                            unionType = UnionType.MARRIED.name,
                            createdByUid = localUserId,
                            createdAt = nowTs,
                            updatedAt = nowTs
                        )
                    }
                }
            }

            AddRelativeRelation.SIBLING -> {
                val parentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, treeUnions)
                if (parentUnion != null && GraphCycleValidator.isCompleteTwoParentUnion(parentUnion, personById)) {
                    personsFlow.update { it + person }
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == parentUnion.id) {
                                u.copy(childIds = (u.childIds + newId).distinct(), updatedAt = nowTs)
                            } else u
                        }
                    }
                } else if (parentUnion != null) {
                    val existingParentId = parentUnion.partnerAId.ifBlank { parentUnion.partnerBId }
                    val existingParent = personById[existingParentId]
                    val existingGender = Gender.fromRaw(existingParent?.gender).takeIf { it != Gender.OTHER } ?: Gender.MALE
                    val missingGender = GraphCycleValidator.oppositeBiologicalGender(existingGender)!!
                    val coNode = createLocalCoParentNode(
                        GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, missingGender),
                        missingGender,
                        anchorPerson.generationHint - 1L
                    )
                    val (maleId, femaleId) = GraphCycleValidator.orderPartnersMaleFirst(
                        existingParentId, existingGender, coNode.id, missingGender
                    )
                    personsFlow.update { it + person + coNode }
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == parentUnion.id) {
                                u.copy(
                                    partnerAId = maleId,
                                    partnerBId = femaleId,
                                    childIds = (u.childIds + newId).distinct(),
                                    updatedAt = nowTs
                                )
                            } else u
                        }
                    }
                } else {
                    val fatherNode = createLocalCoParentNode(
                        GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.MALE),
                        Gender.MALE,
                        anchorPerson.generationHint - 1L
                    )
                    val motherNode = createLocalCoParentNode(
                        GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.FEMALE),
                        Gender.FEMALE,
                        anchorPerson.generationHint - 1L
                    )
                    personsFlow.update { it + person + fatherNode + motherNode }
                    unionsFlow.update { list ->
                        list + UnionEdge(
                            id = nextId("union"),
                            treeId = tree.id,
                            memberUids = tree.memberUids,
                            partnerAId = fatherNode.id,
                            partnerBId = motherNode.id,
                            childIds = listOf(anchorPerson.id, newId),
                            unionType = UnionType.MARRIED.name,
                            createdByUid = localUserId,
                            createdAt = nowTs,
                            updatedAt = nowTs
                        )
                    }
                }
            }
        }

        val extraMsg = if (extraNodes.isNotEmpty()) " (auto-created ${extraNodes.first().fullName})" else ""
        logLocal(tree.id, "CREATE_PERSON", "Added $cleanName$extraMsg as ${relation.label} of ${anchorPerson.fullName}", newId)
        return Result.success(newId)
    }

    override suspend fun linkExistingRelative(
        tree: FamilyTree,
        anchorPerson: PersonNode,
        existingPerson: PersonNode,
        relation: AddRelativeRelation,
        existingUnions: List<UnionEdge>,
        existingPersons: List<PersonNode>,
        coParentFullName: String,
        targetUnionId: String?,
        existingCoParentId: String?
    ): Result<Unit> {
        if (anchorPerson.id == existingPerson.id) return Result.failure(IllegalArgumentException("Cannot link to self"))
        val treeUnions = unionsFlow.value.filter { it.treeId == tree.id }
        val treePersons = personsFlow.value.filter { it.treeId == tree.id }
        val personById = (treePersons + existingPersons + anchorPerson + existingPerson).associateBy { it.id }
        val palette = listOf("#3A1961", "#BA7BCC", "#31A961", "#7EAF1D", "#E3A0B9", "#5E2B8C")

        fun createAutoNode(name: String, gender: Gender, genHint: Long): PersonNode {
            val clean = name.trim().take(100)
            val (lat, lng) = CityCatalog.resolveCoordinates(anchorPerson.city)
            return PersonNode(
                id = nextId("person"),
                treeId = tree.id,
                memberUids = tree.memberUids,
                fullName = clean,
                gender = gender.name,
                city = anchorPerson.city,
                cityLat = lat,
                cityLng = lng,
                avatarColorHex = palette[kotlin.math.abs(clean.hashCode()) % palette.size],
                privacyMode = PrivacyMode.TWO_HOPS.name,
                createdByUid = localUserId,
                caretakerUid = localUserId,
                inviteCode = "INV-${Random.nextInt(10000, 99999)}",
                generationHint = genHint.coerceIn(-10L, 10L),
                rowVersion = 1L,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }

        when (relation) {
            AddRelativeRelation.SPOUSE -> {
                val check = GraphCycleValidator.validateUnion(anchorPerson.id, existingPerson.id, treeUnions, personById)
                if (check is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(check.reason))
                val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                    anchorPerson.id, Gender.fromRaw(anchorPerson.gender),
                    existingPerson.id, Gender.fromRaw(existingPerson.gender)
                )
                val existingSoloUnion = if (GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, treeUnions, personById).isEmpty()) {
                    GraphCycleValidator.singleParentUnionOf(anchorPerson.id, treeUnions)?.takeIf { solo ->
                        solo.childIds.all { cid ->
                            GraphCycleValidator.validateParentChildLink(listOf(pA, pB), cid, treeUnions) is GraphValidationResult.Valid
                        }
                    }
                } else null
                if (existingSoloUnion != null) {
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == existingSoloUnion.id) u.copy(partnerAId = pA, partnerBId = pB, updatedAt = nowTs)
                            else u
                        }
                    }
                } else {
                    unionsFlow.update {
                        it + UnionEdge(
                            id = nextId("union"),
                            treeId = tree.id,
                            memberUids = tree.memberUids,
                            partnerAId = pA,
                            partnerBId = pB,
                            unionType = UnionType.MARRIED.name,
                            createdByUid = localUserId,
                            createdAt = nowTs,
                            updatedAt = nowTs
                        )
                    }
                }
            }
            AddRelativeRelation.CHILD -> {
                val childParents = GraphCycleValidator.parentUnionOf(existingPerson.id, treeUnions)
                if (childParents != null && GraphCycleValidator.isCompleteTwoParentUnion(childParents, personById)) {
                    return Result.failure(IllegalArgumentException("${existingPerson.fullName} already has both parents in the tree."))
                }
                val partnerUnions = GraphCycleValidator.validPartnerUnionsOf(anchorPerson.id, treeUnions, personById)
                val chosenUnion = targetUnionId?.let { tid -> partnerUnions.firstOrNull { it.id == tid } }
                    ?: partnerUnions.firstOrNull()
                if (chosenUnion != null) {
                    val cycleCheck = GraphCycleValidator.validateParentChildLink(
                        listOf(chosenUnion.partnerAId, chosenUnion.partnerBId), existingPerson.id, treeUnions
                    )
                    if (cycleCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(cycleCheck.reason))
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == chosenUnion.id) u.copy(childIds = (u.childIds + existingPerson.id).distinct(), updatedAt = nowTs)
                            else u
                        }
                    }
                } else if (!existingCoParentId.isNullOrBlank()) {
                    val coPartner = personById[existingCoParentId]
                        ?: return Result.failure(IllegalArgumentException("Selected partner not found."))
                    val uCheck = GraphCycleValidator.validateUnion(anchorPerson.id, coPartner.id, treeUnions, personById)
                    if (uCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(uCheck.reason))
                    val cCheck = GraphCycleValidator.validateParentChildLink(
                        listOf(anchorPerson.id, coPartner.id), existingPerson.id, treeUnions
                    )
                    if (cCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(cCheck.reason))
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        anchorPerson.id, Gender.fromRaw(anchorPerson.gender),
                        coPartner.id, Gender.fromRaw(coPartner.gender)
                    )
                    val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, treeUnions)
                    if (existingSoloUnion != null) {
                        unionsFlow.update { list ->
                            list.map { u ->
                                if (u.id == existingSoloUnion.id) {
                                    u.copy(
                                        partnerAId = pA,
                                        partnerBId = pB,
                                        childIds = (u.childIds + existingPerson.id).distinct(),
                                        updatedAt = nowTs
                                    )
                                } else u
                            }
                        }
                    } else {
                        unionsFlow.update {
                            it + UnionEdge(
                                id = nextId("union"), treeId = tree.id, memberUids = tree.memberUids,
                                partnerAId = pA, partnerBId = pB, childIds = listOf(existingPerson.id),
                                unionType = UnionType.MARRIED.name, createdByUid = localUserId,
                                createdAt = nowTs, updatedAt = nowTs
                            )
                        }
                    }
                } else if (coParentFullName.trim().isNotBlank()) {
                    val anchorGender = Gender.fromRaw(anchorPerson.gender)
                    val partnerGender = GraphCycleValidator.oppositeBiologicalGender(anchorGender)
                        ?: return Result.failure(IllegalArgumentException("Set ${anchorPerson.fullName}'s gender to Male or Female first."))
                    val cCheck = GraphCycleValidator.validateParentChildLink(listOf(anchorPerson.id), existingPerson.id, treeUnions)
                    if (cCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(cCheck.reason))
                    val partnerNode = createAutoNode(coParentFullName.trim(), partnerGender, anchorPerson.generationHint)
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        anchorPerson.id, anchorGender, partnerNode.id, partnerGender
                    )
                    personsFlow.update { it + partnerNode }
                    val existingSoloUnion = GraphCycleValidator.singleParentUnionOf(anchorPerson.id, treeUnions)
                    if (existingSoloUnion != null) {
                        unionsFlow.update { list ->
                            list.map { u ->
                                if (u.id == existingSoloUnion.id) {
                                    u.copy(
                                        partnerAId = pA,
                                        partnerBId = pB,
                                        childIds = (u.childIds + existingPerson.id).distinct(),
                                        updatedAt = nowTs
                                    )
                                } else u
                            }
                        }
                    } else {
                        unionsFlow.update {
                            it + UnionEdge(
                                id = nextId("union"), treeId = tree.id, memberUids = tree.memberUids,
                                partnerAId = pA, partnerBId = pB, childIds = listOf(existingPerson.id),
                                unionType = UnionType.MARRIED.name, createdByUid = localUserId,
                                createdAt = nowTs, updatedAt = nowTs
                            )
                        }
                    }
                } else {
                    return Result.failure(
                        IllegalArgumentException("${anchorPerson.fullName} must have an opposite-gender partner before linking a child.")
                    )
                }
            }
            AddRelativeRelation.PARENT -> {
                val pGender = Gender.fromRaw(existingPerson.gender)
                val pCheck = GraphCycleValidator.validateAddParent(anchorPerson, pGender, treeUnions, personById)
                if (pCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(pCheck.reason))
                val cCheck = GraphCycleValidator.validateParentChildLink(listOf(existingPerson.id), anchorPerson.id, treeUnions)
                if (cCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(cCheck.reason))

                val parentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, treeUnions)
                if (parentUnion != null) {
                    val otherId = parentUnion.partnerAId.ifBlank { parentUnion.partnerBId }
                    val uCheck = GraphCycleValidator.validateUnion(otherId, existingPerson.id, treeUnions, personById)
                    if (uCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(uCheck.reason))
                    val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                        otherId, Gender.fromRaw(personById[otherId]?.gender), existingPerson.id, pGender
                    )
                    unionsFlow.update { list ->
                        list.map { u -> if (u.id == parentUnion.id) u.copy(partnerAId = pA, partnerBId = pB, updatedAt = nowTs) else u }
                    }
                } else {
                    val existingCouple = GraphCycleValidator.validPartnerUnionsOf(existingPerson.id, treeUnions, personById)
                        .firstOrNull { u ->
                            GraphCycleValidator.validateParentChildLink(
                                listOf(u.partnerAId, u.partnerBId), anchorPerson.id, treeUnions
                            ) is GraphValidationResult.Valid
                        }
                    if (existingCouple != null) {
                        unionsFlow.update { list ->
                            list.map { u ->
                                if (u.id == existingCouple.id) u.copy(childIds = (u.childIds + anchorPerson.id).distinct(), updatedAt = nowTs)
                                else u
                            }
                        }
                    } else {
                        val coGender = GraphCycleValidator.oppositeBiologicalGender(pGender)!!
                        val coName = coParentFullName.trim().ifBlank {
                            GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, coGender)
                        }
                        val coNode = createAutoNode(coName, coGender, anchorPerson.generationHint - 1L)
                        val (pA, pB) = GraphCycleValidator.orderPartnersMaleFirst(
                            existingPerson.id, pGender, coNode.id, coGender
                        )
                        personsFlow.update { it + coNode }
                        unionsFlow.update {
                            it + UnionEdge(
                                id = nextId("union"), treeId = tree.id, memberUids = tree.memberUids,
                                partnerAId = pA, partnerBId = pB, childIds = listOf(anchorPerson.id),
                                unionType = UnionType.MARRIED.name, createdByUid = localUserId,
                                createdAt = nowTs, updatedAt = nowTs
                            )
                        }
                    }
                }
            }
            AddRelativeRelation.SIBLING -> {
                val parentUnion = GraphCycleValidator.parentUnionOf(anchorPerson.id, treeUnions)
                if (parentUnion != null && GraphCycleValidator.isCompleteTwoParentUnion(parentUnion, personById)) {
                    val cCheck = GraphCycleValidator.validateParentChildLink(
                        listOf(parentUnion.partnerAId, parentUnion.partnerBId), existingPerson.id, treeUnions
                    )
                    if (cCheck is GraphValidationResult.Rejected) return Result.failure(IllegalArgumentException(cCheck.reason))
                    unionsFlow.update { list ->
                        list.map { u ->
                            if (u.id == parentUnion.id) u.copy(childIds = (u.childIds + existingPerson.id).distinct(), updatedAt = nowTs)
                            else u
                        }
                    }
                } else {
                    val fatherNode = createAutoNode(
                        GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.MALE),
                        Gender.MALE,
                        anchorPerson.generationHint - 1L
                    )
                    val motherNode = createAutoNode(
                        GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, Gender.FEMALE),
                        Gender.FEMALE,
                        anchorPerson.generationHint - 1L
                    )
                    personsFlow.update { it + fatherNode + motherNode }
                    unionsFlow.update {
                        it + UnionEdge(
                            id = nextId("union"), treeId = tree.id, memberUids = tree.memberUids,
                            partnerAId = fatherNode.id, partnerBId = motherNode.id,
                            childIds = listOf(anchorPerson.id, existingPerson.id),
                            unionType = UnionType.MARRIED.name, createdByUid = localUserId,
                            createdAt = nowTs, updatedAt = nowTs
                        )
                    }
                }
            }
        }
        logLocal(tree.id, "UPDATE_PERSON", "Linked ${existingPerson.fullName} as ${relation.label} of ${anchorPerson.fullName}", existingPerson.id)
        return Result.success(Unit)
    }

    override suspend fun updatePersonWithOptimisticLock(
        tree: FamilyTree,
        draft: PersonNode,
        expectedRowVersion: Long,
        forceOverride: Boolean
    ): SavePersonResult {
        val (lat, lng) = CityCatalog.resolveCoordinates(draft.city)
        personsFlow.update { list ->
            list.map {
                if (it.id == draft.id) {
                    draft.copy(
                        cityLat = lat,
                        cityLng = lng,
                        rowVersion = it.rowVersion + 1L,
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        logLocal(tree.id, "UPDATE_PERSON", "Updated profile of ${draft.fullName}", draft.id)
        return SavePersonResult.Saved
    }

    override suspend fun claimPersonNode(tree: FamilyTree, person: PersonNode): Result<Unit> {
        personsFlow.update { list ->
            list.map {
                if (it.id == person.id) {
                    it.copy(
                        claimedByUid = localUserId,
                        caretakerUid = localUserId,
                        previousCaretakerUid = it.caretakerUid,
                        claimedAtMillis = System.currentTimeMillis(),
                        rowVersion = it.rowVersion + 1L,
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        logLocal(tree.id, "CLAIM_NODE", "$localDisplayName claimed ${person.fullName} (24h revoke active)", person.id)
        return Result.success(Unit)
    }

    override suspend fun revokePersonClaim(tree: FamilyTree, person: PersonNode): Result<Unit> {
        personsFlow.update { list ->
            list.map {
                if (it.id == person.id) {
                    it.copy(
                        claimedByUid = "",
                        caretakerUid = localUserId,
                        previousCaretakerUid = "",
                        claimedAtMillis = 0L,
                        rowVersion = it.rowVersion + 1L,
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        logLocal(tree.id, "REVOKE_CLAIM", "Reverted claim on ${person.fullName} within 24h guardrail", person.id)
        return Result.success(Unit)
    }

    override suspend fun mergeDuplicateNodes(
        tree: FamilyTree,
        primaryNode: PersonNode,
        duplicateNode: PersonNode,
        unions: List<UnionEdge>
    ): Result<Unit> {
        unionsFlow.update { list ->
            list.mapNotNull { u ->
                if (u.treeId != tree.id) return@mapNotNull u
                val newA = if (u.partnerAId == duplicateNode.id) primaryNode.id else u.partnerAId
                val newB = if (u.partnerBId == duplicateNode.id) primaryNode.id else u.partnerBId
                val newChildren = u.childIds.map { if (it == duplicateNode.id) primaryNode.id else it }.distinct()
                if (newA == newB && newChildren.isEmpty()) null
                else u.copy(partnerAId = newA, partnerBId = if (newB == newA) "" else newB, childIds = newChildren, updatedAt = nowTs)
            }
        }
        personsFlow.update { list ->
            list.filterNot { it.id == duplicateNode.id }.map {
                if (it.id == primaryNode.id) {
                    it.copy(
                        bio = it.bio.ifBlank { duplicateNode.bio },
                        city = it.city.ifBlank { duplicateNode.city },
                        birthYear = if (it.birthYear > 0L) it.birthYear else duplicateNode.birthYear,
                        rowVersion = it.rowVersion + 1L,
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        logLocal(tree.id, "MERGE_NODES", "Merged '${duplicateNode.fullName}' into '${primaryNode.fullName}'", primaryNode.id)
        return Result.success(Unit)
    }

    override suspend fun deletePersonNode(
        tree: FamilyTree,
        person: PersonNode,
        unions: List<UnionEdge>
    ): Result<Unit> {
        val treePersonsCount = personsFlow.value.count { it.treeId == tree.id }
        if (treePersonsCount <= 1) {
            return Result.failure(IllegalStateException("Cannot delete the last remaining member in the tree."))
        }
        unionsFlow.update { list ->
            list.mapNotNull { u ->
                if (u.treeId != tree.id) return@mapNotNull u
                val touchesA = u.partnerAId == person.id
                val touchesB = u.partnerBId == person.id
                val touchesChild = person.id in u.childIds
                if (!touchesA && !touchesB && !touchesChild) return@mapNotNull u

                val remainingChildren = u.childIds.filterNot { it == person.id }
                if (touchesA || touchesB) {
                    val otherPartner = if (touchesA) u.partnerBId else u.partnerAId
                    if (otherPartner.isBlank() || remainingChildren.isEmpty()) {
                        null
                    } else {
                        u.copy(
                            partnerAId = otherPartner,
                            partnerBId = "",
                            childIds = remainingChildren,
                            updatedAt = nowTs
                        )
                    }
                } else {
                    if (u.partnerBId.isBlank() && remainingChildren.isEmpty()) {
                        null
                    } else {
                        u.copy(childIds = remainingChildren, updatedAt = nowTs)
                    }
                }
            }
        }
        personsFlow.update { list -> list.filterNot { it.id == person.id } }
        memoriesFlow.update { list ->
            list.map { mem ->
                if (person.id in mem.taggedPersonIds) {
                    mem.copy(taggedPersonIds = mem.taggedPersonIds.filterNot { it == person.id }, updatedAt = nowTs)
                } else mem
            }
        }
        circlesFlow.update { list ->
            list.map { c ->
                if (person.id in c.personIds) {
                    c.copy(personIds = c.personIds.filterNot { it == person.id }, updatedAt = nowTs)
                } else c
            }
        }
        claimsFlow.update { list -> list.filterNot { it.personId == person.id } }
        logLocal(tree.id, "UPDATE_PERSON", "Removed '${person.fullName}' from the family tree", person.id)
        return Result.success(Unit)
    }

    override suspend fun addMemory(
        tree: FamilyTree,
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String
    ): Result<Unit> {
        val tithi = DuplicateAndPanchangaEngine.computePanchangaTithi(eventDateIso.trim())
        memoriesFlow.update {
            it + FamilyMemory(
                id = nextId("mem"),
                treeId = tree.id,
                memberUids = tree.memberUids,
                title = title.trim().take(120),
                caption = caption.trim().take(500),
                albumCategory = category.name,
                eventDateIso = eventDateIso.trim().take(20),
                lunarTithi = tithi,
                photoThumbBase64 = photoThumbBase64,
                taggedPersonIds = taggedPersonIds.distinct(),
                sharingCircleId = sharingCircleId,
                createdByUid = localUserId,
                createdByName = localDisplayName,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }
        logLocal(tree.id, "ADD_MEMORY", "Shared memory '${title.trim()}' with ${taggedPersonIds.size} face tags")
        return Result.success(Unit)
    }

    override suspend fun updateMemory(
        tree: FamilyTree,
        memory: FamilyMemory,
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String
    ): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Memory title is required."))
        val cleanDate = eventDateIso.trim().take(20)
        val tithi = DuplicateAndPanchangaEngine.computePanchangaTithi(cleanDate)
        memoriesFlow.update { list ->
            list.map {
                if (it.id == memory.id) {
                    it.copy(
                        title = cleanTitle,
                        caption = caption.trim().take(500),
                        albumCategory = category.name,
                        eventDateIso = cleanDate,
                        lunarTithi = tithi,
                        photoThumbBase64 = photoThumbBase64,
                        taggedPersonIds = taggedPersonIds.distinct(),
                        sharingCircleId = sharingCircleId,
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        logLocal(tree.id, "UPDATE_MEMORY", "Updated memory '$cleanTitle'")
        return Result.success(Unit)
    }

    override suspend fun deleteMemory(
        tree: FamilyTree,
        memory: FamilyMemory
    ): Result<Unit> {
        memoriesFlow.update { list -> list.filterNot { it.id == memory.id } }
        logLocal(tree.id, "DELETE_MEMORY", "Deleted memory '${memory.title.take(100)}'")
        return Result.success(Unit)
    }

    override suspend fun createVoiceStory(
        tree: FamilyTree,
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ): Result<Unit> {
        storiesFlow.update {
            it + VoiceStory(
                id = nextId("story"),
                treeId = tree.id,
                memberUids = tree.memberUids,
                promptText = promptText.trim().take(240),
                storyTitle = storyTitle.trim().ifBlank { promptText.take(60) }.take(120),
                subjectPersonId = subject.id,
                subjectPersonName = subject.fullName,
                status = status.name,
                durationSec = durationSec,
                audioBase64 = audioBase64,
                transcriptNote = transcriptNote.trim().take(500),
                createdByUid = localUserId,
                createdByName = localDisplayName,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }
        logLocal(tree.id, "ADD_STORY", "Added voice story for ${subject.fullName}", subject.id)
        return Result.success(Unit)
    }

    override suspend fun updateVoiceStory(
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
        val cleanPrompt = promptText.trim().take(240)
        if (cleanPrompt.isBlank()) return Result.failure(IllegalArgumentException("Prompt text is required."))
        val cleanTitle = storyTitle.trim().ifBlank { cleanPrompt.take(60) }.take(120)
        storiesFlow.update { list ->
            list.map {
                if (it.id == story.id) {
                    it.copy(
                        promptText = cleanPrompt,
                        storyTitle = cleanTitle,
                        subjectPersonId = subject.id,
                        subjectPersonName = subject.fullName,
                        status = status.name,
                        durationSec = durationSec.coerceIn(0L, 3600L),
                        audioBase64 = audioBase64,
                        transcriptNote = transcriptNote.trim().take(500),
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        logLocal(tree.id, "UPDATE_STORY", "Updated voice story '$cleanTitle' for ${subject.fullName}", subject.id)
        return Result.success(Unit)
    }

    override suspend fun deleteVoiceStory(
        tree: FamilyTree,
        story: VoiceStory
    ): Result<Unit> {
        storiesFlow.update { list -> list.filterNot { it.id == story.id } }
        logLocal(tree.id, "DELETE_STORY", "Deleted voice story '${story.storyTitle.take(100)}'", story.subjectPersonId)
        return Result.success(Unit)
    }

    override suspend fun attachRecordingToPrompt(
        tree: FamilyTree,
        story: VoiceStory,
        storyTitle: String,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ): Result<Unit> {
        storiesFlow.update { list ->
            list.map {
                if (it.id == story.id) {
                    it.copy(
                        status = StoryStatus.RECORDED.name,
                        storyTitle = storyTitle.ifBlank { it.storyTitle },
                        durationSec = durationSec,
                        audioBase64 = audioBase64,
                        transcriptNote = transcriptNote,
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        persistToDisk()
        return Result.success(Unit)
    }

    override suspend fun createSharingCircle(
        tree: FamilyTree,
        name: String,
        description: String,
        personIds: List<String>
    ): Result<Unit> {
        circlesFlow.update {
            it + SharingCircle(
                id = nextId("circle"),
                treeId = tree.id,
                memberUids = tree.memberUids,
                name = name.trim().take(60),
                description = description.trim().take(200),
                personIds = personIds.distinct(),
                createdByUid = localUserId,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }
        persistToDisk()
        return Result.success(Unit)
    }

    override suspend fun submitClaimRequest(tree: FamilyTree, person: PersonNode, message: String): Result<Unit> {
        claimsFlow.update {
            it + ClaimRequest(
                id = nextId("claim"),
                treeId = tree.id,
                memberUids = tree.memberUids,
                personId = person.id,
                personName = person.fullName,
                requesterUid = localUserId,
                requesterName = localDisplayName,
                caretakerUid = person.caretakerUid,
                message = message,
                status = ClaimStatus.PENDING.name,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }
        persistToDisk()
        return Result.success(Unit)
    }

    override suspend fun resolveClaimRequest(
        tree: FamilyTree,
        request: ClaimRequest,
        person: PersonNode?,
        approve: Boolean
    ): Result<Unit> {
        claimsFlow.update { list ->
            list.map {
                if (it.id == request.id) {
                    it.copy(
                        status = if (approve) ClaimStatus.APPROVED.name else ClaimStatus.REJECTED.name,
                        updatedAt = nowTs
                    )
                } else it
            }
        }
        if (approve && person != null) {
            claimPersonNode(tree, person)
        } else {
            persistToDisk()
        }
        return Result.success(Unit)
    }

    override suspend fun consolidateSingleParentUnions(
        tree: FamilyTree,
        merges: List<GraphCycleValidator.SingleParentUnionMerge>
    ): Result<Unit> {
        if (merges.isEmpty()) return Result.success(Unit)
        val removeIds = merges.flatMap { it.redundantSingleUnionIds }.toSet()
        val updatedByUnion = merges.associate { it.targetCoupleUnion.id to it.mergedChildIds }
        unionsFlow.update { list ->
            list.mapNotNull { u ->
                if (u.treeId != tree.id) return@mapNotNull u
                if (u.id in removeIds) null
                else {
                    val merged = updatedByUnion[u.id]
                    if (merged != null) u.copy(childIds = merged, updatedAt = nowTs) else u
                }
            }
        }
        persistToDisk()
        return Result.success(Unit)
    }

    private fun logLocal(treeId: String, actionType: String, summary: String, targetPersonId: String = "") {
        auditsFlow.update {
            it + AuditLog(
                id = nextId("log"),
                treeId = treeId,
                memberUids = listOf(localUserId),
                actorUid = localUserId,
                actorName = localDisplayName,
                actionType = actionType,
                summary = summary,
                targetPersonId = targetPersonId,
                createdAt = nowTs
            )
        }
        persistToDisk()
    }
}
