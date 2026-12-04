package com.namaz.app.ocr

import android.content.Context
import java.io.File

/** Копирует языковые модели Tesseract из assets во внутреннюю память (Tesseract читает файлы с диска). */
object TessDataInstaller {
    private val wanted = listOf("rus", "tgk", "eng")

    /** Возвращает путь к папке, содержащей tessdata/, и список доступных языков ("rus+tgk+eng"). */
    fun ensure(context: Context): Pair<String, String>? {
        val root = File(context.filesDir, "tesseract")
        val dir = File(root, "tessdata").apply { mkdirs() }
        val assets = context.assets.list("tessdata")?.toSet().orEmpty()
        val langs = ArrayList<String>()
        for (lang in wanted) {
            val name = "$lang.traineddata"
            if (name !in assets) continue
            val target = File(dir, name)
            val size = context.assets.openFd("tessdata/$name").use { it.length }
            if (!target.exists() || target.length() != size) {
                val tmp = File(dir, "$name.tmp")
                context.assets.open("tessdata/$name").use { input -> tmp.outputStream().use { input.copyTo(it) } }
                tmp.renameTo(target)
            }
            langs += lang
        }
        if (langs.isEmpty()) return null
        return root.absolutePath to langs.joinToString("+")
    }
}
