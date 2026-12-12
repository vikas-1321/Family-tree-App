package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.KinRootBackend
import com.example.data.LocalKinRootDiskStore
import com.example.data.LocalKinRootSnapshot
import com.example.data.NarasannaFamilyTreeBuilder
import com.example.data.SavePersonResult
import com.example.domain.AddRelativeRelation
import com.example.domain.AlbumCategory
import com.example.domain.AuditLog
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.CityCatalog
import com.example.domain.CityCluster
import com.example.domain.ClaimRequest
import com.example.domain.DuplicateAndPanchangaEngine
import com.example.domain.DuplicateCandidate
import com.example.domain.FamilyMemory
import com.example.domain.FamilyTree
import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.GraphValidationResult
import com.example.domain.KinshipEngine
import com.example.domain.KinshipPack
import com.example.domain.KinshipResult
import com.example.domain.MilestoneItem
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.SharingCircle
import com.example.domain.StoryStatus
import com.example.domain.TreeLayoutEngine
import com.example.domain.TreeLayoutResult
import com.example.domain.UnionEdge
import com.example.domain.UserSettings
import com.example.domain.VersionConflict
import com.example.domain.VoiceStory
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TreeFlipBreadcrumb(
    val treeId: String,
    val treeName: String,
    val originPersonId: String,
    val originPersonName: String
)

data class KinRootUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val localGuestMode: Boolean = false,
    val hasLocalBackupAvailable: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val currentUserId: String = "",
    val userDisplayName: String = "",
    val userSettings: UserSettings? = null,
    val trees: List<FamilyTree> = emptyList(),
    val activeTree: FamilyTree? = null,
    val kinshipPack: KinshipPack = KinshipPack.KANNADA,
    val persons: List<PersonNode> = emptyList(),
    val unions: List<UnionEdge> = emptyList(),
    val memories: List<FamilyMemory> = emptyList(),
    val voiceStories: List<VoiceStory> = emptyList(),
    val sharingCircles: List<SharingCircle> = emptyList(),
    val claimRequests: List<ClaimRequest> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val mePersonId: String? = null,
    val layout: TreeLayoutResult = TreeLayoutEngine.computeLayout(emptyList(), emptyList()),
    val kinshipMap: Map<String, KinshipResult> = emptyMap(),
    val milestones: List<MilestoneItem> = emptyList(),
    val cityClusters: List<CityCluster> = emptyList(),
    val selectedPersonId: String? = null,
    val collapsedBranchIds: Set<String> = emptySet(),
    val versionConflict: VersionConflict? = null,
    val flipBackStack: List<TreeFlipBreadcrumb> = emptyList()
) {
    val selectedPerson: PersonNode?
        get() = persons.firstOrNull { it.id == selectedPersonId }
}

private data class TreeContentBundle(
    val persons: List<PersonNode> = emptyList(),
    val unions: List<UnionEdge> = emptyList(),
    val memories: List<FamilyMemory> = emptyList(),
    val voiceStories: List<VoiceStory> = emptyList(),
    val sharingCircles: List<SharingCircle> = emptyList(),
    val claimRequests: List<ClaimRequest> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class KinRootViewModel(
    private val backend: KinRootBackend,
    val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String?,
    val localGuestMode: Boolean = false,
    private val localDiskStore: LocalKinRootDiskStore? = null
) : ViewModel() {

    private val _selectedTreeIdOverride = MutableStateFlow<String?>(null)
    private val _selectedPersonId = MutableStateFlow<String?>(null)
    private val _busy = MutableStateFlow(false)
    private val _snackbar = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private val _conflict = MutableStateFlow<VersionConflict?>(null)
    private val _kinshipPackOverride = MutableStateFlow<KinshipPack?>(null)
    // null = automatically apply default Gen 1–4 collapse for large multi-generation trees
    private val _collapsedBranchIds = MutableStateFlow<Set<String>?>(null)
    private val _flipBackStack = MutableStateFlow<List<TreeFlipBreadcrumb>>(emptyList())

    private val _recenterEvent = MutableStateFlow(0L)
    val recenterEvent: StateFlow<Long> = _recenterEvent.asStateFlow()

    private val _focusNodeEvent = MutableStateFlow<Pair<String, Long>?>(null)
    val focusNodeEvent: StateFlow<Pair<String, Long>?> = _focusNodeEvent.asStateFlow()

    private val repairedConsolidationSignatures = mutableSetOf<String>()

    private suspend fun autoSyncLocalTreeIfCloudEmpty() {
        val hasCloud = backend.hasAnyCloudTrees(currentUserId)
        if (hasCloud) return
        val snapshot = loadOrBuildLocalSnapshotForCloud()
        _busy.value = true
        val res = backend.uploadLocalSnapshotToCloud(snapshot)
        _busy.value = false
        res.onSuccess { cloudTreeId ->
            _selectedTreeIdOverride.value = cloudTreeId
            _snackbar.value = "Family tree & edits backed up to Cloud!"
        }.onFailure { err ->
            Log.w(TAG, "Initial cloud tree upload failed", err)
            _error.value = err.localizedMessage ?: "Could not sync local tree to Cloud"
        }
    }

    private fun loadOrBuildLocalSnapshotForCloud(): LocalKinRootSnapshot {
        val saved = localDiskStore?.load()
        if (saved != null && saved.trees.isNotEmpty() && saved.persons.isNotEmpty()) {
            val (patched, changed) = localDiskStore.applyHeritagePatchIfNeeded(saved, currentUserId)
            if (changed) localDiskStore.save(patched)
            return patched
        }
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = currentUserId)
        return LocalKinRootSnapshot(
            settings = UserSettings(
                id = currentUserId,
                userId = currentUserId,
                displayName = userDisplayName,
                kinshipPack = KinshipPack.KANNADA.name,
                homeCity = "Tumakuru",
                activeTreeId = bundle.tree.id
            ),
            trees = listOf(bundle.tree),
            persons = bundle.persons,
            unions = bundle.unions,
            memories = emptyList(),
            stories = bundle.stories,
            circles = bundle.circles,
            claims = emptyList(),
            audits = bundle.audits
        )
    }

    fun backupLocalTreeToCloud() {
        if (localGuestMode) return
        viewModelScope.launch {
            val snapshot = loadOrBuildLocalSnapshotForCloud()
            _busy.value = true
            val res = backend.uploadLocalSnapshotToCloud(snapshot)
            _busy.value = false
            res.onSuccess { cloudTreeId ->
                _selectedTreeIdOverride.value = cloudTreeId
                _snackbar.value = "Local family tree uploaded & saved to Cloud!"
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "Could not upload local tree to Cloud"
            }
        }
    }

    private fun <T> Flow<T>.safeFirestoreCatch(fallback: T, label: String): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        _error.value = rootError.localizedMessage ?: "Failed to sync $label"
        emit(fallback)
    }

    private val userSettingsFlow: Flow<UserSettings?> =
        backend.observeUserSettings(currentUserId).safeFirestoreCatch(null, "user settings")

    private val treesFlow: Flow<List<FamilyTree>> =
        backend.observeUserTrees(currentUserId).safeFirestoreCatch(emptyList(), "family trees")

    private val activeTreeFlow: Flow<FamilyTree?> = combine(
        treesFlow,
        userSettingsFlow,
        _selectedTreeIdOverride
    ) { trees, settings, overrideId ->
        val targetId = overrideId ?: settings?.activeTreeId
        trees.firstOrNull { it.id == targetId } ?: trees.firstOrNull()
    }

    private val treeBundleFlow: Flow<TreeContentBundle> = activeTreeFlow.flatMapLatest { tree ->
        if (tree == null) {
            flowOf(TreeContentBundle())
        } else {
            val partA = combine(
                backend.observePersons(tree.id, currentUserId).safeFirestoreCatch(emptyList(), "persons"),
                backend.observeUnions(tree.id, currentUserId).safeFirestoreCatch(emptyList(), "unions"),
                backend.observeMemories(tree.id, currentUserId).safeFirestoreCatch(emptyList(), "memories"),
                backend.observeVoiceStories(tree.id, currentUserId).safeFirestoreCatch(emptyList(), "voice stories")
            ) { persons, unions, memories, stories ->
                TreeContentBundle(
                    persons = persons,
                    unions = unions,
                    memories = memories,
                    voiceStories = stories
                )
            }
            val partB = combine(
                backend.observeSharingCircles(tree.id, currentUserId).safeFirestoreCatch(emptyList(), "circles"),
                backend.observeClaimRequests(tree.id, currentUserId).safeFirestoreCatch(emptyList(), "claims"),
                backend.observeAuditLogs(tree.id, currentUserId).safeFirestoreCatch(emptyList(), "audit logs")
            ) { circles, claims, logs ->
                Triple(circles, claims, logs)
            }
            combine(partA, partB) { a, (circles, claims, logs) ->
                a.copy(sharingCircles = circles, claimRequests = claims, auditLogs = logs)
            }
        }
    }

    val uiState: StateFlow<KinRootUiState> = combine(
        combine(userSettingsFlow, treesFlow, activeTreeFlow, treeBundleFlow) { settings, trees, activeTree, bundle ->
            Quadruple(settings, trees, activeTree, bundle)
        },
        combine(_selectedPersonId, _busy, _snackbar, _error, _conflict) { sel, busy, snack, err, conf ->
            Quintuple(sel, busy, snack, err, conf)
        },
        _kinshipPackOverride,
        _collapsedBranchIds,
        _flipBackStack
    ) { core, ui, packOverride, collapsedBranches, flipBackStack ->
        val (settings, trees, activeTree, bundle) = core
        val (selectedId, busy, snack, err, conf) = ui
        val pack = packOverride
            ?: KinshipPack.fromRaw(activeTree?.kinshipPack ?: settings?.kinshipPack)

        val mePerson = bundle.persons.firstOrNull { it.claimedByUid == currentUserId }
            ?: bundle.persons.firstOrNull { it.createdByUid == currentUserId }
            ?: bundle.persons.firstOrNull()

        val personById = bundle.persons.associateBy { it.id }
        val effectiveUnions = GraphCycleValidator.consolidateSingleParentUnions(bundle.unions, personById)

        val effectiveCollapsedBranches = collapsedBranches
            ?: TreeLayoutEngine.defaultCollapsedBranchIds(bundle.persons, effectiveUnions)

        val layout = TreeLayoutEngine.computeLayout(
            persons = bundle.persons,
            unions = effectiveUnions,
            collapsedBranchIds = effectiveCollapsedBranches,
            mePersonId = mePerson?.id
        )
        val kinshipMap = KinshipEngine.resolveAllKinships(
            mePersonId = mePerson?.id,
            persons = bundle.persons,
            unions = effectiveUnions,
            pack = pack
        )
        val milestones = DuplicateAndPanchangaEngine.computeMilestones(
            persons = bundle.persons,
            unions = effectiveUnions,
            memories = bundle.memories
        )
        val cityClusters = CityCatalog.clusterByCity(bundle.persons)

        KinRootUiState(
            loading = false,
            busy = busy,
            localGuestMode = localGuestMode,
            hasLocalBackupAvailable = localDiskStore?.hasSavedSnapshot() == true,
            errorMessage = err ?: bundle.error,
            snackbarMessage = snack,
            currentUserId = currentUserId,
            userDisplayName = userDisplayName,
            userSettings = settings,
            trees = trees,
            activeTree = activeTree,
            kinshipPack = pack,
            persons = bundle.persons,
            unions = effectiveUnions,
            memories = bundle.memories,
            voiceStories = bundle.voiceStories,
            sharingCircles = bundle.sharingCircles,
            claimRequests = bundle.claimRequests,
            auditLogs = bundle.auditLogs,
            mePersonId = mePerson?.id,
            layout = layout,
            kinshipMap = kinshipMap,
            milestones = milestones,
            cityClusters = cityClusters,
            selectedPersonId = selectedId?.takeIf { id -> bundle.persons.any { it.id == id } },
            collapsedBranchIds = effectiveCollapsedBranches,
            versionConflict = conf,
            flipBackStack = flipBackStack
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = KinRootUiState(
            loading = true,
            localGuestMode = localGuestMode,
            currentUserId = currentUserId,
            userDisplayName = userDisplayName
        )
    )

    init {
        viewModelScope.launch {
            backend.ensureUserSettings(userDisplayName, userEmail)
            if (!localGuestMode) {
                autoSyncLocalTreeIfCloudEmpty()
            }
        }
        viewModelScope.launch {
            combine(activeTreeFlow, treeBundleFlow) { tree, bundle -> tree to bundle }
                .collect { (tree, bundle) ->
                    if (tree == null || bundle.persons.isEmpty() || bundle.unions.isEmpty()) return@collect
                    val personById = bundle.persons.associateBy { it.id }
                    val merges = GraphCycleValidator.findSingleParentConsolidations(bundle.unions, personById)
                    if (merges.isEmpty()) return@collect
                    val signature = buildString {
                        append(tree.id)
                        append("|")
                        merges.sortedBy { it.targetCoupleUnion.id }.forEach { m ->
                            append(m.targetCoupleUnion.id)
                            append(":")
                            append(m.redundantSingleUnionIds.sorted().joinToString(","))
                            append(";")
                        }
                    }
                    if (repairedConsolidationSignatures.add(signature)) {
                        backend.consolidateSingleParentUnions(tree, merges)
                            .onFailure { err ->
                                Log.w(TAG, "Auto-consolidation of single-parent unions failed", err)
                                repairedConsolidationSignatures.remove(signature)
                            }
                    }
                }
        }
    }

    fun selectPerson(personId: String?) {
        if (personId != null) {
            revealAncestorsIfHidden(personId)
        }
        _selectedPersonId.value = personId
    }

    fun revealPersonOnCanvas(personId: String) {
        revealAncestorsIfHidden(personId)
        _focusNodeEvent.value = personId to System.nanoTime()
    }

    fun expandCrossBranchUnion(union: UnionEdge) {
        val currentState = uiState.value
        val ancestorsA = TreeLayoutEngine.ancestorUnionIdsOf(union.partnerAId, currentState.persons, currentState.unions)
        val ancestorsB = TreeLayoutEngine.ancestorUnionIdsOf(union.partnerBId, currentState.persons, currentState.unions)
        val toReveal = ancestorsA + ancestorsB + union.id
        val base = _collapsedBranchIds.value ?: currentState.collapsedBranchIds
        _collapsedBranchIds.value = base - toReveal
        _focusNodeEvent.value = union.partnerAId to System.nanoTime()
    }

    private fun revealAncestorsIfHidden(personId: String) {
        val currentState = uiState.value
        val base = _collapsedBranchIds.value ?: currentState.collapsedBranchIds
        if (base.isEmpty()) return
        val ancestors = TreeLayoutEngine.ancestorUnionIdsOf(personId, currentState.persons, currentState.unions)
        if (ancestors.any { it in base }) {
            _collapsedBranchIds.value = base - ancestors
        }
    }

    fun toggleBranchCollapsed(branchKey: String) {
        val base = _collapsedBranchIds.value ?: uiState.value.collapsedBranchIds
        _collapsedBranchIds.value = if (branchKey in base) base - branchKey else base + branchKey
    }

    fun expandAllBranches() {
        _collapsedBranchIds.value = emptySet()
    }

    fun collapseToTopFourGenerations() {
        _collapsedBranchIds.value = null
    }

    fun triggerRecenterOnMe() {
        uiState.value.mePersonId?.let { revealAncestorsIfHidden(it) }
        _recenterEvent.update { it + 1L }
    }

    fun clearSnackbar() {
        _snackbar.value = null
    }

    fun clearError() {
        _error.value = null
    }

    fun dismissConflict() {
        _conflict.value = null
    }

    fun switchActiveTree(treeId: String) {
        _flipBackStack.value = emptyList()
        _selectedTreeIdOverride.value = treeId
        _selectedPersonId.value = null
        _collapsedBranchIds.value = null
        viewModelScope.launch {
            backend.updateUserPreferences(activeTreeId = treeId)
        }
    }

    /**
     * Plants a brand-new 3-leaf family tree (Father ♥ Mother -> You) from the 3-step
     * Botanical Onboarding flow and saves it to Cloud Firestore or Local Disk.
     */
    fun createOnboardingThreeLeafTree(
        selfName: String,
        fatherName: String,
        motherName: String
    ) {
        val cleanSelf = selfName.trim().ifBlank { "You" }.take(80)
        val cleanFather = fatherName.trim().ifBlank { "Father" }.take(80)
        val cleanMother = motherName.trim().ifBlank { "Mother" }.take(80)
        val surname = cleanSelf.substringAfterLast(" ", "").takeIf { it.length >= 2 }
            ?: cleanFather.substringAfterLast(" ", "").takeIf { it.length >= 2 }
            ?: cleanSelf.substringBefore(" ")
        val familyTitle = "${surname.take(48)} Family"

        val fatherId = "p_onb_father_${System.currentTimeMillis()}"
        val motherId = "p_onb_mother_${System.currentTimeMillis() + 1}"
        val selfId = "p_onb_self_${System.currentTimeMillis() + 2}"
        val unionId = "u_onb_parents_${System.currentTimeMillis() + 3}"

        val fatherNode = PersonNode(
            id = fatherId,
            fullName = cleanFather,
            gender = Gender.MALE.name,
            createdByUid = currentUserId,
            caretakerUid = currentUserId
        )
        val motherNode = PersonNode(
            id = motherId,
            fullName = cleanMother,
            gender = Gender.FEMALE.name,
            createdByUid = currentUserId,
            caretakerUid = currentUserId
        )
        val selfNode = PersonNode(
            id = selfId,
            fullName = cleanSelf,
            gender = Gender.OTHER.name,
            claimedByUid = currentUserId,
            createdByUid = currentUserId,
            caretakerUid = currentUserId
        )
        val parentsUnion = UnionEdge(
            id = unionId,
            partnerAId = fatherId,
            partnerBId = motherId,
            childIds = listOf(selfId),
            unionType = "MARRIAGE",
            createdByUid = currentUserId
        )

        viewModelScope.launch {
            _busy.value = true
            val res = backend.createSeededFamilyTree(
                familyName = familyTitle,
                kinshipPack = uiState.value.kinshipPack,
                seedPersonId = selfId,
                seedPersons = listOf(fatherNode, motherNode, selfNode),
                seedUnions = listOf(parentsUnion)
            )
            _busy.value = false
            res.onSuccess { newTreeId ->
                _flipBackStack.value = emptyList()
                _selectedTreeIdOverride.value = newTreeId
                _selectedPersonId.value = null
                _collapsedBranchIds.value = emptySet()
                _snackbar.value = "$familyTitle planted with 3 leaves!"
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "Could not plant family tree"
            }
        }
    }

    /**
     * "Flip the Circle" — opens or creates the maternal/origin family tree for an external
     * married-in spouse, carrying over her husband and their shared children/descendants
     * while pushing the current tree onto the flip breadcrumb stack to flip smoothly back anytime.
     */
    fun flipCircleToExternalSpouseTree(person: PersonNode) {
        val currentState = uiState.value
        val currentTree = currentState.activeTree ?: return
        val cleanName = person.fullName.trim().ifBlank { "Family Member" }
        val maternalTreeName = "${cleanName.take(65)}'s Family"
        val linkKey = "${currentTree.id}::${person.id}"

        // Extract her + her husband(s) + their shared children & descendants (strictly downward, no husband's parents/siblings)
        val seedSubgraph = CircularTreeLayoutEngine.extractMaternalSeedSubgraph(
            seedPerson = person,
            allPersons = currentState.persons,
            allUnions = currentState.unions
        )

        val breadcrumb = TreeFlipBreadcrumb(
            treeId = currentTree.id,
            treeName = currentTree.familyName,
            originPersonId = person.id,
            originPersonName = cleanName
        )

        val savedLinks = localDiskStore?.loadMaternalLinks().orEmpty()
        val linkedTreeId = savedLinks[linkKey]
        val previousBreadcrumb = _flipBackStack.value.lastOrNull()
        if (linkedTreeId != null && previousBreadcrumb != null && linkedTreeId == previousBreadcrumb.treeId) {
            flipCircleBack()
            return
        }

        val existingTree = currentState.trees.firstOrNull {
            it.id == linkedTreeId && it.id != currentTree.id
        } ?: currentState.trees.firstOrNull {
            it.id != currentTree.id && it.familyName.equals(maternalTreeName, ignoreCase = true)
        }

        val directSpouseIds = seedSubgraph.unions
            .filter { it.partnerAId == person.id || it.partnerBId == person.id }
            .mapNotNull { u ->
                val other = if (u.partnerAId == person.id) u.partnerBId else u.partnerAId
                other.takeIf { it.isNotBlank() }
            }
            .distinct()

        if (existingTree != null) {
            _flipBackStack.update { it + breadcrumb }
            _selectedTreeIdOverride.value = existingTree.id
            _selectedPersonId.value = null
            _collapsedBranchIds.value = null
            localDiskStore?.saveMaternalLink(linkKey, existingTree.id)
            directSpouseIds.forEach { spouseId ->
                localDiskStore?.saveMaternalLink("${existingTree.id}::$spouseId", currentTree.id)
            }
            viewModelScope.launch {
                backend.updateUserPreferences(activeTreeId = existingTree.id)
                // Ensure husband & shared children are synced if tree was previously created without them
                if (seedSubgraph.persons.size > 1) {
                    backend.syncSeededRelativesToTree(
                        tree = existingTree,
                        seedPersonId = seedSubgraph.seedPersonId,
                        seedPersons = seedSubgraph.persons,
                        seedUnions = seedSubgraph.unions
                    )
                }
            }
            _snackbar.value = "Flipped to ${existingTree.familyName}"
            return
        }

        viewModelScope.launch {
            _busy.value = true
            val res = backend.createSeededFamilyTree(
                familyName = maternalTreeName,
                kinshipPack = currentState.kinshipPack,
                seedPersonId = seedSubgraph.seedPersonId,
                seedPersons = seedSubgraph.persons,
                seedUnions = seedSubgraph.unions
            )
            _busy.value = false
            res.onSuccess { newTreeId ->
                localDiskStore?.saveMaternalLink(linkKey, newTreeId)
                directSpouseIds.forEach { spouseId ->
                    localDiskStore?.saveMaternalLink("$newTreeId::$spouseId", currentTree.id)
                }
                _flipBackStack.update { it + breadcrumb }
                _selectedTreeIdOverride.value = newTreeId
                _selectedPersonId.value = null
                _collapsedBranchIds.value = null
                val extraCount = (seedSubgraph.persons.size - 1).coerceAtLeast(0)
                val firstName = cleanName.substringBefore(" ")
                _snackbar.value = if (extraCount > 0) {
                    "Opened $firstName's family tree with spouse & children — add parents anytime!"
                } else {
                    "Created $firstName's starter family tree!"
                }
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "Could not open ${cleanName}'s family tree"
            }
        }
    }

    fun flipCircleBack() {
        val stack = _flipBackStack.value
        val previous = stack.lastOrNull() ?: return
        _flipBackStack.value = stack.dropLast(1)
        _selectedTreeIdOverride.value = previous.treeId
        _selectedPersonId.value = null
        _collapsedBranchIds.value = null
        _focusNodeEvent.value = previous.originPersonId to System.nanoTime()
        viewModelScope.launch {
            backend.updateUserPreferences(activeTreeId = previous.treeId)
        }
    }

    fun changeKinshipPack(pack: KinshipPack) {
        _kinshipPackOverride.value = pack
        val tree = uiState.value.activeTree
        viewModelScope.launch {
            if (tree != null) {
                backend.updateTreeKinshipPack(tree.id, pack)
            } else {
                backend.updateUserPreferences(kinshipPack = pack)
            }
            _snackbar.value = "Kinship pack switched to ${pack.label}"
        }
    }

    fun createFamilyTree(
        familyName: String,
        selfName: String,
        gender: Gender,
        birthYear: Long,
        city: String,
        pack: KinshipPack
    ) {
        viewModelScope.launch {
            _busy.value = true
            val res = backend.createFamilyTree(familyName, selfName, gender, birthYear, city, pack)
            _busy.value = false
            res.onSuccess { treeId ->
                _selectedTreeIdOverride.value = treeId
                _snackbar.value = "Family tree created! Tap yourself to start adding relatives."
            }.onFailure {
                _error.value = it.localizedMessage ?: "Could not create family tree"
            }
        }
    }

    fun joinTreeByCode(code: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = backend.joinTreeByCode(code)
            _busy.value = false
            res.onSuccess { treeId ->
                _selectedTreeIdOverride.value = treeId
                _snackbar.value = "Joined family tree! Ask the tree caretaker to sync or claim your node."
            }.onFailure {
                _error.value = it.localizedMessage ?: "Could not join tree with that code"
            }
        }
    }

    fun syncMembersToTree() {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.syncTreeMembersToSubcollections(tree)
            _busy.value = false
            res.onSuccess { _snackbar.value = "Synced tree access for all ${tree.memberUids.size} members" }
                .onFailure { _error.value = it.localizedMessage ?: "Sync failed" }
        }
    }

    fun findDuplicateCandidates(name: String, birthYear: Long): List<DuplicateCandidate> {
        return DuplicateAndPanchangaEngine.findDuplicateCandidates(
            candidateName = name,
            candidateBirthYear = birthYear,
            existingPersons = uiState.value.persons
        )
    }

    fun addRelative(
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
        coParentFullName: String = "",
        targetUnionId: String? = null,
        existingCoParentId: String? = null
    ) {
        val tree = uiState.value.activeTree ?: return
        val unions = uiState.value.unions
        val persons = uiState.value.persons
        viewModelScope.launch {
            _busy.value = true
            val res = backend.addRelative(
                tree = tree,
                anchorPerson = anchorPerson,
                relation = relation,
                fullName = fullName,
                nickname = nickname,
                gender = gender,
                birthYear = birthYear,
                birthDateIso = birthDateIso,
                deceased = deceased,
                deathDateIso = deathDateIso,
                lunarTithi = lunarTithi,
                city = city,
                bio = bio,
                contactNote = contactNote,
                privacyMode = privacyMode,
                avatarThumbBase64 = avatarThumbBase64,
                anniversaryIso = anniversaryIso,
                existingUnions = unions,
                existingPersons = persons,
                coParentFullName = coParentFullName,
                targetUnionId = targetUnionId,
                existingCoParentId = existingCoParentId
            )
            _busy.value = false
            res.onSuccess { newId ->
                _selectedPersonId.value = newId
                _snackbar.value = when (relation) {
                    AddRelativeRelation.PARENT -> {
                        val hadParent = GraphCycleValidator.parentUnionOf(anchorPerson.id, unions) != null
                        if (hadParent) "Added $fullName to complete both parents"
                        else "Created both parents (Father & Mother) for ${anchorPerson.fullName}"
                    }
                    AddRelativeRelation.CHILD -> "Added $fullName from partner union link"
                    else -> "Added $fullName to ${tree.familyName}"
                }
            }.onFailure {
                _error.value = it.localizedMessage ?: "Failed to add relative"
            }
        }
    }

    fun linkExistingRelative(
        anchorPerson: PersonNode,
        existingPerson: PersonNode,
        relation: AddRelativeRelation,
        coParentFullName: String = "",
        targetUnionId: String? = null,
        existingCoParentId: String? = null
    ) {
        val tree = uiState.value.activeTree ?: return
        val unions = uiState.value.unions
        val persons = uiState.value.persons
        viewModelScope.launch {
            _busy.value = true
            val res = backend.linkExistingRelative(
                tree = tree,
                anchorPerson = anchorPerson,
                existingPerson = existingPerson,
                relation = relation,
                existingUnions = unions,
                existingPersons = persons,
                coParentFullName = coParentFullName,
                targetUnionId = targetUnionId,
                existingCoParentId = existingCoParentId
            )
            _busy.value = false
            res.onSuccess {
                _selectedPersonId.value = existingPerson.id
                _snackbar.value = "Linked ${existingPerson.fullName} — duplicate avoided!"
            }.onFailure {
                _error.value = it.localizedMessage ?: "Failed to link existing relative"
            }
        }
    }

    fun savePersonEdits(draft: PersonNode, expectedRowVersion: Long, forceOverride: Boolean = false) {
        val tree = uiState.value.activeTree ?: return
        val persons = uiState.value.persons
        val unions = uiState.value.unions
        val original = persons.firstOrNull { it.id == draft.id }
        if (original != null) {
            val genderCheck = GraphCycleValidator.validateGenderChange(
                person = original,
                newGender = Gender.fromRaw(draft.gender),
                existingUnions = unions,
                personById = persons.associateBy { it.id }
            )
            if (genderCheck is GraphValidationResult.Rejected) {
                _error.value = genderCheck.reason
                return
            }
        }
        viewModelScope.launch {
            _busy.value = true
            when (val res = backend.updatePersonWithOptimisticLock(tree, draft, expectedRowVersion, forceOverride)) {
                is SavePersonResult.Saved -> {
                    _conflict.value = null
                    _snackbar.value = "Saved ${draft.fullName}"
                }
                is SavePersonResult.Conflict -> {
                    _conflict.value = res.conflict
                }
                is SavePersonResult.Failed -> {
                    _error.value = res.error.localizedMessage ?: "Could not save profile"
                }
            }
            _busy.value = false
        }
    }

    fun claimNodeDirect(person: PersonNode) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.claimPersonNode(tree, person)
            _busy.value = false
            res.onSuccess {
                _snackbar.value = "Profile claimed! Caretaker notified (24h revoke active)."
            }.onFailure {
                _error.value = it.localizedMessage ?: "Could not claim profile"
            }
        }
    }

    fun requestClaimToCaretaker(person: PersonNode, message: String) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.submitClaimRequest(tree, person, message)
            _busy.value = false
            res.onSuccess {
                _snackbar.value = "Claim request sent to caretaker for approval."
            }.onFailure {
                _error.value = it.localizedMessage ?: "Could not submit claim request"
            }
        }
    }

    fun resolveClaimRequest(request: ClaimRequest, approve: Boolean) {
        val tree = uiState.value.activeTree ?: return
        val person = uiState.value.persons.firstOrNull { it.id == request.personId }
        viewModelScope.launch {
            _busy.value = true
            val res = backend.resolveClaimRequest(tree, request, person, approve)
            _busy.value = false
            res.onSuccess {
                _snackbar.value = if (approve) "Claim approved & ownership transferred" else "Claim request declined"
            }.onFailure {
                _error.value = it.localizedMessage ?: "Failed to resolve claim"
            }
        }
    }

    fun revokeClaim24h(person: PersonNode) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.revokePersonClaim(tree, person)
            _busy.value = false
            res.onSuccess {
                _snackbar.value = "Claim reverted under 24-hour caretaker guardrail."
            }.onFailure {
                _error.value = it.localizedMessage ?: "Could not revert claim"
            }
        }
    }

    fun mergeDuplicateNodes(primaryNode: PersonNode, duplicateNode: PersonNode) {
        val tree = uiState.value.activeTree ?: return
        val unions = uiState.value.unions
        viewModelScope.launch {
            _busy.value = true
            val res = backend.mergeDuplicateNodes(tree, primaryNode, duplicateNode, unions)
            _busy.value = false
            res.onSuccess {
                _selectedPersonId.value = primaryNode.id
                _snackbar.value = "Merged ${duplicateNode.fullName} into ${primaryNode.fullName}"
            }.onFailure {
                _error.value = it.localizedMessage ?: "Merge failed"
            }
        }
    }

    fun deletePersonNode(person: PersonNode) {
        val tree = uiState.value.activeTree ?: return
        if (uiState.value.persons.size <= 1) {
            _error.value = "Cannot delete the last remaining member in the family tree."
            return
        }
        val unions = uiState.value.unions
        viewModelScope.launch {
            _busy.value = true
            val res = backend.deletePersonNode(tree, person, unions)
            _busy.value = false
            res.onSuccess {
                if (_selectedPersonId.value == person.id) {
                    _selectedPersonId.value = null
                }
                _snackbar.value = "Deleted ${person.fullName} from ${tree.familyName}"
            }.onFailure {
                _error.value = it.localizedMessage ?: "Could not delete member"
            }
        }
    }

    fun addMemory(
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String = ""
    ) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.addMemory(
                tree = tree,
                title = title,
                caption = caption,
                category = category,
                eventDateIso = eventDateIso,
                photoThumbBase64 = photoThumbBase64,
                taggedPersonIds = taggedPersonIds,
                sharingCircleId = sharingCircleId
            )
            _busy.value = false
            res.onSuccess { _snackbar.value = "Memory added & linked to tagged relatives!" }
                .onFailure { _error.value = it.localizedMessage ?: "Failed to save memory" }
        }
    }

    fun updateMemory(
        memory: FamilyMemory,
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String = memory.sharingCircleId
    ) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.updateMemory(
                tree = tree,
                memory = memory,
                title = title,
                caption = caption,
                category = category,
                eventDateIso = eventDateIso,
                photoThumbBase64 = photoThumbBase64,
                taggedPersonIds = taggedPersonIds,
                sharingCircleId = sharingCircleId
            )
            _busy.value = false
            res.onSuccess { _snackbar.value = "Memory updated!" }
                .onFailure { _error.value = it.localizedMessage ?: "Could not update memory" }
        }
    }

    fun deleteMemory(memory: FamilyMemory) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.deleteMemory(tree, memory)
            _busy.value = false
            res.onSuccess { _snackbar.value = "Deleted '${memory.title}'" }
                .onFailure { _error.value = it.localizedMessage ?: "Could not delete memory" }
        }
    }

    fun createVoiceStory(
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.createVoiceStory(
                tree = tree,
                subject = subject,
                promptText = promptText,
                storyTitle = storyTitle,
                status = status,
                durationSec = durationSec,
                audioBase64 = audioBase64,
                transcriptNote = transcriptNote
            )
            _busy.value = false
            res.onSuccess {
                _snackbar.value = if (status == StoryStatus.RECORDED) {
                    "Voice story preserved for ${subject.fullName}!"
                } else {
                    "Ask-an-Elder prompt sent for ${subject.fullName}"
                }
            }.onFailure {
                _error.value = it.localizedMessage ?: "Could not save voice story"
            }
        }
    }

    fun updateVoiceStory(
        story: VoiceStory,
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.updateVoiceStory(
                tree = tree,
                story = story,
                subject = subject,
                promptText = promptText,
                storyTitle = storyTitle,
                status = status,
                durationSec = durationSec,
                audioBase64 = audioBase64,
                transcriptNote = transcriptNote
            )
            _busy.value = false
            res.onSuccess { _snackbar.value = "Voice story updated!" }
                .onFailure { _error.value = it.localizedMessage ?: "Could not update voice story" }
        }
    }

    fun deleteVoiceStory(story: VoiceStory) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.deleteVoiceStory(tree, story)
            _busy.value = false
            res.onSuccess { _snackbar.value = "Deleted '${story.storyTitle}'" }
                .onFailure { _error.value = it.localizedMessage ?: "Could not delete voice story" }
        }
    }

    fun attachRecordingToPrompt(
        story: VoiceStory,
        storyTitle: String,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.attachRecordingToPrompt(tree, story, storyTitle, durationSec, audioBase64, transcriptNote)
            _busy.value = false
            res.onSuccess { _snackbar.value = "Voice recording attached to story!" }
                .onFailure { _error.value = it.localizedMessage ?: "Could not attach recording" }
        }
    }

    fun createSharingCircle(name: String, description: String, personIds: List<String>) {
        val tree = uiState.value.activeTree ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = backend.createSharingCircle(tree, name, description, personIds)
            _busy.value = false
            res.onSuccess { _snackbar.value = "Sharing circle '$name' created" }
                .onFailure { _error.value = it.localizedMessage ?: "Could not create sharing circle" }
        }
    }

    fun canCurrentUserManageMemory(memory: FamilyMemory): Boolean {
        val treeOwnerUid = uiState.value.activeTree?.ownerUid
        return memory.createdByUid == currentUserId || treeOwnerUid == currentUserId
    }

    fun canCurrentUserManageVoiceStory(story: VoiceStory): Boolean {
        val treeOwnerUid = uiState.value.activeTree?.ownerUid
        return story.createdByUid == currentUserId || treeOwnerUid == currentUserId
    }

    fun canCurrentUserEdit(person: PersonNode): Boolean {
        if (person.caretakerUid == currentUserId || person.claimedByUid == currentUserId) return true
        // Deceased Ancestor Rule: direct parents, children, or tree members can co-edit deceased ancestors
        if (person.deceased) return true
        return false
    }

    fun canCurrentUserDelete(person: PersonNode): Boolean {
        if (uiState.value.persons.size <= 1) return false
        return person.caretakerUid == currentUserId || person.createdByUid == currentUserId
    }

    fun isContactVisibleToCurrentUser(person: PersonNode): Boolean {
        if (person.claimedByUid == currentUserId || person.caretakerUid == currentUserId) return true
        val mode = PrivacyMode.fromRaw(person.privacyMode)
        if (mode == PrivacyMode.PRIVATE) return false
        val kinship = uiState.value.kinshipMap[person.id]
        if (kinship != null && kinship.withinTwoHops) return true
        if (mode == PrivacyMode.SHARING_CIRCLE) {
            val myPersonId = uiState.value.mePersonId
            val circles = uiState.value.sharingCircles
            return circles.any { c ->
                c.id in person.sharingCircleIds &&
                    (currentUserId in c.memberUids || (myPersonId != null && myPersonId in c.personIds))
            }
        }
        return false
    }

    private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class Quintuple<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    private companion object {
        const val TAG = "KinRootVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
