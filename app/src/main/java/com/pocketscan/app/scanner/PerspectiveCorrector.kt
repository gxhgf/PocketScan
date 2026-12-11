package com.pocketscan.app.scanner

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import com.pocketscan.app.model.Quad
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** 透视校正：把任意四边形区域拉正为矩形，并可自动修正残余倾斜。 */
object PerspectiveCorrector {

    fun warp(src: Bitmap, quad: Quad, maxDim: Int, autoStraighten: Boolean = true): Bitmap {
        val srcMat = Mat()
        Utils.bitmapToMat(src, srcMat)

        val w = src.width.toDouble()
        val h = src.height.toDouble()

        val tl = Point(quad.tl.x * w, quad.tl.y * h)
        val tr = Point(quad.tr.x * w, quad.tr.y * h)
        val br = Point(quad.br.x * w, quad.br.y * h)
        val bl = Point(quad.bl.x * w, quad.bl.y * h)

        var outW = max(distance(tl, tr), distance(bl, br)).coerceAtLeast(16.0)
        var outH = max(distance(tl, bl), distance(tr, br)).coerceAtLeast(16.0)

        val scale = min(1.0, maxDim / max(outW, outH))
        outW = (outW * scale).coerceAtLeast(16.0)
        outH = (outH * scale).coerceAtLeast(16.0)

        val srcPoints = MatOfPoint2f(tl, tr, br, bl)
        val dstPoints = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(outW - 1.0, 0.0),
            Point(outW - 1.0, outH - 1.0),
            Point(0.0, outH - 1.0)
        )

        val transform = Imgproc.getPerspectiveTransform(srcPoints, dstPoints)
        val outMat = Mat()
        Imgproc.warpPerspective(
            srcMat,
            outMat,
            transform,
            Size(outW, outH),
            Imgproc.INTER_CUBIC,
            Core.BORDER_CONSTANT,
            Scalar(255.0, 255.0, 255.0, 255.0)
        )

        val warped = if (autoStraighten) AutoDeskew.straighten(outMat) else outMat

        val result = Bitmap.createBitmap(warped.cols(), warped.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(warped, result)

        srcMat.release()
        srcPoints.release()
        dstPoints.release()
        transform.release()
        if (warped !== outMat) warped.release()
        outMat.release()
        return result
    }

    private fun distance(a: Point, b: Point): Double {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }

    /** 用于测试/调试：判断四个点是否退化为零面积。 */
    fun isValidQuad(quad: Quad): Boolean {
        val points = listOf(quad.tl, quad.tr, quad.br, quad.bl)
        var area = 0f
        for (i in points.indices) {
            val a: Offset = points[i]
            val b: Offset = points[(i + 1) % points.size]
            area += a.x * b.y - b.x * a.y
        }
        return kotlin.math.abs(area) / 2f > 0.001f
    }
}
