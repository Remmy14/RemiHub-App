package com.alex.remihub.plex

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.plexDisplayDataStore by preferencesDataStore("plex_display_preferences")

class PlexDisplayPreferences(private val context: Context) {
    private val completedWindowKey = stringPreferencesKey("completed_window")

    val completedWindow: Flow<String> = context.plexDisplayDataStore.data.map { preferences ->
        completedWindowOrDefault(preferences[completedWindowKey])
    }

    suspend fun setCompletedWindow(value: String) {
        require(value in PLEX_HISTORY_WINDOWS)
        context.plexDisplayDataStore.edit { it[completedWindowKey] = value }
    }
}
