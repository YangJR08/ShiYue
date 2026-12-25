package com.example.shiyue

import android.Manifest.permission.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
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
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import kotlinx.coroutines.*

@RequiresApi(35)
@Composable
internal fun ComponentActivity.SingleTrial(close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val probe = remember { TrashProbe(applicationContext) }
    val trial = remember { OneTrial(applicationContext) }
    var page by remember { mutableStateOf<ReviewPage?>(null) }
    var confirmed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("正在核对上次回执…") }
    var epoch by remember { mutableIntStateOf(0) }
    val instructions = "已授权 F 和 V 可直接点只读核对。仅测试一张照片 F，视频 V 保留。"
    val blocked = "权限不符。请在应用设置中仅允许选中的照片和视频，勿授予全部访问。"

    fun reset(text: String) {
        page = null
        confirmed = false
        message = text
    }

    LaunchedEffect(Unit) {
        val last = withContext(Dispatchers.IO) { trial.result() }
        locked = last != null
        message = last?.label ?: instructions
        busy = false
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                epoch++
                if (!locked && page != null) reset("已离开复查页，请重新核对")
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    fun loadReview() {
        if (!busy && !locked) {
            busy = true
            val started = epoch
            scope.launch {
                try {
                    lifecycle.withResumed { check(started == epoch) }
                    val snapshot = probe.review()
                    check(started == epoch && lifecycle.currentState == Lifecycle.State.RESUMED)
                    check(currentAccess() == Access.SELECTED)
                    page = snapshot
                    message = "请核对两项。只按你选择的照片 F 提交，不按时间筛选，即使它是最新照片。目标不符请取消。"
                } catch (e: CancellationException) { throw e }
                catch (_: SecurityException) { reset(blocked) }
                catch (e: PairCountError) { reset(e.hint) }
                catch (_: IllegalArgumentException) { reset("媒体类型、标识或预览无法读取，未提交") }
                catch (_: Exception) { reset("未核实媒体身份或预览，已停止") }
                finally { busy = false }
            }
        }
    }

    val grant = rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
        busy = false
        reset(when {
            currentAccess() == Access.FULL -> blocked
            result[READ_MEDIA_VISUAL_USER_SELECTED] != true -> "未完成授权，未提交"
            else -> "正在只读核对照片 F 和视频 V…"
        })
        if (result[READ_MEDIA_VISUAL_USER_SELECTED] == true && currentAccess() == Access.SELECTED) {
            loadReview()
        }
    }
    val system = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        val outcome = receipt(result.resultCode,
            result.data?.hasExtra(StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION) == true)
        locked = true
        reset(outcome.label)
        lifecycleScope.launch(Dispatchers.IO) { trial.finish(outcome) }
    }

    BackHandler { if (!busy || !locked) close() }
    Text("单张回收站测试 · 本机仅一次", style = MaterialTheme.typography.titleLarge)
    Text("可能同步移除小米云相册和同账号同步设备上的 F。仅限已核对的测试样本。系统弹窗若不是一张指定照片，请取消。")
    Text(message)
    val reviewed = page
    if (!locked && !busy && reviewed == null) {
        OutlinedButton(onClick = {
            if (!busy && !locked) {
                if (currentAccess() == Access.FULL) reset(blocked)
                else try {
                    busy = true
                    grant.launch(arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO,
                        READ_MEDIA_VISUAL_USER_SELECTED))
                } catch (_: Exception) {
                    busy = false
                    reset("无法启动授权，未提交")
                }
            }
        }) { Text("重新选择照片 F 和视频 V（部分授权）") }
        Button(onClick = { loadReview() }) { Text("只读核对照片 F 和视频 V") }
    }
    if (reviewed != null && !locked && !busy) {
        reviewed.previews.forEachIndexed { i, sample ->
            val label = if (i == 0) "待移入回收站 · 测试照片 F" else "仅核对，保留视频 V"
            Text(label)
            Image(sample.bitmap.asImageBitmap(), label, Modifier.size(176.dp))
        }
        if (!confirmed) {
            OutlinedButton(onClick = { if (page === reviewed) confirmed = true }) {
                Text("已核对，仅允许移入回收站的是照片 F")
            }
        } else {
            Button(onClick = {
                if (confirmed && !busy && !locked && page === reviewed) {
                    busy = true
                    val started = epoch
                    scope.launch {
                        try {
                            val request = probe.prepare(reviewed.review, confirmed)
                            fun active() = started == epoch && page === reviewed && confirmed &&
                                currentAccess() == Access.SELECTED &&
                                lifecycle.currentState == Lifecycle.State.RESUMED
                            check(active())
                            locked = true
                            check(withContext(Dispatchers.IO) { trial.reserve() })
                            check(active())
                            reset(Receipt.UNKNOWN.label)
                            system.launch(request)
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) {
                            reset(if (locked) Receipt.UNKNOWN.label else "提交前复核失败，未提交")
                        } finally { busy = false }
                    }
                }
            }) { Text("仅将 F 一张交给系统确认") }
        }
    }
    if (!busy) OutlinedButton(onClick = close) {
        Text(if (locked) "返回首页" else "取消本轮")
    }
}
