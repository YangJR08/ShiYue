package com.example.shiyue

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal const val MARK_FRACTION=.27f

internal fun DrawScope.trashIcon(ink:Color,open:Float=0f) {
    val stroke=Stroke(1.85f,cap=StrokeCap.Round,join=StrokeJoin.Round)
    scale(size.width/24f,pivot=Offset.Zero) {
        drawPath(Path().apply {
            moveTo(4.6f,6.5f)
            lineTo(5.7f,20f)
            quadraticTo(5.9f,22f,8f,22f)
            lineTo(16f,22f)
            quadraticTo(18.1f,22f,18.3f,20f)
            lineTo(19.4f,6.5f)
        },ink,style=stroke)
        for(x in listOf(10f,14f)) drawLine(ink,Offset(x,10f),Offset(x,18f),1.85f,StrokeCap.Round)
        rotate(-26f*open,pivot=Offset(3f,6f)) {
            drawPath(Path().apply {
                moveTo(2.4f,6f); lineTo(21.6f,6f)
                moveTo(7.5f,6f); lineTo(9f,3f)
                quadraticTo(9.4f,2f,10.5f,2f)
                lineTo(13.5f,2f); quadraticTo(14.6f,2f,15f,3f); lineTo(16.5f,6f)
            },ink,style=stroke)
        }
    }
}

@Composable internal fun BoxScope.SwipeBin(fraction:Float,exit:Float) {
    val amount=(abs(fraction)/MARK_FRACTION).coerceAtMost(1f)
    val edge=if(fraction>0) Alignment.CenterStart else Alignment.CenterEnd
    val tint=lerp(Color(0xff422932),Color(0xffff4856),amount*amount)
    Box(Modifier.align(edge).padding(horizontal=16.dp).size(58.dp)
        .graphicsLayer {
            alpha=amount*(1-exit)
            scaleX=(.55f+.45f*amount)*(1-.35f*exit)
            scaleY=scaleX
            rotationZ=if(fraction>0) (1-amount)*16 else (amount-1)*16
        }.glaze(tint,CircleShape),contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(27.dp)) { trashIcon(Color.White,amount*amount*(1-exit)) }
    }
}
