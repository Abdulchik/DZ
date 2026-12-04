package com.namaz.app.alarm

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.namaz.app.MainActivity
import com.namaz.app.R
import com.namaz.app.data.settings.AppSettings
import com.namaz.app.domain.AlarmKind
import com.namaz.app.domain.RuFormat
import com.namaz.parser.Prayer
import java.time.LocalDate
import java.time.LocalTime

class NotificationHelper(private val context: Context) {

    private val nm = context.getSystemService(NotificationManager::class.java)

    companion object {
        private const val PRAYER_CHANNEL_PREFIX = "prayer_v"
        const val INFO_CHANNEL = "schedule_info"
        private const val EXPIRY_ID = 900_001
        private const val TEST_ID = 900_002
    }

    fun prayerChannelId(settings: AppSettings) = PRAYER_CHANNEL_PREFIX + settings.channelVersion

    /**
     * Создаёт каналы. Звук канала в Android 8+ менять нельзя, поэтому при смене звука
     * создаётся канал с новой версией, а старые удаляются.
     */
    fun ensureChannels(settings: AppSettings) {
        val id = prayerChannelId(settings)
        nm.notificationChannels.filter { it.id.startsWith(PRAYER_CHANNEL_PREFIX) && it.id != id }
            .forEach { nm.deleteNotificationChannel(it.id) }
        if (nm.getNotificationChannel(id) == null) {
            val sound = settings.soundUri?.let(Uri::parse)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ch = NotificationChannel(id, "Время намаза", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Напоминания о намазах"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                setSound(
                    sound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(INFO_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(INFO_CHANNEL, "Расписание", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Напоминание загрузить новое расписание"
                },
            )
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun canPost(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("MissingPermission") // проверяем через canPost()
    fun showPrayer(settings: AppSettings, id: Int, prayer: Prayer, kind: AlarmKind, time: LocalTime, lead: Int) {
        if (!canPost()) return
        ensureChannels(settings)
        val title = when (kind) {
            AlarmKind.BEFORE -> "Через ${RuFormat.minutes(lead)} — ${prayer.ru} (${RuFormat.time(time)})"
            AlarmKind.AT -> "Время намаза ${prayer.ru}"
        }
        val text = when (kind) {
            AlarmKind.BEFORE -> "Приготовьтесь к намазу"
            AlarmKind.AT -> "${prayer.ru} — ${RuFormat.time(time)}"
        }
        val n = NotificationCompat.Builder(context, prayerChannelId(settings))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    @SuppressLint("MissingPermission")
    fun showTest(settings: AppSettings) {
        if (!canPost()) return
        ensureChannels(settings)
        val n = NotificationCompat.Builder(context, prayerChannelId(settings))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Проверка уведомления")
            .setContentText("Так будет выглядеть напоминание о намазе")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        NotificationManagerCompat.from(context).notify(TEST_ID, n)
    }

    @SuppressLint("MissingPermission")
    fun showScheduleEnding(settings: AppSettings, lastDate: LocalDate, daysLeft: Long) {
        if (!canPost()) return
        ensureChannels(settings)
        val text = if (daysLeft < 0) "Расписание закончилось ${RuFormat.dayMonth(lastDate)}. Уведомления не приходят."
        else "Расписание есть до ${RuFormat.dayMonth(lastDate)}. Сфотографируйте новое."
        val n = NotificationCompat.Builder(context, INFO_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Загрузите новое расписание")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        NotificationManagerCompat.from(context).notify(EXPIRY_ID, n)
    }
}
