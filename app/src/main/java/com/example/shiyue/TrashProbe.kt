package com.example.shiyue

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore

import androidx.activity.result.IntentSenderRequest
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class PhotoReview(val target: LocalRow, val protectedVideo: LocalRow)

internal fun <R> singleRequest(
    reviewed: PhotoReview, current: PhotoReview, permission: Access,
    confirmed: Boolean, create: (Long) -> R
): R {
    check(confirmed && permission == Access.SELECTED)
    check(validPair(reviewed.target, reviewed.protectedVideo) && reviewed == current)
    return create(reviewed.target.id)
}

internal class ReviewPage(val review: PhotoReview, val previews: List<PreviewItem>)

@RequiresApi(35)
internal class TrashProbe(private val context: Context) {
    private val resolver = context.contentResolver
    private val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    private fun item(id: Long) = ContentUris.withAppendedId(base, id)

    private suspend fun guard() {
        currentCoroutineContext().ensureActive()
        if (context.currentAccess() != Access.SELECTED) throw SecurityException()
    }

    private fun snapshot(items: List<PreviewItem>): PhotoReview {
        check(items.size == 2 && !items[0].video && items[1].video)
        val photo = checkNotNull(items[0].check.row)
        val video = checkNotNull(items[1].check.row)
        check(validPair(photo, video) && items[0].source == item(photo.id))
        return PhotoReview(photo, video)
    }

    suspend fun review(): ReviewPage {
        val items = context.selectedPair()
        return ReviewPage(snapshot(items), items)
    }

    suspend fun prepare(review: PhotoReview, confirmed: Boolean) = withContext(Dispatchers.IO) {
        val current = snapshot(context.selectedPair())
        guard()
        singleRequest(review, current, context.currentAccess(), confirmed) { id ->
            val request = MediaStore.createTrashRequest(resolver, listOf(item(id)), true)
            IntentSenderRequest.Builder(request).build()
        }
    }
}

// Only a receipt is stored. An interrupted request stays UNKNOWN across restarts.
internal class OneTrial(private val context: Context) {
    private val prefs get() = context.getSharedPreferences("p0_single_f_01", Context.MODE_PRIVATE)
    private companion object { val lock = Any() }

    fun result(): Receipt? = synchronized(lock) {
        prefs.getString("result", null)?.let { value ->
            Receipt.entries.find { it.name == value } ?: Receipt.UNKNOWN
        }
    }

    // This commit must succeed before launch. KTX edit does not expose its Boolean result.
    @SuppressLint("UseKtx")
    fun reserve(): Boolean = synchronized(lock) {
        result() == null && prefs.edit().putString("result", Receipt.UNKNOWN.name).commit()
    }

    // Keep the terminal state durable before accepting any later callback.
    @SuppressLint("UseKtx", "ApplySharedPref")
    fun finish(outcome: Receipt) = synchronized(lock) {
        if (result() == Receipt.UNKNOWN) prefs.edit().putString("result", outcome.name).commit()
    }
}

enum class Receipt(val label: String) {
    CANCEL("系统返回取消，需核对三端无变化"),
    FAILED("启动系统请求失败"),
    OK("系统返回 OK，逐项结果和小米同步待核对"),
    UNKNOWN("结果未知，先核对三端，勿重复提交")
}

fun receipt(code: Int, launchFailed: Boolean) = when {
    launchFailed -> Receipt.FAILED
    code == -1 -> Receipt.OK
    code == 0 -> Receipt.CANCEL
    else -> Receipt.UNKNOWN
}
