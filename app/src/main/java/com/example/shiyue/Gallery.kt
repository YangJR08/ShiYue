package com.example.shiyue

import android.graphics.Bitmap
import android.widget.VideoView
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.*
import kotlin.math.abs

internal fun swipeIndex(index:Int, count:Int, dy:Float) =
    (index + when { dy < 0 -> 1; dy > 0 -> -1; else -> 0 }).coerceIn(0,count-1)

internal fun gridIndex(keys:List<String>, key:String, fallback:Int) =
    keys.indexOf(key).takeIf { it >= 0 } ?: fallback.coerceIn(0,keys.lastIndex.coerceAtLeast(0))

private val decode = Dispatchers.IO.limitedParallelism(3)

@Composable private fun Picture(item:Media,large:Boolean) {
    val context=LocalContext.current
    val image by produceState<Bitmap?>(null,item.key,large) {
        value = withContext(decode) {
            try {
                if (!large) context.contentResolver.loadThumbnail(item.uri,android.util.Size(320,320),null)
                else android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(context.contentResolver,item.uri)) { d,info,_ ->
                    d.setTargetSampleSize((maxOf(info.size.width,info.size.height)/2048).coerceAtLeast(1))
                }
            } catch (_: Exception) { null }
        }
    }
    Box(Modifier.fillMaxSize().background(if (large) Color.Black else MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center) {
        image?.let {Image(it.asImageBitmap(),if (item.video) "视频" else "照片",Modifier.fillMaxSize(),contentScale=if (large) ContentScale.Fit else ContentScale.Crop)}
            ?: Text("预览",color=Color.Gray)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun Gallery(items:List<Media>,selected:Set<String>,m:Organizer,review:Boolean,tap:(Media)->Unit,hold:(Media)->Unit) {
    val days=remember(items){items.groupBy{it.date}}
    val keys=remember(days){days.flatMap { (k,v)-> listOf(k)+v.map{it.key} }}
    val grid=rememberLazyGridState(if (review) 0 else gridIndex(keys,m.gridKey,m.gridPosition),if(review)0 else m.offset)
    fun rememberPosition() {
        if (review) return
        val index = grid.firstVisibleItemIndex
        keys.getOrNull(index)?.let { m.saveGrid(it,index,grid.firstVisibleItemScrollOffset) }
    }
    LaunchedEffect(items) {
        if (!review) snapshotFlow { grid.isScrollInProgress }.collect { moving ->
            if (!moving) rememberPosition()
        }
    }
    LazyVerticalGrid(GridCells.Fixed(4),state=grid,horizontalArrangement=Arrangement.spacedBy(2.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
        days.forEach { (day,group) ->
            item(key=day,span={GridItemSpan(maxLineSpan)}) {Text(day,Modifier.padding(12.dp),fontSize=14.sp)}
            items(group,key={it.key}) { item ->
                val chosen=item.key in selected
                Box(Modifier.aspectRatio(1f).combinedClickable(onClick={rememberPosition(); tap(item)},onLongClick={hold(item)})) {
                    Picture(item,false)
                    if (item.video) Text("▶ %d:%02d".format(item.duration/60,item.duration%60),Modifier.align(Alignment.BottomStart).background(Color.Black.copy(.65f)).padding(3.dp),Color.White,fontSize=12.sp)
                    if (chosen) Box(Modifier.fillMaxSize().background(Color.Black.copy(.4f)),contentAlignment=Alignment.Center){ Text("✓",color=Color.White,fontSize=28.sp) }
                    if (review) Text("移出",Modifier.align(Alignment.TopEnd).background(Color.Black.copy(.6f)).padding(4.dp),Color.White,fontSize=12.sp)
                }
            }
        }
    }
}

@Composable internal fun Viewer(m:Organizer,items:List<Media>,back:()->Unit) {
    val index=items.indexOfFirst { it.key==m.focus }.coerceAtLeast(0)
    val item=items[index]
    var bars by remember { mutableStateOf(true) }
    val canMark=m.month !in m.done && m.pending.isEmpty()
    val haptic=LocalHapticFeedback.current
    fun move(to:Int) { m.focus = items[to.coerceIn(items.indices)].key }
    fun mark() {
        if (!canMark) return
        m.mark(listOf(item))
        if (items.size==1) back() else move(if(index==items.lastIndex) index-1 else index+1)
    }
    key(item.key) {
        var player by remember { mutableStateOf<VideoView?>(null) }
        var scale by remember { mutableFloatStateOf(1f) }
        var shift by remember { mutableStateOf(Offset.Zero) }
        var drag by remember { mutableStateOf(Offset.Zero) }
        var time by remember { mutableFloatStateOf(0f) }
        var seeking by remember { mutableStateOf(false) }
        var playing by remember { mutableStateOf(false) }
        var length by remember { mutableIntStateOf(1) }
        fun toggle() {
            player?.let { if (it.isPlaying) it.pause() else it.start(); playing=it.isPlaying }
        }
        val owner = LocalContext.current as? HomeActivity
        DisposableEffect(owner) {
            val observer = LifecycleEventObserver { _,event ->
                if (event == Lifecycle.Event.ON_PAUSE) player?.pause()
            }
            owner?.lifecycle?.addObserver(observer)
            onDispose {
                owner?.lifecycle?.removeObserver(observer)
                player?.stopPlayback()
            }
        }
        LaunchedEffect(player) {
            while (item.video && player!=null) {
                if (!seeking) time=(player?.currentPosition ?: 0).toFloat()
                playing=player?.isPlaying==true
                delay(250)
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (abs(drag.x)>30 && canMark) Text("标记待删除",Modifier.align(Alignment.Center),Color.Red)
            Box(Modifier.fillMaxSize().graphicsLayer {
                scaleX=scale;scaleY=scale
                translationX=shift.x+drag.x
                translationY=shift.y+drag.y
            }) {
                if(item.video) AndroidView(factory={context ->
                    VideoView(context).apply {
                        player=this
                        setOnPreparedListener { length=it.duration.coerceAtLeast(1); seekTo(1) }
                        setOnErrorListener { _,_,_-> m.message="视频无法播放";true }
                        setVideoURI(item.uri)
                    }
                },modifier=Modifier.align(Alignment.Center).fillMaxWidth()) else Picture(item,true)
            }
            Box(Modifier.fillMaxSize().pointerInput(item.key) {
                detectTapGestures(onTap={bars=!bars},onDoubleTap={
                    if(item.video) toggle() else {scale=if(scale>1f)1f else 2.5f;shift=Offset.Zero}
                })
            }.pointerInput(item.key,canMark) {
                awaitEachGesture {
                    awaitFirstDown(false)
                    var multi=scale>1f
                    var buzz=false
                    var canceled=false
                    var axis=0
                    val threshold=size.width*.27f
                    try {
                        do {
                            val e=awaitPointerEvent()
                            if (e.changes.any {it.isConsumed && it.pressed}) { canceled=true; break }
                            if (e.changes.size>1) multi=true
                            val delta=e.calculatePan()
                            if (multi) {
                                drag=Offset.Zero
                                if (!item.video) {
                                    scale=(scale*e.calculateZoom()).coerceIn(1f,5f)
                                    val x=(scale-1)*size.width/2
                                    val y=(scale-1)*size.height/2
                                    shift=Offset((shift.x+delta.x).coerceIn(-x,x),(shift.y+delta.y).coerceIn(-y,y))
                                }
                            } else {
                                drag+=delta
                                if (axis==0 && drag.getDistance()>viewConfiguration.touchSlop) axis=if(abs(drag.x)>abs(drag.y))1 else 2
                                if(axis==1) drag=Offset(drag.x,0f)
                                if(axis==2) drag=Offset(0f,drag.y)
                                if(canMark && axis==1 && !buzz && abs(drag.x)>=threshold) {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    buzz=true
                                }
                            }
                            if (multi || axis!=0) e.changes.forEach { it.consume() }
                        } while(e.changes.any { it.pressed })
                        if (!multi && !canceled && !seeking) {
                            if(axis==1 && abs(drag.x)>=threshold) mark()
                            if(axis==2 && abs(drag.y)>64.dp.toPx()) move(swipeIndex(index,items.size,drag.y))
                        }
                    } finally { drag=Offset.Zero }
                }
            })
            if(bars) {
                Row(Modifier.fillMaxWidth().background(Color.Black.copy(.65f)),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=back){Text("返回",color=Color.White)}
                    Text("${item.date}    ${index+1} / ${items.size}",color=Color.White)
                }
                Column(Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(.7f)).padding(12.dp)) {
                    if(item.video) Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={toggle()}) { Text(if(playing)"暂停" else "播放",color=Color.White) }
                        Slider(time.coerceIn(0f,length.toFloat()),{seeking=true;time=it},valueRange=0f..length.toFloat(),onValueChangeFinished={player?.seekTo(time.toInt());seeking=false})
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                        TextButton(onClick={move(index-1)}){Text("上一项",color=Color.White)}
                        if(canMark) {
                            TextButton(onClick={m.undo()}){Text("撤销",color=Color.White)}
                            TextButton(onClick={mark()}){Text("标记待删除",color=Color(0xffff9089))}
                        }
                        TextButton(onClick={move(index+1)}){Text("下一项",color=Color.White)}
                    }
                }
            }
        }
    }
}
