package com.pocketscan.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.pocketscan.app.model.ScannedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** 把页面列表合成为 A4 PDF（595 x 842 pt）。 */
object PdfExporter {

    suspend fun export(
        context: Context,
        pages: List<ScannedPage>,
        marginPercent: Int = 3
    ): File = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "没有可导出的页面" }

        val document = PdfDocument()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val margin = min(PAGE_WIDTH, PAGE_HEIGHT) * marginPercent.coerceIn(0, 15) / 100f
        val availableWidth = PAGE_WIDTH - margin * 2f
        val availableHeight = PAGE_HEIGHT - margin * 2f

        try {
            pages.forEachIndexed { index, page ->
                val bitmap = BitmapFactory.decodeFile(page.pageFile.absolutePath)
                    ?: throw IllegalStateException("无法读取第 ${index + 1} 页")

                val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
                val pdfPage = document.startPage(info)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)

                val scale = min(
                    availableWidth / bitmap.width,
                    availableHeight / bitmap.height
                )
                val drawWidth = bitmap.width * scale
                val drawHeight = bitmap.height * scale
                val left = margin + (availableWidth - drawWidth) / 2f
                val top = margin + (availableHeight - drawHeight) / 2f

                canvas.drawBitmap(
                    bitmap,
                    null,
                    RectF(left, top, left + drawWidth, top + drawHeight),
                    paint
                )
                document.finishPage(pdfPage)
                bitmap.recycle()
            }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = DocumentRepository.uniquePdfFile(context, "Scan_$stamp")
            FileOutputStream(file).use { out -> document.writeTo(out) }
            file
        } finally {
            document.close()
        }
    }

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
}
