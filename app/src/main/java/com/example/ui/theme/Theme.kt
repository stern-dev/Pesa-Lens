package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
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
data class PesaLensGlassTokens(
    val isDark: Boolean,
    val canvasTop: Color,
    val canvasBottom: Color,
    val glassSurface: Color,
    val glassChip: Color,
    val glassInput: Color,
    val glassDialog: Color,
    val glassChrome: Color,
    val glassSheen: Color,
    val glassRimBorder: Color,
    val glassChromeBorder: Color,
    val ambientTopStart: Color,
    val ambientTopEnd: Color,
    val ambientBottomCenter: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val heroInk: Color,
    val positive: Color,
    val negative: Color,
    val warning: Color,
    val goldAccent: Color,
    val cyanAccent: Color,
    val crimsonAccent: Color,
    val ivoryAccent: Color,
    val flagBlack: Color,
    val flagWhite: Color,
    val flagRed: Color,
    val flagGreen: Color
)

private val KenyanObsidianGlassTokens = PesaLensGlassTokens(
    isDark = true,
    canvasTop = ObsidianCanvasTop,
    canvasBottom = ObsidianCanvasBottom,
    glassSurface = ObsidianGlassCard,
    glassChip = ObsidianGlassChip,
    glassInput = ObsidianGlassInput,
    glassDialog = ObsidianGlassDialog,
    glassChrome = ObsidianGlassChrome,
    glassSheen = ObsidianGlassSheen,
    glassRimBorder = ObsidianGlassBorder,
    glassChromeBorder = ObsidianGlassChromeBorder,
    ambientTopStart = AmbientEmeraldBloom,
    ambientTopEnd = AmbientCrimsonBloom,
    ambientBottomCenter = AmbientForestBloom,
    heroStart = Color(0xF00B4A2A),
    heroMid = Color(0xED101513),
    heroEnd = Color(0xF0441217),
    heroInk = IvoryInk,
    positive = SavannahEmeraldPrimary,
    negative = KenyanAlertError,
    warning = SavannahAmberWarning,
    goldAccent = SavannahAmberWarning,
    cyanAccent = ShieldIvorySecondary,
    crimsonAccent = MaasaiCrimsonTertiary,
    ivoryAccent = KenyanFlagIvory,
    flagBlack = KenyanFlagBlack,
    flagWhite = KenyanFlagIvory,
    flagRed = KenyanFlagCrimson,
    flagGreen = KenyanFlagEmerald
)

private val NightObsidianGlassTokens = PesaLensGlassTokens(
    isDark = true,
    canvasTop = NightObsidianCanvasTop,
    canvasBottom = NightObsidianCanvasBottom,
    glassSurface = NightObsidianGlassCard,
    glassChip = NightObsidianGlassChip,
    glassInput = NightObsidianGlassInput,
    glassDialog = NightObsidianGlassDialog,
    glassChrome = NightObsidianGlassChrome,
    glassSheen = NightObsidianGlassSheen,
    glassRimBorder = NightObsidianGlassBorder,
    glassChromeBorder = NightObsidianGlassChromeBorder,
    ambientTopStart = AmbientEmeraldBloomDark,
    ambientTopEnd = AmbientCrimsonBloomDark,
    ambientBottomCenter = AmbientForestBloomDark,
    heroStart = Color(0xF2093F23),
    heroMid = Color(0xF00C100E),
    heroEnd = Color(0xF23B0F14),
    heroInk = IvoryInk,
    positive = SavannahEmeraldPrimary,
    negative = KenyanAlertError,
    warning = SavannahAmberWarning,
    goldAccent = SavannahAmberWarning,
    cyanAccent = ShieldIvorySecondary,
    crimsonAccent = MaasaiCrimsonTertiary,
    ivoryAccent = KenyanFlagIvory,
    flagBlack = KenyanFlagBlack,
    flagWhite = KenyanFlagIvory,
    flagRed = KenyanFlagCrimson,
    flagGreen = KenyanFlagEmerald
)

private val KenyanIvoryLightGlassTokens = PesaLensGlassTokens(
    isDark = false,
    canvasTop = LightIvoryCanvasTop,
    canvasBottom = LightIvoryCanvasBottom,
    glassSurface = LightGlassCard,
    glassChip = LightGlassChip,
    glassInput = LightGlassInput,
    glassDialog = LightGlassDialog,
    glassChrome = LightGlassChrome,
    glassSheen = LightGlassSheen,
    glassRimBorder = LightGlassBorder,
    glassChromeBorder = LightGlassChromeBorder,
    ambientTopStart = LightAmbientEmeraldBloom,
    ambientTopEnd = LightAmbientCrimsonBloom,
    ambientBottomCenter = LightAmbientForestBloom,
    heroStart = Color(0xF00B4A2A),
    heroMid = Color(0xED101513),
    heroEnd = Color(0xF0441217),
    heroInk = IvoryInk,
    positive = LightSavannahEmeraldPrimary,
    negative = LightAlertError,
    warning = LightWarningBronze,
    goldAccent = LightWarningBronze,
    cyanAccent = LightShieldSlateSecondary,
    crimsonAccent = LightMaasaiCrimsonTertiary,
    ivoryAccent = LightObsidianInk,
    flagBlack = KenyanFlagBlack,
    flagWhite = KenyanFlagIvory,
    flagRed = KenyanFlagCrimson,
    flagGreen = KenyanFlagEmerald
)

val LocalPesaLensGlass = staticCompositionLocalOf { KenyanObsidianGlassTokens }

private val KenyanObsidianColorScheme = darkColorScheme(
    primary = SavannahEmeraldPrimary,
    onPrimary = SavannahEmeraldOnPrimary,
    primaryContainer = SavannahEmeraldContainer,
    onPrimaryContainer = SavannahEmeraldOnContainer,
    secondary = ShieldIvorySecondary,
    onSecondary = ShieldIvoryOnSecondary,
    secondaryContainer = ShieldIvoryContainer,
    onSecondaryContainer = ShieldIvoryOnContainer,
    tertiary = MaasaiCrimsonTertiary,
    onTertiary = MaasaiCrimsonOnTertiary,
    tertiaryContainer = MaasaiCrimsonContainer,
    onTertiaryContainer = MaasaiCrimsonOnContainer,
    background = ObsidianCanvasBase,
    onBackground = IvoryInk,
    surface = ObsidianCanvasBase,
    onSurface = IvoryInk,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = SageSilverInk,
    surfaceContainerLowest = ObsidianCanvasBottom,
    surfaceContainerLow = ObsidianGlassCard,
    surfaceContainer = ObsidianGlassDialog,
    surfaceContainerHigh = ObsidianGlassDialog,
    surfaceContainerHighest = ObsidianSurfaceVariant,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = KenyanAlertError,
    onError = KenyanAlertOnError,
    errorContainer = KenyanAlertContainer,
    onErrorContainer = KenyanAlertOnContainer
)

private val NightObsidianColorScheme = darkColorScheme(
    primary = SavannahEmeraldPrimary,
    onPrimary = SavannahEmeraldOnPrimary,
    primaryContainer = SavannahEmeraldContainer,
    onPrimaryContainer = SavannahEmeraldOnContainer,
    secondary = ShieldIvorySecondary,
    onSecondary = ShieldIvoryOnSecondary,
    secondaryContainer = ShieldIvoryContainer,
    onSecondaryContainer = ShieldIvoryOnContainer,
    tertiary = MaasaiCrimsonTertiary,
    onTertiary = MaasaiCrimsonOnTertiary,
    tertiaryContainer = MaasaiCrimsonContainer,
    onTertiaryContainer = MaasaiCrimsonOnContainer,
    background = NightObsidianCanvasBase,
    onBackground = IvoryInk,
    surface = NightObsidianCanvasBase,
    onSurface = IvoryInk,
    surfaceVariant = NightObsidianSurfaceVariant,
    onSurfaceVariant = SageSilverInk,
    surfaceContainerLowest = NightObsidianCanvasBottom,
    surfaceContainerLow = NightObsidianGlassCard,
    surfaceContainer = NightObsidianGlassDialog,
    surfaceContainerHigh = NightObsidianGlassDialog,
    surfaceContainerHighest = NightObsidianSurfaceVariant,
    outline = ObsidianOutline,
    outlineVariant = NightObsidianSurfaceVariant,
    error = KenyanAlertError,
    onError = KenyanAlertOnError,
    errorContainer = KenyanAlertContainer,
    onErrorContainer = KenyanAlertOnContainer
)

private val KenyanIvoryLightColorScheme = lightColorScheme(
    primary = LightSavannahEmeraldPrimary,
    onPrimary = LightSavannahEmeraldOnPrimary,
    primaryContainer = LightSavannahEmeraldContainer,
    onPrimaryContainer = LightSavannahEmeraldOnContainer,
    secondary = LightShieldSlateSecondary,
    onSecondary = LightShieldSlateOnSecondary,
    secondaryContainer = LightShieldSlateContainer,
    onSecondaryContainer = LightShieldSlateOnContainer,
    tertiary = LightMaasaiCrimsonTertiary,
    onTertiary = LightMaasaiCrimsonOnTertiary,
    tertiaryContainer = LightMaasaiCrimsonContainer,
    onTertiaryContainer = LightMaasaiCrimsonOnContainer,
    background = LightIvoryCanvasBase,
    onBackground = LightObsidianInk,
    surface = LightIvoryCanvasBase,
    onSurface = LightObsidianInk,
    surfaceVariant = LightIvorySurfaceVariant,
    onSurfaceVariant = LightSageSlateInk,
    surfaceContainerLowest = LightGlassCard,
    surfaceContainerLow = LightIvoryCanvasTop,
    surfaceContainer = LightGlassDialog,
    surfaceContainerHigh = LightGlassDialog,
    surfaceContainerHighest = LightIvorySurfaceVariant,
    outline = LightIvoryOutline,
    outlineVariant = LightIvoryOutlineVariant,
    error = LightAlertError,
    onError = LightAlertOnError,
    errorContainer = LightAlertContainer,
    onErrorContainer = LightAlertOnContainer
)

val PesaLensShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

object PesaLensThemeTokens {
    val glass: PesaLensGlassTokens
        @Composable get() = LocalPesaLensGlass.current
}

@Composable
fun PesaLensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KenyanObsidianColorScheme else KenyanIvoryLightColorScheme
    val glassTokens = if (darkTheme) KenyanObsidianGlassTokens else KenyanIvoryLightGlassTokens

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PesaLensTypography,
        shapes = PesaLensShapes
    ) {
        CompositionLocalProvider(
            LocalPesaLensGlass provides glassTokens,
            LocalContentColor provides colorScheme.onBackground,
            content = content
        )
    }
}
