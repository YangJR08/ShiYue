package com.example.shiyue

import android.Manifest.permission.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@RequiresApi(35)
@Composable
internal fun ComponentActivity.SelectedProbe(close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var pair by remember { mutableStateOf(emptyList<PreviewItem>()) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("点下方授权，在系统弹窗中选择部分访问。") }
    val blocked = "检测到全部照片或视频权限，已停止。请在应用设置中撤销后重试。"

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && pair.isNotEmpty()) {
                pair = emptyList()
                ready = false
                message = "离开页面后预览已清空"
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val request = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        busy = false
        ready = false
        message = when {
            currentAccess() == Access.FULL -> blocked
            result[READ_MEDIA_VISUAL_USER_SELECTED] != true || currentAccess() != Access.SELECTED ->
                "已取消或未取得部分授权，未查询"
            else -> {
                ready = true
                "部分访问已开启。仅当刚才只选了 F 和 V 时，才点核对。"
            }
        }
    }
    BackHandler { close() }
    Text("只读核对 · 仅选照片 F 和视频 V")
    Text("不要选对照 C 或私人媒体。若没有部分访问选项，请取消。退出本轮不会撤销系统授权。")
    Text(message)
    if (!busy && !ready && pair.isEmpty()) {
        Button(onClick = {
            if (!busy) {
                if (currentAccess() == Access.FULL) message = blocked
                else try {
                    busy = true
                    request.launch(arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO,
                        READ_MEDIA_VISUAL_USER_SELECTED))
                } catch (_: Exception) {
                    busy = false
                    message = "无法打开系统授权"
                }
            }
        }) { Text("申请部分访问") }
    }
    if (!busy && ready && pair.isEmpty()) {
        Button(onClick = {
            if (!busy && ready) {
                busy = true
                ready = false
                message = "正在核对最近授权的两项…"
                scope.launch {
                    try {
                        val items = selectedPair()
                        check(lifecycle.currentState == Lifecycle.State.RESUMED)
                        if (currentAccess() != Access.SELECTED) throw SecurityException()
                        pair = items
                        message = "两项本机记录前后读取一致，请核对缩略图"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: SecurityException) {
                        message = "部分权限不可用，核对停止"
                    } catch (e: PairCountError) {
                        message = e.hint
                    } catch (_: IllegalArgumentException) {
                        message = "媒体类型、标识或预览无法读取，未提交"
                    } catch (_: IllegalStateException) {
                        message = "本机记录不可核实或已变化，未保留预览"
                    } catch (_: Exception) {
                        message = "查询或预览失败，未保留预览"
                    } finally {
                        busy = false
                    }
                }
            }
        }) { Text("只读核对 F 和 V") }
    }
    OutlinedButton(onClick = close) { Text("取消本轮") }
    pair.forEach { item ->
        val label = if (item.video) "视频 V" else "照片 F"
        Text(label)
        Image(item.bitmap.asImageBitmap(), label, Modifier.size(120.dp))
    }
}
