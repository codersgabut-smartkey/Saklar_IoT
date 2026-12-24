package id.sarama.smartiot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
import id.sarama.smartiot.model.AppStylePreset
import id.sarama.smartiot.model.ThemeMode

@Immutable
data class OemExtendedPalette(
    val isDark: Boolean,
    val stylePreset: AppStylePreset = AppStylePreset.COCKPIT,
    val btAccent: Color,
    val blynkAccent: Color,
    val apAccent: Color,
    val activeLed: Color,
    val pendingLed: Color,
    val offlineLed: Color,
    val terminalBg: Color,
    val terminalTx: Color,
    val terminalRx: Color,
    val terminalSys: Color,
    val terminalErr: Color
)

private val DarkOemPalette = OemExtendedPalette(
    isDark = true,
    stylePreset = AppStylePreset.COCKPIT,
    btAccent = CockpitCyanDark,
    blynkAccent = CockpitMintDark,
    apAccent = CockpitAmberDark,
    activeLed = CockpitMintDark,
    pendingLed = CockpitAmberDark,
    offlineLed = CockpitTextSecondaryDark,
    terminalBg = CockpitTerminalBg,
    terminalTx = CockpitTerminalTx,
    terminalRx = CockpitTerminalRx,
    terminalSys = CockpitTerminalSys,
    terminalErr = CockpitTerminalErr
)

private val LightOemPalette = OemExtendedPalette(
    isDark = false,
    stylePreset = AppStylePreset.COCKPIT,
    btAccent = ArchCobaltLight,
    blynkAccent = ArchEmeraldLight,
    apAccent = ArchAmberLight,
    activeLed = ArchEmeraldLight,
    pendingLed = ArchAmberLight,
    offlineLed = ArchTextSecondaryLight,
    terminalBg = CockpitTerminalBg,
    terminalTx = CockpitTerminalTx,
    terminalRx = CockpitTerminalRx,
    terminalSys = CockpitTerminalSys,
    terminalErr = CockpitTerminalErr
)

val LocalOemPalette = staticCompositionLocalOf { DarkOemPalette }

// =============================================================================
// 1. TESLA COCKPIT (Default)
// =============================================================================
private val DarkOemColorScheme = darkColorScheme(
    primary = CockpitCyanDark,
    onPrimary = CockpitOnCyanDark,
    primaryContainer = CockpitCyanContainerDark,
    onPrimaryContainer = CockpitOnCyanContainerDark,
    secondary = CockpitMintDark,
    onSecondary = CockpitOnMintDark,
    secondaryContainer = CockpitMintContainerDark,
    onSecondaryContainer = CockpitOnMintContainerDark,
    tertiary = CockpitAmberDark,
    onTertiary = CockpitOnAmberDark,
    tertiaryContainer = CockpitAmberContainerDark,
    onTertiaryContainer = CockpitOnAmberContainerDark,
    background = CockpitObsidianBg,
    onBackground = CockpitTextPrimaryDark,
    surface = CockpitObsidianSurface,
    onSurface = CockpitTextPrimaryDark,
    surfaceVariant = CockpitObsidianSurfaceContainer,
    onSurfaceVariant = CockpitTextSecondaryDark,
    surfaceContainerLowest = CockpitObsidianBg,
    surfaceContainerLow = CockpitObsidianSurfaceLow,
    surfaceContainer = CockpitObsidianSurfaceContainer,
    surfaceContainerHigh = CockpitObsidianSurfaceHigh,
    surfaceContainerHighest = CockpitObsidianSurfaceHighest,
    outline = CockpitOutlineDark,
    outlineVariant = CockpitOutlineVariantDark,
    error = CockpitCrimsonDark,
    onError = CockpitOnCrimsonDark,
    errorContainer = CockpitCrimsonContainerDark,
    onErrorContainer = CockpitOnCrimsonContainerDark
)

private val LightOemColorScheme = lightColorScheme(
    primary = ArchCobaltLight,
    onPrimary = ArchOnCobaltLight,
    primaryContainer = ArchCobaltContainerLight,
    onPrimaryContainer = ArchOnCobaltContainerLight,
    secondary = ArchEmeraldLight,
    onSecondary = ArchOnEmeraldLight,
    secondaryContainer = ArchEmeraldContainerLight,
    onSecondaryContainer = ArchOnEmeraldContainerLight,
    tertiary = ArchAmberLight,
    onTertiary = ArchOnAmberLight,
    tertiaryContainer = ArchAmberContainerLight,
    onTertiaryContainer = ArchOnAmberContainerLight,
    background = ArchCanvasBg,
    onBackground = ArchTextPrimaryLight,
    surface = ArchCanvasSurface,
    onSurface = ArchTextPrimaryLight,
    surfaceVariant = ArchCanvasSurfaceContainer,
    onSurfaceVariant = ArchTextSecondaryLight,
    surfaceContainerLowest = ArchCanvasSurface,
    surfaceContainerLow = ArchCanvasSurfaceLow,
    surfaceContainer = ArchCanvasSurfaceContainer,
    surfaceContainerHigh = ArchCanvasSurfaceHigh,
    surfaceContainerHighest = ArchCanvasSurfaceHighest,
    outline = ArchOutlineLight,
    outlineVariant = ArchOutlineVariantLight,
    error = ArchCrimsonLight,
    onError = ArchOnCrimsonLight,
    errorContainer = ArchCrimsonContainerLight,
    onErrorContainer = ArchOnCrimsonContainerLight
)

// =============================================================================
// 2–4. CYBER NEON SUITE (Cyber Deck / Neon HUD / Matrix Pad)
// =============================================================================
private val CyberNeonDarkScheme = darkColorScheme(
    primary = Color(0xFFC084FC),
    onPrimary = Color(0xFF240642),
    primaryContainer = Color(0xFF2D1154),
    onPrimaryContainer = Color(0xFFF2D9FF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF022129),
    secondaryContainer = Color(0xFF092D38),
    onSecondaryContainer = Color(0xFFBDF5FF),
    tertiary = Color(0xFFF472B6),
    onTertiary = Color(0xFF3B0722),
    tertiaryContainer = Color(0xFF470D2D),
    onTertiaryContainer = Color(0xFFFFD6EC),
    background = Color(0xFF070614),
    onBackground = Color(0xFFF3F0FF),
    surface = Color(0xFF0F0D24),
    onSurface = Color(0xFFF3F0FF),
    surfaceVariant = Color(0xFF171436),
    onSurfaceVariant = Color(0xFFA5A0C8),
    surfaceContainerLowest = Color(0xFF05040E),
    surfaceContainerLow = Color(0xFF0C0A1E),
    surfaceContainer = Color(0xFF151232),
    surfaceContainerHigh = Color(0xFF1F1B46),
    surfaceContainerHighest = Color(0xFF2B265C),
    outline = Color(0xFF423B7A),
    outlineVariant = Color(0xFF25204D),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3E0412),
    errorContainer = Color(0xFF4C0E1E),
    onErrorContainer = Color(0xFFFFD2DA)
)

private val CyberNeonLightScheme = lightColorScheme(
    primary = Color(0xFF7C3AED),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF0891B2),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = Color(0xFFDB2777),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCE7F3),
    onTertiaryContainer = Color(0xFF500724),
    background = Color(0xFFF5F3FF),
    onBackground = Color(0xFF171230),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171230),
    surfaceVariant = Color(0xFFECE8FA),
    onSurfaceVariant = Color(0xFF5B5380),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF9FF),
    surfaceContainer = Color(0xFFEEEBFA),
    surfaceContainerHigh = Color(0xFFE3DEF7),
    surfaceContainerHighest = Color(0xFFD6CFF2),
    outline = Color(0xFFB5AAE0),
    outlineVariant = Color(0xFFDCD6F2),
    error = Color(0xFFE11D48),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337)
)

// =============================================================================
// 4. INDUSTRIAL TACTICAL (Teenage Engineering — Matte Charcoal + Signal Orange)
// =============================================================================
private val IndustrialDarkScheme = darkColorScheme(
    primary = Color(0xFFFF6422),
    onPrimary = Color(0xFF2B0B00),
    primaryContainer = Color(0xFF3D1605),
    onPrimaryContainer = Color(0xFFFFD8C7),
    secondary = Color(0xFF22C55E),
    onSecondary = Color(0xFF02240E),
    secondaryContainer = Color(0xFF082E15),
    onSecondaryContainer = Color(0xFFBBF7D0),
    tertiary = Color(0xFFFACC15),
    onTertiary = Color(0xFF261E00),
    tertiaryContainer = Color(0xFF382C00),
    onTertiaryContainer = Color(0xFFFEF08A),
    background = Color(0xFF0C0C0D),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF141416),
    onSurface = Color(0xFFF4F4F5),
    surfaceVariant = Color(0xFF1C1C1F),
    onSurfaceVariant = Color(0xFF9E9EA7),
    surfaceContainerLowest = Color(0xFF080809),
    surfaceContainerLow = Color(0xFF111113),
    surfaceContainer = Color(0xFF1A1A1D),
    surfaceContainerHigh = Color(0xFF242429),
    surfaceContainerHighest = Color(0xFF2F2F36),
    outline = Color(0xFF45454E),
    outlineVariant = Color(0xFF2A2A30),
    error = Color(0xFFEF4444),
    onError = Color(0xFF380505),
    errorContainer = Color(0xFF450E0E),
    onErrorContainer = Color(0xFFFECACA)
)

private val IndustrialLightScheme = lightColorScheme(
    primary = Color(0xFFE64A00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE4D6),
    onPrimaryContainer = Color(0xFF431407),
    secondary = Color(0xFF15803D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCFCE7),
    onSecondaryContainer = Color(0xFF052E16),
    tertiary = Color(0xFFCA8A04),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF9C3),
    onTertiaryContainer = Color(0xFF422006),
    background = Color(0xFFEFEFED),
    onBackground = Color(0xFF141416),
    surface = Color(0xFFFAF9F6),
    onSurface = Color(0xFF141416),
    surfaceVariant = Color(0xFFE5E4E0),
    onSurfaceVariant = Color(0xFF57575F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F4F0),
    surfaceContainer = Color(0xFFE8E7E3),
    surfaceContainerHigh = Color(0xFFDCDCD6),
    surfaceContainerHighest = Color(0xFFD0D0C9),
    outline = Color(0xFFA8A8B0),
    outlineVariant = Color(0xFFD5D5CF),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val OemShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

private val IndustrialShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(11.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

/**
 * Preview swatch colors (background, primary accent, secondary accent) for Settings UI cards.
 */
fun stylePresetSwatches(preset: AppStylePreset, darkTheme: Boolean): Triple<Color, Color, Color> =
    when (preset) {
        AppStylePreset.COCKPIT -> if (darkTheme) {
            Triple(CockpitObsidianBg, CockpitCyanDark, CockpitMintDark)
        } else {
            Triple(ArchCanvasBg, ArchCobaltLight, ArchEmeraldLight)
        }
        AppStylePreset.CYBER_HUD -> if (darkTheme) {
            Triple(Color(0xFF070614), Color(0xFF22D3EE), Color(0xFFC084FC))
        } else {
            Triple(Color(0xFFF0FDFA), Color(0xFF0891B2), Color(0xFF7C3AED))
        }
        AppStylePreset.CYBER_MATRIX -> if (darkTheme) {
            Triple(Color(0xFF0B071E), Color(0xFFA855F7), Color(0xFF38BDF8))
        } else {
            Triple(Color(0xFFF5F3FF), Color(0xFF9333EA), Color(0xFF0284C7))
        }
        AppStylePreset.INDUSTRIAL -> if (darkTheme) {
            Triple(Color(0xFF0C0C0D), Color(0xFFFF6422), Color(0xFF22C55E))
        } else {
            Triple(Color(0xFFEFEFED), Color(0xFFE64A00), Color(0xFF15803D))
        }
    }

private fun buildExtendedPalette(
    darkTheme: Boolean,
    preset: AppStylePreset,
    scheme: ColorScheme
): OemExtendedPalette = OemExtendedPalette(
    isDark = darkTheme,
    stylePreset = preset,
    btAccent = scheme.primary,
    blynkAccent = scheme.secondary,
    apAccent = scheme.tertiary,
    activeLed = scheme.secondary,
    pendingLed = scheme.tertiary,
    offlineLed = scheme.onSurfaceVariant,
    terminalBg = if (darkTheme) scheme.surfaceContainerLowest else CockpitTerminalBg,
    terminalTx = scheme.primary,
    terminalRx = CockpitTerminalRx,
    terminalSys = CockpitTerminalSys,
    terminalErr = CockpitTerminalErr
)

@Composable
fun SmartSwitchTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    stylePreset: AppStylePreset = AppStylePreset.COCKPIT,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = when (stylePreset) {
        AppStylePreset.COCKPIT -> if (darkTheme) DarkOemColorScheme else LightOemColorScheme
        AppStylePreset.CYBER_HUD,
        AppStylePreset.CYBER_MATRIX -> if (darkTheme) CyberNeonDarkScheme else CyberNeonLightScheme
        AppStylePreset.INDUSTRIAL -> if (darkTheme) IndustrialDarkScheme else IndustrialLightScheme
    }

    val oemPalette = if (stylePreset == AppStylePreset.COCKPIT) {
        if (darkTheme) DarkOemPalette else LightOemPalette
    } else {
        buildExtendedPalette(darkTheme, stylePreset, colorScheme)
    }

    val shapes = when (stylePreset) {
        AppStylePreset.INDUSTRIAL -> IndustrialShapes
        else -> OemShapes
    }

    CompositionLocalProvider(LocalOemPalette provides oemPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OemTypography,
            shapes = shapes,
            content = content
        )
    }
}
