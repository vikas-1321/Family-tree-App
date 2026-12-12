package com.example.ui.memories

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.MediaUtils
import com.example.data.VoiceAudioManager
import com.example.domain.AlbumCategory
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.DuplicateAndPanchangaEngine
import com.example.domain.FamilyMemory
import com.example.domain.Gender
import com.example.domain.PersonNode
import com.example.domain.SharingCircle
import com.example.domain.StoryStatus
import com.example.domain.UnionEdge
import com.example.domain.VoiceStory
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.KinRootMonoSmallStyle
import com.example.ui.theme.KinRootMonoStyle
import com.example.ui.theme.LocalKinRootColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal const val MEMORY_VISIBILITY_PRIVATE = "PRIVATE"

private data class StoryPromptTemplate(
    val shortTitle: String,
    val icon: ImageVector,
    val question: String
)

private val storyPromptTemplates = listOf(
    StoryPromptTemplate(
        shortTitle = "Childhood Home",
        icon = Icons.Rounded.Home,
        question = "What was your childhood home and neighborhood like?"
    ),
    StoryPromptTemplate(
        shortTitle = "Love & Weddings",
        icon = Icons.Rounded.Favorite,
        question = "How did our grandparents meet and celebrate weddings?"
    ),
    StoryPromptTemplate(
        shortTitle = "Family Recipe",
        icon = Icons.Rounded.Restaurant,
        question = "Tell us the story behind a cherished family festival recipe."
    ),
    StoryPromptTemplate(
        shortTitle = "Life Wisdom",
        icon = Icons.Rounded.AutoAwesome,
        question = "What advice from your parents still guides you today?"
    )
)

internal fun iconForCategory(cat: AlbumCategory): ImageVector = when (cat) {
    AlbumCategory.WEDDING -> Icons.Rounded.Favorite
    AlbumCategory.FESTIVAL -> Icons.Rounded.Celebration
    AlbumCategory.REUNION -> Icons.Rounded.Groups
    AlbumCategory.HEIRLOOM -> Icons.Rounded.AutoStories
    AlbumCategory.EVERYDAY -> Icons.Rounded.WbSunny
}

private fun formatIsoDaysAgo(daysAgo: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private data class GroupedPeopleBucket(
    val id: String,
    val title: String,
    val members: List<PersonNode>
)

private fun buildGenerationPeopleGroups(
    persons: List<PersonNode>,
    unions: List<UnionEdge>,
    mePersonId: String?
): List<GroupedPeopleBucket> {
    if (persons.isEmpty()) return emptyList()
    val meta = CircularTreeLayoutEngine.computeLayout(persons, unions)
    val genByPerson = persons.associate { p ->
        val g = meta.nodesById[p.id]?.generationNumber
            ?: (p.generationHint.toInt() + 1).coerceAtLeast(1)
        p.id to g.coerceAtLeast(1)
    }
    val myGen = mePersonId?.let { genByPerson[it] }
    return persons
        .groupBy { genByPerson[it.id] ?: 1 }
        .entries
        .sortedBy { it.key }
        .map { (gen, members) ->
            val label = when {
                gen == 1 -> "Family Roots"
                myGen == null -> "Generation $gen"
                gen == myGen -> "Your Generation"
                gen == myGen - 1 -> "Parents & Elders"
                gen <= myGen - 2 -> "Grandparents & Ancestors"
                gen == myGen + 1 -> "Children & Next Gen"
                else -> "Youngest Generation"
            }
            GroupedPeopleBucket(
                id = "gen_$gen",
                title = label,
                members = members.sortedBy { it.fullName.lowercase(Locale.US) }
            )
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoMemoryComposerDialog(
    persons: List<PersonNode>,
    unions: List<UnionEdge> = emptyList(),
    sharingCircles: List<SharingCircle> = emptyList(),
    mePersonId: String? = null,
    initialMemory: FamilyMemory? = null,
    initialPickedPhotoUri: Uri? = null,
    onConfirm: (
        title: String,
        caption: String,
        category: AlbumCategory,
        eventDateIso: String,
        photoThumbBase64: String,
        taggedPersonIds: List<String>,
        sharingCircleId: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kinColors = LocalKinRootColors.current
    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = memoryFormFieldColors()

    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val yesterdayIso = remember { formatIsoDaysAgo(1) }
    val lastYearIso = remember { formatIsoDaysAgo(365) }

    val initialDescription = remember(initialMemory) {
        when {
            initialMemory == null -> ""
            initialMemory.caption.isNotBlank() && !initialMemory.caption.equals(initialMemory.title, ignoreCase = true) -> {
                if (initialMemory.title.isNotBlank()) "${initialMemory.title}\n${initialMemory.caption}"
                else initialMemory.caption
            }
            initialMemory.caption.isNotBlank() -> initialMemory.caption
            else -> initialMemory.title
        }
    }

    var description by remember { mutableStateOf(initialDescription) }
    var category by remember {
        mutableStateOf(
            initialMemory?.let { AlbumCategory.fromRaw(it.albumCategory) } ?: AlbumCategory.REUNION
        )
    }
    var eventDateIso by remember { mutableStateOf(initialMemory?.eventDateIso?.ifBlank { todayIso } ?: todayIso) }
    var photoBase64 by remember { mutableStateOf(initialMemory?.photoThumbBase64.orEmpty()) }
    var isCompressingPhoto by remember { mutableStateOf(initialPickedPhotoUri != null && initialMemory == null) }

    // Private vs Grouped People visibility state
    var isPrivate by remember {
        mutableStateOf(initialMemory?.sharingCircleId == MEMORY_VISIBILITY_PRIVATE)
    }
    var selectedCircleId by remember {
        mutableStateOf(
            initialMemory?.sharingCircleId?.takeIf { it != MEMORY_VISIBILITY_PRIVATE }.orEmpty()
        )
    }
    var peopleSearch by remember { mutableStateOf("") }
    val selectedTagIds = remember {
        mutableStateListOf<String>().apply {
            if (initialMemory != null) addAll(initialMemory.taggedPersonIds)
        }
    }

    // Automatically compress the photo picked directly from the phone when FAB was tapped
    LaunchedEffect(initialPickedPhotoUri) {
        if (initialPickedPhotoUri != null) {
            isCompressingPhoto = true
            val compressed = MediaUtils.compressUriToWebPBase64(
                context = context,
                uri = initialPickedPhotoUri,
                maxDimensionPx = 560,
                maxBase64Chars = 110_000
            )
            if (!compressed.isNullOrBlank()) {
                photoBase64 = compressed
            }
            isCompressingPhoto = false
        }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressingPhoto = true
                val compressed = MediaUtils.compressUriToWebPBase64(
                    context = context,
                    uri = uri,
                    maxDimensionPx = 560,
                    maxBase64Chars = 110_000
                )
                if (!compressed.isNullOrBlank()) {
                    photoBase64 = compressed
                }
                isCompressingPhoto = false
            }
        }
    }

    val previewBmp = remember(photoBase64) { MediaUtils.decodeBase64Image(photoBase64) }
    val liveTithi = remember(eventDateIso) {
        if (eventDateIso.trim().length == 10) {
            DuplicateAndPanchangaEngine.computePanchangaTithi(eventDateIso.trim())
        } else ""
    }

    val generationGroups = remember(persons, unions, mePersonId) {
        buildGenerationPeopleGroups(persons, unions, mePersonId)
    }
    val filteredGenerationGroups = remember(generationGroups, peopleSearch) {
        val q = peopleSearch.trim().lowercase(Locale.US)
        if (q.isEmpty()) {
            generationGroups
        } else {
            generationGroups.mapNotNull { group ->
                val matches = group.members.filter {
                    it.fullName.lowercase(Locale.US).contains(q) ||
                        it.nickname.lowercase(Locale.US).contains(q)
                }
                if (matches.isEmpty()) null else group.copy(members = matches)
            }
        }
    }

    val isEdit = initialMemory != null
    val canSave = !isCompressingPhoto && (photoBase64.isNotBlank() || description.trim().isNotBlank())

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .heightIn(max = 730.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Sticky Header
                ComposerModalHeader(
                    icon = if (isEdit) Icons.Rounded.Edit else Icons.Rounded.PhotoCamera,
                    eyebrow = if (isEdit) "EDIT MEMORY" else "NEW PHOTO MEMORY",
                    title = if (isEdit) "Update Memory" else "Add Photo Details",
                    onClose = onDismiss
                )

                // Scrollable Form Body: Photo -> Description -> Event -> Date -> Private / People (Grouped)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. PHOTO PREVIEW (Picked directly from phone, with tap-to-change)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = kinColors.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(enabled = !isCompressingPhoto) {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .testTag("memory_pick_photo_box")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (previewBmp != null) {
                                Image(
                                    bitmap = previewBmp,
                                    contentDescription = "Selected memory photo",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = 0.42f)
                                                )
                                            )
                                        )
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = kinColors.surfaceContainerLowest.copy(alpha = 0.94f),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                picker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                            .testTag("memory_replace_photo_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.AddAPhoto,
                                                contentDescription = "Change photo",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Change",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(CircleShape)
                                            .clickable { photoBase64 = "" }
                                            .testTag("memory_remove_photo_button")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove photo",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            } else if (!isCompressingPhoto) {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddAPhoto,
                                        contentDescription = "Pick photo from phone",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = "Tap to choose photo",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            if (isCompressingPhoto) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.35f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2. DESCRIPTION
                    MemorySectionCard(
                        icon = Icons.Rounded.Notes,
                        title = "Description"
                    ) {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it.take(500) },
                            placeholder = { Text("Write about this moment...") },
                            supportingText = {
                                Text(
                                    text = "${description.length}/500",
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("memory_caption_input")
                        )
                    }

                    // 3. EVENT
                    MemorySectionCard(
                        icon = Icons.Rounded.Celebration,
                        title = "Event"
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AlbumCategory.entries.forEach { cat ->
                                val selected = category == cat
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else kinColors.surfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { category = cat }
                                        .testTag("memory_category_${cat.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = iconForCategory(cat),
                                            contentDescription = null,
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = cat.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. DATE
                    MemorySectionCard(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Date"
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "Today" to todayIso,
                                "Yesterday" to yesterdayIso,
                                "1 Year Ago" to lastYearIso
                            ).forEach { (label, iso) ->
                                val active = eventDateIso == iso
                                Surface(
                                    shape = CircleShape,
                                    color = if (active) MaterialTheme.colorScheme.tertiaryContainer
                                    else kinColors.surfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(CircleShape)
                                        .clickable { eventDateIso = iso }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (active) MaterialTheme.colorScheme.onTertiaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = eventDateIso,
                            onValueChange = { eventDateIso = it.take(10) },
                            label = { Text("YYYY-MM-DD") },
                            placeholder = { Text(todayIso) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("memory_date_input")
                        )

                        AnimatedVisibility(visible = liveTithi.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Panchanga: $liveTithi",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // 5. PRIVATE / PEOPLE (GROUPED PEOPLE)
                    MemorySectionCard(
                        icon = if (isPrivate) Icons.Rounded.Lock else Icons.Rounded.Groups,
                        title = "Who Can See",
                        badgeText = if (isPrivate) "PRIVATE" else "${selectedTagIds.size} PEOPLE",
                        badgeAccent = isPrivate || selectedTagIds.isNotEmpty()
                    ) {
                        // Private vs People (Grouped) Segmented Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isPrivate) MaterialTheme.colorScheme.primary
                                else kinColors.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (isPrivate) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        isPrivate = true
                                        selectedCircleId = ""
                                    }
                                    .testTag("memory_visibility_private")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = if (isPrivate) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Private",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isPrivate) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (!isPrivate) MaterialTheme.colorScheme.primary
                                else kinColors.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (!isPrivate) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { isPrivate = false }
                                    .testTag("memory_visibility_people")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = if (!isPrivate) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "People",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (!isPrivate) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (isPrivate) {
                            Text(
                                text = "Only visible to you in your personal archive.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            // Saved Family Circles (if any exist)
                            if (sharingCircles.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "SAVED GROUPS",
                                        style = KinRootMonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        sharingCircles.forEach { circle ->
                                            val active = selectedCircleId == circle.id
                                            Surface(
                                                shape = CircleShape,
                                                color = if (active) MaterialTheme.colorScheme.tertiaryContainer
                                                else kinColors.surfaceContainerLow,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (active) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 38.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        if (active) {
                                                            selectedCircleId = ""
                                                        } else {
                                                            selectedCircleId = circle.id
                                                            circle.personIds.forEach { pid ->
                                                                if (pid !in selectedTagIds) selectedTagIds.add(pid)
                                                            }
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Groups,
                                                        contentDescription = null,
                                                        tint = if (active) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = "${circle.name} (${circle.personIds.size})",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = if (active) MaterialTheme.colorScheme.onTertiaryContainer
                                                        else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (persons.size > 8) {
                                OutlinedTextField(
                                    value = peopleSearch,
                                    onValueChange = { peopleSearch = it },
                                    placeholder = { Text("Search people or groups...") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (peopleSearch.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { peopleSearch = "" }) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Clear search",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    } else null,
                                    singleLine = true,
                                    shape = CircleShape,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Grouped People by Generation (with one-tap group toggle!)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                filteredGenerationGroups.forEach { group ->
                                    val allInGroupSelected = group.members.isNotEmpty() &&
                                        group.members.all { it.id in selectedTagIds }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = kinColors.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${group.title} (${group.members.size})",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (allInGroupSelected) MaterialTheme.colorScheme.primary
                                                    else kinColors.surfaceContainerLowest,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (allInGroupSelected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outlineVariant
                                                    ),
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            if (allInGroupSelected) {
                                                                group.members.forEach { selectedTagIds.remove(it.id) }
                                                            } else {
                                                                group.members.forEach { m ->
                                                                    if (m.id !in selectedTagIds) selectedTagIds.add(m.id)
                                                                }
                                                            }
                                                        }
                                                        .testTag("memory_group_toggle_${group.id}")
                                                ) {
                                                    Text(
                                                        text = if (allInGroupSelected) "All selected" else "Select all",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = if (allInGroupSelected) MaterialTheme.colorScheme.onPrimary
                                                        else MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }

                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                group.members.forEach { person ->
                                                    val tagged = person.id in selectedTagIds
                                                    val bmp = remember(person.avatarThumbBase64) {
                                                        MediaUtils.decodeBase64Image(person.avatarThumbBase64)
                                                    }
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (tagged) MaterialTheme.colorScheme.primary
                                                        else kinColors.surfaceContainerLowest,
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (tagged) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.outlineVariant
                                                        ),
                                                        modifier = Modifier
                                                            .heightIn(min = 38.dp)
                                                            .clip(CircleShape)
                                                            .clickable {
                                                                if (tagged) selectedTagIds.remove(person.id)
                                                                else selectedTagIds.add(person.id)
                                                            }
                                                            .testTag("memory_tag_person_${person.id}")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            MemberAvatar(
                                                                gender = Gender.fromRaw(person.gender),
                                                                avatarBitmap = bmp,
                                                                contentDescription = "${person.fullName} portrait",
                                                                size = 22.dp,
                                                                borderWidth = 1.5.dp
                                                            )
                                                            Text(
                                                                text = person.fullName.substringBefore(" "),
                                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                                color = if (tagged) MaterialTheme.colorScheme.onPrimary
                                                                else MaterialTheme.colorScheme.onSurface
                                                            )
                                                            if (tagged) {
                                                                Icon(
                                                                    Icons.Rounded.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                                    modifier = Modifier.size(13.dp)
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
                        }
                    }
                }

                // Sticky Action Footer
                ComposerModalFooter(
                    confirmLabel = if (isEdit) "Save Changes" else "Save Memory",
                    confirmEnabled = canSave,
                    confirmTestTag = "save_memory_confirm_button",
                    onCancel = onDismiss,
                    onConfirm = {
                        val trimmedDesc = description.trim()
                        val firstLine = trimmedDesc.lineSequence().firstOrNull()?.trim().orEmpty()
                        val derivedTitle = when {
                            firstLine.isNotBlank() && firstLine.length <= 72 -> firstLine
                            firstLine.isNotBlank() -> firstLine.take(69).trimEnd() + "..."
                            else -> "${category.label} · ${eventDateIso.ifBlank { todayIso }}"
                        }.take(120)
                        val derivedCaption = if (trimmedDesc.equals(derivedTitle, ignoreCase = true)) "" else trimmedDesc.take(500)
                        val effectiveCircleId = if (isPrivate) MEMORY_VISIBILITY_PRIVATE else selectedCircleId
                        val effectiveTags = if (isPrivate) emptyList() else selectedTagIds.toList()
                        onConfirm(
                            derivedTitle,
                            derivedCaption,
                            category,
                            eventDateIso,
                            photoBase64,
                            effectiveTags,
                            effectiveCircleId
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun VoiceStoryComposerDialog(
    persons: List<PersonNode>,
    initialStory: VoiceStory? = null,
    isEditMode: Boolean = false,
    audioManager: VoiceAudioManager,
    onSaveNewStory: (
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) -> Unit,
    onAttachToExisting: (
        story: VoiceStory,
        storyTitle: String,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) -> Unit,
    onUpdateExisting: (
        story: VoiceStory,
        subject: PersonNode,
        promptText: String,
        storyTitle: String,
        status: StoryStatus,
        durationSec: Long,
        audioBase64: String,
        transcriptNote: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val kinColors = LocalKinRootColors.current
    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = memoryFormFieldColors()

    val isAnsweringPrompt = initialStory != null && !isEditMode
    val isCreatingNew = initialStory == null

    var selectedPerson by remember {
        mutableStateOf(
            persons.firstOrNull { it.id == initialStory?.subjectPersonId } ?: persons.first()
        )
    }
    var personSearch by remember { mutableStateOf("") }
    var promptText by remember {
        mutableStateOf(initialStory?.promptText ?: storyPromptTemplates.first().question)
    }
    var storyTitle by remember { mutableStateOf(initialStory?.storyTitle.orEmpty()) }
    var transcriptNote by remember { mutableStateOf(initialStory?.transcriptNote.orEmpty()) }

    // Mode toggle for new stories: true = Record Voice Now, false = Ask an Elder Prompt
    var recordNowMode by remember {
        mutableStateOf(
            when {
                isAnsweringPrompt -> true
                isEditMode -> StoryStatus.fromRaw(initialStory?.status) == StoryStatus.RECORDED
                else -> true
            }
        )
    }

    var isRecording by remember { mutableStateOf(false) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var ampLevel by remember { mutableFloatStateOf(0.15f) }
    var recordedAudioB64 by remember {
        mutableStateOf(if (isEditMode) initialStory?.audioBase64.orEmpty() else "")
    }
    var recordedDuration by remember {
        mutableLongStateOf(if (isEditMode) initialStory?.durationSec ?: 0L else 0L)
    }
    var permissionDeniedMsg by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMsg = null
            if (isPreviewPlaying) {
                audioManager.stopPlayback()
                isPreviewPlaying = false
            }
            if (audioManager.startRecording()) {
                isRecording = true
                elapsedSec = 0
            }
        } else {
            permissionDeniedMsg = "Microphone permission is needed to record. You can switch to 'Ask Later' to send a written prompt."
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecording) audioManager.cancelRecording()
            if (isPreviewPlaying) audioManager.stopPlayback()
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        var tick = 0
        while (isRecording) {
            delay(160)
            ampLevel = audioManager.currentAmplitudeNormalized()
            tick++
            if (tick % 6 == 0) {
                if (elapsedSec < 45) {
                    elapsedSec++
                } else {
                    val result = audioManager.stopRecording()
                    isRecording = false
                    if (result != null) {
                        recordedAudioB64 = result.first
                        recordedDuration = result.second
                    }
                }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "micPulseScale"
    )

    val filteredPersons = remember(persons, personSearch) {
        val q = personSearch.trim().lowercase()
        if (q.isEmpty()) persons
        else persons.filter {
            it.fullName.lowercase().contains(q) || it.nickname.lowercase().contains(q)
        }
    }

    val autoTitleFallback = remember(storyTitle, promptText, selectedPerson) {
        storyTitle.trim().ifBlank {
            if (promptText.isNotBlank()) promptText.trim().take(48)
            else "${selectedPerson.fullName.substringBefore(" ")}'s Story"
        }
    }

    val canConfirm = !isRecording && promptText.trim().isNotBlank() && when {
        isAnsweringPrompt -> recordedAudioB64.isNotBlank()
        else -> true
    }

    val confirmLabel = when {
        isEditMode -> "Save Changes"
        isAnsweringPrompt -> "Attach Recording"
        recordedAudioB64.isNotBlank() -> "Preserve Voice Story"
        else -> "Send Elder Prompt"
    }

    fun cleanupAndDismiss() {
        if (isRecording) audioManager.cancelRecording()
        if (isPreviewPlaying) audioManager.stopPlayback()
        onDismiss()
    }

    Dialog(
        onDismissRequest = ::cleanupAndDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .heightIn(max = 740.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Sticky Header
                ComposerModalHeader(
                    icon = when {
                        isEditMode -> Icons.Rounded.Edit
                        isAnsweringPrompt -> Icons.Rounded.Mic
                        else -> Icons.Rounded.GraphicEq
                    },
                    eyebrow = when {
                        isEditMode -> "EDIT VOICE STORY"
                        isAnsweringPrompt -> "ANSWER PROMPT"
                        else -> "ORAL HISTORY STUDIO"
                    },
                    title = when {
                        isEditMode -> "Update Voice Story"
                        isAnsweringPrompt -> "Record for ${initialStory?.subjectPersonName?.substringBefore(" ").orEmpty()}"
                        else -> "Capture a Family Voice"
                    },
                    onClose = ::cleanupAndDismiss
                )

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Mode Toggle when creating new story
                    if (isCreatingNew) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StudioModePill(
                                selected = recordNowMode,
                                icon = Icons.Rounded.Mic,
                                label = "Record Now",
                                onClick = { recordNowMode = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("story_mode_record_now")
                            )
                            StudioModePill(
                                selected = !recordNowMode,
                                icon = Icons.Rounded.QuestionAnswer,
                                label = "Ask Later",
                                onClick = {
                                    if (!isRecording) recordNowMode = false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("story_mode_ask_later")
                            )
                        }
                    }

                    // 1. LIVE VOICE RECORDER & PREVIEW STUDIO CARD
                    AnimatedVisibility(visible = recordNowMode || isAnsweringPrompt || isEditMode) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = kinColors.surfaceContainerLowest,
                            border = BorderStroke(
                                width = if (isRecording) 2.dp else 1.dp,
                                color = if (isRecording) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                if (isRecording) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                                kinColors.surfaceContainerLowest
                                            )
                                        )
                                    )
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Top Studio Status Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when {
                                            isRecording -> "RECORDING LIVE"
                                            recordedAudioB64.isNotBlank() -> "AUDIO READY"
                                            else -> "VOICE STUDIO"
                                        },
                                        style = KinRootMonoStyle,
                                        color = if (isRecording) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = kinColors.surfaceContainerLow
                                    ) {
                                        val timerText = when {
                                            isRecording -> String.format(Locale.US, "00:%02d / 00:45", elapsedSec)
                                            recordedAudioB64.isNotBlank() -> "${recordedDuration.coerceAtLeast(1L)}s CLIP"
                                            else -> "MAX 45s"
                                        }
                                        Text(
                                            text = timerText,
                                            style = KinRootMonoSmallStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (isRecording) {
                                    // Live 16-bar Responsive Equalizer
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.height(42.dp)
                                    ) {
                                        repeat(16) { i ->
                                            val waveWeight = ((i * 5 + 3) % 7 + 2) / 8f
                                            val barH = (8f + ampLevel * 32f * waveWeight).dp
                                            Box(
                                                modifier = Modifier
                                                    .width(5.dp)
                                                    .height(barH)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.error)
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { (elapsedSec / 45f).coerceIn(0f, 1f) },
                                        color = MaterialTheme.colorScheme.error,
                                        trackColor = MaterialTheme.colorScheme.errorContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(CircleShape)
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.error,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .size(68.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .clickable {
                                                val result = audioManager.stopRecording()
                                                isRecording = false
                                                if (result != null) {
                                                    recordedAudioB64 = result.first
                                                    recordedDuration = result.second
                                                }
                                            }
                                            .testTag("stop_voice_record_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Stop,
                                                contentDescription = "Stop recording",
                                                tint = MaterialTheme.colorScheme.onError,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Tap to finish clip",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else if (recordedAudioB64.isNotBlank()) {
                                    // Built-in Audio Preview Player + Re-record / Clear
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    if (isPreviewPlaying) {
                                                        audioManager.stopPlayback()
                                                        isPreviewPlaying = false
                                                    } else {
                                                        val ok = audioManager.playBase64Audio(recordedAudioB64) {
                                                            isPreviewPlaying = false
                                                        }
                                                        isPreviewPlaying = ok
                                                    }
                                                }
                                                .testTag("preview_voice_clip_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isPreviewPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (isPreviewPlaying) "Stop preview" else "Play preview",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isPreviewPlaying) "Playing preview..." else "Voice clip ready",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Tap play to listen before saving",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (isPreviewPlaying) {
                                                    audioManager.stopPlayback()
                                                    isPreviewPlaying = false
                                                }
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    if (audioManager.startRecording()) {
                                                        isRecording = true
                                                        elapsedSec = 0
                                                    }
                                                } else {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .testTag("start_voice_record_button")
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Re-record", style = MaterialTheme.typography.labelLarge)
                                        }
                                        if (!isAnsweringPrompt) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (isPreviewPlaying) {
                                                        audioManager.stopPlayback()
                                                        isPreviewPlaying = false
                                                    }
                                                    recordedAudioB64 = ""
                                                    recordedDuration = 0L
                                                },
                                                shape = CircleShape,
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = MaterialTheme.colorScheme.error
                                                ),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .heightIn(min = 44.dp)
                                                    .testTag("clear_voice_clip_button")
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear audio", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Clear", style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                } else {
                                    // Idle Tap-to-Record Inviting Mic Orb
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    if (audioManager.startRecording()) {
                                                        isRecording = true
                                                        elapsedSec = 0
                                                    }
                                                } else {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            }
                                            .testTag("start_voice_record_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Mic,
                                                contentDescription = "Start recording",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Tap mic to record a voice memory",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                if (permissionDeniedMsg != null) {
                                    Text(
                                        text = permissionDeniedMsg.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // 2. WHO & PROMPT CARD (shown when creating or editing)
                    if (!isAnsweringPrompt) {
                        MemorySectionCard(
                            icon = Icons.Rounded.RecordVoiceOver,
                            title = "Who & Prompt",
                            badgeText = "REQUIRED",
                            badgeAccent = true
                        ) {
                            // Subject Picker
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "STORY SUBJECT",
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (persons.size > 8) {
                                    OutlinedTextField(
                                        value = personSearch,
                                        onValueChange = { personSearch = it },
                                        placeholder = { Text("Find relative...") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        singleLine = true,
                                        shape = CircleShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    filteredPersons.take(28).forEach { person ->
                                        val picked = selectedPerson.id == person.id
                                        val bmp = remember(person.avatarThumbBase64) {
                                            MediaUtils.decodeBase64Image(person.avatarThumbBase64)
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = if (picked) MaterialTheme.colorScheme.primary
                                            else kinColors.surfaceContainerLow,
                                            border = BorderStroke(
                                                1.dp,
                                                if (picked) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(CircleShape)
                                                .clickable { selectedPerson = person }
                                                .testTag("story_subject_${person.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                MemberAvatar(
                                                    gender = Gender.fromRaw(person.gender),
                                                    avatarBitmap = bmp,
                                                    contentDescription = "${person.fullName} portrait",
                                                    size = 24.dp,
                                                    borderWidth = 1.5.dp
                                                )
                                                Text(
                                                    text = person.fullName.substringBefore(" "),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (picked) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Prompt Ideas Row + Shuffle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "PROMPT IDEAS",
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            val currentIdx = storyPromptTemplates.indexOfFirst { it.question == promptText }
                                            val next = storyPromptTemplates[(currentIdx + 1) % storyPromptTemplates.size]
                                            promptText = next.question
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            contentDescription = "Next prompt",
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "Shuffle",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                storyPromptTemplates.forEach { tpl ->
                                    val selected = promptText == tpl.question
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.tertiaryContainer
                                        else kinColors.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { promptText = tpl.question }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = tpl.icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = tpl.shortTitle,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (selected) MaterialTheme.colorScheme.onTertiaryContainer
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = promptText,
                                onValueChange = { promptText = it.take(240) },
                                label = { Text("Prompt Question *") },
                                minLines = 2,
                                maxLines = 3,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("story_prompt_input")
                            )
                        }
                    } else if (initialStory != null) {
                        // Prompt context banner when recording an answer
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "PROMPT QUESTION",
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "\"${initialStory.promptText}\"",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    // 3. TITLE & NOTES CARD
                    MemorySectionCard(
                        icon = Icons.Rounded.EditNote,
                        title = "Title & Notes",
                        badgeText = "OPTIONAL"
                    ) {
                        OutlinedTextField(
                            value = storyTitle,
                            onValueChange = { storyTitle = it.take(120) },
                            label = { Text("Story Title") },
                            placeholder = { Text(autoTitleFallback) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Title,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_title_input")
                        )

                        OutlinedTextField(
                            value = transcriptNote,
                            onValueChange = { transcriptNote = it.take(500) },
                            label = { Text("Written Summary / Transcript") },
                            placeholder = { Text("Jot down highlights, names, or places mentioned") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Notes,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            supportingText = {
                                Text(
                                    text = "${transcriptNote.length}/500",
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_note_input")
                        )
                    }
                }

                // Sticky Action Footer
                ComposerModalFooter(
                    confirmLabel = confirmLabel,
                    confirmEnabled = canConfirm,
                    confirmTestTag = "save_story_confirm_button",
                    onCancel = ::cleanupAndDismiss,
                    onConfirm = {
                        if (isPreviewPlaying) {
                            audioManager.stopPlayback()
                            isPreviewPlaying = false
                        }
                        val finalTitle = storyTitle.trim().ifBlank { autoTitleFallback }
                        val finalStatus = if (recordedAudioB64.isNotBlank()) StoryStatus.RECORDED else StoryStatus.PROMPTED
                        val finalDuration = if (recordedAudioB64.isNotBlank()) recordedDuration.coerceAtLeast(1L) else 0L
                        when {
                            isEditMode && initialStory != null -> onUpdateExisting(
                                initialStory,
                                selectedPerson,
                                promptText,
                                finalTitle,
                                finalStatus,
                                finalDuration,
                                recordedAudioB64,
                                transcriptNote
                            )
                            isAnsweringPrompt && initialStory != null -> onAttachToExisting(
                                initialStory,
                                finalTitle,
                                finalDuration,
                                recordedAudioB64,
                                transcriptNote
                            )
                            else -> onSaveNewStory(
                                selectedPerson,
                                promptText,
                                finalTitle,
                                finalStatus,
                                finalDuration,
                                recordedAudioB64,
                                transcriptNote
                            )
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryDetailLightboxDialog(
    memory: FamilyMemory,
    personById: Map<String, PersonNode>,
    canManage: Boolean,
    onPersonTagClick: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val kinColors = LocalKinRootColors.current
    val bmp = remember(memory.photoThumbBase64) { MediaUtils.decodeBase64Image(memory.photoThumbBase64) }
    val cat = AlbumCategory.fromRaw(memory.albumCategory)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = kinColors.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .heightIn(max = 700.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = memory.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(270.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconForCategory(cat),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(44.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = kinColors.surfaceContainerLowest.copy(alpha = 0.92f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close memory preview",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                                        iconForCategory(cat),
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
                            if (memory.eventDateIso.isNotBlank()) {
                                Text(
                                    text = listOf(memory.eventDateIso, memory.lunarTithi)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = memory.title,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FrauncesFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (memory.caption.isNotBlank()) {
                            Text(
                                text = memory.caption,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (memory.taggedPersonIds.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                memory.taggedPersonIds.forEach { pid ->
                                    val person = personById[pid]
                                    if (person != null) {
                                        val pBmp = remember(person.avatarThumbBase64) {
                                            MediaUtils.decodeBase64Image(person.avatarThumbBase64)
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    onDismiss()
                                                    onPersonTagClick(pid)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                MemberAvatar(
                                                    gender = Gender.fromRaw(person.gender),
                                                    avatarBitmap = pBmp,
                                                    contentDescription = "${person.fullName} portrait",
                                                    size = 22.dp,
                                                    borderWidth = 1.5.dp
                                                )
                                                Text(
                                                    text = person.fullName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (memory.createdByName.isNotBlank()) {
                            Text(
                                text = "Shared by ${memory.createdByName}",
                                style = KinRootMonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (canManage) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEdit,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("lightbox_edit_memory_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit")
                        }
                        Button(
                            onClick = onDelete,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("lightbox_delete_memory_button")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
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
fun DeleteMediaConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FrauncesFontFamily)
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_delete_media_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ComposerModalHeader(
    icon: ImageVector,
    eyebrow: String,
    title: String,
    onClose: () -> Unit
) {
    val kinColors = LocalKinRootColors.current
    Surface(color = kinColors.surfaceContainerLowest) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 10.dp, top = 16.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = eyebrow,
                        style = KinRootMonoSmallStyle,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = FrauncesFontFamily,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(kinColors.surfaceContainerLow),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun ComposerModalFooter(
    confirmLabel: String,
    confirmEnabled: Boolean,
    confirmTestTag: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val kinColors = LocalKinRootColors.current
    Surface(color = kinColors.surfaceContainerLowest) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(0.36f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancel", maxLines = 1)
                }
                Button(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(0.64f)
                        .heightIn(min = 48.dp)
                        .testTag(confirmTestTag)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = confirmLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MemorySectionCard(
    icon: ImageVector,
    title: String,
    badgeText: String? = null,
    badgeAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val kinColors = LocalKinRootColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = kinColors.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (badgeAccent) MaterialTheme.colorScheme.primaryContainer
                            else kinColors.surfaceContainerLow
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (badgeAccent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FrauncesFontFamily,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = if (badgeAccent) MaterialTheme.colorScheme.tertiaryContainer
                        else kinColors.surfaceContainerLow
                    ) {
                        Text(
                            text = badgeText,
                            style = KinRootMonoSmallStyle,
                            color = if (badgeAccent) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun StudioModePill(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kinColors = LocalKinRootColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else kinColors.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun memoryFormFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = LocalKinRootColors.current.surfaceContainerLowest,
    unfocusedContainerColor = LocalKinRootColors.current.surfaceContainerLow,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)
