package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "a9_settings")

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val showOsdOverlay: Boolean = true,
    val showTimestamp: Boolean = true,
    val keepScreenOn: Boolean = true,
    val autoReconnectSec: Int = 5,
    val motionSensitivity: Float = 0.55f,
    val motionAutoSnapshot: Boolean = false,
    val saveToGallery: Boolean = true,
    val burstIntervalMs: Int = 1000,
    val snapshotPollingMs: Int = 350,
    val defaultBridgePort: Int = 8557,
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SHOW_OSD = booleanPreferencesKey("show_osd")
        val SHOW_TIMESTAMP = booleanPreferencesKey("show_timestamp")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_RECONNECT_SEC = intPreferencesKey("auto_reconnect_sec")
        val MOTION_SENSITIVITY = floatPreferencesKey("motion_sensitivity")
        val MOTION_AUTO_SNAPSHOT = booleanPreferencesKey("motion_auto_snapshot")
        val SAVE_TO_GALLERY = booleanPreferencesKey("save_to_gallery")
        val BURST_INTERVAL_MS = intPreferencesKey("burst_interval_ms")
        val SNAPSHOT_POLLING_MS = intPreferencesKey("snapshot_polling_ms")
        val DEFAULT_BRIDGE_PORT = intPreferencesKey("default_bridge_port")
    }

    val preferences: Flow<AppPreferences> = context.settingsDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.DARK,
            showOsdOverlay = prefs[Keys.SHOW_OSD] ?: true,
            showTimestamp = prefs[Keys.SHOW_TIMESTAMP] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            autoReconnectSec = prefs[Keys.AUTO_RECONNECT_SEC] ?: 5,
            motionSensitivity = prefs[Keys.MOTION_SENSITIVITY] ?: 0.55f,
            motionAutoSnapshot = prefs[Keys.MOTION_AUTO_SNAPSHOT] ?: false,
            saveToGallery = prefs[Keys.SAVE_TO_GALLERY] ?: true,
            burstIntervalMs = prefs[Keys.BURST_INTERVAL_MS] ?: 1000,
            snapshotPollingMs = prefs[Keys.SNAPSHOT_POLLING_MS] ?: 350,
            defaultBridgePort = prefs[Keys.DEFAULT_BRIDGE_PORT] ?: 8557,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setShowOsd(show: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_OSD] = show }
    }

    suspend fun setShowTimestamp(show: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_TIMESTAMP] = show }
    }

    suspend fun setKeepScreenOn(keep: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_SCREEN_ON] = keep }
    }

    suspend fun setAutoReconnectSec(sec: Int) {
        context.settingsDataStore.edit { it[Keys.AUTO_RECONNECT_SEC] = sec.coerceIn(0, 60) }
    }

    suspend fun setMotionSensitivity(value: Float) {
        context.settingsDataStore.edit { it[Keys.MOTION_SENSITIVITY] = value.coerceIn(0.1f, 0.95f) }
    }

    suspend fun setMotionAutoSnapshot(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.MOTION_AUTO_SNAPSHOT] = enabled }
    }

    suspend fun setSaveToGallery(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SAVE_TO_GALLERY] = enabled }
    }

    suspend fun setBurstIntervalMs(ms: Int) {
        context.settingsDataStore.edit { it[Keys.BURST_INTERVAL_MS] = ms.coerceIn(250, 10_000) }
    }

    suspend fun setSnapshotPollingMs(ms: Int) {
        context.settingsDataStore.edit { it[Keys.SNAPSHOT_POLLING_MS] = ms.coerceIn(100, 3000) }
    }

    suspend fun setDefaultBridgePort(port: Int) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_BRIDGE_PORT] = port.coerceIn(1, 65535) }
    }
}
