package com.namaz.parser

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Намазы в порядке следования в течение дня. Восход только показывается, без уведомлений. */
enum class Prayer(val ru: String, val notifiable: Boolean) {
    FAJR("Фаджр", true),
    SUNRISE("Восход", false),
    DHUHR("Зухр", true),
    ASR("Аср", true),
    MAGHRIB("Магриб", true),
    ISHA("Иша", true);

    companion object {
        val notifiableList: List<Prayer> = entries.filter { it.notifiable }
    }
}

/** Прямоугольник в пикселях исходного изображения. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val cx: Double get() = (left + right) / 2.0
    val cy: Double get() = (top + bottom) / 2.0

    fun intersectionArea(o: Box): Long {
        val w = minOf(right, o.right) - maxOf(left, o.left)
        val h = minOf(bottom, o.bottom) - maxOf(top, o.top)
        return if (w <= 0 || h <= 0) 0 else w.toLong() * h
    }

    /** Доля площади меньшего прямоугольника, покрытая пересечением. */
    fun overlapRatio(o: Box): Double {
        val minArea = minOf(width.toLong() * height, o.width.toLong() * o.height).coerceAtLeast(1)
        return intersectionArea(o).toDouble() / minArea
    }

    fun union(o: Box) = Box(minOf(left, o.left), minOf(top, o.top), maxOf(right, o.right), maxOf(bottom, o.bottom))
}

enum class OcrSource { LATIN, CYRILLIC }

/** Одно распознанное слово (элемент ML Kit или слово Tesseract) с координатами. */
data class OcrToken(
    val text: String,
    val box: Box,
    val source: OcrSource = OcrSource.LATIN,
    val confidence: Float = 1f,
)

enum class CellIssue {
    /** Значение не найдено. */
    MISSING,
    /** Нарушен порядок внутри дня (Фаджр < Зухр < Аср < Магриб < Иша). */
    OUT_OF_ORDER,
    /** Резкий скачок относительно соседних дней. */
    JUMP,
}

enum class Layout {
    /** Строки — дни, столбцы — намазы (самый частый вид месячной таблицы). */
    DAY_ROWS,
    /** Строки — намазы, столбцы — дни (в т.ч. расписание на один день: «Бомдод 05:12»). */
    PRAYER_ROWS,
    NONE,
}

/** Что известно о дате строки/столбца из распознанного текста. */
data class DateInfo(
    val dayOfMonth: Int? = null,
    val month: Int? = null,
    val year: Int? = null,
    val weekday: DayOfWeek? = null,
    /** Все числа строки по столбцам (например, день по хиджре и григорианский день). */
    val dayColumns: List<Int?> = emptyList(),
)

/** «Сырая» строка расписания: значения по индексам обнаруженных столбцов времени. */
data class RawDay(
    val dateInfo: DateInfo,
    val values: Map<Int, LocalTime>,
)

/** Обнаруженный столбец (или строка в PRAYER_ROWS) со временем одного намаза. */
data class DetectedColumn(
    val index: Int,
    val prayer: Prayer?,
    /** true — сопоставлен по распознанному названию, false — угадан по порядку/времени. */
    val byName: Boolean,
    /** Как было написано название (если найдено). */
    val label: String? = null,
    val samples: List<LocalTime> = emptyList(),
)

data class ParsedDay(
    val date: LocalDate?,
    val dateInfo: DateInfo,
    val times: Map<Prayer, LocalTime>,
    val issues: Map<Prayer, CellIssue> = emptyMap(),
)

data class ParseResult(
    val layout: Layout,
    val rawDays: List<RawDay>,
    val columns: List<DetectedColumn>,
    val month: Int?,
    val year: Int?,
    val days: List<ParsedDay>,
    /** Названия намазов распознаны не все — нужно подтвердить соответствие столбцов. */
    val needsColumnConfirmation: Boolean,
    /** Месяц/год не найдены — спросить у пользователя. */
    val needsMonthYear: Boolean,
    val warnings: List<String> = emptyList(),
    /** Y верхнего края первой строки данных — выше лежат заголовки (могут быть повёрнуты на 90°). */
    val headerBottom: Int? = null,
) {
    val isEmpty: Boolean get() = days.isEmpty()
}
