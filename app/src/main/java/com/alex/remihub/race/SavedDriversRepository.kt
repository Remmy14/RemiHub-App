package com.alex.remihub.race

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.savedDriversDataStore by preferencesDataStore("race_saved_drivers")

class SavedDriversRepository(private val context: Context) {
    private fun key(poolId: Int) = stringSetPreferencesKey("pool_$poolId")

    fun savedNumbers(poolId: Int): Flow<Set<String>> =
        context.savedDriversDataStore.data.map { it[key(poolId)] ?: emptySet() }

    suspend fun toggle(poolId: Int, number: String) {
        context.savedDriversDataStore.edit { preferences ->
            val current = preferences[key(poolId)] ?: emptySet()
            preferences[key(poolId)] = if (number in current) current - number else current + number
        }
    }

    suspend fun clear(poolId: Int) {
        context.savedDriversDataStore.edit { it.remove(key(poolId)) }
    }
}
