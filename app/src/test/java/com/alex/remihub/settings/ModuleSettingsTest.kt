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

    @Test fun oldCodexTileIsDroppedWithoutChangingSavedLayout() {
        val modules = listOf(
            ModuleConfig(Screen.Agent.route, "Agent", 0, 16),
            ModuleConfig(Screen.ServiceHealth.route, "Service Health", 0, 22),
            ModuleConfig(Screen.Settings.route, "Settings", 0, 8)
        )
        val restored = parseModuleSettings(
            "${Screen.Settings.route},true,1|codex_usage,true,2|${Screen.Agent.route},false,5|${Screen.ServiceHealth.route},true,9",
            modules
        )
        assertEquals(listOf(Screen.Agent.route, Screen.ServiceHealth.route, Screen.Settings.route), restored.map { it.route })
        assertEquals(ModuleSettings(Screen.Agent.route, false, 5), restored[0])
        assertEquals(ModuleSettings(Screen.ServiceHealth.route, true, 9), restored[1])
        assertEquals(ModuleSettings(Screen.Settings.route, true, 1), restored[2])
        assertEquals(listOf(Screen.Settings.route, Screen.ServiceHealth.route),
            restored.filter { it.visible }.sortedBy { it.sortOrder }.map { it.route })
    }
}
