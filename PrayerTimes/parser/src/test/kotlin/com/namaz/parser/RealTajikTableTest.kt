package com.namaz.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Настоящая таблица «Моҳи Ҷимоди-ус-Сонӣ 1448 (2026)»:
 * день по хиджре | день (ноябрь–декабрь) | день недели | Субҳ | Тулӯи офтоб | Қиём | Аср | Шом | Хуфтан.
 * Заголовки столбцов напечатаны вертикально — обычный OCR их не читает.
 */
class RealTajikTableTest {

    private val today = LocalDate.of(2026, 12, 6)

    private val data = """
        1 11 Чоршанбе 5:25 7:05 12:07 15:10 17:10 18:40
        2 12 Панчшанбе 5:26 7:06 12:07 15:09 17:09 18:39
        3 13 Ҷумъа 5:27 7:07 12:07 15:08 17:08 18:38
        4 14 Шанбе 5:29 7:09 12:07 15:07 17:07 18:37
        5 15 Якшанбе 5:30 7:10 12:07 15:07 17:07 18:37
        6 16 Душанбе 5:30 7:10 12:07 15:05 17:05 18:35
        7 17 Сешанбе 5:31 7:11 12:07 15:05 17:04 18:34
        8 18 Чоршанбе 5:32 7:12 12:07 15:04 17:04 18:34
        9 19 Панчшанбе 5:34 7:14 12:07 15:04 17:04 18:34
        10 20 Ҷумъа 5:35 7:15 12:07 15:03 17:03 18:33
        11 21 Шанбе 5:35 7:15 12:07 15:03 17:03 18:33
        12 22 Якшанбе 5:36 7:16 12:07 15:02 17:02 18:32
        13 23 Душанбе 5:37 7:17 12:07 15:02 17:02 18:32
        14 24 Сешанбе 5:38 7:18 12:08 15:00 17:00 18:30
        15 25 Чоршанбе 5:38 7:18 12:08 15:00 17:00 18:30
        16 26 Панчшанбе 5:40 7:20 12:09 14:59 16:59 18:29
        17 27 Ҷумъа 5:41 7:21 12:09 14:59 16:59 18:29
        18 28 Шанбе 5:42 7:22 12:10 14:58 16:58 18:28
        19 29 Якшанбе 5:44 7:24 12:10 14:57 16:57 18:27
        20 30 Душанбе 5:45 7:25 12:11 14:57 16:57 18:27
        21 1 Сешанбе 5:46 7:26 12:11 14:57 16:57 18:27
        22 2 Чоршанбе 5:47 7:27 12:11 14:56 16:56 18:26
        23 3 Панчшанбе 5:48 7:28 12:12 14:56 16:56 18:26
        24 4 Ҷумъа 5:49 7:29 12:12 14:56 16:56 18:26
        25 5 Шанбе 5:50 7:30 12:13 14:56 16:56 18:26
        26 6 Якшанбе 5:52 7:32 12:13 14:56 16:56 18:25
        27 7 Душанбе 5:53 7:33 12:13 14:55 16:55 18:25
        28 8 Сешанбе 5:54 7:34 12:14 14:55 16:55 18:25
        29 9 Чоршанбе 5:54 7:34 12:14 14:54 16:54 18:24
    """.trimIndent().lines().map { it.trim().split(" ") }

    private val colW = 120
    private fun cx(col: Int) = col * colW + 8 + 22

    /** Таблица; часть ячеек «склеена», как это делает ML Kit на тонких линиях таблицы. */
    private fun tokens(glue: Boolean): List<OcrToken> {
        val rows = ArrayList<List<String>>()
        rows += listOf("Соли", "ҳиҷрии қамарии", "1448", "(2026)")
        rows += listOf("", "Моҳи", "Ҷимоди-ус-Сонӣ")
        rows += listOf("") // строка вертикальных заголовков (не прочитана)
        data.forEachIndexed { i, r ->
            val cells = r.toMutableList()
            if (glue && i < 10) { cells[2] = cells[2] + cells[3]; cells[3] = "" }          // «Чоршанбе5:25»
            if (glue && i in 10..19) { cells[3] = cells[3] + "|" + cells[4]; cells[4] = "" } // «5:35|7:15»
            rows += cells
        }
        return TestGrid.tokens(rows, colW = colW)
    }

    /** Вертикальные заголовки, дочитанные после поворота: высокие узкие рамки над столбцами. */
    private fun rotatedHeader(): List<OcrToken> {
        val names = listOf("Ҷимоди-ус-Сонӣ", "Ноябр-Декабр", "Рӯзҳои", "Субҳ", "Тулӯи", "Қиём", "Аср", "Шом", "Хуфтан")
        return names.mapIndexed { c, n -> OcrToken(n, Box(cx(c) - 10, 82, cx(c) + 10, 82 + n.length * 9), OcrSource.CYRILLIC) }
    }

    private fun check(r: ParseResult) {
        assertEquals(29, r.days.size)
        assertEquals(listOf(Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA), r.columns.map { it.prayer })
        assertFalse(r.needsMonthYear)
        assertEquals(11, r.month)
        assertEquals(2026, r.year)
        assertEquals(LocalDate.of(2026, 11, 11), r.days[0].date)
        assertEquals(LocalDate.of(2026, 11, 30), r.days[19].date)
        assertEquals(LocalDate.of(2026, 12, 1), r.days[20].date)
        assertEquals(LocalDate.of(2026, 12, 9), r.days[28].date)
        val d = r.days[0].times
        assertEquals(LocalTime.of(5, 25), d[Prayer.FAJR])
        assertEquals(LocalTime.of(7, 5), d[Prayer.SUNRISE])
        assertEquals(LocalTime.of(12, 7), d[Prayer.DHUHR])
        assertEquals(LocalTime.of(15, 10), d[Prayer.ASR])
        assertEquals(LocalTime.of(17, 10), d[Prayer.MAGHRIB])
        assertEquals(LocalTime.of(18, 40), d[Prayer.ISHA])
        assertEquals(LocalTime.of(7, 15), r.days[10].times[Prayer.SUNRISE])
        val issues = r.days.flatMap { it.issues.entries }
        assertTrue("лишние подозрительные: $issues", issues.isEmpty())
    }

    @Test fun `vertical headers unread - dates from weekdays, columns by order`() {
        val r = ScheduleParser.parse(tokens(glue = false), today)
        check(r)
        assertTrue(r.needsColumnConfirmation)
        assertTrue(r.headerBottom != null)
    }

    @Test fun `glued tokens are split`() {
        check(ScheduleParser.parse(tokens(glue = true), today))
    }

    @Test fun `rotated headers read - no confirmation needed`() {
        val r = ScheduleParser.parse(tokens(glue = true) + rotatedHeader(), today)
        check(r)
        assertFalse(r.needsColumnConfirmation)
    }
}
