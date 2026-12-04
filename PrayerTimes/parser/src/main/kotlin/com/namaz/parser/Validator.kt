package com.namaz.parser

import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Проверка логики расписания: порядок внутри дня, скачки между днями, пропуски. */
object Validator {

    private const val JUMP_TWO_NEIGHBOURS = 20
    private const val JUMP_ONE_NEIGHBOUR = 30

    fun validate(days: List<ParsedDay>, hasSunrise: Boolean = true): List<ParsedDay> {
        val withOrder = days.map { d ->
            val issues = HashMap<Prayer, CellIssue>()
            for (p in Prayer.entries) {
                if (p !in d.times && (p.notifiable || (p == Prayer.SUNRISE && hasSunrise))) issues[p] = CellIssue.MISSING
            }
            for (p in outOfOrder(d.times)) issues[p] = CellIssue.OUT_OF_ORDER
            d.copy(issues = issues)
        }
        // Скачки: сравниваем со средним соседних дней (только если даты идут подряд).
        return withOrder.mapIndexed { i, d ->
            val prev = withOrder.getOrNull(i - 1)?.takeIf { isConsecutive(it, d) }
            val next = withOrder.getOrNull(i + 1)?.takeIf { isConsecutive(d, it) }
            val issues = d.issues.toMutableMap()
            for ((p, t) in d.times) {
                if (p in issues) continue
                val neighbours = listOfNotNull(prev?.times?.get(p), next?.times?.get(p))
                if (neighbours.isEmpty()) continue
                val avg = neighbours.map { it.toMinutes() }.average()
                val limit = if (neighbours.size == 2) JUMP_TWO_NEIGHBOURS else JUMP_ONE_NEIGHBOUR
                // Если соседи сами сильно расходятся между собой — не судим.
                val neighboursAgree = neighbours.size < 2 || abs(neighbours[0].toMinutes() - neighbours[1].toMinutes()) <= limit
                if (neighboursAgree && abs(t.toMinutes() - avg) > limit) issues[p] = CellIssue.JUMP
            }
            d.copy(issues = issues)
        }
    }

    private fun isConsecutive(a: ParsedDay, b: ParsedDay): Boolean {
        if (a.date == null || b.date == null) return true
        return ChronoUnit.DAYS.between(a.date, b.date) == 1L
    }

    private fun LocalTime.toMinutes() = hour * 60 + minute

    /**
     * Ячейки, нарушающие порядок. Ищем наибольшие возрастающие подпоследовательности;
     * ячейка подозрительна, если она не входит хотя бы в одну из них (т.е. непонятно, кто прав —
     * подсвечиваем все спорные).
     */
    fun outOfOrder(times: Map<Prayer, LocalTime>): Set<Prayer> {
        val items = Prayer.entries.mapNotNull { p -> times[p]?.let { p to it.toMinutes() } }
        val n = items.size
        if (n < 2) return emptySet()
        val end = IntArray(n) { 1 }   // длина ЛВП, заканчивающейся в i
        val start = IntArray(n) { 1 } // длина ЛВП, начинающейся в i
        for (i in 0 until n) for (j in 0 until i) if (items[j].second < items[i].second) end[i] = maxOf(end[i], end[j] + 1)
        for (i in n - 1 downTo 0) for (j in i + 1 until n) if (items[j].second > items[i].second) start[i] = maxOf(start[i], start[j] + 1)
        val best = end.max()
        val inSome = (0 until n).filter { end[it] + start[it] - 1 == best }
        // В каждую наибольшую подпоследовательность входит ровно один элемент с данным значением end[]
        val inAll = inSome.groupBy { end[it] }.filterValues { it.size == 1 }.values.flatten().toSet()
        return (0 until n).filter { it !in inAll }.map { items[it].first }.toSet()
    }
}
