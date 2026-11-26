package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "csc_seva_prefs")

enum class ThemePreference {
    SYSTEM, LIGHT, DARK
}

class PreferencesManager(private val context: Context) {

    private object Keys {
        val THEME_MODE = intPreferencesKey("theme_mode")
        val LARGE_READER_TEXT = booleanPreferencesKey("large_reader_text")
    }

    val themePreference: Flow<ThemePreference> = context.dataStore.data.map { prefs ->
        when (prefs[Keys.THEME_MODE]) {
            1 -> ThemePreference.LIGHT
            2 -> ThemePreference.DARK
            else -> ThemePreference.SYSTEM
        }
    }

    val largeReaderText: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.LARGE_READER_TEXT] ?: false
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = when (preference) {
                ThemePreference.SYSTEM -> 0
                ThemePreference.LIGHT -> 1
                ThemePreference.DARK -> 2
            }
        }
    }

    suspend fun setLargeReaderText(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LARGE_READER_TEXT] = enabled
        }
    }
}
