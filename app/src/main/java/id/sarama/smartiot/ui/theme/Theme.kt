package id.sarama.smartiot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import id.sarama.smartiot.model.ThemeMode

@Immutable
data class OemExtendedPalette(
    val isDark: Boolean,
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

val OemShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun SmartSwitchTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (darkTheme) DarkOemColorScheme else LightOemColorScheme
    val oemPalette = if (darkTheme) DarkOemPalette else LightOemPalette

    CompositionLocalProvider(LocalOemPalette provides oemPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OemTypography,
            shapes = OemShapes,
            content = content
        )
    }
}
