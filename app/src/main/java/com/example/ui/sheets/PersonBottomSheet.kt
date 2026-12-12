package com.example.ui.sheets

import android.content.Intent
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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MediaUtils
import com.example.domain.AddRelativeRelation
import com.example.domain.FamilyMemory
import com.example.domain.Gender
import com.example.domain.KinshipResult
import com.example.domain.MaternalFlipTarget
import com.example.domain.PersonNode
import com.example.domain.StoryStatus
import com.example.domain.VoiceStory
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.LocalKinRootColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonBottomSheet(
    person: PersonNode,
    treeCode: String,
    familyName: String,
    currentUserId: String,
    kinship: KinshipResult?,
    canEdit: Boolean,
    canDelete: Boolean,
    hasBothParents: Boolean = false,
    maternalFlipTarget: MaternalFlipTarget? = null,
    contactVisible: Boolean,
    taggedMemories: List<FamilyMemory>,
    voiceStories: List<VoiceStory>,
    playingStoryId: String?,
    onDismiss: () -> Unit,
    onAddRelative: (AddRelativeRelation) -> Unit,
    onFlipToMaternalTree: ((PersonNode) -> Unit)? = null,
    onEditPerson: () -> Unit,
    onDeletePerson: () -> Unit,
    onClaimDirect: () -> Unit,
    onRequestClaim: () -> Unit,
    onRevokeClaim24h: () -> Unit,
    onOpenMergeDialog: () -> Unit,
    onAskElderPrompt: () -> Unit,
    onTogglePlayStory: (VoiceStory) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme
    val avatarBitmap = remember(person.avatarThumbBase64) {
        MediaUtils.decodeBase64Image(person.avatarThumbBase64)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semanticColors.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Minimal Identity Header: Portrait + Name + Compact Chips + Edit Icon Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.size(62.dp)) {
                    MemberAvatar(
                        gender = Gender.fromRaw(person.gender),
                        avatarBitmap = avatarBitmap,
                        contentDescription = "${person.fullName} portrait",
                        size = 60.dp,
                        borderWidth = 2.5.dp
                    )
                    val statusIcon = when {
                        person.deceased -> Icons.Rounded.Spa to semanticColors.deceasedBadge
                        person.isClaimed() -> Icons.Rounded.Verified to semanticColors.claimedBadge
                        else -> null
                    }
                    if (statusIcon != null) {
                        Surface(
                            shape = CircleShape,
                            color = semanticColors.surfaceContainerLowest,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant),
                            modifier = Modifier
                                .size(22.dp)
                                .align(Alignment.BottomEnd)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = statusIcon.first,
                                    contentDescription = if (person.deceased) "Deceased" else "Claimed",
                                    tint = statusIcon.second,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = person.fullName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (kinship != null) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.tertiaryContainer,
                                modifier = Modifier.testTag("kinship_relation_pill")
                            ) {
                                Text(
                                    text = kinship.formattedTerm,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (person.city.isNotBlank()) {
                            CompactIconPill(Icons.Rounded.LocationOn, person.city)
                        }
                        if (person.birthYear > 0L) {
                            CompactIconPill(Icons.Rounded.Cake, person.birthYear.toString())
                        }
                    }
                }

                if (canEdit) {
                    Surface(
                        shape = CircleShape,
                        color = semanticColors.surfaceContainerLow,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = onEditPerson,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("edit_person_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit profile",
                                tint = colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // 2. Maternal / Spouse Side Tree Flip Button (Concise Icon-Led CTA, zero prose)
            if (maternalFlipTarget != null && onFlipToMaternalTree != null) {
                val targetName = maternalFlipTarget.targetFirstName
                val sideLabel = maternalFlipTarget.parentRelationLabel ?: "Mother"
                val flipLabel = if (maternalFlipTarget.isSelf) {
                    "$targetName's Family Tree"
                } else {
                    "$sideLabel's Tree · $targetName"
                }
                Button(
                    onClick = { onFlipToMaternalTree(maternalFlipTarget.targetPerson) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sheet_flip_maternal_tree_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlipCameraAndroid,
                        contentDescription = flipLabel,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = flipLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 3. Add Relatives — 4 Expressive Icon Action Tiles (No explanatory text)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AddRelativeRelation.entries.forEach { rel ->
                    val parentsFull = rel == AddRelativeRelation.PARENT && hasBothParents
                    val icon = when (rel) {
                        AddRelativeRelation.PARENT -> Icons.Rounded.SupervisorAccount
                        AddRelativeRelation.SPOUSE -> Icons.Rounded.Favorite
                        AddRelativeRelation.CHILD -> Icons.Rounded.ChildCare
                        AddRelativeRelation.SIBLING -> Icons.Rounded.Groups
                    }
                    val accentHighlight = rel == AddRelativeRelation.SPOUSE || rel == AddRelativeRelation.CHILD
                    IconActionTile(
                        icon = icon,
                        label = if (parentsFull) "2/2" else rel.label,
                        contentDescription = "Add ${rel.label}",
                        enabled = !parentsFull,
                        highlighted = accentHighlight && !parentsFull,
                        onClick = { onAddRelative(rel) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_relation_${rel.name.lowercase()}")
                    )
                }
            }

            // 4. Quick Profile Action Icons (Claim, Invite, Story, Revert)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!person.isClaimed() && !person.deceased) {
                    val isCaretaker = person.caretakerUid == currentUserId
                    IconActionTile(
                        icon = Icons.Rounded.HowToReg,
                        label = if (isCaretaker) "Claim" else "Request",
                        contentDescription = if (isCaretaker) "Claim profile" else "Request profile claim",
                        highlighted = false,
                        onClick = if (isCaretaker) onClaimDirect else onRequestClaim,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(if (isCaretaker) "claim_this_is_me_button" else "request_claim_button")
                    )

                    IconActionTile(
                        icon = Icons.Rounded.Share,
                        label = "Invite",
                        contentDescription = "Share invite",
                        highlighted = false,
                        onClick = {
                            val shareText = "Join our $familyName tree! " +
                                "Tree Code: $treeCode · Claim ${person.fullName} (${person.inviteCode})."
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Invite"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("invite_relative_button")
                    )
                }

                IconActionTile(
                    icon = Icons.Rounded.Mic,
                    label = if (voiceStories.isEmpty()) "Story" else "Story (${voiceStories.size})",
                    contentDescription = "Record or request voice story",
                    highlighted = false,
                    onClick = onAskElderPrompt,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sheet_ask_elder_button")
                )

                if (person.previousCaretakerUid == currentUserId && person.withinRevokeWindow()) {
                    IconActionTile(
                        icon = Icons.Rounded.History,
                        label = "Revert",
                        contentDescription = "Revert claim within 24 hours",
                        destructive = true,
                        onClick = onRevokeClaim24h,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("revoke_claim_24h_button")
                    )
                }
            }

            // 5. Compact Interactive Media Strip (Only shown if photos or voice stories exist)
            if (taggedMemories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    taggedMemories.forEach { mem ->
                        val bmp = remember(mem.photoThumbBase64) { MediaUtils.decodeBase64Image(mem.photoThumbBase64) }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = mem.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 76.dp, height = 58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }
            }

            if (voiceStories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    voiceStories.forEach { story ->
                        val isPlaying = playingStoryId == story.id
                        val recorded = StoryStatus.fromRaw(story.status) == StoryStatus.RECORDED
                        Surface(
                            shape = CircleShape,
                            color = if (isPlaying) colorScheme.primary else semanticColors.surfaceContainerLow,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { if (recorded) onTogglePlayStory(story) else onAskElderPrompt() }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isPlaying -> Icons.Rounded.Stop
                                        recorded -> Icons.Rounded.PlayArrow
                                        else -> Icons.Rounded.GraphicEq
                                    },
                                    contentDescription = if (isPlaying) "Stop" else "Play",
                                    tint = if (isPlaying) colorScheme.onPrimary else colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (recorded) "${story.durationSec}s" else story.storyTitle.take(16),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPlaying) colorScheme.onPrimary else colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 6. Bottom Action Row: Merge & Delete (Anchored at bottom of sheet)
            if (canEdit || canDelete) {
                HorizontalDivider(color = colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canEdit) {
                        OutlinedButton(
                            onClick = onOpenMergeDialog,
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = semanticColors.surfaceContainerLowest
                            ),
                            border = BorderStroke(1.dp, colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("merge_duplicate_button")
                        ) {
                            Icon(
                                Icons.Rounded.MergeType,
                                contentDescription = "Merge duplicate",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Merge")
                        }
                    }

                    if (canDelete) {
                        Button(
                            onClick = onDeletePerson,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.error
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("delete_person_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete member",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconActionTile(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    destructive: Boolean = false
) {
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme

    val containerBg: Color
    val iconCircleBg: Color
    val iconTint: Color
    val labelTint: Color
    val borderColor: Color

    when {
        destructive -> {
            containerBg = colorScheme.errorContainer.copy(alpha = 0.65f)
            iconCircleBg = colorScheme.error.copy(alpha = 0.14f)
            iconTint = colorScheme.error
            labelTint = colorScheme.error
            borderColor = colorScheme.error.copy(alpha = 0.35f)
        }
        highlighted -> {
            containerBg = colorScheme.tertiaryContainer.copy(alpha = 0.55f)
            iconCircleBg = colorScheme.primary.copy(alpha = 0.12f)
            iconTint = colorScheme.primary
            labelTint = colorScheme.onSurface
            borderColor = colorScheme.primary.copy(alpha = 0.30f)
        }
        else -> {
            containerBg = semanticColors.surfaceContainerLow
            iconCircleBg = semanticColors.surfaceContainerLowest
            iconTint = colorScheme.primary
            labelTint = colorScheme.onSurface
            borderColor = colorScheme.outlineVariant
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(iconCircleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = labelTint,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactIconPill(
    icon: ImageVector,
    label: String
) {
    val semanticColors = LocalKinRootColors.current
    Surface(
        shape = CircleShape,
        color = semanticColors.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
