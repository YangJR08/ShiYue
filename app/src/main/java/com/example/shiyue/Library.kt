package com.example.shiyue

import android.Manifest.permission.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns as M
import androidx.activity.result.IntentSenderRequest
import java.time.Instant
import java.time.ZoneId

internal fun permissions() = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
    else -> arrayOf(READ_EXTERNAL_STORAGE)
}
internal fun Context.scopeMask() = permissions().mapIndexed { index, key ->
    if (checkSelfPermission(key) == PackageManager.PERMISSION_GRANTED) 1 shl index else 0
}.sum()
internal fun completeScope(mask: Int) = if (Build.VERSION.SDK_INT < 33) mask == 1 else mask and 3 == 3

internal fun dateKey(taken: Long, added: Long, modified: Long, zone: ZoneId): String {
    val time = mediaMillis(taken,added,modified).takeIf { it>0 }
    return time?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() } ?: "日期待核对"
}

internal data class Media(
    val row: LocalRow, val video: Boolean, val date: String, val album: String,
    val name: String, val duration: Long, val version: String, val trashTime:TrashTime?=null,
    val sortMillis:Long=0L, val identityMonth:String=date.take(7)
) {
    val month = date.take(7)
    val key = listOf(row.volume, video, row.id, row.added, row.modified, row.size, version, identityMonth).joinToString(":")
    val uri: Uri get() = ContentUris.withAppendedId(if (video)
        MediaStore.Video.Media.getContentUri(row.volume) else MediaStore.Images.Media.getContentUri(row.volume), row.id)
}

internal fun eligibleMonths(months: Set<String>, done: Set<String>, current: String): List<String> {
    val choices = (months - done).toList()
    return if (choices.size > 1) choices - current else choices
}

internal class Library(private val context: Context) {
    val index=CaptureIndex(context)
    private val resolver = context.contentResolver
    private val times=context.getSharedPreferences("trash_times",Context.MODE_PRIVATE)

    fun scan(mask: Int, trashOnly:Boolean=false): List<Media> {
        check(mask != 0 && mask == context.scopeMask())
        val versions = mutableMapOf<String,String>()
        val zone = ZoneId.systemDefault()
        val timesByKey=index.snapshot(zone)
        val rows = ArrayList<Media>()
        val now=Instant.now().epochSecond
        for (video in listOf(false,true)) {
            if (Build.VERSION.SDK_INT >= 33 && mask and 4 == 0 && mask and (if (video) 2 else 1) == 0) continue
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val columns = arrayOf(M._ID,M.VOLUME_NAME,M.GENERATION_ADDED,M.GENERATION_MODIFIED,M.SIZE,
                M.MIME_TYPE,M.DATE_TAKEN,M.DATE_ADDED,M.DATE_MODIFIED,M.RELATIVE_PATH,M.BUCKET_DISPLAY_NAME)
            val args=Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,if(trashOnly) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE)
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "is_pending=0 AND is_trashed=" + (if(trashOnly) "1" else "0") + " AND _size>0")
            }
            val projection=if(video) columns+M.DURATION else columns
            checkNotNull(resolver.query(base,if(trashOnly) projection+M.DATE_EXPIRES else projection,args,null)).use { c ->
                val expiry=c.getColumnIndex(M.DATE_EXPIRES)
                while (c.moveToNext()) {
                    val vol = c.getString(1) ?: continue
                    val row = LocalRow(c.getLong(0),vol,c.getLong(2),c.getLong(3),c.getLong(4),c.getString(5) ?: continue,0,if(trashOnly) 1 else 0)
                    val date = dateKey(c.getLong(6),c.getLong(7),c.getLong(8),zone)
                    val version = versions.getOrPut(vol) { checkNotNull(MediaStore.getVersion(context, vol)) }
                    val media=Media(row,video,date,"$vol/${c.getString(9).orEmpty()}",
                        c.getString(10) ?: "其他", if (video) (c.getLong(11)+999)/1000 else 0, version,
                        sortMillis=mediaMillis(c.getLong(6),c.getLong(7),c.getLong(8)))
                    rows.add(if(!trashOnly) media.corrected(timesByKey[media.key],zone) else media.copy(trashTime=trashTime(
                        times.getLong(media.trashToken(),0L),if(expiry<0 || c.isNull(expiry)) 0L else c.getLong(expiry),now)))
                }
            }
        }
        check(context.scopeMask() == mask)
        if(trashOnly) return rows.sortedWith(recentTrashFirst)
        return rows.sortedWith(captureOrder)
    }

    fun prepareRestore(item:Media,mask:Int): IntentSenderRequest {
        check(item.row.trashed==1 && item.row.copy(trashed=0).matches(item.row.id,item.video))
        check(scan(mask,trashOnly=true).any { it.key==item.key && it.row==item.row })
        check(context.scopeMask()==mask && trashed(item))
        return IntentSenderRequest.Builder(MediaStore.createTrashRequest(resolver,listOf(item.uri),false)).build()
    }

    suspend fun prepare(items: List<Media>, mask: Int): IntentSenderRequest {
        require(items.size in 1..2000 && items.map { it.uri }.distinct().size == items.size)
        for (item in items) {
            check(context.scopeMask() == mask && item.row.matches(item.row.id, item.video))
            check(MediaStore.getVersion(context,item.row.volume) == item.version)
            check(context.inspectLocal(item.uri,item.video).row == item.row)
        }
        return IntentSenderRequest.Builder(MediaStore.createTrashRequest(resolver,items.map { it.uri },true)).build()
    }

    // A missing or inaccessible row is never a success.
    fun confirmedTrash(items:List<Media>):Set<String> {
        val now=Instant.now().epochSecond
        val edit=times.edit()
        for((key,value) in times.all) if(value is Long && value<now-90L*86400) edit.remove(key)
        val verified=mutableSetOf<String>()
        for(item in items) if(trashed(item) { generation ->
            if(generation>0) edit.putLong(item.trashToken(generation),now)
        }) verified.add(item.key)
        edit.apply()
        return verified
    }

    private fun trashed(item: Media,record:(Long)->Unit={}): Boolean = runCatching {
        val args = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
        resolver.query(item.uri,arrayOf(M.IS_TRASHED,M.GENERATION_ADDED,M.SIZE,M.GENERATION_MODIFIED),args,null)?.use {
            val verified=it.count == 1 && it.moveToFirst() && it.getInt(0)==1 &&
                it.getLong(1)==item.row.added && it.getLong(2)==item.row.size &&
                MediaStore.getVersion(context,item.row.volume)==item.version
            if(verified) record(it.getLong(3))
            verified
        } == true
    }.getOrDefault(false)
}
