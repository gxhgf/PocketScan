package com.pocketscan.app.ui.crop

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * 四角拖拽层。corners 为归一化坐标，显示在按 Fit 缩放后的图片区域上。
 * 拖动时左上角显示放大镜。
 */
@Composable
fun CropOverlay(
    bitmap: Bitmap,
    corners: List<Offset>,
    onCornersChange: (List<Offset>) -> Unit,
    modifier: Modifier = Modifier
) {
    if (corners.size != 4) return

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current
    val touchRadiusPx = with(density) { 42.dp.toPx() }

    var activeCorner by remember { mutableStateOf<Int?>(null) }
    val currentCorners by rememberUpdatedState(corners)
    val currentOnChange by rememberUpdatedState(onCornersChange)

    val bw = bitmap.width.toFloat()
    val bh = bitmap.height.toFloat()

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                fun fitRect(): Rect {
                    val containerWidth = size.width.toFloat()
                    val containerHeight = size.height.toFloat()
                    if (containerWidth <= 0f || containerHeight <= 0f) return Rect.Zero
                    val scale = min(containerWidth / bw, containerHeight / bh)
                    val drawWidth = bw * scale
                    val drawHeight = bh * scale
                    return Rect(
                        Offset((containerWidth - drawWidth) / 2f, (containerHeight - drawHeight) / 2f),
                        Size(drawWidth, drawHeight)
                    )
                }

                var dragIndex: Int? = null

                detectDragGestures(
                    onDragStart = { position ->
                        val rect = fitRect()
                        if (rect.width <= 0f) return@detectDragGestures
                        val screenPoints = currentCorners.map {
                            Offset(rect.left + it.x * rect.width, rect.top + it.y * rect.height)
                        }
                        val nearest = screenPoints.indices.minByOrNull {
                            (screenPoints[it] - position).getDistance()
                        }
                        val distance = nearest?.let {
                            (screenPoints[it] - position).getDistance()
                        } ?: Float.MAX_VALUE
                        dragIndex = if (distance <= touchRadiusPx) nearest else null
                        activeCorner = dragIndex
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val index = dragIndex ?: return@detectDragGestures
                        val rect = fitRect()
                        if (rect.width <= 0f || rect.height <= 0f) return@detectDragGestures
                        val updated = currentCorners.toMutableList()
                        if (index !in updated.indices) return@detectDragGestures
                        val point = updated[index]
                        val target = Offset(
                            point.x + dragAmount.x / rect.width,
                            point.y + dragAmount.y / rect.height
                        )
                        // 单点独立拖动，但由几何约束保证框始终是一个合法的凸四边形。
                        updated[index] = CropGeometry.constrain(currentCorners, index, target)
                        currentOnChange(updated)
                    },
                    onDragEnd = {
                        dragIndex = null
                        activeCorner = null
                    },
                    onDragCancel = {
                        dragIndex = null
                        activeCorner = null
                    }
                )
            }
    ) {
        val scale = min(size.width / bw, size.height / bh)
        val drawWidth = bw * scale
        val drawHeight = bh * scale
        val left = (size.width - drawWidth) / 2f
        val top = (size.height - drawHeight) / 2f

        val screenPoints = corners.map {
            Offset(left + it.x * drawWidth, top + it.y * drawHeight)
        }

        val quadPath = Path().apply {
            moveTo(screenPoints[0].x, screenPoints[0].y)
            lineTo(screenPoints[1].x, screenPoints[1].y)
            lineTo(screenPoints[2].x, screenPoints[2].y)
            lineTo(screenPoints[3].x, screenPoints[3].y)
            close()
        }

        val outerPath = Path().apply {
            addRect(Rect(left, top, left + drawWidth, top + drawHeight))
        }
        val scrim = Path.combine(PathOperation.Difference, outerPath, quadPath)
        drawPath(scrim, Color.Black.copy(alpha = 0.6f))

        val quadColor = if (CropGeometry.isValidQuad(corners)) {
            Color.White.copy(alpha = 0.95f)
        } else {
            Color(0xFFFF6B6B)
        }
        drawPath(
            quadPath,
            quadColor,
            style = Stroke(width = 1.5.dp.toPx())
        )

        val active = activeCorner
        if (active != null && active in screenPoints.indices) {
            // 拖动时显示水平/垂直参考线，帮助用户把边缘放正。
            val guide = screenPoints[active]
            val dash = PathEffect.dashPathEffect(
                floatArrayOf(10.dp.toPx(), 8.dp.toPx()),
                0f
            )
            drawLine(
                Color.White.copy(alpha = 0.30f),
                Offset(guide.x, top),
                Offset(guide.x, top + drawHeight),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
            drawLine(
                Color.White.copy(alpha = 0.30f),
                Offset(left, guide.y),
                Offset(left + drawWidth, guide.y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
        }

        screenPoints.forEach { point ->
            drawCircle(Color.Black.copy(alpha = 0.35f), 14.dp.toPx(), point)
            drawCircle(Color.White, 11.dp.toPx(), point)
            drawCircle(Color(0xFF2F6FED), 7.dp.toPx(), point)
        }

        if (active != null && active in screenPoints.indices) {
            val point = screenPoints[active]
            val loupeRadius = 54.dp.toPx()
            val loupeCenter = Offset(
                loupeRadius + 14.dp.toPx(),
                loupeRadius + 14.dp.toPx()
            )
            val zoom = 2.4f
            val sourceWidth = min(loupeRadius * 2f / zoom / scale, bw)
            val sourceHeight = min(loupeRadius * 2f / zoom / scale, bh)
            val sourceCenterX = (point.x - left) / scale
            val sourceCenterY = (point.y - top) / scale
            val sourceLeft = (sourceCenterX - sourceWidth / 2f).coerceIn(0f, bw - sourceWidth)
            val sourceTop = (sourceCenterY - sourceHeight / 2f).coerceIn(0f, bh - sourceHeight)

            val clip = Path().apply {
                addOval(
                    Rect(
                        loupeCenter - Offset(loupeRadius, loupeRadius),
                        Size(loupeRadius * 2f, loupeRadius * 2f)
                    )
                )
            }
            clipPath(clip) {
                drawImage(
                    image = imageBitmap,
                    srcOffset = IntOffset(sourceLeft.toInt(), sourceTop.toInt()),
                    srcSize = IntSize(
                        sourceWidth.toInt().coerceAtLeast(1),
                        sourceHeight.toInt().coerceAtLeast(1)
                    ),
                    dstOffset = IntOffset(
                        (loupeCenter.x - loupeRadius).toInt(),
                        (loupeCenter.y - loupeRadius).toInt()
                    ),
                    dstSize = IntSize(
                        (loupeRadius * 2f).toInt(),
                        (loupeRadius * 2f).toInt()
                    )
                )
            }
            drawCircle(
                Color.White,
                loupeRadius,
                loupeCenter,
                style = Stroke(width = 3.dp.toPx())
            )
            drawLine(
                Color.White.copy(alpha = 0.8f),
                Offset(loupeCenter.x - 10.dp.toPx(), loupeCenter.y),
                Offset(loupeCenter.x + 10.dp.toPx(), loupeCenter.y),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                Color.White.copy(alpha = 0.8f),
                Offset(loupeCenter.x, loupeCenter.y - 10.dp.toPx()),
                Offset(loupeCenter.x, loupeCenter.y + 10.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }
    }
}
