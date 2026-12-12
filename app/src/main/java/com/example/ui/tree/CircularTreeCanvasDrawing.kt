package com.example.ui.tree

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.domain.CircularBranchArc
import com.example.domain.CircularBranchConnector
import com.example.domain.CircularCoupleLink
import com.example.domain.CircularCrossLink
import com.example.domain.CircularGenerationRing
import com.example.domain.CircularLineageHighlight
import com.example.domain.CircularPersonNode
import com.example.domain.CircularTreeLayout
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.Gender
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class CircularCanvasPalette(
    val background: Color,
    val ringEvenFill: Color,
    val ringOddFill: Color,
    val ringStroke: Color,
    val genLabelColor: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val coupleLinkColor: Color,
    val trunkNeutralColor: Color,
    val crossLinkColor: Color,
    val maleFill: Color,
    val maleIconTint: Color,
    val femaleFill: Color,
    val femaleIconTint: Color,
    val otherFill: Color,
    val avatarRim: Color,
    val selectedHalo: Color,
    val branchColors: List<Color>
)

internal val CircularParchmentPalette = CircularCanvasPalette(
    background = Color(0xFFF7FAF5),
    ringEvenFill = Color(0xFFF7FAF5),
    ringOddFill = Color(0xFFECEFEA),
    ringStroke = Color(0xFFC1C9BF),
    genLabelColor = Color(0xFF414942),
    textPrimary = Color(0xFF181C1A),
    textMuted = Color(0xFF414942),
    coupleLinkColor = Color(0xFF815432),
    trunkNeutralColor = Color(0xFF414942),
    crossLinkColor = Color(0xFF8F4229),
    maleFill = Color(0xFF2E5B6B),
    maleIconTint = Color(0xFFFFFFFF),
    femaleFill = Color(0xFF8F4229),
    femaleIconTint = Color(0xFFFFFFFF),
    otherFill = Color(0xFF414942),
    avatarRim = Color(0xFFFFFFFF),
    selectedHalo = Color(0xFF023A1D),
    branchColors = listOf(
        Color(0xFF1F5132), // Siddappa — Forest Canopy
        Color(0xFFA66321), // Anjarappa — Warm Ochre
        Color(0xFF2E5B6B), // Lakshmamma — Heritage Teal
        Color(0xFF8F4229), // Ajjappa — Terracotta Rust
        Color(0xFF4C6B28), // Kenchappa — Olive Sprout
        Color(0xFF1B6B5A), // Narasappa — River Teal
        Color(0xFF6B4E35), // Kenchamma — Cedar Bark
        Color(0xFF3D4F43), // Krishnappa — Moss Pine
        Color(0xFF023A1D), // Deep Forest
        Color(0xFF815432)  // Warm Cedar
    )
)

internal val CircularDarkPalette = CircularCanvasPalette(
    background = Color(0xFF0D1117),
    ringEvenFill = Color(0xFF101620),
    ringOddFill = Color(0xFF161E2B),
    ringStroke = Color(0xFF273449),
    genLabelColor = Color(0xFF94A3B8),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    coupleLinkColor = Color(0xFFCBD5E1),
    trunkNeutralColor = Color(0xFF64748B),
    crossLinkColor = Color(0xFFFBBF24),
    maleFill = Color(0xFF2563EB),
    maleIconTint = Color(0xFFEFF6FF),
    femaleFill = Color(0xFFEC4899),
    femaleIconTint = Color(0xFFFDF2F8),
    otherFill = Color(0xFF475569),
    avatarRim = Color(0xFF0F172A),
    selectedHalo = Color(0xFF34D399),
    branchColors = listOf(
        Color(0xFF34D399), // Emerald Mint (Siddappa)
        Color(0xFFF59E0B), // Warm Amber (Anjarappa)
        Color(0xFFA78BFA), // Soft Violet (Lakshmamma)
        Color(0xFFFB7185), // Coral Rust (Ajjappa)
        Color(0xFFA3E635), // Olive Lime (Kenchappa)
        Color(0xFF2DD4BF), // Electric Teal (Narasappa)
        Color(0xFFE879F9), // Orchid Plum (Kenchamma)
        Color(0xFF60A5FA), // Sky Slate (Krishnappa)
        Color(0xFF38BDF8), // Cyan
        Color(0xFFFB923C)  // Peach Orange
    )
)

internal fun CircularCanvasPalette.branchColorFor(index: Int): Color {
    if (branchColors.isEmpty()) return trunkNeutralColor
    val safeIdx = ((index % branchColors.size) + branchColors.size) % branchColors.size
    return branchColors[safeIdx]
}

internal fun findTappedCircularPerson(
    worldX: Float,
    worldY: Float,
    scale: Float,
    layout: CircularTreeLayout
): CircularPersonNode? {
    val hitRadiusWorld = (26f / scale.coerceAtLeast(0.28f)).coerceIn(24f, 68f)
    var best: CircularPersonNode? = null
    var bestDist = Float.MAX_VALUE
    for (node in layout.nodes) {
        val d = hypot(worldX - node.x, worldY - node.y)
        if (d <= hitRadiusWorld && d < bestDist) {
            bestDist = d
            best = node
        }
    }
    return best
}

/**
 * Renders the full 5-layer Circular Family Tree onto the Compose Canvas:
 * 1. Concentric generation rings + 12-o'clock Gen 1..N labels
 * 2. Colored outer branch arcs + curved perimeter branch labels
 * 3. Radial-arc-radial parent-to-child connectors
 * 4. Dashed inward-curved within-family marriage links + short solid couple links
 * 5. Male/female avatars + upright rotated radial names with ♥# cross-marriage badges
 */
internal fun DrawScope.drawCircularFamilyTree(
    layout: CircularTreeLayout,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    rotationDeg: Float = 0f,
    palette: CircularCanvasPalette,
    avatarAssets: CanvasAvatarAssets,
    mePersonId: String?,
    highlight: CircularLineageHighlight?,
    dashPhase: Float
) {
    if (layout.nodes.isEmpty()) return
    val origin = Offset(offsetX, offsetY)
    val dimFactor = 0.16f

    // Layer 1: Concentric generation rings (drawn largest to smallest so fills layer cleanly)
    drawCircularGenerationRings(
        rings = layout.rings,
        origin = origin,
        scale = scale,
        rotationDeg = rotationDeg,
        palette = palette
    )

    // Layer 2: Outer branch arcs + perimeter founder names
    drawCircularBranchArcs(
        arcs = layout.branchArcs,
        origin = origin,
        scale = scale,
        rotationDeg = rotationDeg,
        palette = palette,
        highlight = highlight,
        layout = layout,
        dimFactor = dimFactor
    )

    // Layer 3: Radial-arc-radial parent-to-child connectors
    drawCircularBranchConnectors(
        connectors = layout.branchConnectors,
        origin = origin,
        scale = scale,
        rotationDeg = rotationDeg,
        palette = palette,
        highlight = highlight,
        layout = layout,
        dimFactor = dimFactor
    )

    // Layer 4a: Dashed inward-bent curves for marriages within the family
    drawCircularCrossLinks(
        crossLinks = layout.crossLinks,
        origin = origin,
        scale = scale,
        rotationDeg = rotationDeg,
        palette = palette,
        highlight = highlight,
        dashPhase = dashPhase,
        dimFactor = dimFactor
    )

    // Layer 4b: Short solid couple links
    drawCircularCoupleLinks(
        coupleLinks = layout.coupleLinks,
        origin = origin,
        scale = scale,
        rotationDeg = rotationDeg,
        palette = palette,
        highlight = highlight,
        dimFactor = dimFactor
    )

    // Layer 5: Person circular badges + radially rotated upright names
    drawCircularPeople(
        nodes = layout.nodes,
        origin = origin,
        scale = scale,
        rotationDeg = rotationDeg,
        palette = palette,
        avatarAssets = avatarAssets,
        mePersonId = mePersonId,
        highlight = highlight,
        dimFactor = dimFactor
    )
}

private fun DrawScope.drawCircularGenerationRings(
    rings: List<CircularGenerationRing>,
    origin: Offset,
    scale: Float,
    rotationDeg: Float,
    palette: CircularCanvasPalette
) {
    for (ring in rings.asReversed()) {
        val rScreen = ring.outerRadius * scale
        val fillColor = if (ring.generationNumber % 2 == 1) palette.ringOddFill else palette.ringEvenFill
        drawCircle(
            color = fillColor,
            radius = rScreen,
            center = origin
        )
        drawCircle(
            color = palette.ringStroke,
            radius = rScreen,
            center = origin,
            style = Stroke(width = (1.1f * scale).coerceIn(0.75f, 2.0f))
        )
    }

    // Draw "Gen 1" .. "Gen 7" cleanly down the rotated 16° gap
    if (scale >= 0.18f) {
        val gapAngleDeg = -90f + rotationDeg
        val normGap = ((gapAngleDeg % 360f) + 360f) % 360f
        val textRot = if (normGap > 0f && normGap < 180f) gapAngleDeg - 90f else gapAngleDeg + 90f

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.genLabelColor.toArgb()
                textAlign = Paint.Align.CENTER
                textSize = (15f * scale).coerceIn(8.5f, 22f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            for (ring in rings) {
                val labelWorldR = if (ring.generationNumber == 1) {
                    ring.outerRadius * 0.62f
                } else {
                    ring.innerRadius + (ring.outerRadius - ring.innerRadius) * 0.50f
                }
                val pt = polarToScreen(origin, labelWorldR, gapAngleDeg, scale)
                native.save()
                native.translate(pt.x, pt.y)
                native.rotate(textRot)
                native.drawText("Gen ${ring.generationNumber}", 0f, labelPaint.textSize * 0.35f, labelPaint)
                native.restore()
            }
        }
    }
}

private fun DrawScope.drawCircularBranchArcs(
    arcs: List<CircularBranchArc>,
    origin: Offset,
    scale: Float,
    rotationDeg: Float,
    palette: CircularCanvasPalette,
    highlight: CircularLineageHighlight?,
    layout: CircularTreeLayout,
    dimFactor: Float
) {
    if (arcs.isEmpty()) return
    val highlightedBranches = if (highlight != null) {
        highlight.highlightedPersonIds.mapNotNull { layout.nodesById[it]?.branchId }.toSet()
    } else {
        emptySet()
    }

    for (arc in arcs) {
        val sweep = arc.endAngleDeg - arc.startAngleDeg
        if (sweep <= 0.5f) continue
        val alpha = if (highlight == null || arc.branchId in highlightedBranches) 1f else dimFactor
        val color = palette.branchColorFor(arc.colorIndex).copy(alpha = alpha)
        val rScreen = arc.radius * scale

        drawArc(
            color = color,
            startAngle = arc.startAngleDeg + rotationDeg,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(origin.x - rScreen, origin.y - rScreen),
            size = Size(rScreen * 2f, rScreen * 2f),
            style = Stroke(
                width = (7.5f * scale).coerceIn(2.8f, 11f),
                cap = StrokeCap.Round
            )
        )

        if (scale >= 0.16f) {
            val midDeg = (arc.startAngleDeg + arc.endAngleDeg) * 0.5f + rotationDeg
            val labelR = (arc.radius + 32f) * scale
            val rad = midDeg * (PI / 180.0)
            val lx = origin.x + (labelR * cos(rad)).toFloat()
            val ly = origin.y + (labelR * sin(rad)).toFloat()

            val norm = ((midDeg % 360f) + 360f) % 360f
            // Keep perimeter arc title upright along the circle tangent at any rotation
            val rotDeg = if (norm > 0f && norm < 180f) {
                midDeg - 90f
            } else {
                midDeg + 90f
            }

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color.toArgb()
                    textAlign = Paint.Align.CENTER
                    textSize = (22f * scale).coerceIn(10.5f, 30f)
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                }
                native.save()
                native.translate(lx, ly)
                native.rotate(rotDeg)
                native.drawText(arc.label, 0f, textPaint.textSize * 0.35f, textPaint)
                native.restore()
            }
        }
    }
}

private fun DrawScope.drawCircularBranchConnectors(
    connectors: List<CircularBranchConnector>,
    origin: Offset,
    scale: Float,
    rotationDeg: Float,
    palette: CircularCanvasPalette,
    highlight: CircularLineageHighlight?,
    layout: CircularTreeLayout,
    dimFactor: Float
) {
    val nodeRadiusWorld = 13f
    for (conn in connectors) {
        if (conn.childTargets.isEmpty()) continue

        val isRootFan = conn.parentRadius < 340f && conn.childTargets.mapNotNull {
            layout.nodesById[it.personId]?.branchColorIndex
        }.distinct().size > 1

        val baseColor = if (isRootFan) {
            palette.trunkNeutralColor
        } else {
            palette.branchColorFor(conn.branchColorIndex)
        }

        val unionHighlighted = highlight == null || conn.unionId in highlight.highlightedUnionIds
        val baseAlpha = if (unionHighlighted) 0.90f else dimFactor
        val strokeW = (if (highlight != null && unionHighlighted) 2.8f else 2.0f) * scale
        val clampedStroke = strokeW.coerceIn(1.0f, 4.2f)

        val arcScreenR = conn.arcRadius * scale
        val pStartR = if (conn.parentRadius < 10f) {
            nodeRadiusWorld + 4f
        } else if (conn.isSingleParent) {
            conn.parentRadius + nodeRadiusWorld + 3f
        } else {
            conn.parentRadius
        }

        // 1. Radial stem outward from parent/couple midpoint to the sibling arc
        val stemStart = polarToScreen(origin, pStartR, conn.parentAngleDeg + rotationDeg, scale)
        val stemEnd = polarToScreen(origin, conn.arcRadius, conn.parentAngleDeg + rotationDeg, scale)

        if (conn.childTargets.size == 1 && abs(conn.childTargets[0].angleDeg - conn.parentAngleDeg) < 0.7f) {
            val t = conn.childTargets[0]
            val childEnd = polarToScreen(
                origin,
                (t.radius - nodeRadiusWorld).coerceAtLeast(pStartR),
                t.angleDeg + rotationDeg,
                scale
            )
            val targetHighlighted = highlight == null || t.personId in highlight.highlightedPersonIds
            val legAlpha = if (targetHighlighted) 0.92f else dimFactor
            drawLine(
                color = baseColor.copy(alpha = legAlpha),
                start = stemStart,
                end = childEnd,
                strokeWidth = clampedStroke,
                cap = StrokeCap.Round
            )
            continue
        }

        drawLine(
            color = baseColor.copy(alpha = baseAlpha),
            start = stemStart,
            end = stemEnd,
            strokeWidth = clampedStroke,
            cap = StrokeCap.Round
        )

        // 2. Smooth circular arc spanning from min(parent, children) to max(parent, children)
        val allAngles = conn.childTargets.map { it.angleDeg } + conn.parentAngleDeg
        val minAngle = allAngles.minOrNull() ?: conn.parentAngleDeg
        val maxAngle = allAngles.maxOrNull() ?: conn.parentAngleDeg
        val sweep = maxAngle - minAngle
        if (sweep > 0.1f) {
            drawArc(
                color = baseColor.copy(alpha = baseAlpha),
                startAngle = minAngle + rotationDeg,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(origin.x - arcScreenR, origin.y - arcScreenR),
                size = Size(arcScreenR * 2f, arcScreenR * 2f),
                style = Stroke(width = clampedStroke, cap = StrokeCap.Round)
            )
        }

        // 3. Radial legs from arc outward into each child's avatar
        for (target in conn.childTargets) {
            val childNode = layout.nodesById[target.personId]
            val legColor = if (isRootFan && childNode != null) {
                palette.branchColorFor(childNode.branchColorIndex)
            } else {
                baseColor
            }
            val legHighlighted = highlight == null ||
                (target.personId in highlight.highlightedPersonIds &&
                    conn.parentIds.any { it in highlight.highlightedPersonIds })
            val legAlpha = if (legHighlighted) 0.92f else dimFactor
            val legStroke = (if (highlight != null && legHighlighted) 3.0f else 2.0f) * scale

            val arcPt = polarToScreen(origin, conn.arcRadius, target.angleDeg + rotationDeg, scale)
            val childPt = polarToScreen(
                origin,
                (target.radius - nodeRadiusWorld).coerceAtLeast(conn.arcRadius),
                target.angleDeg + rotationDeg,
                scale
            )
            drawLine(
                color = legColor.copy(alpha = legAlpha),
                start = arcPt,
                end = childPt,
                strokeWidth = legStroke.coerceIn(1.0f, 4.4f),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawCircularCrossLinks(
    crossLinks: List<CircularCrossLink>,
    origin: Offset,
    scale: Float,
    rotationDeg: Float,
    palette: CircularCanvasPalette,
    highlight: CircularLineageHighlight?,
    dashPhase: Float,
    dimFactor: Float
) {
    for (cross in crossLinks) {
        val highlighted = highlight == null || cross.unionId in highlight.highlightedCrossLinkIds
        val alpha = if (highlighted) 0.95f else dimFactor
        val pA = polarToScreen(origin, cross.radiusA, cross.angleADeg + rotationDeg, scale)
        val pB = polarToScreen(origin, cross.radiusB, cross.angleBDeg + rotationDeg, scale)

        // Bend the dashed within-family marriage curve gracefully inward toward the center
        var deltaDeg = cross.angleBDeg - cross.angleADeg
        while (deltaDeg > 180f) deltaDeg -= 360f
        while (deltaDeg < -180f) deltaDeg += 360f
        val midAngle = cross.angleADeg + deltaDeg * 0.5f + rotationDeg
        val inwardPull = (0.14f + (abs(deltaDeg) / 180f) * 0.22f).coerceIn(0.14f, 0.34f)
        val ctrlR = min(cross.radiusA, cross.radiusB) * (1f - inwardPull)
        val ctrl = polarToScreen(origin, ctrlR, midAngle, scale)

        val path = Path().apply {
            moveTo(pA.x, pA.y)
            quadraticTo(ctrl.x, ctrl.y, pB.x, pB.y)
        }

        drawPath(
            path = path,
            color = palette.crossLinkColor.copy(alpha = alpha),
            style = Stroke(
                width = ((if (highlight != null && highlighted) 3.4f else 2.3f) * scale).coerceIn(1.2f, 4.8f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf((8f * scale).coerceAtLeast(4f), (6f * scale).coerceAtLeast(3f)),
                    phase = if (highlight != null && highlighted) -dashPhase * 28f else 0f
                )
            )
        )

        // Draw a crisp heart badge right on the curve midpoint (quadratic Bezier t = 0.5)
        val midX = 0.25f * pA.x + 0.5f * ctrl.x + 0.25f * pB.x
        val midY = 0.25f * pA.y + 0.5f * ctrl.y + 0.25f * pB.y
        val midPt = Offset(midX, midY)
        val badgeR = ((if (highlight != null && highlighted) 12.5f else 9.8f) * scale).coerceIn(6.5f, 16f)

        if (highlight != null && highlighted) {
            drawCircle(
                color = palette.crossLinkColor.copy(alpha = 0.24f),
                radius = badgeR * 1.55f,
                center = midPt
            )
        }
        drawCircle(
            color = palette.background.copy(alpha = if (highlighted) 0.96f else dimFactor),
            radius = badgeR + (1.4f * scale).coerceIn(0.8f, 2.4f),
            center = midPt
        )
        drawCircle(
            color = palette.crossLinkColor.copy(alpha = alpha),
            radius = badgeR,
            center = midPt
        )
        drawIntoCanvas { canvas ->
            val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.White.copy(alpha = alpha).toArgb()
                textAlign = Paint.Align.CENTER
                textSize = (badgeR * 1.28f).coerceIn(8f, 20f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.nativeCanvas.drawText("♥", midPt.x, midPt.y + heartPaint.textSize * 0.36f, heartPaint)
        }
    }
}

private fun DrawScope.drawCircularCoupleLinks(
    coupleLinks: List<CircularCoupleLink>,
    origin: Offset,
    scale: Float,
    rotationDeg: Float,
    palette: CircularCanvasPalette,
    highlight: CircularLineageHighlight?,
    dimFactor: Float
) {
    for (link in coupleLinks) {
        val highlighted = highlight == null || link.unionId in highlight.highlightedUnionIds
        val alpha = if (highlighted) 0.92f else dimFactor
        val strokeW = (2.4f * scale).coerceIn(1.2f, 3.8f)

        val sweep = link.endAngleDeg - link.startAngleDeg
        if (link.radius < 60f || sweep > 90f) {
            val pA = polarToScreen(origin, link.radius, link.startAngleDeg + rotationDeg, scale)
            val pB = polarToScreen(origin, link.radius, link.endAngleDeg + rotationDeg, scale)
            drawLine(
                color = palette.coupleLinkColor.copy(alpha = alpha),
                start = pA,
                end = pB,
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        } else {
            val rScreen = link.radius * scale
            drawArc(
                color = palette.coupleLinkColor.copy(alpha = alpha),
                startAngle = link.startAngleDeg + rotationDeg,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(origin.x - rScreen, origin.y - rScreen),
                size = Size(rScreen * 2f, rScreen * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
    }
}

private fun DrawScope.drawCircularPeople(
    nodes: List<CircularPersonNode>,
    origin: Offset,
    scale: Float,
    rotationDeg: Float,
    palette: CircularCanvasPalette,
    avatarAssets: CanvasAvatarAssets,
    mePersonId: String?,
    highlight: CircularLineageHighlight?,
    dimFactor: Float
) {
    val avatarR = (13.5f * scale).coerceIn(4.5f, 24f)

    for (node in nodes) {
        val effectiveAngle = node.angleDeg + rotationDeg
        val screenPt = if (node.radius < 0.5f) origin else polarToScreen(origin, node.radius, effectiveAngle, scale)
        val cx = screenPt.x
        val cy = screenPt.y
        if (cx < -180f || cx > size.width + 180f || cy < -180f || cy > size.height + 180f) continue

        val isFocused = highlight?.focusPersonId == node.person.id
        val isOnPrimaryPath = highlight != null && node.person.id in highlight.primaryPathPersonIds
        val isHighlighted = highlight == null || node.person.id in highlight.highlightedPersonIds
        val isMe = node.person.id == mePersonId
        val alpha = if (isHighlighted) 1f else dimFactor

        val gender = Gender.fromRaw(node.person.gender)
        val fillColor = when (gender) {
            Gender.MALE -> palette.maleFill
            Gender.FEMALE -> palette.femaleFill
            Gender.OTHER -> palette.otherFill
        }
        val iconTint = when (gender) {
            Gender.MALE -> palette.maleIconTint
            Gender.FEMALE -> palette.femaleIconTint
            Gender.OTHER -> palette.maleIconTint
        }

        // Focus / Me spotlight halo ring
        if (isFocused || isMe) {
            drawCircle(
                color = palette.selectedHalo.copy(alpha = if (isFocused) 0.30f else 0.22f * alpha),
                radius = avatarR + (6.5f * scale).coerceIn(3f, 10f),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = palette.selectedHalo.copy(alpha = alpha),
                radius = avatarR + (3.2f * scale).coerceIn(1.8f, 5.5f),
                center = Offset(cx, cy),
                style = Stroke(width = (2.2f * scale).coerceIn(1.3f, 3.6f))
            )
        }

        // Crisp background rim + circular gender fill
        drawCircle(
            color = palette.avatarRim.copy(alpha = alpha),
            radius = avatarR + (1.8f * scale).coerceIn(0.8f, 3f),
            center = Offset(cx, cy)
        )
        drawCircle(
            color = fillColor.copy(alpha = alpha),
            radius = avatarR,
            center = Offset(cx, cy)
        )

        // Custom uploaded photo OR male/female silhouette icon inside the circular badge
        val customPhoto = avatarAssets.customPhotos[node.person.id]
        if (customPhoto != null) {
            val circleClip = Path().apply {
                addOval(Rect(cx - avatarR, cy - avatarR, cx + avatarR, cy + avatarR))
            }
            clipPath(circleClip) {
                val d = (avatarR * 2f).roundToInt().coerceAtLeast(2)
                drawImage(
                    image = customPhoto,
                    dstOffset = IntOffset((cx - avatarR).roundToInt(), (cy - avatarR).roundToInt()),
                    dstSize = IntSize(d, d),
                    alpha = alpha
                )
            }
        } else if (avatarR >= 5.5f) {
            val iconBitmap = if (gender == Gender.FEMALE) avatarAssets.femaleIcon else avatarAssets.maleIcon
            val iconR = avatarR * 0.68f
            val side = (iconR * 2f).roundToInt().coerceAtLeast(2)
            drawImage(
                image = iconBitmap,
                dstOffset = IntOffset((cx - iconR).roundToInt(), (cy - iconR).roundToInt()),
                dstSize = IntSize(side, side),
                alpha = alpha,
                colorFilter = ColorFilter.tint(iconTint.copy(alpha = alpha))
            )
        }

        // Labels (skip tiny illegible text only when extremely zoomed out)
        if (scale >= 0.22f) {
            drawCircularPersonLabel(
                node = node,
                effectiveAngleDeg = effectiveAngle,
                screenCenter = Offset(cx, cy),
                avatarR = avatarR,
                scale = scale,
                alpha = alpha,
                isBold = isFocused || isOnPrimaryPath || node.generationNumber <= 3,
                palette = palette
            )
        }
    }
}

private fun DrawScope.drawCircularPersonLabel(
    node: CircularPersonNode,
    effectiveAngleDeg: Float,
    screenCenter: Offset,
    avatarR: Float,
    scale: Float,
    alpha: Float,
    isBold: Boolean,
    palette: CircularCanvasPalette
) {
    val displayName = formatCircularDisplayName(node.person.fullName, node.person.nickname)
    val crossTag = node.crossLinkNumber?.let { "♥$it" }

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val fontSize = (when {
            node.generationNumber <= 2 -> 15.5f
            node.generationNumber == 3 -> 14.5f
            node.generationNumber == 4 -> 14.2f
            else -> 13.4f
        } * scale).coerceIn(7.5f, 22f)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textPrimary.copy(alpha = alpha).toArgb()
            textSize = fontSize
            typeface = Typeface.create(
                Typeface.SANS_SERIF,
                if (isBold) Typeface.BOLD else Typeface.NORMAL
            )
        }

        val heartPaint = if (crossTag != null) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.crossLinkColor.copy(alpha = alpha).toArgb()
                textSize = fontSize * 0.94f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        } else null

        if (node.generationNumber <= 3) {
            // Generations 1..3: crisp horizontal label centered neatly beneath each node
            namePaint.textAlign = Paint.Align.CENTER
            val yBelow = screenCenter.y + avatarR + fontSize * 1.15f
            if (displayName.contains(" (") && displayName.length > 20) {
                val mainPart = displayName.substringBefore(" (")
                val nickPart = "(" + displayName.substringAfter(" (")
                native.drawText(mainPart, screenCenter.x, yBelow, namePaint)
                namePaint.textSize = fontSize * 0.88f
                native.drawText(nickPart, screenCenter.x, yBelow + fontSize * 1.1f, namePaint)
            } else {
                native.drawText(displayName, screenCenter.x, yBelow, namePaint)
            }
        } else {
            // Generation 4 outward: rotated along the live effective radius and flipped on the left
            // half so NO label is ever upside down even while spinning the wheel!
            val norm = ((effectiveAngleDeg % 360f) + 360f) % 360f
            val isLeftHalf = norm > 90f && norm < 270f
            val rotDeg = if (isLeftHalf) norm + 180f else norm
            val gap = avatarR + (6.5f * scale).coerceAtLeast(3f)
            val baselineY = fontSize * 0.34f

            native.save()
            native.translate(screenCenter.x, screenCenter.y)
            native.rotate(rotDeg)

            if (!isLeftHalf) {
                namePaint.textAlign = Paint.Align.LEFT
                native.drawText(displayName, gap, baselineY, namePaint)
                if (crossTag != null && heartPaint != null) {
                    heartPaint.textAlign = Paint.Align.LEFT
                    val nameW = namePaint.measureText(displayName)
                    native.drawText(" $crossTag", gap + nameW, baselineY, heartPaint)
                }
            } else {
                if (crossTag != null && heartPaint != null) {
                    heartPaint.textAlign = Paint.Align.RIGHT
                    native.drawText(crossTag, -gap, baselineY, heartPaint)
                    val tagW = heartPaint.measureText("$crossTag ")
                    namePaint.textAlign = Paint.Align.RIGHT
                    native.drawText(displayName, -gap - tagW, baselineY, namePaint)
                } else {
                    namePaint.textAlign = Paint.Align.RIGHT
                    native.drawText(displayName, -gap, baselineY, namePaint)
                }
            }
            native.restore()
        }
    }
}

private fun formatCircularDisplayName(fullName: String, nickname: String): String {
    val base = fullName.trim()
    val nick = nickname.trim()
    val combined = if (nick.isNotBlank() && !base.contains(nick, ignoreCase = true)) {
        "$base ($nick)"
    } else {
        base
    }
    return if (combined.length > 28) combined.take(27) + "…" else combined
}

private fun polarToScreen(
    origin: Offset,
    worldRadius: Float,
    angleDeg: Float,
    scale: Float
): Offset {
    val (wx, wy) = CircularTreeLayoutEngine.polarToCartesian(worldRadius, angleDeg)
    return Offset(origin.x + wx * scale, origin.y + wy * scale)
}
