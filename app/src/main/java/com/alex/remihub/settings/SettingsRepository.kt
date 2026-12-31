package com.alex.remihub.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.moduleSettingsDataStore by preferencesDataStore("module_settings")

interface ModuleSettingsStore {
    fun getModuleSettings(defaultModules: List<ModuleConfig>): Flow<List<ModuleSettings>>
    suspend fun saveModuleSettings(settings: List<ModuleSettings>)
}

class SettingsRepository(private val context: Context) : ModuleSettingsStore {

    private val moduleSettingsKey = stringPreferencesKey("module_settings")

    override fun getModuleSettings(defaultModules: List<ModuleConfig>): Flow<List<ModuleSettings>> {
        return context.moduleSettingsDataStore.data.map { preferences ->
            val saved = preferences[moduleSettingsKey]

            if (saved.isNullOrBlank()) {
                defaultModules.map {
                    ModuleSettings(
                        route = it.route,
                        visible = it.visible,
                        sortOrder = it.defaultOrder
                    )
                }
            } else {
                parseSettings(saved, defaultModules)
            }
        }
    }

    override suspend fun saveModuleSettings(settings: List<ModuleSettings>) {
        context.moduleSettingsDataStore.edit { preferences ->
            preferences[moduleSettingsKey] = settings.joinToString("|") {
                "${it.route},${it.visible},${it.sortOrder}"
            }
        }
    }

    suspend fun reset(defaultModules: List<ModuleConfig>) {
        saveModuleSettings(
            defaultModules.map {
                ModuleSettings(
                    route = it.route,
                    visible = true,
                    sortOrder = it.defaultOrder
                )
            }
        )
    }

    private fun parseSettings(
        saved: String,
        defaultModules: List<ModuleConfig>
    ): List<ModuleSettings> {
        val savedByRoute = saved.split("|")
            .mapNotNull { item ->
                val parts = item.split(",")
                if (parts.size != 3) return@mapNotNull null

                ModuleSettings(
                    route = parts[0],
                    visible = parts[1].toBoolean(),
                    sortOrder = parts[2].toIntOrNull() ?: 999
                )
            }
            .associateBy { it.route }

        return defaultModules.map { module ->
            savedByRoute[module.route] ?: ModuleSettings(
                route = module.route,
                visible = module.visible,
                sortOrder = module.defaultOrder
            )
        }
    }
}
