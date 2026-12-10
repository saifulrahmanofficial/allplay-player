package com.allplay.player

import android.content.Context
import android.net.Uri
import java.io.File

data class PrivateVideo(
    val file: File,
    val title: String,
    val sizeBytes: Long
)

/**
 * Private section storage: copies of videos inside the app's internal
 * files directory. The original in the gallery is NOT touched or deleted;
 * only the copy inside Smart Player is private and PIN-gated.
 */
object PrivateStore {

    fun privateDir(context: Context): File {
        val dir = File(context.filesDir, "private_videos")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun list(context: Context): List<PrivateVideo> {
        val files = privateDir(context).listFiles() ?: return emptyList()
        return files
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .map { PrivateVideo(it, it.nameWithoutExtension, it.length()) }
    }

    /** Copies the video at [uri] into the private directory. Returns the copy. */
    fun copyIn(context: Context, uri: Uri, displayName: String): File? {
        val safeName = displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        var target = File(privateDir(context), safeName)
        var n = 1
        while (target.exists()) {
            val base = safeName.substringBeforeLast('.', safeName)
            val ext = safeName.substringAfterLast('.', "")
            target = File(
                privateDir(context),
                if (ext.isEmpty()) "${base}_$n" else "${base}_$n.$ext"
            )
            n++
        }
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            AppLog.log("private", "copied in: ${target.name} (${target.length()} bytes)")
            target
        } catch (t: Throwable) {
            AppLog.log("private", "copy failed: ${t.message}")
            try {
                target.delete()
            } catch (ignored: Throwable) {
            }
            null
        }
    }

    fun delete(context: Context, video: PrivateVideo): Boolean {
        return try {
            video.file.delete()
        } catch (t: Throwable) {
            false
        }
    }
}
