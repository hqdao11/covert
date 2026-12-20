package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "monoconvert_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultImageQuality: Int = 100,
    val defaultMp3Bitrate: Int = 128,
    val autoSaveToDevice: Boolean = true,
    val quickNotificationEnabled: Boolean = false
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_IMAGE_QUALITY = intPreferencesKey("default_image_quality")
        val DEFAULT_MP3_BITRATE = intPreferencesKey("default_mp3_bitrate")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_to_device")
        val QUICK_NOTIFICATION = booleanPreferencesKey("quick_notification_enabled")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.DARK)
        UserPreferences(
            themeMode = theme,
            defaultImageQuality = prefs[Keys.DEFAULT_IMAGE_QUALITY] ?: 100,
            defaultMp3Bitrate = prefs[Keys.DEFAULT_MP3_BITRATE] ?: 128,
            autoSaveToDevice = prefs[Keys.AUTO_SAVE] ?: true,
            quickNotificationEnabled = prefs[Keys.QUICK_NOTIFICATION] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultImageQuality(quality: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_IMAGE_QUALITY] = quality.coerceIn(10, 100) }
    }

    suspend fun setDefaultMp3Bitrate(bitrate: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_MP3_BITRATE] = bitrate }
    }

    suspend fun setAutoSave(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setQuickNotificationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.QUICK_NOTIFICATION] = enabled }
    }
}
