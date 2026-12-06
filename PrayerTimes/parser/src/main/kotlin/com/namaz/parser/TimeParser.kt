package com.namaz.parser

import java.time.LocalTime

/**
 * Разбор времени в форматах 4:35, 04:35, 4.35, 16:35, а также с типичными ошибками OCR
 * (О вместо 0, l вместо 1, S вместо 5 и т.п.).
 */
object TimeParser {

    private val digitFix = mapOf(
        'O' to '0', 'o' to '0', 'О' to '0', 'о' to '0', 'D' to '0', 'Q' to '0', 'U' to '0',
        'l' to '1', 'I' to '1', '|' to '1', 'i' to '1', '!' to '1', 'L' to '1', 'J' to '1',
        'Z' to '2', 'z' to '2',
        'З' to '3', 'з' to '3',
        'A' to '4', 'Ч' to '4', 'ч' to '4',
        'S' to '5', 's' to '5',
        'G' to '6', 'b' to '6', 'Б' to '6', 'б' to '6',
        'T' to '7',
        'B' to '8', 'В' to '8',
        'g' to '9', 'q' to '9',
    )

    private const val SEP = """[:.,;·'’`\-]"""

    /** Время с разделителем. Не путать с датой 01.12.2026: проверяем, что вокруг нет других чисел через точку. */
    private val strict = Regex("""(?<![\d.:,])([01]?\d|2[0-3])\s?$SEP\s?([0-5]\d)(?![\d]|[.:,]\d)""")
    private val fullDate = Regex("""\d{1,2}[./]\d{1,2}[./]\d{2,4}""")
    private val compact = Regex("""^([01]?\d|2[0-3])([0-5]\d)$""")

    /** Если токен «в основном цифры», заменяет похожие буквы цифрами. */
    fun normalizeDigits(raw: String): String = fixDigits(raw.trim())

    /** То же, но без обрезки пробелов: длина и позиции символов сохраняются. */
    private fun fixDigits(s: String): String {
        val digits = s.count { it.isDigit() }
        if (digits < 2) return s
        val letters = s.count { it.isLetter() || it == '!' }
        if (letters > digits) return s
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(if (c.isDigit()) c else digitFix[c] ?: c)
        return sb.toString()
    }

    fun isFullDate(text: String) = fullDate.containsMatchIn(text)

    /** Линии таблицы, которые OCR приклеивает к числам: «5:25|7:05», «|5:25». */
    private val gridBetween = Regex("""(?<=\d)\s*[|\[\]/\\]+\s*(?=\d)""")
    private val gridEdge = Regex("""^[|\[\]/\\]+|[|\[\]/\\]+$""")
    /** Склеенные без пробела значения: «5:257:05». */
    private val glued = Regex("""([01]?\d|2[0-3])\s?[:.,;]\s?([0-5]\d)""")

    private fun cleanGrid(raw: String) = gridEdge.replace(gridBetween.replace(raw.trim(), " "), "")

    /** Все значения времени, найденные в строке, с позицией (индекс начала, индекс конца) в исходной строке. */
    fun findAll(text: String): List<Triple<LocalTime, Int, Int>> {
        // Замена линий на пробел той же длины не сдвигает позиции символов.
        val spaced = text.replace(Regex("""[|\[\]/\\]"""), " ")
        if (isFullDate(normalizeDigits(cleanGrid(text)))) return emptyList()
        val base = fixDigits(spaced)
        val strictFound = strict.findAll(base).map {
            Triple(LocalTime.of(it.groupValues[1].toInt(), it.groupValues[2].toInt()), it.range.first, it.range.last + 1)
        }.toList()
        if (strictFound.isNotEmpty()) return strictFound
        // Несколько значений, склеенных без пробела.
        val seps = base.count { it == ':' || it == '.' }
        if (seps >= 2) {
            return glued.findAll(base).map {
                Triple(LocalTime.of(it.groupValues[1].toInt(), it.groupValues[2].toInt()), it.range.first, it.range.last + 1)
            }.toList()
        }
        return emptyList()
    }

    /** Время с разделителем, например «4:35», «04.35», «16:35». */
    fun parse(text: String): LocalTime? = findAll(text).firstOrNull()?.first

    /**
     * Мягкий разбор: дополнительно «435», «0435», «1642», когда OCR потерял разделитель.
     * Использовать только там, где точно ожидается время (внутри известного столбца).
     */
    fun parseLoose(text: String): LocalTime? {
        parse(text)?.let { return it }
        val s = normalizeDigits(text).filter { it.isDigit() }
        if (s.length !in 3..4) return null
        val m = compact.find(s) ?: return null
        return LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
    }

    fun format(t: LocalTime): String = "%02d:%02d".format(t.hour, t.minute)
}
