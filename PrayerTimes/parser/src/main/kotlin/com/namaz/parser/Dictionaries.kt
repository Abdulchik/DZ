package com.namaz.parser

import java.time.DayOfWeek

/** Названия намазов, месяцев и дней недели на русском, таджикском и английском. */
object Dictionaries {

    val prayers: Map<Prayer, List<String>> = mapOf(
        Prayer.FAJR to listOf("фаджр", "фаджир", "фаджар", "бомдод", "субх", "субх", "утренний", "fajr", "subh", "bomdod"),
        Prayer.SUNRISE to listOf("восход", "тулӯиофтоб", "тулуиофтоб", "тулӯи", "офтоббаромад", "офтобзанӣ", "офтоб", "шурук", "sunrise", "shuruq"),
        Prayer.DHUHR to listOf("зухр", "зухур", "зуҳр", "пешин", "қиём", "киём", "полуденный", "dhuhr", "zuhr", "peshin"),
        Prayer.ASR to listOf("аср", "дигар", "asr", "digar"),
        Prayer.MAGHRIB to listOf("магриб", "магреб", "мағриб", "шом", "maghrib", "shom"),
        Prayer.ISHA to listOf("иша", "ишо", "хуфтон", "хуфтан", "ясту", "ятсы", "isha", "xufton", "khufton", "yastu"),
    )

    val months: Map<Int, List<String>> = mapOf(
        1 to listOf("январь", "января", "январ", "january"),
        2 to listOf("февраль", "февраля", "феврал", "february"),
        3 to listOf("март", "марта", "march"),
        4 to listOf("апрель", "апреля", "апрел", "april"),
        5 to listOf("май", "мая", "may"),
        6 to listOf("июнь", "июня", "июн", "june"),
        7 to listOf("июль", "июля", "июл", "july"),
        8 to listOf("август", "августа", "august"),
        9 to listOf("сентябрь", "сентября", "сентябр", "september"),
        10 to listOf("октябрь", "октября", "октябр", "october"),
        11 to listOf("ноябрь", "ноября", "ноябр", "november"),
        12 to listOf("декабрь", "декабря", "декабр", "december"),
    )

    val weekdays: Map<DayOfWeek, List<String>> = mapOf(
        DayOfWeek.MONDAY to listOf("понедельник", "пн", "душанбе", "monday", "mon"),
        DayOfWeek.TUESDAY to listOf("вторник", "вт", "сешанбе", "tuesday", "tue"),
        DayOfWeek.WEDNESDAY to listOf("среда", "ср", "чоршанбе", "wednesday", "wed"),
        DayOfWeek.THURSDAY to listOf("четверг", "чт", "панҷшанбе", "панчшанбе", "thursday", "thu"),
        DayOfWeek.FRIDAY to listOf("пятница", "пт", "ҷумъа", "жума", "juma", "friday", "fri"),
        DayOfWeek.SATURDAY to listOf("суббота", "сб", "шанбе", "saturday", "sat"),
        DayOfWeek.SUNDAY to listOf("воскресенье", "вс", "якшанбе", "sunday", "sun"),
    )

    /** Служебные слова в заголовках, которые не нужно сопоставлять (например «намози бомдод»). */
    private val stopWords = setOf("намози", "намоз", "намаз", "время", "вақти", "вакти", "сана", "дата", "число", "рӯз", "руз", "день")

    fun isStopWord(word: String) = Fuzzy.normalize(word) in stopWords.map { Fuzzy.normalize(it) }

    fun matchPrayer(text: String): Pair<Prayer, Double>? {
        if (isStopWord(text)) return null
        return Fuzzy.bestMatch(text, prayers, minLen = 3)
    }

    fun matchMonth(text: String): Int? {
        val n = Fuzzy.normalize(text)
        if (n.length < 3) return null
        // Короткие формы («май», «мая», «июн») — только точно; остальные — нечётко.
        for ((m, vs) in months) for (v in vs) {
            val key = if (Fuzzy.isCyrillic(v)) Fuzzy.cyrKey(text) else Fuzzy.latKey(text)
            if (key.length >= 3 && key == Fuzzy.normalize(v)) return m
        }
        if (n.length < 4) return null
        var best: Pair<Int, Double>? = null
        for ((m, vs) in months) for (v in vs) {
            val vn = Fuzzy.normalize(v)
            if (vn.length < 4) continue
            val key = if (Fuzzy.isCyrillic(v)) Fuzzy.cyrKey(text) else Fuzzy.latKey(text)
            val sim = Fuzzy.similarity(key, vn)
            if (sim >= 0.7 && (best == null || sim > best.second)) best = m to sim
        }
        return best?.first
    }

    fun matchWeekday(text: String): DayOfWeek? {
        val n = Fuzzy.normalize(text)
        if (n.length < 2) return null
        var best: Pair<DayOfWeek, Double>? = null
        for ((d, vs) in weekdays) for (v in vs) {
            val vn = Fuzzy.normalize(v)
            val key = if (Fuzzy.isCyrillic(v)) Fuzzy.cyrKey(text) else Fuzzy.latKey(text)
            val sim = if (vn.length <= 3) (if (key == vn) 1.0 else 0.0) else Fuzzy.similarity(key, vn)
            if (sim >= 0.8 && (best == null || sim > best.second)) best = d to sim
        }
        return best?.first
    }
}
