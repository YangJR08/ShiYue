package com.example.shiyue

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable internal fun DetailOverlay(m:Organizer, items:List<Media>, target:()->Rect?) {
    val progress=remember { Animatable(0f) }
    val scope=rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    fun finish() {
        if(closing) return
        closing=true
        scope.launch {
            progress.animateTo(1f,tween(225))
            m.page="grid"
        }
    }
    PredictiveBackHandler { events ->
        try {
            events.collect { if(!closing) progress.snapTo(it.progress*.68f) }
            finish()
        } catch (cancel:CancellationException) {
            if(!closing) scope.launch { progress.animateTo(0f,tween(150)) }
            throw cancel
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin=it.positionInRoot() }.graphicsLayer {
        val p=progress.value
        val rect=target()
        val end=rect?.let { it.center-origin } ?: size.center
        translationX=(end.x-size.width/2)*p
        translationY=(end.y-size.height/2)*p
        scaleX=1-p*(1-(rect?.width?.div(size.width) ?: .3f))
        scaleY=scaleX
        alpha=((1-p)*3).coerceIn(0f,1f)
        shape=androidx.compose.foundation.shape.RoundedCornerShape((p*46).dp)
        clip=p>0f
    }) { Viewer(m,items) { finish() } }
}

// Prefix offsets include full-width date headers and incomplete four-column rows.
internal class RowMap(groups:List<Int>,header:Int,cell:Int,gap:Int) {
    val starts=ArrayList<Int>()
    val pixels=ArrayList<Int>()
    var height=0
        private set
    init {
        var index=0
        fun row(count:Int,size:Int) {
            starts.add(index)
            pixels.add(height)
            index+=count
            height+=size+gap
        }
        for(count in groups) {
            row(1,header)
            for(i in 0 until count step 4) row(minOf(4,count-i),cell)
        }
        height=(height-gap).coerceAtLeast(0)
    }
    private fun floor(list:List<Int>,value:Int)=list.binarySearch(value).let {
        if(it>=0) it else (-it-2).coerceAtLeast(0)
    }
    fun offset(index:Int,within:Int)=pixels[floor(starts,index)]+within
    fun target(pixel:Int):Pair<Int,Int> {
        val row=floor(pixels,pixel)
        return starts[row] to (pixel-pixels[row]).coerceAtLeast(0)
    }
}

@Composable internal fun BoxScope.FastScroll(grid:LazyGridState,dates:List<String>,groups:List<Int>,header:Int) {
    var show by remember { mutableStateOf(false) }
    var drag by remember(dates) { mutableStateOf<Float?>(null) }
    val moving=grid.isScrollInProgress
    LaunchedEffect(moving,drag!=null) {
        if(moving || drag!=null) show=true else { delay(1800); show=false }
    }
    val viewport by remember(grid) { derivedStateOf { grid.layoutInfo.viewportSize } }
    val gap=with(LocalDensity.current) { 2.dp.roundToPx() }
    val rows=remember(groups,viewport.width,header,gap) {
        RowMap(groups,header,(viewport.width-3*gap+3)/4,gap)
    }
    if(!show || header<=0 || viewport.width<=0) return
    val padding by remember(grid) { derivedStateOf { grid.layoutInfo.afterContentPadding } }
    val range=(rows.height+padding-viewport.height).coerceAtLeast(1)
    if(!grid.canScrollBackward && !grid.canScrollForward) return
    fun position()=drag ?: when {
        !grid.canScrollBackward -> 0f
        !grid.canScrollForward -> 1f
        else -> (rows.offset(grid.firstVisibleItemIndex,grid.firstVisibleItemScrollOffset).toFloat()/range).coerceIn(0f,1f)
    }
    BoxWithConstraints(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
        val travel=with(LocalDensity.current){ (maxHeight-60.dp).toPx().coerceAtLeast(1f) }
        Row(Modifier.align(Alignment.TopEnd).offset { IntOffset(0,(travel*position()).roundToInt()) },verticalAlignment=Alignment.CenterVertically) {
            if(drag!=null) Text(dates[grid.firstVisibleItemIndex.coerceIn(dates.indices)],Modifier.glaze(Color(0xee25344a),CircleShape).padding(12.dp),Color.White)
            // Convert to the fixed track before calculating movement. The thumb moves under the pointer.
            val thumb=remember { mutableStateOf<LayoutCoordinates?>(null) }
            Box(Modifier.size(48.dp,60.dp).onGloballyPositioned { thumb.value=it }
                .pointerInput(grid,travel,rows,range,dates) {
                    awaitEachGesture {
                        val down=awaitFirstDown()
                        val origin=thumb.value ?: return@awaitEachGesture
                        val y=origin.localToRoot(down.position).y
                        val start=position()
                        down.consume()
                        drag=start
                        try {
                            while(true) {
                                val event=awaitPointerEvent()
                                val change=event.changes.firstOrNull { it.id==down.id } ?: break
                                val coords=thumb.value ?: break
                                if(!coords.isAttached || change.isConsumed) break
                                val next=(start+(coords.localToRoot(change.position).y-y)/travel).coerceIn(0f,1f)
                                change.consume()
                                if(next!=drag) {
                                    drag=next
                                    val (index,offset)=rows.target((next*range).roundToInt())
                                    if(next==1f) grid.requestScrollToItem(dates.lastIndex)
                                    else grid.requestScrollToItem(index,offset)
                                }
                                if(!change.pressed) break
                            }
                        } finally { drag=null }
                    }
                },contentAlignment=Alignment.CenterEnd) {
                val ink=MaterialTheme.colorScheme.onSurface
                Box(Modifier.padding(end=5.dp).size(if(drag==null) 18.dp else 26.dp,52.dp)
                    .glaze(MaterialTheme.colorScheme.surfaceContainer.copy(.94f),CircleShape)
                    .border(1.dp,ink.copy(.15f),CircleShape),contentAlignment=Alignment.Center) {
                    Canvas(Modifier.size(9.dp,13.dp)) {
                        val w=size.width
                        val h=size.height
                        drawPath(Path().apply {
                            moveTo(0f,h*.39f);lineTo(w/2,h*.12f);lineTo(w,h*.39f);close()
                            moveTo(0f,h*.61f);lineTo(w/2,h*.88f);lineTo(w,h*.61f);close()
                        },ink)
                    }
                }
            }
        }
    }
}

internal fun Modifier.glaze(tint:Color,shape:Shape)=clip(shape)
    .background(tint)
    .background(Brush.linearGradient(listOf(Color.White.copy(.19f),Color.Transparent,Color(0x174aaaff))))
    .border(1.dp,Brush.verticalGradient(listOf(Color.White.copy(.6f),Color.White.copy(.10f),Color.White.copy(.26f))),shape)
@Composable internal fun PageOverlay(back:()->Unit,content:@Composable (()->Unit)->Unit) {
    val progress=remember { Animatable(0f) }
    val scope=rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var direction by remember { mutableFloatStateOf(1f) }
    fun finish() {
        if(closing) return
        closing=true
        scope.launch {
            progress.animateTo(1f,tween(190))
            back()
        }
    }
    PredictiveBackHandler { events ->
        try {
            events.collect {
                if(!closing) {
                    direction=if(it.swipeEdge==0) 1f else -1f
                    progress.snapTo(it.progress*.64f)
                }
            }
            finish()
        } catch(cancel:CancellationException) {
            if(!closing) scope.launch { progress.animateTo(0f,tween(160)) }
            throw cancel
        }
    }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while(true) awaitPointerEvent() } }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val p=progress.value
            translationX=direction*size.width*p
            scaleX=1-p*.18f
            scaleY=scaleX
            shape=androidx.compose.foundation.shape.RoundedCornerShape((p*48).dp)
            clip=true
            shadowElevation=p*28.dp.toPx()
            alpha=((1-p)*4).coerceIn(0f,1f)
        }.background(MaterialTheme.colorScheme.surface)) { content { finish() } }
    }
}
