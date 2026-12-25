package com.flowpilot.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

class TemplateStorage(context: Context) {
    private val templatesDir = File(context.filesDir, "templates").apply {
        if (!exists()) mkdirs()
    }

    fun sanitizeName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[\\\\/:*?\"<>|]+"), "_")
        return cleaned.ifBlank { "tpl_${System.currentTimeMillis()}" }
    }

    fun listTemplates(): List<String> =
        templatesDir.listFiles { file -> file.isFile && file.extension.equals("png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { it.nameWithoutExtension }
            .orEmpty()

    fun getTemplateFile(name: String): File =
        File(templatesDir, "${sanitizeName(name)}.png")

    fun saveTemplate(name: String, bitmap: Bitmap): Result<String> = runCatching {
        val safeName = sanitizeName(name)
        val file = File(templatesDir, "$safeName.png")
        FileOutputStream(file).use { out ->
            val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            check(ok) { "保存模板 PNG 失败" }
        }
        safeName
    }

    fun loadTemplate(name: String): Bitmap? {
        if (name.isBlank()) return null
        val file = getTemplateFile(name)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun deleteTemplate(name: String): Boolean {
        val file = getTemplateFile(name)
        return file.exists() && file.delete()
    }
}
