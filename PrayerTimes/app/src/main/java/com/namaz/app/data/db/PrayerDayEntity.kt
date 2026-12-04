package com.namaz.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.namaz.app.domain.DaySchedule
import com.namaz.parser.Prayer
import java.time.LocalDate
import java.time.LocalTime

/** Один день расписания. Время хранится в минутах от полуночи, null — нет данных. */
@Entity(tableName = "prayer_days")
data class PrayerDayEntity(
    /** Дата в формате ISO (yyyy-MM-dd) — сортируется как строка. */
    @PrimaryKey val date: String,
    val fajr: Int?,
    val sunrise: Int?,
    val dhuhr: Int?,
    val asr: Int?,
    val maghrib: Int?,
    val isha: Int?,
) {
    fun toDomain(): DaySchedule {
        val m = LinkedHashMap<Prayer, LocalTime>()
        fun put(p: Prayer, v: Int?) { if (v != null) m[p] = LocalTime.of(v / 60, v % 60) }
        put(Prayer.FAJR, fajr); put(Prayer.SUNRISE, sunrise); put(Prayer.DHUHR, dhuhr)
        put(Prayer.ASR, asr); put(Prayer.MAGHRIB, maghrib); put(Prayer.ISHA, isha)
        return DaySchedule(LocalDate.parse(date), m)
    }

    companion object {
        fun from(d: DaySchedule): PrayerDayEntity {
            fun v(p: Prayer) = d.times[p]?.let { it.hour * 60 + it.minute }
            return PrayerDayEntity(
                d.date.toString(), v(Prayer.FAJR), v(Prayer.SUNRISE), v(Prayer.DHUHR),
                v(Prayer.ASR), v(Prayer.MAGHRIB), v(Prayer.ISHA),
            )
        }
    }
}
