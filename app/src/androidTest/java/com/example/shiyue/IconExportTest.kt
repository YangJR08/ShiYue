package com.example.shiyue

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class IconExportTest {
    @Test fun exportLauncherAssets() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("exportIcon")=="yes")
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        for (size in listOf(48,72,96,144,192,432)) {
            val bmp=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(bmp)
            if(size!=432) {
                val edge=size.toFloat()
                val r=edge*.23f
                canvas.clipPath(Path().apply { addRoundRect(0f,0f,edge,edge,r,r,Path.Direction.CW) })
                val extra=size/4
                ctx.getDrawable(R.drawable.ic_launcher_background)!!.apply {
                    setBounds(-extra,-extra,size+extra,size+extra);draw(canvas)
                }
            }
            val pad=if(size==432) 0 else size/4
            ctx.getDrawable(R.drawable.ic_launcher_foreground)!!.apply {
                setBounds(-pad,-pad,size+pad,size+pad);draw(canvas)
            }
            File(ctx.cacheDir,"icon$size.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
    }
}
