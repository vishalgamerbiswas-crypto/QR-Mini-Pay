package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "upi_qr_studio_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TOTAL_GENERATED_LIFETIME = intPreferencesKey("total_generated_lifetime")
    }

    val themePreference: Flow<ThemePreference> = context.dataStore.data.map { prefs ->
        when (prefs[Keys.THEME_MODE]) {
            ThemePreference.LIGHT.name -> ThemePreference.LIGHT
            ThemePreference.DARK.name -> ThemePreference.DARK
            else -> ThemePreference.SYSTEM
        }
    }

    val totalGeneratedLifetime: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.TOTAL_GENERATED_LIFETIME] ?: 0
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = preference.name
        }
    }

    suspend fun incrementTotalGenerated() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TOTAL_GENERATED_LIFETIME] ?: 0
            prefs[Keys.TOTAL_GENERATED_LIFETIME] = current + 1
        }
    }
}
