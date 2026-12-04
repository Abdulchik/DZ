package com.namaz.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek

class DictionariesTest {

    private fun p(s: String) = Dictionaries.matchPrayer(s)?.first

    @Test fun levenshtein() {
        assertEquals(0, Fuzzy.levenshtein("аср", "аср"))
        assertEquals(1, Fuzzy.levenshtein("пешин", "пешим"))
        assertEquals(3, Fuzzy.levenshtein("kitten", "sitting"))
    }

    @Test fun `russian names`() {
        assertEquals(Prayer.FAJR, p("Фаджр"))
        assertEquals(Prayer.SUNRISE, p("Восход"))
        assertEquals(Prayer.DHUHR, p("Зухр"))
        assertEquals(Prayer.ASR, p("Аср"))
        assertEquals(Prayer.MAGHRIB, p("Магриб"))
        assertEquals(Prayer.ISHA, p("Иша"))
        assertEquals(Prayer.ISHA, p("Ясту"))
        assertEquals(Prayer.FAJR, p("Субх"))
    }

    @Test fun `tajik names`() {
        assertEquals(Prayer.FAJR, p("Бомдод"))
        assertEquals(Prayer.SUNRISE, p("Офтоббаромад"))
        assertEquals(Prayer.DHUHR, p("Пешин"))
        assertEquals(Prayer.ASR, p("Дигар"))
        assertEquals(Prayer.MAGHRIB, p("Шом"))
        assertEquals(Prayer.ISHA, p("Хуфтон"))
        assertEquals(Prayer.DHUHR, p("Зуҳр"))
        assertEquals(Prayer.MAGHRIB, p("Мағриб"))
    }

    @Test fun `ocr mistakes and mixed alphabets`() {
        assertEquals(Prayer.DHUHR, p("Пешим"))
        assertEquals(Prayer.FAJR, p("Бомдoд"))  // латинская o
        assertEquals(Prayer.ASR, p("Acp"))       // целиком латиница
        assertEquals(Prayer.ASR, p("ДИГАP"))
        assertEquals(Prayer.ISHA, p("Хуфтои"))
        assertEquals(Prayer.MAGHRIB, p("Магрнб"))
        assertEquals(Prayer.FAJR, p("Фаджp"))
        assertEquals(Prayer.SUNRISE, p("Вoсxод"))
        assertEquals(Prayer.ISHA, p("Isha"))
        assertEquals(Prayer.DHUHR, p("Dhuhr"))
    }

    @Test fun `non prayer words`() {
        assertNull(p("Душанбе"))
        assertNull(p("Число"))
        assertNull(p("Декабрь"))
        assertNull(p("Намози"))
        assertNull(p("2026"))
    }

    @Test fun months() {
        assertEquals(12, Dictionaries.matchMonth("Декабрь"))
        assertEquals(12, Dictionaries.matchMonth("ДЕКАБР"))
        assertEquals(12, Dictionaries.matchMonth("декабря"))
        assertEquals(12, Dictionaries.matchMonth("Дскабрь"))
        assertEquals(5, Dictionaries.matchMonth("мая"))
        assertEquals(11, Dictionaries.matchMonth("Ноябр"))
        assertEquals(3, Dictionaries.matchMonth("March"))
        assertNull(Dictionaries.matchMonth("Пешин"))
        assertNull(Dictionaries.matchMonth("мах"))
    }

    @Test fun weekdays() {
        assertEquals(DayOfWeek.SATURDAY, Dictionaries.matchWeekday("Шанбе"))
        assertEquals(DayOfWeek.SUNDAY, Dictionaries.matchWeekday("Якшанбе"))
        assertEquals(DayOfWeek.MONDAY, Dictionaries.matchWeekday("Душанбе"))
        assertEquals(DayOfWeek.MONDAY, Dictionaries.matchWeekday("Пн"))
        assertEquals(DayOfWeek.FRIDAY, Dictionaries.matchWeekday("Ҷумъа"))
        assertEquals(DayOfWeek.THURSDAY, Dictionaries.matchWeekday("Панҷшанбе"))
        assertEquals(DayOfWeek.WEDNESDAY, Dictionaries.matchWeekday("среда"))
        assertNull(Dictionaries.matchWeekday("Аср"))
    }
}
