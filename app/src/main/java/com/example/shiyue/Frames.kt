package com.example.shiyue

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import kotlin.math.ceil

internal fun adjacent(index:Int, count:Int) =
    listOf(index+1,index-1,index+2,index-2).filter { it in 0 until count }

internal fun decodeSample(longEdge:Int, maxEdge:Int) =
    ceil(longEdge.toDouble()/maxEdge).toInt().coerceAtLeast(1)

private val thumbs = Dispatchers.IO.limitedParallelism(3)
private val photos = Dispatchers.IO.limitedParallelism(2)

// The cache belongs to a single foreground gallery session, never to disk.
internal class Frames {
    private val limit = minOf(40L*1024*1024, Runtime.getRuntime().maxMemory()/7).toInt()
    private val images = object: LruCache<String,Bitmap>(limit) {
        override fun sizeOf(key:String,value:Bitmap) = value.allocationByteCount.coerceAtLeast(1)
    }
    private fun id(item:Media,large:Boolean) = (if(large) "full:" else "small:")+item.key
    fun get(item:Media,large:Boolean=false):Bitmap? = images.get(id(item,large))
    suspend fun read(resolver:ContentResolver,item:Media,large:Boolean):Bitmap? {
        val key = id(item,large)
        images.get(key)?.let { return it }
        return withContext(if (large) photos else thumbs) {
            images.get(key)?.let { return@withContext it }
            try {
                val bitmap = if (!large) resolver.loadThumbnail(item.uri,Size(448,448),null)
                else ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,item.uri)) { d,info,_ ->
                    d.setTargetSampleSize(decodeSample(maxOf(info.size.width,info.size.height),2560))
                }
                ensureActive()
                images.put(key,bitmap)
                bitmap
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { null }
        }
    }
}

internal val LocalFrames = staticCompositionLocalOf<Frames> { error("Missing gallery cache") }

@Composable internal fun Preload(items:List<Media>, index:Int) {
    val frames = LocalFrames.current
    val resolver = LocalContext.current.contentResolver
    for (i in adjacent(index,items.size)) {
        val next = items[i]
        key(next.key) {
            LaunchedEffect(frames) { frames.read(resolver,next,false) }
            if (kotlin.math.abs(i-index)==1 && !next.video) {
                LaunchedEffect(frames) {
                    delay(130)
                    frames.read(resolver,next,true)
                }
            }
        }
    }
}
