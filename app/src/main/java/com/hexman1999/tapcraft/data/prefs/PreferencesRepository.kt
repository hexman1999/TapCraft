package com.hexman1999.tapcraft.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hexman1999.tapcraft.data.model.UserPreferences
import com.hexman1999.tapcraft.nfc.TaskStackOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tapcraft_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val VIBRATE_ON_SCAN = booleanPreferencesKey("vibrate_on_scan")
        val SOUND_ON_SCAN = booleanPreferencesKey("sound_on_scan")
        val AUTO_OPEN_URL = booleanPreferencesKey("auto_open_url")
        val TASK_DELAY_MS = intPreferencesKey("task_delay_ms")
        val TASK_STOP_ON_ERROR = booleanPreferencesKey("task_stop_on_error")
        val MIFARE_KEY_ENCODING = stringPreferencesKey("mifare_key_encoding")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            vibrateOnScan = prefs[Keys.VIBRATE_ON_SCAN] ?: true,
            soundOnScan = prefs[Keys.SOUND_ON_SCAN] ?: true,
            autoOpenUrl = prefs[Keys.AUTO_OPEN_URL] ?: false,
            taskDelayMs = prefs[Keys.TASK_DELAY_MS] ?: 0,
            taskStopOnError = prefs[Keys.TASK_STOP_ON_ERROR] ?: false
        )
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setVibrateOnScan(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VIBRATE_ON_SCAN] = enabled }
    }

    suspend fun setSoundOnScan(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ON_SCAN] = enabled }
    }

    suspend fun setAutoOpenUrl(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_OPEN_URL] = enabled }
    }

    suspend fun setTaskDelayMs(delayMs: Int) {
        context.dataStore.edit { it[Keys.TASK_DELAY_MS] = TaskStackOptions.clampDelay(delayMs) }
    }

    /** How a typed password became six key bytes on the last card that answered, once we know. */
    suspend fun setMifareKeyEncoding(label: String) {
        context.dataStore.edit { it[Keys.MIFARE_KEY_ENCODING] = label }
    }

    suspend fun setTaskStopOnError(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TASK_STOP_ON_ERROR] = enabled }
    }
}
