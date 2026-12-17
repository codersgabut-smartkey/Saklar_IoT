package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.DoorSliding
import androidx.compose.material.icons.outlined.Light
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Outlet
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WindPower
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Bolt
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
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.model.RelayIconType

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
