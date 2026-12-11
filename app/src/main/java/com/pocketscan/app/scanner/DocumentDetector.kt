package com.pocketscan.app.scanner

import android.graphics.Bitmap
import com.pocketscan.app.model.Quad
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 基于 OpenCV 的文档边缘检测。
 *
 * 思路：灰度 -> 模糊 -> Canny -> 闭运算连接断边 -> 找轮廓 ->
 * 多边形拟合为凸四边形 -> 按面积选最大的那个。
 * 如果拟合失败，退化为最大轮廓的最小外接矩形。
 *
 * 返回的坐标是相对整张图的归一化值；检测不到时返回 null。
 */
object DocumentDetector {

    private const val MAX_DETECT_DIM = 1000.0

    fun detect(bitmap: Bitmap): Quad? {
        if (bitmap.width < 32 || bitmap.height < 32) return null

        val scale = min(1.0, MAX_DETECT_DIM / max(bitmap.width, bitmap.height).toDouble())
        val work = if (scale < 1.0) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        val src = Mat()
        val gray = Mat()
        val edges = Mat()
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()

        return try {
            Utils.bitmapToMat(work, src)
            Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(gray, edges, 50.0, 150.0)

            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
            Imgproc.morphologyEx(edges, edges, Imgproc.MORPH_CLOSE, kernel)
            kernel.release()

            Imgproc.findContours(
                edges,
                contours,
                hierarchy,
                Imgproc.RETR_LIST,
                Imgproc.CHAIN_APPROX_SIMPLE
            )

            val imageArea = work.width.toDouble() * work.height
            var best: Quad? = null
            var bestArea = 0.0
            var largest: MatOfPoint? = null
            var largestArea = 0.0

            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                if (area > largestArea) {
                    largestArea = area
                    largest = contour
                }
                if (area < imageArea * 0.15) continue

                val curve = MatOfPoint2f(*contour.toArray())
                val approx = MatOfPoint2f()
                val peri = Imgproc.arcLength(curve, true)

                var quad: Quad? = null
                Imgproc.approxPolyDP(curve, approx, 0.02 * peri, true)
                if (approx.total() == 4L) {
                    quad = toQuad(approx.toArray(), work.width, work.height)
                }
                if (quad == null && approx.total() > 4) {
                    Imgproc.approxPolyDP(curve, approx, 0.05 * peri, true)
                    if (approx.total() == 4L) {
                        quad = toQuad(approx.toArray(), work.width, work.height)
                    }
                }
                curve.release()
                approx.release()

                if (quad != null && area > bestArea) {
                    bestArea = area
                    best = quad
                }
            }

            val fallbackContour = largest
            if (best == null && fallbackContour != null && largestArea > imageArea * 0.2) {
                val curve = MatOfPoint2f(*fallbackContour.toArray())
                val rect = Imgproc.minAreaRect(curve)
                curve.release()
                val buffer = Array(4) { Point() }
                rect.points(buffer)
                best = toQuad(buffer, work.width, work.height)
            }

            best
        } catch (t: Throwable) {
            null
        } finally {
            src.release()
            gray.release()
            edges.release()
            hierarchy.release()
            contours.forEach { it.release() }
            if (work !== bitmap && !work.isRecycled) work.recycle()
        }
    }

    private fun toQuad(points: Array<Point>, width: Int, height: Int): Quad? {
        if (points.size != 4) return null
        val normalized = points.map {
            Offset(
                (it.x / width).toFloat().coerceIn(0f, 1f),
                (it.y / height).toFloat().coerceIn(0f, 1f)
            )
        }
        val quad = Quad.ordered(normalized)
        val area = polygonArea(quad.points)
        if (area < 0.05f) return null
        val edgeAspect = edgeAspect(quad)
        if (edgeAspect > 8f) return null
        return quad
    }

    private fun polygonArea(points: List<Offset>): Float {
        var sum = 0f
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) / 2f
    }

    private fun edgeAspect(quad: Quad): Float {
        val widths = listOf(distance(quad.tl, quad.tr), distance(quad.bl, quad.br))
        val heights = listOf(distance(quad.tl, quad.bl), distance(quad.tr, quad.br))
        val w = widths.average().toFloat()
        val h = heights.average().toFloat()
        if (w < 0.01f || h < 0.01f) return Float.MAX_VALUE
        return max(w, h) / min(w, h)
    }

    private fun distance(a: Offset, b: Offset): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }
}
