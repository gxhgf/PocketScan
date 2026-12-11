package com.pocketscan.app.scanner

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 自动摆正：透视校正之后，文档内容可能还残存一点旋转（通常来自四个角没完全贴合）。
 * 这里用“投影方差”法估计内容的倾斜角，再把它转回水平/垂直。
 *
 * 为了不把照片、插图之类的内容误旋转，只有同时满足以下条件才生效：
 * - 内容有足够的墨迹（不是纯色/空白）；
 * - 倾斜角在可修正的小角度范围内；
 * - 旋转后投影方差要有明显提升，说明确实存在成行的文字/线条结构。
 */
object AutoDeskew {

    /** 估计角度时使用的工作分辨率（长边像素）。 */
    private const val WORK_DIM = 480.0

    /** 只修正这个范围内的倾斜。 */
    private const val MAX_ANGLE = 8.0

    /** 小于这个角度视为已经摆正，不处理。 */
    private const val MIN_CORRECTION = 0.7

    /** 旋转后投影方差至少提升这个比例，才认为判断可靠。 */
    private const val MIN_IMPROVEMENT = 1.04

    private const val COARSE_STEP = 0.5
    private const val FINE_STEP = 0.1

    /**
     * 返回需要施加的旋转角度（度）。返回 null 表示无需旋转或无法可靠判断。
     */
    fun estimateAngle(src: Mat): Double? {
        if (src.cols() < 64 || src.rows() < 64) return null

        val gray = Mat()
        val small = Mat()
        val roi = Mat()
        val binary = Mat()
        try {
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
            val scale = min(1.0, WORK_DIM / max(src.cols(), src.rows()).toDouble())
            if (scale < 1.0) {
                Imgproc.resize(gray, small, Size(), scale, scale, Imgproc.INTER_AREA)
            } else {
                gray.copyTo(small)
            }

            // 去掉四周 6% 的边框，避免把裁剪边界本身当成内容线。
            val marginX = (small.cols() * 0.06).toInt()
            val marginY = (small.rows() * 0.06).toInt()
            val width = small.cols() - marginX * 2
            val height = small.rows() - marginY * 2
            if (width < 32 || height < 32) return null
            val bounds = small.submat(Rect(marginX, marginY, width, height))
            bounds.copyTo(roi)
            bounds.release()

            Imgproc.threshold(
                roi,
                binary,
                0.0,
                255.0,
                Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU
            )

            val inkRatio = Core.countNonZero(binary).toDouble() / (binary.cols() * binary.rows())
            // 太空或太满（照片/大面积色块）都不做判断。
            if (inkRatio < 0.01 || inkRatio > 0.5) return null

            val zeroScore = projectionVariance(binary, 0.0)
            if (zeroScore <= 0.0) return null

            var bestAngle = 0.0
            var bestScore = zeroScore
            var angle = -MAX_ANGLE
            while (angle <= MAX_ANGLE + 1e-6) {
                val score = projectionVariance(binary, angle)
                if (score > bestScore) {
                    bestScore = score
                    bestAngle = angle
                }
                angle += COARSE_STEP
            }

            // 在粗略结果附近再做一次细搜索。
            var fine = bestAngle - COARSE_STEP
            val fineEnd = bestAngle + COARSE_STEP
            while (fine <= fineEnd + 1e-6) {
                val score = projectionVariance(binary, fine)
                if (score > bestScore) {
                    bestScore = score
                    bestAngle = fine
                }
                fine += FINE_STEP
            }

            if (abs(bestAngle) < MIN_CORRECTION) return null
            // 峰值落在搜索边界上，说明真实倾斜可能更大，宁可不转也不要只转一半。
            if (abs(bestAngle) >= MAX_ANGLE - COARSE_STEP) return null
            if (bestScore < zeroScore * MIN_IMPROVEMENT) return null
            return bestAngle
        } catch (t: Throwable) {
            return null
        } finally {
            gray.release()
            small.release()
            roi.release()
            binary.release()
        }
    }

    /**
     * 对彩色 Mat 做自动摆正。返回的 Mat 可能是原对象（无需处理），调用方不要重复释放。
     */
    fun straighten(src: Mat): Mat {
        val angle = estimateAngle(src) ?: return src
        if (abs(angle) < 0.05) return src
        return rotateExpand(src, angle)
    }

    private fun projectionVariance(binary: Mat, angle: Double): Double {
        val rotated = Mat()
        val projection = Mat()
        try {
            if (abs(angle) < 0.01) {
                binary.copyTo(rotated)
            } else {
                val center = Point(binary.cols() / 2.0, binary.rows() / 2.0)
                val matrix = Imgproc.getRotationMatrix2D(center, angle, 1.0)
                Imgproc.warpAffine(
                    binary,
                    rotated,
                    matrix,
                    binary.size(),
                    Imgproc.INTER_NEAREST,
                    Core.BORDER_CONSTANT,
                    Scalar(0.0)
                )
                matrix.release()
            }

            // 每一行的墨迹总量，行方向投影。
            Core.reduce(rotated, projection, 1, Core.REDUCE_SUM, CvType.CV_64F)
            val values = DoubleArray(projection.rows())
            projection.get(0, 0, values)
            if (values.isEmpty()) return 0.0

            var mean = 0.0
            for (value in values) mean += value
            mean /= values.size

            var variance = 0.0
            for (value in values) {
                val delta = value - mean
                variance += delta * delta
            }
            variance /= values.size
            // 归一化，避免旋转时少量墨迹移出画布导致分数整体下降。
            return if (mean <= 0.0) 0.0 else variance / (mean * mean)
        } finally {
            rotated.release()
            projection.release()
        }
    }

    private fun rotateExpand(src: Mat, angle: Double): Mat {
        val radians = Math.toRadians(angle)
        val cosine = abs(Math.cos(radians))
        val sine = abs(Math.sin(radians))
        val newWidth = (src.cols() * cosine + src.rows() * sine).toInt().coerceAtLeast(1)
        val newHeight = (src.cols() * sine + src.rows() * cosine).toInt().coerceAtLeast(1)

        val center = Point(src.cols() / 2.0, src.rows() / 2.0)
        val matrix = Imgproc.getRotationMatrix2D(center, angle, 1.0)
        matrix.put(0, 2, matrix.get(0, 2)[0] + (newWidth - src.cols()) / 2.0)
        matrix.put(1, 2, matrix.get(1, 2)[0] + (newHeight - src.rows()) / 2.0)

        val result = Mat()
        Imgproc.warpAffine(
            src,
            result,
            matrix,
            Size(newWidth.toDouble(), newHeight.toDouble()),
            Imgproc.INTER_CUBIC,
            Core.BORDER_CONSTANT,
            Scalar(255.0, 255.0, 255.0, 255.0)
        )
        matrix.release()
        return result
    }
}
