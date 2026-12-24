package com.example.shiyue

import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import kotlinx.coroutines.*

internal data class Counts(val photos: Int, val videos: Int) {
    val exact get() = photos == 1 && videos == 1
    val label get() = "照片 $photos，视频 $videos"
}

internal enum class PairScope { CURRENT, LATEST, STOP }

internal fun chooseScope(current: Counts, latest: Counts?): PairScope = when {
    current.exact -> PairScope.CURRENT
    current.photos > 0 && current.videos > 0 && latest?.exact == true -> PairScope.LATEST
    else -> PairScope.STOP
}

internal class PairCountError(val hint: String) : Exception()

@RequiresApi(35)
internal fun queryArgs(latest: Boolean) = Bundle().apply {
    if (latest) putBoolean(MediaStore.QUERY_ARG_LATEST_SELECTION_ONLY, true)
}

internal class GrantCounts(val current: Counts, val latest: Counts?) {
    val scope = chooseScope(current, latest)
    val label get() = "当前可见：${current.label}。最近选择：${latest?.label ?: "无法读取"}。"
    val hint get() = when (scope) {
        PairScope.STOP -> label + "请在部分授权中只保留一张测试照片和一个测试视频。"
        PairScope.CURRENT -> label + "可直接只读核对。"
        PairScope.LATEST -> label + "只核对最近选中的一对。"
    }
}

@RequiresApi(35)
internal suspend fun Context.grantCounts(): GrantCounts = withContext(Dispatchers.IO) {
    suspend fun count(video: Boolean, latest: Boolean): Int {
        currentCoroutineContext().ensureActive()
        if (currentAccess() != Access.SELECTED) throw SecurityException()
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                   else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return checkNotNull(contentResolver.query(base, arrayOf(MediaStore.MediaColumns._ID),
            queryArgs(latest), null)).use { it.count }
    }
    val current = Counts(count(false, false), count(true, false))
    val latest = try {
        Counts(count(false, true), count(true, true))
    } catch (e: CancellationException) { throw e }
    catch (e: SecurityException) { throw e }
    catch (_: Exception) { null }
    if (currentAccess() != Access.SELECTED) throw SecurityException()
    GrantCounts(current, latest)
}
