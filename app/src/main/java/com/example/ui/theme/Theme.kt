package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class KinRootSemanticColors(
    val canvasGrid: Color,
    val unionBar: Color,
    val claimedBadge: Color,
    val unclaimedBadge: Color,
    val deceasedBadge: Color,
    val deceasedTint: Color,
    val connectorLine: Color,
    val maleNodeBorder: Color,
    val femaleNodeBorder: Color,
    val maleContainer: Color,
    val onMaleContainer: Color,
    val femaleContainer: Color,
    val onFemaleContainer: Color,
    val subtleBorder: Color,
    val brightLavender: Color,
    val emerald: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val cedarBark: Color,
    val heartRose: Color,
    val sproutTint: Color,
    val branchColors: List<Color>
)

val LocalKinRootColors = staticCompositionLocalOf {
    KinRootSemanticColors(
        canvasGrid = CanvasGridLight,
        unionBar = UnionBarMossLight,
        claimedBadge = ClaimedEmeraldLight,
        unclaimedBadge = UnclaimedLavenderLight,
        deceasedBadge = DeceasedAmethystLight,
        deceasedTint = DeceasedAmethystLight,
        connectorLine = ConnectorLineLight,
        maleNodeBorder = MaleBorderLight,
        femaleNodeBorder = FemaleBorderLight,
        maleContainer = MaleContainerLight,
        onMaleContainer = MaleOnContainerLight,
        femaleContainer = FemaleContainerLight,
        onFemaleContainer = FemaleOnContainerLight,
        subtleBorder = BotanicalOutlineVariant,
        brightLavender = CedarBarkSecondary,
        emerald = ForestCanopyPrimary,
        surfaceContainerLowest = BotanicalSurfaceContainerLowest,
        surfaceContainerLow = BotanicalSurfaceContainerLow,
        surfaceContainer = BotanicalSurfaceContainer,
        surfaceContainerHigh = BotanicalSurfaceContainerHigh,
        surfaceContainerHighest = BotanicalSurfaceContainerHighest,
        cedarBark = CedarBarkSecondary,
        heartRose = BranchAjjappa,
        sproutTint = YoungSproutContainer,
        branchColors = NarasannaBranchPalette
    )
}

private val LightColorScheme = lightColorScheme(
    primary = ForestCanopyPrimary,
    onPrimary = ForestCanopyOnPrimary,
    primaryContainer = ForestCanopyContainer,
    onPrimaryContainer = ForestCanopyOnContainer,
    secondary = CedarBarkSecondary,
    onSecondary = CedarBarkOnSecondary,
    secondaryContainer = CedarBarkContainer,
    onSecondaryContainer = CedarBarkOnContainer,
    tertiary = YoungSproutTertiary,
    onTertiary = YoungSproutOnTertiary,
    tertiaryContainer = YoungSproutContainer,
    onTertiaryContainer = YoungSproutOnContainer,
    background = BotanicalSurface,
    onBackground = BotanicalOnSurface,
    surface = BotanicalSurface,
    onSurface = BotanicalOnSurface,
    surfaceVariant = BotanicalSurfaceVariant,
    onSurfaceVariant = BotanicalOnSurfaceVariant,
    surfaceContainerLowest = BotanicalSurfaceContainerLowest,
    surfaceContainerLow = BotanicalSurfaceContainerLow,
    surfaceContainer = BotanicalSurfaceContainer,
    surfaceContainerHigh = BotanicalSurfaceContainerHigh,
    surfaceContainerHighest = BotanicalSurfaceContainerHighest,
    outline = BotanicalOutline,
    outlineVariant = BotanicalOutlineVariant,
    inverseSurface = BotanicalInverseSurface,
    inverseOnSurface = BotanicalInverseOnSurface,
    inversePrimary = BotanicalInversePrimary,
    error = BotanicalError,
    onError = BotanicalOnError,
    errorContainer = BotanicalErrorContainer,
    onErrorContainer = BotanicalOnErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = BotanicalDarkPrimary,
    onPrimary = BotanicalDarkOnPrimary,
    primaryContainer = BotanicalDarkPrimaryContainer,
    onPrimaryContainer = BotanicalDarkOnPrimaryContainer,
    secondary = BotanicalDarkSecondary,
    onSecondary = BotanicalDarkOnSecondary,
    secondaryContainer = BotanicalDarkSecondaryContainer,
    onSecondaryContainer = BotanicalDarkOnSecondaryContainer,
    tertiary = BotanicalDarkTertiary,
    onTertiary = BotanicalDarkOnTertiary,
    tertiaryContainer = BotanicalDarkTertiaryContainer,
    onTertiaryContainer = BotanicalDarkOnTertiaryContainer,
    background = BotanicalDarkSurface,
    onBackground = BotanicalDarkOnSurface,
    surface = BotanicalDarkSurface,
    onSurface = BotanicalDarkOnSurface,
    surfaceVariant = BotanicalDarkSurfaceHigh,
    onSurfaceVariant = BotanicalDarkOnSurfaceVariant,
    surfaceContainerLowest = BotanicalDarkSurfaceLowest,
    surfaceContainerLow = BotanicalDarkSurfaceLow,
    surfaceContainer = BotanicalDarkSurfaceContainer,
    surfaceContainerHigh = BotanicalDarkSurfaceHigh,
    surfaceContainerHighest = BotanicalDarkSurfaceHighest,
    outline = BotanicalDarkOutline,
    outlineVariant = BotanicalDarkOutlineVariant,
    error = DarkBlossomError,
    onError = DarkBlossomOnError,
    errorContainer = DarkBlossomErrorContainer,
    onErrorContainer = DarkBlossomOnErrorContainer
)

val KinRootShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KinRootTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) {
        KinRootSemanticColors(
            canvasGrid = CanvasGridDark,
            unionBar = UnionBarMossDark,
            claimedBadge = ClaimedEmeraldDark,
            unclaimedBadge = UnclaimedLavenderDark,
            deceasedBadge = DeceasedAmethystDark,
            deceasedTint = DeceasedAmethystDark,
            connectorLine = ConnectorLineDark,
            maleNodeBorder = MaleBorderDark,
            femaleNodeBorder = FemaleBorderDark,
            maleContainer = MaleContainerDark,
            onMaleContainer = MaleOnContainerDark,
            femaleContainer = FemaleContainerDark,
            onFemaleContainer = FemaleOnContainerDark,
            subtleBorder = BotanicalDarkOutlineVariant,
            brightLavender = BotanicalDarkSecondary,
            emerald = BotanicalDarkPrimary,
            surfaceContainerLowest = BotanicalDarkSurfaceLowest,
            surfaceContainerLow = BotanicalDarkSurfaceLow,
            surfaceContainer = BotanicalDarkSurfaceContainer,
            surfaceContainerHigh = BotanicalDarkSurfaceHigh,
            surfaceContainerHighest = BotanicalDarkSurfaceHighest,
            cedarBark = BotanicalDarkSecondary,
            heartRose = Color(0xFFE49A83),
            sproutTint = BotanicalDarkTertiaryContainer,
            branchColors = NarasannaBranchPalette
        )
    } else {
        KinRootSemanticColors(
            canvasGrid = CanvasGridLight,
            unionBar = UnionBarMossLight,
            claimedBadge = ClaimedEmeraldLight,
            unclaimedBadge = UnclaimedLavenderLight,
            deceasedBadge = DeceasedAmethystLight,
            deceasedTint = DeceasedAmethystLight,
            connectorLine = ConnectorLineLight,
            maleNodeBorder = MaleBorderLight,
            femaleNodeBorder = FemaleBorderLight,
            maleContainer = MaleContainerLight,
            onMaleContainer = MaleOnContainerLight,
            femaleContainer = FemaleContainerLight,
            onFemaleContainer = FemaleOnContainerLight,
            subtleBorder = BotanicalOutlineVariant,
            brightLavender = CedarBarkSecondary,
            emerald = ForestCanopyPrimary,
            surfaceContainerLowest = BotanicalSurfaceContainerLowest,
            surfaceContainerLow = BotanicalSurfaceContainerLow,
            surfaceContainer = BotanicalSurfaceContainer,
            surfaceContainerHigh = BotanicalSurfaceContainerHigh,
            surfaceContainerHighest = BotanicalSurfaceContainerHighest,
            cedarBark = CedarBarkSecondary,
            heartRose = BranchAjjappa,
            sproutTint = YoungSproutContainer,
            branchColors = NarasannaBranchPalette
        )
    }

    CompositionLocalProvider(LocalKinRootColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KinRootTypography,
            shapes = KinRootShapes,
            content = content
        )
    }
}
