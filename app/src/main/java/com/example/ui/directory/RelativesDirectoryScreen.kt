package com.example.ui.directory

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MediaUtils
import com.example.domain.CircularTreeLayoutEngine
import com.example.domain.KinshipResult
import com.example.domain.PersonNode
import com.example.domain.UnionEdge
import com.example.ui.KinRootUiState
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.KinRootMonoStyle
import com.example.ui.theme.LocalKinRootColors
import com.example.ui.theme.NarasannaBranchPalette
import java.util.Locale
import kotlin.math.abs

private sealed interface DirectoryFilter {
    data object All : DirectoryFilter
    data class Generation(val gen: Int) : DirectoryFilter
    data object Living : DirectoryFilter
}

private data class GenerationSection(
    val generation: Int,
    val title: String,
    val isCurrentUserGen: Boolean,
    val isRootGen: Boolean,
    val members: List<PersonNode>
)

@Composable
fun RelativesDirectoryScreen(
    state: KinRootUiState,
    onSelectPersonOnTree: (String) -> Unit,
    onAddLeaf: (() -> Unit)? = null,
    bottomContentPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme

    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var filtersExpanded by remember { mutableStateOf(true) }
    var activeFilter by remember { mutableStateOf<DirectoryFilter>(DirectoryFilter.All) }

    // Compute accurate 1-based generations & branch color index for ALL relatives (including collapsed branches)
    val circularMeta = remember(state.persons, state.unions) {
        CircularTreeLayoutEngine.computeLayout(state.persons, state.unions)
    }

    val generationByPersonId = remember(state.persons, circularMeta, state.layout) {
        buildMap<String, Int> {
            state.persons.forEach { person ->
                val gen = circularMeta.nodesById[person.id]?.generationNumber
                    ?: state.layout.nodes[person.id]?.let { it.generation + 1 }
                    ?: (person.generationHint.toInt() + 1).coerceAtLeast(1)
                put(person.id, gen.coerceAtLeast(1))
            }
        }
    }

    val branchColorIdxByPersonId = remember(state.persons, circularMeta) {
        buildMap<String, Int> {
            state.persons.forEach { person ->
                val idx = circularMeta.nodesById[person.id]?.branchColorIndex
                    ?: (abs(person.id.hashCode()) % NarasannaBranchPalette.size)
                put(person.id, idx)
            }
        }
    }

    val descendantCounts = remember(state.persons, state.unions) {
        computeDescendantCounts(state.persons, state.unions)
    }

    val availableGenerations = remember(generationByPersonId) {
        generationByPersonId.values.distinct().sorted()
    }
    val totalGenerationCount = availableGenerations.size
    val myGeneration = state.mePersonId?.let { generationByPersonId[it] }

    // Reset generation filter gracefully if user switches to a tree with fewer generations
    val effectiveFilter = when (val f = activeFilter) {
        is DirectoryFilter.Generation -> if (f.gen in availableGenerations) f else DirectoryFilter.All
        else -> f
    }

    val filteredPersons = remember(
        state.persons,
        state.kinshipMap,
        generationByPersonId,
        query,
        effectiveFilter
    ) {
        val q = query.trim().lowercase(Locale.US)
        state.persons.filter { person ->
            val gen = generationByPersonId[person.id] ?: 1
            val kin = state.kinshipMap[person.id]

            val matchesFilter = when (effectiveFilter) {
                DirectoryFilter.All -> true
                is DirectoryFilter.Generation -> gen == effectiveFilter.gen
                DirectoryFilter.Living -> !person.deceased
            }

            val matchesQuery = q.isBlank() ||
                person.fullName.lowercase(Locale.US).contains(q) ||
                person.nickname.lowercase(Locale.US).contains(q) ||
                person.city.lowercase(Locale.US).contains(q) ||
                "gen $gen".contains(q) ||
                (kin?.formattedTerm?.lowercase(Locale.US)?.contains(q) == true) ||
                (kin?.englishFallback?.lowercase(Locale.US)?.contains(q) == true) ||
                (kin?.secondaryEnglishFallback?.lowercase(Locale.US)?.contains(q) == true)

            matchesFilter && matchesQuery
        }
    }

    val generationSections = remember(
        filteredPersons,
        generationByPersonId,
        state.kinshipMap,
        myGeneration
    ) {
        filteredPersons
            .groupBy { generationByPersonId[it.id] ?: 1 }
            .entries
            .sortedByDescending { it.key }
            .map { (gen, members) ->
                val sortedMembers = members.sortedWith(
                    compareBy<PersonNode> { state.kinshipMap[it.id]?.hopDistance ?: 99 }
                        .thenBy { it.fullName.lowercase(Locale.US) }
                )
                GenerationSection(
                    generation = gen,
                    title = generationSectionTitle(gen = gen, myGen = myGeneration),
                    isCurrentUserGen = myGeneration != null && gen == myGeneration,
                    isRootGen = gen == 1,
                    members = sortedMembers
                )
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(
                start = 14.dp,
                top = 12.dp,
                end = 14.dp,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Floating App Shell Header Card
            item(key = "header_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = semanticColors.surfaceContainerLowest,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("relatives_header_card")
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
                                .background(colorScheme.tertiaryContainer.copy(alpha = 0.70f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Eco,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Relatives",
                                style = MaterialTheme.typography.headlineMedium,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val genLabel = if (totalGenerationCount == 1) "1 GENERATION" else "$totalGenerationCount GENERATIONS"
                            Text(
                                text = "$genLabel · ${filteredPersons.size} SHOWN",
                                style = KinRootMonoStyle,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (onAddLeaf != null && state.persons.isNotEmpty()) {
                            Button(
                                onClick = onAddLeaf,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("directory_add_leaf_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Spa,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Add leaf",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 2. Searchbar with Integrated Filter Trigger + Collapsible Filter Strip
            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = semanticColors.surfaceContainerLowest,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (searchFocused) colorScheme.primary else colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )

                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = "Search name or relation...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { searchFocused = it.isFocused }
                                        .testTag("directory_search_input")
                                )
                            }

                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (filtersExpanded || effectiveFilter != DirectoryFilter.All) {
                                    colorScheme.tertiaryContainer
                                } else {
                                    semanticColors.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { filtersExpanded = !filtersExpanded }
                                    .testTag("directory_toggle_filters_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = if (filtersExpanded) "Hide filters" else "Show filters",
                                        tint = if (filtersExpanded || effectiveFilter != DirectoryFilter.All) {
                                            colorScheme.onTertiaryContainer
                                        } else {
                                            colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Filters",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (filtersExpanded || effectiveFilter != DirectoryFilter.All) {
                                            colorScheme.onTertiaryContainer
                                        } else {
                                            colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = filtersExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GenerationFilterChip(
                                label = "All",
                                selected = effectiveFilter == DirectoryFilter.All,
                                onClick = { activeFilter = DirectoryFilter.All },
                                testTag = "directory_filter_all"
                            )
                            availableGenerations.forEach { gen ->
                                GenerationFilterChip(
                                    label = "Gen $gen",
                                    selected = effectiveFilter == DirectoryFilter.Generation(gen),
                                    onClick = { activeFilter = DirectoryFilter.Generation(gen) },
                                    testTag = "directory_filter_gen_$gen"
                                )
                            }
                            GenerationFilterChip(
                                label = "Living",
                                selected = effectiveFilter == DirectoryFilter.Living,
                                onClick = { activeFilter = DirectoryFilter.Living },
                                testTag = "directory_filter_living"
                            )
                        }
                    }
                }
            }

            // 3. Generation-Grouped Sections or Clean Empty State
            if (generationSections.isEmpty()) {
                item(key = "empty_state") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = semanticColors.surfaceContainerLowest,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Eco,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "No matching relatives",
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = "Try clearing your search or selecting another generation filter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                generationSections.forEach { section ->
                    item(key = "gen_header_${section.generation}") {
                        GenerationGroupHeader(
                            title = section.title,
                            generation = section.generation,
                            isCurrentUserGen = section.isCurrentUserGen,
                            isRootGen = section.isRootGen
                        )
                    }

                    items(
                        items = section.members,
                        key = { "rel_row_${section.generation}_${it.id}" }
                    ) { person ->
                        val branchColorIdx = branchColorIdxByPersonId[person.id] ?: 0
                        val branchColor = NarasannaBranchPalette[branchColorIdx % NarasannaBranchPalette.size]
                        val subtitle = buildRelativeSubtitle(
                            person = person,
                            kinship = state.kinshipMap[person.id],
                            isRootGen = section.isRootGen,
                            descendantCount = descendantCounts[person.id] ?: 0,
                            totalBranches = circularMeta.branchArcs.size
                        )
                        RelativeGenerationRow(
                            person = person,
                            subtitle = subtitle,
                            isRootGen = section.isRootGen,
                            branchRingColor = branchColor,
                            onClick = { onSelectPersonOnTree(person.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenerationFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (selected) colorScheme.primary else semanticColors.surfaceContainerLowest,
        border = if (selected) null else BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun GenerationGroupHeader(
    title: String,
    generation: Int,
    isCurrentUserGen: Boolean,
    isRootGen: Boolean
) {
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme

    val badgeBg = when {
        isCurrentUserGen -> colorScheme.tertiaryContainer.copy(alpha = 0.65f)
        isRootGen -> colorScheme.secondaryContainer.copy(alpha = 0.72f)
        else -> semanticColors.surfaceContainer
    }
    val badgeFg = when {
        isCurrentUserGen -> colorScheme.primary
        isRootGen -> colorScheme.secondary
        else -> colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = colorScheme.onSurface
        )
        Surface(
            shape = CircleShape,
            color = badgeBg
        ) {
            Text(
                text = "GEN $generation",
                style = KinRootMonoStyle,
                color = badgeFg,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun RelativeGenerationRow(
    person: PersonNode,
    subtitle: String,
    isRootGen: Boolean,
    branchRingColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val semanticColors = LocalKinRootColors.current
    val colorScheme = MaterialTheme.colorScheme
    val avatarBitmap = remember(person.avatarThumbBase64) {
        MediaUtils.decodeBase64Image(person.avatarThumbBase64)
    }
    val monogram = remember(person.fullName) {
        person.fullName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semanticColors.surfaceContainerLowest,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("relative_row_${person.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap,
                    contentDescription = person.fullName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(width = 2.dp, color = branchRingColor, shape = CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isRootGen) colorScheme.secondaryContainer
                            else colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = monogram,
                        fontFamily = FrauncesFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = if (isRootGen) colorScheme.onSecondaryContainer else colorScheme.primary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "View ${person.fullName} on tree",
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun generationSectionTitle(gen: Int, myGen: Int?): String {
    if (gen == 1) return "Family Roots"
    if (myGen == null) {
        return when (gen) {
            2 -> "Second Generation"
            3 -> "Third Generation"
            4 -> "Fourth Generation"
            else -> "Generation $gen"
        }
    }
    return when (gen - myGen) {
        0 -> "Your Generation"
        -1 -> "Parents & Elders"
        -2 -> "Grandparents"
        -3 -> "Great-Grandparents"
        1 -> "Children & Next Gen"
        2 -> "Grandchildren"
        else -> if (gen < myGen) "Earlier Ancestors" else "Youngest Generation"
    }
}

private fun buildRelativeSubtitle(
    person: PersonNode,
    kinship: KinshipResult?,
    isRootGen: Boolean,
    descendantCount: Int,
    totalBranches: Int
): String {
    val parts = mutableListOf<String>()
    val relation = kinship?.formattedTerm?.takeIf { it.isNotBlank() }
        ?: kinship?.englishFallback?.takeIf { it.isNotBlank() }
    if (relation != null) {
        parts.add(relation)
    }

    when {
        isRootGen && totalBranches > 1 && descendantCount > 0 -> {
            parts.add("Root of $totalBranches branches")
        }
        person.city.isNotBlank() -> {
            parts.add(person.city)
        }
        descendantCount >= 3 -> {
            parts.add("$descendantCount descendants")
        }
        person.birthYear > 0L -> {
            parts.add("b. ${person.birthYear}")
        }
    }

    return parts.joinToString(" · ")
}

private fun computeDescendantCounts(
    persons: List<PersonNode>,
    unions: List<UnionEdge>
): Map<String, Int> {
    val validIds = persons.map { it.id }.toSet()
    val childrenByParent = mutableMapOf<String, MutableSet<String>>()
    for (u in unions) {
        val validKids = u.childIds.filter { it in validIds }
        if (validKids.isEmpty()) continue
        if (u.partnerAId in validIds) {
            childrenByParent.getOrPut(u.partnerAId) { mutableSetOf() }.addAll(validKids)
        }
        if (u.partnerBId in validIds) {
            childrenByParent.getOrPut(u.partnerBId) { mutableSetOf() }.addAll(validKids)
        }
    }

    val counts = mutableMapOf<String, Int>()
    for (p in persons) {
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        childrenByParent[p.id]?.forEach { kid ->
            if (visited.add(kid)) queue.add(kid)
        }
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            childrenByParent[curr]?.forEach { kid ->
                if (visited.add(kid)) queue.add(kid)
            }
        }
        counts[p.id] = visited.size
    }
    return counts
}
