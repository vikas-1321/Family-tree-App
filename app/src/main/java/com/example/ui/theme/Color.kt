package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// BOTANICAL "NARASANNA LIVING TREE" DESIGN SYSTEM PALETTE
// =========================================================================

// Core Botanical Light Surfaces (Sunlit Sage-Ivory Mist)
val BotanicalSurface = Color(0xFFF7FAF5)
val BotanicalSurfaceContainerLowest = Color(0xFFFFFFFF)
val BotanicalSurfaceContainerLow = Color(0xFFF1F4EF)
val BotanicalSurfaceContainer = Color(0xFFECEFEA)
val BotanicalSurfaceContainerHigh = Color(0xFFE6E9E4)
val BotanicalSurfaceContainerHighest = Color(0xFFE0E3DF)
val BotanicalSurfaceVariant = Color(0xFFDDE5DB)
val BotanicalOnSurface = Color(0xFF181C1A)
val BotanicalOnSurfaceVariant = Color(0xFF414942)
val BotanicalOutline = Color(0xFF717971)
val BotanicalOutlineVariant = Color(0xFFC1C9BF)

// Botanical Brand Accents
val ForestCanopyPrimary = Color(0xFF023A1D)
val ForestCanopyOnPrimary = Color(0xFFFFFFFF)
val ForestCanopyContainer = Color(0xFF1F5132)
val ForestCanopyOnContainer = Color(0xFFC7FED3)

val CedarBarkSecondary = Color(0xFF815432)
val CedarBarkOnSecondary = Color(0xFFFFFFFF)
val CedarBarkContainer = Color(0xFFFFDCC5)
val CedarBarkOnContainer = Color(0xFF4B2709)

val YoungSproutTertiary = Color(0xFF1F3800)
val YoungSproutOnTertiary = Color(0xFFFFFFFF)
val YoungSproutContainer = Color(0xFFC9EF9C)
val YoungSproutOnContainer = Color(0xFF1E3700)

val BotanicalError = Color(0xFFBA1A1A)
val BotanicalOnError = Color(0xFFFFFFFF)
val BotanicalErrorContainer = Color(0xFFFFDAD6)
val BotanicalOnErrorContainer = Color(0xFF93000A)

val BotanicalInverseSurface = Color(0xFF2D312E)
val BotanicalInverseOnSurface = Color(0xFFEFF2ED)
val BotanicalInversePrimary = Color(0xFF9DD3AA)

// 8 Authentic Narasanna Family Branch Colors
val BranchSiddappa = Color(0xFF1F5132)
val BranchAnjarappa = Color(0xFFA66321)
val BranchLakshmamma = Color(0xFF2E5B6B)
val BranchAjjappa = Color(0xFF8F4229)
val BranchKenchappa = Color(0xFF4C6B28)
val BranchNarasappa = Color(0xFF1B6B5A)
val BranchKenchamma = Color(0xFF6B4E35)
val BranchKrishnappa = Color(0xFF3D4F43)

val NarasannaBranchPalette = listOf(
    BranchSiddappa,
    BranchAnjarappa,
    BranchLakshmamma,
    BranchAjjappa,
    BranchKenchappa,
    BranchNarasappa,
    BranchKenchamma,
    BranchKrishnappa
)

// Botanical Dark Surfaces (Harmonious Forest Night)
val BotanicalDarkSurface = Color(0xFF101412)
val BotanicalDarkSurfaceLowest = Color(0xFF0B0F0D)
val BotanicalDarkSurfaceLow = Color(0xFF181C1A)
val BotanicalDarkSurfaceContainer = Color(0xFF1C211E)
val BotanicalDarkSurfaceHigh = Color(0xFF272B28)
val BotanicalDarkSurfaceHighest = Color(0xFF323633)
val BotanicalDarkOnSurface = Color(0xFFE0E3DF)
val BotanicalDarkOnSurfaceVariant = Color(0xFFC1C9BF)
val BotanicalDarkOutline = Color(0xFF8B938A)
val BotanicalDarkOutlineVariant = Color(0xFF414942)

val BotanicalDarkPrimary = Color(0xFF9DD3AA)
val BotanicalDarkOnPrimary = Color(0xFF01391C)
val BotanicalDarkPrimaryContainer = Color(0xFF1F5132)
val BotanicalDarkOnPrimaryContainer = Color(0xFFC7FED3)
val BotanicalDarkSecondary = Color(0xFFF6BA91)
val BotanicalDarkOnSecondary = Color(0xFF4B2709)
val BotanicalDarkSecondaryContainer = Color(0xFF653D1D)
val BotanicalDarkOnSecondaryContainer = Color(0xFFFFDCC5)
val BotanicalDarkTertiary = Color(0xFFAED283)
val BotanicalDarkOnTertiary = Color(0xFF1E3700)
val BotanicalDarkTertiaryContainer = Color(0xFF33500F)
val BotanicalDarkOnTertiaryContainer = Color(0xFFC9EF9C)

// Botanical Gender / Lineage Tints (harmonized with earthy heritage palette)
val MaleSoftBlue = Color(0xFF2E5B6B)         // Heritage teal-slate for male avatars & accents
val MaleSoftBlueLight = Color(0xFF4C6B28)    // Leaf green accent
val MaleContainerDark = Color(0xFF19323B)
val MaleOnContainerDark = Color(0xFFD5EDF5)
val MaleContainerLight = Color(0xFFE3F0F4)
val MaleOnContainerLight = Color(0xFF1D3F4B)

val FemaleSoftPink = Color(0xFF8F4229)       // Warm terracotta-rose for female accents & heart badges
val FemaleSoftPinkLight = Color(0xFFA66321)  // Ochre gold accent
val FemaleContainerDark = Color(0xFF3B1F17)
val FemaleOnContainerDark = Color(0xFFFDE4DB)
val FemaleContainerLight = Color(0xFFFCEBE4)
val FemaleOnContainerLight = Color(0xFF6E2F1B)

// =========================================================================
// LEGACY SEMANTIC TOKEN ALIASES (Mapped cleanly to Botanical Palette)
// =========================================================================
val DeepPlumBackground = BotanicalDarkSurface
val ElevatedPlumSurface = BotanicalDarkSurfaceContainer
val SubtlePlumVariant = BotanicalDarkSurfaceHigh
val CrispPlumInk = BotanicalDarkOnSurface
val MutedPlumSubtitle = BotanicalDarkOnSurfaceVariant
val SubtleWhiteBorder = BotanicalDarkOutlineVariant
val MediumWhiteBorder = BotanicalDarkOutline

val EmeraldAccent = ForestCanopyPrimary
val EmeraldAccentBright = ForestCanopyContainer
val EmeraldOnAccent = ForestCanopyOnPrimary
val EmeraldContainerDark = ForestCanopyContainer
val EmeraldOnContainerDark = ForestCanopyOnContainer

val BrightLavender = BotanicalOutline
val PinkMist = FemaleSoftPink
val EmeraldMeadow = ForestCanopyContainer
val DarkAmethyst = BotanicalDarkSurfaceContainer
val LimeMoss = BranchKenchappa
val Celadon = YoungSproutContainer

val DarkEmeraldPrimary = BotanicalDarkPrimary
val DarkEmeraldOnPrimary = BotanicalDarkOnPrimary
val DarkEmeraldPrimaryContainer = BotanicalDarkPrimaryContainer
val DarkEmeraldOnPrimaryContainer = BotanicalDarkOnPrimaryContainer
val DarkEmeraldSecondary = BotanicalDarkSecondary
val DarkEmeraldOnSecondary = BotanicalDarkOnSecondary
val DarkEmeraldSecondaryContainer = BotanicalDarkSecondaryContainer
val DarkEmeraldOnSecondaryContainer = BotanicalDarkOnSecondaryContainer
val DarkPlumTertiary = BotanicalDarkTertiary
val DarkPlumOnTertiary = BotanicalDarkOnTertiary
val DarkPlumTertiaryContainer = BotanicalDarkTertiaryContainer
val DarkPlumOnTertiaryContainer = BotanicalDarkOnTertiaryContainer

val NightAmethystBackground = BotanicalDarkSurface
val NightOnBackground = BotanicalDarkOnSurface
val NightPlumSurface = BotanicalDarkSurfaceContainer
val NightSurfaceVariant = BotanicalDarkSurfaceHigh
val NightMutedInk = BotanicalDarkOnSurfaceVariant
val NightOutline = BotanicalDarkOutline
val NightOutlineVariant = BotanicalDarkOutlineVariant

val DarkBlossomError = Color(0xFFFFB4AB)
val DarkBlossomOnError = Color(0xFF690005)
val DarkBlossomErrorContainer = Color(0xFF93000A)
val DarkBlossomOnErrorContainer = Color(0xFFFFDAD6)

val AmethystPrimary = ForestCanopyPrimary
val AmethystOnPrimary = ForestCanopyOnPrimary
val LavenderPrimaryContainer = ForestCanopyContainer
val LavenderOnPrimaryContainer = ForestCanopyOnContainer
val EmeraldSecondary = CedarBarkSecondary
val EmeraldOnSecondary = CedarBarkOnSecondary
val CeladonSecondaryContainer = CedarBarkContainer
val CeladonOnSecondaryContainer = CedarBarkOnContainer
val LavenderTertiary = YoungSproutTertiary
val LavenderOnTertiary = YoungSproutOnTertiary
val PinkMistTertiaryContainer = YoungSproutContainer
val PinkMistOnTertiaryContainer = YoungSproutOnContainer

val BlossomBackground = BotanicalSurface
val AmethystInk = BotanicalOnSurface
val PureBlossomSurface = BotanicalSurfaceContainerLowest
val LavenderMistSurfaceVariant = BotanicalSurfaceVariant
val MutedAmethystInk = BotanicalOnSurfaceVariant
val LavenderOutline = BotanicalOutline
val SoftLavenderOutlineVariant = BotanicalOutlineVariant

val BlossomError = BotanicalError
val BlossomOnError = BotanicalOnError
val BlossomErrorContainer = BotanicalErrorContainer
val BlossomOnErrorContainer = BotanicalOnErrorContainer

// Semantic Tree & Canvas Accents
val CanvasGridLight = Color(0x241F5132)         // rgba(31, 81, 50, 0.14) botanical dot grid
val CanvasGridDark = Color(0x289DD3AA)
val UnionBarMossLight = CedarBarkSecondary    // #815432 warm cedar bark marriage line
val UnionBarMossDark = BotanicalDarkSecondary
val ClaimedEmeraldLight = ForestCanopyPrimary
val ClaimedEmeraldDark = BotanicalDarkPrimary
val UnclaimedLavenderLight = BotanicalOnSurfaceVariant
val UnclaimedLavenderDark = BotanicalDarkOnSurfaceVariant
val DeceasedAmethystLight = BotanicalOutline
val DeceasedAmethystDark = BotanicalDarkOutline
val ConnectorLineLight = ForestCanopyContainer
val ConnectorLineDark = BotanicalDarkPrimary

val MaleBorderLight = BranchLakshmamma
val MaleBorderDark = Color(0xFF7BB3C4)
val FemaleBorderLight = BranchAjjappa
val FemaleBorderDark = Color(0xFFE49A83)
