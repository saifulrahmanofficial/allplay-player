package com.allplay.player

import android.net.Uri

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val folder: String,
    val path: String,
    val dateAddedSec: Long
) {
    val resolution: String
        get() = if (width > 0 && height > 0) "$width x $height" else ""
}

data class AudioItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val folder: String,
    val path: String
)

data class FolderInfo(
    val name: String,
    val videoCount: Int,
    val totalSizeBytes: Long
)
