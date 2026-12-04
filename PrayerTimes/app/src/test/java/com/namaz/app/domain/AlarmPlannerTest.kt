package com.namaz.app.domain

import com.namaz.app.data.settings.AppSettings
import com.namaz.app.data.settings.PrayerSettings
import com.namaz.parser.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AlarmPlannerTest {
    private val day = DaySchedule(
        LocalDate.of(2026, 12, 4),
        mapOf(
            Prayer.FAJR to LocalTime.of(6, 5), Prayer.SUNRISE to LocalTime.of(7, 35),
            Prayer.DHUHR to LocalTime.of(12, 15), Prayer.ASR to LocalTime.of(14, 53),
            Prayer.MAGHRIB to LocalTime.of(16, 55), Prayer.ISHA to LocalTime.of(18, 25),
        ),
    )

    @Test fun `two alarms per prayer, no sunrise`() {
        val plan = AlarmPlanner.plan(listOf(day), AppSettings(), LocalDateTime.of(2026, 12, 4, 0, 0))
        assertEquals(10, plan.size)
        assertTrue(plan.none { it.prayer == Prayer.SUNRISE })
        assertEquals(LocalDateTime.of(2026, 12, 4, 5, 50), plan.first().triggerAt) // 15 минут до Фаджра
    }

    @Test fun `per prayer settings`() {
        val s = AppSettings(
            defaultLeadMinutes = 20,
            prayers = mapOf(
                Prayer.FAJR to PrayerSettings(enabled = false),
                Prayer.ASR to PrayerSettings(leadMinutes = 30, atTime = false),
                Prayer.ISHA to PrayerSettings(leadMinutes = 0),
            ),
        )
        val plan = AlarmPlanner.plan(listOf(day), s, LocalDateTime.of(2026, 12, 4, 0, 0))
        assertTrue(plan.none { it.prayer == Prayer.FAJR })
        val asr = plan.filter { it.prayer == Prayer.ASR }
        assertEquals(1, asr.size)
        assertEquals(LocalDateTime.of(2026, 12, 4, 14, 23), asr[0].triggerAt)
        assertEquals(listOf(AlarmKind.AT), plan.filter { it.prayer == Prayer.ISHA }.map { it.kind })
        assertEquals(LocalDateTime.of(2026, 12, 4, 11, 55), plan.first { it.prayer == Prayer.DHUHR }.triggerAt)
    }

    @Test fun `past alarms are skipped and ids are unique`() {
        val next = day.copy(date = day.date.plusDays(1))
        val plan = AlarmPlanner.plan(listOf(day, next), AppSettings(), LocalDateTime.of(2026, 12, 4, 15, 0))
        assertEquals(plan.size, plan.map { it.id }.toSet().size)
        assertTrue(plan.all { it.triggerAt.isAfter(LocalDateTime.of(2026, 12, 4, 15, 0)) })
        assertEquals(Prayer.MAGHRIB, plan.first().prayer)
    }
}
