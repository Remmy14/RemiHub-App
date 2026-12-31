package com.alex.remihub.agent

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.quotaPaceDataStore by preferencesDataStore("codex_quota_pace")

class QuotaPacePreferences(private val context: Context) {
    private val key = intPreferencesKey("on_pace_range")
    val range = context.quotaPaceDataStore.data.map { it[key]?.takeIf { value -> value in 0..100 } ?: QuotaPaceMath.DEFAULT_RANGE }

    suspend fun save(value: Int) {
        require(value in 0..100)
        context.quotaPaceDataStore.edit { it[key] = value }
    }
}
