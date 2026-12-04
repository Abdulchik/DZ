package com.namaz.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import com.namaz.parser.Box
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
            val cyrillic = runCatching { recognizeCyrillic(bitmap) }
                .onFailure { Log.w(TAG, "Tesseract не сработал", it) }
                .getOrDefault(emptyList())
            onProgress("Собираю таблицу…")
            val tokens = TokenMerger.merge(latin, cyrillic)
            Log.i(TAG, "ML Kit: ${latin.size}, Tesseract: ${cyrillic.size}, итого: ${tokens.size}")
            ScheduleParser.parse(tokens)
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

    private fun recognizeCyrillic(bitmap: Bitmap): List<OcrToken> {
        val (dataPath, langs) = TessDataInstaller.ensure(context) ?: return emptyList()
        val api = TessBaseAPI()
        try {
            if (!api.init(dataPath, langs)) return emptyList()
            // Таблицы: «разреженный текст» находит слова в ячейках лучше автоматической разметки.
            api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT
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
                    val r = it.getBoundingRect(level)
                    out += OcrToken(word, Box(r.left, r.top, r.right, r.bottom), OcrSource.CYRILLIC, it.confidence(level) / 100f)
                } while (it.next(level))
            } finally {
                it.delete()
            }
            return out
        } finally {
            api.recycle()
        }
    }

    companion object {
        private const val TAG = "ScheduleRecognizer"
    }
}
