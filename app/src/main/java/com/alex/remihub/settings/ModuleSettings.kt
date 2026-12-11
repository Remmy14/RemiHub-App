package com.alex.remihub.settings

import com.alex.remihub.Screen

data class ModuleConfig(
    val route: String,
    val title: String,
    val imageRes: Int,
    val defaultOrder: Int,
    val visible: Boolean = true
)

data class ModuleSettings(
    val route: String,
    val visible: Boolean,
    val sortOrder: Int
)

/** Reorder only the displayed tiles, leaving inaccessible tiles and their order untouched. */
fun reorderAvailableModules(
    allSettings: List<ModuleSettings>,
    reorderedAvailable: List<ModuleSettings>
): List<ModuleSettings> {
    val routes = reorderedAvailable.map { it.route }.toSet()
    val slots = allSettings.filter { it.route in routes }.map { it.sortOrder }.sorted()
    val changes = reorderedAvailable.mapIndexed { index, setting ->
        setting.route to setting.copy(
            sortOrder = slots[index],
            visible = setting.route == Screen.Settings.route || setting.visible
        )
    }.toMap()
    return allSettings.map { changes[it.route] ?: it }
}

/** Reset the rows the user can edit without erasing inaccessible tile preferences. */
fun resetAvailableModules(
    allSettings: List<ModuleSettings>,
    availableModules: List<ModuleConfig>
): List<ModuleSettings> {
    val defaults = availableModules.associateBy { it.route }
    return allSettings.map { setting ->
        defaults[setting.route]?.let { setting.copy(visible = true, sortOrder = it.defaultOrder) }
            ?: setting
    }
}
