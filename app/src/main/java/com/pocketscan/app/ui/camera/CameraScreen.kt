package com.pocketscan.app.ui.camera

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pocketscan.app.model.Quad
import com.pocketscan.app.scanner.DocumentDetector
import com.pocketscan.app.ui.theme.DarkSystemBars
import com.pocketscan.app.util.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CameraScreen(
    onBack: () -> Unit,
    onCaptured: (File, Quad) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    DarkSystemBars()

    // 系统相机期间 App 可能被系统回收，用 rememberSaveable 保存临时文件路径，
    // 回来后仍能正确接上，不会重复拉起相机或丢失照片。
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // launched 用普通 remember：从裁剪页返回本页时会重建，从而重新拉起相机；
    // 进程被杀时由 pendingPath 仍保留来避免重复拉起。
    var launched by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingPath?.let { File(it) }
        if (!ok || file == null || !file.exists() || file.length() <= 0L) {
            file?.delete()
            pendingPath = null
            onBack()
            return@rememberLauncherForActivityResult
        }
        // 照片已拿到，清空 pendingPath，保证下次进入本页会重新拉起相机。
        pendingPath = null
        busy = true
        scope.launch {
            try {
                val quad = withContext(Dispatchers.Default) {
                    val bitmap = BitmapUtils.decodeSampled(file, 2200) ?: return@withContext null
                    val detected = DocumentDetector.detect(bitmap) ?: Quad.FULL
                    bitmap.recycle()
                    detected
                }
                if (quad == null) {
                    file.delete()
                    pendingPath = null
                    error = "无法读取照片，请重试"
                    busy = false
                    return@launch
                }
                onCaptured(file, quad)
            } catch (t: Throwable) {
                file.delete()
                pendingPath = null
                error = "处理照片失败：${t.message ?: t.javaClass.simpleName}"
                busy = false
            }
        }
    }

    fun launchSystemCamera() {
        error = null
        try {
            val dir = File(context.cacheDir, "session").apply { mkdirs() }
            val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            pendingPath = file.absolutePath
            launcher.launch(uri)
        } catch (t: ActivityNotFoundException) {
            error = "未找到系统相机应用"
        } catch (t: Throwable) {
            error = "无法打开系统相机：${t.message ?: t.javaClass.simpleName}"
        }
    }

    LaunchedEffect(Unit) {
        // pendingPath 非空说明进程被回收前已经有张照片在路上，等结果回来即可，
        // 不要再拉一次相机。
        if (!launched && pendingPath == null) {
            launched = true
            launchSystemCamera()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.size(16.dp))
                Text(
                    "正在读取照片…",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
            } else if (error != null) {
                Icon(
                    Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.size(16.dp))
                Text(
                    error ?: "拍照失败",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.size(20.dp))
                Button(onClick = { launchSystemCamera() }) { Text("重新拍照") }
                Spacer(Modifier.size(8.dp))
                TextButton(onClick = onBack) {
                    Text("返回", color = Color.White.copy(alpha = 0.75f))
                }
            } else {
                Icon(
                    Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.size(16.dp))
                Text(
                    "正在打开系统相机…",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "拍照后会自动返回并进入裁剪",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.size(20.dp))
                TextButton(onClick = onBack) {
                    Text("取消", color = Color.White.copy(alpha = 0.75f))
                }
            }
        }
    }
}
