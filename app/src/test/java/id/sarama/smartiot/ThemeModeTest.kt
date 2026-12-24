package id.sarama.smartiot

import id.sarama.smartiot.model.AppStylePreset
import id.sarama.smartiot.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {
    @Test
    fun nextCyclesDarkLightSystem() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.DARK.next())
        assertEquals(ThemeMode.SYSTEM, ThemeMode.LIGHT.next())
        assertEquals(ThemeMode.DARK, ThemeMode.SYSTEM.next())
    }

    @Test
    fun nextCyclesVisualStylePresets() {
        assertEquals(4, AppStylePreset.entries.size)
        assertEquals(AppStylePreset.CYBER_HUD, AppStylePreset.COCKPIT.next())
        assertEquals(AppStylePreset.CYBER_MATRIX, AppStylePreset.CYBER_HUD.next())
        assertEquals(AppStylePreset.INDUSTRIAL, AppStylePreset.CYBER_MATRIX.next())
        assertEquals(AppStylePreset.COCKPIT, AppStylePreset.INDUSTRIAL.next())
    }
}
