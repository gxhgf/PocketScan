package com.pocketscan.app.ui.crop

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * 四角拖拽的几何约束。
 *
 * 只约束“一个四边形应该有的样子”，不做四点联动缩放：
 * - 四个点始终留在图片范围内；
 * - 相邻边不能过短，四边形不能退化成一条线；
 * - 四边形必须保持凸的、边不自交；
 * - 每个内角不能太尖或太接近平角。
 *
 * 当用户把某个角拖到不合法位置时，沿“原位置 -> 目标位置”方向回退到
 * 最远的合法点，因此手感仍然是单点拖动，只是不会再把框拖歪、拖翻。
 */
internal object CropGeometry {

    /** 归一化坐标下的最小边长（约为图片短边的 4%）。 */
    private const val MIN_EDGE = 0.04f

    /** 归一化坐标下的最小面积。 */
    private const val MIN_AREA = 0.02f

    /** 允许的最尖内角。 */
    private const val MIN_INTERIOR_DEG = 12.0

    private const val DEGENERATE = 1e-7f

    fun constrain(corners: List<Offset>, index: Int, target: Offset): Offset {
        if (corners.size != 4 || index !in 0..3) return target

        val clamped = Offset(
            target.x.coerceIn(0f, 1f),
            target.y.coerceIn(0f, 1f)
        )
        val origin = corners[index]

        // 如果当前框本身已经不合法（例如自动检测结果有噪声），先放开约束，
        // 让用户能把它拖回正常形状；一旦合法，后续拖动就会受到保护。
        if (!isValid(corners, index, origin)) return clamped
        if (isValid(corners, index, clamped)) return clamped

        var lo = 0f
        var hi = 1f
        repeat(16) {
            val mid = (lo + hi) * 0.5f
            val candidate = lerp(origin, clamped, mid)
            if (isValid(corners, index, candidate)) lo = mid else hi = mid
        }
        // 稍微回退一点，避免正好停在边界上导致后续拖动抖动。
        return lerp(origin, clamped, lo * 0.995f)
    }

    fun isValid(corners: List<Offset>, index: Int, point: Offset): Boolean {
        if (point.x !in 0f..1f || point.y !in 0f..1f) return false
        if (corners.size != 4 || index !in 0..3) return false
        val points = corners.toMutableList()
        points[index] = point
        return isValidQuad(points)
    }

    fun isValidQuad(points: List<Offset>): Boolean {
        if (points.size != 4) return false
        if (area(points) < MIN_AREA) return false
        if (!isConvex(points)) return false

        for (i in 0..3) {
            val a = points[i]
            val b = points[(i + 1) % 4]
            if (distance(a, b) < MIN_EDGE) return false
        }

        for (i in 0..3) {
            val previous = points[(i + 3) % 4]
            val current = points[i]
            val next = points[(i + 1) % 4]
            val angle = interiorAngle(previous, current, next)
            if (angle < MIN_INTERIOR_DEG || angle > 180.0 - MIN_INTERIOR_DEG) {
                return false
            }
        }
        return true
    }

    private fun isConvex(points: List<Offset>): Boolean {
        var sign = 0
        for (i in 0..3) {
            val cross = cross(points[i], points[(i + 1) % 4], points[(i + 2) % 4])
            if (abs(cross) < DEGENERATE) return false
            val current = if (cross > 0f) 1 else -1
            if (sign == 0) sign = current else if (sign != current) return false
        }
        return sign != 0
    }

    private fun area(points: List<Offset>): Float {
        var sum = 0f
        for (i in 0..3) {
            val a = points[i]
            val b = points[(i + 1) % 4]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) * 0.5f
    }

    private fun cross(a: Offset, b: Offset, c: Offset): Float =
        (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun distance(a: Offset, b: Offset): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }

    private fun interiorAngle(previous: Offset, current: Offset, next: Offset): Double {
        val v1x = (previous.x - current.x).toDouble()
        val v1y = (previous.y - current.y).toDouble()
        val v2x = (next.x - current.x).toDouble()
        val v2y = (next.y - current.y).toDouble()
        val length1 = sqrt(v1x * v1x + v1y * v1y)
        val length2 = sqrt(v2x * v2x + v2y * v2y)
        if (length1 < 1e-9 || length2 < 1e-9) return 0.0
        val cosine = ((v1x * v2x + v1y * v2y) / (length1 * length2)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cosine))
    }

    private fun lerp(a: Offset, b: Offset, t: Float): Offset =
        Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
}
