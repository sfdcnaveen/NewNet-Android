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
import androidx.datastore.preferences.preferencesDataStore
import com.newnet.android.core.network.PublicIpHistory
import com.newnet.android.core.network.PublicIpHistoryEntry
import com.newnet.android.core.network.SavedEndpoint
import com.newnet.android.core.network.SpeedTestHistory
import com.newnet.android.core.network.SpeedTestHistoryEntry
import com.newnet.android.core.network.TlsAndHttpModels
import com.newnet.android.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "newnet_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val liveSpeedEnabled: Boolean = false,
    val lastSpeedPingMs: Int = 0,
    val lastSpeedDownMbps: Double = 0.0,
    val lastSpeedUpMbps: Double = 0.0,
    val keepAwakeEnabled: Boolean = false,
    val keepAwakeEndEpochMs: Long = 0L,
    val keepAwakeDurationMinutes: Int = 0,
    val keepAwakeDisableOnLock: Boolean = true,
    val lastNotifiedUpdateTag: String = "",
    val skippedUpdateTag: String = "",
    val speedTestHistory: List<SpeedTestHistoryEntry> = emptyList(),
    val publicIpHistory: List<PublicIpHistoryEntry> = emptyList(),
    val lastPublicIp: String = "",
    val lastEdgePop: String = "",
    val lastCountryCode: String = "",
    val savedEndpoints: List<SavedEndpoint> = emptyList(),
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LIVE_SPEED_ENABLED = booleanPreferencesKey("live_speed_enabled")
        val LAST_SPEED_PING_MS = intPreferencesKey("last_speed_ping_ms")
        val LAST_SPEED_DOWN_MBPS = doublePreferencesKey("last_speed_down_mbps")
        val LAST_SPEED_UP_MBPS = doublePreferencesKey("last_speed_up_mbps")
        val KEEP_AWAKE_ENABLED = booleanPreferencesKey("keep_awake_enabled")
        val KEEP_AWAKE_END_EPOCH_MS = longPreferencesKey("keep_awake_end_epoch_ms")
        val KEEP_AWAKE_DURATION_MINUTES = intPreferencesKey("keep_awake_duration_minutes")
        val KEEP_AWAKE_DISABLE_ON_LOCK = booleanPreferencesKey("keep_awake_disable_on_lock")
        val LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
        val SPEED_TEST_HISTORY_JSON = stringPreferencesKey("speed_test_history_json")
        val PUBLIC_IP_HISTORY_JSON = stringPreferencesKey("public_ip_history_json")
        val LAST_PUBLIC_IP = stringPreferencesKey("last_public_ip")
        val LAST_EDGE_POP = stringPreferencesKey("last_edge_pop")
        val LAST_COUNTRY_CODE = stringPreferencesKey("last_country_code")
        val SAVED_ENDPOINTS_JSON = stringPreferencesKey("saved_endpoints_json")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM)
        AppSettings(
            themeMode = themeMode,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            liveSpeedEnabled = prefs[Keys.LIVE_SPEED_ENABLED] ?: false,
            lastSpeedPingMs = prefs[Keys.LAST_SPEED_PING_MS] ?: 0,
            lastSpeedDownMbps = prefs[Keys.LAST_SPEED_DOWN_MBPS] ?: 0.0,
            lastSpeedUpMbps = prefs[Keys.LAST_SPEED_UP_MBPS] ?: 0.0,
            keepAwakeEnabled = prefs[Keys.KEEP_AWAKE_ENABLED] ?: false,
            keepAwakeEndEpochMs = prefs[Keys.KEEP_AWAKE_END_EPOCH_MS] ?: 0L,
            keepAwakeDurationMinutes = prefs[Keys.KEEP_AWAKE_DURATION_MINUTES] ?: 0,
            keepAwakeDisableOnLock = prefs[Keys.KEEP_AWAKE_DISABLE_ON_LOCK] ?: true,
            lastNotifiedUpdateTag = prefs[Keys.LAST_NOTIFIED_UPDATE_TAG] ?: "",
            skippedUpdateTag = prefs[Keys.SKIPPED_UPDATE_TAG] ?: "",
            speedTestHistory = SpeedTestHistory.decode(prefs[Keys.SPEED_TEST_HISTORY_JSON].orEmpty()),
            publicIpHistory = PublicIpHistory.decode(prefs[Keys.PUBLIC_IP_HISTORY_JSON].orEmpty()),
            lastPublicIp = prefs[Keys.LAST_PUBLIC_IP].orEmpty(),
            lastEdgePop = prefs[Keys.LAST_EDGE_POP].orEmpty(),
            lastCountryCode = prefs[Keys.LAST_COUNTRY_CODE].orEmpty(),
            savedEndpoints = TlsAndHttpModels.decodeSavedEndpoints(prefs[Keys.SAVED_ENDPOINTS_JSON].orEmpty()),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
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

    suspend fun setLastNotifiedUpdateTag(tag: String) {
        context.settingsDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_TAG] = tag }
    }

    suspend fun setSkippedUpdateTag(tag: String) {
        context.settingsDataStore.edit { it[Keys.SKIPPED_UPDATE_TAG] = tag }
    }

    suspend fun recordSpeedTestHistory(entry: SpeedTestHistoryEntry) {
        context.settingsDataStore.edit { prefs ->
            val current = SpeedTestHistory.decode(prefs[Keys.SPEED_TEST_HISTORY_JSON].orEmpty())
            val next = SpeedTestHistory.append(current, entry)
            prefs[Keys.SPEED_TEST_HISTORY_JSON] = SpeedTestHistory.encode(next)
        }
    }

    suspend fun clearSpeedTestHistory() {
        context.settingsDataStore.edit { it.remove(Keys.SPEED_TEST_HISTORY_JSON) }
    }

    suspend fun recordPublicIp(entry: PublicIpHistoryEntry) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_PUBLIC_IP] = entry.ip
            prefs[Keys.LAST_EDGE_POP] = entry.edgePop.orEmpty()
            prefs[Keys.LAST_COUNTRY_CODE] = entry.countryCode.orEmpty()
            val current = PublicIpHistory.decode(prefs[Keys.PUBLIC_IP_HISTORY_JSON].orEmpty())
            val next = PublicIpHistory.record(current, entry)
            prefs[Keys.PUBLIC_IP_HISTORY_JSON] = PublicIpHistory.encode(next)
        }
    }

    suspend fun clearPublicIpHistory() {
        context.settingsDataStore.edit { it.remove(Keys.PUBLIC_IP_HISTORY_JSON) }
    }

    suspend fun saveEndpoints(endpoints: List<SavedEndpoint>) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SAVED_ENDPOINTS_JSON] = TlsAndHttpModels.encodeSavedEndpoints(endpoints)
        }
    }
}
