package id.sarama.smartiot.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.DoorSliding
import androidx.compose.material.icons.outlined.Light
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Outlet
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WindPower
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DoorSliding
import androidx.compose.material.icons.rounded.Light
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Outlet
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WindPower
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import id.sarama.smartiot.model.RelayIconType

@Immutable
data class RelayAccentSignature(
    val accent: Color,
    val onAccent: Color,
    val surfaceTint: Color,
    val glow: Color
)

fun relayIconFor(type: RelayIconType, active: Boolean): ImageVector = if (active) {
    when (type) {
        RelayIconType.BULB -> Icons.Rounded.Lightbulb
        RelayIconType.CEILING_LIGHT -> Icons.Rounded.Light
        RelayIconType.FAN -> Icons.Rounded.WindPower
        RelayIconType.AC -> Icons.Rounded.AcUnit
        RelayIconType.OUTLET -> Icons.Rounded.Outlet
        RelayIconType.TV -> Icons.Rounded.Tv
        RelayIconType.OUTDOOR -> Icons.Rounded.WbSunny
        RelayIconType.PUMP -> Icons.Rounded.WaterDrop
        RelayIconType.GARAGE -> Icons.Rounded.DoorSliding
        RelayIconType.ROUTER -> Icons.Rounded.Router
        RelayIconType.APPLIANCE -> Icons.Rounded.Coffee
        RelayIconType.POWER -> Icons.Rounded.PowerSettingsNew
    }
} else {
    when (type) {
        RelayIconType.BULB -> Icons.Outlined.Lightbulb
        RelayIconType.CEILING_LIGHT -> Icons.Outlined.Light
        RelayIconType.FAN -> Icons.Outlined.WindPower
        RelayIconType.AC -> Icons.Outlined.AcUnit
        RelayIconType.OUTLET -> Icons.Outlined.Outlet
        RelayIconType.TV -> Icons.Outlined.Tv
        RelayIconType.OUTDOOR -> Icons.Outlined.WbSunny
        RelayIconType.PUMP -> Icons.Outlined.WaterDrop
        RelayIconType.GARAGE -> Icons.Outlined.DoorSliding
        RelayIconType.ROUTER -> Icons.Outlined.Router
        RelayIconType.APPLIANCE -> Icons.Outlined.Coffee
        RelayIconType.POWER -> Icons.Outlined.Bolt
    }
}

/**
 * Curated per-appliance & per-channel hardware LED signature so the 8-channel
 * switch panel has immediate spatial identity rather than 8 monochrome boxes.
 */
fun relayAccentFor(
    type: RelayIconType,
    channelIndex: Int,
    isDark: Boolean
): RelayAccentSignature {
    if (isDark) {
        val (accent, onAccent, tint) = when (type) {
            RelayIconType.BULB, RelayIconType.CEILING_LIGHT ->
                Triple(Color(0xFFFBBF24), Color(0xFF281700), Color(0xFF2C2008))
            RelayIconType.OUTDOOR ->
                Triple(Color(0xFFFB923C), Color(0xFF2E1200), Color(0xFF2F190B))
            RelayIconType.AC ->
                Triple(Color(0xFF38BDF8), Color(0xFF031926), Color(0xFF0A2436))
            RelayIconType.FAN ->
                Triple(Color(0xFF2DD4BF), Color(0xFF022420), Color(0xFF092A26))
            RelayIconType.PUMP ->
                Triple(Color(0xFF60A5FA), Color(0xFF061B38), Color(0xFF0E223E))
            RelayIconType.OUTLET ->
                Triple(Color(0xFF34D399), Color(0xFF022618), Color(0xFF082B1E))
            RelayIconType.TV ->
                Triple(Color(0xFFA78BFA), Color(0xFF1D0D3E), Color(0xFF1F1638))
            RelayIconType.ROUTER ->
                Triple(Color(0xFF818CF8), Color(0xFF111542), Color(0xFF181C3E))
            RelayIconType.GARAGE ->
                Triple(Color(0xFFFB7185), Color(0xFF330610), Color(0xFF33111A))
            RelayIconType.APPLIANCE ->
                Triple(Color(0xFFF472B6), Color(0xFF31071E), Color(0xFF301125))
            RelayIconType.POWER -> darkChannelSpectrum(channelIndex)
        }
        return RelayAccentSignature(
            accent = accent,
            onAccent = onAccent,
            surfaceTint = tint,
            glow = accent.copy(alpha = 0.28f)
        )
    } else {
        val (accent, onAccent, tint) = when (type) {
            RelayIconType.BULB, RelayIconType.CEILING_LIGHT ->
                Triple(Color(0xFFD97706), Color(0xFFFFFFFF), Color(0xFFFEF3C7))
            RelayIconType.OUTDOOR ->
                Triple(Color(0xFFEA580C), Color(0xFFFFFFFF), Color(0xFFFFEDD5))
            RelayIconType.AC ->
                Triple(Color(0xFF0284C7), Color(0xFFFFFFFF), Color(0xFFE0F2FE))
            RelayIconType.FAN ->
                Triple(Color(0xFF0D9488), Color(0xFFFFFFFF), Color(0xFFCCFBF1))
            RelayIconType.PUMP ->
                Triple(Color(0xFF2563EB), Color(0xFFFFFFFF), Color(0xFFDBEAFE))
            RelayIconType.OUTLET ->
                Triple(Color(0xFF059669), Color(0xFFFFFFFF), Color(0xFFD1FAE5))
            RelayIconType.TV ->
                Triple(Color(0xFF7C3AED), Color(0xFFFFFFFF), Color(0xFFEDE9FE))
            RelayIconType.ROUTER ->
                Triple(Color(0xFF4F46E5), Color(0xFFFFFFFF), Color(0xFFE0E7FF))
            RelayIconType.GARAGE ->
                Triple(Color(0xFFE11D48), Color(0xFFFFFFFF), Color(0xFFFFE4E6))
            RelayIconType.APPLIANCE ->
                Triple(Color(0xFFDB2777), Color(0xFFFFFFFF), Color(0xFFFCE7F3))
            RelayIconType.POWER -> lightChannelSpectrum(channelIndex)
        }
        return RelayAccentSignature(
            accent = accent,
            onAccent = onAccent,
            surfaceTint = tint,
            glow = accent.copy(alpha = 0.20f)
        )
    }
}

private fun darkChannelSpectrum(index: Int): Triple<Color, Color, Color> = when (index % 8) {
    0 -> Triple(Color(0xFFFBBF24), Color(0xFF281700), Color(0xFF2C2008)) // CH1 Warm Amber
    1 -> Triple(Color(0xFF38BDF8), Color(0xFF031926), Color(0xFF0A2436)) // CH2 Sky Cyan
    2 -> Triple(Color(0xFF34D399), Color(0xFF022618), Color(0xFF082B1E)) // CH3 Emerald
    3 -> Triple(Color(0xFFA78BFA), Color(0xFF1D0D3E), Color(0xFF1F1638)) // CH4 Violet
    4 -> Triple(Color(0xFFFB923C), Color(0xFF2E1200), Color(0xFF2F190B)) // CH5 Sunset Copper
    5 -> Triple(Color(0xFF2DD4BF), Color(0xFF022420), Color(0xFF092A26)) // CH6 Aero Teal
    6 -> Triple(Color(0xFF60A5FA), Color(0xFF061B38), Color(0xFF0E223E)) // CH7 Cobalt Azure
    else -> Triple(Color(0xFFFB7185), Color(0xFF330610), Color(0xFF33111A)) // CH8 Signal Rose
}

private fun lightChannelSpectrum(index: Int): Triple<Color, Color, Color> = when (index % 8) {
    0 -> Triple(Color(0xFFD97706), Color(0xFFFFFFFF), Color(0xFFFEF3C7))
    1 -> Triple(Color(0xFF0284C7), Color(0xFFFFFFFF), Color(0xFFE0F2FE))
    2 -> Triple(Color(0xFF059669), Color(0xFFFFFFFF), Color(0xFFD1FAE5))
    3 -> Triple(Color(0xFF7C3AED), Color(0xFFFFFFFF), Color(0xFFEDE9FE))
    4 -> Triple(Color(0xFFEA580C), Color(0xFFFFFFFF), Color(0xFFFFEDD5))
    5 -> Triple(Color(0xFF0D9488), Color(0xFFFFFFFF), Color(0xFFCCFBF1))
    6 -> Triple(Color(0xFF2563EB), Color(0xFFFFFFFF), Color(0xFFDBEAFE))
    else -> Triple(Color(0xFFE11D48), Color(0xFFFFFFFF), Color(0xFFFFE4E6))
}
