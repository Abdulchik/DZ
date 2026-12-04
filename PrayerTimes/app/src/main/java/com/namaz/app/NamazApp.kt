package com.namaz.app

import android.app.Application
import com.namaz.app.alarm.RescheduleWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NamazApp : Application() {

    lateinit var container: AppContainer
        private set

    /** Область для работы, которая должна пережить экран (сохранение, перепланирование). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        RescheduleWorker.enqueue(this)

        // Любое изменение настроек, влияющих на уведомления, → перепланировать.
        // (Первое значение тоже приводит к перепланированию — это и есть планирование при запуске.)
        appScope.launch {
            container.settingsRepository.settings
                .map { it.copy(notificationPermissionAsked = false, batteryHintShown = false, lastExpiryWarning = null) }
                .distinctUntilChanged()
                .debounce(400)
                .collect { container.alarmScheduler.rescheduleAll() }
        }
    }

    fun rescheduleAsync() {
        appScope.launch { container.alarmScheduler.rescheduleAll() }
    }
}
