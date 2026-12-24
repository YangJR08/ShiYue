package com.example.shiyue

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import com.example.shiyue.ui.theme.ShiYueTheme

internal fun title(key:String) = if (key.length==7) key.take(4)+"年"+key.takeLast(2).trimStart('0')+"月" else key.ifBlank { "拾月" }

class HomeActivity: ComponentActivity() {
    private val model by viewModels<Organizer>()
    override fun onResume() {
        super.onResume()
        model.refresh()
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        setContent { ShiYueTheme { Surface(Modifier.fillMaxSize()) { Home(model) } } }
    }
    @Composable private fun Home(m:Organizer) {
        val grant = rememberLauncherForActivityResult(RequestMultiplePermissions()) { m.refresh() }
        val system = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
            m.settle(receipt(it.resultCode,it.data?.hasExtra(StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION)==true))
        }
        val ask = { grant.launch(permissions()) }
        val settings = { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName"))) }
        var confirm by remember { mutableStateOf<Boolean?>(null) }
        var resolve by remember { mutableStateOf(false) }
        val list = m.groups[m.month].orEmpty()
        val marked = remember(m.marks){m.marks.toHashSet()}
        val review = remember(list,marked){ list.filter { it.key in marked } }
        val visible = remember(list,marked){ list.filterNot { it.key in marked } }
        var picked by remember(m.month,m.page,m.groups) { mutableStateOf(setOf<String>()) }
        fun back() {
            when {
                picked.isNotEmpty() -> picked = emptySet()
                m.page=="detail" -> m.page="grid"
                else -> { m.page="grid"; if (m.month !in m.groups) m.random() }
            }
        }
        BackHandler(m.page!="grid" || picked.isNotEmpty() || m.busy) { if (!m.busy) back() }
        LaunchedEffect(m.message) {
            if (m.message.isNotBlank()) {
                android.widget.Toast.makeText(this@HomeActivity,m.message,android.widget.Toast.LENGTH_LONG).show()
                m.message=""
            }
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (m.busy) {
                Center { CircularProgressIndicator(); Text(if (m.pending.isEmpty()) "正在核对本机媒体…" else "等待系统结果…") }
                return@Column
            }
            if (m.mask==0 || m.failed) {
                Center {
                    Text("拾月",fontSize=38.sp,fontWeight=FontWeight.Bold)
                    Text(if (m.failed) "媒体读取失败，进度已保留" else "每次整理一个月，照片和视频由你决定去留。")
                    Text("仅访问你授权的本机媒体。标记不会删除原件。")
                    Button(onClick={ if (m.failed) m.refresh() else ask() }) { Text(if (m.failed) "重试" else "选择访问范围") }
                    TextButton(onClick=settings) { Text("系统设置") }
                }
                return@Column
            }
            if (m.pending.isNotEmpty()) {
                TextButton(onClick={ resolve=true }) { Text("上次请求有 ${m.pending.size} 项需要核对 ›",color=MaterialTheme.colorScheme.error) }
            }
            if (m.page=="detail" && visible.isEmpty()) LaunchedEffect(Unit) { m.page="grid" }
            if (m.page=="detail" && visible.isNotEmpty()) {
                Viewer(m,visible) { back() }
                return@Column
            }
            val isReview = m.page=="review"
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                if (m.page!="grid" || picked.isNotEmpty()) TextButton(onClick={back()}) { Text("返回") }
                Text(when {
                    picked.isNotEmpty() -> "已选 ${picked.size}"
                    isReview -> "待删除 · ${review.size}"
                    m.page=="overview" -> "月份总览"
                    m.page=="settings" -> "整理范围"
                    else -> title(m.month)+" ⌄"
                },Modifier.weight(1f).clickable(enabled=m.page=="grid" && picked.isEmpty()){m.page="overview"}.padding(6.dp),
                    fontSize=26.sp,fontWeight=FontWeight.SemiBold)
                if (m.page=="grid" && picked.isEmpty()) TextButton(onClick={m.page="settings"}) { Text("设置") }
            }
            if (m.page=="overview") { Overview(m); return@Column }
            if (m.page=="settings") { Options(m,ask,settings); return@Column }
            val count = list.count { it.video }
            if (m.month.isNotBlank()) Text(if (isReview) "本月共 ${list.size} 项 · 点按移出 · "+Formatter.formatFileSize(this@HomeActivity,review.sumOf{it.row.size})
                else "${list.size-count} 张照片  ·  $count 个视频  ·  "+(if (completeScope(m.mask)) "本机可读" else "部分授权"),
                Modifier.padding(start=18.dp,bottom=10.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
            val entries = if (isReview) review else visible
            val readonly = m.month in m.done || m.pending.isNotEmpty()
            Box(Modifier.weight(1f)) {
                if (entries.isEmpty()) Center {
                    Text(when {
                        isReview -> "清单已空"
                        review.isNotEmpty() -> "本月内容均已标记"
                        m.groups.isEmpty() -> "当前范围没有可用媒体"
                        else -> "已完成所有可见月份"
                    })
                    if (!isReview && m.groups.isEmpty()) Button(onClick=ask){Text("调整可见范围")}
                    if (!isReview) TextButton(onClick={m.page=if (review.isNotEmpty()) "review" else "overview"}) {
                        Text(if (review.isEmpty()) "月份总览" else "查看待删除")
                    }
                } else key(m.month,isReview) {
                    Gallery(entries,picked,m,isReview,{ item ->
                        when {
                            isReview -> m.unmark(item.key)
                            picked.isNotEmpty() -> picked=if (item.key in picked) picked-item.key else picked+item.key
                            else -> { m.focus = item.key; m.page="detail" }
                        }
                    },{ if (!readonly && !isReview) picked=picked+it.key })
                }
            }
            Surface(shape=RoundedCornerShape(28.dp),tonalElevation=5.dp,modifier=Modifier.fillMaxWidth().padding(10.dp)) {
                Row(Modifier.padding(5.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                    when {
                        picked.isNotEmpty() -> Button(onClick={ m.mark(visible.filter { it.key in picked }); picked=emptySet() }) { Text("标记待删除 · ${picked.size}") }
                        m.month in m.done -> Button(onClick={m.reopen()}) { Text("重新开启本月") }
                        isReview -> {
                            TextButton(onClick={confirm=false},enabled=review.isNotEmpty() && !readonly) { Text("仅删除") }
                            Button(onClick={confirm=true},enabled=!readonly) { Text("完成本月") }
                        }
                        else -> {
                            TextButton(onClick={m.random()}) { Text("换一月") }
                            if (review.isNotEmpty()) TextButton(onClick={m.undo()}) { Text("撤销") }
                            TextButton(onClick={m.page="review"},enabled=review.isNotEmpty()) { Text("待删除 ${review.size}") }
                            Button(onClick={if (review.isEmpty()) confirm=true else m.page="review"},enabled=list.isNotEmpty() && !readonly) { Text("完成") }
                        }
                    }
                }
            }
        }
        if (resolve && !m.busy) AlertDialog(onDismissRequest={resolve=false},title={Text("请先核对系统相册与回收站")},
            text={Text("不可见不代表已删除。确认后仅清除这批未决标记，不删除、不重试、不完成月份。仍需处理的项目请重新选择。")},
            confirmButton={TextButton(onClick={resolve=false;m.acknowledge()}){Text("已人工核对")}},
            dismissButton={TextButton(onClick={resolve=false}){Text("稍后")}})
        confirm?.let { finish ->
            val frozen = remember { review }
            val reviewedMonth = remember { m.month }
            val reviewedList = remember { list }
            val reviewedMask = remember { m.mask }
            val n = frozen.size
            val action = if (n==0) "完成本月" else if (finish) "删除 $n 项并完成本月" else "删除选中的 $n 项"
            AlertDialog(onDismissRequest={confirm=null},title={Text(action)},
                text={Text("${title(m.month)} 共 ${list.size} 项 · "+Formatter.formatFileSize(this@HomeActivity,frozen.sumOf { it.row.size })+
                    when { n>2000 -> "\n请先将清单缩小到 2000 项以内。"
                        n==0 -> "\n只更新整理进度。"
                        else -> "\n将请求系统移入回收站。已同步内容可能从云端和其他设备一并移除，空间不一定立即释放。"
                    })},
                confirmButton={TextButton(enabled=n<=2000 && frozen==review && !m.busy && reviewedMonth==m.month && unchanged(reviewedList,list,reviewedMask,m.mask),onClick={
                    confirm=null
                    m.submit(frozen,finish) {
                        check(lifecycle.currentState==Lifecycle.State.RESUMED)
                        system.launch(it)
                    }
                }) { Text(action,color=MaterialTheme.colorScheme.error) }},
                dismissButton={TextButton(onClick={confirm=null}){Text("返回复查")}})
        }
    }
}

@Composable internal fun Center(body:@Composable ColumnScope.()->Unit) {
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        Column(Modifier.padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp),content=body)
    }
}

@Composable private fun Overview(m:Organizer) {
    val keys=(m.groups.keys+m.done+m.started).sortedDescending()
    val total=m.groups.size
    val complete=m.groups.keys.count {it in m.done}
    Text("当前范围  $complete / $total  个月已完成",Modifier.padding(18.dp))
    LazyColumn {
        keys.groupBy {it.take(4)}.forEach { (year,months) ->
            item { Text(if (year.toIntOrNull()!=null) year+" 年" else "其他",Modifier.padding(16.dp),fontWeight=FontWeight.Bold) }
            items(months) { k ->
                val status=when(k) {
                    !in m.groups -> "空月"
                    in m.done -> "已完成"
                    in m.fresh -> "有新增"
                    in m.started -> "清理中"
                    else -> "未开始"
                }
                ListItem(headlineContent={Text(title(k))},supportingContent={Text("${m.groups[k]?.size ?: 0} 项")},
                    trailingContent={Text(status)},modifier=Modifier.clickable(enabled=k in m.groups){m.open(k)})
            }
        }
    }
}

@Composable private fun Options(m:Organizer,ask:()->Unit,settings:()->Unit) {
    val albums=remember(m.all){m.all.distinctBy {it.album}.sortedBy {it.name}}
    LazyColumn {
        item {
            Text("网格长按多选，大图横滑标记，上下滑动浏览。所有删除都需复查。",Modifier.padding(16.dp))
            Text("整理进度仅保存在本机。开启小米云相册同步后，删除操作可能同步到云端和其他设备。",Modifier.padding(horizontal=16.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (completeScope(m.mask)) "本机媒体访问" else "仅统计已授权媒体",Modifier.padding(16.dp))
            Row { TextButton(onClick=ask){Text("调整授权")}; TextButton(onClick=settings){Text("系统设置")}; TextButton(onClick={m.refresh()}){Text("刷新")} }
            ListItem(headlineContent={Text("包含视频")},trailingContent={Switch(m.videos,{m.configure(m.excluded,it)})})
            Text("关闭相册或视频会移除相应的待删标记。",Modifier.padding(16.dp))
        }
        items(albums,key={it.album}) { a ->
            ListItem(headlineContent={Text(a.name)},supportingContent={Text(a.album)}, trailingContent={
                Switch(a.album !in m.excluded,{m.configure(if (it) m.excluded-a.album else m.excluded+a.album,m.videos)})
            })
        }
    }
}
