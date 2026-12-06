package com.namaz.parser

import kotlin.math.abs
import kotlin.math.min

/**
 * Сопоставляет столбцы с намазами, когда названия распознаны не все.
 * Столбцы идут по порядку (слева направо), намазы тоже: Фаджр, Восход, Зухр, Аср, Магриб, Иша.
 * Динамическое программирование выбирает возрастающее соответствие, минимизируя отличие
 * среднего времени столбца от типичного времени намаза. Распознанные названия — жёсткие ограничения.
 */
object Guesser {

    /** Типичное время (минуты от полуночи) — грубый ориентир, главное — порядок. */
    private val expected = mapOf(
        Prayer.FAJR to 330.0,
        Prayer.SUNRISE to 420.0,
        Prayer.DHUHR to 760.0,
        Prayer.ASR to 960.0,
        Prayer.MAGHRIB to 1110.0,
        Prayer.ISHA to 1200.0,
    )
    private val skipPrayerCost = mapOf(Prayer.SUNRISE to 1.5).withDefault { 12.0 }
    private const val SKIP_COLUMN_COST = 4.0
    private const val INF = 1e18

    fun guess(avgMinutes: List<Double?>, named: Map<Int, Prayer>): Map<Int, Prayer?> {
        solve(avgMinutes, named)?.let { return it }
        // Названия противоречат порядку — игнорируем их и угадываем только по порядку.
        return solve(avgMinutes, emptyMap()) ?: avgMinutes.indices.associateWith { null }
    }

    /** Допустимые окна (минуты): 12:07 никак не может быть Фаджром. */
    private val window = mapOf(
        Prayer.FAJR to 120.0..560.0,
        Prayer.SUNRISE to 240.0..620.0,
        Prayer.DHUHR to 600.0..900.0,
        Prayer.ASR to 780.0..1140.0,
        Prayer.MAGHRIB to 900.0..1320.0,
        Prayer.ISHA to 960.0..1440.0,
    )

    private fun plausible(avg: Double?, p: Prayer): Boolean {
        if (avg == null) return true
        val w = window.getValue(p)
        return avg in w || (p.ordinal >= Prayer.DHUHR.ordinal && avg + 720 in w) || (p == Prayer.ISHA && avg < 120)
    }

    private fun cost(avg: Double?, p: Prayer): Double {
        if (avg == null) return 3.0
        val e = expected.getValue(p)
        // Учитываем запись во 12-часовом формате: «3:42» у Асра.
        val d = if (p.ordinal >= Prayer.DHUHR.ordinal) min(abs(avg - e), abs(avg + 720 - e)) else abs(avg - e)
        return d / 90.0
    }

    private fun solve(avg: List<Double?>, named: Map<Int, Prayer>): Map<Int, Prayer?>? {
        val prayers = Prayer.entries
        val n = avg.size
        val m = prayers.size
        val namedPrayers = named.values.toSet()
        val dp = Array(n + 1) { DoubleArray(m + 1) { INF } }
        val from = Array(n + 1) { IntArray(m + 1) { -1 } } // 0 — пропуск столбца, 1 — пропуск намаза, 2 — назначение
        dp[0][0] = 0.0
        for (i in 0..n) for (j in 0..m) {
            val cur = dp[i][j]
            if (cur >= INF) continue
            if (i < n && i !in named) relax(dp, from, i + 1, j, cur + SKIP_COLUMN_COST, 0)
            if (j < m && prayers[j] !in namedPrayers) relax(dp, from, i, j + 1, cur + skipPrayerCost.getValue(prayers[j]), 1)
            if (i < n && j < m) {
                val ok = named[i]?.let { it == prayers[j] } ?: (prayers[j] !in namedPrayers && plausible(avg[i], prayers[j]))
                if (ok) relax(dp, from, i + 1, j + 1, cur + cost(avg[i], prayers[j]), 2)
            }
        }
        if (dp[n][m] >= INF) return null
        val res = HashMap<Int, Prayer?>()
        var i = n
        var j = m
        while (i > 0 || j > 0) {
            when (from[i][j]) {
                0 -> { i--; res[i] = null }
                1 -> j--
                2 -> { i--; j--; res[i] = prayers[j] }
                else -> return null
            }
        }
        return res
    }

    private fun relax(dp: Array<DoubleArray>, from: Array<IntArray>, i: Int, j: Int, v: Double, how: Int) {
        if (v < dp[i][j]) { dp[i][j] = v; from[i][j] = how }
    }
}
