package com.namaz.parser

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.max

/**
 * Главная точка входа: из списка распознанных слов с координатами строит расписание.
 *
 * Алгоритм:
 *  1. Делим слова с несколькими временами, оцениваем наклон фото и группируем слова в строки по Y.
 *  2. Определяем раскладку: строки = дни (месячная таблица) или строки = намазы (один день / неделя «боком»).
 *  3. Строим столбцы по координатам X значений времени.
 *  4. Сопоставляем столбцы с намазами по заголовкам (нечётко), остальные — по порядку и типичному времени.
 *  5. Находим даты (число, день недели, месяц, год), собираем дни и проверяем логику.
 */
object ScheduleParser {

    // ---------- Внутренние структуры ----------

    internal enum class Kind { TIME, DATE, INT, YEAR, WORD, OTHER }

    internal data class Item(
        val text: String,
        val box: Box,
        val y: Double, // с поправкой на наклон
        val kind: Kind,
        val time: LocalTime? = null,
    ) {
        val x: Double get() = box.cx
    }

    internal data class Row(val items: List<Item>) {
        val y: Double = items.map { it.y }.average()
        val times: List<Item> get() = items.filter { it.kind == Kind.TIME }
        val words: List<Item> get() = items.filter { it.kind == Kind.WORD }
    }

    private val shortDate = Regex("""^(\d{1,2})[.,/](\d{1,2})$""")
    private val longDate = Regex("""(\d{1,2})[./](\d{1,2})[./](\d{2,4})""")
    private val yearRe = Regex("""(?<!\d)(20[2-9]\d)(?!\d)""")

    // ---------- Публичный API ----------

    private data class Stage(
        val layout: Layout,
        val raw: List<RawDay>,
        val columns: List<DetectedColumn>,
        val headerBottom: Int? = null,
    )

    fun parse(tokens: List<OcrToken>, today: LocalDate = LocalDate.now()): ParseResult {
        val rows = buildRows(tokens)
        val allItems = rows.flatMap { it.items }

        val prayerRows = rows.filter { r -> r.times.isNotEmpty() && r.words.any { Dictionaries.matchPrayer(it.text) != null } }
        val timeRows = rows.filter { it.times.size >= 3 }
        val prayerRowTimes = prayerRows.sumOf { it.times.size }
        val dayRowTimes = timeRows.filter { it !in prayerRows }.sumOf { it.times.size }

        val (layout, raw0, columns, headerBottom) = when {
            prayerRows.size >= 3 && prayerRowTimes >= dayRowTimes -> parsePrayerRows(rows, prayerRows)
            timeRows.isNotEmpty() -> parseDayRows(rows)
            else -> Stage(Layout.NONE, emptyList(), emptyList())
        }

        // Месяц и год: из дат в строках, затем из заголовка.
        // Названия месяцев на странице («Ноябр - Декабр» — оба), по порядку появления.
        val pageMonths = allItems.filter { it.kind == Kind.WORD || it.kind == Kind.OTHER }
            .flatMap { it.text.split(Regex("""[^\p{L}]+""")) }
            .mapNotNull { Dictionaries.matchMonth(it) }
        var month = raw0.mapNotNull { it.dateInfo.month }.mostFrequent() ?: pageMonths.earliestCyclic()
        var year = raw0.mapNotNull { it.dateInfo.year }.mostFrequent()
            ?: allItems.filter { it.kind != Kind.TIME && it.kind != Kind.INT }
                .mapNotNull { yearRe.find(it.text)?.groupValues?.get(1)?.toInt() }.mostFrequent()

        // Самая надёжная подсказка — дни недели: подбираем столбец чисел, месяц и год,
        // при которых числа совпадают с днями недели (и учитываем переход 30 → 1).
        var raw = raw0
        DateInference.infer(raw, pageMonths.toSet(), year, today)?.let { inf ->
            raw = raw.map { rd -> rd.copy(dateInfo = rd.dateInfo.copy(dayOfMonth = rd.dateInfo.dayColumns.getOrNull(inf.column) ?: rd.dateInfo.dayOfMonth)) }
            if (raw.none { it.dateInfo.month != null }) {
                month = inf.month
                year = inf.year
            }
        }

        val hasDayNumbers = raw.any { it.dateInfo.dayOfMonth != null }
        val needsMonthYear = hasDayNumbers && (month == null || year == null)
        val needsConfirmation = columns.isNotEmpty() && Prayer.notifiableList.any { p ->
            columns.none { it.prayer == p && it.byName }
        }

        val warnings = buildList {
            if (layout == Layout.NONE) add("Не удалось найти время намазов на фото")
            if (raw.isNotEmpty() && !hasDayNumbers && raw.none { it.dateInfo.weekday != null }) {
                add("Дата не найдена — проверьте дату вручную")
            }
        }
        val base = ParseResult(
            layout = layout, rawDays = raw, columns = columns, month = month, year = year,
            days = emptyList(), needsColumnConfirmation = needsConfirmation,
            needsMonthYear = needsMonthYear, warnings = warnings,
            headerBottom = headerBottom,
        )
        return reassemble(base, today = today)
    }

    /**
     * Пересобирает дни после того, как пользователь подтвердил столбцы и/или указал месяц и год.
     * [mapping] — индекс столбца → намаз (null — столбец пропустить).
     */
    fun reassemble(
        result: ParseResult,
        mapping: Map<Int, Prayer?>? = null,
        month: Int? = result.month,
        year: Int? = result.year,
        today: LocalDate = LocalDate.now(),
    ): ParseResult {
        val columns = if (mapping == null) result.columns else result.columns.map { c ->
            if (mapping.containsKey(c.index)) c.copy(prayer = mapping[c.index], byName = true) else c
        }
        val dates = resolveDates(result.rawDays, month, year, today)
        val days = result.rawDays.mapIndexed { i, rd ->
            val times = LinkedHashMap<Prayer, LocalTime>()
            for (c in columns) {
                val p = c.prayer ?: continue
                val t = rd.values[c.index] ?: continue
                times[p] = fix12h(p, t)
            }
            ParsedDay(dates[i], rd.dateInfo, times)
        }
        val hasSunrise = columns.any { it.prayer == Prayer.SUNRISE }
        return result.copy(
            columns = columns,
            month = month,
            year = year,
            days = Validator.validate(days, hasSunrise),
            needsColumnConfirmation = if (mapping != null) false else result.needsColumnConfirmation,
            needsMonthYear = if (month != null && year != null) false else result.needsMonthYear,
        )
    }

    // ---------- Шаг 1: строки ----------

    internal fun buildRows(tokens: List<OcrToken>): List<Row> {
        val pieces = tokens.filter { it.text.isNotBlank() && it.box.width > 0 && it.box.height > 0 }
            .flatMap { splitMultiTime(it) }
        if (pieces.isEmpty()) return emptyList()

        val slope = estimateSlope(pieces)
        val medianH = pieces.map { it.box.height }.median().coerceAtLeast(1.0)
        val sorted = pieces.map { it to (it.box.cy - slope * it.box.cx) }.sortedBy { it.second }

        val groups = ArrayList<MutableList<Pair<OcrToken, Double>>>()
        for (p in sorted) {
            val last = groups.lastOrNull()
            val tol = max(medianH * 0.55, p.first.box.height * 0.45)
            if (last != null && abs(last.map { it.second }.average() - p.second) < tol) last += p
            else groups += mutableListOf(p)
        }
        return groups.map { g ->
            val merged = mergeSplitTimes(g.sortedBy { it.first.box.left })
            Row(merged.map { (t, y) -> classify(t, y) })
        }
    }

    /**
     * «4:35 5:59», «Чоршанбе5:25», «5:25|7:05» в одном токене → отдельные токены
     * с пропорционально разделённой рамкой.
     */
    private fun splitMultiTime(t: OcrToken): List<OcrToken> {
        val found = TimeParser.findAll(t.text)
        if (found.isEmpty()) return listOf(t)
        val text = t.text
        val ranges = ArrayList<Pair<Int, Int>>()
        var pos = 0
        for ((_, st, en) in found) {
            if (st > pos) ranges += pos to st
            ranges += st to en
            pos = en
        }
        if (pos < text.length) ranges += pos to text.length
        val meaningful = ranges.filter { (a, b) -> text.substring(a, b).count { it.isLetterOrDigit() } >= 1 }
        if (meaningful.size <= 1) return listOf(t)
        val len = text.length.coerceAtLeast(1)
        return meaningful.map { (a, b) ->
            val l = t.box.left + t.box.width * a / len
            val r = (t.box.left + t.box.width * b / len).coerceAtLeast(l + 1)
            t.copy(text = text.substring(a, b).trim(), box = Box(l, t.box.top, r, t.box.bottom))
        }
    }

    /** Наклон строк (dy/dx) по парам соседних слов: фото редко бывает идеально ровным. */
    private fun estimateSlope(tokens: List<OcrToken>): Double {
        val slopes = ArrayList<Double>()
        for (a in tokens) {
            val b = tokens.filter { it !== a && it.box.left >= a.box.right - a.box.height }
                .filter { abs(it.box.cy - a.box.cy) < max(a.box.height, it.box.height) * 0.8 }
                .minByOrNull { it.box.left - a.box.right } ?: continue
            val dx = b.box.cx - a.box.cx
            if (dx > a.box.height) slopes += (b.box.cy - a.box.cy) / dx
        }
        if (slopes.size < 5) return 0.0
        return slopes.median().coerceIn(-0.2, 0.2)
    }

    /** OCR иногда разрывает «4:35» на «4:» и «35» или «4» «:» «35». */
    private fun mergeSplitTimes(row: List<Pair<OcrToken, Double>>): List<Pair<OcrToken, Double>> {
        val out = row.toMutableList()
        var i = 0
        while (i < out.size - 1) {
            val (a, ya) = out[i]
            val (b, yb) = out[i + 1]
            val gap = b.box.left - a.box.right
            val h = max(a.box.height, b.box.height)
            val joined = a.text + b.text
            val canJoin = gap < h * 0.8 && TimeParser.parse(a.text) == null && TimeParser.parse(b.text) == null &&
                TimeParser.parse(joined) != null && TimeParser.findAll(joined).size == 1
            if (canJoin) {
                out[i] = OcrToken(joined, a.box.union(b.box), a.source, minOf(a.confidence, b.confidence)) to (ya + yb) / 2
                out.removeAt(i + 1)
            } else {
                i++
            }
        }
        return out
    }

    private fun classify(t: OcrToken, y: Double): Item {
        val norm = TimeParser.normalizeDigits(t.text)
        val digits = norm.filter { it.isDigit() }
        val letters = t.text.count { it.isLetter() }
        return when {
            longDate.containsMatchIn(norm) -> Item(t.text, t.box, y, Kind.DATE)
            letters > digits.length -> Item(t.text, t.box, y, Kind.WORD)
            TimeParser.parse(t.text) != null -> Item(t.text, t.box, y, Kind.TIME, TimeParser.parse(t.text))
            yearRe.matches(digits) && digits.length == norm.trim().length -> Item(t.text, t.box, y, Kind.YEAR)
            digits.length in 1..2 && digits.toInt() in 1..31 && norm.trim().trimEnd('.', ',').all { it.isDigit() } ->
                Item(digits, t.box, y, Kind.INT)
            else -> Item(t.text, t.box, y, Kind.OTHER)
        }
    }

    // ---------- Шаг 2–3: столбцы ----------

    /**
     * Центры столбцов по X. Берём самое частое число значений в строке (k) и усредняем
     * позицию i-го значения по таким строкам — это устойчиво к перспективе.
     */
    private fun columnCenters(rows: List<List<Item>>): List<Double> {
        val k = rows.map { it.size }.filter { it > 0 }.mostFrequent() ?: return emptyList()
        val base = rows.filter { it.size == k }
        return (0 until k).map { i -> base.map { it.sortedBy { c -> c.x }[i].x }.average() }
    }

    /** Распределяет значения строки по столбцам (ближайший центр, без повторов). */
    private fun assign(items: List<Item>, centers: List<Double>): Map<Int, Item> {
        if (items.size == centers.size) return items.sortedBy { it.x }.withIndex().associate { it.index to it.value }
        val spacing = spacing(centers)
        val pairs = items.flatMap { it2 -> centers.indices.map { c -> Triple(c, it2, abs(it2.x - centers[c])) } }
            .filter { it.third < spacing * 0.6 }
            .sortedBy { it.third }
        val res = HashMap<Int, Item>()
        val used = HashSet<Item>()
        for ((c, item, _) in pairs) if (c !in res && item !in used) { res[c] = item; used += item }
        return res
    }

    private fun spacing(centers: List<Double>): Double =
        if (centers.size < 2) Double.MAX_VALUE / 4 else centers.zipWithNext { a, b -> b - a }.median()

    // ---------- Раскладка: строки = дни ----------

    private fun parseDayRows(rows: List<Row>): Stage {
        val candidate = rows.filter { r ->
            r.times.size >= 3 || (r.times.size == 2 && r.items.any { it.kind == Kind.INT || it.kind == Kind.DATE })
        }
        var centers = columnCenters(candidate.filter { it.times.size >= 3 }.map { it.times })
        val assigned = candidate.map { assign(it.times, centers) }.toMutableList()

        // Столбец вида «01.12, 02.12, 03.12…» похож на время, но это дата — убираем.
        val dateCols = centers.indices.filter { c ->
            val vals = assigned.mapNotNull { it[c] }.mapNotNull { shortDate.find(TimeParser.normalizeDigits(it.text).trim()) }
            vals.size >= 3 && vals.size >= assigned.size * 0.6 &&
                vals.map { it.groupValues[2] }.distinct().size == 1 && vals.first().groupValues[2].toInt() in 1..12
        }.toSet()

        val keep = centers.indices.filter { it !in dateCols }
        val colIndex = keep.withIndex().associate { it.value to it.index } // старый → новый индекс
        centers = keep.map { centers[it] }

        val firstColLeft = assigned.mapNotNull { a -> keep.firstOrNull()?.let { a[it]?.box?.left } }.minOrNull()?.toDouble()
            ?: Double.MAX_VALUE

        // Заголовки — строки выше первой строки данных.
        val firstY = candidate.firstOrNull()?.y ?: 0.0
        val headerRows = rows.filter { it.y < firstY && it !in candidate }

        // Столбцы чисел в области даты: бывает два (хиджри и григорианский) — запоминаем все.
        val dateAreas = candidate.mapIndexed { ri, row ->
            val used = assigned[ri].values.toSet()
            row.items.filter { it !in used && it.x < firstColLeft }
        }
        val intRows = dateAreas.map { area -> area.filter { it.kind == Kind.INT } }
        val intCenters = columnCenters(intRows)
        // Столбец, над которым написано название месяца («Ноябр – Декабр»), — григорианский.
        val monthCol = headerRows.flatMap { it.items }
            .filter { it.text.split(Regex("""[^\p{L}]+""")).any { w -> Dictionaries.matchMonth(w) != null } }
            .mapNotNull { m -> intCenters.indices.minByOrNull { abs(intCenters[it] - m.x) }?.takeIf { abs(intCenters[it] - m.x) < spacing(intCenters).coerceAtMost(m.box.width * 2.0 + 50) } }
            .mostFrequent()

        val raw = candidate.mapIndexed { ri, row ->
            val a = assigned[ri]
            val values = a.filterKeys { it in colIndex }.map { (c, item) -> colIndex.getValue(c) to item.time!! }.toMap()
            val used = a.values.toSet()
            // Область даты — всё, что левее первого столбца времени, + сам «столбец-дата».
            val dateArea = dateAreas[ri] + dateCols.mapNotNull { a[it] }.map { it.copy(kind = Kind.DATE) }
            val rightArea = row.items.filter { it !in used && it.x >= firstColLeft && it.kind == Kind.WORD }
            val dayCols = if (intCenters.size >= 2) {
                val byCol = assign(intRows[ri], intCenters)
                intCenters.indices.map { byCol[it]?.text?.toIntOrNull() }
            } else emptyList()
            var info = dateInfoOf(dateArea, rightArea).copy(dayColumns = dayCols)
            if (monthCol != null && dayCols.getOrNull(monthCol) != null) info = info.copy(dayOfMonth = dayCols[monthCol])
            RawDay(info, values)
        }
        val headerBottom = candidate.flatMap { it.items }.minOfOrNull { it.box.top }
        val named = matchHeaders(headerRows, centers)

        val avg = centers.indices.map { c -> raw.mapNotNull { it.values[c] }.averageMinutes() }
        val guess = Guesser.guess(avg, named.mapValues { it.value.first })
        val columns = centers.indices.map { c ->
            val n = named[c]
            DetectedColumn(
                index = c,
                prayer = guess[c],
                byName = n != null && n.first == guess[c],
                label = n?.second,
                samples = raw.mapNotNull { it.values[c] }.take(3),
            )
        }
        return Stage(Layout.DAY_ROWS, raw, columns, headerBottom)
    }

    /** Ищет названия намазов в строках заголовка и привязывает к ближайшему столбцу. */
    private fun matchHeaders(headerRows: List<Row>, centers: List<Double>): Map<Int, Pair<Prayer, String>> {
        if (centers.isEmpty()) return emptyMap()
        val sp = spacing(centers)
        val maxDist = if (centers.size < 2) Double.MAX_VALUE else sp * 0.6
        data class Hit(val col: Int, val prayer: Prayer, val score: Double, val label: String)

        val hits = ArrayList<Hit>()
        for (row in headerRows) {
            val words = row.items.filter { it.kind == Kind.WORD || it.kind == Kind.OTHER }.sortedBy { it.x }
            // Пара слов («Офтоб баромад», «Намози шом») — с центром по всей паре:
            // заголовок обычно отцентрирован над столбцом. Служебные слова отбрасываем.
            // Слово после служебного («Намози бомдод») берём только в паре.
            val afterStop = words.zipWithNext().filter { Dictionaries.isStopWord(it.first.text) }.map { it.second }.toSet()
            val candidates = words.filter { it !in afterStop }.map { it.text to it.x } +
                words.zipWithNext { a, b ->
                    listOf(a, b).filterNot { Dictionaries.isStopWord(it.text) }.joinToString("") { it.text } to
                        (a.box.left + b.box.right) / 2.0
                }.filter { it.first.isNotEmpty() }
            for ((text, x) in candidates) {
                val (p, score) = Dictionaries.matchPrayer(text) ?: continue
                val c = centers.indices.minBy { abs(centers[it] - x) }
                if (abs(centers[c] - x) <= maxDist) hits += Hit(c, p, score, text)
            }
        }
        val res = HashMap<Int, Pair<Prayer, String>>()
        val usedPrayers = HashSet<Prayer>()
        for (h in hits.sortedByDescending { it.score }) {
            if (h.col in res || h.prayer in usedPrayers) continue
            res[h.col] = h.prayer to h.label
            usedPrayers += h.prayer
        }
        return res
    }

    // ---------- Раскладка: строки = намазы ----------

    private fun parsePrayerRows(rows: List<Row>, prayerRows: List<Row>): Stage {
        val k = prayerRows.map { it.times.size }.mostFrequent() ?: 1
        // Строки со временем без распознанного названия тоже берём — пусть пользователь подтвердит.
        val dataRows = rows.filter { it in prayerRows || (it.times.size == k && it.times.size >= 1 && rows.indexOf(it) in rows.indexOf(prayerRows.first())..rows.indexOf(prayerRows.last())) }
        val centers = columnCenters(dataRows.map { it.times })
        val assigned = dataRows.map { assign(it.times, centers) }

        val named = HashMap<Int, Pair<Prayer, String>>()
        val bestScore = HashMap<Prayer, Double>()
        dataRows.forEachIndexed { ri, r ->
            val words = r.words.sortedBy { it.x }
            val cands = words.map { it.text } + words.zipWithNext { a, b -> a.text + b.text }
            val m = cands.mapNotNull { t -> Dictionaries.matchPrayer(t)?.let { Triple(it.first, it.second, t) } }
                .maxByOrNull { it.second } ?: return@forEachIndexed
            val prev = bestScore[m.first]
            if (prev == null || m.second > prev) {
                named.entries.removeIf { it.value.first == m.first }
                named[ri] = m.first to m.third
                bestScore[m.first] = m.second
            }
        }
        val avg = dataRows.indices.map { ri -> assigned[ri].values.mapNotNull { it.time }.averageMinutes() }
        val guess = Guesser.guess(avg, named.mapValues { it.value.first })
        val columns = dataRows.indices.map { ri ->
            DetectedColumn(ri, guess[ri], named[ri]?.first == guess[ri] && named[ri] != null, named[ri]?.second,
                assigned[ri].toSortedMap().values.mapNotNull { it.time }.take(3))
        }

        // Даты для каждого столбца-дня — из прочих строк (над таблицей), по координате X.
        val others = rows.filter { it !in dataRows }
        val sp = spacing(centers)
        val pageInfo = pageDateInfo(rows)
        val raw = centers.indices.map { c ->
            val values = dataRows.indices.mapNotNull { ri -> assigned[ri][c]?.time?.let { ri to it } }.toMap()
            val info = if (centers.size == 1) pageInfo else {
                val near = others.flatMap { it.items }.filter { abs(it.x - centers[c]) < sp * 0.5 }
                dateInfoOf(near, emptyList())
            }
            RawDay(info, values)
        }
        return Stage(Layout.PRAYER_ROWS, raw, columns)
    }

    // ---------- Даты ----------

    private fun dateInfoOf(area: List<Item>, extraWords: List<Item>): DateInfo {
        var day: Int? = null
        var month: Int? = null
        var year: Int? = null
        var weekday: DayOfWeek? = null
        for (it in area.sortedBy { it.x }) {
            val norm = TimeParser.normalizeDigits(it.text).trim()
            when (it.kind) {
                Kind.DATE -> {
                    longDate.find(norm)?.let { m ->
                        day = day ?: m.groupValues[1].toInt()
                        month = month ?: m.groupValues[2].toInt()
                        year = year ?: m.groupValues[3].toInt().let { y -> if (y < 100) 2000 + y else y }
                    } ?: shortDate.find(norm)?.let { m ->
                        day = day ?: m.groupValues[1].toInt()
                        month = month ?: m.groupValues[2].toInt()
                    }
                }
                Kind.INT -> if (day == null) day = it.text.toInt()
                Kind.WORD -> {
                    weekday = weekday ?: Dictionaries.matchWeekday(it.text)
                    month = month ?: Dictionaries.matchMonth(it.text)
                    // «1-декабря», «5дек.»
                    if (day == null) Regex("""^(\d{1,2})\D""").find(norm)?.let { m -> day = m.groupValues[1].toInt().takeIf { d -> d in 1..31 } }
                }
                Kind.YEAR -> year = year ?: it.text.filter { c -> c.isDigit() }.toInt()
                else -> {}
            }
        }
        if (weekday == null) weekday = extraWords.firstNotNullOfOrNull { Dictionaries.matchWeekday(it.text) }
        if (month != null && month !in 1..12) month = null
        if (day != null && day !in 1..31) day = null
        return DateInfo(day, month, year, weekday)
    }

    /** Дата для расписания на один день: «04.12.2026» или «4 декабря 2026» где-либо на фото. */
    private fun pageDateInfo(rows: List<Row>): DateInfo {
        val items = rows.flatMap { it.items }
        items.firstOrNull { it.kind == Kind.DATE }?.let { return dateInfoOf(listOf(it), items.filter { w -> w.kind == Kind.WORD }) }
        for (row in rows) {
            val s = row.items.sortedBy { it.x }
            for (i in s.indices) {
                val m = Dictionaries.matchMonth(s[i].text) ?: continue
                val d = s.getOrNull(i - 1)?.takeIf { it.kind == Kind.INT }?.text?.toInt()
                val y = s.getOrNull(i + 1)?.takeIf { it.kind == Kind.YEAR }?.text?.filter { it.isDigit() }?.toInt()
                if (d != null) return DateInfo(d, m, y, items.firstNotNullOfOrNull { Dictionaries.matchWeekday(it.text) })
            }
        }
        return DateInfo(weekday = items.filter { it.kind == Kind.WORD }.firstNotNullOfOrNull { Dictionaries.matchWeekday(it.text) })
    }

    internal fun resolveDates(raw: List<RawDay>, month: Int?, year: Int?, today: LocalDate): List<LocalDate?> {
        if (raw.isEmpty()) return emptyList()
        if (raw.any { it.dateInfo.dayOfMonth != null }) {
            var curMonth = month ?: raw.firstNotNullOfOrNull { it.dateInfo.month } ?: today.monthValue
            var curYear = year ?: guessYear(curMonth, today)
            var prevDay: Int? = null
            return raw.map { rd ->
                val d = rd.dateInfo.dayOfMonth ?: run {
                    prevDay = prevDay?.plus(1)
                    return@map prevDay?.let { safeDate(curYear, curMonth, it) }
                }
                if (rd.dateInfo.month != null) {
                    curMonth = rd.dateInfo.month
                    rd.dateInfo.year?.let { curYear = it }
                } else if (prevDay != null && d < prevDay!! - 10) {
                    // Переход на следующий месяц внутри таблицы: …30, 31, 1, 2…
                    curMonth++
                    if (curMonth > 12) { curMonth = 1; curYear++ }
                }
                prevDay = d
                safeDate(curYear, curMonth, d)
            }
        }
        val firstWd = raw.firstNotNullOfOrNull { it.dateInfo.weekday }
        if (firstWd != null) {
            val firstIdx = raw.indexOfFirst { it.dateInfo.weekday != null }
            val anchor = (-3..3).map { today.plusDays(it.toLong()) }.first { it.dayOfWeek == firstWd }
            return raw.indices.map { anchor.plusDays((it - firstIdx).toLong()) }
        }
        return raw.indices.map { today.plusDays(it.toLong()) }
    }

    private fun guessYear(month: Int, today: LocalDate): Int = when {
        month < today.monthValue - 6 -> today.year + 1
        month > today.monthValue + 6 -> today.year - 1
        else -> today.year
    }

    private fun safeDate(y: Int, m: Int, d: Int): LocalDate? = runCatching { LocalDate.of(y, m, d) }.getOrNull()

    /** 3:42 у Асра — это 15:42. */
    internal fun fix12h(p: Prayer, t: LocalTime): LocalTime = when (p) {
        Prayer.DHUHR -> if (t.hour in 1..3) t.plusHours(12) else t
        Prayer.ASR, Prayer.MAGHRIB -> if (t.hour in 1..11) t.plusHours(12) else t
        Prayer.ISHA -> if (t.hour in 4..11) t.plusHours(12) else t
        else -> t
    }

    // ---------- Утилиты ----------

    /** Из нескольких месяцев на странице — более ранний (для «Декабр – Январ» это декабрь). */
    private fun List<Int>.earliestCyclic(): Int? {
        val set = toSortedSet()
        if (set.isEmpty()) return null
        if (set.size == 1) return set.first()
        return if (set.first() == 1 && set.last() == 12) 12 else set.first()
    }

    private fun <T> List<T>.mostFrequent(): T? = groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private fun List<Number>.median(): Double {
        if (isEmpty()) return 0.0
        val s = map { it.toDouble() }.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    private fun List<LocalTime>.averageMinutes(): Double? =
        if (isEmpty()) null else map { it.hour * 60 + it.minute }.average()
}
