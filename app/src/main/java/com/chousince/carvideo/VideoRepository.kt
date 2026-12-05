package com.chousince.carvideo

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

data class VideoItem(val uri: Uri, val title: String, val durationMs: Long)

/** Lists videos stored on the phone (camera, Downloads, Movies, etc.), newest first. */
object VideoRepository {
    fun load(ctx: Context, limit: Int): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
        )
        try {
            ctx.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection, null, null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (c.moveToNext() && result.size < limit) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol)?.takeIf { it.isNotBlank() } ?: "Video $id"
                    result += VideoItem(
                        ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                        name.substringBeforeLast('.'),
                        c.getLong(durCol)
                    )
                }
            }
        } catch (_: SecurityException) {
            // permission not granted yet
        }
        return result
    }

    fun formatDuration(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
