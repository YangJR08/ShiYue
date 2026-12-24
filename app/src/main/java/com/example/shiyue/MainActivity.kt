package com.example.shiyue

import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.example.shiyue.ui.theme.ShiYueTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ShiYueTheme {
                Scaffold { padding ->
                    if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                        ProbePage(Modifier.padding(padding))
                    } else Text("验证功能仅限调试版", Modifier.padding(padding))
                }
            }
        }
    }

    @Composable
    private fun ProbePage(modifier: Modifier) {
        val scope = rememberCoroutineScope()
        var photo by remember { mutableStateOf<PreviewItem?>(null) }
        var video by remember { mutableStateOf<PreviewItem?>(null) }
        var single by rememberSaveable { mutableStateOf(false) }
        var partial by remember { mutableStateOf(false) }
        var pickingVideo by rememberSaveable { mutableStateOf(false) }
        var usingFiles by rememberSaveable { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("请选择专用样本") }

        fun cancelBatch() {
            photo = null
            video = null
            message = "本轮已取消，预览已清空"
        }

        fun acceptSelection(uri: Uri?) {
            val isVideo = pickingVideo
            busy = false
            if (uri == null) {
                message = "已取消选择"
            } else if (isVideo && photo == null) {
                message = "页面已重建，请重新选择照片"
            } else {
                busy = true
                message = "正在读取预览…"
                scope.launch {
                    try {
                        val bitmap = contentResolver.preview(uri, isVideo)
                        val check = inspectLocal(uri, isVideo)
                        val route = if (usingFiles) "文件" else "照片选择器"
                        val item = PreviewItem(bitmap, uri, isVideo,
                            LocalCheck("$route · ${check.label}", check.row))
                        if (isVideo) video = item else photo = item
                        message = if (isVideo) "两项已预览，可复核或取消" else "照片已读取，请选择视频"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: SecurityException) {
                        message = "读取授权不可用，请重新选择"
                    } catch (_: IllegalArgumentException) {
                        message = "无法核实媒体类型或取得画面，请重选本机样本"
                    } catch (_: Exception) {
                        message = "预览解码失败，请检查样本是否可在本机打开"
                    } finally {
                        busy = false
                    }
                }
            }
        }

        val picker = rememberLauncherForActivityResult(PickVisualMedia()) { acceptSelection(it) }
        val documents = rememberLauncherForActivityResult(OpenDocument()) { acceptSelection(it) }

        fun choose(fromFiles: Boolean) {
            if (busy) return
            usingFiles = fromFiles
            pickingVideo = photo != null
            busy = true
            try {
                if (fromFiles) {
                    documents.launch(arrayOf(if (pickingVideo) "video/*" else "image/*"))
                } else {
                    picker.launch(PickVisualMediaRequest(
                        if (pickingVideo) PickVisualMedia.VideoOnly else PickVisualMedia.ImageOnly
                    ))
                }
            } catch (_: Exception) {
                busy = false
                message = "无法启动系统选择器"
            }
        }

        BackHandler(photo != null && !busy) { cancelBatch() }
        Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("P0 · 小米同步验证", style = MaterialTheme.typography.headlineSmall)
            if (android.os.Build.VERSION.SDK_INT >= 35 && photo == null && !busy) {
                if (single) {
                    SingleTrial {
                        single = false
                        message = "已退出单张测试，未自动重试"
                    }
                    return@Column
                }
                if (partial) {
                    SelectedProbe {
                        partial = false
                        cancelBatch()
                    }
                    return@Column
                }
                var summary by remember { mutableStateOf("") }
                LaunchedEffect(Unit) {
                    if (currentAccess() == Access.SELECTED) {
                        summary = try { grantCounts().hint }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { "无法统计部分授权，请检查权限" }
                    }
                }
                if (summary.isNotEmpty()) Text(summary)
                OutlinedButton(onClick = { single = true }) { Text("单张回收站测试 · 复查 F") }
                Button(onClick = { partial = true }) { Text("部分授权验证（只读）") }
            }
            Text("以下为只读来源诊断，单张测试请使用上方独立入口。")
            Text(message)
            photo?.let { Text("照片 F · ${it.check.label}") }
            video?.let { Text("视频 V · ${it.check.label}") }
            if (!busy && video == null) {
                Button(onClick = { choose(false) }) {
                    Text(if (photo == null) "选择照片 F" else "选择视频 V")
                }
                OutlinedButton(onClick = { choose(true) }) {
                    Text(if (photo == null) "从文件选择照片 F" else "从文件选择视频 V")
                }
            }
            if (photo != null && !busy) {
                OutlinedButton(onClick = { cancelBatch() }) { Text("取消本轮") }
            }
            val batch = listOfNotNull(photo, video)
            if (!busy && batch.size == 2 && batch.all { it.check.row != null }) {
                Button(onClick = {
                    if (!busy && photo === batch[0] && video === batch[1]) {
                        busy = true
                        scope.launch {
                            try {
                                message = batch.map { item ->
                                    val current = inspectLocal(item.source, item.video)
                                    val label = if (item.video) "V" else "F"
                                    "$label · " + compareRows(item.check.row, current.row)
                                }.joinToString("\n")
                            } finally {
                                busy = false
                            }
                        }
                    }
                }) { Text("只读复核两项") }
            }
            listOf("照片 F" to photo, "视频 V" to video).forEach { (label, item) ->
                if (item != null) {
                    Image(item.bitmap.asImageBitmap(), label, Modifier.size(112.dp))
                }
            }
        }
    }
}
