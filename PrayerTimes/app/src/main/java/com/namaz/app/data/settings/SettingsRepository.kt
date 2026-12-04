package com.namaz.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.namaz.parser.Prayer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class PrayerSettings(
    /** Уведомления для этого намаза включены. */
    val enabled: Boolean = true,
    /** Своё время предупреждения; null — «как у всех»; 0 — без предупреждения. */
    val leadMinutes: Int? = null,
    /** Уведомление в момент намаза. */
    val atTime: Boolean = true,
)

data class AppSettings(
    val defaultLeadMinutes: Int = 15,
    val prayers: Map<Prayer, PrayerSettings> = emptyMap(),
    /** null — стандартный звук уведомления. */
    val soundUri: String? = null,
    val soundTitle: String? = null,
    /** Канал уведомлений пересоздаётся при смене звука (Android не даёт менять звук канала). */
    val channelVersion: Int = 1,
    /** Режим будильника (setAlarmClock) — максимальная точность. */
    val alarmClockMode: Boolean = false,
    val notificationPermissionAsked: Boolean = false,
    val batteryHintShown: Boolean = false,
    /** Дата, когда последний раз напоминали загрузить новое расписание. */
    val lastExpiryWarning: String? = null,
) {
    fun prayer(p: Prayer) = prayers[p] ?: PrayerSettings()
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val defaultLead = intPreferencesKey("default_lead")
        val soundUri = stringPreferencesKey("sound_uri")
        val soundTitle = stringPreferencesKey("sound_title")
        val channelVersion = intPreferencesKey("channel_version")
        val alarmClockMode = booleanPreferencesKey("alarm_clock_mode")
        val notifAsked = booleanPreferencesKey("notif_asked")
        val batteryHint = booleanPreferencesKey("battery_hint")
        val lastExpiry = stringPreferencesKey("last_expiry_warning")
        fun enabled(p: Prayer) = booleanPreferencesKey("${p.name}_enabled")
        fun lead(p: Prayer) = intPreferencesKey("${p.name}_lead") // -1 = как у всех
        fun atTime(p: Prayer) = booleanPreferencesKey("${p.name}_at_time")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { pr ->
        AppSettings(
            defaultLeadMinutes = pr[Keys.defaultLead] ?: 15,
            prayers = Prayer.notifiableList.associateWith { p ->
                PrayerSettings(
                    enabled = pr[Keys.enabled(p)] ?: true,
                    leadMinutes = (pr[Keys.lead(p)] ?: -1).takeIf { it >= 0 },
                    atTime = pr[Keys.atTime(p)] ?: true,
                )
            },
            soundUri = pr[Keys.soundUri],
            soundTitle = pr[Keys.soundTitle],
            channelVersion = pr[Keys.channelVersion] ?: 1,
            alarmClockMode = pr[Keys.alarmClockMode] ?: false,
            notificationPermissionAsked = pr[Keys.notifAsked] ?: false,
            batteryHintShown = pr[Keys.batteryHint] ?: false,
            lastExpiryWarning = pr[Keys.lastExpiry],
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setDefaultLead(min: Int) = context.dataStore.edit { it[Keys.defaultLead] = min }

    suspend fun setPrayer(p: Prayer, s: PrayerSettings) = context.dataStore.edit {
        it[Keys.enabled(p)] = s.enabled
        it[Keys.lead(p)] = s.leadMinutes ?: -1
        it[Keys.atTime(p)] = s.atTime
    }

    /** Новый звук → новая версия канала. */
    suspend fun setSound(uri: String?, title: String?) = context.dataStore.edit {
        if (uri == null) it.remove(Keys.soundUri) else it[Keys.soundUri] = uri
        if (title == null) it.remove(Keys.soundTitle) else it[Keys.soundTitle] = title
        it[Keys.channelVersion] = (it[Keys.channelVersion] ?: 1) + 1
    }

    suspend fun setAlarmClockMode(on: Boolean) = context.dataStore.edit { it[Keys.alarmClockMode] = on }
    suspend fun setNotificationPermissionAsked() = context.dataStore.edit { it[Keys.notifAsked] = true }
    suspend fun setBatteryHintShown() = context.dataStore.edit { it[Keys.batteryHint] = true }
    suspend fun setLastExpiryWarning(date: String) = context.dataStore.edit { it[Keys.lastExpiry] = date }
}
