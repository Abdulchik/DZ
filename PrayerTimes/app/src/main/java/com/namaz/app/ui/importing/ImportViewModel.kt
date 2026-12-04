package com.namaz.app.ui.importing

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.namaz.app.NamazApp
import com.namaz.app.domain.DaySchedule
import com.namaz.app.ui.common.container
import com.namaz.parser.CellIssue
import com.namaz.parser.ParseResult
import com.namaz.parser.ParsedDay
import com.namaz.parser.Prayer
import com.namaz.parser.ScheduleParser
import com.namaz.parser.Validator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** Строка таблицы на экране проверки. */
data class EditableDay(
    val date: LocalDate?,
    val times: Map<Prayer, LocalTime>,
    val issues: Map<Prayer, CellIssue> = emptyMap(),
    val edited: Set<Prayer> = emptySet(),
)

sealed interface ImportStage {
    data object Idle : ImportStage
    data class Processing(val message: String) : ImportStage
    data object Review : ImportStage
    data class Error(val message: String) : ImportStage
    data object Saved : ImportStage
}

data class ImportUiState(
    val stage: ImportStage = ImportStage.Idle,
    val result: ParseResult? = null,
    val rows: List<EditableDay> = emptyList(),
    val month: Int? = null,
    val year: Int? = null,
    val showColumnDialog: Boolean = false,
    val showMonthYearDialog: Boolean = false,
    val message: String? = null,
)

class ImportViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state

    fun onImage(uri: Uri) {
        _state.value = ImportUiState(stage = ImportStage.Processing("Подготовка…"))
        viewModelScope.launch {
            val result = runCatching {
                c.recognizer.recognize(uri) { msg -> _state.update { it.copy(stage = ImportStage.Processing(msg)) } }
            }.getOrElse { e ->
                _state.update { it.copy(stage = ImportStage.Error("Ошибка распознавания: ${e.message ?: e.javaClass.simpleName}")) }
                return@launch
            }
            if (result.isEmpty) {
                _state.update {
                    it.copy(stage = ImportStage.Error(
                        "Не удалось найти расписание на фото.\n\nСоветы: снимайте при хорошем освещении, держите телефон ровно над листом, чтобы таблица занимала весь кадр и цифры были чёткими.",
                    ))
                }
                return@launch
            }
            _state.value = ImportUiState(
                stage = ImportStage.Review,
                result = result,
                rows = result.days.map { it.toEditable() },
                month = result.month,
                year = result.year,
                showColumnDialog = result.needsColumnConfirmation,
                showMonthYearDialog = !result.needsColumnConfirmation && result.needsMonthYear,
                message = result.warnings.joinToString("\n").ifEmpty { null },
            )
        }
    }

    private fun ParsedDay.toEditable() = EditableDay(date, times, issues)

    // ----- Столбцы -----

    fun openColumnDialog() = _state.update { it.copy(showColumnDialog = true) }
    fun dismissColumnDialog() = _state.update { it.copy(showColumnDialog = false) }

    /** Пользователь подтвердил, какой столбец к какому намазу относится. Ручные правки сбрасываются. */
    fun confirmColumns(mapping: Map<Int, Prayer?>) {
        val s = _state.value
        val r = s.result ?: return
        val re = ScheduleParser.reassemble(r, mapping, s.month, s.year)
        _state.update {
            it.copy(
                result = re,
                rows = re.days.map { d -> d.toEditable() },
                showColumnDialog = false,
                showMonthYearDialog = re.needsMonthYear,
            )
        }
    }

    // ----- Месяц и год -----

    fun openMonthYearDialog() = _state.update { it.copy(showMonthYearDialog = true) }
    fun dismissMonthYearDialog() = _state.update { it.copy(showMonthYearDialog = false) }

    /** Меняются только даты строк, исправленное время сохраняется. */
    fun setMonthYear(month: Int, year: Int) {
        val s = _state.value
        val r = s.result ?: return
        val re = ScheduleParser.reassemble(r, null, month, year)
        val rows = s.rows.mapIndexed { i, row -> row.copy(date = re.days.getOrNull(i)?.date ?: row.date) }
        _state.update { it.copy(result = re, month = month, year = year, rows = revalidate(rows), showMonthYearDialog = false) }
    }

    // ----- Правка ячеек -----

    fun setTime(row: Int, prayer: Prayer, time: LocalTime?) = _state.update { s ->
        val rows = s.rows.toMutableList()
        val r = rows[row]
        val times = r.times.toMutableMap()
        if (time == null) times.remove(prayer) else times[prayer] = time
        rows[row] = r.copy(times = times, edited = r.edited + prayer)
        s.copy(rows = revalidate(rows))
    }

    fun setDate(row: Int, date: LocalDate) = _state.update { s ->
        val rows = s.rows.toMutableList()
        rows[row] = rows[row].copy(date = date)
        s.copy(rows = revalidate(rows))
    }

    /** Сдвинуть даты всех строк так, чтобы первая стала [first] (удобно для недельных расписаний). */
    fun shiftDatesFrom(first: LocalDate) = _state.update { s ->
        s.copy(rows = revalidate(s.rows.mapIndexed { i, r -> r.copy(date = first.plusDays(i.toLong())) }))
    }

    fun deleteRow(row: Int) = _state.update { s -> s.copy(rows = revalidate(s.rows.filterIndexed { i, _ -> i != row })) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private fun revalidate(rows: List<EditableDay>): List<EditableDay> {
        val hasSunrise = rows.any { Prayer.SUNRISE in it.times }
        val validated = Validator.validate(rows.map { ParsedDay(it.date, com.namaz.parser.DateInfo(), it.times) }, hasSunrise)
        // Значения, исправленные вручную, не подсвечиваем как «скачок» — пользователь их проверил.
        return rows.mapIndexed { i, r ->
            val issues = validated[i].issues.filter { (p, issue) -> !(p in r.edited && issue == CellIssue.JUMP) }
            r.copy(issues = issues)
        }
    }

    // ----- Сохранение -----

    fun save() {
        val s = _state.value
        val noDate = s.rows.count { it.date == null }
        if (noDate > 0) {
            _state.update { it.copy(message = "У $noDate строк(и) не определена дата. Нажмите на дату, чтобы указать её, или укажите месяц и год.") }
            return
        }
        val days = s.rows.filter { it.times.isNotEmpty() }
            .associateBy { it.date!! } // при повторе даты берём последнюю строку
            .map { (d, r) -> DaySchedule(d, r.times) }
        if (days.isEmpty()) {
            _state.update { it.copy(message = "Нечего сохранять") }
            return
        }
        viewModelScope.launch {
            c.scheduleRepository.save(days)
            (getApplication<Application>() as NamazApp).rescheduleAsync()
            _state.update { it.copy(stage = ImportStage.Saved) }
        }
    }

    fun reset() { _state.value = ImportUiState() }
}
