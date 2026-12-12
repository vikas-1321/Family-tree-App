package com.example.ui.tree

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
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
import com.example.domain.BranchToggleAnchor
import com.example.domain.BridgeArcLayout
import com.example.domain.CrossBranchPortalBadge
import com.example.domain.Gender
import com.example.domain.GenerationBand
import com.example.domain.KinshipResult
import com.example.domain.PersonNode
import com.example.domain.PersonNodePosition
import com.example.domain.PortalNodeLayout
import com.example.domain.TreeLayoutEngine
import com.example.domain.TreeLayoutResult
import com.example.domain.UnionBarLayout
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 8 Authentic Botanical Narasanna Family Branch colors so each lineage thread
 * has a distinct, high-contrast organic hue on the sunlit sage-ivory canvas.
 */
internal val FAMILY_THREAD_PALETTE: List<Color> = listOf(
    Color(0xFF1F5132), // Siddappa — Forest Canopy
    Color(0xFFA66321), // Anjarappa — Warm Ochre
    Color(0xFF2E5B6B), // Lakshmamma — Heritage Slate Teal
    Color(0xFF8F4229), // Ajjappa — Terracotta Clay
    Color(0xFF4C6B28), // Kenchappa — Olive Sprout
    Color(0xFF1B6B5A), // Narasappa — Deep River Teal
    Color(0xFF6B4E35), // Kenchamma — Cedar Bark
    Color(0xFF3D4F43)  // Krishnappa — Moss Pine
)

internal data class FamilyBranchVisualStyle(
    val color: Color,
    val busLaneIndex: Int
)

internal data class CanvasAvatarAssets(
    val maleIcon: ImageBitmap,
    val femaleIcon: ImageBitmap,
    val customPhotos: Map<String, ImageBitmap>,
    val maleBadgeFill: Color,
    val maleIconTint: Color,
    val maleRing: Color,
    val femaleBadgeFill: Color,
    val femaleIconTint: Color,
    val femaleRing: Color,
    val neutralFill: Color,
    val neutralTint: Color,
    val neutralRing: Color
)

internal fun findTappedBranchToggle(
    worldX: Float,
    worldY: Float,
    scale: Float,
    toggles: List<BranchToggleAnchor>,
    isDotMode: Boolean = false
): BranchToggleAnchor? {
    if (isDotMode) {
        val hitR = (20f / scale.coerceAtLeast(0.16f)).coerceIn(32f, 74f)
        return toggles
            .filter { it.isCollapsed }
            .minByOrNull { hypot(worldX - it.x, worldY - it.y) }
            ?.takeIf { hypot(worldX - it.x, worldY - it.y) <= hitR }
    }
    val invScale = 1f / scale.coerceAtLeast(0.45f)
    val extraPad = (14f * invScale).coerceIn(10f, 34f)
    return toggles.firstOrNull { toggle ->
        val halfW = (if (toggle.isCollapsed) 58f else 38f) + extraPad
        val halfH = 16f + extraPad * 0.7f
        worldX in (toggle.x - halfW)..(toggle.x + halfW) &&
            worldY in (toggle.y - halfH)..(toggle.y + halfH)
    }
}

internal fun findTappedCrossBranchBadge(
    worldX: Float,
    worldY: Float,
    scale: Float,
    badges: List<CrossBranchPortalBadge>,
    isDotMode: Boolean = false
): CrossBranchPortalBadge? {
    if (isDotMode) return null
    val invScale = 1f / scale.coerceAtLeast(0.45f)
    val extraPad = (12f * invScale).coerceIn(8f, 30f)
    return badges.firstOrNull { badge ->
        val halfW = (if (badge.isCompactUnionTag) 56f else 94f) + extraPad
        val halfH = (if (badge.isCompactUnionTag) 14f else 17f) + extraPad * 0.65f
        worldX in (badge.x - halfW)..(badge.x + halfW) &&
            worldY in (badge.y - halfH)..(badge.y + halfH)
    }
}

internal fun findTappedUnionHeart(
    worldX: Float,
    worldY: Float,
    scale: Float,
    unionBars: List<UnionBarLayout>,
    isDotMode: Boolean = false
): UnionBarLayout? {
    if (isDotMode) return null
    val hitRadius = (26f / scale.coerceAtLeast(0.45f)).coerceIn(20f, 44f)
    return unionBars
        .filter { it.endX > it.startX + 4f }
        .minByOrNull { hypot(worldX - it.centerX, worldY - it.y) }
        ?.takeIf { hypot(worldX - it.centerX, worldY - it.y) <= hitRadius }
}

internal fun findTappedInviteBadge(
    worldX: Float,
    worldY: Float,
    layout: TreeLayoutResult,
    mePersonId: String?,
    bubbleMode: Boolean
): PersonNode? {
    if (bubbleMode) return null
    val cardW = TreeLayoutEngine.NODE_CARD_WIDTH
    val cardH = TreeLayoutEngine.NODE_CARD_HEIGHT
    val pillW = 68f
    val pillH = 24f
    val pad = 10f
    return layout.nodes.values.firstOrNull { pos ->
        val p = pos.person
        if (p.id == mePersonId || p.deceased || p.isClaimed()) return@firstOrNull false
        val topLeftX = pos.x - cardW / 2f
        val topLeftY = pos.y - cardH / 2f
        val pillLeft = topLeftX + cardW - pillW - pad - 4f
        val pillRight = topLeftX + cardW - pad + 4f
        val pillTop = topLeftY + pad - 4f
        val pillBottom = topLeftY + pad + pillH + 6f
        worldX in pillLeft..pillRight && worldY in pillTop..pillBottom
    }?.person
}

internal fun findTappedPortalNode(
    worldX: Float,
    worldY: Float,
    portals: List<PortalNodeLayout>,
    bubbleMode: Boolean,
    scale: Float = 1f
): PortalNodeLayout? = if (bubbleMode) {
    val hitR = (26f / scale.coerceAtLeast(0.16f)).coerceIn(52f, 110f)
    portals.minByOrNull { hypot(worldX - it.x, worldY - it.y) }
        ?.takeIf { hypot(worldX - it.x, worldY - it.y) <= hitR }
} else {
    portals.firstOrNull { portal ->
        val halfW = TreeLayoutEngine.NODE_CARD_WIDTH * 0.54f
        val halfH = TreeLayoutEngine.NODE_CARD_HEIGHT * 0.58f
        worldX in (portal.x - halfW)..(portal.x + halfW) &&
            worldY in (portal.y - halfH)..(portal.y + halfH)
    }
}

internal fun findTappedPerson(
    worldX: Float,
    worldY: Float,
    layout: TreeLayoutResult,
    bubbleMode: Boolean,
    scale: Float = 1f
): PersonNodePosition? = if (bubbleMode) {
    val hitR = (28f / scale.coerceAtLeast(0.16f)).coerceIn(54f, 120f)
    layout.nodes.values
        .minByOrNull { hypot(worldX - it.x, worldY - it.y) }
        ?.takeIf { hypot(worldX - it.x, worldY - it.y) <= hitR }
} else {
    layout.nodes.values.firstOrNull { pos ->
        val halfW = TreeLayoutEngine.NODE_CARD_WIDTH * 0.54f
        val halfH = TreeLayoutEngine.NODE_CARD_HEIGHT * 0.56f
        worldX in (pos.x - halfW)..(pos.x + halfW) &&
            worldY in (pos.y - halfH)..(pos.y + halfH)
    }
}

internal fun DrawScope.drawCircularMemberAvatar(
    center: Offset,
    radius: Float,
    person: PersonNode,
    dimAlpha: Float,
    assets: CanvasAvatarAssets,
    ringWidth: Float,
    dashedRing: PathEffect? = null,
    deceasedRingColor: Color? = null
) {
    val gender = Gender.fromRaw(person.gender)
    val badgeFill: Color
    val iconTint: Color
    val ringColor: Color
    val defaultIcon: ImageBitmap

    when (gender) {
        Gender.MALE -> {
            badgeFill = assets.maleBadgeFill
            iconTint = assets.maleIconTint
            ringColor = assets.maleRing
            defaultIcon = assets.maleIcon
        }
        Gender.FEMALE -> {
            badgeFill = assets.femaleBadgeFill
            iconTint = assets.femaleIconTint
            ringColor = assets.femaleRing
            defaultIcon = assets.femaleIcon
        }
        Gender.OTHER -> {
            badgeFill = assets.neutralFill
            iconTint = assets.neutralTint
            ringColor = assets.neutralRing
            defaultIcon = assets.maleIcon
        }
    }

    drawCircle(
        color = badgeFill.copy(alpha = dimAlpha),
        radius = radius,
        center = center
    )

    val customPhoto = assets.customPhotos[person.id]
    val clipOval = Path().apply {
        addOval(
            Rect(
                left = center.x - radius,
                top = center.y - radius,
                right = center.x + radius,
                bottom = center.y + radius
            )
        )
    }

    clipPath(clipOval) {
        if (customPhoto != null) {
            val srcMin = min(customPhoto.width, customPhoto.height)
            val srcOffsetX = (customPhoto.width - srcMin) / 2
            val srcOffsetY = (customPhoto.height - srcMin) / 2
            val dstSizePx = max(1, (radius * 2f).roundToInt())
            drawImage(
                image = customPhoto,
                srcOffset = IntOffset(srcOffsetX, srcOffsetY),
                srcSize = IntSize(srcMin, srcMin),
                dstOffset = IntOffset(
                    (center.x - radius).roundToInt(),
                    (center.y - radius).roundToInt()
                ),
                dstSize = IntSize(dstSizePx, dstSizePx),
                alpha = dimAlpha
            )
        } else {
            val iconR = radius * 0.78f
            val dstSizePx = max(1, (iconR * 2f).roundToInt())
            drawImage(
                image = defaultIcon,
                dstOffset = IntOffset(
                    (center.x - iconR).roundToInt(),
                    (center.y - iconR).roundToInt()
                ),
                dstSize = IntSize(dstSizePx, dstSizePx),
                alpha = dimAlpha,
                colorFilter = ColorFilter.tint(iconTint)
            )
        }
    }

    drawCircle(
        color = ringColor.copy(alpha = 0.88f * dimAlpha),
        radius = radius,
        center = center,
        style = Stroke(width = ringWidth, pathEffect = dashedRing)
    )

    if (person.deceased && deceasedRingColor != null) {
        drawCircle(
            color = deceasedRingColor.copy(alpha = 0.72f * dimAlpha),
            radius = radius + ringWidth * 1.35f,
            center = center,
            style = Stroke(width = (ringWidth * 0.72f).coerceAtLeast(1.2f))
        )
    }
}

internal fun DrawScope.drawHeritageDotGrid(
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    gridColor: Color
) {
    val spacing = (56f * scale).coerceAtLeast(24f)
    val startX = ((offsetX % spacing) + spacing) % spacing
    val startY = ((offsetY % spacing) + spacing) % spacing
    var x = startX
    while (x < size.width) {
        var y = startY
        while (y < size.height) {
            drawCircle(
                color = gridColor.copy(alpha = 0.65f),
                radius = (1.8f * scale).coerceIn(1.0f, 2.6f),
                center = Offset(x, y)
            )
            y += spacing
        }
        x += spacing
    }
}

internal fun DrawScope.drawGenerationEraBands(
    bands: List<GenerationBand>,
    scale: Float,
    offsetY: Float,
    bandTint: Color,
    dividerColor: Color
) {
    val bandHalfH = (TreeLayoutEngine.GENERATION_SPACING * 0.46f) * scale
    bands.forEachIndexed { idx, band ->
        val cy = band.centerY * scale + offsetY
        val top = cy - bandHalfH
        val bottom = cy + bandHalfH
        if (bottom < 0f || top > size.height) return@forEachIndexed

        if (idx % 2 == 1) {
            drawRect(
                color = bandTint.copy(alpha = 0.14f),
                topLeft = Offset(0f, top),
                size = Size(size.width, bandHalfH * 2f)
            )
        }
        drawLine(
            color = dividerColor.copy(alpha = 0.22f),
            start = Offset(0f, top),
            end = Offset(size.width, top),
            strokeWidth = 1.0f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
        )
    }
}


private fun DrawScope.drawHeartShape(
    center: Offset,
    radius: Float,
    color: Color
) {
    val path = Path().apply {
        val topDipY = center.y - radius * 0.22f
        val bottomTipY = center.y + radius * 0.88f
        moveTo(center.x, bottomTipY)
        cubicTo(
            center.x - radius * 1.15f, center.y + radius * 0.18f,
            center.x - radius * 0.95f, center.y - radius * 0.95f,
            center.x, topDipY
        )
        cubicTo(
            center.x + radius * 0.95f, center.y - radius * 0.95f,
            center.x + radius * 1.15f, center.y + radius * 0.18f,
            center.x, bottomTipY
        )
        close()
    }
    drawPath(path = path, color = color)
}

internal fun DrawScope.drawUnionAndNestedBranches(
    bar: UnionBarLayout,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    isBubbleMode: Boolean,
    dimAlpha: Float,
    activePathIds: Set<String>,
    unionBarColor: Color,
    connectorColor: Color,
    activeHighlightColor: Color,
    surfaceColor: Color,
    busLaneIndex: Int = 0
) {
    val sStart = Offset(bar.startX * scale + offsetX, bar.y * scale + offsetY)
    val sEnd = Offset(bar.endX * scale + offsetX, bar.y * scale + offsetY)
    val sMid = Offset(bar.centerX * scale + offsetX, bar.y * scale + offsetY)

    val unionOnActivePath = (bar.union.partnerAId in activePathIds && bar.union.partnerBId in activePathIds) ||
        ((bar.union.partnerAId in activePathIds || bar.union.partnerBId in activePathIds) &&
            bar.childPersonIds.any { it in activePathIds })

    val hasCouple = bar.endX > bar.startX + 4f
    val heartBadgeR = if (hasCouple && !isBubbleMode) {
        (18f * scale).coerceIn(11f, 24f)
    } else 0f

    if (!bar.isCollapsed && bar.childCenters.isNotEmpty()) {
        val childHalfHWorld = if (isBubbleMode) 18f else TreeLayoutEngine.NODE_CARD_HEIGHT / 2f
        val stemStartY = if (isBubbleMode) sMid.y else sMid.y + heartBadgeR * 0.85f
        val childScreenPoints = bar.childCenters.map { (cx, cy) ->
            Offset(cx * scale + offsetX, (cy - childHalfHWorld) * scale + offsetY)
        }
        val minChildTopY = childScreenPoints.minOf { it.y }

        // Stagger each sibling family's horizontal rail across 4 distinct vertical lanes so
        // adjacent families never collide visually in the generous generation gap.
        val preferredBusY = (bar.y + TreeLayoutEngine.GENERATION_SPACING * 0.50f + (busLaneIndex % 4) * 22f) * scale + offsetY
        val minBusY = stemStartY + (24f * scale).coerceAtLeast(10f)
        val maxBusY = (minChildTopY - (24f * scale).coerceAtLeast(10f)).coerceAtLeast(minBusY)
        val busY = preferredBusY.coerceIn(minBusY, maxBusY)

        val baseColor = connectorColor.copy(alpha = dimAlpha)
        val cornerR = (13f * scale).coerceIn(4f, 18f)
        val coreStroke = Stroke(
            width = (2.6f * scale).coerceIn(1.5f, 4.2f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val glowStroke = Stroke(
            width = (6.0f * scale).coerceIn(3.2f, 8.8f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        val busPath = Path()
        if (childScreenPoints.size == 1 && abs(childScreenPoints[0].x - sMid.x) < 3f * scale) {
            busPath.moveTo(sMid.x, stemStartY)
            busPath.lineTo(childScreenPoints[0].x, childScreenPoints[0].y)
        } else {
            val railMinX = min(sMid.x, childScreenPoints.minOf { it.x })
            val railMaxX = max(sMid.x, childScreenPoints.maxOf { it.x })

            // Single clean vertical parent trunk dropping from the couple/parent to the family rail
            busPath.moveTo(sMid.x, stemStartY)
            busPath.lineTo(sMid.x, busY)

            // Shared horizontal sibling bus rail (trimmed cleanly for rounded outer elbows)
            val leftHasChild = childScreenPoints.any { abs(it.x - railMinX) < 1.5f && it.x < sMid.x - 2f }
            val rightHasChild = childScreenPoints.any { abs(it.x - railMaxX) < 1.5f && it.x > sMid.x + 2f }
            val leftTrim = if (leftHasChild) min(cornerR, (railMaxX - railMinX) * 0.35f) else 0f
            val rightTrim = if (rightHasChild) min(cornerR, (railMaxX - railMinX) * 0.35f) else 0f
            if (railMaxX - railMinX > 2f) {
                busPath.moveTo(railMinX + leftTrim, busY)
                busPath.lineTo(railMaxX - rightTrim, busY)
            }

            // Clean vertical drops into each child card with rounded elbows on outer turns
            for (childPt in childScreenPoints) {
                val dx = childPt.x - sMid.x
                val dropH = (childPt.y - busY).coerceAtLeast(1f)
                val isOuterLeft = leftHasChild && abs(childPt.x - railMinX) < 1.5f
                val isOuterRight = rightHasChild && abs(childPt.x - railMaxX) < 1.5f
                if (isOuterLeft && leftTrim > 1f) {
                    val r = min(leftTrim, dropH * 0.45f)
                    busPath.moveTo(childPt.x + r, busY)
                    busPath.quadraticTo(childPt.x, busY, childPt.x, busY + r)
                    busPath.lineTo(childPt.x, childPt.y)
                } else if (isOuterRight && rightTrim > 1f) {
                    val r = min(rightTrim, dropH * 0.45f)
                    busPath.moveTo(childPt.x - r, busY)
                    busPath.quadraticTo(childPt.x, busY, childPt.x, busY + r)
                    busPath.lineTo(childPt.x, childPt.y)
                } else if (abs(dx) < 2f && childScreenPoints.size == 1) {
                    busPath.moveTo(childPt.x, busY)
                    busPath.lineTo(childPt.x, childPt.y)
                } else {
                    busPath.moveTo(childPt.x, busY)
                    busPath.lineTo(childPt.x, childPt.y)
                }
            }
        }

        // Draw single unified family bus with restrained soft glow + crisp architectural core
        drawPath(
            path = busPath,
            color = baseColor.copy(alpha = 0.14f * dimAlpha),
            style = glowStroke
        )
        drawPath(
            path = busPath,
            color = baseColor.copy(alpha = 0.90f * dimAlpha),
            style = coreStroke
        )

        // Subtle family junction dot where the parent trunk meets the sibling rail
        if (childScreenPoints.size > 1 || abs(childScreenPoints[0].x - sMid.x) >= 3f * scale) {
            drawCircle(
                color = baseColor,
                radius = (3.4f * scale).coerceIn(1.8f, 4.8f),
                center = Offset(sMid.x, busY)
            )
        }

        // Overlay active kinship path edges cleanly on top without double-drawing inactive siblings
        childScreenPoints.forEachIndexed { idx, childPt ->
            val childId = bar.childPersonIds.getOrNull(idx)
            val edgeActive = childId != null && childId in activePathIds &&
                (bar.union.partnerAId in activePathIds || bar.union.partnerBId in activePathIds)

            if (edgeActive) {
                val activeColor = activeHighlightColor.copy(alpha = dimAlpha)
                val activePath = Path().apply {
                    moveTo(sMid.x, stemStartY)
                    if (abs(childPt.x - sMid.x) < 2.5f) {
                        lineTo(childPt.x, childPt.y)
                    } else {
                        val dir = if (childPt.x > sMid.x) 1f else -1f
                        val r = min(cornerR, min(abs(childPt.x - sMid.x) * 0.45f, (childPt.y - busY).coerceAtLeast(1f) * 0.45f))
                        lineTo(sMid.x, busY)
                        lineTo(childPt.x - dir * r, busY)
                        quadraticTo(childPt.x, busY, childPt.x, busY + r)
                        lineTo(childPt.x, childPt.y)
                    }
                }
                drawPath(
                    path = activePath,
                    color = activeColor.copy(alpha = 0.28f * dimAlpha),
                    style = Stroke(
                        width = (8.5f * scale).coerceIn(4.5f, 11f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawPath(
                    path = activePath,
                    color = activeColor,
                    style = Stroke(
                        width = (3.6f * scale).coerceIn(2.0f, 5.0f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            val dotColor = (if (edgeActive) activeHighlightColor else connectorColor).copy(alpha = dimAlpha)
            drawCircle(
                color = dotColor.copy(alpha = 0.24f * dimAlpha),
                radius = (6.0f * scale).coerceIn(3.0f, 7.8f),
                center = childPt
            )
            drawCircle(
                color = dotColor,
                radius = (3.3f * scale).coerceIn(1.8f, 4.6f),
                center = childPt
            )
        }
    }

    if (hasCouple) {
        val barColor = (if (unionOnActivePath) activeHighlightColor else unionBarColor).copy(alpha = dimAlpha)
        val heartAccent = (if (unionOnActivePath) activeHighlightColor else Color(0xFF8F4229)).copy(alpha = dimAlpha)
        if (isBubbleMode) {
            // Minimalist hairline couple link + small center bead in zoomed-out dot mode
            drawLine(
                color = barColor,
                start = sStart,
                end = sEnd,
                strokeWidth = ((if (unionOnActivePath) 3.0f else 2.0f) * scale).coerceIn(1.2f, 3.0f),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = heartAccent,
                radius = (4.6f * scale).coerceIn(2.2f, 4.6f),
                center = sMid
            )
            return
        }
        drawLine(
            color = barColor.copy(alpha = 0.16f * dimAlpha),
            start = sStart,
            end = sEnd,
            strokeWidth = (6.4f * scale).coerceIn(3.2f, 8.8f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = barColor,
            start = sStart,
            end = sEnd,
            strokeWidth = ((if (unionOnActivePath) 3.8f else 2.6f) * scale).coerceIn(1.6f, 4.8f),
            cap = StrokeCap.Round
        )

        drawCircle(
            color = barColor.copy(alpha = 0.14f * dimAlpha),
            radius = heartBadgeR + (3.6f * scale).coerceIn(1.8f, 4.8f),
            center = sMid
        )
        drawCircle(
            color = surfaceColor.copy(alpha = dimAlpha),
            radius = heartBadgeR,
            center = sMid
        )
        drawCircle(
            color = barColor,
            radius = heartBadgeR,
            center = sMid,
            style = Stroke(width = (1.8f * scale).coerceIn(1.3f, 2.6f))
        )
        drawHeartShape(
            center = sMid,
            radius = heartBadgeR * 0.46f,
            color = heartAccent
        )

        // Subtle "1st" / "2nd" marriage order pill above the heart for side-by-side remarriages
        if (bar.marriageOrder > 0 && scale >= 0.48f) {
            val orderLabel = when (bar.marriageOrder) {
                1 -> "1st"
                2 -> "2nd"
                3 -> "3rd"
                else -> "${bar.marriageOrder}th"
            }
            val tagW = 30f * scale
            val tagH = 16f * scale
            val tagLeft = sMid.x - tagW / 2f
            val tagTop = sMid.y - heartBadgeR - tagH - 4f * scale
            val tagCorner = CornerRadius(tagH / 2f, tagH / 2f)
            drawRoundRect(
                color = surfaceColor.copy(alpha = 0.96f * dimAlpha),
                topLeft = Offset(tagLeft, tagTop),
                size = Size(tagW, tagH),
                cornerRadius = tagCorner
            )
            drawRoundRect(
                color = barColor.copy(alpha = 0.65f * dimAlpha),
                topLeft = Offset(tagLeft, tagTop),
                size = Size(tagW, tagH),
                cornerRadius = tagCorner,
                style = Stroke(width = (1.1f * scale).coerceIn(0.8f, 1.8f))
            )
            drawIntoCanvas { canvas ->
                val orderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = barColor.copy(alpha = dimAlpha).toArgb()
                    textAlign = Paint.Align.CENTER
                    textSize = (9.5f * scale).coerceIn(7.5f, 12f)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                canvas.nativeCanvas.drawText(
                    orderLabel,
                    sMid.x,
                    tagTop + tagH * 0.72f,
                    orderPaint
                )
            }
        }
    }
}

internal fun DrawScope.drawAnimatedBridgeArc(
    arc: BridgeArcLayout,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    revealProgress: Float,
    dashPhase: Float,
    accentColor: Color,
    glowColor: Color
) {
    if (revealProgress <= 0.01f) return
    val p0 = Offset(arc.startX * scale + offsetX, arc.startY * scale + offsetY)
    val p3 = Offset(arc.endX * scale + offsetX, arc.endY * scale + offsetY)

    val dx = p3.x - p0.x
    val dy = p3.y - p0.y
    val bowX = (if (dx >= 0f) 1f else -1f) * max(110f * scale, kotlin.math.abs(dx) * 0.32f)
    val p1 = Offset(p0.x + bowX, p0.y + dy * 0.12f)
    val p2 = Offset(p3.x + bowX * 0.65f, p3.y - dy * 0.12f)

    val steps = 36
    val maxStep = max(2, (steps * revealProgress.coerceIn(0f, 1f)).toInt())
    val path = Path()
    for (i in 0..maxStep) {
        val t = (i.toFloat() / steps.toFloat()).coerceAtMost(revealProgress)
        val u = 1f - t
        val x = u * u * u * p0.x + 3f * u * u * t * p1.x + 3f * u * t * t * p2.x + t * t * t * p3.x
        val y = u * u * u * p0.y + 3f * u * u * t * p1.y + 3f * u * t * t * p2.y + t * t * t * p3.y
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }

    drawPath(
        path = path,
        color = glowColor.copy(alpha = 0.28f * revealProgress),
        style = Stroke(
            width = (10f * scale).coerceIn(5f, 14f),
            cap = StrokeCap.Round
        )
    )

    drawPath(
        path = path,
        color = accentColor.copy(alpha = 0.95f * revealProgress),
        style = Stroke(
            width = (3.4f * scale).coerceIn(2f, 5.2f),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(12f * scale, 8f * scale),
                phase = -dashPhase * 40f
            )
        )
    )

    val beaconR = (7.5f * scale).coerceIn(4f, 10f)
    drawCircle(color = accentColor.copy(alpha = revealProgress), radius = beaconR, center = p0)
    if (revealProgress >= 0.92f) {
        drawCircle(color = accentColor.copy(alpha = revealProgress), radius = beaconR, center = p3)
    }
}

internal fun DrawScope.drawPulseHighlightRing(
    center: Offset,
    scale: Float,
    pulseProgress: Float,
    isBubbleMode: Boolean,
    accentColor: Color
) {
    if (pulseProgress <= 0f || pulseProgress >= 1f) return
    val alpha = (1f - pulseProgress) * 0.85f
    val expand = pulseProgress * 34f * scale

    if (isBubbleMode) {
        val baseR = (26f * scale).coerceIn(5.5f, 13f)
        drawCircle(
            color = accentColor.copy(alpha = alpha),
            radius = baseR + expand,
            center = center,
            style = Stroke(width = (3.5f * scale).coerceIn(1.6f, 4.5f))
        )
    } else {
        val w = TreeLayoutEngine.NODE_CARD_WIDTH * scale + expand * 2f
        val h = TreeLayoutEngine.NODE_CARD_HEIGHT * scale + expand * 2f
        val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
        drawRoundRect(
            color = accentColor.copy(alpha = alpha),
            topLeft = topLeft,
            size = Size(w, h),
            cornerRadius = CornerRadius(22f * scale, 22f * scale),
            style = Stroke(width = (4f * scale).coerceIn(2f, 6f))
        )
    }
}

internal fun DrawScope.drawPortalNode(
    portal: PortalNodeLayout,
    center: Offset,
    scale: Float,
    isBubbleMode: Boolean,
    isHighlighted: Boolean,
    dimAlpha: Float,
    kinship: KinshipResult?,
    avatarAssets: CanvasAvatarAssets,
    surfaceColor: Color,
    accentColor: Color,
    textColor: Color,
    mutedColor: Color
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(7f * scale, 5f * scale), 0f)
    if (isBubbleMode) {
        // Minimalist ringed portal dot with zero text when zoomed out
        val dotR = (24f * scale).coerceIn(4.5f, 11.5f)
        drawCircle(
            color = surfaceColor.copy(alpha = dimAlpha),
            radius = dotR + 1.8f,
            center = center
        )
        drawCircle(
            color = accentColor.copy(alpha = (if (isHighlighted) 0.95f else 0.72f) * dimAlpha),
            radius = dotR,
            center = center,
            style = Stroke(
                width = (2.2f * scale).coerceIn(1.4f, 2.8f),
                pathEffect = dash
            )
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.55f * dimAlpha),
            radius = dotR * 0.46f,
            center = center
        )
        return
    }

    val cardW = TreeLayoutEngine.NODE_CARD_WIDTH * scale
    val cardH = TreeLayoutEngine.NODE_CARD_HEIGHT * scale
    val topLeft = Offset(center.x - cardW / 2f, center.y - cardH / 2f)
    val corner = CornerRadius(18f * scale, 18f * scale)
    val cardDash = PathEffect.dashPathEffect(floatArrayOf(9f * scale, 6f * scale), 0f)

    drawRoundRect(
        color = surfaceColor.copy(alpha = 0.94f * dimAlpha),
        topLeft = topLeft,
        size = Size(cardW, cardH),
        cornerRadius = corner
    )
    drawRoundRect(
        color = accentColor.copy(alpha = (if (isHighlighted) 0.12f else 0.05f) * dimAlpha),
        topLeft = topLeft,
        size = Size(cardW, cardH),
        cornerRadius = corner
    )
    drawRoundRect(
        color = accentColor.copy(alpha = (if (isHighlighted) 1.0f else 0.78f) * dimAlpha),
        topLeft = topLeft,
        size = Size(cardW, cardH),
        cornerRadius = corner,
        style = Stroke(width = ((if (isHighlighted) 3.0f else 2.0f) * scale).coerceIn(1.5f, 4.0f), pathEffect = cardDash)
    )

    val badgeW = 144f * scale
    val badgeH = 21f * scale
    val badgeLeft = topLeft.x + cardW - badgeW - 10f * scale
    val badgeTop = topLeft.y + 10f * scale
    drawRoundRect(
        color = accentColor.copy(alpha = 0.16f * dimAlpha),
        topLeft = Offset(badgeLeft, badgeTop),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(10.5f * scale, 10.5f * scale)
    )

    val avatarR = 24f * scale
    val avatarCenter = Offset(topLeft.x + 39f * scale, center.y + 4f * scale)
    drawCircularMemberAvatar(
        center = avatarCenter,
        radius = avatarR,
        person = portal.person,
        dimAlpha = dimAlpha,
        assets = avatarAssets,
        ringWidth = (2.0f * scale).coerceIn(1.3f, 3.0f),
        dashedRing = dash
    )

    drawIntoCanvas { canvas ->
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor.copy(alpha = dimAlpha).toArgb()
            textAlign = Paint.Align.CENTER
            textSize = 9.5f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.nativeCanvas.drawText(
            "🔗 ${portal.badgeLabel}",
            badgeLeft + badgeW / 2f,
            badgeTop + 14f * scale,
            badgePaint
        )

        val textX = topLeft.x + 74f * scale
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor.copy(alpha = dimAlpha).toArgb()
            textSize = 14.5f * scale
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val clippedName = if (portal.person.fullName.length > 16) portal.person.fullName.take(15) + "…" else portal.person.fullName
        canvas.nativeCanvas.drawText(clippedName, textX, topLeft.y + 55f * scale, namePaint)

        val kinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor.copy(alpha = dimAlpha).toArgb()
            textSize = 11.6f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val kinLabel = kinship?.formattedTerm?.take(22) ?: "Linked Relative"
        canvas.nativeCanvas.drawText(kinLabel, textX, topLeft.y + 76f * scale, kinPaint)

        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor.copy(alpha = dimAlpha).toArgb()
            textSize = 10.2f * scale
        }
        canvas.nativeCanvas.drawText("Tap to jump to Gen ${portal.primaryGenerationNumber} ↗", textX, topLeft.y + 96f * scale, hintPaint)
    }
}

internal fun DrawScope.drawBranchToggleBadge(
    toggle: BranchToggleAnchor,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    dimAlpha: Float,
    primaryColor: Color,
    secondaryColor: Color,
    surfaceColor: Color,
    isDotMode: Boolean = false
) {
    val cx = toggle.x * scale + offsetX
    val cy = toggle.y * scale + offsetY
    if (cx < -110f || cx > size.width + 110f || cy < -60f || cy > size.height + 60f) return

    if (isDotMode) {
        // Hide expanded "Hide ▴" pills in dot mode; show a compact "+" expand dot for collapsed branches
        if (!toggle.isCollapsed) return
        val r = (18f * scale).coerceIn(5.0f, 9.5f)
        drawCircle(
            color = surfaceColor.copy(alpha = 0.96f * dimAlpha),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = primaryColor.copy(alpha = 0.25f * dimAlpha),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = primaryColor.copy(alpha = 0.90f * dimAlpha),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 1.4f)
        )
        val arm = r * 0.48f
        drawLine(
            color = primaryColor.copy(alpha = dimAlpha),
            start = Offset(cx - arm, cy),
            end = Offset(cx + arm, cy),
            strokeWidth = 1.5f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = primaryColor.copy(alpha = dimAlpha),
            start = Offset(cx, cy - arm),
            end = Offset(cx, cy + arm),
            strokeWidth = 1.5f,
            cap = StrokeCap.Round
        )
        return
    }

    val count = if (toggle.directChildCount > 0) toggle.directChildCount else toggle.hiddenDescendantCount
    val label = if (toggle.isCollapsed) {
        if (count == 1) "1 child ▾" else "$count children ▾"
    } else {
        "Hide ▴"
    }

    val effectiveScale = scale.coerceAtLeast(0.58f)
    val pillW = (if (toggle.isCollapsed) 104f else 62f) * effectiveScale
    val pillH = (if (toggle.isCollapsed) 28f else 23f) * effectiveScale
    val topLeft = Offset(cx - pillW / 2f, cy - pillH / 2f)
    val corner = CornerRadius(pillH / 2f, pillH / 2f)

    // Short emerald stem linking the marriage heart down to the expand/collapse pill
    if (toggle.isCollapsed) {
        drawLine(
            color = primaryColor.copy(alpha = 0.55f * dimAlpha),
            start = Offset(cx, cy - pillH * 0.5f - 10f * effectiveScale),
            end = Offset(cx, cy - pillH * 0.5f),
            strokeWidth = (2.0f * effectiveScale).coerceIn(1.2f, 3.0f),
            cap = StrokeCap.Round
        )
    }

    drawRoundRect(
        color = Color.Black.copy(alpha = 0.28f * dimAlpha),
        topLeft = topLeft + Offset(0f, 2.5f * effectiveScale),
        size = Size(pillW, pillH),
        cornerRadius = corner
    )
    drawRoundRect(
        color = surfaceColor.copy(alpha = 0.96f * dimAlpha),
        topLeft = topLeft,
        size = Size(pillW, pillH),
        cornerRadius = corner
    )
    if (toggle.isCollapsed) {
        drawRoundRect(
            color = primaryColor.copy(alpha = 0.20f * dimAlpha),
            topLeft = topLeft,
            size = Size(pillW, pillH),
            cornerRadius = corner
        )
    }
    drawRoundRect(
        color = (if (toggle.isCollapsed) primaryColor else primaryColor.copy(alpha = 0.45f)).copy(alpha = dimAlpha),
        topLeft = topLeft,
        size = Size(pillW, pillH),
        cornerRadius = corner,
        style = Stroke(width = (1.5f * effectiveScale).coerceIn(1.1f, 2.4f))
    )

    val textColor = if (toggle.isCollapsed) secondaryColor.copy(alpha = dimAlpha)
    else primaryColor.copy(alpha = 0.85f * dimAlpha)

    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor.toArgb()
            textAlign = Paint.Align.CENTER
            textSize = (if (toggle.isCollapsed) 12.0f else 10.6f) * effectiveScale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.nativeCanvas.drawText(label, cx, cy + paint.textSize * 0.35f, paint)
    }
}

internal fun DrawScope.drawCrossBranchPortalBadge(
    badge: CrossBranchPortalBadge,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    dimAlpha: Float,
    surfaceColor: Color,
    isDotMode: Boolean = false
) {
    if (isDotMode) return
    val cx = badge.x * scale + offsetX
    val cy = badge.y * scale + offsetY
    if (cx < -140f || cx > size.width + 140f || cy < -60f || cy > size.height + 60f) return

    val effectiveScale = scale.coerceAtLeast(0.58f)
    val accentViolet = Color(0xFF815432)     // Warm Cedar Bark border
    val labelTextColor = Color(0xFF4B2709)   // Rich Cedar Ink
    val deepVioletTint = Color(0xFFFFDCC5)   // Soft Cedar Container

    val shortSpouse = badge.spouseName.substringBefore(" ").take(12)
    val label = if (badge.isCompactUnionTag) {
        "⇄ Cross-Branch ↗"
    } else if (badge.childCount > 0) {
        val kidWord = if (badge.childCount == 1) "1 child" else "${badge.childCount} kids"
        "⇄ $shortSpouse · $kidWord ↗"
    } else {
        "⇄ Married $shortSpouse ↗"
    }

    val pillW = (if (badge.isCompactUnionTag) 114f else 174f) * effectiveScale
    val pillH = (if (badge.isCompactUnionTag) 22f else 28f) * effectiveScale
    val topLeft = Offset(cx - pillW / 2f, cy - pillH / 2f)
    val corner = CornerRadius(pillH / 2f, pillH / 2f)

    if (!badge.isCompactUnionTag) {
        drawLine(
            color = accentViolet.copy(alpha = 0.65f * dimAlpha),
            start = Offset(cx, cy - pillH * 0.5f - 8f * effectiveScale),
            end = Offset(cx, cy - pillH * 0.5f),
            strokeWidth = (2.0f * effectiveScale).coerceIn(1.2f, 2.8f),
            cap = StrokeCap.Round
        )
    }

    drawRoundRect(
        color = Color(0xFF023A1D).copy(alpha = 0.10f * dimAlpha),
        topLeft = topLeft + Offset(0f, 2.2f * effectiveScale),
        size = Size(pillW, pillH),
        cornerRadius = corner
    )
    drawRoundRect(
        color = surfaceColor.copy(alpha = 0.96f * dimAlpha),
        topLeft = topLeft,
        size = Size(pillW, pillH),
        cornerRadius = corner
    )
    drawRoundRect(
        color = deepVioletTint.copy(alpha = 0.85f * dimAlpha),
        topLeft = topLeft,
        size = Size(pillW, pillH),
        cornerRadius = corner
    )
    drawRoundRect(
        color = accentViolet.copy(alpha = 0.88f * dimAlpha),
        topLeft = topLeft,
        size = Size(pillW, pillH),
        cornerRadius = corner,
        style = Stroke(width = (1.5f * effectiveScale).coerceIn(1.1f, 2.3f))
    )

    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelTextColor.copy(alpha = dimAlpha).toArgb()
            textAlign = Paint.Align.CENTER
            textSize = (if (badge.isCompactUnionTag) 10.2f else 11.4f) * effectiveScale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.nativeCanvas.drawText(label, cx, cy + paint.textSize * 0.35f, paint)
    }
}

internal fun DrawScope.drawAvatarBubbleNode(
    center: Offset,
    scale: Float,
    person: PersonNode,
    kinship: KinshipResult?,
    isSelected: Boolean,
    isMe: Boolean,
    onActivePath: Boolean,
    dimAlpha: Float,
    avatarAssets: CanvasAvatarAssets,
    surfaceColor: Color,
    textColor: Color,
    genderBorderColor: Color,
    accentColor: Color,
    selectedRing: Color
) {
    // Clean zoomed-out constellation dot representation (no name text to prevent clutter)
    val baseR = (26f * scale).coerceIn(4.8f, 12.5f)
    val dotR = if (isSelected || isMe) baseR + 1.8f else baseR

    if (isSelected || isMe || onActivePath) {
        val haloColor = if (isSelected || onActivePath) selectedRing else genderBorderColor
        drawCircle(
            color = haloColor.copy(alpha = 0.28f * dimAlpha),
            radius = dotR + (5.5f * scale).coerceIn(3.0f, 6.5f),
            center = center
        )
        drawCircle(
            color = haloColor.copy(alpha = 0.92f * dimAlpha),
            radius = dotR + (2.6f * scale).coerceIn(1.8f, 3.4f),
            center = center,
            style = Stroke(width = 1.6f)
        )
    }

    // Crisp dark cutout rim so nearby branch lines stay cleanly separated from the dot
    drawCircle(
        color = surfaceColor.copy(alpha = dimAlpha),
        radius = dotR + 1.8f,
        center = center
    )

    // Gender-tinted core dot
    drawCircle(
        color = genderBorderColor.copy(alpha = (if (person.deceased) 0.72f else 0.96f) * dimAlpha),
        radius = dotR,
        center = center
    )

    // Subtle bright center pinpoint for "Me" or selected person
    if (isMe || isSelected) {
        drawCircle(
            color = Color.White.copy(alpha = 0.92f * dimAlpha),
            radius = (dotR * 0.36f).coerceAtLeast(1.8f),
            center = center
        )
    }
}

internal fun DrawScope.drawFullPersonCardNode(
    center: Offset,
    scale: Float,
    person: PersonNode,
    kinship: KinshipResult?,
    isSelected: Boolean,
    isMe: Boolean,
    onActivePath: Boolean,
    dimAlpha: Float,
    avatarAssets: CanvasAvatarAssets,
    surfaceColor: Color,
    borderColor: Color,
    primaryColor: Color,
    textColor: Color,
    mutedColor: Color,
    claimedColor: Color,
    unclaimedColor: Color,
    deceasedColor: Color
) {
    val cardW = TreeLayoutEngine.NODE_CARD_WIDTH * scale
    val cardH = TreeLayoutEngine.NODE_CARD_HEIGHT * scale
    val topLeft = Offset(center.x - cardW / 2f, center.y - cardH / 2f)
    val corner = CornerRadius(18f * scale, 18f * scale)

    val isInviteBadge = !isMe && !person.deceased && !person.isClaimed()
    val statusColor = when {
        isMe -> primaryColor
        person.deceased -> deceasedColor
        person.isClaimed() -> claimedColor
        else -> unclaimedColor
    }
    val statusText = when {
        isMe -> "YOU"
        person.deceased -> "ANCESTOR"
        person.isClaimed() -> "CLAIMED"
        else -> "INVITE"
    }

    drawRoundRect(
        color = Color(0xFF023A1D).copy(alpha = (if (isSelected) 0.14f else 0.08f) * dimAlpha),
        topLeft = topLeft + Offset(0f, (if (isSelected) 6f else 3.5f) * scale),
        size = Size(cardW, cardH),
        cornerRadius = corner
    )

    drawRoundRect(
        color = surfaceColor.copy(alpha = dimAlpha),
        topLeft = topLeft,
        size = Size(cardW, cardH),
        cornerRadius = corner
    )

    if (isSelected || onActivePath) {
        val haloPad = 4.5f * scale
        drawRoundRect(
            color = borderColor.copy(alpha = 0.24f * dimAlpha),
            topLeft = Offset(topLeft.x - haloPad, topLeft.y - haloPad),
            size = Size(cardW + haloPad * 2f, cardH + haloPad * 2f),
            cornerRadius = CornerRadius(22f * scale, 22f * scale),
            style = Stroke(width = (4.0f * scale).coerceIn(2.2f, 6.0f))
        )
    }

    drawRoundRect(
        color = borderColor.copy(alpha = (if (isSelected || isMe || onActivePath) 1f else 0.78f) * dimAlpha),
        topLeft = topLeft,
        size = Size(cardW, cardH),
        cornerRadius = corner,
        style = Stroke(width = ((if (isSelected || isMe || onActivePath) 2.6f else 1.5f) * scale).coerceIn(1.2f, 3.6f))
    )

    val avatarR = 26f * scale
    val avatarCenter = Offset(topLeft.x + 40f * scale, center.y)
    drawCircularMemberAvatar(
        center = avatarCenter,
        radius = avatarR,
        person = person,
        dimAlpha = dimAlpha,
        assets = avatarAssets,
        ringWidth = (2.0f * scale).coerceIn(1.4f, 3.0f),
        deceasedRingColor = if (person.deceased) deceasedColor else null
    )

    val pillW = (if (isMe) 48f else 64f) * scale
    val pillH = 21f * scale
    val pillLeft = topLeft.x + cardW - pillW - 10f * scale
    val pillTop = topLeft.y + 10f * scale
    val pillCorner = CornerRadius(pillH / 2f, pillH / 2f)

    if (isInviteBadge) {
        drawRoundRect(
            color = Color(0xFFF1F4EF).copy(alpha = dimAlpha),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = pillCorner
        )
        drawRoundRect(
            color = Color(0xFFC1C9BF).copy(alpha = dimAlpha),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = pillCorner,
            style = Stroke(width = (1.1f * scale).coerceIn(0.8f, 1.8f))
        )
    } else if (isMe) {
        drawRoundRect(
            color = Color(0xFFC9EF9C).copy(alpha = dimAlpha),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = pillCorner
        )
        drawRoundRect(
            color = Color(0xFF1F5132).copy(alpha = 0.35f * dimAlpha),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = pillCorner,
            style = Stroke(width = (1.0f * scale).coerceIn(0.8f, 1.6f))
        )
    } else {
        drawRoundRect(
            color = statusColor.copy(alpha = 0.14f * dimAlpha),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = pillCorner
        )
        drawRoundRect(
            color = statusColor.copy(alpha = 0.40f * dimAlpha),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = pillCorner,
            style = Stroke(width = (1.0f * scale).coerceIn(0.8f, 1.6f))
        )
    }

    drawIntoCanvas { canvas ->
        val textX = topLeft.x + 76f * scale

        val pillTextColor = when {
            isInviteBadge -> Color(0xFF414942).copy(alpha = dimAlpha)
            isMe -> Color(0xFF1E3700).copy(alpha = dimAlpha)
            else -> statusColor.copy(alpha = dimAlpha)
        }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pillTextColor.toArgb()
            textAlign = Paint.Align.CENTER
            textSize = 9.2f * scale
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.nativeCanvas.drawText(
            statusText,
            pillLeft + pillW / 2f,
            pillTop + 14.0f * scale,
            pillPaint
        )

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor.copy(alpha = dimAlpha).toArgb()
            textSize = 14.8f * scale
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val clippedName = if (person.fullName.length > 16) person.fullName.take(15) + "…" else person.fullName
        canvas.nativeCanvas.drawText(clippedName, textX, topLeft.y + 52f * scale, namePaint)

        val kinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor.copy(alpha = dimAlpha).toArgb()
            textSize = 11.6f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val kinLabel = kinship?.formattedTerm?.take(22) ?: "Relative"
        canvas.nativeCanvas.drawText(kinLabel, textX, topLeft.y + 73f * scale, kinPaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor.copy(alpha = dimAlpha).toArgb()
            textSize = 10.6f * scale
        }
        val deathYear = person.deathDateIso.take(4).takeIf { it.length == 4 }
        val yearPart = when {
            person.birthYear > 0L && person.deceased && deathYear != null -> "${person.birthYear}–$deathYear"
            person.birthYear > 0L -> "b. ${person.birthYear}"
            else -> ""
        }
        val cityPart = person.city.take(12)
        val meta = listOf(yearPart, cityPart).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            canvas.nativeCanvas.drawText(meta, textX, topLeft.y + 94f * scale, metaPaint)
        }
    }
}

internal fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
