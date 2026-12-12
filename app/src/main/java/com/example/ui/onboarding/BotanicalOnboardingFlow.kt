package com.example.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Nature
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.BranchAjjappa
import com.example.ui.theme.BranchKenchappa
import com.example.ui.theme.BranchSiddappa
import com.example.ui.theme.CedarBarkSecondary
import com.example.ui.theme.KinRootMonoStyle
import com.example.ui.theme.LocalKinRootColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 3-Step Botanical "Plant Your Living Tree" onboarding flow:
 * Step 1: Plant your first leaf (self name)
 * Step 2: Add your parents (father & mother names)
 * Step 3: Your first family tree preview with animated cedar stem & sprouting leaves
 */
@Composable
fun BotanicalOnboardingFlow(
    initialSelfName: String = "",
    onCompleteTree: (selfName: String, fatherName: String, motherName: String) -> Unit,
    onSkipToTree: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var selfName by rememberSaveable {
        mutableStateOf(
            initialSelfName.takeUnless {
                it.equals("Guest Explorer", ignoreCase = true) ||
                    it.equals("Family Member", ignoreCase = true)
            }.orEmpty()
        )
    }
    var fatherName by rememberSaveable { mutableStateOf("") }
    var motherName by rememberSaveable { mutableStateOf("") }

    BackHandler(enabled = step > 1) {
        step = (step - 1).coerceAtLeast(1)
    }

    val kinColors = LocalKinRootColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("botanical_onboarding_root")
    ) {
        // Subtle animated botanical background with swaying canopy stems and drifting leaves
        BotanicalDriftingBackdrop(
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top step progress header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 1) {
                    Surface(
                        shape = CircleShape,
                        color = kinColors.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = { step -= 1 },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("onboarding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Previous step",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (idx in 1..3) {
                            val active = idx <= step
                            Box(
                                modifier = Modifier
                                    .width(if (idx == step) 32.dp else 18.dp)
                                    .height(5.dp)
                                    .background(
                                        color = if (active) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "STEP $step OF 3",
                        style = KinRootMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.size(48.dp))
            }

            Spacer(Modifier.height(12.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally { it / 3 } + fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally { -it / 3 } + fadeOut(tween(200)))
                    } else {
                        (slideInHorizontally { -it / 3 } + fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally { it / 3 } + fadeOut(tween(200)))
                    }
                },
                label = "onboarding_step_content",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) { currentStep ->
                when (currentStep) {
                    1 -> OnboardingStepOneSelf(
                        selfName = selfName,
                        onSelfNameChange = { selfName = it },
                        onContinue = {
                            if (selfName.isBlank()) selfName = "Me"
                            step = 2
                        },
                        onSkip = onSkipToTree
                    )
                    2 -> OnboardingStepTwoParents(
                        selfName = selfName.ifBlank { "You" },
                        fatherName = fatherName,
                        motherName = motherName,
                        onFatherChange = { fatherName = it },
                        onMotherChange = { motherName = it },
                        onContinue = { step = 3 },
                        onSkip = onSkipToTree
                    )
                    else -> OnboardingStepThreePreview(
                        selfName = selfName.trim().ifBlank { "You" },
                        fatherName = fatherName.trim().ifBlank { "Father" },
                        motherName = motherName.trim().ifBlank { "Mother" },
                        onGoHome = {
                            onCompleteTree(
                                selfName.trim().ifBlank { "You" },
                                fatherName.trim().ifBlank { "Father" },
                                motherName.trim().ifBlank { "Mother" }
                            )
                        },
                        onSkipToHeritage = onSkipToTree
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepOneSelf(
    selfName: String,
    onSelfNameChange: (String) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    val kinColors = LocalKinRootColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Family Bond Logo medallion
            Surface(
                shape = CircleShape,
                color = Color(0xFFF0F5EF),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier.size(84.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_logo_art),
                    contentDescription = "Family Bond Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Plant your first leaf",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Every living family tree begins with a single leaf. Let's root your place first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(Modifier.height(28.dp))

            // White rounded-24dp form card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = kinColors.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "YOUR NAME",
                        style = KinRootMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = selfName,
                        onValueChange = { onSelfNameChange(it.take(80)) },
                        placeholder = { Text("Your full name") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = kinColors.surfaceContainerLow,
                            unfocusedContainerColor = kinColors.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(onNext = {
                            if (selfName.trim().isNotEmpty()) onContinue()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_self_name_input")
                    )

                    Button(
                        onClick = onContinue,
                        enabled = selfName.trim().isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("onboarding_step1_cta")
                    ) {
                        Text(
                            text = "Plant my leaf",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        TextButton(
            onClick = onSkip,
            modifier = Modifier
                .padding(top = 16.dp, bottom = 8.dp)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("onboarding_skip_button")
        ) {
            Text(
                text = "Skip to family tree",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OnboardingStepTwoParents(
    selfName: String,
    fatherName: String,
    motherName: String,
    onFatherChange: (String) -> Unit,
    onMotherChange: (String) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    val kinColors = LocalKinRootColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Nature,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Add your parents",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Grow the branches right above ${selfName.substringBefore(" ")} by naming your father and mother.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(Modifier.height(24.dp))

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = kinColors.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "FATHER'S NAME",
                        style = KinRootMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = fatherName,
                        onValueChange = { onFatherChange(it.take(80)) },
                        placeholder = { Text("Father's full name") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Eco,
                                contentDescription = null,
                                tint = BranchKenchappa
                            )
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = kinColors.surfaceContainerLow,
                            unfocusedContainerColor = kinColors.surfaceContainerLow,
                            focusedBorderColor = BranchKenchappa,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_father_input")
                    )

                    Text(
                        text = "MOTHER'S NAME",
                        style = KinRootMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = motherName,
                        onValueChange = { onMotherChange(it.take(80)) },
                        placeholder = { Text("Mother's full name") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Eco,
                                contentDescription = null,
                                tint = BranchSiddappa
                            )
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = kinColors.surfaceContainerLow,
                            unfocusedContainerColor = kinColors.surfaceContainerLow,
                            focusedBorderColor = BranchSiddappa,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onContinue() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_mother_input")
                    )

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = onContinue,
                        enabled = fatherName.trim().isNotEmpty() || motherName.trim().isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("onboarding_step2_cta")
                    ) {
                        Text(
                            text = "Grow parent branches",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        TextButton(
            onClick = onSkip,
            modifier = Modifier
                .padding(top = 12.dp, bottom = 8.dp)
                .defaultMinSize(minHeight = 48.dp)
        ) {
            Text(
                text = "Skip to family tree",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OnboardingStepThreePreview(
    selfName: String,
    fatherName: String,
    motherName: String,
    onGoHome: () -> Unit,
    onSkipToHeritage: () -> Unit
) {
    val kinColors = LocalKinRootColors.current
    val growProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        growProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing)
        )
    }

    val p = growProgress.value

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Your first family tree",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your family grove has taken root. Grow any branch, record voices, or explore Narasanna Heritage.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp)
            )

            Spacer(Modifier.height(22.dp))

            // Animated Botanical Tree Preview Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = kinColors.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(276.dp)
                        .padding(18.dp)
                ) {
                    // Animated Cedar stem, marriage arc & sprouting leaves
                    val sageLeaf = MaterialTheme.colorScheme.surfaceVariant
                    val sproutLeaf = MaterialTheme.colorScheme.tertiaryContainer
                    val canopyTint = MaterialTheme.colorScheme.primaryContainer

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val topY = size.height * 0.25f
                        val unionY = size.height * 0.25f
                        val bottomY = size.height * 0.75f
                        val leftX = size.width * 0.25f
                        val rightX = size.width * 0.75f

                        // Marriage line between Father & Mother
                        val spouseSpan = (rightX - leftX) * p.coerceIn(0f, 1f)
                        drawLine(
                            color = CedarBarkSecondary,
                            start = Offset(cx - spouseSpan / 2f, unionY),
                            end = Offset(cx + spouseSpan / 2f, unionY),
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        // Central botanical stem growing down to You
                        val stemProgress = ((p - 0.18f) / 0.82f).coerceIn(0f, 1f)
                        val stemEndY = unionY + (bottomY - unionY) * stemProgress
                        drawLine(
                            color = CedarBarkSecondary,
                            start = Offset(cx, unionY),
                            end = Offset(cx, stemEndY),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        // Delicate sprouting leaves along the stem
                        val leafScale = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        if (leafScale > 0.02f) {
                            val midY = (unionY + bottomY) * 0.52f
                            // Left leaf
                            val leftLeaf = Path().apply {
                                moveTo(cx, midY)
                                quadraticTo(
                                    cx - 26.dp.toPx() * leafScale,
                                    midY - 14.dp.toPx() * leafScale,
                                    cx - 32.dp.toPx() * leafScale,
                                    midY - 2.dp.toPx() * leafScale
                                )
                                quadraticTo(
                                    cx - 16.dp.toPx() * leafScale,
                                    midY + 8.dp.toPx() * leafScale,
                                    cx,
                                    midY
                                )
                            }
                            drawPath(leftLeaf, color = sproutLeaf)
                            drawPath(
                                leftLeaf,
                                color = canopyTint.copy(alpha = 0.55f),
                                style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round)
                            )

                            // Right leaf
                            val rightLeaf = Path().apply {
                                moveTo(cx, midY + 12.dp.toPx())
                                quadraticTo(
                                    cx + 28.dp.toPx() * leafScale,
                                    midY - 2.dp.toPx() * leafScale,
                                    cx + 34.dp.toPx() * leafScale,
                                    midY + 10.dp.toPx() * leafScale
                                )
                                quadraticTo(
                                    cx + 16.dp.toPx() * leafScale,
                                    midY + 20.dp.toPx() * leafScale,
                                    cx,
                                    midY + 12.dp.toPx()
                                )
                            }
                            drawPath(rightLeaf, color = sageLeaf)
                            drawPath(
                                rightLeaf,
                                color = canopyTint.copy(alpha = 0.55f),
                                style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round)
                            )
                        }

                        // Soft root curls under the self node
                        if (leafScale > 0.25f) {
                            val rootPath = Path().apply {
                                moveTo(cx - 24.dp.toPx(), topY + 28.dp.toPx())
                                cubicTo(
                                    cx - 12.dp.toPx(), topY + 46.dp.toPx(),
                                    cx + 12.dp.toPx(), topY + 46.dp.toPx(),
                                    cx + 24.dp.toPx(), topY + 28.dp.toPx()
                                )
                            }
                            drawPath(
                                rootPath,
                                color = sproutLeaf.copy(alpha = 0.6f * leafScale),
                                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Parents row (Father — ♥ — Mother)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(top = 34.dp)
                            .alpha(p.coerceIn(0f, 1f)),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OnboardingParentPill(
                            name = fatherName,
                            role = "FATHER",
                            accent = BranchKenchappa,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(Modifier.width(8.dp))

                        Surface(
                            shape = CircleShape,
                            color = kinColors.surfaceContainerLowest,
                            border = BorderStroke(1.5.dp, CedarBarkSecondary),
                            shadowElevation = 2.dp,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = "Parents union",
                                    tint = BranchAjjappa,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        OnboardingParentPill(
                            name = motherName,
                            role = "MOTHER",
                            accent = BranchSiddappa,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Child (You) deep forest pill
                    val childAlpha = ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp)
                            .alpha(childAlpha)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Eco,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = selfName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "YOU",
                                    style = KinRootMonoStyle,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            Button(
                onClick = onGoHome,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 54.dp)
                    .testTag("onboarding_go_home_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Park,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Go Home",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(Modifier.height(6.dp))

            TextButton(
                onClick = onSkipToHeritage,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = "Or open Narasanna Heritage",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = "3 LEAVES ROOTED",
            style = KinRootMonoStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
        )
    }
}

@Composable
private fun OnboardingParentPill(
    name: String,
    role: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val kinColors = LocalKinRootColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = kinColors.surfaceContainerLow,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = role,
                style = KinRootMonoStyle,
                color = accent
            )
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Ambient botanical background with soft swaying corner branches and drifting translucent leaves.
 */
@Composable
private fun BotanicalDriftingBackdrop(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "botanical_ambient")
    val swayPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sway_phase"
    )
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift_phase"
    )

    val lineColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
    val sproutColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f)
    val sageColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val swayOffset = sin(swayPhase) * 10.dp.toPx()

        // Top-right delicate canopy vine
        val topVine = Path().apply {
            moveTo(w * 0.62f, 0f)
            cubicTo(
                w * 0.72f + swayOffset, h * 0.08f,
                w * 0.88f, h * 0.06f + swayOffset * 0.5f,
                w + 10.dp.toPx(), h * 0.17f
            )
        }
        drawPath(topVine, color = lineColor, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))

        // Bottom-left gentle botanical branch
        val bottomVine = Path().apply {
            moveTo(-10.dp.toPx(), h * 0.84f)
            cubicTo(
                w * 0.16f, h * 0.80f - swayOffset * 0.5f,
                w * 0.25f + swayOffset, h * 0.92f,
                w * 0.42f, h + 8.dp.toPx()
            )
        }
        drawPath(bottomVine, color = lineColor, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))

        // 5 soft drifting leaves
        val leafSeeds = listOf(
            Triple(0.14f, 0.18f, 16f),
            Triple(0.84f, 0.14f, 18f),
            Triple(0.88f, 0.44f, 13f),
            Triple(0.10f, 0.64f, 15f),
            Triple(0.76f, 0.82f, 17f)
        )
        leafSeeds.forEachIndexed { idx, (fx, fy, radiusDp) ->
            val phase = (driftPhase + idx * 0.19f) % 1f
            val x = w * fx + cos(phase * 2f * PI.toFloat()) * 14.dp.toPx()
            val y = h * fy + sin(phase * 2f * PI.toFloat()) * 10.dp.toPx()
            val r = radiusDp.dp.toPx()
            rotate(degrees = 20f * sin(swayPhase + idx), pivot = Offset(x, y)) {
                val leafPath = Path().apply {
                    moveTo(x - r, y)
                    quadraticTo(x, y - r * 0.75f, x + r, y)
                    quadraticTo(x, y + r * 0.75f, x - r, y)
                }
                drawPath(leafPath, color = if (idx % 2 == 0) sproutColor else sageColor)
            }
        }
    }
}
