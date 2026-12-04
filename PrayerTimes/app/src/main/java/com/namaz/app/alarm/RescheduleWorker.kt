package com.namaz.app.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.namaz.app.NamazApp
import java.util.concurrent.TimeUnit

/** Подстраховка: раз в сутки перепланирует будильники и проверяет, не кончается ли расписание. */
class RescheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as NamazApp).container.alarmScheduler.rescheduleAll()
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            val req = PeriodicWorkRequestBuilder<RescheduleWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("daily_reschedule", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
