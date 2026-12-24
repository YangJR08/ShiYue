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
    val time = listOf(taken, added * 1000, modified * 1000).firstOrNull { it in 1..253402214399999L }
    return time?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() } ?: "日期待核对"
}

internal data class Media(
    val row: LocalRow, val video: Boolean, val date: String, val album: String,
    val name: String, val duration: Long, val version: String
) {
    val month = date.take(7)
    val key = listOf(row.volume, video, row.id, row.added, row.modified, row.size, version, month).joinToString(":")
    val uri: Uri get() = ContentUris.withAppendedId(if (video)
        MediaStore.Video.Media.getContentUri(row.volume) else MediaStore.Images.Media.getContentUri(row.volume), row.id)
}

internal fun eligibleMonths(months: Set<String>, done: Set<String>, current: String): List<String> {
    val choices = (months - done).toList()
    return if (choices.size > 1) choices - current else choices
}

internal class Library(private val context: Context) {
    private val resolver = context.contentResolver
    fun scan(mask: Int): List<Media> {
        check(mask != 0 && mask == context.scopeMask())
        val versions = mutableMapOf<String,String>()
        val zone = ZoneId.systemDefault()
        val rows = ArrayList<Media>()
        for (video in listOf(false,true)) {
            if (Build.VERSION.SDK_INT >= 33 && mask and 4 == 0 && mask and (if (video) 2 else 1) == 0) continue
            val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val columns = arrayOf(M._ID,M.VOLUME_NAME,M.GENERATION_ADDED,M.GENERATION_MODIFIED,M.SIZE,
                M.MIME_TYPE,M.DATE_TAKEN,M.DATE_ADDED,M.DATE_MODIFIED,M.RELATIVE_PATH,M.BUCKET_DISPLAY_NAME)
            checkNotNull(resolver.query(base, if (video) columns + M.DURATION else columns,
                "is_pending=0 AND is_trashed=0 AND _size>0",null,null)).use { c ->
                while (c.moveToNext()) {
                    val vol = c.getString(1) ?: continue
                    val row = LocalRow(c.getLong(0),vol,c.getLong(2),c.getLong(3),c.getLong(4),c.getString(5) ?: continue,0,0)
                    val date = dateKey(c.getLong(6),c.getLong(7),c.getLong(8),zone)
                    val version = versions.getOrPut(vol) { checkNotNull(MediaStore.getVersion(context, vol)) }
                    rows.add(Media(row,video,date,"$vol/${c.getString(9).orEmpty()}",
                        c.getString(10) ?: "其他", if (video) (c.getLong(11)+999)/1000 else 0, version))
                }
            }
        }
        check(context.scopeMask() == mask)
        return rows.sortedWith(compareByDescending<Media>{ it.date }.thenByDescending { it.row.id }.thenBy { it.key })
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
    fun trashed(item: Media): Boolean = runCatching {
        val args = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
        resolver.query(item.uri,arrayOf(M.IS_TRASHED,M.GENERATION_ADDED,M.SIZE),args,null)?.use {
            it.count == 1 && it.moveToFirst() && it.getInt(0)==1 &&
                it.getLong(1)==item.row.added && it.getLong(2)==item.row.size &&
                MediaStore.getVersion(context,item.row.volume)==item.version
        } == true
    }.getOrDefault(false)
}
