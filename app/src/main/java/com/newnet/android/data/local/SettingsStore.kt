package com.newnet.android.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.newnet.android.core.navigation.TabVisibility
import com.newnet.android.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "newnet_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val scrobblingEnabled: Boolean = true,
    val liveSpeedEnabled: Boolean = false,
    val lastSpeedPingMs: Int = 0,
    val lastSpeedDownMbps: Double = 0.0,
    val lastSpeedUpMbps: Double = 0.0,
    val keepAwakeEnabled: Boolean = false,
    val keepAwakeEndEpochMs: Long = 0L,
    val keepAwakeDurationMinutes: Int = 0,
    val keepAwakeDisableOnLock: Boolean = true,
    val ytdlpVersion: String = "",
    val lastNotifiedUpdateTag: String = "",
    val skippedUpdateTag: String = "",
    val enabledTabs: Set<String> = TabVisibility.DEFAULT_ENABLED,
    val tabOrder: List<String> = TabVisibility.ORDERED_ROUTES,
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SCROBBLING_ENABLED = booleanPreferencesKey("scrobbling_enabled")
        val LIVE_SPEED_ENABLED = booleanPreferencesKey("live_speed_enabled")
        val LAST_SPEED_PING_MS = intPreferencesKey("last_speed_ping_ms")
        val LAST_SPEED_DOWN_MBPS = doublePreferencesKey("last_speed_down_mbps")
        val LAST_SPEED_UP_MBPS = doublePreferencesKey("last_speed_up_mbps")
        val KEEP_AWAKE_ENABLED = booleanPreferencesKey("keep_awake_enabled")
        val KEEP_AWAKE_END_EPOCH_MS = longPreferencesKey("keep_awake_end_epoch_ms")
        val KEEP_AWAKE_DURATION_MINUTES = intPreferencesKey("keep_awake_duration_minutes")
        val KEEP_AWAKE_DISABLE_ON_LOCK = booleanPreferencesKey("keep_awake_disable_on_lock")
        val YTDLP_VERSION = stringPreferencesKey("ytdlp_version")
        val LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
        val ENABLED_TABS = stringSetPreferencesKey("enabled_tabs")
        val TAB_ORDER = stringPreferencesKey("tab_order")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM)
        AppSettings(
            themeMode = themeMode,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            scrobblingEnabled = prefs[Keys.SCROBBLING_ENABLED] ?: true,
            liveSpeedEnabled = prefs[Keys.LIVE_SPEED_ENABLED] ?: false,
            lastSpeedPingMs = prefs[Keys.LAST_SPEED_PING_MS] ?: 0,
            lastSpeedDownMbps = prefs[Keys.LAST_SPEED_DOWN_MBPS] ?: 0.0,
            lastSpeedUpMbps = prefs[Keys.LAST_SPEED_UP_MBPS] ?: 0.0,
            keepAwakeEnabled = prefs[Keys.KEEP_AWAKE_ENABLED] ?: false,
            keepAwakeEndEpochMs = prefs[Keys.KEEP_AWAKE_END_EPOCH_MS] ?: 0L,
            keepAwakeDurationMinutes = prefs[Keys.KEEP_AWAKE_DURATION_MINUTES] ?: 0,
            keepAwakeDisableOnLock = prefs[Keys.KEEP_AWAKE_DISABLE_ON_LOCK] ?: true,
            ytdlpVersion = prefs[Keys.YTDLP_VERSION] ?: "",
            lastNotifiedUpdateTag = prefs[Keys.LAST_NOTIFIED_UPDATE_TAG] ?: "",
            skippedUpdateTag = prefs[Keys.SKIPPED_UPDATE_TAG] ?: "",
            enabledTabs = TabVisibility.sanitize(prefs[Keys.ENABLED_TABS] ?: TabVisibility.DEFAULT_ENABLED),
            tabOrder = TabVisibility.sanitizeOrder(
                prefs[Keys.TAB_ORDER]?.split(',')?.map { it.trim() }.orEmpty(),
            ),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setScrobblingEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SCROBBLING_ENABLED] = enabled }
    }

    suspend fun setLiveSpeedEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LIVE_SPEED_ENABLED] = enabled }
    }

    suspend fun setLastSpeedTest(pingMs: Int, downloadMbps: Double, uploadMbps: Double) {
        context.settingsDataStore.edit {
            it[Keys.LAST_SPEED_PING_MS] = pingMs
            it[Keys.LAST_SPEED_DOWN_MBPS] = downloadMbps
            it[Keys.LAST_SPEED_UP_MBPS] = uploadMbps
        }
    }

    suspend fun setKeepAwakeEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_AWAKE_ENABLED] = enabled }
    }

    suspend fun setKeepAwakeSession(enabled: Boolean, endEpochMs: Long, durationMinutes: Int? = null) {
        context.settingsDataStore.edit {
            it[Keys.KEEP_AWAKE_ENABLED] = enabled
            it[Keys.KEEP_AWAKE_END_EPOCH_MS] = endEpochMs
            if (durationMinutes != null) {
                it[Keys.KEEP_AWAKE_DURATION_MINUTES] = durationMinutes
            }
        }
    }

    suspend fun setKeepAwakeDisableOnLock(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_AWAKE_DISABLE_ON_LOCK] = enabled }
    }

    suspend fun setYtdlpVersion(version: String) {
        context.settingsDataStore.edit { it[Keys.YTDLP_VERSION] = version }
    }

    suspend fun setLastNotifiedUpdateTag(tag: String) {
        context.settingsDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_TAG] = tag }
    }

    suspend fun setSkippedUpdateTag(tag: String) {
        context.settingsDataStore.edit { it[Keys.SKIPPED_UPDATE_TAG] = tag }
    }

    suspend fun setEnabledTabs(tabs: Set<String>) {
        context.settingsDataStore.edit { it[Keys.ENABLED_TABS] = TabVisibility.sanitize(tabs) }
    }

    suspend fun setTabOrder(order: List<String>) {
        context.settingsDataStore.edit {
            it[Keys.TAB_ORDER] = TabVisibility.sanitizeOrder(order).joinToString(",")
        }
    }
}
