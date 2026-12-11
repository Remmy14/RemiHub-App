package com.alex.remihub.settings

import com.alex.remihub.Screen
import org.junit.Assert.assertEquals
import org.junit.Test

class ModuleSettingsTest {
    private val race = ModuleSettings(Screen.RaceDay.route, true, 0)
    private val pool = ModuleSettings(Screen.Pool.route, false, 3)
    private val weather = ModuleSettings(Screen.Weather.route, true, 8)
    private val settings = ModuleSettings(Screen.Settings.route, true, 11)
    private val saved = listOf(race, pool, weather, settings)

    @Test fun reorderingAvailableTilesPreservesRevokedTilePreferences() {
        val result = reorderAvailableModules(saved, listOf(weather, race, settings))
        assertEquals(pool, result.first { it.route == Screen.Pool.route })
        assertEquals(0, result.first { it.route == Screen.Weather.route }.sortOrder)
        assertEquals(8, result.first { it.route == Screen.RaceDay.route }.sortOrder)
        assertEquals(11, result.first { it.route == Screen.Settings.route }.sortOrder)
    }

    @Test fun resetOnlyChangesTilesCurrentlyAvailableForEditing() {
        val available = listOf(
            ModuleConfig(Screen.RaceDay.route, "Race", 0, 0),
            ModuleConfig(Screen.Weather.route, "Weather", 0, 2),
            ModuleConfig(Screen.Settings.route, "Settings", 0, 8)
        )
        val result = resetAvailableModules(saved, available)
        assertEquals(pool, result.first { it.route == Screen.Pool.route })
        assertEquals(2, result.first { it.route == Screen.Weather.route }.sortOrder)
        assertEquals(8, result.first { it.route == Screen.Settings.route }.sortOrder)
    }

    @Test fun publicOnlyTileOrderDuringOutageKeepsEveryPrivatePreference() {
        val publicModules = listOf(
            ModuleConfig(Screen.RaceDay.route, "Race", 0, 0),
            ModuleConfig(Screen.Settings.route, "Settings", 0, 8)
        )
        val result = resetAvailableModules(saved, publicModules)
        assertEquals(pool, result.first { it.route == Screen.Pool.route })
        assertEquals(weather, result.first { it.route == Screen.Weather.route })
    }
}
