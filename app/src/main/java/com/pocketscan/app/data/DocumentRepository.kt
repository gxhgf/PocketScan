package com.pocketscan.app.data

import android.content.Context
import android.os.Environment
import java.io.File

/** 已导出的 PDF 保存在应用专属外部目录，卸载应用时会被一并删除。 */
object DocumentRepository {

    fun docsDir(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        return File(base, "PocketScan").apply { if (!exists()) mkdirs() }
    }

    fun listPdfs(context: Context): List<File> {
        val dir = docsDir(context)
        return dir.listFiles { file -> file.isFile && file.extension.equals("pdf", true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun delete(file: File): Boolean = file.delete()

    fun uniquePdfFile(context: Context, baseName: String): File {
        val dir = docsDir(context)
        var file = File(dir, "$baseName.pdf")
        var index = 2
        while (file.exists()) {
            file = File(dir, "${baseName}_$index.pdf")
            index++
        }
        return file
    }
}
