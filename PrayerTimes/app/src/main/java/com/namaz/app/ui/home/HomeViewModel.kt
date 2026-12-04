package com.namaz.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.namaz.app.alarm.PermissionsHelper
import com.namaz.app.domain.DaySchedule
import com.namaz.app.domain.UpcomingPrayer
import com.namaz.app.domain.nextPrayer
import com.namaz.app.ui.common.container
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class PermissionState(
    val notifications: Boolean = true,
    val exactAlarms: Boolean = true,
    val battery: Boolean = true,
)

data class HomeHeader(
    val now: LocalDateTime = LocalDateTime.now(),
    val next: UpcomingPrayer? = null,
    val lastDate: LocalDate? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.container.scheduleRepository
    private val settingsRepo = app.container.settingsRepository

    /** Тикает раз в секунду — для обратного отсчёта. */
    val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            emit(LocalDateTime.now())
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LocalDateTime.now())

    private val today: Flow<LocalDate> = now.map { it.toLocalDate() }.distinctUntilChanged()

    val header: StateFlow<HomeHeader> = today.flatMapLatest { d ->
        combine(repo.observeDay(d), repo.observeDay(d.plusDays(1)), now, repo.observeLastDate()) { t, tm, n, last ->
            HomeHeader(n, nextPrayer(t, tm, n), last)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeHeader())

    val hasAnyData: StateFlow<Boolean?> = repo.observeLastDate().map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun day(date: LocalDate): Flow<DaySchedule?> = repo.observeDay(date)

    private val _permissions = MutableStateFlow(PermissionState())
    val permissions: StateFlow<PermissionState> = _permissions

    val notificationPermissionAsked: StateFlow<Boolean?> = settingsRepo.settings.map { it.notificationPermissionAsked }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        _permissions.value = PermissionState(
            notifications = PermissionsHelper.notificationsGranted(ctx),
            exactAlarms = PermissionsHelper.canScheduleExact(ctx),
            battery = PermissionsHelper.ignoringBatteryOptimizations(ctx),
        )
    }

    fun markNotificationPermissionAsked() {
        viewModelScope.launch { settingsRepo.setNotificationPermissionAsked() }
    }
}
