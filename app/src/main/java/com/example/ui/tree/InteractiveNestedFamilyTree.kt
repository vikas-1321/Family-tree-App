package com.example.ui.tree

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaUtils
import com.example.domain.CrossBranchPortalBadge
import com.example.domain.Gender
import com.example.domain.KinshipResult
import com.example.domain.PersonNode
import com.example.domain.PortalNodeLayout
import com.example.domain.TreeLayoutResult
import com.example.domain.UnionBarLayout
import com.example.ui.theme.FemaleSoftPinkLight
import com.example.ui.theme.KinRootMonoStyle
import com.example.ui.theme.LocalKinRootColors
import com.example.ui.theme.MaleSoftBlueLight
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun InteractiveNestedFamilyTree(
    activeTreeId: String? = null,
    layout: TreeLayoutResult,
    kinshipMap: Map<String, KinshipResult>,
    mePersonId: String?,
    selectedPersonId: String?,
    quickAnchor: PersonNode?,
    recenterTrigger: Long,
    focusPersonEvent: Pair<String, Long>? = null,
    onSelectPerson: (String) -> Unit,
    onToggleBranch: (String) -> Unit,
    onExpandAllBranches: () -> Unit,
    onCollapseToOverview: () -> Unit = {},
    onQuickAddRelative: (PersonNode) -> Unit,
    onTapUnionHeart: (UnionBarLayout) -> Unit = {},
    onTapCrossBranchBadge: (CrossBranchPortalBadge) -> Unit = {},
    onRecenterOnMe: () -> Unit = {},
    onInvitePerson: (PersonNode) -> Unit = { onSelectPerson(it.id) },
    bottomControlsPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme

    val maleIconBitmap = ImageBitmap.imageResource(id = R.drawable.ic_profile_male)
    val femaleIconBitmap = ImageBitmap.imageResource(id = R.drawable.ic_profile_female)
    val avatarKeys = remember(layout.nodes, layout.portalNodes) {
        buildMap<String, String> {
            for (pos in layout.nodes.values) {
                val b64 = pos.person.avatarThumbBase64
                if (!b64.isNullOrBlank()) {
                    put(pos.person.id, b64)
                }
            }
            for (portal in layout.portalNodes) {
                val b64 = portal.person.avatarThumbBase64
                if (!b64.isNullOrBlank()) {
                    put(portal.person.id, b64)
                }
            }
        }
    }
    val customPhotos = remember(avatarKeys) {
        buildMap<String, ImageBitmap> {
            avatarKeys.forEach { (id, b64) ->
                MediaUtils.decodeBase64Image(b64)?.let { put(id, it) }
            }
        }
    }
    val avatarAssets = remember(
        maleIconBitmap,
        femaleIconBitmap,
        customPhotos,
        semanticColors,
        colorScheme
    ) {
        CanvasAvatarAssets(
            maleIcon = maleIconBitmap,
            femaleIcon = femaleIconBitmap,
            customPhotos = customPhotos,
            maleBadgeFill = semanticColors.maleContainer,
            maleIconTint = MaleSoftBlueLight,
            maleRing = semanticColors.maleNodeBorder,
            femaleBadgeFill = semanticColors.femaleContainer,
            femaleIconTint = FemaleSoftPinkLight,
            femaleRing = semanticColors.femaleNodeBorder,
            neutralFill = colorScheme.surfaceVariant,
            neutralTint = colorScheme.onSurfaceVariant,
            neutralRing = colorScheme.outline
        )
    }

    val branchStylesByUnionId = remember(layout.unionBars) {
        val groupedRows = layout.unionBars
            .groupBy { (it.y / 60f).roundToInt() }
            .entries
            .sortedBy { it.key }
        buildMap<String, FamilyBranchVisualStyle> {
            groupedRows.forEachIndexed { genIndex, (_, rowBars) ->
                val sortedRow = rowBars.sortedBy { it.centerX }
                val genOffset = (genIndex * 3) % FAMILY_THREAD_PALETTE.size
                sortedRow.forEachIndexed { colIndex, bar ->
                    val paletteIndex = (genOffset + colIndex) % FAMILY_THREAD_PALETTE.size
                    put(
                        bar.union.id,
                        FamilyBranchVisualStyle(
                            color = FAMILY_THREAD_PALETTE[paletteIndex],
                            busLaneIndex = colIndex % 4
                        )
                    )
                }
            }
        }
    }

    var viewportSize by remember { mutableStateOf(IntSize(1080, 1920)) }
    val scaleAnim = remember { Animatable(0.78f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    var initializedTreeKey by remember { mutableStateOf<String?>(null) }
    var isMinimapExpanded by remember { mutableStateOf(false) }

    var focusedBridgeUnionId by remember { mutableStateOf<String?>(null) }
    var pulsingPrimaryPersonId by remember { mutableStateOf<String?>(null) }
    var pulsingPortalId by remember { mutableStateOf<String?>(null) }
    val pulseAnim = remember { Animatable(1f) }
    val bridgeRevealAnim = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "bridge_arc_flow")
    val bridgeDashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bridge_dash_phase"
    )

    val activeBridgeArcs = remember(selectedPersonId, focusedBridgeUnionId, layout.bridgeArcs) {
        layout.bridgeArcs.filter { arc ->
            arc.unionId == focusedBridgeUnionId ||
                (selectedPersonId != null &&
                    (arc.primaryPersonId == selectedPersonId || arc.partnerPersonId == selectedPersonId))
        }
    }

    val activeIntraFamilyUnions = remember(selectedPersonId, focusedBridgeUnionId, layout) {
        layout.unionBars.filter { bar ->
            bar.union.id in layout.intraFamilyUnionIds && (
                bar.union.id == focusedBridgeUnionId ||
                    (selectedPersonId != null &&
                        (bar.union.partnerAId == selectedPersonId || bar.union.partnerBId == selectedPersonId))
                )
        }
    }

    val isIntraFamilyFocusActive = activeBridgeArcs.isNotEmpty() || activeIntraFamilyUnions.isNotEmpty()

    val activePathIds = remember(selectedPersonId, kinshipMap) {
        if (selectedPersonId == null) emptySet()
        else {
            val k = kinshipMap[selectedPersonId]
            (k?.pathNodeIds.orEmpty() + k?.secondaryPathNodeIds.orEmpty()).toSet()
        }
    }

    val focusedPersonIds = remember(isIntraFamilyFocusActive, activeBridgeArcs, activeIntraFamilyUnions, activePathIds, mePersonId) {
        if (!isIntraFamilyFocusActive) emptySet()
        else buildSet {
            mePersonId?.let { add(it) }
            addAll(activePathIds)
            for (arc in activeBridgeArcs) {
                add(arc.primaryPersonId)
                add(arc.partnerPersonId)
            }
            for (bar in activeIntraFamilyUnions) {
                add(bar.union.partnerAId)
                add(bar.union.partnerBId)
                addAll(bar.union.childIds)
            }
        }
    }

    LaunchedEffect(activeBridgeArcs.map { it.unionId }) {
        if (activeBridgeArcs.isNotEmpty()) {
            bridgeRevealAnim.snapTo(0f)
            bridgeRevealAnim.animateTo(1f, animationSpec = tween(durationMillis = 620))
        } else {
            bridgeRevealAnim.snapTo(0f)
        }
    }

    fun animateCameraTo(targetScale: Float, targetX: Float, targetY: Float) {
        val clampedScale = targetScale.coerceIn(MIN_SCALE, MAX_SCALE)
        scope.launch {
            launch { scaleAnim.animateTo(clampedScale, spring(stiffness = Spring.StiffnessMediumLow)) }
            launch { offsetXAnim.animateTo(targetX, spring(stiffness = Spring.StiffnessMediumLow)) }
            launch { offsetYAnim.animateTo(targetY, spring(stiffness = Spring.StiffnessMediumLow)) }
        }
    }

    fun fitFullTree(animated: Boolean = true) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0 || layout.nodes.isEmpty()) return
        val worldW = (layout.maxX - layout.minX).coerceAtLeast(360f)
        val worldH = (layout.maxY - layout.minY).coerceAtLeast(320f)
        val usableW = viewportSize.width * 0.90f
        val usableH = viewportSize.height * 0.68f
        val fitScale = min(usableW / worldW, usableH / worldH).coerceIn(0.14f, 1.05f)
        val worldCenterX = (layout.minX + layout.maxX) / 2f
        val worldCenterY = (layout.minY + layout.maxY) / 2f
        val desiredX = viewportSize.width * 0.5f - worldCenterX * fitScale
        val desiredY = viewportSize.height * 0.50f - worldCenterY * fitScale

        if (animated) {
            animateCameraTo(fitScale, desiredX, desiredY)
        } else {
            scope.launch {
                scaleAnim.snapTo(fitScale)
                offsetXAnim.snapTo(desiredX)
                offsetYAnim.snapTo(desiredY)
            }
        }
    }

    fun centerOnNode(personId: String?, top45Percent: Boolean, targetScale: Float? = null) {
        val pos = personId?.let { layout.nodes[it] } ?: layout.nodes.values.firstOrNull() ?: return
        val s = (targetScale ?: scaleAnim.value.coerceAtLeast(0.92f)).coerceIn(MIN_SCALE, MAX_SCALE)
        val anchorYFraction = if (top45Percent) 0.30f else 0.48f
        val desiredX = viewportSize.width * 0.5f - pos.x * s
        val desiredY = viewportSize.height * anchorYFraction - pos.y * s
        animateCameraTo(s, desiredX, desiredY)
    }

    fun jumpToPrimaryFromPortal(portal: PortalNodeLayout) {
        focusedBridgeUnionId = portal.unionId
        pulsingPrimaryPersonId = portal.primaryPersonId
        pulsingPortalId = portal.portalId

        val targetScale = scaleAnim.value.coerceIn(0.76f, 1.05f)
        val desiredX = viewportSize.width * 0.5f - portal.primaryX * targetScale
        val desiredY = viewportSize.height * 0.44f - portal.primaryY * targetScale
        animateCameraTo(targetScale, desiredX, desiredY)

        scope.launch {
            repeat(2) {
                pulseAnim.snapTo(0.02f)
                pulseAnim.animateTo(1f, animationSpec = tween(durationMillis = 720))
            }
        }
    }

    fun zoomByStep(factor: Float) {
        val oldScale = scaleAnim.value
        val newScale = (oldScale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val cx = viewportSize.width * 0.5f
        val cy = viewportSize.height * 0.48f
        val worldX = (cx - offsetXAnim.value) / oldScale
        val worldY = (cy - offsetYAnim.value) / oldScale
        animateCameraTo(newScale, cx - worldX * newScale, cy - worldY * newScale)
    }

    val treeViewKey = activeTreeId ?: "default_tree"
    LaunchedEffect(treeViewKey, layout.nodes.isNotEmpty(), viewportSize) {
        if (initializedTreeKey != treeViewKey && viewportSize.width > 0 && layout.nodes.isNotEmpty()) {
            focusedBridgeUnionId = null
            when {
                layout.totalPersonCount > 24 && layout.hiddenPersonCount > 0 -> {
                    // Initial Generations 1–4 overview: frame cleanly around Gen 3/4 in full readable Couple Card scale
                    val gen3Anchor = layout.nodes.values
                        .filter { it.generation == 2 }
                        .minByOrNull { abs(it.x - (layout.minX + layout.maxX) / 2f) }
                        ?: layout.nodes.values.first()
                    val s = 0.64f
                    scaleAnim.snapTo(s)
                    offsetXAnim.snapTo(viewportSize.width * 0.5f - gen3Anchor.x * s)
                    offsetYAnim.snapTo(viewportSize.height * 0.44f - gen3Anchor.y * s)
                }
                layout.nodes.size in 4..24 -> {
                    fitFullTree(animated = false)
                }
                layout.nodes.size > 24 -> {
                    val anchor = mePersonId?.let { layout.nodes[it] } ?: layout.nodes.values.first()
                    val s = 0.72f
                    scaleAnim.snapTo(s)
                    offsetXAnim.snapTo(viewportSize.width * 0.5f - anchor.x * s)
                    offsetYAnim.snapTo(viewportSize.height * 0.48f - anchor.y * s)
                }
                else -> {
                    val anchor = mePersonId?.let { layout.nodes[it] } ?: layout.nodes.values.first()
                    val s = 0.96f
                    scaleAnim.snapTo(s)
                    offsetXAnim.snapTo(viewportSize.width * 0.5f - anchor.x * s)
                    offsetYAnim.snapTo(viewportSize.height * 0.48f - anchor.y * s)
                }
            }
            initializedTreeKey = treeViewKey
        }
    }

    LaunchedEffect(focusPersonEvent, layout.nodes) {
        val targetId = focusPersonEvent?.first ?: return@LaunchedEffect
        if (targetId in layout.nodes) {
            focusedBridgeUnionId = null
            centerOnNode(targetId, top45Percent = false, targetScale = max(scaleAnim.value, 0.78f))
            pulsingPrimaryPersonId = targetId
            pulsingPortalId = null
            pulseAnim.snapTo(0.02f)
            pulseAnim.animateTo(1f, animationSpec = tween(durationMillis = 720))
        }
    }

    LaunchedEffect(selectedPersonId, layout.nodes) {
        if (selectedPersonId != null && selectedPersonId in layout.nodes) {
            centerOnNode(selectedPersonId, top45Percent = true, targetScale = max(scaleAnim.value, 0.86f))
            val matchingArc = layout.bridgeArcs.firstOrNull {
                it.primaryPersonId == selectedPersonId || it.partnerPersonId == selectedPersonId
            }
            if (matchingArc != null) {
                pulsingPrimaryPersonId = matchingArc.primaryPersonId
                pulsingPortalId = matchingArc.portalId
                pulseAnim.snapTo(0.02f)
                pulseAnim.animateTo(1f, animationSpec = tween(durationMillis = 750))
            }
        }
    }

    LaunchedEffect(recenterTrigger, layout.nodes) {
        if (recenterTrigger > 0L) {
            focusedBridgeUnionId = null
            centerOnNode(mePersonId, top45Percent = false, targetScale = 0.88f)
        }
    }

    val scale = scaleAnim.value
    val offsetX = offsetXAnim.value
    val offsetY = offsetYAnim.value
    val isBubbleMode = scale < BUBBLE_ZOOM_THRESHOLD

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .onSizeChanged { viewportSize = it }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("family_tree_canvas")
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        scope.launch {
                            val oldScale = scaleAnim.value
                            val newScale = (oldScale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                            val worldBeforeX = (centroid.x - offsetXAnim.value) / oldScale
                            val worldBeforeY = (centroid.y - offsetYAnim.value) / oldScale
                            val nextX = centroid.x - worldBeforeX * newScale + pan.x
                            val nextY = centroid.y - worldBeforeY * newScale + pan.y
                            scaleAnim.snapTo(newScale)
                            offsetXAnim.snapTo(nextX)
                            offsetYAnim.snapTo(nextY)
                        }
                    }
                }
                .pointerInput(layout, scale, offsetX, offsetY, mePersonId) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            val nextScale = if (scale < 0.85f) 1.05f else 0.36f
                            val worldX = (tap.x - offsetX) / scale
                            val worldY = (tap.y - offsetY) / scale
                            animateCameraTo(nextScale, tap.x - worldX * nextScale, tap.y - worldY * nextScale)
                        },
                        onTap = { tap ->
                            val worldX = (tap.x - offsetX) / scale
                            val worldY = (tap.y - offsetY) / scale

                            val crossBadgeHit = findTappedCrossBranchBadge(
                                worldX = worldX,
                                worldY = worldY,
                                scale = scale,
                                badges = layout.crossBranchBadges,
                                isDotMode = isBubbleMode
                            )
                            if (crossBadgeHit != null) {
                                onTapCrossBranchBadge(crossBadgeHit)
                                return@detectTapGestures
                            }

                            val toggleHit = findTappedBranchToggle(
                                worldX = worldX,
                                worldY = worldY,
                                scale = scale,
                                toggles = layout.branchToggles,
                                isDotMode = isBubbleMode
                            )
                            if (toggleHit != null) {
                                onToggleBranch(toggleHit.branchKey)
                                return@detectTapGestures
                            }

                            val unionHeartHit = findTappedUnionHeart(
                                worldX = worldX,
                                worldY = worldY,
                                scale = scale,
                                unionBars = layout.unionBars,
                                isDotMode = isBubbleMode
                            )
                            if (unionHeartHit != null) {
                                onTapUnionHeart(unionHeartHit)
                                return@detectTapGestures
                            }

                            val inviteHit = findTappedInviteBadge(
                                worldX = worldX,
                                worldY = worldY,
                                layout = layout,
                                mePersonId = mePersonId,
                                bubbleMode = isBubbleMode
                            )
                            if (inviteHit != null) {
                                onInvitePerson(inviteHit)
                                return@detectTapGestures
                            }

                            val portalHit = findTappedPortalNode(
                                worldX = worldX,
                                worldY = worldY,
                                portals = layout.portalNodes,
                                bubbleMode = isBubbleMode,
                                scale = scale
                            )
                            if (portalHit != null) {
                                jumpToPrimaryFromPortal(portalHit)
                                return@detectTapGestures
                            }

                            val personHit = findTappedPerson(
                                worldX = worldX,
                                worldY = worldY,
                                layout = layout,
                                bubbleMode = isBubbleMode,
                                scale = scale
                            )
                            if (personHit != null) {
                                focusedBridgeUnionId = null
                                onSelectPerson(personHit.person.id)
                            } else if (focusedBridgeUnionId != null) {
                                focusedBridgeUnionId = null
                            }
                        }
                    )
                }
        ) {
            drawHeritageDotGrid(
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                gridColor = semanticColors.canvasGrid
            )

            drawGenerationEraBands(
                bands = layout.generationBands,
                scale = scale,
                offsetY = offsetY,
                bandTint = colorScheme.surfaceVariant,
                dividerColor = semanticColors.subtleBorder
            )

            val pad = 340f
            val visMinX = (-offsetX) / scale - pad
            val visMaxX = (size.width - offsetX) / scale + pad
            val visMinY = (-offsetY) / scale - pad
            val visMaxY = (size.height - offsetY) / scale + pad

            val activeUnionIds = (activeBridgeArcs.map { it.unionId } + activeIntraFamilyUnions.map { it.union.id }).toSet()

            for (bar in layout.unionBars) {
                val barInView = !(bar.endX < visMinX && bar.startX < visMinX) &&
                    !(bar.startX > visMaxX && bar.endX > visMaxX)
                if (!barInView && bar.childCenters.none { it.first in visMinX..visMaxX }) continue

                val barFocused = !isIntraFamilyFocusActive ||
                    bar.union.id in activeUnionIds ||
                    (bar.union.partnerAId in focusedPersonIds && bar.union.partnerBId in focusedPersonIds) ||
                    bar.childPersonIds.any { it in focusedPersonIds }

                val branchStyle = branchStylesByUnionId[bar.union.id]
                val branchColor = branchStyle?.color ?: semanticColors.connectorLine

                drawUnionAndNestedBranches(
                    bar = bar,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    isBubbleMode = isBubbleMode,
                    dimAlpha = if (barFocused) 1f else DIMMED_BRANCH_ALPHA,
                    activePathIds = activePathIds,
                    unionBarColor = semanticColors.unionBar,
                    connectorColor = branchColor,
                    activeHighlightColor = colorScheme.primary,
                    surfaceColor = semanticColors.surfaceContainerLowest,
                    busLaneIndex = branchStyle?.busLaneIndex ?: 0
                )
            }

            for (pos in layout.nodes.values) {
                if (pos.x !in visMinX..visMaxX || pos.y !in visMinY..visMaxY) continue
                val screenCenter = Offset(pos.x * scale + offsetX, pos.y * scale + offsetY)
                val isSelected = pos.person.id == selectedPersonId
                val isMe = pos.person.id == mePersonId
                val onPath = pos.person.id in activePathIds
                val isFocused = !isIntraFamilyFocusActive || pos.person.id in focusedPersonIds
                val nodeAlpha = if (isFocused) 1f else DIMMED_BRANCH_ALPHA
                val kinship = kinshipMap[pos.person.id]

                val genderBorderColor = when (Gender.fromRaw(pos.person.gender)) {
                    Gender.MALE -> semanticColors.maleNodeBorder
                    Gender.FEMALE -> semanticColors.femaleNodeBorder
                    Gender.OTHER -> colorScheme.outlineVariant
                }

                if (isBubbleMode) {
                    drawAvatarBubbleNode(
                        center = screenCenter,
                        scale = scale,
                        person = pos.person,
                        kinship = kinship,
                        isSelected = isSelected,
                        isMe = isMe,
                        onActivePath = onPath,
                        dimAlpha = nodeAlpha,
                        avatarAssets = avatarAssets,
                        surfaceColor = semanticColors.surfaceContainerLowest,
                        textColor = colorScheme.onSurface,
                        genderBorderColor = genderBorderColor,
                        accentColor = if (pos.person.deceased) semanticColors.deceasedBadge
                        else if (pos.person.isClaimed() || isMe) semanticColors.claimedBadge
                        else semanticColors.unclaimedBadge,
                        selectedRing = colorScheme.primary
                    )
                } else {
                    drawFullPersonCardNode(
                        center = screenCenter,
                        scale = scale,
                        person = pos.person,
                        kinship = kinship,
                        isSelected = isSelected,
                        isMe = isMe,
                        onActivePath = onPath,
                        dimAlpha = nodeAlpha,
                        avatarAssets = avatarAssets,
                        surfaceColor = semanticColors.surfaceContainerLowest,
                        borderColor = genderBorderColor,
                        primaryColor = colorScheme.primary,
                        textColor = colorScheme.onSurface,
                        mutedColor = colorScheme.onSurfaceVariant,
                        claimedColor = semanticColors.claimedBadge,
                        unclaimedColor = semanticColors.unclaimedBadge,
                        deceasedColor = semanticColors.deceasedBadge
                    )
                }

                if (pos.person.id == pulsingPrimaryPersonId && pulseAnim.value < 0.99f) {
                    drawPulseHighlightRing(
                        center = screenCenter,
                        scale = scale,
                        pulseProgress = pulseAnim.value,
                        isBubbleMode = isBubbleMode,
                        accentColor = colorScheme.primary
                    )
                }
            }

            for (portal in layout.portalNodes) {
                if (portal.x !in visMinX..visMaxX || portal.y !in visMinY..visMaxY) continue
                val screenCenter = Offset(portal.x * scale + offsetX, portal.y * scale + offsetY)
                val highlighted = portal.unionId in activeUnionIds
                val portalAlpha = if (!isIntraFamilyFocusActive || highlighted) 1f else DIMMED_BRANCH_ALPHA
                val portalGenderAccent = when (Gender.fromRaw(portal.person.gender)) {
                    Gender.MALE -> semanticColors.maleNodeBorder
                    Gender.FEMALE -> semanticColors.femaleNodeBorder
                    Gender.OTHER -> colorScheme.primary
                }

                drawPortalNode(
                    portal = portal,
                    center = screenCenter,
                    scale = scale,
                    isBubbleMode = isBubbleMode,
                    isHighlighted = highlighted,
                    dimAlpha = portalAlpha,
                    kinship = kinshipMap[portal.primaryPersonId],
                    avatarAssets = avatarAssets,
                    surfaceColor = semanticColors.surfaceContainerLowest,
                    accentColor = portalGenderAccent,
                    textColor = colorScheme.onSurface,
                    mutedColor = colorScheme.onSurfaceVariant
                )

                if (portal.portalId == pulsingPortalId && pulseAnim.value < 0.99f) {
                    drawPulseHighlightRing(
                        center = screenCenter,
                        scale = scale,
                        pulseProgress = pulseAnim.value,
                        isBubbleMode = isBubbleMode,
                        accentColor = colorScheme.primary
                    )
                }
            }

            for (arc in activeBridgeArcs) {
                drawAnimatedBridgeArc(
                    arc = arc,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    revealProgress = bridgeRevealAnim.value,
                    dashPhase = bridgeDashPhase,
                    accentColor = colorScheme.primary,
                    glowColor = colorScheme.tertiary
                )
            }

            for (toggle in layout.branchToggles) {
                val toggleFocused = !isIntraFamilyFocusActive || toggle.branchKey in activeUnionIds
                val toggleColor = branchStylesByUnionId[toggle.branchKey]?.color ?: colorScheme.primary
                drawBranchToggleBadge(
                    toggle = toggle,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    dimAlpha = if (toggleFocused) 1f else DIMMED_BRANCH_ALPHA,
                    primaryColor = toggleColor,
                    secondaryColor = colorScheme.onSurface,
                    surfaceColor = semanticColors.surfaceContainerLowest,
                    isDotMode = isBubbleMode
                )
            }

            for (badge in layout.crossBranchBadges) {
                val badgeFocused = !isIntraFamilyFocusActive || badge.unionId in activeUnionIds
                drawCrossBranchPortalBadge(
                    badge = badge,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    dimAlpha = if (badgeFocused) 1f else DIMMED_BRANCH_ALPHA,
                    surfaceColor = semanticColors.surfaceContainerLowest,
                    isDotMode = isBubbleMode
                )
            }
        }

        val jumpedPortal = remember(focusedBridgeUnionId, layout.portalNodes) {
            focusedBridgeUnionId?.let { uid -> layout.portalNodes.firstOrNull { it.unionId == uid } }
        }
        AnimatedVisibility(
            visible = jumpedPortal != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 128.dp, start = 16.dp, end = 16.dp)
        ) {
            jumpedPortal?.let { portal ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                    tonalElevation = 4.dp,
                    modifier = Modifier.testTag("intra_family_bridge_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${portal.person.fullName.substringBefore(" ")} · ${portal.badgeLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    focusedBridgeUnionId = null
                                    onSelectPerson(portal.primaryPersonId)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = { focusedBridgeUnionId = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close bridge spotlight",
                                tint = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 14.dp, bottom = bottomControlsPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedVisibility(
                    visible = layout.hiddenPersonCount > 0,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onExpandAllBranches)
                            .testTag("expand_all_branches_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UnfoldMore,
                                contentDescription = "Expand all collapsed branches",
                                tint = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Expand all (+${layout.hiddenPersonCount})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = layout.totalPersonCount > 24 && layout.nodes.size > 24,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = semanticColors.surfaceContainerLowest.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, semanticColors.subtleBorder),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onCollapseToOverview)
                            .testTag("collapse_to_gen4_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UnfoldLess,
                                contentDescription = "Fold back to Generations 1 to 4",
                                tint = colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Gen 1–4",
                                style = KinRootMonoStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                color = colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isMinimapExpanded,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                NestedMiniMapRadar(
                    layout = layout,
                    branchStylesByUnionId = branchStylesByUnionId,
                    mePersonId = mePersonId,
                    selectedPersonId = selectedPersonId,
                    viewportWidth = viewportSize.width.toFloat(),
                    viewportHeight = viewportSize.height.toFloat(),
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    onFitTree = { fitFullTree(animated = true) },
                    onTapRadar = { worldX, worldY ->
                        animateCameraTo(
                            scale,
                            viewportSize.width * 0.5f - worldX * scale,
                            viewportSize.height * 0.48f - worldY * scale
                        )
                    }
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = semanticColors.surfaceContainerLowest.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, semanticColors.subtleBorder),
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("compact_canvas_controls_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = { zoomByStep(0.78f) },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("tree_zoom_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Zoom out",
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = "${(scale * 100).roundToInt()}%",
                        style = KinRootMonoStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { fitFullTree(animated = true) }
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                            .testTag("tree_zoom_percent_label")
                    )

                    IconButton(
                        onClick = { zoomByStep(1.28f) },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("tree_zoom_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Zoom in",
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(semanticColors.subtleBorder)
                    )

                    IconButton(
                        onClick = {
                            focusedBridgeUnionId = null
                            if (mePersonId != null && mePersonId !in layout.nodes) {
                                onRecenterOnMe()
                            } else {
                                centerOnNode(mePersonId, top45Percent = false, targetScale = 0.88f)
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("recenter_on_me_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = "Re-center on Me",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { isMinimapExpanded = !isMinimapExpanded },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("toggle_minimap_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Map,
                            contentDescription = if (isMinimapExpanded) "Hide minimap" else "Show minimap",
                            tint = if (isMinimapExpanded) colorScheme.primary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NestedMiniMapRadar(
    layout: TreeLayoutResult,
    branchStylesByUnionId: Map<String, FamilyBranchVisualStyle>,
    mePersonId: String?,
    selectedPersonId: String?,
    viewportWidth: Float,
    viewportHeight: Float,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    onFitTree: () -> Unit,
    onTapRadar: (Float, Float) -> Unit
) {
    val worldW = (layout.maxX - layout.minX).coerceAtLeast(300f)
    val worldH = (layout.maxY - layout.minY).coerceAtLeast(240f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val semanticColors = LocalKinRootColors.current
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val lineColor = semanticColors.subtleBorder

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, semanticColors.subtleBorder),
        tonalElevation = 4.dp,
        modifier = Modifier
            .size(width = 132.dp, height = 92.dp)
            .testTag("tree_minimap_radar")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .pointerInput(layout) {
                        detectTapGestures { tap ->
                            val wx = layout.minX + (tap.x / size.width) * worldW
                            val wy = layout.minY + (tap.y / size.height) * worldH
                            onTapRadar(wx, wy)
                        }
                    }
            ) {
                fun toRadar(wx: Float, wy: Float): Offset {
                    val rx = ((wx - layout.minX) / worldW) * size.width
                    val ry = ((wy - layout.minY) / worldH) * size.height
                    return Offset(rx.coerceIn(2f, size.width - 2f), ry.coerceIn(2f, size.height - 2f))
                }

                for (bar in layout.unionBars) {
                    val mid = toRadar(bar.centerX, bar.y)
                    val branchColor = branchStylesByUnionId[bar.union.id]?.color ?: primaryColor
                    for ((cx, cy) in bar.childCenters) {
                        drawLine(
                            color = branchColor.copy(alpha = 0.62f),
                            start = mid,
                            end = toRadar(cx, cy),
                            strokeWidth = 1.2f
                        )
                    }
                }

                for (arc in layout.bridgeArcs) {
                    drawLine(
                        color = primaryColor.copy(alpha = 0.7f),
                        start = toRadar(arc.startX, arc.startY),
                        end = toRadar(arc.endX, arc.endY),
                        strokeWidth = 1.2f
                    )
                }

                for (pos in layout.nodes.values) {
                    val pt = toRadar(pos.x, pos.y)
                    val dotColor = when {
                        pos.person.id == mePersonId -> primaryColor
                        pos.person.id == selectedPersonId -> onSurfaceColor
                        Gender.fromRaw(pos.person.gender) == Gender.MALE -> semanticColors.maleNodeBorder
                        Gender.fromRaw(pos.person.gender) == Gender.FEMALE -> semanticColors.femaleNodeBorder
                        else -> mutedColor.copy(alpha = 0.72f)
                    }
                    drawCircle(
                        color = dotColor,
                        radius = if (pos.person.id == mePersonId) 4.0f else 2.6f,
                        center = pt
                    )
                }

                for (portal in layout.portalNodes) {
                    drawCircle(
                        color = lineColor,
                        radius = 2.6f,
                        center = toRadar(portal.x, portal.y),
                        style = Stroke(width = 1.1f)
                    )
                }

                val visLeft = (-offsetX) / scale
                val visTop = (-offsetY) / scale
                val visRight = (viewportWidth - offsetX) / scale
                val visBottom = (viewportHeight - offsetY) / scale

                val tl = toRadar(visLeft, visTop)
                val br = toRadar(visRight, visBottom)
                drawRoundRect(
                    color = primaryColor.copy(alpha = 0.85f),
                    topLeft = Offset(min(tl.x, br.x), min(tl.y, br.y)),
                    size = Size(
                        max(10f, abs(br.x - tl.x)),
                        max(8f, abs(br.y - tl.y))
                    ),
                    cornerRadius = CornerRadius(4f, 4f),
                    style = Stroke(width = 1.5f)
                )
            }

            IconButton(
                onClick = onFitTree,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(28.dp)
                    .testTag("tree_fit_all_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = "Fit full family tree",
                    tint = primaryColor,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

private const val MIN_SCALE = 0.12f
private const val MAX_SCALE = 2.25f
private const val BUBBLE_ZOOM_THRESHOLD = 0.48f
private const val DIMMED_BRANCH_ALPHA = 0.25f
