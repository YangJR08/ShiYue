package com.example.shiyue

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal enum class Glyph(val label:String) {
    Back("返回"), Up("上一项"), Down("下一项"), Undo("撤销"), Trash("标记待删除"), Settings("设置"),
    Play("播放"), Pause("暂停"), Close("移出清单"), Check("已选择")
}

@Composable internal fun Tool(icon:Glyph, tint:Color=MaterialTheme.colorScheme.onSurface,
    bg:Color=Color.Transparent, enabled:Boolean=true, keepTint:Boolean=false,
    buttonSize:androidx.compose.ui.unit.Dp=48.dp, iconSize:androidx.compose.ui.unit.Dp=23.dp, click:()->Unit) {
    IconButton(onClick=click,enabled=enabled,modifier=Modifier.size(buttonSize).then(if(bg==Color.Transparent) Modifier else Modifier.glaze(bg,CircleShape))
        .semantics { contentDescription=icon.label }) {
        Canvas(Modifier.size(iconSize)) {
            val c=if(enabled || keepTint) tint else tint.copy(alpha=.32f)
            val u=size.width/24
            val stroke=Stroke(1.9f*u,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun p(x:Int,y:Int)=Offset(x*u,y*u)
            fun line(a:Int,b:Int,x:Int,y:Int)=drawLine(c,p(a,b),p(x,y),stroke.width,StrokeCap.Round)
            when(icon) {
                Glyph.Back,Glyph.Up,Glyph.Down -> rotate(when(icon){Glyph.Up->90f;Glyph.Down->-90f;else->0f}) {
                    line(15,4,7,12);line(7,12,15,20)
                }
                Glyph.Undo -> { line(9,4,3,10);line(3,10,9,16);line(3,10,15,10)
                    drawArc(c,-90f,180f,false,p(10,10),Size(10*u,10*u),style=stroke);line(15,20,11,20) }
                Glyph.Trash -> trashIcon(c)
                Glyph.Settings -> {line(3,7,8,7);line(14,7,21,7);line(3,17,10,17);line(16,17,21,17)
                    drawCircle(c,3*u,p(11,7),style=stroke);drawCircle(c,3*u,p(13,17),style=stroke)}
                Glyph.Play -> drawPath(Path().apply {moveTo(6*u,3*u);lineTo(21*u,12*u);lineTo(6*u,21*u);close()},c)
                Glyph.Pause -> {line(8,5,8,19);line(16,5,16,19)}
                Glyph.Close -> {line(6,6,18,18);line(18,6,6,18)}
                Glyph.Check -> {line(4,13,10,19);line(10,19,21,6)}
            }
        }
    }
}
