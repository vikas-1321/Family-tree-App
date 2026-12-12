package com.example.ui.tree

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaUtils
import com.example.domain.AddRelativeRelation
import com.example.domain.CrossBranchPortalBadge
import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.KinshipPack
import com.example.domain.KinshipResult
import com.example.domain.MilestoneItem
import com.example.domain.MilestoneKind
import com.example.domain.PersonNode
import com.example.domain.UnionBarLayout
import com.example.ui.KinRootUiState
import com.example.ui.components.GenderSelectorSection
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.LocalKinRootColors
import java.util.Locale
import kotlin.math.abs

@Composable
fun InfiniteTreeCanvasScreen(
    state: KinRootUiState,
    recenterTrigger: Long,
    focusPersonEvent: Pair<String, Long>? = null,
    onSelectPerson: (String) -> Unit,
    onFocusPerson: (String) -> Unit = { onSelectPerson(it) },
    onToggleBranch: (String) -> Unit,
    onExpandAllBranches: () -> Unit,
    onCollapseToOverview: () -> Unit = {},
    onOpenGovernanceHub: () -> Unit,
    onChangeKinshipPack: (KinshipPack) -> Unit,
    onCreateTree: (String, String, Gender, Long, String, KinshipPack) -> Unit,
    onJoinTreeByCode: (String) -> Unit,
    onMilestoneClicked: (MilestoneItem) -> Unit,
    onQuickAddRelative: (PersonNode) -> Unit,
    onAddSpecificRelative: (PersonNode, AddRelativeRelation) -> Unit = { p, _ -> onQuickAddRelative(p) },
    onFlipToMaternalTree: (PersonNode) -> Unit = {},
    onFlipBack: () -> Unit = {},
    onTapUnionHeart: (UnionBarLayout) -> Unit = {},
    onTapCrossBranchBadge: (CrossBranchPortalBadge) -> Unit = {},
    onRecenterOnMe: () -> Unit = {},
    onInvitePerson: (PersonNode) -> Unit = { onSelectPerson(it.id) },
    onRequestSignIn: () -> Unit = {},
    bottomControlsPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    if (state.activeTree == null && !state.loading) {
        EmptyTreeOnboarding(
            defaultSelfName = state.userDisplayName,
            localGuestMode = state.localGuestMode,
            busy = state.busy,
            onCreateTree = onCreateTree,
            onJoinTreeByCode = onJoinTreeByCode,
            onRequestSignIn = onRequestSignIn,
            bottomContentPadding = bottomControlsPadding,
            modifier = modifier
        )
        return
    }

    val quickAnchor = state.selectedPerson
        ?: state.persons.firstOrNull { it.id == state.mePersonId }
        ?: state.persons.firstOrNull()

    var viewMode by rememberSaveable { mutableStateOf(TreeViewMode.CLASSIC) }
    var flipBackTrigger by remember { mutableStateOf(0L) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val density = LocalDensity.current.density

    val searchMatches = remember(state.persons, state.kinshipMap, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val filtered = if (q.isEmpty()) {
            state.persons
        } else {
            state.persons.filter { person ->
                val kin = state.kinshipMap[person.id]
                person.fullName.lowercase(Locale.US).contains(q) ||
                    person.nickname.lowercase(Locale.US).contains(q) ||
                    person.city.lowercase(Locale.US).contains(q) ||
                    (kin?.formattedTerm?.lowercase(Locale.US)?.contains(q) == true) ||
                    (kin?.englishFallback?.lowercase(Locale.US)?.contains(q) == true)
            }
        }
        filtered
            .sortedWith(
                compareBy<PersonNode> { state.kinshipMap[it.id]?.hopDistance ?: 99 }
                    .thenBy { it.fullName.lowercase(Locale.US) }
            )
            .take(8)
    }

    // Smooth 3D card-flip reveal when flipping into/out of maternal family trees in Linear Tree view
    val classicFlipRotationY = remember { Animatable(0f) }
    var lastObservedTreeId by remember { mutableStateOf(state.activeTree?.id) }
    var lastObservedFlipDepth by remember { mutableIntStateOf(state.flipBackStack.size) }
    LaunchedEffect(state.activeTree?.id, state.flipBackStack.size, viewMode) {
        val currentTreeId = state.activeTree?.id
        val currentDepth = state.flipBackStack.size
        if (viewMode == TreeViewMode.CLASSIC && currentTreeId != null && lastObservedTreeId != null && currentTreeId != lastObservedTreeId) {
            val startDeg = if (currentDepth >= lastObservedFlipDepth) -72f else 72f
            classicFlipRotationY.snapTo(startDeg)
            classicFlipRotationY.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
        lastObservedTreeId = currentTreeId
        lastObservedFlipDepth = currentDepth
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (viewMode == TreeViewMode.CLASSIC) {
            // Existing Interactive Couple-Card Linear Family Tree (with 3D flip reveal on maternal flip)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val flipDeg = classicFlipRotationY.value
                        rotationY = flipDeg
                        cameraDistance = 14f * density
                        val shrink = 1f - (abs(flipDeg) / 90f) * 0.06f
                        scaleX = shrink
                        scaleY = shrink
                    }
            ) {
                InteractiveNestedFamilyTree(
                    activeTreeId = state.activeTree?.id,
                    layout = state.layout,
                    kinshipMap = state.kinshipMap,
                    mePersonId = state.mePersonId,
                    selectedPersonId = state.selectedPersonId,
                    quickAnchor = quickAnchor,
                    recenterTrigger = recenterTrigger,
                    focusPersonEvent = focusPersonEvent,
                    onSelectPerson = onSelectPerson,
                    onToggleBranch = onToggleBranch,
                    onExpandAllBranches = onExpandAllBranches,
                    onCollapseToOverview = onCollapseToOverview,
                    onQuickAddRelative = onQuickAddRelative,
                    onTapUnionHeart = onTapUnionHeart,
                    onTapCrossBranchBadge = onTapCrossBranchBadge,
                    onRecenterOnMe = onRecenterOnMe,
                    onInvitePerson = onInvitePerson,
                    bottomControlsPadding = bottomControlsPadding,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Guided Maternal Starter Card in Linear Tree when flipped into a newly created maternal tree
            val originName = state.flipBackStack.lastOrNull()?.originPersonName
            val seedCandidate = if (state.flipBackStack.isNotEmpty()) {
                state.persons.firstOrNull { p ->
                    originName != null && p.fullName.equals(originName, ignoreCase = true)
                } ?: state.persons.firstOrNull()
            } else {
                null
            }
            val seedHasParents = seedCandidate != null &&
                GraphCycleValidator.parentUnionOf(seedCandidate.id, state.unions) != null
            val classicStarterSeed = if (state.selectedPersonId == null && seedCandidate != null && !seedHasParents) {
                seedCandidate
            } else {
                null
            }
            AnimatedVisibility(
                visible = classicStarterSeed != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = bottomControlsPadding + 68.dp)
            ) {
                if (classicStarterSeed != null) {
                    CircularMaternalStarterCard(
                        seedPerson = classicStarterSeed,
                        onAddParent = { onAddSpecificRelative(it, AddRelativeRelation.PARENT) },
                        onAddSibling = { onAddSpecificRelative(it, AddRelativeRelation.SIBLING) }
                    )
                }
            }
        } else {
            // Concentric Radial Circular Family Tree View
            InteractiveCircularFamilyTree(
                activeTreeId = state.activeTree?.id,
                persons = state.persons,
                unions = state.unions,
                kinshipMap = state.kinshipMap,
                mePersonId = state.mePersonId,
                flipBackStack = state.flipBackStack,
                flipBackRequestTrigger = flipBackTrigger,
                recenterTrigger = recenterTrigger,
                focusPersonEvent = focusPersonEvent,
                onOpenPersonProfile = onSelectPerson,
                onQuickAddRelative = onQuickAddRelative,
                onAddSpecificRelative = onAddSpecificRelative,
                onFlipToMaternalTree = onFlipToMaternalTree,
                onFlipBack = onFlipBack,
                bottomControlsPadding = bottomControlsPadding,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Floating Chrome: Family Tree Header + Search Overlay + View Mode Switcher + Milestone Pills
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp, start = 14.dp, end = 14.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopTreeToolbar(
                familyName = state.activeTree?.familyName ?: "Family Tree",
                memberCount = state.persons.size,
                generationCount = state.layout.generationBands.size,
                pendingClaims = state.claimRequests.count { it.status == "PENDING" },
                kinshipPack = state.kinshipPack,
                searchActive = searchOpen,
                onToggleSearch = {
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                },
                onChangeKinshipPack = onChangeKinshipPack,
                onOpenGovernanceHub = onOpenGovernanceHub
            )

            // Expandable Floating Search Panel on Tree Page
            AnimatedVisibility(
                visible = searchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                TreeSearchOverlayCard(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    matches = searchMatches,
                    kinshipMap = state.kinshipMap,
                    onSelectMatch = { person ->
                        searchOpen = false
                        searchQuery = ""
                        onFocusPerson(person.id)
                    },
                    onClose = {
                        searchOpen = false
                        searchQuery = ""
                    }
                )
            }

            // Segmented Tree / Circular View Switcher + Floating Milestone Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TreeViewModeSwitcher(
                    activeMode = viewMode,
                    onSelectMode = { viewMode = it }
                )

                if (state.milestones.isNotEmpty()) {
                    state.milestones.take(6).forEach { milestone ->
                        FloatingMilestonePill(
                            milestone = milestone,
                            onClick = { onMilestoneClicked(milestone) }
                        )
                    }
                }
            }

            // "Flip Back" Breadcrumb Pill when viewing a flipped maternal family tree
            val previousTree = state.flipBackStack.lastOrNull()
            if (previousTree != null) {
                CircularFlipBackBreadcrumb(
                    previousBreadcrumb = previousTree,
                    depth = state.flipBackStack.size,
                    onFlipBack = {
                        if (viewMode == TreeViewMode.CIRCULAR) {
                            flipBackTrigger += 1L
                        } else {
                            onFlipBack()
                        }
                    }
                )
            }
        }
    }
}

private enum class TreeViewMode {
    CLASSIC,
    CIRCULAR
}

@Composable
private fun TreeSearchOverlayCard(
    query: String,
    onQueryChange: (String) -> Unit,
    matches: List<PersonNode>,
    kinshipMap: Map<String, KinshipResult>,
    onSelectMatch: (PersonNode) -> Unit,
    onClose: () -> Unit
) {
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = semanticColors.surfaceContainerLowest.copy(alpha = 0.98f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tree_search_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search relative, relation, or city...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tree_search_input")
                    )
                }
                IconButton(
                    onClick = {
                        if (query.isNotEmpty()) onQueryChange("") else onClose()
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (query.isNotEmpty()) "Clear search" else "Close search",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

            if (matches.isEmpty()) {
                Text(
                    text = "No matching relatives in this tree",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp)
                ) {
                    matches.forEach { person ->
                        val bmp = remember(person.avatarThumbBase64) {
                            MediaUtils.decodeBase64Image(person.avatarThumbBase64)
                        }
                        val kin = kinshipMap[person.id]
                        val meta = listOfNotNull(
                            kin?.formattedTerm?.takeIf { it.isNotBlank() } ?: kin?.englishFallback?.takeIf { it.isNotBlank() },
                            person.city.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable { onSelectMatch(person) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .testTag("tree_search_result_${person.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MemberAvatar(
                                gender = Gender.fromRaw(person.gender),
                                avatarBitmap = bmp,
                                contentDescription = "${person.fullName} portrait",
                                size = 34.dp,
                                borderWidth = 1.5.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = person.fullName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = "Locate ${person.fullName} on tree",
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TreeViewModeSwitcher(
    activeMode: TreeViewMode,
    onSelectMode: (TreeViewMode) -> Unit
) {
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(50),
        color = semanticColors.surfaceContainerLowest.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, semanticColors.subtleBorder),
        shadowElevation = 3.dp,
        modifier = Modifier.testTag("tree_view_mode_switcher")
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val classicSelected = activeMode == TreeViewMode.CLASSIC
            Surface(
                shape = RoundedCornerShape(50),
                color = if (classicSelected) colorScheme.primary else semanticColors.surfaceContainerLowest,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelectMode(TreeViewMode.CLASSIC) }
                    .testTag("view_mode_classic_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountTree,
                        contentDescription = "Classic tree view",
                        tint = if (classicSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Tree",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = if (classicSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant
                    )
                }
            }

            val circularSelected = activeMode == TreeViewMode.CIRCULAR
            Surface(
                shape = RoundedCornerShape(50),
                color = if (circularSelected) colorScheme.primary else semanticColors.surfaceContainerLowest,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelectMode(TreeViewMode.CIRCULAR) }
                    .testTag("view_mode_circular_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DonutLarge,
                        contentDescription = "Circular radial tree view",
                        tint = if (circularSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Circular",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = if (circularSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TopTreeToolbar(
    familyName: String,
    memberCount: Int,
    generationCount: Int,
    pendingClaims: Int,
    kinshipPack: KinshipPack,
    searchActive: Boolean,
    onToggleSearch: () -> Unit,
    onChangeKinshipPack: (KinshipPack) -> Unit,
    onOpenGovernanceHub: () -> Unit
) {
    var packMenuOpen by remember { mutableStateOf(false) }
    val semanticColors = LocalKinRootColors.current

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = semanticColors.surfaceContainerLowest.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, semanticColors.subtleBorder),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = androidx.compose.ui.graphics.Color(0xFFF0F5EF),
                border = BorderStroke(1.dp, semanticColors.subtleBorder),
                modifier = Modifier.size(38.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_logo_art),
                    contentDescription = "Family tree logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = familyName,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                        letterSpacing = (-0.2).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val genText = if (generationCount > 0) "$generationCount gens" else ""
                val subtitle = listOf("$memberCount kin", genText)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(6.dp))

            // Quick Search Button
            IconButton(
                onClick = onToggleSearch,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("tree_search_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (searchActive) MaterialTheme.colorScheme.primary
                            else semanticColors.surfaceContainerLow
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = if (searchActive) "Close tree search" else "Search family tree",
                        tint = if (searchActive) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(Modifier.width(2.dp))

            // Regional Kinship Language Toggle Pill (e.g. ಕನ್ನಡ)
            Box {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = semanticColors.surfaceContainerLow,
                    border = BorderStroke(1.dp, semanticColors.subtleBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { packMenuOpen = true }
                        .testTag("kinship_pack_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Select regional kinship language",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = kinshipPack.nativeTag,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                DropdownMenu(
                    expanded = packMenuOpen,
                    onDismissRequest = { packMenuOpen = false }
                ) {
                    KinshipPack.entries.forEach { pack ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "${pack.label} (${pack.nativeTag})",
                                    fontWeight = if (pack == kinshipPack) FontWeight.Bold else FontWeight.Normal,
                                    color = if (pack == kinshipPack) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                packMenuOpen = false
                                onChangeKinshipPack(pack)
                            }
                        )
                    }
                }
            }

            // Governance & Tree Hub Settings Gear Button
            Box {
                IconButton(
                    onClick = onOpenGovernanceHub,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("governance_hub_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Open family hub and governance",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
                if (pendingClaims > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingMilestonePill(
    milestone: MilestoneItem,
    onClick: () -> Unit
) {
    val semanticColors = LocalKinRootColors.current
    val icon = when (milestone.kind) {
        MilestoneKind.BIRTHDAY -> Icons.Rounded.Cake
        MilestoneKind.ANNIVERSARY -> Icons.Rounded.Favorite
        MilestoneKind.MEMORIAL_TITHI -> Icons.Rounded.Spa
        MilestoneKind.ON_THIS_DAY -> Icons.Rounded.AutoAwesome
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = semanticColors.surfaceContainerLowest.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, semanticColors.subtleBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${milestone.title} · ${milestone.calendarTag}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyTreeOnboarding(
    defaultSelfName: String,
    localGuestMode: Boolean,
    busy: Boolean,
    onCreateTree: (String, String, Gender, Long, String, KinshipPack) -> Unit,
    onJoinTreeByCode: (String) -> Unit,
    onRequestSignIn: () -> Unit,
    bottomContentPadding: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    var modeJoin by remember { mutableStateOf(false) }
    var familyName by remember { mutableStateOf("") }
    var selfName by remember { mutableStateOf(defaultSelfName) }
    var birthYearStr by remember { mutableStateOf("1995") }
    var city by remember { mutableStateOf("Bengaluru") }
    var selectedGender by remember { mutableStateOf<Gender?>(null) }
    var pack by remember { mutableStateOf(KinshipPack.KANNADA) }
    var joinCode by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = bottomContentPadding + 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (localGuestMode) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Exploring in Local Mode",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Build on-device now, or sign in for cloud sync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onRequestSignIn,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("onboarding_sign_in_button")
                        ) {
                            Text("Sign in", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_heritage_1795846949409),
                        contentDescription = "Family heritage tree banner",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Begin Your Living Family Tree",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Start a new collaborative family tree or enter a relative's Tree Code to join an existing one.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!modeJoin) {
                    Button(
                        onClick = { modeJoin = false },
                        modifier = Modifier.weight(1f).testTag("onboarding_create_tab")
                    ) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create Tree")
                    }
                    OutlinedButton(
                        onClick = { modeJoin = true },
                        modifier = Modifier.weight(1f).testTag("onboarding_join_tab")
                    ) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Join Code")
                    }
                } else {
                    OutlinedButton(
                        onClick = { modeJoin = false },
                        modifier = Modifier.weight(1f).testTag("onboarding_create_tab")
                    ) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create Tree")
                    }
                    Button(
                        onClick = { modeJoin = true },
                        modifier = Modifier.weight(1f).testTag("onboarding_join_tab")
                    ) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Join Code")
                    }
                }
            }

            if (!modeJoin) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "1. Family & Your Profile",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = familyName,
                            onValueChange = { familyName = it },
                            label = { Text("Family Surname / Tree Name") },
                            placeholder = { Text("e.g. Deshpande Family") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("create_family_name_input")
                        )
                        OutlinedTextField(
                            value = selfName,
                            onValueChange = { selfName = it },
                            label = { Text("Your Full Name (Root Node) *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("create_self_name_input")
                        )

                        GenderSelectorSection(
                            selectedGender = selectedGender,
                            onSelectGender = { selectedGender = it },
                            title = "2. Your Gender *",
                            subtitle = "Required for accurate kinship titles & blue/pink node borders."
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = birthYearStr,
                                onValueChange = { birthYearStr = it.filter(Char::isDigit).take(4) },
                                label = { Text("Birth Year") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = city,
                                onValueChange = { city = it },
                                label = { Text("City / Town") },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f)
                            )
                        }

                        Text(
                            text = "3. Regional Kinship Pack",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KinshipPack.entries.forEach { p ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (pack == p) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { pack = p }
                                ) {
                                    Text(
                                        text = "${p.label} · ${p.nativeTag}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (pack == p) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val chosenGender = selectedGender ?: return@Button
                                onCreateTree(
                                    familyName.ifBlank { "${selfName.substringAfterLast(" ", "My")} Family" },
                                    selfName.ifBlank { "Me" },
                                    chosenGender,
                                    birthYearStr.toLongOrNull() ?: 0L,
                                    city,
                                    pack
                                )
                            },
                            enabled = !busy && selfName.isNotBlank() && selectedGender != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("create_tree_submit_button")
                        ) {
                            Text(
                                text = when {
                                    busy -> "Planting Family Tree..."
                                    selectedGender == null -> "Select Gender to Continue"
                                    else -> "Create Living Family Tree"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Join an Extended Family Tree",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Enter the unique family Tree Code shared by your relative (e.g. SHARMA-4829).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.uppercase() },
                            label = { Text("Family Tree Code") },
                            placeholder = { Text("SHARMA-4829") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("join_tree_code_input")
                        )
                        Button(
                            onClick = { onJoinTreeByCode(joinCode) },
                            enabled = !busy && joinCode.trim().length >= 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("join_tree_submit_button")
                        ) {
                            Text(if (busy) "Joining..." else "Join Family Tree")
                        }
                    }
                }
            }
        }
    }
}
