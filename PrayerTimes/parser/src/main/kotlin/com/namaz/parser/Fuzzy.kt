package com.namaz.parser

/** Нечёткое сравнение слов с учётом типичных ошибок OCR. */
object Fuzzy {

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /** 1.0 — совпадение, 0.0 — ничего общего. */
    fun similarity(a: String, b: String): Double {
        val max = maxOf(a.length, b.length)
        if (max == 0) return 1.0
        return 1.0 - levenshtein(a, b).toDouble() / max
    }

    private val tajikFold = mapOf(
        'ҳ' to 'х', 'ҷ' to 'ч', 'ӣ' to 'и', 'ӯ' to 'у', 'қ' to 'к', 'ғ' to 'г', 'ё' to 'е', 'й' to 'й',
    )

    /** Латинские буквы, похожие на кириллические (Tesseract/ML Kit часто их путают). */
    private val latinToCyr = mapOf(
        'a' to 'а', 'b' to 'в', 'c' to 'с', 'e' to 'е', 'h' to 'н', 'k' to 'к', 'm' to 'м',
        'o' to 'о', 'p' to 'р', 't' to 'т', 'x' to 'х', 'y' to 'у', 'u' to 'и', 'n' to 'п',
        '3' to 'з', '0' to 'о', '6' to 'б', '4' to 'ч',
    )

    /** Нижний регистр, только буквы, таджикские буквы сведены к русским. */
    fun normalize(s: String): String = buildString {
        for (ch in s.lowercase()) {
            val c = tajikFold[ch] ?: ch
            if (c.isLetter()) append(c)
        }
    }

    /** Ключ для сравнения с кириллическим словарём: латинские двойники заменены кириллицей. */
    fun cyrKey(s: String): String = buildString {
        for (ch in s.lowercase()) {
            val c = tajikFold[ch] ?: latinToCyr[ch] ?: ch
            if (c.isLetter()) append(c)
        }
    }

    /** Ключ для сравнения с латинским словарём. */
    fun latKey(s: String): String = buildString {
        for (ch in s.lowercase()) if (ch in 'a'..'z') append(ch)
    }

    fun isCyrillic(word: String) = word.any { it in 'Ѐ'..'ӿ' }

    /**
     * Ищет лучшее совпадение [text] среди словаря вида «значение → варианты написания».
     * Порог зависит от длины слова: короткие слова должны совпадать почти точно.
     */
    fun <T> bestMatch(text: String, dict: Map<T, List<String>>, minLen: Int = 2): Pair<T, Double>? {
        val cyr = cyrKey(text)
        val lat = latKey(text)
        var best: Pair<T, Double>? = null
        for ((value, variants) in dict) {
            for (v in variants) {
                val key = if (isCyrillic(v)) cyr else lat
                val vn = normalize(v)
                if (key.length < minLen || vn.isEmpty()) continue
                val sim = similarity(key, vn)
                val threshold = when {
                    vn.length <= 2 -> 1.0
                    vn.length <= 3 -> 0.66
                    vn.length <= 5 -> 0.6
                    else -> 0.62
                }
                if (sim >= threshold && (best == null || sim > best.second)) best = value to sim
            }
        }
        return best
    }
}
