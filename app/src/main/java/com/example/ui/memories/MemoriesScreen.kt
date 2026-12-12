package com.example.ui.memories

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.MediaUtils
import com.example.data.VoiceAudioManager
import com.example.domain.AlbumCategory
import com.example.domain.FamilyMemory
import com.example.domain.MilestoneKind
import com.example.domain.PersonNode
import com.example.domain.StoryStatus
import com.example.domain.VoiceStory
import com.example.ui.KinRootUiState
import com.example.ui.theme.KinRootMonoStyle
import com.example.ui.theme.LocalKinRootColors

private enum class StoryFilter(val label: String) {
    ALL("All"),
    RECORDED("Recorded"),
    PROMPTED("Prompts")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoriesScreen(
    state: KinRootUiState,
    audioManager: VoiceAudioManager,
    playingStoryId: String?,
    onTogglePlayStory: (VoiceStory) -> Unit,
    onAddMemory: (
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String
    ) -> Unit,
    onUpdateMemory: (
        memory: FamilyMemory,
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String
    ) -> Unit,
    onDeleteMemory: (FamilyMemory) -> Unit,
    onCreateVoiceStory: (
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) -> Unit,
    onUpdateVoiceStory: (
        story: VoiceStory,
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) -> Unit,
    onDeleteVoiceStory: (VoiceStory) -> Unit,
    onAttachRecordingToPrompt: (
        story: VoiceStory,
        storyTitle: String,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) -> Unit,
    canManageMemory: (FamilyMemory) -> Boolean,
    canManageVoiceStory: (VoiceStory) -> Boolean,
    onJumpToPerson: (String) -> Unit,
    bottomContentPadding: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    var activeSegment by remember { mutableIntStateOf(0) } // 0 = Shared Albums, 1 = Voice Stories
    var selectedCategory by remember { mutableStateOf<AlbumCategory?>(null) }
    var storyFilter by remember { mutableStateOf(StoryFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    // Direct phone photo picker -> immediately opens Description / Event / Date / Private-or-People form
    var pendingPickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var viewingMemory by remember { mutableStateOf<FamilyMemory?>(null) }
    var editingMemory by remember { mutableStateOf<FamilyMemory?>(null) }
    var deletingMemory by remember { mutableStateOf<FamilyMemory?>(null) }

    // Voice Story CRUD Dialog States
    var showVoiceStoryDialog by remember { mutableStateOf(false) }
    var answeringPromptStory by remember { mutableStateOf<VoiceStory?>(null) }
    var editingVoiceStory by remember { mutableStateOf<VoiceStory?>(null) }
    var deletingVoiceStory by remember { mutableStateOf<VoiceStory?>(null) }

    val directPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingPickedPhotoUri = uri
            showAddMemoryDialog = true
        }
    }

    val onThisDayCards = remember(state.milestones) {
        state.milestones.filter { it.kind == MilestoneKind.ON_THIS_DAY || it.daysAway <= 14 }
    }
    val personById = remember(state.persons) { state.persons.associateBy { it.id } }
    val circleById = remember(state.sharingCircles) { state.sharingCircles.associateBy { it.id } }

    val visibleMemories = remember(state.memories, state.currentUserId, state.localGuestMode) {
        state.memories.filter { mem ->
            mem.sharingCircleId != MEMORY_VISIBILITY_PRIVATE ||
                state.localGuestMode ||
                mem.createdByUid == state.currentUserId
        }
    }

    val filteredMemories = remember(visibleMemories, selectedCategory, searchQuery, personById) {
        val q = searchQuery.trim().lowercase()
        visibleMemories.filter { mem ->
            val catMatch = selectedCategory == null || AlbumCategory.fromRaw(mem.albumCategory) == selectedCategory
            val queryMatch = q.isEmpty() ||
                mem.title.lowercase().contains(q) ||
                mem.caption.lowercase().contains(q) ||
                mem.eventDateIso.lowercase().contains(q) ||
                mem.taggedPersonIds.any { pid -> personById[pid]?.fullName?.lowercase()?.contains(q) == true }
            catMatch && queryMatch
        }
    }

    val filteredStories = remember(state.voiceStories, storyFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        state.voiceStories.filter { story ->
            val status = StoryStatus.fromRaw(story.status)
            val filterMatch = when (storyFilter) {
                StoryFilter.ALL -> true
                StoryFilter.RECORDED -> status == StoryStatus.RECORDED
                StoryFilter.PROMPTED -> status == StoryStatus.PROMPTED
            }
            val queryMatch = q.isEmpty() ||
                story.storyTitle.lowercase().contains(q) ||
                story.promptText.lowercase().contains(q) ||
                story.subjectPersonName.lowercase().contains(q) ||
                story.transcriptNote.lowercase().contains(q)
            filterMatch && queryMatch
        }
    }

    val kinColors = LocalKinRootColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding + 68.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Clean Photo-Free Header Card (matching Tree & Relatives pages)
            item(key = "memories_header_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = kinColors.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("memories_header_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.70f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (activeSegment == 0) Icons.Rounded.PhotoLibrary else Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Memories",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${visibleMemories.size} PHOTOS · ${state.voiceStories.size} STORIES",
                                style = KinRootMonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // "On This Day" & Upcoming Milestones Carousel
            if (onThisDayCards.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "On This Day & Milestones",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            onThisDayCards.take(8).forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .width(210.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { item.personId?.let(onJumpToPerson) }
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = item.kind.label.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.subtitle} · ${item.calendarTag}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Segmented Switcher + Search + Filters
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SegmentTabButton(
                            selected = activeSegment == 0,
                            icon = Icons.Rounded.PhotoLibrary,
                            label = "Albums (${visibleMemories.size})",
                            onClick = { activeSegment = 0 },
                            modifier = Modifier.weight(1f).testTag("memories_albums_tab")
                        )
                        SegmentTabButton(
                            selected = activeSegment == 1,
                            icon = Icons.Rounded.GraphicEq,
                            label = "Voice Stories (${state.voiceStories.size})",
                            onClick = { activeSegment = 1 },
                            modifier = Modifier.weight(1f).testTag("memories_stories_tab")
                        )
                    }

                    // Quick Search Input (when there is content to browse)
                    val hasItems = if (activeSegment == 0) visibleMemories.isNotEmpty() else state.voiceStories.isNotEmpty()
                    if (hasItems) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    if (activeSegment == 0) "Search photos, events, or people..."
                                    else "Search stories, prompts, or voices..."
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = kinColors.surfaceContainerLowest,
                                unfocusedContainerColor = kinColors.surfaceContainerLowest,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("memories_search_input")
                        )
                    }

                    if (activeSegment == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MemoriesOccasionChip(
                                label = "All",
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null }
                            )
                            AlbumCategory.entries.forEach { cat ->
                                MemoriesOccasionChip(
                                    label = cat.label,
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StoryFilter.entries.forEach { sf ->
                                MemoriesOccasionChip(
                                    label = sf.label,
                                    selected = storyFilter == sf,
                                    onClick = { storyFilter = sf }
                                )
                            }
                        }
                    }
                }
            }

            if (activeSegment == 0) {
                if (filteredMemories.isEmpty()) {
                    item {
                        EmptyMemoriesPlaceholder(
                            title = if (visibleMemories.isEmpty()) "Add Your First Photo Memory" else "No Matching Photos",
                            subtitle = if (visibleMemories.isEmpty()) {
                                "Tap the button at the bottom-right to pick a photo from your phone."
                            } else {
                                "Try clearing your search or choosing another event filter."
                            }
                        )
                    }
                } else {
                    items(filteredMemories, key = { it.id }) { memory ->
                        MemoryAlbumCard(
                            memory = memory,
                            personById = personById,
                            circleName = circleById[memory.sharingCircleId]?.name,
                            canManage = canManageMemory(memory),
                            onOpenDetail = { viewingMemory = memory },
                            onEdit = { editingMemory = memory },
                            onDelete = { deletingMemory = memory },
                            onPersonTagClick = onJumpToPerson,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {
                if (filteredStories.isEmpty()) {
                    item {
                        EmptyMemoriesPlaceholder(
                            title = if (state.voiceStories.isEmpty()) "Capture Voices Across Generations" else "No Matching Voice Stories",
                            subtitle = if (state.voiceStories.isEmpty()) {
                                "Tap the mic button at the bottom-right to record a voice story or prompt an elder."
                            } else {
                                "Try another filter or clear your search."
                            }
                        )
                    }
                } else {
                    items(filteredStories, key = { it.id }) { story ->
                        VoiceStoryCard(
                            story = story,
                            isPlaying = playingStoryId == story.id,
                            canManage = canManageVoiceStory(story),
                            onTogglePlay = { onTogglePlayStory(story) },
                            onRecordAnswer = { answeringPromptStory = story },
                            onEdit = { editingVoiceStory = story },
                            onDelete = { deletingVoiceStory = story },
                            onJumpToSubject = { onJumpToPerson(story.subjectPersonId) },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }

        // Compact Bottom-Right Action Button (Direct Phone Photo Picker on Albums / Voice Recorder on Stories)
        if (state.activeTree != null && (activeSegment == 0 || state.persons.isNotEmpty())) {
            FloatingActionButton(
                onClick = {
                    if (activeSegment == 0) {
                        directPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    } else {
                        showVoiceStoryDialog = true
                    }
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = bottomContentPadding)
                    .size(54.dp)
                    .testTag(if (activeSegment == 0) "add_memory_fab" else "ask_elder_story_fab")
            ) {
                Icon(
                    imageVector = if (activeSegment == 0) Icons.Rounded.AddAPhoto else Icons.Rounded.Mic,
                    contentDescription = if (activeSegment == 0) "Pick photo from phone" else "Record voice story",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }

    // ── PHOTO MEMORY CRUD DIALOGS ──
    if (showAddMemoryDialog) {
        PhotoMemoryComposerDialog(
            persons = state.persons,
            unions = state.unions,
            sharingCircles = state.sharingCircles,
            mePersonId = state.mePersonId,
            initialMemory = null,
            initialPickedPhotoUri = pendingPickedPhotoUri,
            onConfirm = { title, caption, cat, dateIso, thumb, tags, circleId ->
                onAddMemory(title, caption, cat, dateIso, thumb, tags, circleId)
                showAddMemoryDialog = false
                pendingPickedPhotoUri = null
            },
            onDismiss = {
                showAddMemoryDialog = false
                pendingPickedPhotoUri = null
            }
        )
    }

    editingMemory?.let { targetMem ->
        PhotoMemoryComposerDialog(
            persons = state.persons,
            unions = state.unions,
            sharingCircles = state.sharingCircles,
            mePersonId = state.mePersonId,
            initialMemory = targetMem,
            onConfirm = { title, caption, cat, dateIso, thumb, tags, circleId ->
                onUpdateMemory(targetMem, title, caption, cat, dateIso, thumb, tags, circleId)
                editingMemory = null
            },
            onDismiss = { editingMemory = null }
        )
    }

    viewingMemory?.let { previewMem ->
        val freshMemory = visibleMemories.firstOrNull { it.id == previewMem.id } ?: previewMem
        MemoryDetailLightboxDialog(
            memory = freshMemory,
            personById = personById,
            canManage = canManageMemory(freshMemory),
            onPersonTagClick = onJumpToPerson,
            onEdit = {
                viewingMemory = null
                editingMemory = freshMemory
            },
            onDelete = {
                viewingMemory = null
                deletingMemory = freshMemory
            },
            onDismiss = { viewingMemory = null }
        )
    }

    deletingMemory?.let { targetMem ->
        DeleteMediaConfirmDialog(
            title = "Delete '${targetMem.title}'?",
            message = "This permanently removes this photo memory and its relative tags from the family album.",
            confirmLabel = "Delete Photo",
            onConfirm = {
                onDeleteMemory(targetMem)
                deletingMemory = null
            },
            onDismiss = { deletingMemory = null }
        )
    }

    // ── VOICE STORY CRUD DIALOGS ──
    if (showVoiceStoryDialog && state.persons.isNotEmpty()) {
        VoiceStoryComposerDialog(
            persons = state.persons,
            initialStory = null,
            isEditMode = false,
            audioManager = audioManager,
            onSaveNewStory = { subject, prompt, title, status, duration, audioB64, note ->
                onCreateVoiceStory(subject, prompt, title, status, duration, audioB64, note)
                showVoiceStoryDialog = false
            },
            onAttachToExisting = { _, _, _, _, _ -> },
            onUpdateExisting = { _, _, _, _, _, _, _, _ -> },
            onDismiss = { showVoiceStoryDialog = false }
        )
    }

    answeringPromptStory?.let { targetStory ->
        VoiceStoryComposerDialog(
            persons = state.persons,
            initialStory = targetStory,
            isEditMode = false,
            audioManager = audioManager,
            onSaveNewStory = { _, _, _, _, _, _, _ -> },
            onAttachToExisting = { story, title, duration, audioB64, note ->
                onAttachRecordingToPrompt(story, title, duration, audioB64, note)
                answeringPromptStory = null
            },
            onUpdateExisting = { _, _, _, _, _, _, _, _ -> },
            onDismiss = { answeringPromptStory = null }
        )
    }

    editingVoiceStory?.let { targetStory ->
        if (state.persons.isNotEmpty()) {
            VoiceStoryComposerDialog(
                persons = state.persons,
                initialStory = targetStory,
                isEditMode = true,
                audioManager = audioManager,
                onSaveNewStory = { _, _, _, _, _, _, _ -> },
                onAttachToExisting = { _, _, _, _, _ -> },
                onUpdateExisting = { story, subject, prompt, title, status, duration, audioB64, note ->
                    onUpdateVoiceStory(story, subject, prompt, title, status, duration, audioB64, note)
                    editingVoiceStory = null
                },
                onDismiss = { editingVoiceStory = null }
            )
        }
    }

    deletingVoiceStory?.let { targetStory ->
        DeleteMediaConfirmDialog(
            title = "Delete '${targetStory.storyTitle}'?",
            message = "This permanently removes this voice story and its audio recording from the family archive.",
            confirmLabel = "Delete Story",
            onConfirm = {
                onDeleteVoiceStory(targetStory)
                deletingVoiceStory = null
            },
            onDismiss = { deletingVoiceStory = null }
        )
    }
}

@Composable
private fun MemoriesOccasionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val semanticColors = LocalKinRootColors.current
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.tertiaryContainer
        else semanticColors.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onTertiaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SegmentTabButton(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalKinRootColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else semanticColors.surfaceContainerLowest,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryAlbumCard(
    memory: FamilyMemory,
    personById: Map<String, PersonNode>,
    circleName: String?,
    canManage: Boolean,
    onOpenDetail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPersonTagClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalKinRootColors.current
    val bmp = remember(memory.photoThumbBase64) { MediaUtils.decodeBase64Image(memory.photoThumbBase64) }
    val cat = AlbumCategory.fromRaw(memory.albumCategory)
    val isPrivate = memory.sharingCircleId == MEMORY_VISIBILITY_PRIVATE

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = semanticColors.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("memory_card_${memory.id}")
    ) {
        Column {
            if (bmp != null) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        bitmap = bmp,
                        contentDescription = memory.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(196.dp),
                        contentScale = ContentScale.Crop
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = semanticColors.surfaceContainerLowest.copy(alpha = 0.92f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = iconForCategory(cat),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (isPrivate) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Private memory",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Private",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (bmp == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = iconForCategory(cat),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            if (isPrivate) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Private",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Private",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = listOf(memory.eventDateIso, memory.lunarTithi)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (canManage) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("edit_memory_button_${memory.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit memory",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_memory_button_${memory.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete memory",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = memory.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (memory.caption.isNotBlank() && !memory.caption.equals(memory.title, ignoreCase = true)) {
                    Text(
                        text = memory.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isPrivate && (memory.taggedPersonIds.isNotEmpty() || !circleName.isNullOrBlank())) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!circleName.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = circleName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        memory.taggedPersonIds.forEach { pid ->
                            val person = personById[pid]
                            if (person != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onPersonTagClick(pid) }
                                ) {
                                    Text(
                                        text = "@${person.fullName.substringBefore(" ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceStoryCard(
    story: VoiceStory,
    isPlaying: Boolean,
    canManage: Boolean,
    onTogglePlay: () -> Unit,
    onRecordAnswer: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onJumpToSubject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalKinRootColors.current
    val recorded = StoryStatus.fromRaw(story.status) == StoryStatus.RECORDED
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = semanticColors.surfaceContainerLowest),
        border = BorderStroke(
            width = if (isPlaying) 1.5.dp else 1.dp,
            color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_story_card_${story.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (recorded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = { if (recorded) onTogglePlay() else onRecordAnswer() }
                    ) {
                        Icon(
                            imageVector = when {
                                isPlaying -> Icons.Rounded.Stop
                                recorded -> Icons.Rounded.PlayArrow
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = if (isPlaying) "Stop playback" else "Play or record voice story",
                            tint = if (recorded) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = story.storyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "For ${story.subjectPersonName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.clickable(onClick = onJumpToSubject)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (recorded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else semanticColors.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = if (recorded) "${story.durationSec}S AUDIO" else "PROMPT",
                        style = KinRootMonoStyle,
                        color = if (recorded) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (recorded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(semanticColors.surfaceContainerLow)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (isPlaying) 0.65f else 0.18f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semanticColors.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Prompt: \"${story.promptText}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }

            if (story.transcriptNote.isNotBlank()) {
                Text(
                    text = story.transcriptNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!recorded) {
                    Button(
                        onClick = onRecordAnswer,
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("record_prompt_answer_button_${story.id}")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Record Answer")
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                if (canManage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("edit_story_button_${story.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit voice story",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_story_button_${story.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete voice story",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMemoriesPlaceholder(title: String, subtitle: String) {
    val semanticColors = LocalKinRootColors.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = semanticColors.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.PhotoLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
