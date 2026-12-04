package com.namaz.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PrayerDayDao {
    /** Добавляет новые дни и заменяет существующие с теми же датами; остальные не трогает. */
    @Upsert
    suspend fun upsert(days: List<PrayerDayEntity>)

    @Query("SELECT * FROM prayer_days WHERE date BETWEEN :from AND :to ORDER BY date")
    suspend fun range(from: String, to: String): List<PrayerDayEntity>

    @Query("SELECT * FROM prayer_days WHERE date = :date")
    fun observe(date: String): Flow<PrayerDayEntity?>

    @Query("SELECT MIN(date) FROM prayer_days")
    fun observeMinDate(): Flow<String?>

    @Query("SELECT MAX(date) FROM prayer_days")
    fun observeMaxDate(): Flow<String?>

    @Query("SELECT MAX(date) FROM prayer_days")
    suspend fun maxDate(): String?

    @Query("DELETE FROM prayer_days")
    suspend fun clear()
}
