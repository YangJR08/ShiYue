package com.example.shiyue

import androidx.compose.animation.core.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.*
import androidx.compose.ui.geometry.Rect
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

@Composable internal fun Picture(item:Media,large:Boolean,ready:(Boolean)->Unit={}) {
    val frames=LocalFrames.current
    val resolver=LocalContext.current.contentResolver
    val notify by rememberUpdatedState(ready)
    var bitmap by remember(item.key,frames,large) {
        mutableStateOf(frames.get(item,large) ?: frames.get(item))
    }
    var failed by remember(item.key,frames,large) { mutableStateOf(false) }
    LaunchedEffect(item.key,frames,large) {
        if (bitmap==null) bitmap=frames.read(resolver,item,false)
        notify(bitmap!=null)
        if (large && !item.video) {
            // Let rapid swipes settle before spending memory on a full frame.
            if (bitmap!=null) delay(70)
            frames.read(resolver,item,true)?.let { bitmap=it; notify(true) }
        }
        failed=bitmap==null
    }
    Box(Modifier.fillMaxSize().background(if(large) Color.Black else MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center) {
        bitmap?.let {
            Image(it.asImageBitmap(),if(item.video) "视频" else "照片",Modifier.fillMaxSize(),
                contentScale=if(large) ContentScale.Fit else ContentScale.Crop)
        } ?: if (failed) Text("无法读取",color=Color.Gray,fontSize=12.sp)
        else if(large) CircularProgressIndicator(Modifier.size(24.dp),color=Color.White,strokeWidth=2.dp)
        else Spacer(Modifier.size(1.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun Gallery(items:List<Media>,selected:Set<String>,m:Organizer,review:Boolean,detail:Boolean,entry:String,locate:(Rect)->Unit,tap:(Media)->Unit,hold:(Media)->Unit) {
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
    val dates=remember(days){ days.flatMap { (day,group)-> List(group.size+1){day} } }
    val counts=remember(days){days.values.map { it.size }}
    var header by remember { mutableIntStateOf(0) }
    var followed by remember(detail) { mutableStateOf(false) }
    var highlight by remember { mutableStateOf("") }
    LaunchedEffect(detail) {
        if(detail) highlight=m.focus
        else if(highlight.isNotEmpty()) {
            highlight=m.focus
            delay(430)
            highlight=""
        }
    }
    LaunchedEffect(detail,m.focus,keys) {
        if(detail && (entry!=m.focus || followed || grid.isScrollInProgress)) {
            followed=true
            grid.stopScroll()
            val layout=grid.layoutInfo
            val cell=layout.visibleItemsInfo.find { it.key==m.focus }
            if(cell==null || cell.offset.y<0 || cell.offset.y+cell.size.height>layout.viewportEndOffset-layout.afterContentPadding) {
                val index=keys.indexOf(m.focus)
                if(index>=0) grid.scrollToItem(index,-layout.viewportEndOffset/3)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    val bottomInset=WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(GridCells.Fixed(4),state=grid,contentPadding=PaddingValues(bottom=100.dp+bottomInset),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
        days.forEach { (day,group) ->
            item(key=day,span={GridItemSpan(maxLineSpan)}) {Text(day.replace("-"," / "),Modifier.onSizeChanged { header=it.height }.padding(horizontal=18.dp,vertical=12.dp),fontSize=14.sp,fontWeight=FontWeight.Medium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            items(group,key={it.key}) { item ->
                val chosen=item.key in selected
                val anchor=if(detail && item.key==m.focus) Modifier.onGloballyPositioned { locate(it.boundsInRoot()) } else Modifier
                val landing=remember { Animatable(1f) }
                LaunchedEffect(detail,highlight) {
                    if(!detail && highlight==item.key) {
                        landing.snapTo(.93f)
                        landing.animateTo(1f,spring(dampingRatio=.65f,stiffness=260f))
                    } else landing.snapTo(1f)
                }
                Box(Modifier.aspectRatio(1f).graphicsLayer { scaleX=landing.value; scaleY=landing.value }.then(anchor).combinedClickable(onClick={rememberPosition(); tap(item)},onLongClick={hold(item)})) {
                    Picture(item,false)
                    if (item.video) Text("▶ %d:%02d".format(item.duration/60,item.duration%60),Modifier.align(Alignment.BottomStart).background(Color.Black.copy(.65f)).padding(3.dp),Color.White,fontSize=12.sp)
                    if (chosen) Box(Modifier.fillMaxSize().background(Color.Black.copy(.4f)),contentAlignment=Alignment.Center){ Text("✓",Modifier.background(MaterialTheme.colorScheme.primary,CircleShape).padding(horizontal=7.dp,vertical=3.dp),color=MaterialTheme.colorScheme.onPrimary,fontSize=16.sp) }
                    if (review) Text("移出",Modifier.align(Alignment.TopEnd).background(Color.Black.copy(.6f)).padding(4.dp),Color.White,fontSize=12.sp)
                }
            }
        }
    }
    if(!detail) Box(Modifier.fillMaxSize().padding(bottom=96.dp+bottomInset)) { FastScroll(grid,dates,counts,header) }
    }
}

@Composable internal fun Viewer(m:Organizer,items:List<Media>,back:()->Unit) {
    val index=items.indexOfFirst { it.key==m.focus }.coerceAtLeast(0)
    val item=items[index]
    var bars by remember { mutableStateOf(true) }
    val canMark=m.month !in m.done && m.pending.isEmpty()
    // Keep visibility independent of frame loading, paging and rebound animations.
    val monthItems=m.groups[m.month].orEmpty()
    val undoable=canMark && remember(monthItems,m.marks) {
        val marked=m.marks.toHashSet()
        monthItems.any { it.key in marked }
    }
    val undoAlpha by animateFloatAsState(if(undoable) 1f else 0f,tween(150),label="Undo")
    val haptic=LocalHapticFeedback.current
    fun move(to:Int) { m.focus = items[to.coerceIn(items.indices)].key }
    fun mark() {
        if (!canMark) return
        m.mark(listOf(item))
        if (items.size==1) back() else move(if(index==items.lastIndex) index-1 else index+1)
    }
    var arrival by remember { mutableFloatStateOf(0f) }
    Preload(items,index)
    key(item.key) {
        var ready by remember { mutableStateOf(false) }
        var firstFrame by remember { mutableStateOf(false) }
        val scope=rememberCoroutineScope()
        val settle=remember { Animatable(arrival) }
        var animating by remember { mutableStateOf(arrival!=0f) }
        LaunchedEffect(item.key) {
            arrival=0f
            if(animating) {
                settle.animateTo(0f,tween(125))
                animating=false
            }
        }
        var player by remember { mutableStateOf<VideoView?>(null) }
        var scale by remember { mutableFloatStateOf(1f) }
        var shift by remember { mutableStateOf(Offset.Zero) }
        var drag by remember { mutableStateOf(Offset.Zero) }
        val exit=remember { Animatable(0f) }
        var releasing by remember { mutableStateOf(false) }
        var from by remember { mutableFloatStateOf(0f) }
        var committing by remember { mutableStateOf(false) }
        var width by remember { mutableIntStateOf(1) }
        val latestMark by rememberUpdatedState { mark() }
        fun release(start:Float,commit:Boolean) {
            if(releasing) return
            releasing=true
            committing=commit
            from=start
            scope.launch {
                try {
                    exit.snapTo(0f)
                    exit.animateTo(1f,tween(if(commit) 205 else 175, easing=FastOutSlowInEasing))
                    if(commit && m.page=="detail" && !m.busy && ready) latestMark()
                } finally {
                    releasing=false
                    committing=false
                }
            }
        }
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
        Box(Modifier.fillMaxSize().onSizeChanged { width=it.width }.background(Color.Black)) {
            val t=if(releasing) exit.value else 0f
            val end=if(!committing) 0f else if(from>0) 1.08f else -1.08f
            val dx=if(releasing) from+(end-from)*t else if(canMark && ready) drag.x/width else 0f
            val fade=if(committing) t else 0f
            GlassScene(item.video,dockAlpha=undoAlpha,media={
            if(committing && items.size>1) {
                val next=items[if(index==items.lastIndex) index-1 else index+1]
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha=fade
                    scaleX=.94f+.06f*fade
                    scaleY=scaleX
                }) { Picture(next,false) }
            }
            if(dx!=0f) SwipeBin(dx,fade)
            val vertical=if(animating) settle.value else drag.y
            val side=swipeIndex(index,items.size,vertical)
            if (side!=index) key(items[side].key) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    translationY=vertical + if (vertical<0) size.height else -size.height
                }) { Picture(items[side],true) }
            }
            Box(Modifier.fillMaxSize().graphicsLayer {
                val amount=(abs(dx)/MARK_FRACTION).coerceAtMost(1f)
                scaleX=scale*(1-.055f*amount-.12f*fade)
                scaleY=scaleX
                alpha=1-fade
                rotationZ=dx*5f
                translationX=shift.x+dx*size.width
                translationY=shift.y+vertical
            }) {
                if(item.video) {
                    AndroidView(factory={context ->
                    VideoView(context).apply {
                        player=this
                        setOnPreparedListener { media ->
                            length=media.duration.coerceAtLeast(1)
                            media.setOnInfoListener { _,what,_ ->
                                if (what==android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) firstFrame=true
                                false
                            }
                            seekTo(1)
                        }
                        setOnErrorListener { _,_,_-> m.message="视频无法播放";true }
                        setVideoURI(item.uri)
                    }
                },modifier=Modifier.align(Alignment.Center).fillMaxWidth())
                    if(!firstFrame && !playing) Picture(item,true) { ready=it }
                } else Picture(item,true) { ready=it }
            }
            }) { dock ->
            Box(Modifier.fillMaxSize().pointerInput(item.key) {
                detectTapGestures(onTap={bars=!bars},onDoubleTap={
                    if(item.video) toggle() else {scale=if(scale>1f)1f else 2.5f;shift=Offset.Zero}
                })
            }.pointerInput(item.key,canMark) {
                awaitEachGesture {
                    awaitFirstDown(false)
                    if(releasing) return@awaitEachGesture
                    animating=false
                    // A zoomed photo can still receive taps. Claim only a real pan or pinch.
                    val zoomed=scale>1f
                    var panDistance=Offset.Zero
                    var multi=false
                    var buzz=false
                    var canceled=false
                    var axis=0
                    val threshold=size.width*MARK_FRACTION
                    try {
                        do {
                            val e=awaitPointerEvent()
                            if (e.changes.any {it.isConsumed && it.pressed}) { canceled=true; break }
                            if (e.changes.size>1) multi=true
                            val delta=e.calculatePan()
                            if(zoomed && !multi) {
                                panDistance+=delta
                                if(panDistance.getDistance()<=viewConfiguration.touchSlop) continue
                                multi=true
                            }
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
                                if(canMark && ready && axis==1 && !buzz && abs(drag.x)>=threshold) {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    buzz=true
                                }
                            }
                            if (multi || axis!=0) e.changes.forEach { it.consume() }
                        } while(e.changes.any { it.pressed })
                        if (!multi && !canceled && !seeking) {
                            if(axis==1 && canMark && ready) release(drag.x/size.width,abs(drag.x)>=threshold)
                            if(axis==2 && !animating) {
                                val start=drag.y
                                val dest=if(abs(start)>64.dp.toPx()) swipeIndex(index,items.size,start) else index
                                if (dest!=index) {
                                    arrival=start + if (dest>index) size.height else -size.height
                                    move(dest)
                                } else scope.launch(start=CoroutineStart.UNDISPATCHED) {
                                    settle.snapTo(start)
                                    animating=true
                                    settle.animateTo(0f,tween(125))
                                    animating=false
                                }
                            }
                        }
                    } finally { drag=Offset.Zero }
                }
            })
            if(bars) {
                val glass=Color(0xff202127).copy(alpha=.66f)
                Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(16.dp)) {
                    Tool(Glyph.Back,Color.White,glass,click=back)
                    Column(Modifier.align(Alignment.Center).glaze(glass,RoundedCornerShape(24.dp))
                        .padding(horizontal=16.dp,vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(item.date.replace("-"," / "),color=Color.White,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                        Text("${index+1} / ${items.size}",color=Color.White.copy(.8f),fontSize=13.sp)
                    }
                }
                if(item.video) {
                    Row(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    ).padding(horizontal=14.dp)
                        .padding(bottom=14.dp+72.dp*undoAlpha)
                        .glaze(glass,RoundedCornerShape(32.dp)).padding(6.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Tool(if(playing) Glyph.Pause else Glyph.Play,Color.White){toggle()}
                        Slider(time.coerceIn(0f,length.toFloat()),{seeking=true;time=it},modifier=Modifier.weight(1f),
                            valueRange=0f..length.toFloat(),onValueChangeFinished={player?.seekTo(time.toInt());seeking=false})
                        Text("%d:%02d".format(length/60000,length/1000%60),Modifier.padding(horizontal=8.dp),Color.White,fontSize=12.sp)
                    }
                }
                if(undoAlpha>0f) dock {
                    Tool(Glyph.Undo,Color.White,enabled=undoable && !releasing && !animating && !seeking && drag==Offset.Zero,
                        keepTint=true,buttonSize=52.dp,iconSize=28.dp) { m.undo() }
                }
            }
            }
        }
    }
}
