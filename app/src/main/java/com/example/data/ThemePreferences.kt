package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "cadence_preferences")

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System"),
}

class ThemePreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val preferredVoiceKey = stringPreferencesKey("preferred_voice")

    val themeMode: Flow<ThemeMode> = context.themeDataStore.data.map { prefs ->
        val raw = prefs[themeKey]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    val preferredVoiceId: Flow<String?> = context.themeDataStore.data.map { prefs ->
        prefs[preferredVoiceKey]
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.themeDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setPreferredVoiceId(voiceId: String?) {
        context.themeDataStore.edit { prefs ->
            if (voiceId == null) prefs.remove(preferredVoiceKey)
            else prefs[preferredVoiceKey] = voiceId
        }
    }
}
