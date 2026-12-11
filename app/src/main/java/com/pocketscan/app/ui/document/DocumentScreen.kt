package com.pocketscan.app.ui.document

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.pocketscan.app.data.PdfExporter
import com.pocketscan.app.model.FilterMode
import com.pocketscan.app.model.ScannedPage
import com.pocketscan.app.session.ScanSessionViewModel
import com.pocketscan.app.util.ShareUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScreen(
    session: ScanSessionViewModel,
    onBack: () -> Unit,
    onAddPage: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var exporting by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<ScannedPage?>(null) }
    var filterTarget by remember { mutableStateOf<ScannedPage?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var marginPercent by rememberSaveable { mutableIntStateOf(3) }

    fun export(share: Boolean) {
        if (session.pages.isEmpty() || exporting || session.processing) return
        scope.launch {
            exporting = true
            try {
                val file = withContext(Dispatchers.IO) {
                    PdfExporter.export(context, session.pages, marginPercent)
                }
                if (share) {
                    ShareUtils.sharePdf(context, file)
                } else {
                    exportedFile = file
                }
            } catch (t: Throwable) {
                snackbar.showSnackbar("导出失败：${t.message ?: t.javaClass.simpleName}")
            } finally {
                exporting = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("扫描文档")
                        Text(
                            "${session.pages.size} 页",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { export(false) },
                        enabled = session.pages.isNotEmpty() && !exporting && !session.processing
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "导出 PDF")
                    }
                    IconButton(
                        onClick = { export(true) },
                        enabled = session.pages.isNotEmpty() && !exporting && !session.processing
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "导出并分享")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onAddPage,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("添加页面")
                    }
                    if (session.pages.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {
                            marginPercent = when (marginPercent) {
                                0 -> 3
                                3 -> 5
                                else -> 0
                            }
                        }) {
                            Text(if (marginPercent == 0) "边距 无" else "边距 $marginPercent%")
                        }
                        TextButton(onClick = { confirmClear = true }) { Text("清空") }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (session.pages.isEmpty()) {
                EmptyPages(onAddPage = onAddPage)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(session.pages, key = { _, page -> page.id }) { index, page ->
                        PageCard(
                            index = index,
                            page = page,
                            onClick = { filterTarget = page },
                            onRotate = { session.applyPage(page.id, rotateBy = 90) },
                            onDelete = { deleteTarget = page }
                        )
                    }
                }
            }

            if (session.processing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                )
            }

            if (exporting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        Text("正在生成 PDF…", color = Color.White)
                    }
                }
            }
        }
    }

    deleteTarget?.let { page ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除这一页？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    session.removePage(page.id)
                    deleteTarget = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            }
        )
    }

    filterTarget?.let { page ->
        AlertDialog(
            onDismissRequest = { filterTarget = null },
            title = { Text("页面效果") },
            text = {
                Column {
                    FilterMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    session.applyPage(page.id, filter = mode)
                                    filterTarget = null
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = page.filter == mode,
                                onClick = null
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(mode.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { filterTarget = null }) { Text("关闭") }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空所有页面？") },
            text = { Text("当前 ${session.pages.size} 页尚未导出的内容将被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    session.clear()
                    confirmClear = false
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            }
        )
    }

    exportedFile?.let { file ->
        AlertDialog(
            onDismissRequest = { exportedFile = null },
            title = { Text("PDF 已导出") },
            text = {
                Column {
                    Text(file.name, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "已保存到应用文档目录。可以直接分享，或复制一份到系统“下载/PocketScan”。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ok = ShareUtils.saveToDownloads(context, file)
                    exportedFile = null
                    scope.launch {
                        snackbar.showSnackbar(
                            if (ok) "已保存到 下载/PocketScan"
                            else "Android 9 及以下请直接分享保存"
                        )
                    }
                }) { Text("保存到下载") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        exportedFile = null
                        ShareUtils.sharePdf(context, file)
                    }) { Text("分享") }
                    TextButton(onClick = { exportedFile = null }) { Text("关闭") }
                }
            }
        )
    }
}

@Composable
private fun PageCard(
    index: Int,
    page: ScannedPage,
    onClick: () -> Unit,
    onRotate: () -> Unit,
    onDelete: () -> Unit
) {
    Card {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onClick)
            ) {
                AsyncImage(
                    model = page.pageFile,
                    contentDescription = "第 ${index + 1} 页",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        "${index + 1}",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    page.filter.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onRotate, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.RotateRight,
                        contentDescription = "旋转",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "删除",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyPages(onAddPage: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.DocumentScanner,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text("还没有页面", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "点击下方“添加页面”开始扫描。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAddPage) { Text("开始扫描") }
    }
}
