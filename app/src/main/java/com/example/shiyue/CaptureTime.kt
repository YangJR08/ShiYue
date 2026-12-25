package com.example.shiyue

import android.content.ContentResolver
import android.content.Context
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.util.AtomicFile
import kotlinx.coroutines.*
import java.io.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

private val photoFormat = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val movieFormat = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

internal fun mediaMillis(taken:Long, added:Long, modified:Long):Long = when {
    taken in 1..253402214399999L -> taken
    added in 1..253402214399L -> added * 1000
    modified in 1..253402214399L -> modified * 1000
    else -> 0
}

internal fun originalMillis(raw:String?, zone:ZoneId, video:Boolean=false,
                            offset:String?=null, fraction:String?=null):Long? {
    val value=raw?.trim() ?: return null
    return runCatching {
        val n=if(video) 15 else 19
        val date=LocalDateTime.parse(value.take(n),if(video) movieFormat else photoFormat)
        val suffix=value.drop(n)
        val digits=if(video) suffix.removePrefix(".").takeWhile { it.isDigit() } else fraction.orEmpty().trim()
        val millis=digits.take(3).padEnd(3,'0').toInt()
        val tz=if(video) suffix.dropWhile { it=='.' || it.isDigit() } else offset?.trim().orEmpty()
        val localZone=if(tz.isBlank()) zone else ZoneOffset.of(tz)
        date.atZone(localZone).toInstant().toEpochMilli()+millis
    }.getOrNull()?.takeIf { it in 1..253402214399999L }
}

internal fun Media.corrected(time:Long?,zone:ZoneId):Media {
    if(time==null || time<=0) return this
    val precise=if(time%1000==0L && time/1000==sortMillis/1000) sortMillis else time
    return copy(date=dateKey(precise,0,0,zone),sortMillis=precise)
}

internal val captureOrder = compareByDescending<Media>{it.sortMillis}
    .thenByDescending { it.row.id }.thenBy { it.key }

private fun ContentResolver.capture(item:Media, zone:ZoneId):Long {
    return openFileDescriptor(item.uri,"r")?.use { fd ->
        if(item.video) {
            val reader=MediaMetadataRetriever()
            try {
                reader.setDataSource(fd.fileDescriptor)
                originalMillis(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE),zone,true)
            } finally { reader.release() }
        } else {
            val exif=ExifInterface(fd.fileDescriptor)
            originalMillis(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),zone,
                offset=exif.getAttribute("OffsetTimeOriginal"),fraction=exif.getAttribute("SubSecTimeOriginal"))
                ?: originalMillis(exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED),zone,
                    offset=exif.getAttribute("OffsetTimeDigitized"),fraction=exif.getAttribute("SubSecTimeDigitized"))
        }
    } ?: 0L
}

// Only a refresh publishes a new snapshot. A running review always sees one ordering.
internal class CaptureIndex(private val context:Context) {
    private val file=AtomicFile(File(context.cacheDir,"capture-v1"))
    private var zoneId=""
    private var active=emptyMap<String,Long>()
    @Synchronized fun load(zone:ZoneId) {
        val result=HashMap<String,Long>()
        try {
            DataInputStream(file.openRead().buffered()).use { input ->
                if(input.readUTF()==zone.id) repeat(input.readInt()) { result[input.readUTF()]=input.readLong() }
            }
        } catch (_:IOException) { result.clear() }
        zoneId=zone.id
        active=result
    }
    @Synchronized fun snapshot(zone:ZoneId)=if(zone.id==zoneId) active else emptyMap()
    @Synchronized private fun save(zone:ZoneId,data:Map<String,Long>) {
        val stream=file.startWrite()
        try {
            val out=DataOutputStream(stream.buffered())
            out.writeUTF(zone.id)
            out.writeInt(data.size)
            for((key,time) in data) { out.writeUTF(key); out.writeLong(time) }
            out.flush()
            file.finishWrite(stream)
        } catch(e:Exception) { file.failWrite(stream); throw e }
    }
    suspend fun build(items:List<Media>,mask:Int,progress:(Int)->Unit):Int {
        val zone=ZoneId.systemDefault()
        val data=snapshot(zone).toMutableMap()
        if(completeScope(mask)) data.keys.retainAll(items.mapTo(hashSetOf()) { it.key })
        val missing=items.filterNot { it.key in data }
        var changes=0
        var checkpoint=data.size
        try {
            for((i,item) in missing.withIndex()) {
                currentCoroutineContext().ensureActive()
                if(i%64==0) {
                    check(context.scopeMask()==mask)
                    progress(items.size-missing.size+i)
                }
                val time=try { context.contentResolver.capture(item,zone) }
                    catch(e:SecurityException) { throw e }
                    catch(_:IOException) { continue }
                    catch(_:RuntimeException) { continue }
                data[item.key]=time
                if(item.corrected(time,zone).date!=item.date) changes++
                if(data.size-checkpoint>=2000) {
                    save(zone,data)
                    checkpoint=data.size
                }
            }
        } catch(e:CancellationException) {
            if(data.size>checkpoint && context.scopeMask()==mask) save(zone,data)
            throw e
        }
        check(context.scopeMask()==mask)
        if(missing.isNotEmpty() || data.size!=snapshot(zone).size) save(zone,data)
        return changes
    }
}
