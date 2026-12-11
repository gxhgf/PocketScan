package com.pocketscan.app.ui.crop

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketscan.app.model.FilterMode
import com.pocketscan.app.model.PendingCapture
import com.pocketscan.app.model.Quad
import com.pocketscan.app.scanner.DocumentDetector
import com.pocketscan.app.scanner.ImageProcessor
import com.pocketscan.app.scanner.PerspectiveCorrector
import com.pocketscan.app.ui.theme.DarkSystemBars
import com.pocketscan.app.util.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

private enum class Phase { CROP, PREVIEW }
private val DarkBackground = Color(0xFF0E1013)
private val PanelBackground = Color(0xFF1A1D22)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropScreen(
    pending: PendingCapture?,
    onCancel: () -> Unit,
    onConfirm: (baseFile: File, pageFile: File, filter: FilterMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val maxDim = remember(context) { BitmapUtils.processingMaxDim(context) }

    DarkSystemBars()

    var phase by remember { mutableStateOf(Phase.CROP) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var corners by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var filter by remember { mutableStateOf(FilterMode.ENHANCE) }
    var autoStraighten by remember { mutableStateOf(true) }
    var warped by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pending?.file?.absolutePath) {
        val capture = pending ?: return@LaunchedEffect
        busy = true
        val loaded = withContext(Dispatchers.IO) {
            BitmapUtils.decodeSampled(capture.file, maxDim)
        }
        if (loaded == null) {
            error = "无法读取照片，请重新拍摄"
        } else {
            bitmap = loaded
            corners = capture.quad.points
        }
        busy = false
    }

    fun detectAgain() {
        val current = bitmap ?: return
        if (busy) return
        scope.launch {
            busy = true
            val detected = withContext(Dispatchers.Default) {
                DocumentDetector.detect(current) ?: Quad.FULL
            }
            corners = detected.points
            busy = false
        }
    }

    fun goPreview() {
        val current = bitmap ?: return
        if (busy || corners.size != 4) return
        scope.launch {
            busy = true
            try {
                val quad = Quad.fromPoints(corners)
                val warpedBitmap = withContext(Dispatchers.Default) {
                    PerspectiveCorrector.warp(current, quad, maxDim, autoStraighten)
                }
                bitmap = null
                val previewBitmap = withContext(Dispatchers.Default) {
                    ImageProcessor.apply(warpedBitmap, filter, 0)
                }
                warped = warpedBitmap
                preview = previewBitmap
                phase = Phase.PREVIEW
            } catch (t: Throwable) {
                Toast.makeText(
                    context,
                    "处理失败：${t.message ?: t.javaClass.simpleName}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                busy = false
            }
        }
    }

    fun chooseFilter(mode: FilterMode) {
        if (busy) return
        filter = mode
        val current = warped ?: return
        scope.launch {
            busy = true
            preview = withContext(Dispatchers.Default) {
                ImageProcessor.apply(current, mode, 0)
            }
            busy = false
        }
    }

    fun backToCrop() {
        phase = Phase.CROP
        warped = null
        preview = null
        val capture = pending ?: return
        if (bitmap == null) {
            scope.launch {
                busy = true
                bitmap = withContext(Dispatchers.IO) {
                    BitmapUtils.decodeSampled(capture.file, maxDim)
                }
                busy = false
            }
        }
    }

    fun confirm() {
        val warpedBitmap = warped ?: return
        val previewBitmap = preview ?: return
        if (busy) return
        scope.launch {
            busy = true
            try {
                val dir = File(context.cacheDir, "session").apply { mkdirs() }
                val suffix = "${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}"
                val baseFile = File(dir, "base_$suffix.png")
                val pageFile = File(dir, "page_$suffix.jpg")
                withContext(Dispatchers.IO) {
                    BitmapUtils.savePng(warpedBitmap, baseFile)
                    BitmapUtils.saveJpeg(previewBitmap, pageFile, 95)
                }
                onConfirm(baseFile, pageFile, filter)
            } catch (t: Throwable) {
                Toast.makeText(
                    context,
                    "保存失败：${t.message ?: t.javaClass.simpleName}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                busy = false
            }
        }
    }

    BackHandler {
        if (phase == Phase.PREVIEW) backToCrop() else onCancel()
    }

    Scaffold(
        containerColor = DarkBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(if (phase == Phase.CROP) "调整边缘" else "预览效果")
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (phase == Phase.PREVIEW) backToCrop() else onCancel()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (phase == Phase.CROP) {
                        TextButton(
                            onClick = ::detectAgain,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                        ) {
                            Text("重新检测")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                pending == null -> CenterMessage(
                    text = "照片已丢失，请重新拍摄",
                    actionText = "返回",
                    onAction = onCancel
                )

                error != null && bitmap == null -> CenterMessage(
                    text = error ?: "无法读取照片",
                    actionText = "重新拍摄",
                    onAction = onCancel
                )

                phase == Phase.CROP -> {
                    Column(Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            val current = bitmap
                            if (current != null) {
                                Image(
                                    bitmap = current.asImageBitmap(),
                                    contentDescription = "待裁剪照片",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                                CropOverlay(
                                    bitmap = current,
                                    corners = corners,
                                    onCornersChange = { corners = it },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.align(Alignment.Center),
                                    color = Color.White
                                )
                            }
                        }

                        Text(
                            "拖动四个圆点贴合文档四角，边框会自动保持平整",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 0.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = autoStraighten,
                                onCheckedChange = { autoStraighten = it },
                                enabled = !busy
                            )
                            Text(
                                "自动摆正",
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .navigationBarsPadding(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    corners = pending?.quad?.points ?: Quad.FULL.points
                                },
                                enabled = !busy,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color.White
                                ),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                            ) {
                                Text("自动检测")
                            }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = ::goPreview,
                                enabled = bitmap != null && corners.size == 4 && !busy
                            ) {
                                Text("下一步")
                            }
                        }
                    }
                }

                else -> {
                    Column(Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(PanelBackground)
                        ) {
                            val current = preview
                            if (current != null) {
                                Image(
                                    bitmap = current.asImageBitmap(),
                                    contentDescription = "处理结果预览",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.align(Alignment.Center),
                                    color = Color.White
                                )
                            }
                        }

                        Text(
                            "选择增强效果",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = filter == mode,
                                    onClick = { chooseFilter(mode) },
                                    label = { Text(mode.label) },
                                    enabled = !busy
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .navigationBarsPadding(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = ::backToCrop,
                                enabled = !busy,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color.White
                                ),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                            ) {
                                Text("上一步")
                            }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = ::confirm,
                                enabled = preview != null && !busy
                            ) {
                                Text("完成")
                            }
                        }
                    }
                }
            }

            if (busy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(
    text: String,
    actionText: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onAction) { Text(actionText) }
    }
}
