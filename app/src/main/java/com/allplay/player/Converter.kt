package com.allplay.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer

/**
 * Video -> audio extraction with MediaExtractor + MediaMuxer. The audio
 * track is copied bit-for-bit (no re-encode) into an .m4a file placed in
 * Downloads/SmartPlayer.
 */
object Converter {

    data class Result(val ok: Boolean, val message: String, val outUri: Uri? = null)

    fun convert(context: Context, source: VideoItem, onProgress: (Int) -> Unit): Result {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var outUri: Uri? = null
        var outFile: File? = null
        try {
            extractor.setDataSource(context, source.uri, null)
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    audioFormat = f
                    break
                }
            }
            if (audioTrack < 0 || audioFormat == null) {
                return Result(false, "This video has no audio track to extract.")
            }
            extractor.selectTrack(audioTrack)

            val baseName = source.title.substringBeforeLast('.', source.title) + ".m4a"
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, baseName)
                    put(MediaStore.Downloads.MIME_TYPE, "audio/mp4")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/SmartPlayer"
                    )
                }
                outUri = context.contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                ) ?: return Result(false, "Could not create the output file.")
                val pfd = context.contentResolver.openFileDescriptor(outUri, "w")
                    ?: return Result(false, "Could not open the output file.")
                muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "SmartPlayer"
                )
                if (!dir.exists()) dir.mkdirs()
                outFile = File(dir, baseName)
                muxer = MediaMuxer(
                    outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                )
            }

            val outTrack = muxer.addTrack(audioFormat)
            muxer.start()
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            var lastProgress = -1
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = extractor.sampleTime
                info.flags = if (extractor.sampleFlags and
                    MediaExtractor.SAMPLE_FLAG_SYNC != 0
                ) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(outTrack, buffer, info)
                if (durationUs > 0) {
                    val pct = ((extractor.sampleTime * 100) / durationUs).toInt()
                        .coerceIn(0, 100)
                    if (pct != lastProgress) {
                        lastProgress = pct
                        onProgress(pct)
                    }
                }
                extractor.advance()
            }
            muxer.stop()
            onProgress(100)
            AppLog.log("convert", "extracted audio to $baseName")
            val finalUri = outUri ?: Uri.fromFile(outFile)
            return Result(true, "Saved to Downloads/SmartPlayer/$baseName", finalUri)
        } catch (t: Throwable) {
            AppLog.log("convert", "failed: ${t.message}")
            return Result(false, "Conversion failed: ${t.message}")
        } finally {
            try {
                muxer?.release()
            } catch (t: Throwable) {
            }
            extractor.release()
        }
    }
}
