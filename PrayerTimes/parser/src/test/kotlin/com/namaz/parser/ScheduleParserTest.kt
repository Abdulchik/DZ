package com.namaz.parser

import com.namaz.parser.TestGrid.row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ScheduleParserTest {

    private val today = LocalDate.of(2026, 12, 4)
    private fun t(s: String) = LocalTime.parse(if (s.length == 4) "0$s" else s)
    private fun hm(min: Int) = "%d:%02d".format(min / 60, min % 60)

    private val weekdaysTj = listOf("Душанбе", "Сешанбе", "Чоршанбе", "Панҷшанбе", "Ҷумъа", "Шанбе", "Якшанбе")

    /** Времена дня i (минуты) — плавно меняются, как в настоящем расписании. */
    private fun dayTimes(i: Int) = listOf(365 + i, 455 + i, 735, 893 - i, 1015 - i, 1105 - i)

    private fun monthTable(days: Int = 10, header: List<String>?, twelveHour: Boolean = false, dateCell: (Int) -> String = { "${it + 1}" }): List<List<String>> {
        val rows = ArrayList<List<String>>()
        rows += row("Ҷадвали", "вақти намоз")
        rows += row("", "Декабр 2026")
        if (header != null) rows += header
        for (i in 0 until days) {
            val times = dayTimes(i).mapIndexed { idx, m -> if (twelveHour && idx >= 3) hm(m - 720) else hm(m) }
            rows += listOf(dateCell(i), weekdaysTj[(i + 1) % 7]) + times
        }
        return rows
    }

    private val tjHeader = row("Сана", "Рӯз", "Бомдод", "Офтоб", "Пешин", "Дигар", "Шом", "Хуфтон")

    @Test fun `monthly tajik table`() {
        val r = ScheduleParser.parse(TestGrid.tokens(monthTable(10, tjHeader)), today)
        assertEquals(Layout.DAY_ROWS, r.layout)
        assertEquals(10, r.days.size)
        assertEquals(12, r.month)
        assertEquals(2026, r.year)
        assertFalse(r.needsColumnConfirmation)
        assertFalse(r.needsMonthYear)
        assertEquals(LocalDate.of(2026, 12, 1), r.days[0].date)
        assertEquals(LocalDate.of(2026, 12, 10), r.days[9].date)
        val d0 = r.days[0].times
        assertEquals(t("6:05"), d0[Prayer.FAJR])
        assertEquals(t("7:35"), d0[Prayer.SUNRISE])
        assertEquals(t("12:15"), d0[Prayer.DHUHR])
        assertEquals(t("14:53"), d0[Prayer.ASR])
        assertEquals(t("16:55"), d0[Prayer.MAGHRIB])
        assertEquals(t("18:25"), d0[Prayer.ISHA])
        assertTrue(r.days.all { it.issues.isEmpty() })
    }

    @Test fun `russian header with ocr mistakes and 12h afternoon`() {
        val header = row("Число", "День", "Фаджp", "Вoсход", "Зухр", "Acp", "Магрнб", "Ишa")
        val r = ScheduleParser.parse(TestGrid.tokens(monthTable(7, header, twelveHour = true)), today)
        assertFalse(r.needsColumnConfirmation)
        assertEquals(t("14:53"), r.days[0].times[Prayer.ASR])
        assertEquals(t("18:25"), r.days[0].times[Prayer.ISHA])
        assertTrue(r.days.all { it.issues.isEmpty() })
    }

    @Test fun `multi word header`() {
        val header = row("Сана", "Рӯз", "Намози бомдод", "Офтоб баромад", "Намози пешин", "Намози дигар", "Намози шом", "Намози хуфтон")
        val r = ScheduleParser.parse(TestGrid.tokens(monthTable(5, header)), today)
        assertFalse(r.needsColumnConfirmation)
        assertEquals(Prayer.SUNRISE, r.columns[1].prayer)
        assertEquals(t("7:35"), r.days[0].times[Prayer.SUNRISE])
    }

    @Test fun `no header - guessed by order, confirmation needed`() {
        val r = ScheduleParser.parse(TestGrid.tokens(monthTable(8, header = null)), today)
        assertTrue(r.needsColumnConfirmation)
        assertEquals(listOf(Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA), r.columns.map { it.prayer })
        // пользователь подтвердил
        val confirmed = ScheduleParser.reassemble(r, r.columns.associate { it.index to it.prayer }, today = today)
        assertFalse(confirmed.needsColumnConfirmation)
        assertEquals(t("6:05"), confirmed.days[0].times[Prayer.FAJR])
    }

    @Test fun `five columns without sunrise`() {
        val rows = (0 until 6).map { i -> listOf("${i + 1}") + dayTimes(i).filterIndexed { idx, _ -> idx != 1 }.map(::hm) }
        val r = ScheduleParser.parse(TestGrid.tokens(listOf(row("Декабрь 2026")) + rows), today)
        assertEquals(listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA), r.columns.map { it.prayer })
        assertNull(r.days[0].times[Prayer.SUNRISE])
        assertTrue(r.days[0].issues.isEmpty())
    }

    @Test fun `suspicious values are flagged`() {
        val rows = monthTable(7, tjHeader).toMutableList()
        // день 3 (индекс строки 2 + заголовки): Аср 11:40 — нарушен порядок
        val d3 = rows[3 + 2].toMutableList(); d3[5] = "11:40"; rows[3 + 2] = d3
        // день 5: Шом 17:55 вместо ~16:51 — скачок
        val d5 = rows[3 + 4].toMutableList(); d5[6] = "17:55"; rows[3 + 4] = d5
        val r = ScheduleParser.parse(TestGrid.tokens(rows), today)
        val i3 = r.days[2].issues
        assertEquals(CellIssue.OUT_OF_ORDER, i3[Prayer.ASR])
        assertEquals(CellIssue.JUMP, r.days[4].issues[Prayer.MAGHRIB])
        assertTrue(r.days[0].issues.isEmpty())
    }

    @Test fun `missing month asks user, then reassembles`() {
        val rows = (0 until 5).map { i -> listOf("${i + 1}") + dayTimes(i).map(::hm) }
        val header = row("", "Бомдод", "Офтоб", "Пешин", "Дигар", "Шом", "Хуфтон")
        val r = ScheduleParser.parse(TestGrid.tokens(listOf(header) + rows), today)
        assertTrue(r.needsMonthYear)
        val fixed = ScheduleParser.reassemble(r, month = 1, year = 2027, today = today)
        assertFalse(fixed.needsMonthYear)
        assertEquals(LocalDate.of(2027, 1, 1), fixed.days[0].date)
    }

    @Test fun `month rollover inside table`() {
        val rows = listOf(29, 30, 1, 2).mapIndexed { i, d -> listOf("$d") + dayTimes(i).map(::hm) }
        val r = ScheduleParser.parse(TestGrid.tokens(listOf(row("Ноябрь 2026")) + rows), today)
        assertEquals(LocalDate.of(2026, 11, 29), r.days[0].date)
        assertEquals(LocalDate.of(2026, 12, 1), r.days[2].date)
    }

    @Test fun `date column like 01_12 is not a time column`() {
        val r = ScheduleParser.parse(TestGrid.tokens(monthTable(6, tjHeader) { "%02d.12".format(it + 1) }), today)
        assertEquals(6, r.columns.size)
        assertEquals(LocalDate.of(2026, 12, 3), r.days[2].date)
        assertEquals(t("6:07"), r.days[2].times[Prayer.FAJR])
    }

    @Test fun `full dates in rows`() {
        val r = ScheduleParser.parse(TestGrid.tokens(monthTable(4, tjHeader) { "%02d.01.2027".format(it + 1) }), today)
        assertEquals(1, r.month)
        assertEquals(2027, r.year)
        assertEquals(LocalDate.of(2027, 1, 4), r.days[3].date)
    }

    @Test fun `skewed photo`() {
        val r = ScheduleParser.parse(TestGrid.tokens(monthTable(12, tjHeader), slope = 0.06), today)
        assertEquals(12, r.days.size)
        assertFalse(r.needsColumnConfirmation)
        assertTrue(r.days.all { it.issues.isEmpty() })
        assertEquals(LocalDate.of(2026, 12, 12), r.days[11].date)
    }

    @Test fun `time split into two tokens is merged`() {
        val rows = monthTable(4, tjHeader).map { r -> r.map { c -> if (c.matches(Regex("""\d{1,2}:\d\d"""))) c.replace(":", ": ") else c } }
        val r = ScheduleParser.parse(TestGrid.tokens(rows), today)
        assertEquals(4, r.days.size)
        assertEquals(t("12:15"), r.days[0].times[Prayer.DHUHR])
    }

    @Test fun `single day vertical schedule`() {
        val rows = listOf(
            row("Вақти намоз", "4 декабря 2026"),
            row("Бомдод", "05:12"),
            row("Офтоб баромад", "06:40"),
            row("Пешин", "12:15"),
            row("Дигар", "3:05"),
            row("Шом", "16:55"),
            row("Хуфтон", "18:20"),
        )
        val r = ScheduleParser.parse(TestGrid.tokens(rows, colW = 200), today)
        assertEquals(Layout.PRAYER_ROWS, r.layout)
        assertEquals(1, r.days.size)
        assertEquals(LocalDate.of(2026, 12, 4), r.days[0].date)
        assertEquals(t("15:05"), r.days[0].times[Prayer.ASR])
        assertEquals(t("6:40"), r.days[0].times[Prayer.SUNRISE])
        assertFalse(r.needsColumnConfirmation)
        assertTrue(r.days[0].issues.isEmpty())
    }

    @Test fun `single day horizontal schedule`() {
        val rows = listOf(
            row("04.12.2026"),
            row("Фаджр", "Восход", "Зухр", "Аср", "Магриб", "Иша"),
            row("6:05", "7:35", "12:15", "14:53", "16:55", "18:25"),
        )
        val r = ScheduleParser.parse(TestGrid.tokens(rows), today)
        assertEquals(1, r.days.size)
        assertFalse(r.needsColumnConfirmation)
        assertEquals(t("16:55"), r.days[0].times[Prayer.MAGHRIB])
    }

    @Test fun `weekly table with weekdays only`() {
        val header = row("Рӯз", "Бомдод", "Офтоб", "Пешин", "Дигар", "Шом", "Хуфтон")
        val rows = (0 until 7).map { i -> listOf(weekdaysTj[i]) + dayTimes(i).map(::hm) }
        val r = ScheduleParser.parse(TestGrid.tokens(listOf(header) + rows), today)
        assertEquals(7, r.days.size)
        // сегодня пятница 4 декабря; ближайший понедельник в пределах ±3 дней — 7 декабря
        assertEquals(LocalDate.of(2026, 12, 7), r.days[0].date)
        assertEquals(LocalDate.of(2026, 12, 13), r.days[6].date)
        assertFalse(r.needsMonthYear)
    }

    @Test fun `weekly table transposed - prayers as rows`() {
        val rows = listOf(
            row("", "7", "8", "9"),
            row("Бомдод", "6:05", "6:06", "6:07"),
            row("Пешин", "12:15", "12:15", "12:16"),
            row("Дигар", "14:53", "14:52", "14:52"),
            row("Шом", "16:55", "16:54", "16:54"),
            row("Хуфтон", "18:25", "18:24", "18:24"),
            row("Декабр 2026"),
        )
        val r = ScheduleParser.parse(TestGrid.tokens(rows), today)
        assertEquals(Layout.PRAYER_ROWS, r.layout)
        assertEquals(3, r.days.size)
        assertEquals(LocalDate.of(2026, 12, 8), r.days[1].date)
        assertEquals(t("12:16"), r.days[2].times[Prayer.DHUHR])
    }

    @Test fun `empty input`() {
        val r = ScheduleParser.parse(emptyList(), today)
        assertTrue(r.isEmpty)
        assertEquals(Layout.NONE, r.layout)
    }
}
