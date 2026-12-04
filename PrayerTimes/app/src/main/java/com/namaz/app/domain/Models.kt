package com.namaz.app.domain

import com.namaz.parser.Prayer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Расписание одного дня. */
data class DaySchedule(
    val date: LocalDate,
    val times: Map<Prayer, LocalTime>,
)

data class UpcomingPrayer(
    val prayer: Prayer,
    val at: LocalDateTime,
)

/** Ближайший намаз (без восхода) после [now]: сегодня или завтра. */
fun nextPrayer(today: DaySchedule?, tomorrow: DaySchedule?, now: LocalDateTime): UpcomingPrayer? {
    for (day in listOfNotNull(today, tomorrow)) {
        for (p in Prayer.notifiableList) {
            val t = day.times[p] ?: continue
            val at = day.date.atTime(t)
            if (at.isAfter(now)) return UpcomingPrayer(p, at)
        }
    }
    return null
}
