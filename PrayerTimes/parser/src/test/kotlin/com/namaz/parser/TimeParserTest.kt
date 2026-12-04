package com.namaz.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class TimeParserTest {
    private fun t(h: Int, m: Int) = LocalTime.of(h, m)

    @Test fun `standard formats`() {
        assertEquals(t(4, 35), TimeParser.parse("4:35"))
        assertEquals(t(4, 35), TimeParser.parse("04:35"))
        assertEquals(t(4, 35), TimeParser.parse("4.35"))
        assertEquals(t(16, 35), TimeParser.parse("16:35"))
        assertEquals(t(4, 35), TimeParser.parse("4,35"))
        assertEquals(t(4, 35), TimeParser.parse("4 :35"))
        assertEquals(t(23, 5), TimeParser.parse("23-05"))
    }

    @Test fun `ocr letter mistakes`() {
        assertEquals(t(4, 35), TimeParser.parse("O4:3S"))
        assertEquals(t(16, 42), TimeParser.parse("l6:42"))
        assertEquals(t(10, 10), TimeParser.parse("1O:1O"))
        assertEquals(t(18, 20), TimeParser.parse("I8.2O"))
        assertEquals(t(5, 8), TimeParser.parse("05:0B"))
    }

    @Test fun `invalid values`() {
        assertNull(TimeParser.parse("25:10"))
        assertNull(TimeParser.parse("4:75"))
        assertNull(TimeParser.parse("Пешин"))
        assertNull(TimeParser.parse("12"))
        assertNull(TimeParser.parse("01.12.2026"))
        assertNull(TimeParser.parse("1.12.26"))
    }

    @Test fun `loose parsing without separator`() {
        assertEquals(t(4, 35), TimeParser.parseLoose("435"))
        assertEquals(t(4, 35), TimeParser.parseLoose("0435"))
        assertEquals(t(16, 42), TimeParser.parseLoose("1642"))
        assertNull(TimeParser.parseLoose("2575"))
        assertNull(TimeParser.parseLoose("12"))
    }

    @Test fun `several times in one string`() {
        val all = TimeParser.findAll("4:35 5:59 11:50").map { it.first }
        assertEquals(listOf(t(4, 35), t(5, 59), t(11, 50)), all)
    }
}
