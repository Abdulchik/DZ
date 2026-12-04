package com.namaz.app

import android.content.Context
import androidx.room.Room
import com.namaz.app.alarm.AlarmScheduler
import com.namaz.app.alarm.NotificationHelper
import com.namaz.app.data.ScheduleRepository
import com.namaz.app.data.db.AppDatabase
import com.namaz.app.data.settings.SettingsRepository
import com.namaz.app.ocr.ScheduleRecognizer

/** Простое внедрение зависимостей вручную — без Hilt, чтобы проект было проще собрать. */
class AppContainer(context: Context) {
    private val db = Room.databaseBuilder(context, AppDatabase::class.java, "namaz.db").build()

    val scheduleRepository = ScheduleRepository(db.prayerDayDao())
    val settingsRepository = SettingsRepository(context)
    val notificationHelper = NotificationHelper(context)
    val alarmScheduler = AlarmScheduler(context, scheduleRepository, settingsRepository, notificationHelper)
    val recognizer = ScheduleRecognizer(context)
}
