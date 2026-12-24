package com.example.shiyue

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun acceptsType(type: String?, video: Boolean): Boolean =
    type?.startsWith(if (video) "video/" else "image/") == true

// Only decode the picker grant. Never convert it to a deletion target.
internal suspend fun ContentResolver.preview(uri: Uri, video: Boolean): Bitmap =
    withContext(Dispatchers.IO) {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        require(acceptsType(getType(uri), video))
        try {
            loadThumbnail(uri, Size(400, 400), null)
        } catch (e: SecurityException) {
            throw e
        } catch (_: Exception) {
            if (video) {
                requireNotNull(openFileDescriptor(uri, "r")).use { file ->
                    MediaMetadataRetriever().use { reader ->
                        reader.setDataSource(file.fileDescriptor)
                        requireNotNull(reader.getScaledFrameAtTime(
                            -1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 400, 400
                        ))
                    }
                }
            } else {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(this@preview, uri)) { decoder, info, _ ->
                    val scale = maxOf(info.size.width, info.size.height) / 400.0
                    if (scale > 1) decoder.setTargetSize(
                        (info.size.width / scale).toInt().coerceAtLeast(1),
                        (info.size.height / scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        }
    }
