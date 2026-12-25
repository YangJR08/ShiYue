package com.example.shiyue

import android.text.format.Formatter
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.CancellationException

internal fun restoredMatch(before:Media,after:Media):Boolean =
    before.row.trashed==1 && after.row.matches(before.row.id,before.video) &&
    before.row.volume==after.row.volume && before.version==after.version &&
    before.row.added==after.row.added && before.row.size==after.row.size &&
    before.row.mime==after.row.mime && before.video==after.video

@Composable internal fun TrashPage(m:Organizer,back:()->Unit,restore:(Media)->Unit) {
    var entries by remember { mutableStateOf<List<Media>?>(null) }
    var error by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Media?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val context=LocalContext.current
    LaunchedEffect(m.mask,reload) {
        entries=null
        error=false
        try { entries=m.loadTrash(m.mask) }
        catch(e:CancellationException) { throw e }
        catch(_:Exception) { error=true }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=8.dp),contentAlignment=Alignment.CenterStart) {
            Tool(Glyph.Back,bg=MaterialTheme.colorScheme.surfaceContainer,click=back)
            Text("回收站",Modifier.align(Alignment.Center),fontSize=20.sp,fontWeight=FontWeight.Medium)
            TextButton({reload++},Modifier.align(Alignment.CenterEnd),enabled=error || entries!=null) { Text("刷新") }
        }
        LazyColumn(contentPadding=PaddingValues(start=14.dp,end=14.dp,
            bottom=20.dp+WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            item {
                Text("最近移入的排在前面。「约」表示按系统到期时间估算。这里只显示本机可见项目，更多请查看系统相册。",
                    Modifier.padding(12.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp,lineHeight=22.sp)
                if(m.pending.isNotEmpty()) Text("请先核对上次删除结果，再恢复项目。",Modifier.padding(12.dp))
            }
            val list=entries
            when {
                error -> item { Text("无法读取回收站，请检查照片和视频权限或前往系统相册。",Modifier.padding(12.dp)) }
                list==null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                list.isEmpty() -> item { Text("暂无可见的回收站项目",Modifier.padding(16.dp)) }
                else -> items(list,key={it.key}) { item ->
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer,RoundedCornerShape(20.dp))
                        .padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(70.dp).clip(RoundedCornerShape(12.dp))) { Picture(item,false) }
                        Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                            Text((if(item.video) "视频" else "照片")+" · "+Formatter.formatFileSize(context,item.row.size),fontSize=16.sp)
                            Text(item.trashTime?.label() ?: "移入时间未知",
                                fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton({selected=item},enabled=m.pending.isEmpty() && !m.busy) { Text("恢复") }
                    }
                }
            }
        }
    }
    selected?.let { item ->
        AlertDialog(onDismissRequest={selected=null},title={Text(if(item.video) "恢复这个视频？" else "恢复这张照片？")},
            text={
                Column {
                    Box(Modifier.fillMaxWidth().height(160.dp)) { Picture(item,true) }
                    Text("恢复后将重新出现在本机相册。开启小米云相册同步后，恢复操作也可能同步到云端和同账号的其他设备。",Modifier.padding(top=12.dp))
                }
            },
            confirmButton={TextButton({selected=null;restore(item)},enabled=!m.busy && m.pending.isEmpty()) { Text("请求恢复") }},
            dismissButton={TextButton({selected=null}) { Text("取消") }})
    }
}
