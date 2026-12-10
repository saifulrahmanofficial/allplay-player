package com.allplay.player

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File

/**
 * Reads the device media library through MediaStore only. The merged
 * EXTERNAL_CONTENT_URI collections cover both internal storage and any
 * mounted SD card volume.
 */
object MediaStoreHelper {

    fun hasMediaPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 33) {
            android.Manifest.permission.READ_MEDIA_VIDEO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return context.checkSelfPermission(perm) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(
                android.Manifest.permission.READ_MEDIA_VIDEO,
                android.Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun queryVideos(context: Context): List<VideoItem> {
        val result = ArrayList<VideoItem>()
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DATE_ADDED
        )
        val sort = MediaStore.Video.Media.DATE_ADDED + " DESC"
        context.contentResolver.query(collection, projection, null, null, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeCol = c.getColumnIndex(MediaStore.Video.Media.SIZE)
            val wCol = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val hCol = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val dataCol = c.getColumnIndex(MediaStore.Video.Media.DATA)
            val dateCol = c.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val path = if (dataCol >= 0) c.getString(dataCol) ?: "" else ""
                result.add(
                    VideoItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        title = c.getString(nameCol) ?: "Video",
                        durationMs = if (durCol >= 0) c.getLong(durCol) else 0L,
                        sizeBytes = if (sizeCol >= 0) c.getLong(sizeCol) else 0L,
                        width = if (wCol >= 0) c.getInt(wCol) else 0,
                        height = if (hCol >= 0) c.getInt(hCol) else 0,
                        folder = folderName(path),
                        path = path,
                        dateAddedSec = if (dateCol >= 0) c.getLong(dateCol) else 0L
                    )
                )
            }
        }
        AppLog.log("media", "videos found: ${result.size}")
        return result
    }

    fun queryAudio(context: Context): List<AudioItem> {
        val result = ArrayList<AudioItem>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATA
        )
        val selection = MediaStore.Audio.Media.IS_MUSIC + " != 0"
        val sort = MediaStore.Audio.Media.DATE_ADDED + " DESC"
        context.contentResolver.query(collection, projection, selection, null, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleCol = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val durCol = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeCol = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val dataCol = c.getColumnIndex(MediaStore.Audio.Media.DATA)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val path = if (dataCol >= 0) c.getString(dataCol) ?: "" else ""
                val display = c.getString(nameCol) ?: "Audio"
                val title = if (titleCol >= 0) {
                    c.getString(titleCol)?.takeIf { it.isNotBlank() } ?: display
                } else display
                result.add(
                    AudioItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        title = title,
                        artist = if (artistCol >= 0) c.getString(artistCol) ?: "" else "",
                        album = if (albumCol >= 0) c.getString(albumCol) ?: "" else "",
                        durationMs = if (durCol >= 0) c.getLong(durCol) else 0L,
                        sizeBytes = if (sizeCol >= 0) c.getLong(sizeCol) else 0L,
                        folder = folderName(path),
                        path = path
                    )
                )
            }
        }
        AppLog.log("media", "audio tracks found: ${result.size}")
        return result
    }

    fun foldersFrom(videos: List<VideoItem>): List<FolderInfo> {
        val grouped = videos.groupBy { it.folder }
        return grouped.entries
            .map { (name, items) ->
                FolderInfo(name, items.size, items.sumOf { it.sizeBytes })
            }
            .sortedBy { it.name.lowercase() }
    }

    private fun folderName(path: String): String {
        if (path.isBlank()) return "Unknown"
        val parent = File(path).parentFile ?: return "Unknown"
        return parent.name ?: "Unknown"
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0) return "0:00"
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.size - 1) {
            value /= 1024
            unit++
        }
        return "%.1f %s".format(value, units[unit])
    }
}
