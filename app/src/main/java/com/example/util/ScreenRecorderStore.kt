package com.example.util

import android.content.Context
import android.media.MediaMuxer
import android.media.MediaExtractor
import android.os.Environment
import androidx.core.content.FileProvider
import android.media.MediaFormat
import android.media.MediaCodec
import android.content.Intent
import java.io.File
import java.nio.ByteBuffer

object ScreenRecorderStore {
    const val RELATIVE_PATH = "Movies/NJ-Dialer/Screen Recordings"

    fun dir(context: Context): File {
        val fallback = File(context.filesDir, "Screen Recordings")
        return runCatching {
            val target = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "NJ-Dialer/Screen Recordings"
            )
            if (target.exists() || target.mkdirs()) target else fallback.also { runCatching { it.mkdirs() } }
        }.getOrDefault(fallback.also { runCatching { it.mkdirs() } })
    }

    fun list(context: Context): List<File> =
        dir(context).listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun open(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "video/mp4")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Open recording").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun delete(context: Context, file: File): Boolean =
        runCatching { RecycleBin.trash(context, file) != null }.getOrDefault(false)

    fun trim(context: Context, file: File, startMs: Long, endMs: Long): String {
        val outputFile = File(file.parent, "${
            file.name.removeSuffix(".mp4")
        }_trimmed.mp4")
        try {
            val extractor = MediaExtractor()
            extractor.setDataSource(file.absolutePath)

            // Find video track
            val videoTrackIndex = (0 until extractor.getTrackCount()).firstOrNull { i ->
                val format = extractor.getTrackFormat(i)
                format.getString(MediaFormat.KEY_MIME) == "video/mp4"
            } ?: run {
                outputFile.delete()
                return "No video track found"
            }

            extractor.selectTrack(videoTrackIndex)
            val extractorFormat = extractor.getTrackFormat(videoTrackIndex)

            val muxer = MediaMuxer(File(outputFile.parent).absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val outputTrackIndex = muxer.addTrack(extractorFormat)
            muxer.start()

            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val bufferSize = extractorFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            val buffer = ByteBuffer.allocate(bufferSize)
            val sampleInfo = MediaCodec.BufferInfo()

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val presentationTimeUs = extractor.getSampleTime()
                if (presentationTimeUs >= endMs * 1000) break

                sampleInfo.size = sampleSize
                sampleInfo.presentationTimeUs = presentationTimeUs
                sampleInfo.flags = extractor.getSampleFlags()
                sampleInfo.offset = 0

                muxer.writeSampleData(outputTrackIndex, buffer, sampleInfo)
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            extractor.release()

            if (!outputFile.exists() || outputFile.length() == 0L) {
                outputFile.delete()
                return "Trimmed file is empty"
            }

            return "Trimmed successfully to ${outputFile.absolutePath}"
        } catch (e: Exception) {
            outputFile.delete()
            return "Trim failed: ${e.message ?: "unknown error"}"
        }
    }
}