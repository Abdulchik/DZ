package com.namaz.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ValidatorAndMergerTest {
    private fun t(s: String) = LocalTime.parse(if (s.length == 4) "0$s" else s)

    @Test fun `correct day has no out of order cells`() {
        val m = mapOf(Prayer.FAJR to t("5:00"), Prayer.DHUHR to t("12:10"), Prayer.ASR to t("15:30"), Prayer.MAGHRIB to t("17:00"), Prayer.ISHA to t("18:30"))
        assertTrue(Validator.outOfOrder(m).isEmpty())
    }

    @Test fun `single wrong cell is flagged`() {
        val m = mapOf(Prayer.FAJR to t("5:00"), Prayer.DHUHR to t("12:10"), Prayer.ASR to t("15:30"), Prayer.MAGHRIB to t("07:00"), Prayer.ISHA to t("18:30"))
        assertEquals(setOf(Prayer.MAGHRIB), Validator.outOfOrder(m))
    }

    @Test fun `ambiguous pair - both flagged`() {
        val m = mapOf(Prayer.FAJR to t("5:00"), Prayer.DHUHR to t("12:10"), Prayer.ASR to t("11:40"), Prayer.MAGHRIB to t("17:00"))
        assertEquals(setOf(Prayer.DHUHR, Prayer.ASR), Validator.outOfOrder(m))
    }

    @Test fun `merger keeps digits from ml kit and words from tesseract`() {
        val latin = listOf(
            OcrToken("6oMAOA", Box(0, 0, 60, 20)),          // так ML Kit «видит» слово Бомдод
            OcrToken("05:12", Box(100, 0, 150, 20)),
            OcrToken("Isha", Box(300, 0, 340, 20)),          // английское слово — Tesseract не нашёл
        )
        val cyr = listOf(
            OcrToken("Бомдод", Box(0, 0, 62, 21), OcrSource.CYRILLIC),
            OcrToken("05:I2", Box(101, 0, 149, 20), OcrSource.CYRILLIC), // хуже ML Kit — отбрасываем
            OcrToken("12:15", Box(200, 0, 250, 20), OcrSource.CYRILLIC), // ML Kit пропустил — берём
        )
        val merged = TokenMerger.merge(latin, cyr).map { it.text }.toSet()
        assertEquals(setOf("Бомдод", "05:12", "Isha", "12:15"), merged)
    }

    @Test fun `guesser respects named columns`() {
        // 7 столбцов: лишний «Имсок» перед Фаджром без названия
        val avg = listOf(350.0, 365.0, 455.0, 735.0, 893.0, 1015.0, 1105.0)
        val g = Guesser.guess(avg, mapOf(1 to Prayer.FAJR, 3 to Prayer.DHUHR))
        assertEquals(null, g[0])
        assertEquals(Prayer.FAJR, g[1])
        assertEquals(Prayer.SUNRISE, g[2])
        assertEquals(Prayer.ISHA, g[6])
    }
}
