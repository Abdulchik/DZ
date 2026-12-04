package com.namaz.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.namaz.app.MainActivity
import com.namaz.app.data.ScheduleRepository
import com.namaz.app.data.settings.SettingsRepository
import com.namaz.app.domain.AlarmKind
import com.namaz.app.domain.AlarmPlanner
import com.namaz.app.domain.PlannedAlarm
import com.namaz.app.widget.NextPrayerWidget
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Планирует будильники AlarmManager на ближайшие дни.
 * Вызывается при запуске, после сохранения расписания, изменения настроек,
 * перезагрузки, смены времени/пояса, после каждого срабатывания и раз в сутки из WorkManager.
 */
class AlarmScheduler(
    private val context: Context,
    private val schedule: ScheduleRepository,
    private val settingsRepo: SettingsRepository,
    private val notifications: NotificationHelper,
) {
    private val am = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    companion object {
        private const val TAG = "AlarmScheduler"
        private const val HORIZON_DAYS = 3L
        private const val TEST_ID = 999_999
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_KIND = "kind"
        const val EXTRA_TIME = "time"
        const val EXTRA_LEAD = "lead"
        const val EXTRA_ID = "id"
        const val EXTRA_TEST = "test"
    }

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    /** Ближайшие уведомления (для экрана настроек). */
    suspend fun upcoming(limit: Int = 20): List<PlannedAlarm> {
        val now = LocalDateTime.now()
        val days = schedule.range(now.toLocalDate(), now.toLocalDate().plusDays(HORIZON_DAYS))
        return AlarmPlanner.plan(days, settingsRepo.current(), now).take(limit)
    }

    suspend fun rescheduleAll() = mutex.withLock {
        val settings = settingsRepo.current()
        notifications.ensureChannels(settings)
        val now = LocalDateTime.now()
        val days = schedule.range(now.toLocalDate(), now.toLocalDate().plusDays(HORIZON_DAYS))
        val plan = AlarmPlanner.plan(days, settings, now)
        val nowMillis = System.currentTimeMillis()

        // Отменяем устаревшие будущие будильники. Уже наступившие не трогаем —
        // они могут срабатывать прямо сейчас (два уведомления в одну минуту).
        val old = loadStored()
        val newIds = plan.map { it.id }.toSet()
        for ((id, at) in old) if (id !in newIds && at > nowMillis) am.cancel(pendingIntent(id, null))

        val exact = canScheduleExact()
        for (a in plan) set(a, exact, settings.alarmClockMode)
        store(plan.associate { it.id to it.triggerAt.toMillis() })
        Log.i(TAG, "Запланировано ${plan.size} уведомлений, exact=$exact")

        checkScheduleEnding()
        runCatching { NextPrayerWidget.refresh(context) }
    }

    /** Тестовый будильник через минуту — проверка, что срабатывание работает в фоне. */
    fun scheduleTest() {
        val at = System.currentTimeMillis() + 60_000
        val intent = Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_TEST, true)
        val pi = PendingIntent.getBroadcast(context, TEST_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (canScheduleExact()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun set(a: PlannedAlarm, exact: Boolean, alarmClock: Boolean) {
        val millis = a.triggerAt.toMillis()
        val pi = pendingIntent(a.id, a)
        try {
            when {
                exact && alarmClock -> {
                    val show = PendingIntent.getActivity(
                        context, 1, Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), pi)
                }
                exact -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
                // Без разрешения на точные будильники — неточный, но всё же срабатывающий в Doze.
                else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Нет разрешения на точный будильник", e)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    private fun pendingIntent(id: Int, a: PlannedAlarm?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            // action делает Intent уникальным и для filterEquals
            action = "com.namaz.app.ALARM_$id"
            if (a != null) {
                putExtra(EXTRA_ID, a.id)
                putExtra(EXTRA_PRAYER, a.prayer.name)
                putExtra(EXTRA_KIND, a.kind.name)
                putExtra(EXTRA_TIME, a.prayerAt.toLocalTime().toString())
                putExtra(EXTRA_LEAD, a.leadMinutes)
            }
        }
        return PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Если расписание заканчивается (меньше 3 дней) — раз в день напоминаем загрузить новое. */
    private suspend fun checkScheduleEnding() {
        val last = schedule.lastDate() ?: return
        val today = LocalDate.now()
        val daysLeft = ChronoUnit.DAYS.between(today, last)
        if (daysLeft >= 3) return
        val settings = settingsRepo.current()
        if (settings.lastExpiryWarning == today.toString()) return
        if (daysLeft < -7) return // давно закончилось — не надоедаем каждый день
        notifications.showScheduleEnding(settings, last, daysLeft)
        settingsRepo.setLastExpiryWarning(today.toString())
    }

    private fun LocalDateTime.toMillis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun loadStored(): Map<Int, Long> =
        prefs.getString("planned", "").orEmpty().split(',').mapNotNull { e ->
            val p = e.split(':'); if (p.size == 2) p[0].toIntOrNull()?.let { id -> p[1].toLongOrNull()?.let { id to it } } else null
        }.toMap()

    private fun store(m: Map<Int, Long>) =
        prefs.edit().putString("planned", m.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
}

