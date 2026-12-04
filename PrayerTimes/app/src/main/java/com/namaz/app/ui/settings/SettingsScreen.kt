package com.namaz.app.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.namaz.app.alarm.PermissionsHelper
import com.namaz.app.data.settings.PrayerSettings
import com.namaz.app.domain.AlarmKind
import com.namaz.app.domain.RuFormat
import com.namaz.parser.Prayer
import java.time.LocalDate
import kotlin.math.roundToInt

private val leadOptions = (5..60 step 5).toList()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onImport: () -> Unit, vm: SettingsViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val range by vm.dataRange.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshPermissions()
        vm.refreshUpcoming()
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refreshPermissions()
        if (!granted) ctx.startActivity(PermissionsHelper.notificationSettingsIntent(ctx))
    }
    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = res.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        val title = uri?.let { RingtoneManager.getRingtone(ctx, it)?.getTitle(ctx) }
        vm.setSound(uri?.toString(), title)
    }

    var showBatteryGuide by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---------- Разрешения ----------
            Section("Разрешения и надёжность") {
                PermissionRow(
                    ok = perms.notifications,
                    title = "Уведомления",
                    hint = "Без этого разрешения напоминания не будут показаны.",
                    action = "Разрешить",
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else ctx.startActivity(PermissionsHelper.notificationSettingsIntent(ctx))
                }
                PermissionRow(
                    ok = perms.exactAlarms,
                    title = "Точные будильники",
                    hint = "Нужно, чтобы уведомление пришло ровно в нужную минуту. Откроется экран настроек — включите переключатель «Разрешить».",
                    action = "Открыть",
                ) { ctx.startActivity(PermissionsHelper.exactAlarmSettingsIntent(ctx)) }
                PermissionRow(
                    ok = perms.battery,
                    title = "Без оптимизации батареи",
                    hint = "Система не будет «усыплять» приложение, и уведомления не потеряются.",
                    action = "Отключить",
                ) { runCatching { ctx.startActivity(PermissionsHelper.batteryOptimizationIntent(ctx)) } }
                TextButton(onClick = { showBatteryGuide = true }) { Text("Инструкция для Xiaomi, Samsung, Honor и др.") }
            }

            // ---------- Общее время предупреждения ----------
            Section("Предупреждать заранее") {
                var slider by remember(settings.defaultLeadMinutes) { mutableFloatStateOf(settings.defaultLeadMinutes.toFloat()) }
                Text("За ${RuFormat.minutes(slider.roundToInt())} до намаза", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = slider,
                    onValueChange = { slider = it },
                    onValueChangeFinished = { vm.setDefaultLead(slider.roundToInt()) },
                    valueRange = 5f..60f,
                    steps = 10, // 5, 10, … 60
                )
            }

            // ---------- Каждый намаз отдельно ----------
            Section("Намазы") {
                Prayer.notifiableList.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    PrayerSettingsRow(p, settings.prayer(p), settings.defaultLeadMinutes) { vm.setPrayer(p, it) }
                }
                Text("Восход показывается в расписании, уведомлений для него нет.", style = MaterialTheme.typography.bodySmall)
            }

            // ---------- Звук ----------
            Section("Звук и проверка") {
                Text("Звук: ${settings.soundTitle ?: "стандартный"}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Звук уведомления")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, settings.soundUri?.let(Uri::parse))
                        }
                        soundPicker.launch(i)
                    }) { Text("Выбрать звук") }
                    if (settings.soundUri != null) TextButton(onClick = { vm.setSound(null, null) }) { Text("Стандартный") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testNow() }) { Text("Проверить уведомление") }
                    OutlinedButton(onClick = {
                        vm.testInOneMinute()
                        Toast.makeText(ctx, "Уведомление придёт через минуту. Можно заблокировать экран.", Toast.LENGTH_LONG).show()
                    }) { Text("Через 1 мин") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Режим будильника")
                        Text(
                            "Максимальная точность (как у будильника). В строке состояния появится значок будильника.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(checked = settings.alarmClockMode, onCheckedChange = vm::setAlarmClockMode)
                }
            }

            // ---------- Ближайшие уведомления ----------
            Section("Ближайшие уведомления") {
                if (upcoming.isEmpty()) {
                    Text("Ничего не запланировано. Загрузите расписание или включите уведомления.")
                } else {
                    val today = LocalDate.now()
                    upcoming.forEach { a ->
                        val day = when (a.triggerAt.toLocalDate()) {
                            today -> "сегодня"; today.plusDays(1) -> "завтра"; else -> RuFormat.shortDate(a.triggerAt.toLocalDate())
                        }
                        val what = when (a.kind) {
                            AlarmKind.BEFORE -> "${a.prayer.ru} через ${a.leadMinutes} мин"
                            AlarmKind.AT -> "Время намаза ${a.prayer.ru}"
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text("$day ${RuFormat.time(a.triggerAt.toLocalTime())}", Modifier.weight(0.45f), fontWeight = FontWeight.Medium)
                            Text(what, Modifier.weight(0.55f))
                        }
                    }
                }
            }

            // ---------- Данные ----------
            Section("Расписание") {
                val (first, last) = range
                Text(
                    if (first == null || last == null) "Расписание не загружено"
                    else "Сохранено: с ${RuFormat.dayMonth(first)} по ${RuFormat.dayMonth(last)} ${last.year}",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onImport) { Text("Загрузить фото") }
                    OutlinedButton(onClick = { confirmClear = true }, enabled = last != null) { Text("Удалить всё") }
                }
            }
        }
    }

    if (showBatteryGuide) {
        AlertDialog(
            onDismissRequest = { showBatteryGuide = false },
            title = { Text("Чтобы уведомления не терялись") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Многие телефоны закрывают фоновые приложения для экономии батареи — тогда напоминания не приходят. Сделайте так:\n",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(PermissionsHelper.batteryGuide(), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Проверка: нажмите «Через 1 мин», заблокируйте экран и дождитесь уведомления.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    PermissionsHelper.startFirst(ctx, PermissionsHelper.autostartIntents(ctx))
                    showBatteryGuide = false
                }) { Text("Открыть настройки") }
            },
            dismissButton = { TextButton(onClick = { showBatteryGuide = false }) { Text("Закрыть") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Удалить всё расписание?") },
            text = { Text("Все сохранённые дни будут удалены, уведомления перестанут приходить.") },
            confirmButton = { TextButton(onClick = { vm.clearSchedule(); confirmClear = false }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun PermissionRow(ok: Boolean, title: String, hint: String, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (ok) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (!ok) Text(hint, style = MaterialTheme.typography.bodySmall)
        }
        if (!ok) TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun PrayerSettingsRow(p: Prayer, s: PrayerSettings, defaultLead: Int, onChange: (PrayerSettings) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.ru, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = s.enabled, onCheckedChange = { onChange(s.copy(enabled = it)) })
        }
        if (s.enabled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Предупреждение", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                LeadDropdown(s.leadMinutes, defaultLead) { onChange(s.copy(leadMinutes = it)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("В момент намаза", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = s.atTime, onCheckedChange = { onChange(s.copy(atTime = it)) })
            }
        }
    }
}

@Composable
private fun LeadDropdown(value: Int?, defaultLead: Int, onChange: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = when (value) {
        null -> "как у всех ($defaultLead мин)"
        0 -> "не предупреждать"
        else -> "за $value мин"
    }
    Box {
        TextButton(onClick = { open = true }) { Text(label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("как у всех") }, onClick = { onChange(null); open = false })
            DropdownMenuItem(text = { Text("не предупреждать") }, onClick = { onChange(0); open = false })
            leadOptions.forEach { m ->
                DropdownMenuItem(text = { Text("за $m мин") }, onClick = { onChange(m); open = false })
            }
        }
    }
}
