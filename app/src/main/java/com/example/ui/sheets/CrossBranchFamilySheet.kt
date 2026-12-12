package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Gender
import com.example.domain.KinshipResult
import com.example.domain.PersonNode
import com.example.domain.UnionEdge
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.LocalKinRootColors

/**
 * Focused Cross-Branch Family Mini-View Sheet.
 *
 * Displays just the two parent branches merging into the cross-branch couple and their
 * shared children—solving cross-branch marriages cleanly without long crossing lines
 * across the main family tree canvas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrossBranchFamilySheet(
    union: UnionEdge,
    focusPartnerId: String?,
    persons: List<PersonNode>,
    unions: List<UnionEdge>,
    kinshipMap: Map<String, KinshipResult>,
    onDismiss: () -> Unit,
    onSelectPerson: (String) -> Unit,
    onJumpToPerson: (String) -> Unit,
    onShowBothBranchesOnTree: (UnionEdge) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme
    val personById = remember(persons) { persons.associateBy { it.id } }

    val partnerA = personById[union.partnerAId] ?: return
    val partnerB = personById[union.partnerBId] ?: return

    // Order so the tapped owner sits on the left and their cross-branch spouse on the right
    val (leftSpouse, rightSpouse) = if (focusPartnerId == partnerB.id) {
        partnerB to partnerA
    } else {
        partnerA to partnerB
    }

    val leftParents = remember(leftSpouse.id, unions, personById) {
        val pUnion = unions.firstOrNull { leftSpouse.id in it.childIds }
        listOfNotNull(pUnion?.partnerAId?.let { personById[it] }, pUnion?.partnerBId?.let { personById[it] })
    }
    val rightParents = remember(rightSpouse.id, unions, personById) {
        val pUnion = unions.firstOrNull { rightSpouse.id in it.childIds }
        listOfNotNull(pUnion?.partnerAId?.let { personById[it] }, pUnion?.partnerBId?.let { personById[it] })
    }
    val children = remember(union.childIds, personById) {
        union.childIds.mapNotNull { personById[it] }
    }
    val childSpouseById = remember(children, unions, personById) {
        children.associate { child ->
            val sp = unions.firstOrNull { it.partnerAId == child.id || it.partnerBId == child.id }
                ?.let { cu ->
                    val otherId = if (cu.partnerAId == child.id) cu.partnerBId else cu.partnerAId
                    personById[otherId]
                }
            child.id to sp
        }
    }

    val accentViolet = Color(0xFFA78BFA)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surface,
        modifier = Modifier.testTag("cross_branch_family_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentViolet.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentViolet.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CompareArrows,
                            contentDescription = null,
                            tint = accentViolet,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Cross-Branch Family",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentViolet
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("close_cross_branch_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close cross-branch view",
                        tint = colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "${leftSpouse.fullName} & ${rightSpouse.fullName}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface
            )

            // 1. Two Parent Branches side-by-side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ParentBranchMiniCard(
                    title = "${leftSpouse.fullName.substringBefore(" ")}'s Parents",
                    parents = leftParents,
                    onClickParent = { pid ->
                        onDismiss()
                        onSelectPerson(pid)
                    },
                    modifier = Modifier.weight(1f)
                )
                ParentBranchMiniCard(
                    title = "${rightSpouse.fullName.substringBefore(" ")}'s Parents",
                    parents = rightParents,
                    onClickParent = { pid ->
                        onDismiss()
                        onSelectPerson(pid)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Smooth convergence connector from both parent branches into the couple
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            ) {
                val leftX = size.width * 0.25f
                val rightX = size.width * 0.75f
                val midY = size.height * 0.55f

                val leftPath = Path().apply {
                    moveTo(leftX, 0f)
                    cubicTo(leftX, midY, leftX, midY, leftX, size.height)
                }
                val rightPath = Path().apply {
                    moveTo(rightX, 0f)
                    cubicTo(rightX, midY, rightX, midY, rightX, size.height)
                }
                drawPath(leftPath, accentViolet.copy(alpha = 0.75f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                drawPath(rightPath, accentViolet.copy(alpha = 0.75f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            }

            // 2. Central Merged Couple Card Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniMemberCard(
                    person = leftSpouse,
                    kinshipLabel = kinshipMap[leftSpouse.id]?.formattedTerm,
                    onClick = {
                        onDismiss()
                        onSelectPerson(leftSpouse.id)
                    },
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = CircleShape,
                    color = semanticColors.unionBar.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, semanticColors.unionBar),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Married couple",
                            tint = semanticColors.unionBar,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                MiniMemberCard(
                    person = rightSpouse,
                    kinshipLabel = kinshipMap[rightSpouse.id]?.formattedTerm,
                    onClick = {
                        onDismiss()
                        onSelectPerson(rightSpouse.id)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // 3. Shared Children Drop Section
            if (children.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                ) {
                    val cx = size.width * 0.5f
                    drawLine(
                        color = semanticColors.connectorLine,
                        start = Offset(cx, 0f),
                        end = Offset(cx, size.height),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round
                    )
                }

                Text(
                    text = if (children.size == 1) "Shared Child (1)" else "Shared Children (${children.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    children.forEach { child ->
                        val spouse = childSpouseById[child.id]
                        SharedChildRowCard(
                            child = child,
                            spouse = spouse,
                            kinshipLabel = kinshipMap[child.id]?.formattedTerm,
                            onClick = {
                                onDismiss()
                                onSelectPerson(child.id)
                            }
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No children recorded for this couple yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // 4. Direct Navigation Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onJumpToPerson(rightSpouse.id)
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("jump_to_cross_spouse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Jump to ${rightSpouse.fullName.substringBefore(" ")}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = {
                        onDismiss()
                        onShowBothBranchesOnTree(union)
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expand_both_cross_branches_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountTree,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Expand on Tree",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ParentBranchMiniCard(
    title: String,
    parents: List<PersonNode>,
    onClickParent: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalKinRootColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, semanticColors.subtleBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (parents.isEmpty()) {
                Text(
                    text = "Root branch",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                parents.forEach { parent ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onClickParent(parent.id) }
                            .padding(vertical = 2.dp)
                    ) {
                        MemberAvatar(
                            gender = Gender.fromRaw(parent.gender),
                            contentDescription = parent.fullName,
                            avatarThumbBase64 = parent.avatarThumbBase64,
                            size = 24.dp,
                            borderWidth = 1.2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = parent.fullName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMemberCard(
    person: PersonNode,
    kinshipLabel: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalKinRootColors.current
    val borderColor = when (Gender.fromRaw(person.gender)) {
        Gender.MALE -> semanticColors.maleNodeBorder
        Gender.FEMALE -> semanticColors.femaleNodeBorder
        Gender.OTHER -> semanticColors.subtleBorder
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MemberAvatar(
                gender = Gender.fromRaw(person.gender),
                contentDescription = person.fullName,
                avatarThumbBase64 = person.avatarThumbBase64,
                size = 38.dp,
                borderWidth = 1.6.dp
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!kinshipLabel.isNullOrBlank()) {
                    Text(
                        text = kinshipLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (person.city.isNotBlank()) {
                    Text(
                        text = person.city,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedChildRowCard(
    child: PersonNode,
    spouse: PersonNode?,
    kinshipLabel: String?,
    onClick: () -> Unit
) {
    val semanticColors = LocalKinRootColors.current
    val borderColor = when (Gender.fromRaw(child.gender)) {
        Gender.MALE -> semanticColors.maleNodeBorder
        Gender.FEMALE -> semanticColors.femaleNodeBorder
        Gender.OTHER -> semanticColors.subtleBorder
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MemberAvatar(
                gender = Gender.fromRaw(child.gender),
                contentDescription = child.fullName,
                avatarThumbBase64 = child.avatarThumbBase64,
                size = 34.dp,
                borderWidth = 1.5.dp
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                val title = if (spouse != null) "${child.fullName} & ${spouse.fullName}" else child.fullName
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    kinshipLabel?.takeIf { it.isNotBlank() },
                    child.city.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
