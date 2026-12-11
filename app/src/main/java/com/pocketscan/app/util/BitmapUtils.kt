package com.pocketscan.app.util

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object BitmapUtils {

    /**
     * 处理分辨率上限（长边像素）。
     *
     * 扫描件清晰度主要由“页面上有多少像素”决定：A4 纸若只占 2400 长边里的
     * 7~8 成，实际只有 170 dpi 左右，边缘再一虚就糊成一片。这里用 largeHeap
     * 下的可用堆（[ActivityManager.getLargeMemoryClass]）分档，尽量按原始照片
     * 处理：能到 3000~4000，A4 有效分辨率约 220~280 dpi。
     *
     * 注意：上限是“整张照片”的长边，纸张通常只占 7~8 成，所以档位要比
     * 期望的纸面像素再高一档。
     */
    fun processingMaxDim(context: Context): Int {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClass = manager?.largeMemoryClass ?: 192
        return when {
            memoryClass >= 768 -> 4000
            memoryClass >= 512 -> 3600
            memoryClass >= 384 -> 3400
            memoryClass >= 256 -> 3000
            else -> 2800
        }
    }

    /**
     * 按长边限制采样解码，并按 EXIF 方向旋转。
     * 返回的 Bitmap 已经可以直接显示。
     */
    fun decodeSampled(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        var longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / sample > maxDim * 2) {
            sample *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val rotated = applyExif(decoded, file)

        val currentLongest = max(rotated.width, rotated.height)
        if (currentLongest <= maxDim) return rotated

        val ratio = maxDim.toFloat() / currentLongest
        val scaled = Bitmap.createScaledBitmap(
            rotated,
            (rotated.width * ratio).toInt().coerceAtLeast(1),
            (rotated.height * ratio).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== rotated) rotated.recycle()
        return scaled
    }

    private fun applyExif(bitmap: Bitmap, file: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(file).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val result = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (result !== bitmap) bitmap.recycle()
        return result
    }

    fun saveJpeg(bitmap: Bitmap, file: File, quality: Int = 92) {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
    }

    fun savePng(bitmap: Bitmap, file: File) {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}
