package com.namaz.parser

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/**
 * Определяет по дням недели, какой столбец чисел — григорианские даты и какой это месяц/год.
 *
 * Пример: в таджикской таблице рядом идут день по хиджре (1, 2, 3…) и день по григорианскому
 * календарю (11, 12, … 30, 1, 2…), а месяц написан вертикально и не распознаётся.
 * Перебираем столбцы и месяцы вокруг сегодняшней даты, выбираем вариант, где числа
 * совпадают с распознанными днями недели.
 */
object DateInference {

    data class Inferred(val column: Int, val month: Int, val year: Int, val score: Double)

    fun infer(raw: List<RawDay>, monthHints: Set<Int>, yearHint: Int?, today: LocalDate): Inferred? {
        val weekdays = raw.count { it.dateInfo.weekday != null }
        if (weekdays < 2) return null
        val columns = raw.maxOfOrNull { it.dateInfo.dayColumns.size } ?: 0
        // Если столбец один, его значения лежат в dayOfMonth.
        val series: List<List<Int?>> = if (columns >= 2) {
            (0 until columns).map { c -> raw.map { it.dateInfo.dayColumns.getOrNull(c) } }
        } else {
            listOf(raw.map { it.dateInfo.dayOfMonth })
        }
        if (series.all { s -> s.count { it != null } < 2 }) return null

        val thisMonth = YearMonth.from(today)
        var best: Inferred? = null
        var second = Double.NEGATIVE_INFINITY
        for ((ci, days) in series.withIndex()) {
            for (offset in -12..12) {
                val ym = thisMonth.plusMonths(offset.toLong())
                if (yearHint != null && ym.year != yearHint && !(offset in -1..1)) continue
                var score = 0.0
                val dates = datesFor(days, ym)
                for ((i, d) in dates.withIndex()) {
                    val wd = raw[i].dateInfo.weekday
                    if (days[i] != null && d == null) score -= 3
                    if (d != null && wd != null) score += if (d.dayOfWeek == wd) 1.0 else -1.0
                }
                // При равенстве — ближе к сегодняшнему дню, с подсказками из заголовка.
                score -= abs(offset) * 0.3
                if (ym.monthValue in monthHints) score += 1.5
                if (yearHint != null && ym.year == yearHint) score += 0.5
                if (best == null || score > best.score) {
                    if (best != null) second = maxOf(second, best.score)
                    best = Inferred(if (columns >= 2) ci else 0, ym.monthValue, ym.year, score)
                } else {
                    second = maxOf(second, score)
                }
            }
        }
        val b = best ?: return null
        // Уверенность: большинство дней недели совпало.
        if (b.score < weekdays * 0.5) return null
        return b
    }

    /** Даты строк, начиная с месяца [start], с переходом на следующий месяц при «…30, 31, 1». */
    fun datesFor(days: List<Int?>, start: YearMonth): List<LocalDate?> {
        var ym = start
        var prev: Int? = null
        return days.map { d ->
            if (d == null) return@map null
            if (prev != null && d < prev!! - 10) ym = ym.plusMonths(1)
            prev = d
            if (d in 1..ym.lengthOfMonth()) ym.atDay(d) else null
        }
    }

}
