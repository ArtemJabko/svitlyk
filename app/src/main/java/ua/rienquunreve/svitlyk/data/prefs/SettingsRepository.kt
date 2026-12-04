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
) {
    val notifyPrefs: NotifyPrefs
        get() = if (!notificationsEnabled) {
            NotifyPrefs(leadMinutes = 0, notifyPowerBack = false, notifyPossible = false)
        } else {
            NotifyPrefs(leadMinutes, notifyPowerBack, notifyPossible)
        }
}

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

    /** Event keys already notified - used to avoid duplicate notifications. */
    suspend fun notifiedKeys(): Set<String> = context.dataStore.data.first()[Keys.NOTIFIED] ?: emptySet()

    suspend fun markNotified(key: String, keepNewerThanEpochSec: Long) = context.dataStore.edit { p ->
        val current = p[Keys.NOTIFIED] ?: emptySet()
        // keys look like "placeId:TYPE:epochSec" – prune old ones
        val pruned = current.filter { k -> (k.substringAfterLast(':').toLongOrNull() ?: 0) >= keepNewerThanEpochSec }
        p[Keys.NOTIFIED] = (pruned + key).toSet()
    }
}
