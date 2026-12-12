package com.example.ui.tree

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AddRelativeRelation
import com.example.domain.CircularCrossLink
import com.example.domain.CircularPersonNode
import com.example.domain.CircularTreeLayout
import com.example.domain.Gender
import com.example.domain.KinshipResult
import com.example.domain.MaternalFlipTarget
import com.example.domain.PersonNode
import com.example.ui.TreeFlipBreadcrumb
import com.example.ui.theme.LocalKinRootColors

/**
 * Clean floating detail card shown when any person is tapped in the Circular Family Tree.
 *
 * Context-aware marriage & maternal lineage actions:
 * - External Married-In Spouse (e.g., Kavitha married into Chidananda's tree):
 *   Shows "Flip Circle to [Name]'s Family Tree" button to smoothly 3D-flip into their maternal tree.
 * - Child of External Married-In Mother/Parent (e.g., Vikas or Ullas -> mother Kavitha):
 *   Shows "View Mother's Family ([Mother])" button to flip into their mother's side family tree.
 * - Internal / Cross-Branch Marriage (born inside the same tree):
 *   Never shows Flip Circle for their own marriage; shows a heart badge & "Highlight Both Branches" toggle.
 */
@Composable
internal fun CircularPersonDetailCard(
    node: CircularPersonNode,
    layout: CircularTreeLayout,
    palette: CircularCanvasPalette,
    kinship: KinshipResult?,
    crossLink: CircularCrossLink?,
    maternalFlipTarget: MaternalFlipTarget?,
    bothBranchesActive: Boolean,
    isFlipping: Boolean,
    onFlipToMaternalTree: (PersonNode) -> Unit,
    onToggleBothBranches: () -> Unit,
    onOpenFullProfile: (String) -> Unit,
    onAddRelative: (PersonNode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val semanticColors = LocalKinRootColors.current
    val person = node.person
    val firstName = person.fullName.substringBefore(" ").ifBlank { person.fullName }

    val genderColor = if (Gender.fromRaw(person.gender) == Gender.FEMALE) {
        palette.femaleFill
    } else {
        palette.maleFill
    }

    val partnerNames = node.partnerIds.mapNotNull { pid ->
        layout.nodesById[pid]?.person?.fullName?.substringBefore(" (")
    }
    val parentNames = listOfNotNull(node.primaryParentId, node.secondaryParentId)
        .distinct()
        .mapNotNull { pid -> layout.nodesById[pid]?.person?.fullName?.substringBefore(" (") }

    val metaLine = listOfNotNull(
        "Gen ${node.generationNumber}",
        kinship?.formattedTerm,
        person.city.takeIf { it.isNotBlank() },
        person.birthYear.takeIf { it > 0L }?.let { "b. $it" }
    ).joinToString(" · ")

    val familySummary = buildList {
        if (parentNames.isNotEmpty()) add("Parents: ${parentNames.joinToString(" & ")}")
        if (partnerNames.isNotEmpty()) add("Spouse: ${partnerNames.joinToString(", ")}")
        if (node.childIds.isNotEmpty()) add("${node.childIds.size} ${if (node.childIds.size == 1) "child" else "children"}")
    }.joinToString("  •  ")

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surface.copy(alpha = 0.97f),
        border = BorderStroke(
            width = 1.2.dp,
            color = if (crossLink != null) palette.crossLinkColor.copy(alpha = 0.65f)
            else colorScheme.primary.copy(alpha = 0.55f)
        ),
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(min = 250.dp, max = 328.dp)
            .testTag("circular_person_detail_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: Avatar dot + Name/Alias + Meta + Close
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(genderColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(genderColor)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = person.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (person.nickname.isNotBlank()) {
                            Text(
                                text = "\"${person.nickname}\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("circular_clear_spotlight_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close detail card",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            if (familySummary.isNotBlank()) {
                Text(
                    text = familySummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }

            // Context-aware marriage & maternal lineage CTAs:
            // 1) Internal marriage -> Heart badge + "Highlight Both Branches"
            // 2) External married-in spouse -> "Flip Circle to [Name]'s Family Tree"
            // 3) Child of an external married-in mother/parent -> "View Mother's Family ([Mother])"
            if (crossLink != null) {
                val otherPartnerId = if (crossLink.partnerAId == person.id) crossLink.partnerBId else crossLink.partnerAId
                val otherPartnerName = layout.nodesById[otherPartnerId]?.person?.fullName?.substringBefore(" (") ?: "Spouse"

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.crossLinkColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, palette.crossLinkColor.copy(alpha = 0.42f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Within-family marriage",
                            tint = palette.crossLinkColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Within-family marriage with $otherPartnerName",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = onToggleBothBranches,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (bothBranchesActive) colorScheme.primary else palette.crossLinkColor,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("circular_highlight_both_branches_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountTree,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (bothBranchesActive) "Showing Both Branches" else "Highlight Both Branches",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Show Flip button for:
            // - External married-in spouse directly (when crossLink == null)
            // - Children of an external married-in mother/parent (even if the child later had an internal marriage)
            val showFlipCta = maternalFlipTarget != null && (crossLink == null || !maternalFlipTarget.isSelf)
            if (showFlipCta && maternalFlipTarget != null) {
                val targetName = maternalFlipTarget.targetFirstName
                val flipButtonLabel = if (maternalFlipTarget.isSelf) {
                    "Flip Circle to $firstName's Family Tree"
                } else {
                    val side = maternalFlipTarget.parentRelationLabel ?: "Mother"
                    "View $side's Family ($targetName)"
                }

                if (crossLink == null) {
                    Button(
                        onClick = { onFlipToMaternalTree(maternalFlipTarget.targetPerson) },
                        enabled = !isFlipping,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("circular_flip_maternal_tree_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlipCameraAndroid,
                            contentDescription = flipButtonLabel,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = flipButtonLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onFlipToMaternalTree(maternalFlipTarget.targetPerson) },
                        enabled = !isFlipping,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("circular_flip_maternal_tree_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlipCameraAndroid,
                            contentDescription = flipButtonLabel,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = flipButtonLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Secondary actions: Full Profile + Add Relative
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { onOpenFullProfile(person.id) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("circular_open_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Full Profile",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { onAddRelative(person) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semanticColors.subtleBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("circular_add_relative_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "+ Relative",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Top breadcrumb pill shown whenever the user has flipped the circle into an external spouse's
 * maternal family tree. Tapping it performs the reverse 3D flip back to the previous tree.
 */
@Composable
fun CircularFlipBackBreadcrumb(
    previousBreadcrumb: TreeFlipBreadcrumb,
    depth: Int,
    onFlipBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50),
        color = colorScheme.primaryContainer.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.7f)),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onFlipBack)
            .testTag("circular_flip_back_breadcrumb")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = "Flip back to previous family tree",
                tint = colorScheme.onPrimaryContainer,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "Flip Back to ${previousBreadcrumb.treeName}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (depth > 1) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary
                ) {
                    Text(
                        text = "$depth",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

/**
 * Guided starter circular builder card shown when flipping to a newly seeded maternal tree
 * with just the external spouse at center so the user can add her parents & siblings immediately.
 */
@Composable
fun CircularMaternalStarterCard(
    seedPerson: PersonNode,
    onAddParent: (PersonNode) -> Unit,
    onAddSibling: (PersonNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val semanticColors = LocalKinRootColors.current
    val firstName = seedPerson.fullName.substringBefore(" ").ifBlank { seedPerson.fullName }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.50f)),
        tonalElevation = 6.dp,
        modifier = modifier
            .widthIn(max = 316.dp)
            .testTag("circular_maternal_starter_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FlipCameraAndroid,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Build $firstName's Maternal Tree",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
            }
            Text(
                text = "Add $firstName's father, mother, or siblings to grow this side of the family. Changes save automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onAddParent(seedPerson) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("maternal_starter_add_parent_button")
                ) {
                    Text(
                        text = "+ Add Parents",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { onAddSibling(seedPerson) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semanticColors.subtleBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("maternal_starter_add_sibling_button")
                ) {
                    Text(
                        text = "+ Add Sibling",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
