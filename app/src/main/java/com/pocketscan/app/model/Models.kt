package com.pocketscan.app.model

import androidx.compose.ui.geometry.Offset
import java.io.File

/** 图像增强模式，顺序即 UI 中的展示顺序。 */
enum class FilterMode(val label: String) {
    ENHANCE("自动增强"),
    ORIGINAL("原图"),
    GRAY("灰度"),
    B_W("黑白")
}

/**
 * 文档四角，坐标为相对原图的归一化值（0..1）。
 * 顺序固定为：左上、右上、右下、左下。
 */
data class Quad(
    val tl: Offset,
    val tr: Offset,
    val br: Offset,
    val bl: Offset
) {
    val points: List<Offset> get() = listOf(tl, tr, br, bl)

    companion object {
        val FULL = Quad(
            Offset(0f, 0f),
            Offset(1f, 0f),
            Offset(1f, 1f),
            Offset(0f, 1f)
        )

        fun fromPoints(points: List<Offset>): Quad {
            require(points.size == 4)
            return Quad(points[0], points[1], points[2], points[3])
        }

        /** 将任意顺序的四个点整理为左上、右上、右下、左下。 */
        fun ordered(points: List<Offset>): Quad {
            require(points.size == 4)
            val bySum = points.sortedBy { it.x + it.y }
            val tl = bySum.first()
            val br = bySum.last()
            val byDiff = points.sortedBy { it.x - it.y }
            val bl = byDiff.first()
            val tr = byDiff.last()
            return Quad(tl, tr, br, bl)
        }
    }
}

/** 刚拍下、尚未裁剪的照片。 */
data class PendingCapture(
    val file: File,
    val quad: Quad
)

/**
 * 文档中的一页。
 *
 * [baseFile] 是透视校正后的无损 PNG，作为重新套用滤镜的源；
 * [pageFile] 是已经套用 [filter] 并旋转好的 JPEG，用于预览和导出。
 */
data class ScannedPage(
    val id: String,
    val baseFile: File,
    val pageFile: File,
    val filter: FilterMode = FilterMode.ENHANCE,
    val rotation: Int = 0
)
