package com.namaz.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.namaz.app.NamazApp
import com.namaz.app.domain.AlarmKind
import com.namaz.parser.Prayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Срабатывание будильника: показываем уведомление и продлеваем расписание будильников. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as NamazApp).container
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val settings = container.settingsRepository.current()
                if (intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST, false)) {
                    container.notificationHelper.showTest(settings)
                } else {
                    val prayer = intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER)?.let { runCatching { Prayer.valueOf(it) }.getOrNull() }
                    val kind = intent.getStringExtra(AlarmScheduler.EXTRA_KIND)?.let { runCatching { AlarmKind.valueOf(it) }.getOrNull() }
                    val time = intent.getStringExtra(AlarmScheduler.EXTRA_TIME)?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                    if (prayer != null && kind != null && time != null) {
                        container.notificationHelper.showPrayer(
                            settings,
                            intent.getIntExtra(AlarmScheduler.EXTRA_ID, prayer.ordinal),
                            prayer, kind, time,
                            intent.getIntExtra(AlarmScheduler.EXTRA_LEAD, 0),
                        )
                    }
                    container.alarmScheduler.rescheduleAll()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
