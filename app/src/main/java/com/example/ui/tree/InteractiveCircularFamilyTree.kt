package com.example.ui.tree

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaUtils
import com.example.domain.AddRelativeRelation
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.KinshipResult
import com.example.domain.PersonNode
import com.example.domain.UnionEdge
import com.example.ui.TreeFlipBreadcrumb
import com.example.ui.theme.FemaleSoftPinkLight
import com.example.ui.theme.LocalKinRootColors
import com.example.ui.theme.MaleSoftBlueLight
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive Concentric Circular Family Tree screen with:
 * - Pinch-to-zoom, mouse scroll-wheel zoom, drag pan, two-finger twist-to-rotate, rotate +/- buttons, and Fit-All reset
 * - Live upright label flipping as the wheel rotates 360°
 * - Interactive bottom-right circular minimap preview with live viewport box
 * - Clean person detail card with "Flip the Circle" 3D card-flip animation for external spouses
 *   and "Highlight Both Branches" + curved dashed heart badge for internal marriages
 */
@Composable
fun InteractiveCircularFamilyTree(
    activeTreeId: String?,
    persons: List<PersonNode>,
    unions: List<UnionEdge>,
    kinshipMap: Map<String, KinshipResult>,
    mePersonId: String?,
    flipBackStack: List<TreeFlipBreadcrumb> = emptyList(),
    flipBackRequestTrigger: Long = 0L,
    recenterTrigger: Long,
    focusPersonEvent: Pair<String, Long>? = null,
    onOpenPersonProfile: (String) -> Unit,
    onQuickAddRelative: (PersonNode) -> Unit = {},
    onAddSpecificRelative: (PersonNode, AddRelativeRelation) -> Unit = { p, _ -> onQuickAddRelative(p) },
    onFlipToMaternalTree: (PersonNode) -> Unit = {},
    onFlipBack: () -> Unit = {},
    bottomControlsPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val colorScheme = MaterialTheme.colorScheme
    val semanticColors = LocalKinRootColors.current

    val circularLayout = remember(persons, unions) {
        CircularTreeLayoutEngine.computeLayout(persons, unions)
    }

    var isPaperPosterTheme by rememberSaveable { mutableStateOf(true) }
    var isControlsExpanded by rememberSaveable { mutableStateOf(false) }
    val palette = if (isPaperPosterTheme) CircularParchmentPalette else CircularDarkPalette

    val maleIconBitmap = ImageBitmap.imageResource(id = R.drawable.ic_profile_male)
    val femaleIconBitmap = ImageBitmap.imageResource(id = R.drawable.ic_profile_female)
    val avatarKeys = remember(persons) {
        buildMap<String, String> {
            persons.forEach { p ->
                val b64 = p.avatarThumbBase64
                if (!b64.isNullOrBlank()) put(p.id, b64)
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
    val avatarAssets = remember(maleIconBitmap, femaleIconBitmap, customPhotos, semanticColors, colorScheme) {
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

    var viewportSize by remember { mutableStateOf(IntSize(1080, 1920)) }
    val scaleAnim = remember { Animatable(0.30f) }
    val offsetXAnim = remember { Animatable(540f) }
    val offsetYAnim = remember { Animatable(960f) }
    val rotationAnim = remember { Animatable(0f) }
    val flipRotationY = remember { Animatable(0f) }
    var isFlipping by remember { mutableStateOf(false) }
    var initializedTreeKey by remember { mutableStateOf<String?>(null) }

    var spotlightPersonId by remember { mutableStateOf<String?>(null) }
    var highlightBothBranches by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val focusedNode = spotlightPersonId?.let { circularLayout.nodesById[it] }
    val focusedCrossLink = spotlightPersonId?.let { circularLayout.crossLinkForPerson(it) }

    val highlight = remember(spotlightPersonId, highlightBothBranches, focusedCrossLink, circularLayout) {
        val id = spotlightPersonId ?: return@remember null
        if (highlightBothBranches && focusedCrossLink != null) {
            CircularTreeLayoutEngine.computeBothBranchesHighlight(
                crossLink = focusedCrossLink,
                layout = circularLayout,
                focusPersonId = id
            )
        } else {
            CircularTreeLayoutEngine.computeLineageHighlight(id, circularLayout)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "circular_cross_dash")
    val dashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "circular_cross_dash_phase"
    )

    fun animateCameraTo(
        targetScale: Float,
        targetX: Float,
        targetY: Float,
        targetRotationDeg: Float = rotationAnim.value
    ) {
        val clamped = targetScale.coerceIn(0.14f, 3.2f)
        scope.launch {
            launch { scaleAnim.animateTo(clamped, spring(stiffness = Spring.StiffnessMediumLow)) }
            launch { offsetXAnim.animateTo(targetX, spring(stiffness = Spring.StiffnessMediumLow)) }
            launch { offsetYAnim.animateTo(targetY, spring(stiffness = Spring.StiffnessMediumLow)) }
            launch { rotationAnim.animateTo(targetRotationDeg, spring(stiffness = Spring.StiffnessMediumLow)) }
        }
    }

    fun rotateWheelBy(deltaDeg: Float) {
        val cx = viewportSize.width * 0.5f
        val cy = viewportSize.height * 0.5f
        val dx = offsetXAnim.value - cx
        val dy = offsetYAnim.value - cy
        val rad = deltaDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val targetX = cx + (dx * c - dy * s)
        val targetY = cy + (dx * s + dy * c)
        animateCameraTo(
            targetScale = scaleAnim.value,
            targetX = targetX,
            targetY = targetY,
            targetRotationDeg = rotationAnim.value + deltaDeg
        )
    }

    fun fitWholeCircle(animated: Boolean, resetRotation: Boolean = true) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val totalDiameter = (circularLayout.outerRadius + 96f) * 2f
        val availW = (viewportSize.width - 36f).coerceAtLeast(180f)
        val availH = (viewportSize.height - 250f).coerceAtLeast(220f)
        val fitScale = min(availW / totalDiameter, availH / totalDiameter).coerceIn(0.14f, 1.4f)
        val targetX = viewportSize.width * 0.5f
        val targetY = viewportSize.height * 0.52f
        val targetRot = if (resetRotation) 0f else rotationAnim.value
        if (animated) {
            animateCameraTo(fitScale, targetX, targetY, targetRot)
        } else {
            scope.launch {
                scaleAnim.snapTo(fitScale)
                offsetXAnim.snapTo(targetX)
                offsetYAnim.snapTo(targetY)
                rotationAnim.snapTo(targetRot)
            }
        }
    }

    fun focusOnCircularPerson(personId: String, targetScale: Float = 0.78f) {
        val node = circularLayout.nodesById[personId] ?: return
        spotlightPersonId = personId
        highlightBothBranches = false
        val clamped = targetScale.coerceIn(0.45f, 2.2f)
        val (rx, ry) = CircularTreeLayoutEngine.polarToCartesian(
            node.radius,
            node.angleDeg + rotationAnim.value
        )
        val targetX = viewportSize.width * 0.5f - rx * clamped
        val targetY = viewportSize.height * 0.46f - ry * clamped
        animateCameraTo(clamped, targetX, targetY, rotationAnim.value)
    }

    fun trigger3DFlipForward(person: PersonNode) {
        if (isFlipping) return
        isFlipping = true
        searchOpen = false
        scope.launch {
            try {
                flipRotationY.animateTo(
                    targetValue = 90f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing)
                )
                spotlightPersonId = null
                highlightBothBranches = false
                onFlipToMaternalTree(person)
                flipRotationY.snapTo(-90f)
                flipRotationY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
            } finally {
                flipRotationY.snapTo(0f)
                isFlipping = false
            }
        }
    }

    fun trigger3DFlipBack() {
        if (isFlipping) return
        isFlipping = true
        searchOpen = false
        scope.launch {
            try {
                flipRotationY.animateTo(
                    targetValue = -90f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing)
                )
                spotlightPersonId = null
                highlightBothBranches = false
                onFlipBack()
                flipRotationY.snapTo(90f)
                flipRotationY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
            } finally {
                flipRotationY.snapTo(0f)
                isFlipping = false
            }
        }
    }

    LaunchedEffect(flipBackRequestTrigger) {
        if (flipBackRequestTrigger > 0L) {
            trigger3DFlipBack()
        }
    }

    val treeFitKey = "${activeTreeId.orEmpty()}_${circularLayout.rings.size}"
    LaunchedEffect(treeFitKey, viewportSize) {
        if (initializedTreeKey != treeFitKey && circularLayout.nodes.isNotEmpty() && viewportSize.width > 100) {
            fitWholeCircle(animated = false, resetRotation = true)
            initializedTreeKey = treeFitKey
        }
    }

    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0L) {
            if (mePersonId != null && mePersonId in circularLayout.nodesById) {
                focusOnCircularPerson(mePersonId, targetScale = 0.80f)
            } else {
                fitWholeCircle(animated = true)
            }
        }
    }

    LaunchedEffect(focusPersonEvent, circularLayout) {
        val targetId = focusPersonEvent?.first ?: return@LaunchedEffect
        if (targetId in circularLayout.nodesById) {
            focusOnCircularPerson(targetId, targetScale = 0.85f)
        }
    }

    val searchMatches = remember(searchQuery, circularLayout.nodes) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            circularLayout.nodes.filter { node ->
                node.person.fullName.contains(q, ignoreCase = true) ||
                    node.person.nickname.contains(q, ignoreCase = true)
            }.take(8)
        }
    }

    val scale = scaleAnim.value
    val offsetX = offsetXAnim.value
    val offsetY = offsetYAnim.value
    val rotationDeg = rotationAnim.value

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .onSizeChanged { viewportSize = it }
    ) {
        // 3D Flippable Circular Tree Canvas Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val flipDeg = flipRotationY.value
                    rotationY = flipDeg
                    cameraDistance = 14f * density
                    val shrink = 1f - (abs(flipDeg) / 90f) * 0.08f
                    scaleX = shrink
                    scaleY = shrink
                }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("circular_family_tree_canvas")
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, pan, zoom, rotation ->
                            val oldScale = scaleAnim.value
                            val newScale = (oldScale * zoom).coerceIn(0.14f, 3.2f)
                            val zoomFactor = newScale / oldScale

                            val dx = offsetXAnim.value - centroid.x
                            val dy = offsetYAnim.value - centroid.y
                            val rad = rotation * (PI / 180.0)
                            val c = cos(rad).toFloat()
                            val s = sin(rad).toFloat()
                            val rotatedDx = (dx * c - dy * s) * zoomFactor
                            val rotatedDy = (dx * s + dy * c) * zoomFactor

                            val newOffsetX = centroid.x + rotatedDx + pan.x
                            val newOffsetY = centroid.y + rotatedDy + pan.y
                            val newRotation = rotationAnim.value + rotation

                            scope.launch {
                                scaleAnim.snapTo(newScale)
                                offsetXAnim.snapTo(newOffsetX)
                                offsetYAnim.snapTo(newOffsetY)
                                rotationAnim.snapTo(newRotation)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        // Smooth mouse scroll-wheel zooming for tablets, foldables, and ChromeOS
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Scroll) {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val scrollY = change.scrollDelta.y
                                    if (scrollY != 0f) {
                                        val zoomStep = if (scrollY < 0f) 1.14f else 0.88f
                                        val oldScale = scaleAnim.value
                                        val newScale = (oldScale * zoomStep).coerceIn(0.14f, 3.2f)
                                        val zf = newScale / oldScale
                                        val pos = change.position
                                        val newOffsetX = pos.x + (offsetXAnim.value - pos.x) * zf
                                        val newOffsetY = pos.y + (offsetYAnim.value - pos.y) * zf
                                        scope.launch {
                                            scaleAnim.snapTo(newScale)
                                            offsetXAnim.snapTo(newOffsetX)
                                            offsetYAnim.snapTo(newOffsetY)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(circularLayout) {
                        detectTapGestures(
                            onDoubleTap = { tap ->
                                val curr = scaleAnim.value
                                if (curr > 0.75f) {
                                    fitWholeCircle(animated = true, resetRotation = false)
                                } else {
                                    val next = (curr * 2.1f).coerceIn(0.55f, 1.45f)
                                    val sx = (tap.x - offsetXAnim.value) / curr
                                    val sy = (tap.y - offsetYAnim.value) / curr
                                    animateCameraTo(
                                        targetScale = next,
                                        targetX = viewportSize.width * 0.5f - sx * next,
                                        targetY = viewportSize.height * 0.5f - sy * next,
                                        targetRotationDeg = rotationAnim.value
                                    )
                                }
                            },
                            onTap = { tap ->
                                val sx = (tap.x - offsetXAnim.value) / scaleAnim.value
                                val sy = (tap.y - offsetYAnim.value) / scaleAnim.value
                                val invRad = -rotationAnim.value * (PI / 180.0)
                                val c = cos(invRad).toFloat()
                                val s = sin(invRad).toFloat()
                                val wx = sx * c - sy * s
                                val wy = sx * s + sy * c

                                val hit = findTappedCircularPerson(wx, wy, scaleAnim.value, circularLayout)
                                if (hit != null) {
                                    searchOpen = false
                                    if (spotlightPersonId != hit.person.id) {
                                        highlightBothBranches = false
                                    }
                                    spotlightPersonId = hit.person.id
                                } else if (spotlightPersonId != null || searchOpen) {
                                    spotlightPersonId = null
                                    highlightBothBranches = false
                                    searchOpen = false
                                }
                            }
                        )
                    }
            ) {
                drawCircularFamilyTree(
                    layout = circularLayout,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    rotationDeg = rotationDeg,
                    palette = palette,
                    avatarAssets = avatarAssets,
                    mePersonId = mePersonId,
                    highlight = highlight,
                    dashPhase = dashPhase
                )
            }
        }

        // Floating Panels Above Controls Row (Search, Person Detail Card, or Maternal Starter Builder)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, bottom = bottomControlsPadding + 114.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search Overlay (by Name or Alias)
            AnimatedVisibility(
                visible = searchOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surface.copy(alpha = 0.97f),
                    border = BorderStroke(1.dp, semanticColors.subtleBorder),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .widthIn(max = 324.dp)
                        .testTag("circular_search_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search by name or alias...", fontSize = 13.sp) },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        if (searchQuery.isNotEmpty()) {
                                            searchQuery = ""
                                        } else {
                                            searchOpen = false
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close search",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colorScheme.primary,
                                unfocusedBorderColor = semanticColors.subtleBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("circular_search_input")
                        )

                        if (searchMatches.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 210.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(searchMatches, key = { it.person.id }) { match ->
                                    val dotColor = if (Gender.fromRaw(match.person.gender) == Gender.FEMALE) {
                                        palette.femaleFill
                                    } else {
                                        palette.maleFill
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                searchOpen = false
                                                searchQuery = ""
                                                focusOnCircularPerson(match.person.id, targetScale = 0.88f)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = match.person.fullName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (match.person.nickname.isNotBlank()) {
                                                Text(
                                                    text = "aka ${match.person.nickname}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Gen ${match.generationNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Clean Person Detail Card (with Flip the Circle OR Highlight Both Branches)
            AnimatedVisibility(
                visible = focusedNode != null && !searchOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                if (focusedNode != null) {
                    val focusedMaternalTarget = remember(focusedNode.person.id, persons, unions) {
                        CircularTreeLayoutEngine.resolveMaternalFlipTarget(
                            person = focusedNode.person,
                            persons = persons,
                            unions = unions
                        )
                    }
                    CircularPersonDetailCard(
                        node = focusedNode,
                        layout = circularLayout,
                        palette = palette,
                        kinship = kinshipMap[focusedNode.person.id],
                        crossLink = focusedCrossLink,
                        maternalFlipTarget = focusedMaternalTarget,
                        bothBranchesActive = highlightBothBranches,
                        isFlipping = isFlipping,
                        onFlipToMaternalTree = { trigger3DFlipForward(it) },
                        onToggleBothBranches = { highlightBothBranches = !highlightBothBranches },
                        onOpenFullProfile = onOpenPersonProfile,
                        onAddRelative = onQuickAddRelative,
                        onDismiss = {
                            spotlightPersonId = null
                            highlightBothBranches = false
                        }
                    )
                }
            }

            // Guided Starter Builder Card when flipping into a maternal tree whose seed spouse has no parents added yet
            val originName = flipBackStack.lastOrNull()?.originPersonName
            val seedCandidate = if (flipBackStack.isNotEmpty()) {
                persons.firstOrNull { p ->
                    originName != null && p.fullName.equals(originName, ignoreCase = true)
                } ?: persons.firstOrNull { it.id == circularLayout.rootPersonId }
            } else {
                null
            }
            val seedAlreadyHasParents = seedCandidate != null &&
                GraphCycleValidator.parentUnionOf(seedCandidate.id, unions) != null
            val starterSeedPerson = if (focusedNode == null && !searchOpen && seedCandidate != null && !seedAlreadyHasParents) {
                seedCandidate
            } else {
                null
            }
            AnimatedVisibility(
                visible = starterSeedPerson != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                if (starterSeedPerson != null) {
                    CircularMaternalStarterCard(
                        seedPerson = starterSeedPerson,
                        onAddParent = { onAddSpecificRelative(it, AddRelativeRelation.PARENT) },
                        onAddSibling = { onAddSpecificRelative(it, AddRelativeRelation.SIBLING) }
                    )
                }
            }
        }

        // Bottom-Start Collapsible / Expandable Floating Controls Pill
        Surface(
            shape = RoundedCornerShape(50),
            color = colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, semanticColors.subtleBorder),
            tonalElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 128.dp, bottom = bottomControlsPadding)
                .testTag("circular_controls_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 3.dp, vertical = 2.dp)
            ) {
                IconButton(
                    onClick = { isControlsExpanded = !isControlsExpanded },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("circular_controls_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isControlsExpanded) Icons.Rounded.ChevronLeft else Icons.Rounded.Tune,
                        contentDescription = if (isControlsExpanded) "Collapse circular controls" else "Expand circular controls",
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(
                    visible = isControlsExpanded,
                    enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(semanticColors.subtleBorder)
                        )

                        IconButton(
                            onClick = { searchOpen = !searchOpen },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Find person in circular tree",
                                tint = if (searchOpen) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                if (mePersonId != null && mePersonId in circularLayout.nodesById) {
                                    focusOnCircularPerson(mePersonId, targetScale = 0.85f)
                                } else {
                                    fitWholeCircle(animated = true)
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_find_me_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = "Find yourself in circular tree",
                                tint = colorScheme.primary,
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
                            onClick = { rotateWheelBy(-30f) },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_rotate_left_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.RotateLeft,
                                contentDescription = "Rotate circular tree counter-clockwise",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = { rotateWheelBy(30f) },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_rotate_right_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                                contentDescription = "Rotate circular tree clockwise",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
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
                                val next = (scale * 1.30f).coerceIn(0.14f, 3.2f)
                                val cx = viewportSize.width * 0.5f
                                val cy = viewportSize.height * 0.5f
                                val zf = next / scale
                                animateCameraTo(
                                    targetScale = next,
                                    targetX = cx - (cx - offsetX) * zf,
                                    targetY = cy - (cy - offsetY) * zf,
                                    targetRotationDeg = rotationDeg
                                )
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_zoom_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Zoom in circular tree",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                val next = (scale * 0.77f).coerceIn(0.14f, 3.2f)
                                val cx = viewportSize.width * 0.5f
                                val cy = viewportSize.height * 0.5f
                                val zf = next / scale
                                animateCameraTo(
                                    targetScale = next,
                                    targetX = cx - (cx - offsetX) * zf,
                                    targetY = cy - (cy - offsetY) * zf,
                                    targetRotationDeg = rotationDeg
                                )
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_zoom_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Zoom out circular tree",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                spotlightPersonId = null
                                highlightBothBranches = false
                                fitWholeCircle(animated = true, resetRotation = true)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_fit_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = "Fit and reset rotation",
                                tint = colorScheme.onSurfaceVariant,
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
                            onClick = { isPaperPosterTheme = !isPaperPosterTheme },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("circular_theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isPaperPosterTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = if (isPaperPosterTheme) "Switch to dark circular theme" else "Switch to parchment poster theme",
                                tint = if (isPaperPosterTheme) Color(0xFFF59E0B) else colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom-Right Live Interactive Circular Minimap Preview
        if (circularLayout.nodes.isNotEmpty()) {
            CircularTreeMinimap(
                layout = circularLayout,
                palette = palette,
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                rotationDeg = rotationDeg,
                viewportSize = viewportSize,
                highlight = highlight,
                onNavigateToRotatedWorld = { rwx, rwy ->
                    val targetX = viewportSize.width * 0.5f - rwx * scaleAnim.value
                    val targetY = viewportSize.height * 0.5f - rwy * scaleAnim.value
                    scope.launch {
                        offsetXAnim.snapTo(targetX)
                        offsetYAnim.snapTo(targetY)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 14.dp, bottom = bottomControlsPadding)
            )
        }
    }
}
