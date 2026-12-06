package com.namaz.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import com.namaz.parser.Box
import com.namaz.parser.Layout
import com.namaz.parser.OcrSource
import com.namaz.parser.OcrToken
import com.namaz.parser.ParseResult
import com.namaz.parser.ScheduleParser
import com.namaz.parser.TokenMerger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Распознавание расписания на устройстве, без интернета:
 *  - ML Kit (латиница) — цифры и время;
 *  - Tesseract rus+tgk+eng — названия намазов, месяцев и дней недели;
 *  - затем модуль :parser собирает таблицу по координатам.
 */
class ScheduleRecognizer(private val context: Context) {

    suspend fun recognize(uri: Uri, onProgress: (String) -> Unit = {}): ParseResult = withContext(Dispatchers.Default) {
        onProgress("Загружаю фото…")
        val bitmap = ImageLoader.load(context, uri)
        try {
            onProgress("Распознаю цифры…")
            val latin = recognizeLatin(bitmap)
            onProgress("Распознаю названия (это может занять до минуты)…")
            val cyrillic = runCatching { withTesseract { api -> tessWords(api, bitmap) } }
                .onFailure { Log.w(TAG, "Tesseract не сработал", it) }
                .getOrNull().orEmpty()
            onProgress("Собираю таблицу…")
            val tokens = TokenMerger.merge(latin, cyrillic)
            Log.i(TAG, "ML Kit: ${latin.size}, Tesseract: ${cyrillic.size}, итого: ${tokens.size}")
            var result = ScheduleParser.parse(tokens)

            // Заголовки столбцов часто напечатаны вертикально — поворачиваем верх таблицы и читаем ещё раз.
            val hb = result.headerBottom
            if (result.layout == Layout.DAY_ROWS && (result.needsColumnConfirmation || result.month == null) && hb != null && hb > 30) {
                onProgress("Читаю вертикальные заголовки…")
                val extra = runCatching { rotatedHeaderWords(bitmap, hb) }
                    .onFailure { Log.w(TAG, "Повёрнутые заголовки не прочитаны", it) }
                    .getOrNull().orEmpty()
                Log.i(TAG, "Повёрнутые заголовки: ${extra.map { it.text }}")
                if (extra.isNotEmpty()) {
                    val again = ScheduleParser.parse(tokens + extra)
                    val namedBefore = result.columns.count { it.byName }
                    val namedAfter = again.columns.count { it.byName }
                    if (again.days.size >= result.days.size && namedAfter >= namedBefore) result = again
                }
            }
            result
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun recognizeLatin(bitmap: Bitmap): List<OcrToken> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            return text.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { e ->
                val r = e.boundingBox ?: return@mapNotNull null
                OcrToken(e.text, Box(r.left, r.top, r.right, r.bottom), OcrSource.LATIN, e.confidence)
            }
        } finally {
            recognizer.close()
        }
    }

    private fun <T> withTesseract(block: (TessBaseAPI) -> T): T? {
        val (dataPath, langs) = TessDataInstaller.ensure(context) ?: return null
        val api = TessBaseAPI()
        try {
            if (!api.init(dataPath, langs)) return null
            // Таблицы: «разреженный текст» находит слова в ячейках лучше автоматической разметки.
            api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT
            return block(api)
        } finally {
            api.recycle()
        }
    }

    /** Слова с рамками; [mapBox] переводит рамку обратно в координаты исходного фото. */
    private fun tessWords(api: TessBaseAPI, bitmap: Bitmap, mapBox: (Rect) -> Box = { Box(it.left, it.top, it.right, it.bottom) }): List<OcrToken> {
        api.setImage(bitmap)
        api.getUTF8Text() // запускает распознавание
        val it = api.resultIterator ?: return emptyList()
        val level = TessBaseAPI.PageIteratorLevel.RIL_WORD
        val out = ArrayList<OcrToken>()
        try {
            it.begin()
            do {
                val word = it.getUTF8Text(level)
                if (word.isNullOrBlank()) continue
                out += OcrToken(word, mapBox(it.getBoundingRect(level)), OcrSource.CYRILLIC, it.confidence(level) / 100f)
            } while (it.next(level))
        } finally {
            it.delete()
        }
        return out
    }

    /**
     * Вырезает область над таблицей (0..[headerBottom]), поворачивает на ±90° и читает Tesseract'ом.
     * Рамки слов переводятся обратно в координаты исходного фото: высокие узкие рамки над столбцами.
     */
    private fun rotatedHeaderWords(bitmap: Bitmap, headerBottom: Int): List<OcrToken> {
        val h = headerBottom.coerceAtMost(bitmap.height)
        val w = bitmap.width
        val crop = Bitmap.createBitmap(bitmap, 0, 0, w, h)
        try {
            return withTesseract { api ->
                val out = ArrayList<OcrToken>()
                for (angle in listOf(90f, -90f)) {
                    val rotated = Bitmap.createBitmap(crop, 0, 0, w, h, Matrix().apply { postRotate(angle) }, true)
                    try {
                        out += tessWords(api, rotated) { r ->
                            if (angle > 0) Box(r.top, h - r.right, r.bottom, h - r.left) // по часовой
                            else Box(w - r.bottom, r.left, w - r.top, r.right)            // против часовой
                        }.filter { t -> t.text.count { c -> c.isLetter() } >= 3 && t.confidence >= 0.4f }
                    } finally {
                        rotated.recycle()
                    }
                }
                out
            }.orEmpty()
        } finally {
            if (crop !== bitmap) crop.recycle()
        }
    }

    companion object {
        private const val TAG = "ScheduleRecognizer"
    }
}
