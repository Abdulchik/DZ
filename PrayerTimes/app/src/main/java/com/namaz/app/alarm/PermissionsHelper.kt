package com.namaz.app.alarm

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Проверки разрешений и интенты на нужные экраны настроек, включая особенности производителей. */
object PermissionsHelper {

    fun notificationsGranted(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    fun canScheduleExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ctx.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()
    }

    fun ignoringBatteryOptimizations(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    private fun pkg(ctx: Context) = Uri.parse("package:${ctx.packageName}")

    fun exactAlarmSettingsIntent(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(ctx))
        else appDetailsIntent(ctx)

    fun notificationSettingsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)

    @android.annotation.SuppressLint("BatteryLife")
    fun batteryOptimizationIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(ctx))

    fun appDetailsIntent(ctx: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx))

    enum class Brand { XIAOMI, SAMSUNG, HONOR_HUAWEI, OPPO_REALME_ONEPLUS, VIVO, OTHER }

    fun brand(): Brand {
        val m = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
        return when {
            listOf("xiaomi", "redmi", "poco").any { it in m } -> Brand.XIAOMI
            "samsung" in m -> Brand.SAMSUNG
            listOf("honor", "huawei").any { it in m } -> Brand.HONOR_HUAWEI
            listOf("oppo", "realme", "oneplus").any { it in m } -> Brand.OPPO_REALME_ONEPLUS
            "vivo" in m || "iqoo" in m -> Brand.VIVO
            else -> Brand.OTHER
        }
    }

    /** Понятная инструкция для конкретного производителя. */
    fun batteryGuide(): String = when (brand()) {
        Brand.XIAOMI -> """
            Xiaomi / Redmi / POCO (MIUI, HyperOS):
            1. Настройки → Приложения → Все приложения → «Время намаза».
            2. «Автозапуск» — включить.
            3. «Контроль активности» (Экономия батареи) — выбрать «Нет ограничений».
            4. В списке недавних приложений потяните карточку приложения вниз и нажмите замок 🔒, чтобы система его не закрывала.
            5. Уведомления → включить «Всплывающие уведомления» и «Экран блокировки».
        """.trimIndent()
        Brand.SAMSUNG -> """
            Samsung (One UI):
            1. Настройки → Приложения → «Время намаза» → Батарея → «Не ограничено».
            2. Настройки → Обслуживание устройства (Батарея) → Ограничения фоновой работы:
               уберите приложение из «Спящих» и «Глубоко спящих», добавьте в «Приложения, которые никогда не спят».
            3. Отключите «Переводить неиспользуемые приложения в спящий режим».
        """.trimIndent()
        Brand.HONOR_HUAWEI -> """
            Honor / Huawei:
            1. Настройки → Батарея → Запуск приложений → «Время намаза» — отключить «Управлять автоматически»
               и включить все три переключателя: «Автозапуск», «Косвенный запуск», «Работа в фоне».
            2. Настройки → Приложения → «Время намаза» → Батарея → разрешить работу в фоне.
            3. В недавних приложениях закрепите карточку (потяните вниз → замок).
        """.trimIndent()
        Brand.OPPO_REALME_ONEPLUS -> """
            OPPO / realme / OnePlus:
            1. Настройки → Приложения → «Время намаза» → Использование батареи:
               включить «Разрешить работу в фоне» и «Разрешить автозапуск».
            2. Настройки → Батарея → Дополнительно → отключить «Оптимизацию» для приложения.
        """.trimIndent()
        Brand.VIVO -> """
            vivo / iQOO:
            1. Настройки → Батарея → Высокое энергопотребление в фоне → разрешить для «Время намаза».
            2. i Manager → Управление приложениями → Автозапуск → включить.
        """.trimIndent()
        Brand.OTHER -> """
            1. Настройки → Приложения → «Время намаза» → Батарея → «Без ограничений».
            2. Если есть пункт «Автозапуск» — включите его.
        """.trimIndent()
    }

    /**
     * Экраны автозапуска у производителя (по очереди пробуем открыть), в конце — карточка приложения.
     * resolveActivity() здесь не помогает: на Android 11+ чужие активности не видны без <queries>.
     */
    fun autostartIntents(ctx: Context): List<Intent> {
        val candidates = when (brand()) {
            Brand.XIAOMI -> listOf(
                ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            )
            Brand.HONOR_HUAWEI -> listOf(
                ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            )
            Brand.OPPO_REALME_ONEPLUS -> listOf(
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            )
            Brand.VIVO -> listOf(
                ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            )
            else -> emptyList()
        }
        return candidates.map { Intent().setComponent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } + appDetailsIntent(ctx)
    }

    /** Открывает первый интент, который удалось запустить. */
    fun startFirst(ctx: Context, intents: List<Intent>) {
        for (i in intents) {
            if (runCatching { ctx.startActivity(i) }.isSuccess) return
        }
    }
}
