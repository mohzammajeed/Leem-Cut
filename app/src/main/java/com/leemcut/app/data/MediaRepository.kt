package com.leemcut.app.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceMediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val durationMs: Long,
    val dateAddedSec: Long
)

class MediaRepository(private val context: Context) {

    suspend fun loadAllMedia(limit: Int = Int.MAX_VALUE): List<DeviceMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<DeviceMediaItem>()
        items.addAll(queryVideos(limit / 2))
        items.addAll(queryImages(limit / 2))
        items.sortedByDescending { it.dateAddedSec }
    }

    private fun queryVideos(limit: Int): List<DeviceMediaItem> {
        val list = mutableListOf<DeviceMediaItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_ADDED
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                while (cursor.moveToNext() && list.size < limit) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    list.add(
                        DeviceMediaItem(
                            id = id,
                            uri = uri,
                            name = cursor.getString(nameCol) ?: "Video",
                            isVideo = true,
                            durationMs = cursor.getLong(durCol).coerceAtLeast(1000L),
                            dateAddedSec = cursor.getLong(dateCol)
                        )
                    )
                }
            }
        }
        return list
    }

    private fun queryImages(limit: Int): List<DeviceMediaItem> {
        val list = mutableListOf<DeviceMediaItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                while (cursor.moveToNext() && list.size < limit) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    list.add(
                        DeviceMediaItem(
                            id = id,
                            uri = uri,
                            name = cursor.getString(nameCol) ?: "Photo",
                            isVideo = false,
                            durationMs = 3000L,
                            dateAddedSec = cursor.getLong(dateCol)
                        )
                    )
                }
            }
        }
        return list
    }

    suspend fun loadThumbnail(item: DeviceMediaItem): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(item.uri, Size(320, 320), null)
            } else {
                if (item.isVideo) {
                    MediaStore.Video.Thumbnails.getThumbnail(
                        context.contentResolver,
                        item.id,
                        MediaStore.Video.Thumbnails.MINI_KIND,
                        null
                    )
                } else {
                    MediaStore.Images.Thumbnails.getThumbnail(
                        context.contentResolver,
                        item.id,
                        MediaStore.Images.Thumbnails.MINI_KIND,
                        null
                    )
                }
            }
        }.getOrNull()
    }

    /** Loads a photo no larger than needed for the preview, the right way up. */
    suspend fun loadImagePreview(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val max = 2048
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > max) {
                        decoder.setTargetSize(
                            (info.size.width * max / longest).coerceAtLeast(1),
                            (info.size.height * max / longest).coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > max) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            }
        }.getOrNull()
    }

    suspend fun readDurationMs(uri: Uri, fallbackMs: Long = 5000L): Long = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            retriever.release()
            dur?.coerceAtLeast(1000L) ?: fallbackMs
        }.getOrDefault(fallbackMs)
    }

    fun isVideoUri(uri: Uri): Boolean {
        val mime = context.contentResolver.getType(uri).orEmpty()
        return mime.startsWith("video/")
    }
}
