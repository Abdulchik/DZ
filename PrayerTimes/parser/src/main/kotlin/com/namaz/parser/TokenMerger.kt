package com.namaz.parser

/**
 * Объединяет результаты двух движков OCR:
 *  - ML Kit (латиница) — надёжен для цифр и времени;
 *  - Tesseract (rus+tgk+eng) — нужен для кириллических слов.
 */
object TokenMerger {

    private fun OcrToken.letters() = text.count { it.isLetter() }
    private fun OcrToken.digits() = text.count { it.isDigit() }
    private fun OcrToken.isWord() = letters() > digits()

    fun merge(latin: List<OcrToken>, cyrillic: List<OcrToken>): List<OcrToken> {
        val latinNumeric = latin.filter { !it.isWord() && it.digits() > 0 }
        val latinWords = latin.filter { it.isWord() }
        val cyrWords = cyrillic.filter { it.isWord() && it.confidence >= 0.2f }
        val cyrNumeric = cyrillic.filter { !it.isWord() && it.digits() > 0 }

        val result = ArrayList<OcrToken>()
        result += latinNumeric
        result += cyrWords
        // Латинское слово оставляем, только если на его месте Tesseract ничего не нашёл
        // (например, расписание на английском).
        result += latinWords.filter { lw -> cyrWords.none { it.box.overlapRatio(lw.box) > 0.3 } }
        // Цифры от Tesseract — только там, где ML Kit их пропустил.
        result += cyrNumeric.filter { cn -> latinNumeric.none { it.box.overlapRatio(cn.box) > 0.3 } }
        return result
    }
}
