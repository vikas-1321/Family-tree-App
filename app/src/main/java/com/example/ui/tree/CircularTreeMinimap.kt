package com.example.ui.tree

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.domain.CircularLineageHighlight
import com.example.domain.CircularTreeLayout
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.Gender
import com.example.ui.theme.LocalKinRootColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive live circular minimap preview anchored in the bottom-right corner.
 * Displays scaled concentric rings, color-coded perimeter branch arcs, member dots,
 * and a live viewport box showing the current camera window. Tapping or dragging inside
 * the minimap pans the main circular camera smoothly to that region.
 */
@Composable
internal fun CircularTreeMinimap(
    layout: CircularTreeLayout,
    palette: CircularCanvasPalette,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    rotationDeg: Float,
    viewportSize: IntSize,
    highlight: CircularLineageHighlight?,
    onNavigateToRotatedWorld: (rotatedWorldX: Float, rotatedWorldY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val semanticColors = LocalKinRootColors.current
    val worldExtent = (layout.outerRadius + 96f).coerceAtLeast(240f)

    val cardBg = if (palette == CircularParchmentPalette) {
        androidx.compose.ui.graphics.lerp(
            palette.background,
            colorScheme.tertiaryContainer,
            0.34f
        ).copy(alpha = 0.95f)
    } else {
        palette.background.copy(alpha = 0.94f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.2.dp, semanticColors.subtleBorder),
        tonalElevation = 4.dp,
        shadowElevation = 5.dp,
        modifier = modifier
            .size(106.dp)
            .testTag("circular_minimap_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("circular_minimap_canvas")
                    .pointerInput(worldExtent) {
                        detectTapGestures { pt ->
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val miniScale = (minOf(size.width, size.height) * 0.45f) / worldExtent
                            if (miniScale > 0f) {
                                onNavigateToRotatedWorld((pt.x - cx) / miniScale, (pt.y - cy) / miniScale)
                            }
                        }
                    }
                    .pointerInput(worldExtent) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val pt = change.position
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val miniScale = (minOf(size.width, size.height) * 0.45f) / worldExtent
                            if (miniScale > 0f) {
                                onNavigateToRotatedWorld((pt.x - cx) / miniScale, (pt.y - cy) / miniScale)
                            }
                        }
                    }
            ) {
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val miniScale = (minOf(size.width, size.height) * 0.45f) / worldExtent

                // 1. Scaled concentric generation rings
                for (ring in layout.rings.asReversed()) {
                    val rMini = ring.outerRadius * miniScale
                    val fill = if (ring.generationNumber % 2 == 1) palette.ringOddFill else palette.ringEvenFill
                    drawCircle(color = fill, radius = rMini, center = center)
                    drawCircle(
                        color = palette.ringStroke.copy(alpha = 0.85f),
                        radius = rMini,
                        center = center,
                        style = Stroke(width = 0.7f)
                    )
                }

                // 2. Color-coded outer branch arcs
                val highlightedBranches = highlight?.highlightedPersonIds
                    ?.mapNotNull { layout.nodesById[it]?.branchId }
                    ?.toSet()
                    .orEmpty()

                for (arc in layout.branchArcs) {
                    val sweep = arc.endAngleDeg - arc.startAngleDeg
                    if (sweep <= 0.5f) continue
                    val alpha = if (highlight == null || arc.branchId in highlightedBranches) 0.95f else 0.22f
                    val rMini = arc.radius * miniScale
                    drawArc(
                        color = palette.branchColorFor(arc.colorIndex).copy(alpha = alpha),
                        startAngle = arc.startAngleDeg + rotationDeg,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - rMini, center.y - rMini),
                        size = Size(rMini * 2f, rMini * 2f),
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                    )
                }

                // 3. Member dots (highlighting active lineage or both branches)
                for (node in layout.nodes) {
                    val (rx, ry) = CircularTreeLayoutEngine.polarToCartesian(
                        node.radius,
                        node.angleDeg + rotationDeg
                    )
                    val pt = Offset(center.x + rx * miniScale, center.y + ry * miniScale)
                    val isFocus = highlight?.focusPersonId == node.person.id
                    val isInHighlight = highlight == null || node.person.id in highlight.highlightedPersonIds
                    val baseColor = when {
                        isFocus -> colorScheme.primary
                        Gender.fromRaw(node.person.gender) == Gender.FEMALE -> palette.femaleFill
                        else -> palette.maleFill
                    }
                    val dotAlpha = if (isInHighlight) 0.95f else 0.16f
                    val dotR = when {
                        isFocus -> 2.7f
                        highlight != null && isInHighlight -> 1.9f
                        else -> 1.35f
                    }
                    drawCircle(
                        color = baseColor.copy(alpha = dotAlpha),
                        radius = dotR,
                        center = pt
                    )
                }

                // 4. Cross-link heart indicators on minimap when highlighted
                for (cross in layout.crossLinks) {
                    val isHl = highlight == null || cross.unionId in highlight.highlightedCrossLinkIds
                    if (!isHl) continue
                    val aRad = (cross.angleADeg + rotationDeg) * (PI / 180.0)
                    val bRad = (cross.angleBDeg + rotationDeg) * (PI / 180.0)
                    val pA = Offset(
                        center.x + (cross.radiusA * cos(aRad)).toFloat() * miniScale,
                        center.y + (cross.radiusA * sin(aRad)).toFloat() * miniScale
                    )
                    val pB = Offset(
                        center.x + (cross.radiusB * cos(bRad)).toFloat() * miniScale,
                        center.y + (cross.radiusB * sin(bRad)).toFloat() * miniScale
                    )
                    drawLine(
                        color = palette.crossLinkColor.copy(alpha = if (highlight != null) 0.95f else 0.55f),
                        start = pA,
                        end = pB,
                        strokeWidth = if (highlight != null) 1.5f else 0.9f,
                        cap = StrokeCap.Round
                    )
                }

                // 5. Live Viewport Indicator Rectangle
                if (scale > 0.01f && viewportSize.width > 0 && viewportSize.height > 0) {
                    val leftWorld = (0f - offsetX) / scale
                    val topWorld = (0f - offsetY) / scale
                    val viewWWorld = viewportSize.width / scale
                    val viewHWorld = viewportSize.height / scale

                    val rectLeft = (center.x + leftWorld * miniScale).coerceIn(1f, size.width - 8f)
                    val rectTop = (center.y + topWorld * miniScale).coerceIn(1f, size.height - 8f)
                    val rectRight = (center.x + (leftWorld + viewWWorld) * miniScale).coerceIn(rectLeft + 8f, size.width - 1f)
                    val rectBottom = (center.y + (topWorld + viewHWorld) * miniScale).coerceIn(rectTop + 8f, size.height - 1f)

                    val rectSize = Size(rectRight - rectLeft, rectBottom - rectTop)
                    drawRoundRect(
                        color = colorScheme.primary.copy(alpha = 0.14f),
                        topLeft = Offset(rectLeft, rectTop),
                        size = rectSize,
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = colorScheme.primary.copy(alpha = 0.90f),
                        topLeft = Offset(rectLeft, rectTop),
                        size = rectSize,
                        cornerRadius = CornerRadius(4f, 4f),
                        style = Stroke(width = 1.6f)
                    )
                }
            }
        }
    }
}
