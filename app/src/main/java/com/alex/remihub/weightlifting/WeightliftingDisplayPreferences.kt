package com.alex.remihub.weightlifting

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.weightliftingDisplayPreferencesDataStore by preferencesDataStore("weightlifting_display_preferences")

class WeightliftingDisplayPreferences(private val context: Context) {
    private val keepScreenOnKey = booleanPreferencesKey("keep_screen_on")

    val keepScreenOn: Flow<Boolean> = context.weightliftingDisplayPreferencesDataStore.data.map { preferences ->
        preferences[keepScreenOnKey] ?: false
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.weightliftingDisplayPreferencesDataStore.edit { preferences ->
            preferences[keepScreenOnKey] = enabled
        }
    }
}
