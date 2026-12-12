package com.example.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MediaUtils
import com.example.domain.AddRelativeRelation
import com.example.domain.CityCatalog
import com.example.domain.DuplicateAndPanchangaEngine
import com.example.domain.DuplicateCandidate
import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.GraphValidationResult
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.UnionEdge
import com.example.domain.VersionConflict
import com.example.ui.components.GenderSelectorSection
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.KinRootMonoSmallStyle
import com.example.ui.theme.KinRootMonoStyle
import com.example.ui.theme.LocalKinRootColors
import kotlinx.coroutines.launch

@Composable
fun AddOrEditPersonDialog(
    modeTitle: String,
    initialPerson: PersonNode?,
    relation: AddRelativeRelation?,
    anchorPerson: PersonNode? = null,
    existingRelatives: List<PersonNode> = emptyList(),
    existingUnions: List<UnionEdge> = emptyList(),
    allowCustomizeRelation: Boolean = false,
    allRelatives: List<PersonNode> = emptyList(),
    onChangeTargetRelation: ((PersonNode, AddRelativeRelation) -> Unit)? = null,
    onCheckDuplicates: (String, Long) -> List<DuplicateCandidate>,
    onLinkExisting: (
        existing: PersonNode,
        coParentFullName: String,
        targetUnionId: String?,
        existingCoParentId: String?
    ) -> Unit,
    onConfirmCreate: (
        fullName: String,
        nickname: String,
        gender: Gender,
        birthYear: Long,
        birthDateIso: String,
        deceased: Boolean,
        deathDateIso: String,
        lunarTithi: String,
        city: String,
        bio: String,
        contactNote: String,
        privacyMode: PrivacyMode,
        avatarThumbBase64: String?,
        anniversaryIso: String,
        coParentFullName: String,
        targetUnionId: String?,
        existingCoParentId: String?
    ) -> Unit,
    onConfirmEdit: (PersonNode) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kinColors = LocalKinRootColors.current
    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = kinRootFormFieldColors()

    val personById = remember(anchorPerson, initialPerson, existingRelatives) {
        (existingRelatives + listOfNotNull(anchorPerson, initialPerson)).associateBy { it.id }
    }
    val anchorGender = anchorPerson?.let { Gender.fromRaw(it.gender) }
    val requiredPartnerGender = anchorGender?.let { GraphCycleValidator.oppositeBiologicalGender(it) }

    val existingParentUnion = remember(anchorPerson, existingUnions) {
        anchorPerson?.let { GraphCycleValidator.parentUnionOf(it.id, existingUnions) }
    }
    val hasCompleteParents = remember(existingParentUnion, personById) {
        existingParentUnion != null && GraphCycleValidator.isCompleteTwoParentUnion(existingParentUnion, personById)
    }
    val missingParentGender = remember(anchorPerson, existingUnions, personById) {
        anchorPerson?.let { GraphCycleValidator.missingParentGenderFor(it.id, existingUnions, personById) }
    }
    val willAutoCreateSecondParent = initialPerson == null &&
        relation == AddRelativeRelation.PARENT &&
        anchorPerson != null &&
        existingParentUnion == null

    val partnerUnions = remember(anchorPerson, existingUnions, personById) {
        anchorPerson?.let { GraphCycleValidator.validPartnerUnionsOf(it.id, existingUnions, personById) }.orEmpty()
    }

    val eligibleOppositeRelatives = remember(anchorPerson, existingRelatives, existingUnions, personById, requiredPartnerGender) {
        if (anchorPerson == null || requiredPartnerGender == null) emptyList()
        else existingRelatives.filter { rel ->
            Gender.fromRaw(rel.gender) == requiredPartnerGender &&
                GraphCycleValidator.validateUnion(anchorPerson.id, rel.id, existingUnions, personById) is GraphValidationResult.Valid
        }
    }

    // Compulsory gender selection: null by default when user must explicitly pick Male or Female.
    // Auto-filled only when editing an existing Male/Female member, adding an opposite-gender Spouse,
    // or completing the single missing parent of a 1-parent union.
    val defaultGender: Gender? = remember(initialPerson, relation, missingParentGender, requiredPartnerGender) {
        when {
            initialPerson != null -> Gender.fromRaw(initialPerson.gender).takeIf { it != Gender.OTHER }
            relation == AddRelativeRelation.PARENT -> missingParentGender
            relation == AddRelativeRelation.SPOUSE -> requiredPartnerGender
            else -> null
        }
    }

    var fullName by remember { mutableStateOf(initialPerson?.fullName.orEmpty()) }
    var nickname by remember { mutableStateOf(initialPerson?.nickname.orEmpty()) }
    var selectedGender by remember(defaultGender, anchorPerson?.id, relation) { mutableStateOf(defaultGender) }
    var birthYearStr by remember { mutableStateOf(initialPerson?.birthYear?.takeIf { it > 0L }?.toString().orEmpty()) }
    var birthDateIso by remember { mutableStateOf(initialPerson?.birthDateIso.orEmpty()) }
    var deceased by remember { mutableStateOf(initialPerson?.deceased ?: false) }
    var deathDateIso by remember { mutableStateOf(initialPerson?.deathDateIso.orEmpty()) }
    var lunarTithi by remember { mutableStateOf(initialPerson?.lunarTithi.orEmpty()) }
    var city by remember { mutableStateOf(initialPerson?.city.orEmpty()) }
    var bio by remember { mutableStateOf(initialPerson?.bio.orEmpty()) }
    var contactNote by remember { mutableStateOf(initialPerson?.contactNote.orEmpty()) }
    var privacyMode by remember { mutableStateOf(PrivacyMode.fromRaw(initialPerson?.privacyMode)) }
    var avatarBase64 by remember { mutableStateOf(initialPerson?.avatarThumbBase64) }
    var anniversaryIso by remember { mutableStateOf("") }

    var coParentFullName by remember { mutableStateOf("") }
    var selectedUnionId by remember(partnerUnions, anchorPerson?.id) { mutableStateOf(partnerUnions.firstOrNull()?.id) }
    var selectedExistingPartnerId by remember(anchorPerson?.id, relation) { mutableStateOf<String?>(null) }
    var anchorSearchQuery by remember { mutableStateOf("") }

    val allowedGenders = remember(initialPerson, relation, missingParentGender, requiredPartnerGender) {
        when {
            initialPerson != null -> listOf(Gender.MALE, Gender.FEMALE)
            relation == AddRelativeRelation.PARENT -> {
                if (missingParentGender != null) listOf(missingParentGender)
                else listOf(Gender.MALE, Gender.FEMALE)
            }
            relation == AddRelativeRelation.SPOUSE -> {
                if (requiredPartnerGender != null) listOf(requiredPartnerGender)
                else emptyList()
            }
            else -> listOf(Gender.MALE, Gender.FEMALE)
        }
    }

    val genderLockedReason = remember(initialPerson, relation, missingParentGender, requiredPartnerGender, anchorPerson, anchorGender) {
        when {
            initialPerson != null -> null
            relation == AddRelativeRelation.PARENT && missingParentGender != null -> {
                val role = if (missingParentGender == Gender.MALE) "Father (Male)" else "Mother (Female)"
                "Auto-selected $role to complete the 1 Male + 1 Female parent union."
            }
            relation == AddRelativeRelation.SPOUSE && requiredPartnerGender != null && anchorPerson != null -> {
                "Auto-selected ${requiredPartnerGender.label} to form a 1 Male + 1 Female partner union with ${anchorPerson.fullName} (${anchorGender?.label})."
            }
            else -> null
        }
    }

    val editGenderValidation = remember(initialPerson, selectedGender, existingUnions, personById) {
        if (initialPerson == null || selectedGender == null) GraphValidationResult.Valid
        else GraphCycleValidator.validateGenderChange(initialPerson, selectedGender!!, existingUnions, personById)
    }

    val duplicates = remember(fullName, birthYearStr, initialPerson) {
        if (initialPerson != null) emptyList()
        else onCheckDuplicates(fullName, birthYearStr.toLongOrNull() ?: 0L)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                avatarBase64 = MediaUtils.compressUriToWebPBase64(
                    context = context,
                    uri = uri,
                    maxDimensionPx = 220,
                    maxBase64Chars = 48_000
                )
            }
        }
    }

    val avatarBmp = remember(avatarBase64) { MediaUtils.decodeBase64Image(avatarBase64) }

    val canConfirm = remember(
        fullName, initialPerson, relation, hasCompleteParents, missingParentGender,
        requiredPartnerGender, selectedGender, partnerUnions, coParentFullName,
        selectedExistingPartnerId, editGenderValidation
    ) {
        val chosen = selectedGender ?: return@remember false
        if (fullName.trim().isBlank()) return@remember false
        if (initialPerson != null) {
            return@remember editGenderValidation is GraphValidationResult.Valid
        }
        when (relation) {
            AddRelativeRelation.PARENT -> {
                !hasCompleteParents &&
                    chosen != Gender.OTHER &&
                    (missingParentGender == null || chosen == missingParentGender)
            }
            AddRelativeRelation.SPOUSE -> {
                requiredPartnerGender != null && chosen == requiredPartnerGender
            }
            AddRelativeRelation.CHILD -> {
                requiredPartnerGender != null &&
                    (partnerUnions.isNotEmpty() || coParentFullName.trim().isNotBlank() || selectedExistingPartnerId != null)
            }
            else -> true
        }
    }

    val confirmButtonLabel = when {
        selectedGender == null -> "Select Gender"
        initialPerson != null -> "Save Changes"
        willAutoCreateSecondParent -> "Create Both Parents"
        relation == AddRelativeRelation.CHILD && partnerUnions.isEmpty() -> "Create Partner & Child"
        else -> "Create Member"
    }

    val headerSubtitle = remember(initialPerson, anchorPerson) {
        when {
            initialPerson != null -> "MEMBER PROFILE"
            anchorPerson != null -> "LINKED TO ${anchorPerson.fullName.uppercase()}"
            else -> "NEW FAMILY MEMBER"
        }
    }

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
                .heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // ── STICKY ELEVATED HEADER ──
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
                                    imageVector = if (initialPerson != null) Icons.Rounded.Edit else Icons.Rounded.PersonAdd,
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
                                    text = headerSubtitle,
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = modeTitle,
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
                                onClick = onDismiss,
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
                                        contentDescription = "Close form",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    }
                }

                // ── SCROLLABLE SECTIONED FORM BODY ──
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // ── CUSTOMIZABLE RELATION & TARGET RELATIVE CARD (Relatives Page "Add Leaf") ──
                    if (allowCustomizeRelation && initialPerson == null && anchorPerson != null && relation != null && onChangeTargetRelation != null) {
                        val anchorCandidates = remember(allRelatives, existingRelatives, anchorPerson, anchorSearchQuery) {
                            val pool = if (allRelatives.isNotEmpty()) allRelatives else (listOf(anchorPerson) + existingRelatives).distinctBy { it.id }
                            val q = anchorSearchQuery.trim().lowercase()
                            if (q.isEmpty()) pool
                            else pool.filter {
                                it.fullName.lowercase().contains(q) || it.nickname.lowercase().contains(q)
                            }
                        }
                        FormSectionCard(
                            icon = Icons.Rounded.GroupAdd,
                            title = "Relationship",
                            badgeText = "${relation.label.uppercase()} OF ${anchorPerson.fullName.substringBefore(" ").uppercase()}",
                            badgeRequired = true
                        ) {
                            // 1. Relation Type Pills
                            Text(
                                text = "RELATION",
                                style = KinRootMonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AddRelativeRelation.entries.forEach { relOption ->
                                    val selected = relation == relOption
                                    val shortLabel = when (relOption) {
                                        AddRelativeRelation.SPOUSE -> "Spouse"
                                        else -> relOption.label
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else kinColors.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .clip(CircleShape)
                                            .clickable { onChangeTargetRelation(anchorPerson, relOption) }
                                            .testTag("select_relation_${relOption.name.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = shortLabel,
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // 2. Target Person ("To Whom") Picker
                            Text(
                                text = "TO WHOM",
                                style = KinRootMonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (allRelatives.size > 6) {
                                OutlinedTextField(
                                    value = anchorSearchQuery,
                                    onValueChange = { anchorSearchQuery = it },
                                    placeholder = { Text("Search relative...") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (anchorSearchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { anchorSearchQuery = "" }) {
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
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("anchor_relative_search_input")
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                anchorCandidates.forEach { candidate ->
                                    val isCurrentAnchor = candidate.id == anchorPerson.id
                                    val bmp = remember(candidate.avatarThumbBase64) {
                                        MediaUtils.decodeBase64Image(candidate.avatarThumbBase64)
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isCurrentAnchor) MaterialTheme.colorScheme.primary
                                        else kinColors.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrentAnchor) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .clip(CircleShape)
                                            .clickable { onChangeTargetRelation(candidate, relation) }
                                            .testTag("select_anchor_${candidate.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            MemberAvatar(
                                                gender = Gender.fromRaw(candidate.gender),
                                                avatarBitmap = bmp,
                                                contentDescription = "${candidate.fullName} portrait",
                                                size = 24.dp,
                                                borderWidth = 1.5.dp
                                            )
                                            Text(
                                                text = candidate.fullName,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isCurrentAnchor) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                            if (isCurrentAnchor) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Blocking Validation Warnings (if any)
                    if (initialPerson == null && anchorPerson != null) {
                        if (relation == AddRelativeRelation.PARENT && hasCompleteParents) {
                            RuleWarningCard(
                                text = "${anchorPerson.fullName} already has both parents (1 Male & 1 Female). No additional biological parent can be added.",
                                tag = "parents_complete_warning"
                            )
                        } else if (relation == AddRelativeRelation.CHILD && requiredPartnerGender == null) {
                            RuleWarningCard(
                                text = "Set ${anchorPerson.fullName}'s gender to Male or Female first. A child must be linked from a 1 Male + 1 Female partner union.",
                                tag = "child_gender_required_warning"
                            )
                        } else if (relation == AddRelativeRelation.SPOUSE && requiredPartnerGender == null) {
                            RuleWarningCard(
                                text = "Set ${anchorPerson.fullName}'s gender to Male or Female before adding a partner.",
                                tag = "spouse_gender_required_warning"
                            )
                        }
                    }
                    if (initialPerson != null && editGenderValidation is GraphValidationResult.Rejected) {
                        RuleWarningCard(
                            text = editGenderValidation.reason,
                            tag = "edit_gender_conflict_warning"
                        )
                    }

                    // ── CARD 1: IDENTITY ──
                    FormSectionCard(
                        icon = Icons.Rounded.Badge,
                        title = "Identity",
                        badgeText = "REQUIRED",
                        badgeRequired = true
                    ) {
                        // Elevated Portrait Picker Tile
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = kinColors.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("pick_avatar_photo_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(60.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (avatarBmp != null || selectedGender != null) {
                                        MemberAvatar(
                                            gender = selectedGender ?: Gender.OTHER,
                                            avatarBitmap = avatarBmp,
                                            contentDescription = if (avatarBmp != null) "Selected portrait" else "Default gender profile icon",
                                            size = 58.dp,
                                            borderWidth = 2.5.dp
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            border = BorderStroke(1.5.dp, kinColors.surfaceContainerLowest),
                                            modifier = Modifier
                                                .size(22.dp)
                                                .align(Alignment.BottomEnd)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.AddAPhoto,
                                                    contentDescription = "Change photo",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(58.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.AddAPhoto,
                                                contentDescription = "Pick portrait photo",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (avatarBmp != null) "Custom Portrait" else "Portrait Photo",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (avatarBmp != null) "Tap to replace photo" else "Tap to add a photo",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (avatarBmp != null) {
                                    TextButton(
                                        onClick = { avatarBase64 = "" },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("clear_avatar_photo_button")
                                    ) {
                                        Text("Reset", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }

                        // Full Name
                        val nameLabel = when {
                            initialPerson == null && relation == AddRelativeRelation.PARENT -> {
                                when (selectedGender) {
                                    Gender.MALE -> "Father's Full Name *"
                                    Gender.FEMALE -> "Mother's Full Name *"
                                    else -> "Parent's Full Name *"
                                }
                            }
                            else -> "Full Name *"
                        }
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text(nameLabel) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("person_fullname_input")
                        )

                        // Nickname
                        OutlinedTextField(
                            value = nickname,
                            onValueChange = { nickname = it },
                            label = { Text("Nickname / Known As") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Tag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Prominent Compulsory Gender Selector (Blue = Male, Pink = Female)
                        if (allowedGenders.isNotEmpty()) {
                            GenderSelectorSection(
                                selectedGender = selectedGender,
                                onSelectGender = { selectedGender = it },
                                allowedGenders = allowedGenders,
                                title = "Gender *",
                                lockedReason = genderLockedReason
                            )
                        }

                        // Contextual Family Rule Cards (Auto-Create Both Parents / Partner Union Link / Spouse Link)
                        if (initialPerson == null && anchorPerson != null) {
                            when (relation) {
                                AddRelativeRelation.PARENT -> {
                                    when {
                                        hasCompleteParents -> Unit
                                        missingParentGender != null -> {
                                            val role = if (missingParentGender == Gender.MALE) "Father (Male)" else "Mother (Female)"
                                            RuleInfoCard(
                                                icon = Icons.Rounded.GroupAdd,
                                                title = "Completing 2-Parent Link",
                                                body = "${anchorPerson.fullName} already has 1 parent. Adding the missing $role completes their 1 Male + 1 Female parent union."
                                            )
                                        }
                                        else -> {
                                            val autoCoGender = selectedGender?.let { GraphCycleValidator.oppositeBiologicalGender(it) }
                                            val autoRole = when (autoCoGender) {
                                                Gender.MALE -> "Father (Male)"
                                                Gender.FEMALE -> "Mother (Female)"
                                                else -> "Other Parent"
                                            }
                                            val autoPlaceholder = autoCoGender?.let {
                                                GraphCycleValidator.defaultCoParentName(anchorPerson.fullName, it)
                                            } ?: "Auto-generated once gender is selected"
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.GroupAdd,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Text(
                                                            text = "Auto-Creating Both Parents",
                                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                    }
                                                    Text(
                                                        text = "Both Father and Mother will be linked together for ${anchorPerson.fullName.substringBefore(" ")}.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                    OutlinedTextField(
                                                        value = coParentFullName,
                                                        onValueChange = { coParentFullName = it },
                                                        label = { Text("$autoRole Name (optional)") },
                                                        placeholder = { Text("Default: $autoPlaceholder") },
                                                        singleLine = true,
                                                        shape = fieldShape,
                                                        colors = fieldColors,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("co_parent_fullname_input")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                AddRelativeRelation.CHILD -> {
                                    when {
                                        requiredPartnerGender == null -> Unit
                                        partnerUnions.isNotEmpty() -> {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Favorite,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                        Text(
                                                            text = if (partnerUnions.size > 1) "Select Parent Couple *"
                                                            else "Parent Couple",
                                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                    }
                                                    if (partnerUnions.size == 1) {
                                                        val u = partnerUnions.first()
                                                        val nameA = personById[u.partnerAId]?.fullName ?: "Parent 1"
                                                        val nameB = personById[u.partnerBId]?.fullName ?: "Parent 2"
                                                        Text(
                                                            text = "$nameA ♥ $nameB",
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.testTag("partner_union_link_label")
                                                        )
                                                    } else {
                                                        Row(
                                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            partnerUnions.forEach { u ->
                                                                val nameA = personById[u.partnerAId]?.fullName?.substringBefore(" ") ?: "P1"
                                                                val nameB = personById[u.partnerBId]?.fullName?.substringBefore(" ") ?: "P2"
                                                                val isSelected = selectedUnionId == u.id
                                                                Surface(
                                                                    shape = CircleShape,
                                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                                    else kinColors.surfaceContainerLowest,
                                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                                                    modifier = Modifier
                                                                        .heightIn(min = 40.dp)
                                                                        .clip(CircleShape)
                                                                        .clickable { selectedUnionId = u.id }
                                                                        .testTag("select_partner_union_${u.id}")
                                                                ) {
                                                                    Box(
                                                                        contentAlignment = Alignment.Center,
                                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                                                    ) {
                                                                        Text(
                                                                            text = "$nameA ♥ $nameB",
                                                                            style = MaterialTheme.typography.labelLarge,
                                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                                            else MaterialTheme.colorScheme.onSurface
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        else -> {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Favorite,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                        Text(
                                                            text = "Co-Parent Required (${requiredPartnerGender.label}) *",
                                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                    }
                                                    Text(
                                                        text = "Add or pick a ${requiredPartnerGender.label} partner for ${anchorPerson.fullName} so this child links from both parents.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
                                                    OutlinedTextField(
                                                        value = coParentFullName,
                                                        onValueChange = {
                                                            coParentFullName = it
                                                            if (it.isNotBlank()) selectedExistingPartnerId = null
                                                        },
                                                        label = { Text("New ${requiredPartnerGender.label} Partner Full Name *") },
                                                        placeholder = { Text("Enter partner's name") },
                                                        singleLine = true,
                                                        shape = fieldShape,
                                                        colors = fieldColors,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("required_partner_name_input")
                                                    )
                                                    if (eligibleOppositeRelatives.isNotEmpty()) {
                                                        Text(
                                                            text = "Or link existing ${requiredPartnerGender.label} relative:",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                        Row(
                                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            eligibleOppositeRelatives.take(12).forEach { rel ->
                                                                val picked = selectedExistingPartnerId == rel.id
                                                                Surface(
                                                                    shape = CircleShape,
                                                                    color = if (picked) MaterialTheme.colorScheme.primary
                                                                    else kinColors.surfaceContainerLowest,
                                                                    border = BorderStroke(
                                                                        1.dp,
                                                                        if (picked) MaterialTheme.colorScheme.primary
                                                                        else MaterialTheme.colorScheme.outline
                                                                    ),
                                                                    modifier = Modifier
                                                                        .heightIn(min = 40.dp)
                                                                        .clip(CircleShape)
                                                                        .clickable {
                                                                            if (picked) {
                                                                                selectedExistingPartnerId = null
                                                                            } else {
                                                                                selectedExistingPartnerId = rel.id
                                                                                coParentFullName = ""
                                                                            }
                                                                        }
                                                                        .testTag("select_existing_coparent_${rel.id}")
                                                                ) {
                                                                    Box(
                                                                        contentAlignment = Alignment.Center,
                                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                                    ) {
                                                                        Text(
                                                                            text = if (picked) "✓ ${rel.fullName}" else rel.fullName,
                                                                            style = MaterialTheme.typography.labelLarge,
                                                                            color = if (picked) MaterialTheme.colorScheme.onPrimary
                                                                            else MaterialTheme.colorScheme.onSurface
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

                                AddRelativeRelation.SIBLING -> {
                                    if (existingParentUnion == null) {
                                        RuleInfoCard(
                                            icon = Icons.Rounded.GroupAdd,
                                            title = "Shared Parents Auto-Created",
                                            body = "Father & Mother will be automatically linked so ${anchorPerson.fullName.substringBefore(" ")} and this sibling share parents."
                                        )
                                    }
                                }

                                else -> Unit
                            }
                        }

                        // Intra-Family Marriage Quick Picker
                        if (initialPerson == null && relation == AddRelativeRelation.SPOUSE && eligibleOppositeRelatives.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Link existing ${requiredPartnerGender?.label ?: ""} relative",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        eligibleOppositeRelatives.take(12).forEach { rel ->
                                            Surface(
                                                shape = CircleShape,
                                                color = kinColors.surfaceContainerLowest,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                                modifier = Modifier
                                                    .heightIn(min = 40.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        onLinkExisting(rel, coParentFullName, selectedUnionId, selectedExistingPartnerId)
                                                    }
                                                    .testTag("link_existing_spouse_${rel.id}")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = rel.fullName,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Pre-Creation Fuzzy Duplicate Check Banner
                        if (duplicates.isNotEmpty() && initialPerson == null) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Possible Duplicate Found",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    duplicates.forEach { cand ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${cand.person.fullName} (${cand.person.birthYear.takeIf { it > 0 } ?: "—"})",
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                                Text(
                                                    text = "${cand.matchReason} · ${(cand.similarityScore * 100).toInt()}%",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onLinkExisting(cand.person, coParentFullName, selectedUnionId, selectedExistingPartnerId)
                                                },
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("link_existing_candidate_button")
                                            ) {
                                                Text("Link")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── CARD 2: MILESTONES & DATES ──
                    FormSectionCard(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Milestones & Dates",
                        badgeText = "OPTIONAL"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = birthYearStr,
                                onValueChange = { birthYearStr = it.filter(Char::isDigit).take(4) },
                                label = { Text("Birth Year") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Cake,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.weight(0.46f)
                            )
                            OutlinedTextField(
                                value = birthDateIso,
                                onValueChange = {
                                    birthDateIso = it.take(10)
                                    if (birthDateIso.length >= 4 && birthYearStr.isBlank()) {
                                        birthYearStr = birthDateIso.take(4).filter(Char::isDigit)
                                    }
                                },
                                label = { Text("Birth Date") },
                                placeholder = { Text("YYYY-MM-DD") },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.weight(0.54f)
                            )
                        }

                        if (relation == AddRelativeRelation.SPOUSE) {
                            OutlinedTextField(
                                value = anniversaryIso,
                                onValueChange = { anniversaryIso = it.take(10) },
                                label = { Text("Wedding Anniversary") },
                                placeholder = { Text("YYYY-MM-DD") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = kinColors.heartRose,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Deceased / Memorial Switch Row
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (deceased) kinColors.deceasedTint.copy(alpha = 0.12f)
                            else kinColors.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (deceased) kinColors.deceasedTint.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { deceased = !deceased }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (deceased) kinColors.deceasedTint.copy(alpha = 0.2f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Spa,
                                        contentDescription = null,
                                        tint = if (deceased) kinColors.deceasedTint
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Deceased Ancestor",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Memorial date, Tithi & co-editing",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = deceased,
                                    onCheckedChange = { deceased = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = kinColors.deceasedTint
                                    )
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = deceased,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = deathDateIso,
                                    onValueChange = {
                                        deathDateIso = it.take(10)
                                        if (deathDateIso.length == 10 && lunarTithi.isBlank()) {
                                            lunarTithi = DuplicateAndPanchangaEngine.computePanchangaTithi(deathDateIso)
                                        }
                                    },
                                    label = { Text("Memorial Date") },
                                    placeholder = { Text("YYYY-MM-DD") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = kinColors.deceasedTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    singleLine = true,
                                    shape = fieldShape,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = lunarTithi,
                                    onValueChange = { lunarTithi = it },
                                    label = { Text("Panchanga Lunar Tithi") },
                                    placeholder = { Text("e.g. Kartika Shukla Ekadashi") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = kinColors.deceasedTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    singleLine = true,
                                    shape = fieldShape,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    // ── CARD 3: PLACE & STORY ──
                    FormSectionCard(
                        icon = Icons.Rounded.LocationOn,
                        title = "Place & Story",
                        badgeText = "OPTIONAL"
                    ) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text("City / Town") },
                            placeholder = { Text("For Relatives Near Me") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CityCatalog.cities.take(8).forEach { opt ->
                                val pickedCity = city.equals(opt.name, ignoreCase = true)
                                Surface(
                                    shape = CircleShape,
                                    color = if (pickedCity) MaterialTheme.colorScheme.primary
                                    else kinColors.surfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        if (pickedCity) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(CircleShape)
                                        .clickable { city = opt.name }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (pickedCity) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Text(
                                            text = opt.name,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (pickedCity) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it.take(500) },
                            label = { Text("Bio & Family Story") },
                            placeholder = { Text("Heritage, profession, or favorite memories") },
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
                                    text = "${bio.length}/500",
                                    style = KinRootMonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // ── CARD 4: CONTACT & PRIVACY ──
                    FormSectionCard(
                        icon = Icons.Rounded.Lock,
                        title = "Contact & Privacy",
                        badgeText = "OPTIONAL"
                    ) {
                        OutlinedTextField(
                            value = contactNote,
                            onValueChange = { contactNote = it.take(80) },
                            label = { Text("Contact Note") },
                            placeholder = { Text("e.g. WhatsApp or call evenings IST") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Phone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "VISIBILITY",
                                style = KinRootMonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PrivacyMode.entries.forEach { pm ->
                                    val selected = privacyMode == pm
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else kinColors.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .clip(CircleShape)
                                            .clickable { privacyMode = pm }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            Text(
                                                text = pm.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                // ── STICKY ELEVATED ACTION FOOTER ──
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
                                onClick = onDismiss,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(0.38f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = {
                                    val chosenGender = selectedGender ?: return@Button
                                    val parsedYear = birthYearStr.toLongOrNull()
                                        ?: birthDateIso.take(4).toLongOrNull()
                                        ?: 0L
                                    val computedTithi = if (deceased && lunarTithi.isBlank() && deathDateIso.length == 10) {
                                        DuplicateAndPanchangaEngine.computePanchangaTithi(deathDateIso)
                                    } else {
                                        lunarTithi
                                    }
                                    if (initialPerson == null) {
                                        onConfirmCreate(
                                            fullName, nickname, chosenGender, parsedYear, birthDateIso,
                                            deceased, deathDateIso, computedTithi, city, bio,
                                            contactNote, privacyMode, avatarBase64, anniversaryIso,
                                            coParentFullName, selectedUnionId, selectedExistingPartnerId
                                        )
                                    } else {
                                        onConfirmEdit(
                                            initialPerson.copy(
                                                fullName = fullName,
                                                nickname = nickname,
                                                gender = chosenGender.name,
                                                birthYear = parsedYear,
                                                birthDateIso = birthDateIso,
                                                deceased = deceased,
                                                deathDateIso = deathDateIso,
                                                lunarTithi = computedTithi,
                                                city = city,
                                                bio = bio,
                                                contactNote = contactNote,
                                                privacyMode = privacyMode.name,
                                                avatarThumbBase64 = avatarBase64
                                            )
                                        )
                                    }
                                },
                                enabled = canConfirm,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(0.62f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_person_confirm_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = confirmButtonLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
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
}

@Composable
private fun FormSectionCard(
    icon: ImageVector,
    title: String,
    badgeText: String? = null,
    badgeRequired: Boolean = false,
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
                            if (badgeRequired) MaterialTheme.colorScheme.primaryContainer
                            else kinColors.surfaceContainerLow
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (badgeRequired) MaterialTheme.colorScheme.primary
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
                        color = if (badgeRequired) MaterialTheme.colorScheme.tertiaryContainer
                        else kinColors.surfaceContainerLow
                    ) {
                        Text(
                            text = badgeText,
                            style = KinRootMonoSmallStyle,
                            color = if (badgeRequired) MaterialTheme.colorScheme.onTertiaryContainer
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
private fun kinRootFormFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = LocalKinRootColors.current.surfaceContainerLowest,
    unfocusedContainerColor = LocalKinRootColors.current.surfaceContainerLow,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun RuleWarningCard(text: String, tag: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun RuleInfoCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
fun MergeDuplicateDialog(
    primaryPerson: PersonNode,
    candidates: List<PersonNode>,
    onConfirmMerge: (PersonNode) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDuplicate by remember { mutableStateOf<PersonNode?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge Duplicate into ${primaryPerson.fullName}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Select a duplicate profile to fold into ${primaryPerson.fullName}. All unions and links will atomically transfer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (candidates.isEmpty()) {
                    Text("No other profiles available to merge.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    candidates.forEach { cand ->
                        val selected = selectedDuplicate?.id == cand.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedDuplicate = cand }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(cand.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = listOfNotNull(
                                        cand.birthYear.takeIf { it > 0 }?.let { "b. $it" },
                                        cand.city.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ").ifBlank { "Unclaimed node" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedDuplicate?.let(onConfirmMerge) },
                enabled = selectedDuplicate != null
            ) {
                Text("Atomic Merge")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun VersionConflictDialog(
    conflict: VersionConflict,
    onKeepMine: () -> Unit,
    onUseLatest: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onUseLatest,
        title = { Text("409 Version Conflict Detected") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Another family member updated ${conflict.serverLatest.fullName} (v${conflict.serverLatest.rowVersion}) while you were editing.",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Your Changes", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("${conflict.localDraft.fullName} · ${conflict.localDraft.city}", style = MaterialTheme.typography.bodySmall)
                        Text(conflict.localDraft.bio.take(120), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Latest Saved Version (v${conflict.serverLatest.rowVersion})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("${conflict.serverLatest.fullName} · ${conflict.serverLatest.city}", style = MaterialTheme.typography.bodySmall)
                        Text(conflict.serverLatest.bio.take(120), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onKeepMine) { Text("Override with Mine") }
        },
        dismissButton = {
            OutlinedButton(onClick = onUseLatest) { Text("Keep Latest") }
        }
    )
}

@Composable
fun DeletePersonConfirmDialog(
    person: PersonNode,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${person.fullName}?") },
        text = {
            Text(
                text = "This permanently removes ${person.fullName} from the family tree and cleans up their union links. Surviving family members and children will remain in the tree.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_person_button")
            ) {
                Text("Delete Member")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_person_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
