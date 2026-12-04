package com.namaz.app.ui.importing

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.namaz.app.domain.RuFormat
import com.namaz.parser.Layout
import com.namaz.parser.Prayer
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(onDone: () -> Unit, onBack: () -> Unit, vm: ImportViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    // --- Камера и галерея ---
    var pendingPhoto by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingPhoto
        if (ok && uri != null) vm.onImage(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onImage(uri)
    }
    val takePhoto = {
        val uri = newPhotoUri(ctx)
        pendingPhoto = uri
        camera.launch(uri)
    }
    val pickImage = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(state.stage) { if (state.stage == ImportStage.Saved) onDone() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); vm.clearMessage() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.stage == ImportStage.Review) "Проверьте расписание" else "Загрузка расписания") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val st = state.stage) {
                ImportStage.Idle -> PickSource(takePhoto, pickImage)
                is ImportStage.Processing -> Processing(st.message)
                is ImportStage.Error -> ErrorView(st.message, takePhoto, pickImage)
                ImportStage.Review, ImportStage.Saved -> ReviewView(state, vm)
            }
        }
    }

    val result = state.result
    if (state.showColumnDialog && result != null) {
        ColumnMappingDialog(
            columns = result.columns,
            rowsLayout = result.layout == Layout.PRAYER_ROWS,
            onConfirm = vm::confirmColumns,
            onDismiss = vm::dismissColumnDialog,
        )
    }
    if (state.showMonthYearDialog) {
        MonthYearDialog(
            initialMonth = state.month,
            initialYear = state.year,
            onConfirm = vm::setMonthYear,
            onDismiss = vm::dismissMonthYearDialog,
        )
    }
}

private fun newPhotoUri(ctx: Context): Uri {
    val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
    dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000 }?.forEach { it.delete() }
    val file = File(dir, "schedule_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
}

@Composable
private fun PickSource(takePhoto: () -> Unit, pickImage: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("📷", fontSize = 56.sp)
        Spacer(Modifier.height(16.dp))
        Text(
            "Сфотографируйте расписание намазов или выберите готовое фото. Подойдёт расписание на день, неделю или месяц.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = takePhoto, modifier = Modifier.fillMaxWidth()) { Text("Сделать фото") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = pickImage, modifier = Modifier.fillMaxWidth()) { Text("Выбрать из галереи") }
        Spacer(Modifier.height(24.dp))
        Text(
            "Советы: хорошее освещение, без бликов; лист ровно, таблица на весь кадр. Распознавание работает без интернета.",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Processing(message: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(message, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
    }
}

@Composable
private fun ErrorView(message: String, takePhoto: () -> Unit, pickImage: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = takePhoto, modifier = Modifier.fillMaxWidth()) { Text("Сделать фото ещё раз") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = pickImage, modifier = Modifier.fillMaxWidth()) { Text("Выбрать из галереи") }
    }
}

private val shortNames = mapOf(
    Prayer.FAJR to "Фаджр", Prayer.SUNRISE to "Восх.", Prayer.DHUHR to "Зухр",
    Prayer.ASR to "Аср", Prayer.MAGHRIB to "Магр.", Prayer.ISHA to "Иша",
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ReviewView(state: ImportUiState, vm: ImportViewModel) {
    val prayers = Prayer.entries.filter { it.notifiable || state.rows.any { r -> it in r.times } }
    var editCell by remember { mutableStateOf<Pair<Int, Prayer>?>(null) }
    var editDateRow by remember { mutableStateOf<Int?>(null) }
    var deleteRow by remember { mutableStateOf<Int?>(null) }
    val suspicious = state.rows.sumOf { it.issues.size }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val monthText = state.month?.let { m -> RuFormat.monthsNominative[m - 1] + (state.year?.let { " $it" } ?: "") } ?: "Месяц не указан"
            AssistChip(onClick = vm::openMonthYearDialog, label = { Text(monthText) })
            AssistChip(onClick = vm::openColumnDialog, label = { Text("Столбцы…") })
        }
        Text(
            if (suspicious > 0) "Красным отмечены подозрительные значения ($suspicious) — проверьте их. Нажмите на ячейку, чтобы исправить время; на дату — чтобы изменить дату; долгое нажатие на дату — удалить строку."
            else "Нажмите на ячейку, чтобы исправить время; на дату — чтобы изменить её; долгое нажатие на дату — удалить строку.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = if (suspicious > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Заголовок таблицы
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            HeaderCell("Дата", 1.3f)
            prayers.forEach { HeaderCell(shortNames.getValue(it), 1f) }
        }
        HorizontalDivider()

        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(state.rows) { i, row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(1.3f).height(44.dp)
                            .background(
                                if (row.date == null) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
                                RoundedCornerShape(8.dp),
                            )
                            .combinedClickable(onClick = { editDateRow = i }, onLongClick = { deleteRow = i }),
                        contentAlignment = Alignment.Center,
                    ) {
                        val d = row.date
                        Text(
                            if (d == null) "дата?" else "${RuFormat.shortDate(d)}\n${RuFormat.weekdayShort(d.dayOfWeek)}",
                            fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center,
                        )
                    }
                    prayers.forEach { p ->
                        val issue = row.issues[p]
                        val bg = when {
                            issue != null -> MaterialTheme.colorScheme.errorContainer
                            p in row.edited -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                        Box(
                            Modifier.weight(1f).height(44.dp).padding(2.dp)
                                .background(bg, RoundedCornerShape(8.dp))
                                .combinedClickable(onClick = { editCell = i to p }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                row.times[p]?.let(RuFormat::time) ?: "—",
                                fontSize = 13.sp,
                                fontWeight = if (issue != null) FontWeight.Bold else FontWeight.Normal,
                                color = if (issue != null) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        Button(
            onClick = vm::save,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            enabled = state.rows.isNotEmpty(),
        ) { Text("Сохранить (${RuFormat.days(state.rows.size)})") }
    }

    editCell?.let { (row, prayer) ->
        TimeEditDialog(
            title = "${prayer.ru}, ${state.rows[row].date?.let(RuFormat::dayMonth) ?: "строка ${row + 1}"}",
            initial = state.rows[row].times[prayer],
            onConfirm = { vm.setTime(row, prayer, it); editCell = null },
            onClear = { vm.setTime(row, prayer, null); editCell = null },
            onDismiss = { editCell = null },
        )
    }
    editDateRow?.let { row ->
        DateEditDialog(
            initial = state.rows[row].date,
            onConfirm = { date, shiftAll ->
                if (shiftAll) vm.shiftDatesFrom(date.minusDays(row.toLong())) else vm.setDate(row, date)
                editDateRow = null
            },
            onDismiss = { editDateRow = null },
        )
    }
    deleteRow?.let { row ->
        AlertDialog(
            onDismissRequest = { deleteRow = null },
            title = { Text("Удалить строку?") },
            text = { Text(state.rows[row].date?.let { "День ${RuFormat.dayMonth(it)} не будет сохранён." } ?: "Строка не будет сохранена.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.deleteRow(row); deleteRow = null }) { Text("Удалить") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { deleteRow = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text,
        Modifier.weight(weight),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}

