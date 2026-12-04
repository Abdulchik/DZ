package com.namaz.parser

/**
 * Строит токены OCR из «таблицы» строк, как будто это распознанное фото.
 * Ячейка может содержать несколько слов через пробел — они станут отдельными токенами.
 */
object TestGrid {
    fun tokens(
        rows: List<List<String>>,
        colW: Int = 120,
        rowH: Int = 40,
        charW: Int = 11,
        slope: Double = 0.0,
        source: OcrSource = OcrSource.LATIN,
    ): List<OcrToken> {
        val out = ArrayList<OcrToken>()
        rows.forEachIndexed { r, cells ->
            cells.forEachIndexed { c, cell ->
                var x = c * colW + 8
                for (w in cell.split(" ").filter { it.isNotEmpty() }) {
                    val width = w.length * charW
                    val y = (r * rowH + 8 + slope * x).toInt()
                    out += OcrToken(w, Box(x, y, x + width, y + 24), source)
                    x += width + charW
                }
            }
        }
        return out
    }

    fun row(vararg cells: String) = cells.toList()
}
