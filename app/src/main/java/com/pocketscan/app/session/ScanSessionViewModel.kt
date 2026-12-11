package com.pocketscan.app.session

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketscan.app.model.FilterMode
import com.pocketscan.app.model.PendingCapture
import com.pocketscan.app.model.Quad
import com.pocketscan.app.model.ScannedPage
import com.pocketscan.app.scanner.ImageProcessor
import com.pocketscan.app.util.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 一次扫描会话：待处理照片 + 已添加的页面。
 * 页面文件都在 cacheDir/session 下，导出或清空时删除。
 */
class ScanSessionViewModel(app: Application) : AndroidViewModel(app) {

    var pages by mutableStateOf<List<ScannedPage>>(emptyList())
        private set

    var pending by mutableStateOf<PendingCapture?>(null)
        private set

    var processing by mutableStateOf(false)
        private set

    fun setPending(file: File, quad: Quad) {
        pending = PendingCapture(file, quad)
    }

    fun clearPending() {
        pending?.file?.delete()
        pending = null
    }

    fun addPage(baseFile: File, pageFile: File, filter: FilterMode) {
        val page = ScannedPage(
            id = baseFile.nameWithoutExtension,
            baseFile = baseFile,
            pageFile = pageFile,
            filter = filter
        )
        pages = pages + page
        pending?.file?.delete()
        pending = null
    }

    fun removePage(id: String) {
        val page = pages.find { it.id == id } ?: return
        pages = pages.filterNot { it.id == id }
        page.baseFile.delete()
        page.pageFile.delete()
    }

    fun clear() {
        pages.forEach {
            it.baseFile.delete()
            it.pageFile.delete()
        }
        pages = emptyList()
        pending?.file?.delete()
        pending = null
    }

    /**
     * 修改某页的滤镜或旋转角度，并从无损 base 图重新渲染 page 图。
     */
    fun applyPage(id: String, filter: FilterMode? = null, rotateBy: Int = 0) {
        if (processing) return
        val page = pages.find { it.id == id } ?: return
        val newFilter = filter ?: page.filter
        val newRotation = (((page.rotation + rotateBy) % 360) + 360) % 360
        if (newFilter == page.filter && newRotation == page.rotation) return

        viewModelScope.launch {
            processing = true
            try {
                val ok = withContext(Dispatchers.Default) {
                    val maxDim = BitmapUtils.processingMaxDim(getApplication())
                    val base = BitmapUtils.decodeSampled(page.baseFile, maxDim)
                        ?: return@withContext false
                    val out = ImageProcessor.apply(base, newFilter, newRotation)
                    BitmapUtils.saveJpeg(out, page.pageFile, 95)
                    base.recycle()
                    out.recycle()
                    true
                }
                if (ok) {
                    pages = pages.map {
                        if (it.id == id) it.copy(filter = newFilter, rotation = newRotation) else it
                    }
                }
            } finally {
                processing = false
            }
        }
    }
}
