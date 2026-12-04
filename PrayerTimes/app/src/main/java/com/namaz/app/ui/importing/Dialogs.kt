package com.namaz.app.ui.importing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.namaz.app.domain.RuFormat
import com.namaz.parser.DetectedColumn
import com.namaz.parser.Prayer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Подтверждение: какой столбец (или строка) к какому намазу относится. */
@Composable
fun ColumnMappingDialog(
    columns: List<DetectedColumn>,
    rowsLayout: Boolean,
    onConfirm: (Map<Int, Prayer?>) -> Unit,
    onDismiss: () -> Unit,
) {
    val mapping = remember { mutableStateMapOf<Int, Prayer?>().apply { columns.forEach { put(it.index, it.prayer) } } }
    val duplicates = mapping.values.filterNotNull().groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    val unit = if (rowsLayout) "Строка" else "Столбец"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (rowsLayout) "Какая строка — какой намаз?" else "Какой столбец — какой намаз?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Не все названия удалось распознать. Мы определили намазы по порядку — проверьте и при необходимости исправьте.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                for (c in columns) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("$unit ${c.index + 1}" + (c.label?.let { " («$it»)" } ?: ""), fontWeight = FontWeight.Bold)
                            Text(c.samples.joinToString(", ") { RuFormat.time(it) }, style = MaterialTheme.typography.bodySmall)
                        }
                        PrayerDropdown(
                            value = mapping[c.index],
                            isError = mapping[c.index] in duplicates,
                            onChange = { mapping[c.index] = it },
                        )
                    }
                }
                if (duplicates.isNotEmpty()) {
                    Text(
                        "Один намаз выбран несколько раз: ${duplicates.joinToString { it.ru }}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(mapping.toMap()) }, enabled = duplicates.isEmpty()) { Text("Подтвердить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun PrayerDropdown(value: Prayer?, isError: Boolean, onChange: (Prayer?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(
                value?.ru ?: "Пропустить",
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Prayer.entries.forEach { p ->
                DropdownMenuItem(text = { Text(p.ru) }, onClick = { onChange(p); open = false })
            }
            DropdownMenuItem(text = { Text("Пропустить") }, onClick = { onChange(null); open = false })
        }
    }
}

/** Выбор месяца и года, если они не распознаны. */
@Composable
fun MonthYearDialog(initialMonth: Int?, initialYear: Int?, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val now = LocalDate.now()
    var month by remember { mutableStateOf(initialMonth ?: now.monthValue) }
    var year by remember { mutableStateOf(initialYear ?: now.year) }
    var open by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Месяц и год расписания") },
        text = {
            Column {
                Text("Не удалось распознать месяц или год. Укажите, к какому месяцу относится расписание.")
                Spacer(Modifier.height(16.dp))
                Box {
                    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(RuFormat.monthsNominative[month - 1])
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        RuFormat.monthsNominative.forEachIndexed { i, name ->
                            DropdownMenuItem(text = { Text(name) }, onClick = { month = i + 1; open = false })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { year-- }) { Text("−") }
                    Text("$year", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
                    OutlinedButton(onClick = { year++ }) { Text("+") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(month, year) }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeEditDialog(
    title: String,
    initial: LocalTime?,
    onConfirm: (LocalTime) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initial?.hour ?: 12, initial?.minute ?: 0, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = {
            Row {
                TextButton(onClick = onClear) { Text("Очистить") }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateEditDialog(initial: LocalDate?, onConfirm: (LocalDate, Boolean) -> Unit, onDismiss: () -> Unit) {
    val start = initial ?: LocalDate.now()
    val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    var shiftAll by remember { mutableStateOf(false) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis ?: return@TextButton
                onConfirm(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate(), shiftAll)
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    ) {
        Column {
            DatePicker(state = state, showModeToggle = false)
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = shiftAll, onCheckedChange = { shiftAll = it })
                Text("Пересчитать даты остальных строк подряд", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
