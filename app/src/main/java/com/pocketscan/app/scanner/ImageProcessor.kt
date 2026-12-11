package com.pocketscan.app.scanner

import android.graphics.Bitmap
import android.util.Log
import com.pocketscan.app.model.FilterMode
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfFloat
import org.opencv.core.MatOfInt
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 文档图像增强。
 *
 * 所有模式都先做“纸面白平衡 + 光照背景估计 + 除法归一化”：
 * 1. 用最亮的一批像素估计纸张颜色，把偏黄/偏蓝的纸校成中性白；
 * 2. 用形态学闭运算估计光照背景（相当于把文字抹掉，只留纸面亮度），
 *    再用 纸面 / 背景 消除阴影和暗角；
 * 3. 用直方图白点/黑点做色阶拉伸，让纸面真正到 255，文字压到接近 0。
 *
 * - ENHANCE：彩色文档，保留颜色，纸面拉白 + 轻度锐化
 * - GRAY：灰度文档，更强的对比
 * - B_W：在归一化灰度上做自适应二值化，得到纯黑白
 *
 * v5：去掉 CLAHE、改用 gamma<=1 的线性/提亮色阶。
 * 实测 CLAHE 会把已经拉白的纸面重新压灰、并放大纸纹（整页“灰纱”），
 * gamma>1 又会把文字抗锯齿边缘压暗、让笔画变粗。两者叠加就是和扫描全能王
 * 差距的主要来源：纸面不够白、文字发胖。去掉后纸面更白、笔画更细更利落。
 */
object ImageProcessor {

    private const val TAG = "ImageProcessor"

    fun apply(src: Bitmap, filter: FilterMode, rotation: Int): Bitmap {
        if (filter == FilterMode.ORIGINAL && rotation % 360 == 0) {
            return src.copy(Bitmap.Config.ARGB_8888, false)
        }
        return try {
            render(src, filter, rotation)
        } catch (t: Throwable) {
            Log.e(TAG, "render failed, filter=$filter", t)
            fallback(src, rotation) ?: src.copy(Bitmap.Config.ARGB_8888, false)
        }
    }

    private fun render(src: Bitmap, filter: FilterMode, rotation: Int): Bitmap {
        val rgba = Mat()
        Utils.bitmapToMat(src, rgba)
        try {
            val rendered = when (filter) {
                FilterMode.ORIGINAL -> rgba.clone()
                FilterMode.ENHANCE -> enhanceColor(rgba)
                FilterMode.GRAY -> enhanceGray(rgba)
                FilterMode.B_W -> blackWhite(rgba)
            }
            val rotated = if (rotation % 360 == 0) rendered else rotate(rendered, rotation)
            try {
                val out = Bitmap.createBitmap(
                    rotated.cols(), rotated.rows(), Bitmap.Config.ARGB_8888
                )
                Utils.matToBitmap(rotated, out)
                return out
            } finally {
                if (rotated !== rendered) rotated.release()
                rendered.release()
            }
        } finally {
            rgba.release()
        }
    }

    // ---------------------------------------------------------------- color

    private fun enhanceColor(rgba: Mat): Mat {
        var rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)

        val balanced = whiteBalance(rgb)
        if (balanced !== rgb) {
            rgb.release()
            rgb = balanced
        }

        val gray = Mat()
        Imgproc.cvtColor(rgb, gray, Imgproc.COLOR_RGB2GRAY)
        val background = estimateBackground(gray)
        gray.release()

        val flat = flatten(rgb, background)
        rgb.release()
        background.release()

        val flatGray = Mat()
        Imgproc.cvtColor(flat, flatGray, Imgproc.COLOR_RGB2GRAY)
        val whitePoint = chooseWhitePercentile(flatGray)
        // gamma<=1：纸面（白点）已由色阶映射到 255，这里不再压暗中高光，
        // 避免文字边缘被整体压暗、笔画变粗。
        val lut = buildLut(flatGray, BLACK_PERCENTILE, whitePoint, 0.9)
        flatGray.release()

        val leveled = Mat()
        Core.LUT(flat, lut, leveled)
        flat.release()
        lut.release()

        unsharp(leveled, 0.2)
        smoothPaper(leveled)
        whitenPaper(leveled, color = true)

        val out = Mat()
        Imgproc.cvtColor(leveled, out, Imgproc.COLOR_RGB2RGBA)
        leveled.release()
        return out
    }

    /**
     * 用最亮 15% 的像素（基本就是纸面）做白平衡。
     * 纸张偏黄时把蓝通道拉高、红通道压低，避免“白纸发黄/发蓝”。
     */
    private fun whiteBalance(rgb: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(rgb, gray, Imgproc.COLOR_RGB2GRAY)
        val paperLevel = percentile(gray, 85.0)
        val mask = Mat()
        Imgproc.threshold(gray, mask, paperLevel.toDouble(), 255.0, Imgproc.THRESH_BINARY)
        gray.release()

        if (Core.countNonZero(mask) < rgb.total() * 0.02) {
            mask.release()
            return rgb
        }

        val channels = ArrayList<Mat>(3)
        Core.split(rgb, channels)
        val means = DoubleArray(3)
        for (i in 0..2) {
            means[i] = Core.mean(channels[i], mask).`val`[0]
        }
        mask.release()

        val target = means.maxOrNull() ?: return rgb
        if (target < 1.0) {
            channels.forEach { it.release() }
            return rgb
        }

        val scaled = ArrayList<Mat>(3)
        for (i in 0..2) {
            val alpha = if (means[i] > 1.0) (target / means[i]).coerceIn(0.6, 1.6) else 1.0
            val channel = Mat()
            Core.convertScaleAbs(channels[i], channel, alpha, 0.0)
            scaled.add(channel)
        }
        channels.forEach { it.release() }

        val out = Mat()
        Core.merge(scaled, out)
        scaled.forEach { it.release() }
        return out
    }

    // ---------------------------------------------------------------- gray

    private fun enhanceGray(rgba: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)

        val background = estimateBackground(gray)
        val flat = Mat()
        Core.divide(gray, background, flat, 255.0)
        gray.release()
        background.release()

        val whitePoint = chooseWhitePercentile(flat)
        val lut = buildLut(flat, BLACK_PERCENTILE, whitePoint, 0.9)
        val enhanced = Mat()
        Core.LUT(flat, lut, enhanced)
        flat.release()
        lut.release()

        unsharp(enhanced, 0.2)
        smoothPaper(enhanced)
        whitenPaper(enhanced, color = false)

        val out = Mat()
        Imgproc.cvtColor(enhanced, out, Imgproc.COLOR_GRAY2RGBA)
        enhanced.release()
        return out
    }

    // ---------------------------------------------------------------- black & white

    private fun blackWhite(rgba: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)

        val background = estimateBackground(gray)
        val flat = Mat()
        Core.divide(gray, background, flat, 255.0)
        gray.release()
        background.release()

        val whitePoint = chooseWhitePercentile(flat)
        val lut = buildLut(flat, 2.0, whitePoint, 1.0)
        val leveled = Mat()
        Core.LUT(flat, lut, leveled)
        flat.release()
        lut.release()

        // 去掉孤立噪点，避免二值化后出现黑芝麻
        val smoothed = Mat()
        Imgproc.medianBlur(leveled, smoothed, 3)
        leveled.release()

        val minDim = min(smoothed.cols(), smoothed.rows())
        var block = (minDim / 30).coerceAtLeast(31)
        if (block % 2 == 0) block++
        block = block.coerceAtMost(101)
        val maxBlock = if (minDim >= 5) (if (minDim % 2 == 0) minDim - 1 else minDim) else 3
        block = block.coerceAtMost(maxBlock)
        if (block < 3) block = 3

        val binary = Mat()
        Imgproc.adaptiveThreshold(
            smoothed,
            binary,
            255.0,
            Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
            Imgproc.THRESH_BINARY,
            block,
            12.0
        )
        smoothed.release()

        val out = Mat()
        Imgproc.cvtColor(binary, out, Imgproc.COLOR_GRAY2RGBA)
        binary.release()
        return out
    }

    // ---------------------------------------------------------------- shared

    /**
     * 光照背景：大核闭运算把深色文字“填成”周围纸面亮度，再做高斯平滑，
     * 避免除法归一化后出现块状阴影。
     *
     * 背景本身是低频信号，长边超过 [BACKGROUND_WORK_DIM] 时先降采样再估计，
     * 最后双线性放大回来：效果几乎一致，但大核形态学运算快数倍，滤镜切换更跟手。
     */
    private fun estimateBackground(gray: Mat): Mat {
        val minDim = min(gray.cols(), gray.rows())
        if (minDim <= BACKGROUND_WORK_DIM) return backgroundAt(gray)

        val scale = BACKGROUND_WORK_DIM.toDouble() / minDim
        val small = Mat()
        Imgproc.resize(gray, small, Size(), scale, scale, Imgproc.INTER_AREA)

        val smallBackground = backgroundAt(small)
        small.release()

        val background = Mat()
        Imgproc.resize(
            smallBackground,
            background,
            Size(gray.cols().toDouble(), gray.rows().toDouble()),
            0.0,
            0.0,
            Imgproc.INTER_LINEAR
        )
        smallBackground.release()
        return background
    }

    private fun backgroundAt(gray: Mat): Mat {
        val minDim = min(gray.cols(), gray.rows())
        var size = (minDim / 40).coerceAtLeast(21)
        if (size % 2 == 0) size++
        size = size.coerceAtMost(61)
        size = size.coerceAtMost(if (minDim % 2 == 0) minDim - 1 else minDim)
        if (size < 3) size = 3

        val kernel = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(size.toDouble(), size.toDouble())
        )
        val closed = Mat()
        Imgproc.morphologyEx(gray, closed, Imgproc.MORPH_CLOSE, kernel)
        kernel.release()

        val background = Mat()
        Imgproc.GaussianBlur(closed, background, Size(0.0, 0.0), max(1.0, size / 4.0))
        closed.release()
        return background
    }

    private fun flatten(rgb: Mat, background: Mat): Mat {
        val channels = ArrayList<Mat>(3)
        Core.split(rgb, channels)
        val flatChannels = ArrayList<Mat>(3)
        for (channel in channels) {
            val flat = Mat()
            Core.divide(channel, background, flat, 255.0)
            flatChannels.add(flat)
        }
        channels.forEach { it.release() }

        val out = Mat()
        Core.merge(flatChannels, out)
        flatChannels.forEach { it.release() }
        return out
    }

    /**
     * 纸面占多数（80% 分位已经接近白色）时，把中位数当白点，
     * 让纸面真正变成 255；否则（照片页）保守地用 90% 分位，避免大面积死白。
     */
    private fun chooseWhitePercentile(gray: Mat): Double =
        if (percentile(gray, 80.0) >= 240) 50.0 else 90.0

    /**
     * 纸面平整。
     *
     * USM 之后纸纹、相机噪点和 JPEG 块效应会被放大，表现为整页一层“灰纱”。
     * 双边滤波只抹平纸面上小范围（±20 灰阶）的起伏，文字/线条这类强对比边缘
     * 会被保留，底色变干净后文字反而更锐利。
     */
    private fun smoothPaper(mat: Mat) {
        val filtered = Mat()
        Imgproc.bilateralFilter(mat, filtered, 7, 20.0, 7.0)
        filtered.copyTo(mat)
        filtered.release()
    }

    /**
     * 收尾白底清理。
     *
     * 大多数纸面为主的页面在色阶之后纸面中位数已接近 255，这里不再动作；
     * 只有当纸面停在 250 左右、还差一口气才发白时，才对接近纸面的高光做一次
     * 软过渡：纸面中位数附近开始抬升，到纸面位置直接到 255，文字和中间调基本不动。
     */
    private fun whitenPaper(mat: Mat, color: Boolean) {
        val gray = if (color) {
            Mat().also { Imgproc.cvtColor(mat, it, Imgproc.COLOR_RGB2GRAY) }
        } else {
            mat
        }
        try {
            // 照片/插图页（亮部不够多）不强制拉白，避免大面积过曝：
            // 要求 60% 以上的像素已经是亮部，即“整页以纸面为主”。
            if (percentile(gray, 80.0) < 238) return
            if (percentile(gray, 40.0) < 235) return
            val paper = percentile(gray, 50.0)
            if (paper >= 252) return
            val white = (paper - 4).coerceIn(238, 250)
            val lut = buildHighlightLut(white, 15)
            try {
                if (color) {
                    val lab = Mat()
                    Imgproc.cvtColor(mat, lab, Imgproc.COLOR_RGB2Lab)
                    val channels = ArrayList<Mat>(3)
                    Core.split(lab, channels)
                    lab.release()
                    val leveled = Mat()
                    Core.LUT(channels[0], lut, leveled)
                    channels[0].release()
                    val merged = Mat()
                    Core.merge(listOf(leveled, channels[1], channels[2]), merged)
                    leveled.release()
                    channels[1].release()
                    channels[2].release()
                    Imgproc.cvtColor(merged, mat, Imgproc.COLOR_Lab2RGB)
                    merged.release()
                } else {
                    val leveled = Mat()
                    Core.LUT(mat, lut, leveled)
                    leveled.copyTo(mat)
                    leveled.release()
                }
            } finally {
                lut.release()
            }
        } finally {
            if (gray !== mat) gray.release()
        }
    }

    /** 高光软过渡 LUT：white 以下保持，white 附近平滑抬到 255。 */
    private fun buildHighlightLut(white: Int, soft: Int): Mat {
        val low = (white - soft).coerceAtLeast(0)
        val bytes = ByteArray(256)
        for (i in 0..255) {
            val value = if (i <= low) {
                i.toDouble()
            } else {
                val t = ((i - low).toDouble() / max(1, white - low)).coerceIn(0.0, 1.0)
                val smooth = t * t * (3.0 - 2.0 * t)
                low + (255.0 - low) * smooth
            }
            bytes[i] = value.roundToInt().coerceIn(0, 255).toByte()
        }
        val lut = Mat(1, 256, CvType.CV_8UC1)
        lut.put(0, 0, bytes)
        return lut
    }

    private fun buildLut(gray: Mat, blackP: Double, whiteP: Double, gamma: Double): Mat {
        val black = percentile(gray, blackP).coerceIn(0, 250)
        val white = max(percentile(gray, whiteP), black + 8).coerceAtMost(255)
        val bytes = ByteArray(256)
        val range = (white - black).toDouble()
        for (i in 0..255) {
            val normalized = ((i - black) / range).coerceIn(0.0, 1.0)
            bytes[i] = (normalized.pow(gamma) * 255.0).roundToInt()
                .coerceIn(0, 255).toByte()
        }
        val lut = Mat(1, 256, CvType.CV_8UC1)
        lut.put(0, 0, bytes)
        return lut
    }

    private fun percentile(gray: Mat, percent: Double): Int {
        val histogram = Mat()
        Imgproc.calcHist(
            listOf(gray),
            MatOfInt(0),
            Mat(),
            histogram,
            MatOfInt(256),
            MatOfFloat(0f, 256f)
        )
        val values = FloatArray(256)
        histogram.get(0, 0, values)
        histogram.release()

        var total = 0.0
        for (value in values) total += value
        if (total <= 0.0) return 255

        val target = total * percent.coerceIn(0.0, 100.0) / 100.0
        var accumulated = 0.0
        for (i in 0..255) {
            accumulated += values[i]
            if (accumulated >= target) return i
        }
        return 255
    }

    private fun unsharp(mat: Mat, amount: Double) {
        val blur = Mat()
        Imgproc.GaussianBlur(mat, blur, Size(0.0, 0.0), 0.9)
        Core.addWeighted(mat, 1.0 + amount, blur, -amount, 0.0, mat)
        blur.release()
    }

    private fun rotate(src: Mat, degrees: Int): Mat {
        val out = Mat()
        when (((degrees % 360) + 360) % 360) {
            90 -> Core.rotate(src, out, Core.ROTATE_90_CLOCKWISE)
            180 -> Core.rotate(src, out, Core.ROTATE_180)
            270 -> Core.rotate(src, out, Core.ROTATE_90_COUNTERCLOCKWISE)
            else -> src.copyTo(out)
        }
        return out
    }

    /** 极端情况下（例如内存不足）的兜底：至少做一次色阶拉伸，而不是原样返回。 */
    private fun fallback(src: Bitmap, rotation: Int): Bitmap? {
        var rgba: Mat? = null
        var gray: Mat? = null
        var lut: Mat? = null
        var leveled: Mat? = null
        var rotated: Mat? = null
        var out: Mat? = null
        return try {
            rgba = Mat()
            Utils.bitmapToMat(src, rgba)
            gray = Mat()
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            lut = buildLut(gray, BLACK_PERCENTILE, 50.0, 1.3)
            leveled = Mat()
            Core.LUT(gray, lut, leveled)

            rotated = if (rotation % 360 == 0) leveled else rotate(leveled, rotation)
            out = Mat()
            Imgproc.cvtColor(rotated, out, Imgproc.COLOR_GRAY2RGBA)

            val bitmap = Bitmap.createBitmap(out.cols(), out.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(out, bitmap)
            bitmap
        } catch (t: Throwable) {
            Log.e(TAG, "fallback failed", t)
            null
        } finally {
            if (rotated !== null && rotated !== leveled) rotated.release()
            leveled?.release()
            lut?.release()
            gray?.release()
            out?.release()
            rgba?.release()
        }
    }

    private const val BLACK_PERCENTILE = 1.5
    /** 估计光照背景时的工作分辨率（短边），超过则先降采样。 */
    private const val BACKGROUND_WORK_DIM = 800
}
