package com.namaz.app.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.namaz.app.alarm.PermissionsHelper
import com.namaz.app.data.settings.AppSettings
import com.namaz.app.data.settings.PrayerSettings
import com.namaz.app.domain.PlannedAlarm
import com.namaz.app.ui.common.container
import com.namaz.app.ui.home.PermissionState
import com.namaz.parser.Prayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container

    val settings: StateFlow<AppSettings> = c.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _upcoming = MutableStateFlow<List<PlannedAlarm>>(emptyList())
    val upcoming: StateFlow<List<PlannedAlarm>> = _upcoming

    private val _permissions = MutableStateFlow(PermissionState())
    val permissions: StateFlow<PermissionState> = _permissions

    val dataRange: StateFlow<Pair<LocalDate?, LocalDate?>> =
        combine(c.scheduleRepository.observeFirstDate(), c.scheduleRepository.observeLastDate()) { a, b -> a to b }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null to null)

    init {
        // Список ближайших уведомлений обновляем при изменении настроек и расписания.
        viewModelScope.launch {
            combine(settings, dataRange) { _, _ -> }.collect {
                delay(500) // даём перепланированию завершиться
                refreshUpcoming()
            }
        }
    }

    fun refreshUpcoming() {
        viewModelScope.launch { _upcoming.value = c.alarmScheduler.upcoming(20) }
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        _permissions.value = PermissionState(
            notifications = PermissionsHelper.notificationsGranted(ctx),
            exactAlarms = PermissionsHelper.canScheduleExact(ctx),
            battery = PermissionsHelper.ignoringBatteryOptimizations(ctx),
        )
    }

    fun setDefaultLead(min: Int) = viewModelScope.launch { c.settingsRepository.setDefaultLead(min) }
    fun setPrayer(p: Prayer, s: PrayerSettings) = viewModelScope.launch { c.settingsRepository.setPrayer(p, s) }
    fun setSound(uri: String?, title: String?) = viewModelScope.launch { c.settingsRepository.setSound(uri, title) }
    fun setAlarmClockMode(on: Boolean) = viewModelScope.launch { c.settingsRepository.setAlarmClockMode(on) }

    fun testNow() = viewModelScope.launch { c.notificationHelper.showTest(c.settingsRepository.current()) }
    fun testInOneMinute() = c.alarmScheduler.scheduleTest()

    fun clearSchedule() = viewModelScope.launch {
        c.scheduleRepository.clear()
        c.alarmScheduler.rescheduleAll()
    }
}
