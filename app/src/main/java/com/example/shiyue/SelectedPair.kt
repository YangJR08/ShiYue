package com.example.shiyue

import android.Manifest.permission.*
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri

import android.provider.MediaStore
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal enum class Access { NONE, FULL, SELECTED }

internal fun access(images: Boolean, videos: Boolean, selected: Boolean) = when {
    images || videos -> Access.FULL
    selected -> Access.SELECTED
    else -> Access.NONE
}

@RequiresApi(35)
internal fun Context.currentAccess(): Access {
    fun granted(key: String) = checkSelfPermission(key) == PackageManager.PERMISSION_GRANTED
    return access(granted(READ_MEDIA_IMAGES), granted(READ_MEDIA_VIDEO),
        granted(READ_MEDIA_VISUAL_USER_SELECTED))
}

internal fun validPair(photo: LocalRow?, video: LocalRow?): Boolean =
    photo != null && video != null && photo.matches(photo.id, false) &&
        video.matches(video.id, true) && (photo.volume != video.volume || photo.id != video.id)

@RequiresApi(35)
internal suspend fun Context.selectedPair(): List<PreviewItem> = withContext(Dispatchers.IO) {
    suspend fun guard() {
        currentCoroutineContext().ensureActive()
        if (currentAccess() != Access.SELECTED) throw SecurityException()
    }

    val counts = grantCounts()
    if (counts.scope == PairScope.STOP) throw PairCountError(counts.hint)
    suspend fun single(base: Uri): Uri {
        guard()
        val args = queryArgs(counts.scope == PairScope.LATEST)
        val key = MediaStore.MediaColumns._ID
        return checkNotNull(contentResolver.query(base, arrayOf(key), args, null)).use { c ->
            if (c.count != 1 || !c.moveToFirst()) throw PairCountError("授权集合已变化，请重新核对")
            val id = c.getLong(c.getColumnIndexOrThrow(key))
            require(id > 0)
            ContentUris.withAppendedId(base, id)
        }
    }

    suspend fun targets() = listOf(single(MediaStore.Images.Media.EXTERNAL_CONTENT_URI),
        single(MediaStore.Video.Media.EXTERNAL_CONTENT_URI))

    reviewSelection(
        permission = { currentAccess() },
        read = {
            targets().mapIndexed { index, uri ->
                guard()
                val video = index == 1
                Triple(uri, video, inspectLocal(uri, video))
            }
        },
        identity = { it.third.row },
        preview = { (uri, video, check) ->
            PreviewItem(contentResolver.preview(uri, video), uri, video, check)
        }
    )
}

// Keep previews private until the entire batch has passed a second identity check.
internal suspend fun <T, R> reviewSelection(
    permission: () -> Access,
    read: suspend () -> List<T>,
    identity: (T) -> LocalRow?,
    preview: suspend (T) -> R
): List<R> {
    suspend fun guard() {
        currentCoroutineContext().ensureActive()
        if (permission() != Access.SELECTED) throw SecurityException()
    }
    guard()
    val initial = read()
    val rows = initial.map(identity)
    check(rows.size == 2 && validPair(rows[0], rows[1]))
    val result = initial.map {
        guard()
        preview(it)
    }
    guard()
    check(read().map(identity) == rows)
    guard()
    return result
}
