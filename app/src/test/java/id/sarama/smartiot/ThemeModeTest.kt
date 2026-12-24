package id.sarama.smartiot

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
}
