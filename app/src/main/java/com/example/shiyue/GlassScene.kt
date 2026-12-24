package com.example.shiyue

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.dp

// Record only the media plane. The controls and their labels stay sharp.
@Composable internal fun GlassScene(
    video:Boolean,
    home:Boolean=false,
    header:Boolean=false,
    dockAlpha:Float=1f,
    media:@Composable ()->Unit,
    controls:@Composable BoxScope.(@Composable (@Composable ColumnScope.()->Unit)->Unit)->Unit
) {
    val layer=rememberGraphicsLayer()
    val blur=!video && Build.VERSION.SDK_INT>=31
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin=it.positionInRoot() }) {
        Box(Modifier.fillMaxSize().then(if(!blur) Modifier else Modifier.drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        })) { media() }
        controls { content ->
            var offset by remember { mutableStateOf(Offset.Zero) }
            val shape=RoundedCornerShape(if(header) 0.dp else 36.dp)
            val dark=(!home && !header) || isSystemInDarkTheme()
            val tint=if(dark) Color(0xff17181b) else Color.White
            val opacity=when {
                !blur -> .88f
                header -> .76f
                dark -> .53f
                else -> .57f
            }
            Box(Modifier.align(if(header) Alignment.TopCenter else Alignment.BottomCenter)
                .then(if(header) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)))
                .padding(if(header) 0.dp else 14.dp).graphicsLayer { alpha=dockAlpha }.shadow(if(header) 0.dp else 10.dp,shape).clip(shape)
                .pointerInput(Unit) { awaitPointerEventScope { while(true) awaitPointerEvent() } }
                .onGloballyPositioned { offset=origin-it.positionInRoot() }) {
                if(blur) Spacer(Modifier.matchParentSize().blur(22.dp).drawBehind {
                    translate(offset.x,offset.y) { drawLayer(layer) }
                })
                Column(Modifier.glaze(tint.copy(opacity),shape).padding(if(header) 0.dp else 6.dp),content=content)
            }
        }
    }
}
