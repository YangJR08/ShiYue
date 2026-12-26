package com.example.shiyue

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.selection.toggleable
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import com.example.shiyue.ui.theme.ShiYueTheme

internal fun title(key:String) = if (key.length==7) key.take(4)+"年"+key.takeLast(2).trimStart('0')+"月" else key.ifBlank { "拾月" }

class HomeActivity: ComponentActivity() {
    private val model by viewModels<Organizer>()
    override fun onResume() {
        super.onResume()
        model.refresh(resuming=true)
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced=false
        window.isStatusBarContrastEnforced=false
        setContent {
            ShiYueTheme {
                val dark=isSystemInDarkTheme() || model.page=="detail"
                SideEffect {
                    val controller=androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                    controller.isAppearanceLightStatusBars=!dark
                    controller.isAppearanceLightNavigationBars=!dark
                }
                val frames=remember(model.mask,model.busy && !model.warmResume) { Frames() }
                CompositionLocalProvider(LocalFrames provides frames) {
                    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface) { Home(model) }
                }
            }
        }
    }
    @Composable private fun Home(m:Organizer) {
        val grant = rememberLauncherForActivityResult(RequestMultiplePermissions()) { m.refresh() }
        val system = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
            m.settle(receipt(it.resultCode,it.data?.hasExtra(StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION)==true))
        }
        val restoreSystem=rememberLauncherForActivityResult(StartIntentSenderForResult()) {
            m.restoreResult(receipt(it.resultCode,it.data?.hasExtra(StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION)==true))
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
                m.page=="trash" -> m.page="settings"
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
        val detail=m.page=="detail" && visible.isNotEmpty() && (!m.busy || m.warmResume) && !m.failed && m.mask!=0
        var entry by remember { mutableStateOf("") }
        var target by remember(m.focus) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        val secondary=m.page in setOf("settings","overview","review","trash") && (!m.busy || m.refreshing) && !m.failed && m.mask!=0
        @Composable fun Page(page:String,exit:()->Unit) {
        Column(Modifier.fillMaxSize().then(if(detail || (secondary && page=="grid")) Modifier.clearAndSetSemantics {} else Modifier)) {
            if (m.busy && !m.refreshing) {
                Center { CircularProgressIndicator(); Text(when {
                    m.restoring -> "正在请求恢复…"
                    m.batch.isNotEmpty() -> "等待系统确认…"
                    else -> "正在加载照片和视频…"
                }) }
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

            if (page=="trash") {
                TrashPage(m,exit) { item -> m.restore(item) { request ->
                    check(lifecycle.currentState==Lifecycle.State.RESUMED)
                    restoreSystem.launch(request)
                } }
                return@Column
            }
            if (page=="settings") { Options(m,ask,settings) { exit() }; return@Column }
            val isReview = page=="review"
            Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                if ((!detail && page!="grid") || picked.isNotEmpty()) Tool(Glyph.Back,bg=MaterialTheme.colorScheme.surfaceContainer) { exit() }
                Text(when {
                    picked.isNotEmpty() -> "已选 ${picked.size}"
                    isReview -> "待删除 · ${review.size}"
                    page=="overview" -> "月份总览"
                    else -> title(m.month)+" ⌄"
                },Modifier.weight(1f).clickable(enabled=page=="grid" && picked.isEmpty()){m.page="overview"}.padding(6.dp),
                    fontSize=28.sp,fontWeight=FontWeight.SemiBold)
                if ((detail || page=="grid") && picked.isEmpty()) Tool(Glyph.Settings,bg=MaterialTheme.colorScheme.surfaceContainer) { m.page="settings" }
            }
            if (page=="overview") { Overview(m); return@Column }

            val count = list.count { it.video }
            if (m.month.isNotBlank()) Text(if (isReview) "本月共 ${list.size} 项 · 点按移出 · "+Formatter.formatFileSize(this@HomeActivity,review.sumOf{it.row.size})
                else "${list.size-count} 张照片  ·  $count 个视频"+(if (completeScope(m.mask)) "" else "  ·  部分授权"),
                Modifier.padding(start=18.dp,bottom=10.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
            val entries = if (isReview) review else visible
            val readonly = m.month in m.done || m.pending.isNotEmpty()
            GlassScene(video=false,home=true,media={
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
                    Gallery(entries,picked,m,isReview,detail,entry,{target=it},{ item ->
                        when {
                            isReview -> m.unmark(item.key)
                            picked.isNotEmpty() -> picked=if (item.key in picked) picked-item.key else picked+item.key
                            else -> { entry=item.key; m.focus = item.key; m.page="detail" }
                        }
                    },{ if (!readonly && !isReview) picked=picked+it.key })
                }
            }) { dock ->
              dock {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                    when {
                        picked.isNotEmpty() -> Button(onClick={ m.mark(visible.filter { it.key in picked }); picked=emptySet() }) { Text("标记待删除 · ${picked.size}") }
                        m.month in m.done -> Button(onClick={m.reopen()}) { Text("重新开启本月") }
                        isReview -> {
                            TextButton(onClick={confirm=false},enabled=review.isNotEmpty() && !readonly) { Text("仅删除") }
                            Button(onClick={confirm=true},enabled=!readonly) { Text("完成本月") }
                        }
                        else -> {
                            TextButton(onClick={m.random()}) { Text("换一月",color=MaterialTheme.colorScheme.onSurface) }
                            if (review.isNotEmpty()) Tool(Glyph.Undo) { m.undo() }
                            TextButton(onClick={m.page="review"},enabled=review.isNotEmpty()) { Text("待删除 ${review.size}",color=MaterialTheme.colorScheme.onSurface.copy(if(review.isEmpty()) .5f else 1f)) }
                            Button(onClick={if (review.isEmpty()) confirm=true else m.page="review"},enabled=list.isNotEmpty() && !readonly) { Text("完成") }
                        }
                    }
                }
              }
            }
        }
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        )) {
            Page(if(detail) "detail" else "grid") { back() }
            if(secondary) {
                if(m.page=="trash") Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).clearAndSetSemantics {}) {
                    Options(m,ask,settings) {}
                }
                key(m.page) { PageOverlay({back()}) { exit -> Page(m.page,exit) } }
            }
        }
        // Media fills the window. Only interactive controls reserve system insets.
        if(detail) DetailOverlay(m,visible) { target }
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
                        else -> "\n将请求系统移入回收站。开启小米云相册同步后，已同步的照片和视频也会从云端及同一小米账号下开启相册同步的其他设备移除。空间不一定立即释放。"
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

internal fun overviewStartIndex(years: Collection<List<String>>, current: String): Int {
    var header = 0
    for (months in years) {
        val index = months.indexOf(current)
        // Keep the year heading visible for the first month in a group.
        if (index >= 0) return if (index == 0) header else header + 1 + index
        header += 1 + months.size
    }
    return 0
}

@Composable private fun Overview(m:Organizer) {
    val marked=remember(m.marks) { m.marks.toHashSet() }
    val keys=(m.groups.keys+m.done+m.started).sortedDescending()
    val total=m.groups.size
    val complete=m.groups.keys.count {it in m.done}
    Column(Modifier.fillMaxWidth().padding(16.dp).background(MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(24.dp)).padding(22.dp)) {
        Text("已整理月份",color=MaterialTheme.colorScheme.onPrimaryContainer)
        Text("$complete / $total",fontSize=32.sp,fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onPrimaryContainer)
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(progress={complete.toFloat()/total.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth())
    }
    val years = keys.groupBy { it.take(4) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = overviewStartIndex(years.values, m.month))
    LazyColumn(state=state,contentPadding=PaddingValues(bottom=WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding())) {
        years.forEach { (year,months) ->
            item { Text(if (year.toIntOrNull()!=null) year+" 年" else "其他",Modifier.padding(16.dp),fontWeight=FontWeight.Bold) }
            items(months) { k ->
                val status=when(k) {
                    !in m.groups -> "空月"
                    in m.done -> "已完成"
                    in m.fresh -> "有新增"
                    in m.started -> "清理中"
                    else -> "未开始"
                }
                val entries=m.groups[k].orEmpty()
                val count=remember(entries,marked) { entries.count { it.key in marked } }
                ListItem(headlineContent={Text(title(k))},supportingContent={
                    Text(if(count==0) "${entries.size} 项" else "${entries.size} 项 · 待删除 $count")
                },
                    colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surfaceContainer),trailingContent={Text(status,color=if(k in m.done) Color(0xff239674) else MaterialTheme.colorScheme.primary)},modifier=Modifier.padding(horizontal=16.dp,vertical=3.dp).clip(RoundedCornerShape(18.dp)).clickable(enabled=k in m.groups){m.open(k)})
            }
        }
    }
}

@Composable private fun Options(m:Organizer,ask:()->Unit,settings:()->Unit,back:()->Unit) {
    val totals=remember(m.all){m.all.groupingBy{it.album}.eachCount()}
    val albums=remember(m.all){m.all.distinctBy {it.album}.sortedBy {it.name}}
    val palette=MaterialTheme.colorScheme
    val muted=if(isSystemInDarkTheme()) Color(0xffa4acbd) else Color(0xff848da4)
    val card=RoundedCornerShape(22.dp)
    val label=Modifier.padding(start=16.dp,top=20.dp,bottom=9.dp)
    GlassScene(video=false,header=true,media={
        LazyColumn(Modifier.fillMaxSize().background(if(isSystemInDarkTheme()) palette.surface else Color(0xfff3f3f3)),contentPadding=PaddingValues(start=13.dp,end=13.dp,top=70.dp,bottom=30.dp+WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding())) {
            item {
                Text("媒体访问",label,color=muted,fontSize=15.sp)
                Column(Modifier.clip(card).background(palette.surfaceContainer)) {
                    val full=completeScope(m.mask)
                    ActionRow("管理访问权限",if(full) "已允许访问所有照片和视频" else "仅可访问部分照片或视频",settings)
                    if(!full && android.os.Build.VERSION.SDK_INT>=34 && m.mask and 4!=0)
                        ActionRow("重新选择照片和视频",null,ask)
                    if(m.refreshing && !m.warmResume) {
                        Text("正在加载照片和视频…",Modifier.padding(16.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else ActionRow("刷新媒体列表",null) { if(!m.busy) m.refresh(manual=true) }
                    ActionRow("拍摄时间",m.dateStatus) { if(!m.busy) m.refresh(manual=true) }
                    ActionRow("回收站","查看和恢复本机已删除的照片和视频") { if(!m.busy) m.page="trash" }
                }
                Text("整理范围",label,color=muted,fontSize=15.sp)
                Row(Modifier.fillMaxWidth().background(palette.surfaceContainer,card).padding(16.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end=12.dp)) {
                        Text("包含视频",fontSize=18.sp,fontWeight=FontWeight.Medium)
                        Text("关闭视频或相册会移除对应的待删标记。",fontSize=15.sp,lineHeight=23.sp,color=palette.onSurfaceVariant)
                    }
                    SettingSwitch(m.videos,{m.configure(m.excluded,it)})
                }
                if(albums.isNotEmpty()) Text("参与整理的相册",label,color=muted,fontSize=15.sp)
            }
            itemsIndexed(albums,key={_,a->a.album}) { index,a ->
                val top=if(index==0) 22.dp else 0.dp
                val bottom=if(index==albums.lastIndex) 22.dp else 0.dp
                Row(Modifier.fillMaxWidth().background(palette.surfaceContainer,RoundedCornerShape(top,top,bottom,bottom))
                    .padding(horizontal=16.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end=12.dp)) {
                        Text(a.name,fontSize=18.sp,fontWeight=FontWeight.Medium)
                        Text(if(a.album.substringAfter('/').trimEnd('/')==a.name) "本机 · ${totals[a.album]} 项" else a.album.substringAfter('/'),
                            fontSize=15.sp,color=palette.onSurfaceVariant)
                    }
                    SettingSwitch(a.album !in m.excluded,{m.configure(if(it) m.excluded-a.album else m.excluded+a.album,m.videos)})
                }
            }
            item {
                Text("整理与同步",label,color=muted,fontSize=15.sp)
                Column(Modifier.fillMaxWidth().background(palette.surfaceContainer,card).padding(16.dp)) {
                    Text(stringResource(R.string.sync_note),fontSize=15.sp,lineHeight=23.sp)
                    Text("长按缩略图多选。大图横滑标记，上滑看下一项，下滑看上一项。删除前请复查。",
                        Modifier.padding(top=12.dp),color=palette.onSurfaceVariant,fontSize=15.sp,lineHeight=23.sp)
                }
            }
        }
    }) { bar ->
        bar {
            Box(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=8.dp),contentAlignment=Alignment.CenterStart) {
                Tool(Glyph.Back,bg=palette.surfaceContainer.copy(.7f),click=back)
                Text("设置",Modifier.align(Alignment.Center),fontSize=20.sp,fontWeight=FontWeight.Medium)
            }
        }
    }
}

@Composable private fun ActionRow(title:String,summary:String?,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=64.dp).padding(horizontal=16.dp,vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title,fontSize=18.sp,fontWeight=FontWeight.Medium)
            if(summary!=null) Text(summary,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=15.sp)
        }
        Text("›",fontSize=26.sp,color=MaterialTheme.colorScheme.onSurface.copy(.36f))
    }
}

@Composable private fun SettingSwitch(checked:Boolean,change:(Boolean)->Unit) {
    val x by androidx.compose.animation.core.animateDpAsState(if(checked) 25.dp else 3.dp)
    val tint by androidx.compose.animation.animateColorAsState(when {
        checked -> Color(0xff3982ff)
        isSystemInDarkTheme() -> Color(0xff505157)
        else -> Color(0xffe5e5e5)
    })
    Box(Modifier.size(52.dp,48.dp).toggleable(checked,role=androidx.compose.ui.semantics.Role.Switch,onValueChange=change),
        contentAlignment=Alignment.Center) {
        Box(Modifier.size(52.dp,30.dp).background(tint,RoundedCornerShape(15.dp))) {
            Spacer(Modifier.offset(x,3.dp).size(24.dp).background(Color.White,RoundedCornerShape(12.dp)))
        }
    }
}
