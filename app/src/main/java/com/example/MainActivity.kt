package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FirestoreKinRootBackend
import com.example.data.KinRootBackend
import com.example.data.KinRootMediaRepository
import com.example.data.KinRootTreeRepository
import com.example.data.LocalKinRootBackend
import com.example.data.LocalKinRootDiskStore
import com.example.data.VoiceAudioManager
import com.example.domain.AddRelativeRelation
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.CrossBranchPortalBadge
import com.example.domain.GraphCycleValidator
import com.example.domain.PersonNode
import com.example.domain.StoryStatus
import com.example.domain.VoiceStory
import com.example.ui.KinRootViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOutUser
import com.example.ui.components.BrandLoadingScreen
import com.example.ui.components.FloatingNavBar
import com.example.ui.components.FloatingNavItem
import com.example.ui.directory.RelativesDirectoryScreen
import com.example.ui.memories.MemoriesScreen
import com.example.ui.onboarding.BotanicalOnboardingFlow
import com.example.ui.sheets.AddOrEditPersonDialog
import com.example.ui.sheets.CrossBranchFamilySheet
import com.example.ui.sheets.DeletePersonConfirmDialog
import com.example.ui.sheets.GovernanceHubSheet
import com.example.ui.sheets.MergeDuplicateDialog
import com.example.ui.sheets.PersonBottomSheet
import com.example.ui.sheets.VersionConflictDialog
import com.example.ui.theme.KinRootTheme
import com.example.ui.tree.InfiniteTreeCanvasScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            KinRootTheme(darkTheme = false) {
                AppContent()
            }
        }
    }
}

private val mainTabs = listOf(
    FloatingNavItem("Tree", Icons.Rounded.AccountTree, Icons.Outlined.AccountTree, "nav_tab_tree"),
    FloatingNavItem("Memories", Icons.Rounded.PhotoLibrary, Icons.Outlined.PhotoLibrary, "nav_tab_memories"),
    FloatingNavItem("Relatives", Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_tab_relatives")
)

private data class AddRelativeDialogState(
    val anchor: PersonNode,
    val relation: AddRelativeRelation,
    val allowCustomizeRelation: Boolean = false
)

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var showSignInScreen by remember { mutableStateOf(false) }
    var showLaunchSplash by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1150L)
        showLaunchSplash = false
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                showSignInScreen = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    Crossfade(
        targetState = showLaunchSplash,
        animationSpec = tween(durationMillis = 360),
        label = "launch_splash_crossfade"
    ) { showingSplash ->
        if (showingSplash) {
            BrandLoadingScreen()
        } else {
            val user = currentUser
            when {
                user != null -> {
                    key(user.uid) {
                        KinRootShell(
                            currentUserId = user.uid,
                            userDisplayName = user.displayName ?: "Family Member",
                            userEmail = user.email,
                            localGuestMode = false,
                            onRequestSignIn = {},
                            onSignedOut = { currentUser = null }
                        )
                    }
                }
                showSignInScreen -> {
                    BackHandler { showSignInScreen = false }
                    AuthScreen(
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                            showSignInScreen = false
                        },
                        onSkipSignIn = { showSignInScreen = false }
                    )
                }
                else -> {
                    key("local_guest_user") {
                        KinRootShell(
                            currentUserId = "local_guest_user",
                            userDisplayName = "Guest Explorer",
                            userEmail = null,
                            localGuestMode = true,
                            onRequestSignIn = { showSignInScreen = true },
                            onSignedOut = {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KinRootShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
    localGuestMode: Boolean,
    onRequestSignIn: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val audioManager = remember(context) { VoiceAudioManager(context.applicationContext) }

    DisposableEffect(audioManager) {
        onDispose { audioManager.release() }
    }

    val viewModel: KinRootViewModel = viewModel(
        key = "${currentUserId}_${if (localGuestMode) "local" else "cloud"}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val diskStore = LocalKinRootDiskStore(app.applicationContext)
                val backend: KinRootBackend = if (localGuestMode) {
                    LocalKinRootBackend(
                        localUserId = currentUserId,
                        localDisplayName = userDisplayName,
                        diskStore = diskStore
                    )
                } else {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    runCatching {
                        db.firestoreSettings = firestoreSettings {
                            setLocalCacheSettings(persistentCacheSettings {})
                        }
                    }
                    val treeRepo = KinRootTreeRepository(db)
                    val mediaRepo = KinRootMediaRepository(db, treeRepo)
                    FirestoreKinRootBackend(treeRepo, mediaRepo)
                }
                KinRootViewModel(
                    backend = backend,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    localGuestMode = localGuestMode,
                    localDiskStore = diskStore
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recenterTrigger by viewModel.recenterEvent.collectAsStateWithLifecycle()
    val focusPersonEvent by viewModel.focusNodeEvent.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showGovernanceHub by remember { mutableStateOf(false) }
    val uiPrefs = remember(context) {
        context.getSharedPreferences("kinroot_ui_prefs", android.content.Context.MODE_PRIVATE)
    }
    var showBotanicalOnboarding by remember {
        mutableStateOf(!uiPrefs.getBoolean("botanical_onboarding_seen", false))
    }
    var playingStoryId by remember { mutableStateOf<String?>(null) }
    var activeCrossBranchBadge by remember { mutableStateOf<CrossBranchPortalBadge?>(null) }

    // Dialog states for Add / Edit / Merge / Ask Elder
    var addDialogState by remember { mutableStateOf<AddRelativeDialogState?>(null) }
    var editDialogPerson by remember { mutableStateOf<PersonNode?>(null) }
    var mergeDialogPerson by remember { mutableStateOf<PersonNode?>(null) }
    var deleteDialogPerson by remember { mutableStateOf<PersonNode?>(null) }

    BackHandler(
        enabled = selectedTab != 0 ||
            state.selectedPersonId != null ||
            activeCrossBranchBadge != null ||
            state.flipBackStack.isNotEmpty()
    ) {
        when {
            activeCrossBranchBadge != null -> activeCrossBranchBadge = null
            state.selectedPersonId != null -> viewModel.selectPerson(null)
            state.flipBackStack.isNotEmpty() && selectedTab == 0 -> viewModel.flipCircleBack()
            selectedTab != 0 -> selectedTab = 0
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    fun togglePlayStory(story: VoiceStory) {
        if (playingStoryId == story.id) {
            audioManager.stopPlayback()
            playingStoryId = null
        } else {
            val started = audioManager.playBase64Audio(story.audioBase64) {
                playingStoryId = null
            }
            playingStoryId = if (started) story.id else null
        }
    }

    if (showBotanicalOnboarding) {
        BotanicalOnboardingFlow(
            initialSelfName = userDisplayName,
            onCompleteTree = { selfName, fatherName, motherName ->
                uiPrefs.edit().putBoolean("botanical_onboarding_seen", true).apply()
                showBotanicalOnboarding = false
                viewModel.createOnboardingThreeLeafTree(selfName, fatherName, motherName)
            },
            onSkipToTree = {
                uiPrefs.edit().putBoolean("botanical_onboarding_seen", true).apply()
                showBotanicalOnboarding = false
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val floatingNavBottomClearance = if (useNavigationRail) 16.dp else 90.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (!useNavigationRail) {
                        Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 80.dp)
                    } else {
                        Modifier.navigationBarsPadding()
                    }
                )
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        mainTabs.forEachIndexed { idx, tab ->
                            val selected = selectedTab == idx
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.title
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.title,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (state.loading && state.activeTree == null) {
                        BrandLoadingScreen(statusLabel = "SYNCING FAMILY TREE")
                    } else {
                        when (selectedTab) {
                            0 -> InfiniteTreeCanvasScreen(
                                state = state,
                                recenterTrigger = recenterTrigger,
                                focusPersonEvent = focusPersonEvent,
                                onSelectPerson = { viewModel.selectPerson(it) },
                                onFocusPerson = { viewModel.revealPersonOnCanvas(it) },
                                onToggleBranch = { viewModel.toggleBranchCollapsed(it) },
                                onExpandAllBranches = { viewModel.expandAllBranches() },
                                onCollapseToOverview = { viewModel.collapseToTopFourGenerations() },
                                onOpenGovernanceHub = { showGovernanceHub = true },
                                onChangeKinshipPack = { viewModel.changeKinshipPack(it) },
                                onCreateTree = { fam, self, gen, by, city, pack ->
                                    viewModel.createFamilyTree(fam, self, gen, by, city, pack)
                                },
                                onJoinTreeByCode = { viewModel.joinTreeByCode(it) },
                                onMilestoneClicked = { m ->
                                    if (m.personId != null) viewModel.selectPerson(m.personId)
                                    else selectedTab = 1
                                },
                                onQuickAddRelative = { anchor ->
                                    val personMap = state.persons.associateBy { it.id }
                                    val pUnion = GraphCycleValidator.parentUnionOf(anchor.id, state.unions)
                                    val alreadyHasParents = pUnion != null &&
                                        GraphCycleValidator.isCompleteTwoParentUnion(pUnion, personMap)
                                    addDialogState = AddRelativeDialogState(
                                        anchor = anchor,
                                        relation = if (alreadyHasParents) {
                                            AddRelativeRelation.CHILD
                                        } else {
                                            AddRelativeRelation.PARENT
                                        }
                                    )
                                },
                                onAddSpecificRelative = { anchor, rel ->
                                    addDialogState = AddRelativeDialogState(anchor, rel)
                                },
                                onFlipToMaternalTree = { externalSpouse ->
                                    viewModel.flipCircleToExternalSpouseTree(externalSpouse)
                                },
                                onFlipBack = {
                                    viewModel.flipCircleBack()
                                },
                                onTapUnionHeart = { bar ->
                                    val partnerAnchor = state.persons.firstOrNull { it.id == bar.union.partnerAId }
                                        ?: state.persons.firstOrNull { it.id == bar.union.partnerBId }
                                    if (partnerAnchor != null) {
                                        addDialogState = AddRelativeDialogState(partnerAnchor, AddRelativeRelation.CHILD)
                                    }
                                },
                                onTapCrossBranchBadge = { badge ->
                                    activeCrossBranchBadge = badge
                                },
                                onRecenterOnMe = { viewModel.triggerRecenterOnMe() },
                                onInvitePerson = { person ->
                                    val familyName = state.activeTree?.familyName ?: "Family Tree"
                                    val treeCode = state.activeTree?.treeCode.orEmpty()
                                    val shareText = "Join our $familyName tree! " +
                                        "Use Tree Code: $treeCode and claim ${person.fullName} " +
                                        "(Node Invite: ${person.inviteCode})."
                                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                        type = "text/plain"
                                    }
                                    context.startActivity(android.content.Intent.createChooser(sendIntent, "Invite Relative"))
                                },
                                onRequestSignIn = onRequestSignIn,
                                bottomControlsPadding = floatingNavBottomClearance
                            )

                            1 -> MemoriesScreen(
                                state = state,
                                audioManager = audioManager,
                                playingStoryId = playingStoryId,
                                onTogglePlayStory = ::togglePlayStory,
                                onAddMemory = { title, cap, cat, date, thumb, tags, circle ->
                                    viewModel.addMemory(title, cap, cat, date, thumb, tags, circle)
                                },
                                onUpdateMemory = { mem, title, cap, cat, date, thumb, tags, circle ->
                                    viewModel.updateMemory(mem, title, cap, cat, date, thumb, tags, circle)
                                },
                                onDeleteMemory = { mem ->
                                    viewModel.deleteMemory(mem)
                                },
                                onCreateVoiceStory = { subj, prompt, title, status, dur, b64, note ->
                                    viewModel.createVoiceStory(subj, prompt, title, status, dur, b64, note)
                                },
                                onUpdateVoiceStory = { story, subj, prompt, title, status, dur, b64, note ->
                                    if (playingStoryId == story.id) {
                                        audioManager.stopPlayback()
                                        playingStoryId = null
                                    }
                                    viewModel.updateVoiceStory(story, subj, prompt, title, status, dur, b64, note)
                                },
                                onDeleteVoiceStory = { story ->
                                    if (playingStoryId == story.id) {
                                        audioManager.stopPlayback()
                                        playingStoryId = null
                                    }
                                    viewModel.deleteVoiceStory(story)
                                },
                                onAttachRecordingToPrompt = { story, title, dur, b64, note ->
                                    viewModel.attachRecordingToPrompt(story, title, dur, b64, note)
                                },
                                canManageMemory = { mem -> viewModel.canCurrentUserManageMemory(mem) },
                                canManageVoiceStory = { story -> viewModel.canCurrentUserManageVoiceStory(story) },
                                onJumpToPerson = { pid ->
                                    selectedTab = 0
                                    viewModel.selectPerson(pid)
                                },
                                bottomContentPadding = floatingNavBottomClearance + 24.dp
                            )

                            2 -> RelativesDirectoryScreen(
                                state = state,
                                onSelectPersonOnTree = { pid ->
                                    selectedTab = 0
                                    viewModel.selectPerson(pid)
                                },
                                onAddLeaf = {
                                    val anchor = state.selectedPerson
                                        ?: state.persons.firstOrNull { it.id == state.mePersonId }
                                        ?: state.persons.firstOrNull()
                                    if (anchor != null) {
                                        addDialogState = AddRelativeDialogState(
                                            anchor = anchor,
                                            relation = AddRelativeRelation.CHILD,
                                            allowCustomizeRelation = true
                                        )
                                    }
                                },
                                bottomContentPadding = floatingNavBottomClearance + 24.dp
                            )
                        }
                    }

                    if (!useNavigationRail) {
                        FloatingNavBar(
                            items = mainTabs,
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }

    // Focused Cross-Branch Family Mini-View Sheet (opened from Portal Badges)
    activeCrossBranchBadge?.let { badge ->
        val crossUnion = state.unions.firstOrNull { it.id == badge.unionId }
        if (crossUnion != null) {
            CrossBranchFamilySheet(
                union = crossUnion,
                focusPartnerId = badge.ownerPersonId,
                persons = state.persons,
                unions = state.unions,
                kinshipMap = state.kinshipMap,
                onDismiss = { activeCrossBranchBadge = null },
                onSelectPerson = { pid -> viewModel.selectPerson(pid) },
                onJumpToPerson = { pid -> viewModel.revealPersonOnCanvas(pid) },
                onShowBothBranchesOnTree = { u -> viewModel.expandCrossBranchUnion(u) }
            )
        }
    }

    // Slide-Up Person Bottom Sheet
    state.selectedPerson?.let { person ->
        val taggedMemories = remember(state.memories, person.id) {
            state.memories.filter { person.id in it.taggedPersonIds }
        }
        val personStories = remember(state.voiceStories, person.id) {
            state.voiceStories.filter { it.subjectPersonId == person.id }
        }
        val hasBothParents = remember(state.persons, state.unions, person.id) {
            val personMap = state.persons.associateBy { it.id }
            val pUnion = GraphCycleValidator.parentUnionOf(person.id, state.unions)
            pUnion != null && GraphCycleValidator.isCompleteTwoParentUnion(pUnion, personMap)
        }
        val maternalFlipTarget = remember(state.persons, state.unions, person.id) {
            CircularTreeLayoutEngine.resolveMaternalFlipTarget(
                person = person,
                persons = state.persons,
                unions = state.unions
            )
        }
        PersonBottomSheet(
            person = person,
            treeCode = state.activeTree?.treeCode.orEmpty(),
            familyName = state.activeTree?.familyName.orEmpty(),
            currentUserId = currentUserId,
            kinship = state.kinshipMap[person.id],
            canEdit = viewModel.canCurrentUserEdit(person),
            canDelete = viewModel.canCurrentUserDelete(person),
            hasBothParents = hasBothParents,
            maternalFlipTarget = maternalFlipTarget,
            contactVisible = viewModel.isContactVisibleToCurrentUser(person),
            taggedMemories = taggedMemories,
            voiceStories = personStories,
            playingStoryId = playingStoryId,
            onDismiss = { viewModel.selectPerson(null) },
            onAddRelative = { rel -> addDialogState = AddRelativeDialogState(person, rel) },
            onFlipToMaternalTree = { targetPerson ->
                viewModel.selectPerson(null)
                selectedTab = 0
                viewModel.flipCircleToExternalSpouseTree(targetPerson)
            },
            onEditPerson = { editDialogPerson = person },
            onDeletePerson = { deleteDialogPerson = person },
            onClaimDirect = { viewModel.claimNodeDirect(person) },
            onRequestClaim = {
                viewModel.requestClaimToCaretaker(person, "Hi! This is my profile on the family tree.")
            },
            onRevokeClaim24h = { viewModel.revokeClaim24h(person) },
            onOpenMergeDialog = { mergeDialogPerson = person },
            onAskElderPrompt = {
                viewModel.selectPerson(null)
                selectedTab = 1
                viewModel.createVoiceStory(
                    subject = person,
                    promptText = "Tell us a favorite childhood memory from ${person.city.ifBlank { "your hometown" }}!",
                    storyTitle = "Story Request for ${person.fullName.substringBefore(" ")}",
                    status = StoryStatus.PROMPTED,
                    durationSec = 0L,
                    audioBase64 = "",
                    transcriptNote = ""
                )
            },
            onTogglePlayStory = ::togglePlayStory
        )
    }

    // Add Relative Dialog with Fuzzy Duplicate Check & 2-Parent / Partner-Link Rules
    addDialogState?.let { dlg ->
        val anchor = dlg.anchor
        val rel = dlg.relation
        AddOrEditPersonDialog(
            modeTitle = "Add ${rel.label} of ${anchor.fullName.substringBefore(" ")}",
            initialPerson = null,
            relation = rel,
            anchorPerson = anchor,
            existingRelatives = state.persons.filter { it.id != anchor.id },
            existingUnions = state.unions,
            allowCustomizeRelation = dlg.allowCustomizeRelation,
            allRelatives = state.persons,
            onChangeTargetRelation = { newAnchor, newRel ->
                addDialogState = dlg.copy(anchor = newAnchor, relation = newRel)
            },
            onCheckDuplicates = { name, year -> viewModel.findDuplicateCandidates(name, year) },
            onLinkExisting = { existing, coParentName, targetUnionId, existingCoParentId ->
                viewModel.linkExistingRelative(
                    anchorPerson = anchor,
                    existingPerson = existing,
                    relation = rel,
                    coParentFullName = coParentName,
                    targetUnionId = targetUnionId,
                    existingCoParentId = existingCoParentId
                )
                addDialogState = null
            },
            onConfirmCreate = { fullName, nick, gender, by, dob, dec, deathIso, tithi, city, bio, contact, priv, avatar, anniv, coParentName, targetUnionId, existingCoParentId ->
                viewModel.addRelative(
                    anchorPerson = anchor,
                    relation = rel,
                    fullName = fullName,
                    nickname = nick,
                    gender = gender,
                    birthYear = by,
                    birthDateIso = dob,
                    deceased = dec,
                    deathDateIso = deathIso,
                    lunarTithi = tithi,
                    city = city,
                    bio = bio,
                    contactNote = contact,
                    privacyMode = priv,
                    avatarThumbBase64 = avatar,
                    anniversaryIso = anniv,
                    coParentFullName = coParentName,
                    targetUnionId = targetUnionId,
                    existingCoParentId = existingCoParentId
                )
                addDialogState = null
            },
            onConfirmEdit = {},
            onDismiss = { addDialogState = null }
        )
    }

    // Edit Person Dialog (with rowVersion Optimistic Concurrency & Gender Integrity Guard)
    editDialogPerson?.let { person ->
        AddOrEditPersonDialog(
            modeTitle = "Edit ${person.fullName}",
            initialPerson = person,
            relation = null,
            existingRelatives = state.persons.filter { it.id != person.id },
            existingUnions = state.unions,
            onCheckDuplicates = { _, _ -> emptyList() },
            onLinkExisting = { _, _, _, _ -> },
            onConfirmCreate = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
            onConfirmEdit = { updated ->
                viewModel.savePersonEdits(updated, expectedRowVersion = person.rowVersion)
                editDialogPerson = null
            },
            onDismiss = { editDialogPerson = null }
        )
    }

    // Atomic Merge Duplicate Dialog
    mergeDialogPerson?.let { primary ->
        val candidates = remember(state.persons, primary.id) {
            state.persons.filter { it.id != primary.id }
        }
        MergeDuplicateDialog(
            primaryPerson = primary,
            candidates = candidates,
            onConfirmMerge = { duplicate ->
                viewModel.mergeDuplicateNodes(primary, duplicate)
                mergeDialogPerson = null
            },
            onDismiss = { mergeDialogPerson = null }
        )
    }

    // Delete Member Confirmation Dialog
    deleteDialogPerson?.let { personToDelete ->
        DeletePersonConfirmDialog(
            person = personToDelete,
            onConfirmDelete = {
                viewModel.deletePersonNode(personToDelete)
                deleteDialogPerson = null
            },
            onDismiss = { deleteDialogPerson = null }
        )
    }

    // 409 Version Conflict Resolution Dialog
    state.versionConflict?.let { conflict ->
        VersionConflictDialog(
            conflict = conflict,
            onKeepMine = {
                viewModel.savePersonEdits(
                    draft = conflict.localDraft,
                    expectedRowVersion = conflict.serverLatest.rowVersion,
                    forceOverride = true
                )
            },
            onUseLatest = { viewModel.dismissConflict() }
        )
    }

    // Governance & Family Hub Sheet
    if (showGovernanceHub) {
        GovernanceHubSheet(
            state = state,
            onDismiss = { showGovernanceHub = false },
            onSwitchTree = {
                viewModel.switchActiveTree(it)
                showGovernanceHub = false
            },
            onJoinTreeByCode = { viewModel.joinTreeByCode(it) },
            onSyncMembers = { viewModel.syncMembersToTree() },
            onResolveClaimRequest = { req, approve -> viewModel.resolveClaimRequest(req, approve) },
            onCreateSharingCircle = { name, desc, pids -> viewModel.createSharingCircle(name, desc, pids) },
            onOpenSignIn = {
                showGovernanceHub = false
                onRequestSignIn()
            },
            onBackupLocalToCloud = {
                viewModel.backupLocalTreeToCloud()
            },
            onStartPlantNewTree = {
                showGovernanceHub = false
                showBotanicalOnboarding = true
            },
            onSignOut = {
                showGovernanceHub = false
                audioManager.release()
                signOutUser(credentialManager, scope, onSignOutComplete = onSignedOut)
            }
        )
    }
}
