package com.namaz.app.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.namaz.app.domain.DaySchedule
import com.namaz.app.domain.RuFormat
import com.namaz.app.domain.UpcomingPrayer
import com.namaz.parser.Prayer
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

private const val CENTER_PAGE = 5000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onImport: () -> Unit, onSettings: () -> Unit, vm: HomeViewModel = viewModel()) {
    val header by vm.header.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val hasData by vm.hasAnyData.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val asked by vm.notificationPermissionAsked.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }

    // Разрешение на уведомления (Android 13+) — при первом запуске.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshPermissions()
    }
    LaunchedEffect(asked) {
        if (asked == false) {
            vm.markNotificationPermissionAsked()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val today = now.toLocalDate()
    val pager = rememberPagerState(initialPage = CENTER_PAGE) { CENTER_PAGE * 2 }
    val scope = rememberCoroutineScope()
    // День, на котором открыт pager, считаем от даты первого показа экрана.
    val baseDate = remember { LocalDate.now() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Время намаза") },
                actions = {
                    IconButton(onClick = onImport) { Icon(Icons.Default.Add, contentDescription = "Загрузить расписание") }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Настройки") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!perms.notifications || !perms.exactAlarms) {
                WarningCard(
                    text = if (!perms.notifications) "Уведомления выключены — напоминания не придут."
                    else "Нет разрешения на точные будильники — уведомления могут опаздывать.",
                    action = "Исправить",
                    onClick = onSettings,
                )
            }
            header.lastDate?.let { last ->
                val left = ChronoUnit.DAYS.between(today, last)
                if (left < 3) {
                    WarningCard(
                        text = if (left < 0) "Расписание закончилось ${RuFormat.dayMonth(last)}. Загрузите новое."
                        else "Расписание заканчивается ${RuFormat.dayMonth(last)}. Загрузите новое.",
                        action = "Загрузить",
                        onClick = onImport,
                    )
                }
            }

            if (hasData == false) {
                EmptyState(onImport)
                return@Column
            }

            NextPrayerCard(header.next, now)

            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий день")
                }
                val shown = baseDate.plusDays((pager.currentPage - CENTER_PAGE).toLong())
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(RuFormat.fullDate(shown), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    val rel = when (ChronoUnit.DAYS.between(today, shown)) {
                        0L -> "Сегодня"; 1L -> "Завтра"; -1L -> "Вчера"; else -> null
                    }
                    if (rel != null) Text(rel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    else TextButton(onClick = {
                        scope.launch { pager.animateScrollToPage(CENTER_PAGE + ChronoUnit.DAYS.between(baseDate, today).toInt()) }
                    }) { Text("К сегодняшнему дню") }
                }
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Следующий день")
                }
            }

            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                val date = baseDate.plusDays((page - CENTER_PAGE).toLong())
                val dayFlow = remember(date) { vm.day(date) }
                val day by dayFlow.collectAsState(initial = null)
                DayPage(date, day, header.next, now, onImport)
            }
        }
    }
}

@Composable
private fun WarningCard(text: String, action: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(8.dp))
            Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun EmptyState(onImport: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("☪", fontSize = 64.sp)
        Spacer(Modifier.height(16.dp))
        Text("Расписания пока нет", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Сфотографируйте расписание намазов (на день, неделю или месяц) — приложение распознает время и будет напоминать о каждом намазе.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onImport) { Text("Загрузить расписание") }
    }
}

@Composable
private fun NextPrayerCard(next: UpcomingPrayer?, now: LocalDateTime) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            if (next == null) {
                Text("Нет данных о ближайшем намазе", style = MaterialTheme.typography.titleMedium)
                return@Column
            }
            Text("Ближайший намаз", style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(next.prayer.ru, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text(RuFormat.time(next.at.toLocalTime()), style = MaterialTheme.typography.headlineMedium)
                if (next.at.toLocalDate() != now.toLocalDate()) {
                    Spacer(Modifier.width(8.dp))
                    Text("завтра", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            Text(
                "через " + RuFormat.countdown(Duration.between(now, next.at)),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun DayPage(date: LocalDate, day: DaySchedule?, next: UpcomingPrayer?, now: LocalDateTime, onImport: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (day == null) {
            Text(
                "Нет данных на этот день",
                Modifier.fillMaxWidth().padding(top = 32.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = onImport, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Загрузить расписание") }
            return@Column
        }
        for (p in Prayer.entries) {
            val t = day.times[p]
            val isNext = next != null && next.prayer == p && next.at.toLocalDate() == date
            val passed = t != null && date.atTime(t).isBefore(now)
            PrayerRow(
                prayer = p,
                time = t?.let(RuFormat::time) ?: "—",
                highlighted = isNext,
                dimmed = (passed && !isNext) || !p.notifiable,
                countdown = if (isNext) RuFormat.countdown(Duration.between(now, next!!.at)) else null,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PrayerRow(prayer: Prayer, time: String, highlighted: Boolean, dimmed: Boolean, countdown: String?) {
    val bg = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth()
            .background(bg, RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = if (highlighted) 18.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                prayer.ru,
                style = if (highlighted) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
                color = fg.copy(alpha = if (dimmed) 0.6f else 1f),
            )
            if (!prayer.notifiable) {
                Text("без уведомления", style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.6f))
            }
            if (countdown != null) {
                Text("через $countdown", style = MaterialTheme.typography.bodyMedium, color = fg)
            }
        }
        Box {
            Text(
                time,
                style = if (highlighted) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = fg.copy(alpha = if (dimmed) 0.6f else 1f),
            )
        }
    }
}
