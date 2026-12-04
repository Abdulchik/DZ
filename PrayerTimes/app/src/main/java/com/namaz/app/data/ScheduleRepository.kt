package com.namaz.app.data

import com.namaz.app.data.db.PrayerDayDao
import com.namaz.app.data.db.PrayerDayEntity
import com.namaz.app.domain.DaySchedule
import com.namaz.app.domain.UpcomingPrayer
import com.namaz.app.domain.nextPrayer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime

class ScheduleRepository(private val dao: PrayerDayDao) {

    suspend fun save(days: List<DaySchedule>) = dao.upsert(days.map { PrayerDayEntity.from(it) })

    fun observeDay(date: LocalDate): Flow<DaySchedule?> = dao.observe(date.toString()).map { it?.toDomain() }

    suspend fun range(from: LocalDate, to: LocalDate): List<DaySchedule> =
        dao.range(from.toString(), to.toString()).map { it.toDomain() }

    fun observeLastDate(): Flow<LocalDate?> = dao.observeMaxDate().map { it?.let(LocalDate::parse) }
    fun observeFirstDate(): Flow<LocalDate?> = dao.observeMinDate().map { it?.let(LocalDate::parse) }

    suspend fun lastDate(): LocalDate? = dao.maxDate()?.let(LocalDate::parse)

    suspend fun clear() = dao.clear()

    suspend fun nextPrayer(now: LocalDateTime): UpcomingPrayer? {
        val days = range(now.toLocalDate(), now.toLocalDate().plusDays(1)).associateBy { it.date }
        return nextPrayer(days[now.toLocalDate()], days[now.toLocalDate().plusDays(1)], now)
    }
}
