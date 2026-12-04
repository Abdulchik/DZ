package com.namaz.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlin.math.max

/** Загружает фото с учётом поворота EXIF и приводит к удобному для OCR размеру. */
object ImageLoader {

    fun load(context: Context, uri: Uri, maxSide: Int = 2600, minSide: Int = 1400): Bitmap {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val srcMax = max(bounds.outWidth, bounds.outHeight)
        require(srcMax > 0) { "Не удалось открыть изображение" }

        var sample = 1
        while (srcMax / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("Не удалось прочитать изображение")

        val rotation = cr.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        val curMax = max(bmp.width, bmp.height)
        // Мелкие картинки (скриншоты) увеличиваем — Tesseract плохо читает мелкий текст.
        val scale = when {
            curMax > maxSide -> maxSide.toFloat() / curMax
            curMax < minSide -> minSide.toFloat() / curMax
            else -> 1f
        }
        if (rotation != 0f || scale != 1f) {
            val m = Matrix().apply { postRotate(rotation); postScale(scale, scale) }
            val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (out !== bmp) bmp.recycle()
            bmp = out
        }
        if (bmp.config != Bitmap.Config.ARGB_8888) {
            val copy = bmp.copy(Bitmap.Config.ARGB_8888, false)
            bmp.recycle()
            bmp = copy
        }
        return bmp
    }
}
