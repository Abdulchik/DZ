package com.namaz.app.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/** Русские названия дат без зависимости от локали устройства. */
object RuFormat {
    val monthsNominative = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )
    private val monthsGenitive = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )
    private val monthsShort = listOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")
    private val weekdays = listOf("понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье")
    private val weekdaysShort = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")

    fun weekday(d: DayOfWeek) = weekdays[d.value - 1]
    fun weekdayShort(d: DayOfWeek) = weekdaysShort[d.value - 1]

    /** «пятница, 4 декабря 2026» */
    fun fullDate(d: LocalDate) = "${weekday(d.dayOfWeek)}, ${d.dayOfMonth} ${monthsGenitive[d.monthValue - 1]} ${d.year}"

    /** «4 декабря» */
    fun dayMonth(d: LocalDate) = "${d.dayOfMonth} ${monthsGenitive[d.monthValue - 1]}"

    /** «4 дек» */
    fun shortDate(d: LocalDate) = "${d.dayOfMonth} ${monthsShort[d.monthValue - 1]}"

    fun time(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

    /** «1 ч 05 мин» / «12 мин 30 с» */
    fun countdown(d: Duration): String {
        val s = d.seconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return when {
            h > 0 -> "%d ч %02d мин".format(h, m)
            m > 0 -> "%d мин %02d с".format(m, sec)
            else -> "$sec с"
        }
    }

    /** «5 минут», «21 минуту», «15 минут» */
    fun minutes(n: Int): String {
        val word = when {
            n % 100 in 11..14 -> "минут"
            n % 10 == 1 -> "минуту"
            n % 10 in 2..4 -> "минуты"
            else -> "минут"
        }
        return "$n $word"
    }

    fun days(n: Int): String {
        val word = when {
            n % 100 in 11..14 -> "дней"
            n % 10 == 1 -> "день"
            n % 10 in 2..4 -> "дня"
            else -> "дней"
        }
        return "$n $word"
    }
}
