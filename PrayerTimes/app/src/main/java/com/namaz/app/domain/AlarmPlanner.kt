package com.namaz.app.domain

import com.namaz.app.data.settings.AppSettings
import com.namaz.parser.Prayer
import java.time.LocalDateTime

enum class AlarmKind { BEFORE, AT }

data class PlannedAlarm(
    /** Уникальный requestCode для PendingIntent. */
    val id: Int,
    val triggerAt: LocalDateTime,
    val prayer: Prayer,
    val kind: AlarmKind,
    val prayerAt: LocalDateTime,
    val leadMinutes: Int,
)

/** Чистая логика: какие уведомления нужно запланировать с учётом настроек. */
object AlarmPlanner {

    fun plan(days: List<DaySchedule>, settings: AppSettings, now: LocalDateTime): List<PlannedAlarm> {
        val out = ArrayList<PlannedAlarm>()
        for (day in days) {
            for (p in Prayer.notifiableList) {
                val ps = settings.prayer(p)
                if (!ps.enabled) continue
                val t = day.times[p] ?: continue
                val at = day.date.atTime(t)
                val lead = ps.leadMinutes ?: settings.defaultLeadMinutes
                if (lead > 0) {
                    out += PlannedAlarm(idOf(day, p, AlarmKind.BEFORE), at.minusMinutes(lead.toLong()), p, AlarmKind.BEFORE, at, lead)
                }
                if (ps.atTime) {
                    out += PlannedAlarm(idOf(day, p, AlarmKind.AT), at, p, AlarmKind.AT, at, 0)
                }
            }
        }
        return out.filter { it.triggerAt.isAfter(now) }.sortedBy { it.triggerAt }
    }

    private fun idOf(day: DaySchedule, p: Prayer, kind: AlarmKind): Int =
        ((day.date.toEpochDay() % 100_000).toInt() * 20) + p.ordinal * 2 + kind.ordinal
}
