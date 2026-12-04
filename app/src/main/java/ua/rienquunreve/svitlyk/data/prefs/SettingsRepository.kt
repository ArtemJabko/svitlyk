package ua.rienquunreve.svitlyk.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import ua.rienquunreve.svitlyk.domain.backup.BackupCalculator
import ua.rienquunreve.svitlyk.domain.backup.BackupLoadItem
import ua.rienquunreve.svitlyk.domain.backup.BackupPresets
import ua.rienquunreve.svitlyk.domain.backup.PowerStationProfile
import ua.rienquunreve.svitlyk.domain.notify.NotifyPrefs

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val leadMinutes: Int = 30,
    val notifyPowerBack: Boolean = true,
    val notifyPossible: Boolean = true,
    val refreshIntervalMinutes: Int = 60,
    val selectedPlaceId: Long = -1,
    val widgetPlaceId: Long = -1,
    val liveCountdownEnabled: Boolean = false,
    val backupProfile: PowerStationProfile = BackupPresets.defaultProfile,
    val backupLoads: List<BackupLoadItem> = BackupPresets.defaultLoads,
) {
    val notifyPrefs: NotifyPrefs
        get() = if (!notificationsEnabled) {
            NotifyPrefs(leadMinutes = 0, notifyPowerBack = false, notifyPossible = false)
        } else {
            NotifyPrefs(leadMinutes, notifyPowerBack, notifyPossible)
        }
}

/** Alias kept for clarity across v1.1+ features referencing settings as AppSettings. */
typealias AppSettings = Settings

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val NOTIF_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LEAD = intPreferencesKey("lead_minutes")
        val POWER_BACK = booleanPreferencesKey("notify_power_back")
        val POSSIBLE = booleanPreferencesKey("notify_possible")
        val REFRESH_MIN = intPreferencesKey("refresh_interval_minutes")
        val SELECTED = longPreferencesKey("selected_place")
        val WIDGET_PLACE = longPreferencesKey("widget_place")
        val NOTIFIED = stringSetPreferencesKey("notified_event_keys")
        val LIVE_COUNTDOWN = booleanPreferencesKey("live_countdown_enabled")
        val BACKUP_PROFILE = stringPreferencesKey("backup_profile_json")
        val BACKUP_LOADS = stringPreferencesKey("backup_loads_json")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            themeMode = p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColor = p[Keys.DYNAMIC] ?: false,
            notificationsEnabled = p[Keys.NOTIF_ENABLED] ?: true,
            leadMinutes = p[Keys.LEAD] ?: 30,
            notifyPowerBack = p[Keys.POWER_BACK] ?: true,
            notifyPossible = p[Keys.POSSIBLE] ?: true,
            refreshIntervalMinutes = p[Keys.REFRESH_MIN] ?: 60,
            selectedPlaceId = p[Keys.SELECTED] ?: -1,
            widgetPlaceId = p[Keys.WIDGET_PLACE] ?: -1,
            liveCountdownEnabled = p[Keys.LIVE_COUNTDOWN] ?: false,
            backupProfile = decodeBackupProfile(p[Keys.BACKUP_PROFILE]),
            backupLoads = decodeBackupLoads(p[Keys.BACKUP_LOADS]),
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.THEME] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = context.dataStore.edit { it[Keys.DYNAMIC] = enabled }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIF_ENABLED] = enabled }
    suspend fun setLeadMinutes(minutes: Int) = context.dataStore.edit { it[Keys.LEAD] = minutes }
    suspend fun setNotifyPowerBack(enabled: Boolean) = context.dataStore.edit { it[Keys.POWER_BACK] = enabled }
    suspend fun setNotifyPossible(enabled: Boolean) = context.dataStore.edit { it[Keys.POSSIBLE] = enabled }
    suspend fun setRefreshIntervalMinutes(minutes: Int) = context.dataStore.edit { it[Keys.REFRESH_MIN] = minutes }
    suspend fun setSelectedPlace(id: Long) = context.dataStore.edit { it[Keys.SELECTED] = id }
    suspend fun setWidgetPlace(id: Long) = context.dataStore.edit { it[Keys.WIDGET_PLACE] = id }

    suspend fun setLiveCountdownEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIVE_COUNTDOWN] = enabled }
    }

    suspend fun setBackupProfile(profile: PowerStationProfile) {
        val encoded = encodeBackupProfile(profile)
        context.dataStore.edit { it[Keys.BACKUP_PROFILE] = encoded }
    }

    suspend fun setBackupLoads(loads: List<BackupLoadItem>) {
        val encoded = encodeBackupLoads(loads)
        context.dataStore.edit { it[Keys.BACKUP_LOADS] = encoded }
    }

    /** Event keys already notified - used to avoid duplicate notifications. */
    suspend fun notifiedKeys(): Set<String> = context.dataStore.data.first()[Keys.NOTIFIED] ?: emptySet()

    suspend fun markNotified(key: String, keepNewerThanEpochSec: Long) = context.dataStore.edit { p ->
        val current = p[Keys.NOTIFIED] ?: emptySet()
        // keys look like "placeId:TYPE:epochSec" – prune old ones
        val pruned = current.filter { k -> (k.substringAfterLast(':').toLongOrNull() ?: 0) >= keepNewerThanEpochSec }
        p[Keys.NOTIFIED] = (pruned + key).toSet()
    }

    companion object {
        private val backupJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        private val loadsSerializer = ListSerializer(BackupLoadItem.serializer())

        fun encodeBackupProfile(profile: PowerStationProfile): String {
            val sanitized = profile.copy(
                capacityWh = if (profile.capacityWh.isFinite()) profile.capacityWh.coerceAtLeast(0.0) else 0.0,
                usableEfficiency = if (profile.usableEfficiency.isFinite()) {
                    profile.usableEfficiency.coerceIn(
                        BackupCalculator.MIN_EFFICIENCY,
                        BackupCalculator.MAX_EFFICIENCY,
                    )
                } else {
                    BackupCalculator.DEFAULT_EFFICIENCY
                },
                currentChargePercent = profile.currentChargePercent.coerceIn(0, 100),
            )
            return backupJson.encodeToString(PowerStationProfile.serializer(), sanitized)
        }

        fun decodeBackupProfile(raw: String?): PowerStationProfile {
            if (raw.isNullOrBlank()) return BackupPresets.defaultProfile
            val decoded = runCatching {
                backupJson.decodeFromString(PowerStationProfile.serializer(), raw)
            }.getOrNull() ?: return BackupPresets.defaultProfile
            if (!decoded.capacityWh.isFinite() || decoded.capacityWh < 0.0 || !decoded.usableEfficiency.isFinite()) {
                return BackupPresets.defaultProfile
            }
            return decoded.copy(
                usableEfficiency = decoded.usableEfficiency.coerceIn(
                    BackupCalculator.MIN_EFFICIENCY,
                    BackupCalculator.MAX_EFFICIENCY,
                ),
                currentChargePercent = decoded.currentChargePercent.coerceIn(0, 100),
            )
        }

        fun encodeBackupLoads(loads: List<BackupLoadItem>): String {
            val sanitized = loads.map { item ->
                item.copy(
                    watts = if (item.watts.isFinite()) item.watts.coerceAtLeast(0.0) else 0.0,
                )
            }
            return backupJson.encodeToString(loadsSerializer, sanitized)
        }

        fun decodeBackupLoads(raw: String?): List<BackupLoadItem> {
            if (raw.isNullOrBlank()) return BackupPresets.defaultLoads
            val decoded = runCatching {
                backupJson.decodeFromString(loadsSerializer, raw)
            }.getOrNull() ?: return BackupPresets.defaultLoads
            return decoded.map { item ->
                item.copy(
                    watts = if (item.watts.isFinite()) item.watts.coerceAtLeast(0.0) else 0.0,
                )
            }
        }
    }
}
