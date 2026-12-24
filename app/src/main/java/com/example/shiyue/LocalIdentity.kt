package com.example.shiyue

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns as M
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class LocalRow(
    val id: Long, val volume: String, val added: Long, val modified: Long,
    val size: Long, val mime: String, val pending: Int, val trashed: Int
) {
    fun matches(expectedId: Long, video: Boolean) =
        id > 0 && id == expectedId && volume.isNotBlank() && added > 0 &&
            modified >= added && size > 0 && acceptsType(mime, video) &&
            pending == 0 && trashed == 0
}

internal class PreviewItem(
    val bitmap: Bitmap, val source: Uri, val video: Boolean, val check: LocalCheck
)

internal class LocalCheck(val label: String, val row: LocalRow? = null)

internal fun compareRows(before: LocalRow?, after: LocalRow?): String = when {
    before == null -> "初次未核实，请重新选样"
    after == null -> "无法复核，请重新选样"
    before != after -> "记录发生变化，请重新选样"
    else -> "两次读取一致"
}

internal fun pathIssue(parts: List<String>, video: Boolean): String? {
    val expected = if (video) "video" else "images"
    return when {
        parts.firstOrNull() in setOf("picker", "picker_get_content") -> "选择器临时条目，仅预览"
        parts.size == 3 && parts[1] == "file" -> null
        parts.size == 4 && parts[1] == expected && parts[2] == "media" -> null
        parts.size == 4 && parts[1] in setOf("images", "video") -> "媒体集合类型不匹配"
        else -> "非标准媒体路径，仅预览"
    }
}

// Never extract IDs from picker paths. Only inspect a direct or officially mapped item.
internal suspend fun Context.inspectLocal(source: Uri, video: Boolean): LocalCheck =
    withContext(Dispatchers.IO) {
        var stage = "来源检查"
        fun status(label: String, row: LocalRow? = null) = LocalCheck("$stage · $label", row)
        try {
            val document = DocumentsContract.isDocumentUri(this@inspectLocal, source)
            val item = if (document) {
                stage = "文档转换"

                MediaStore.getMediaUri(this@inspectLocal, source)
                    ?: return@withContext status("文档无法映射到本机媒体库")
            } else source
            stage = if (document) "文档已转换" else "直接返回"
            if (item.scheme != "content" || item.authority != MediaStore.AUTHORITY) {
                return@withContext status("非系统媒体库来源，仅预览")
            }
            val parts = item.pathSegments
            pathIssue(parts, video)?.let { return@withContext status(it) }
            if (item.fragment != null || (!document && item.query != null)) {
                return@withContext status("附带未核实参数，仅预览")
            }
            // Preserve the exact URI produced by getMediaUri, including any query parameters.
            if (item.query != null) stage = "文档已转换（含参数）"
            val id = parts.last().toLongOrNull()
                ?: return@withContext status("条目标识不可用")
            val columns = arrayOf(M._ID, M.VOLUME_NAME, M.GENERATION_ADDED,
                M.GENERATION_MODIFIED, M.SIZE, M.MIME_TYPE, M.IS_PENDING, M.IS_TRASHED)
            val row = contentResolver.query(item, columns, null, null, null)?.use { c ->
                if (c.count != 1 || !c.moveToFirst()) return@use null
                fun value(name: String): String {
                    val index = c.getColumnIndexOrThrow(name)
                    require(!c.isNull(index))
                    return c.getString(index)
                }
                LocalRow(value(M._ID).toLong(), value(M.VOLUME_NAME),
                    value(M.GENERATION_ADDED).toLong(), value(M.GENERATION_MODIFIED).toLong(),
                    value(M.SIZE).toLong(), value(M.MIME_TYPE),
                    value(M.IS_PENDING).toInt(), value(M.IS_TRASHED).toInt())
            }
            when {
                row == null -> status("本机记录不可见或不唯一")
                !row.matches(id, video) -> status("媒体类型、身份或状态不符合要求")
                parts.first() != "external" && parts.first() != row.volume ->
                    status("存储卷不一致")
                else -> status("初次已读到本机记录", row)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            status("本机记录读取未获授权")
        } catch (_: Exception) {
            status("无法读取完整本机记录")
        }
    }
