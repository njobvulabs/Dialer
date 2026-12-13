package com.example.util

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class MuxResult(val audioIncluded: Boolean)

object MediaRemuxer {
    private const val MIN_BUFFER_BYTES = 4 * 1024 * 1024

    fun mux(video: File, audio: File?, output: File): MuxResult {
        if (output.exists()) output.delete()
        val hasAudioFile = audio != null && audio.exists() && audio.length() > 0L
        if (!hasAudioFile) {
            copyVideo(video, output)
            return MuxResult(audioIncluded = false)
        }
        return try {
            remux(video, audio!!, output)
            MuxResult(audioIncluded = true)
        } catch (_: Throwable) {
            runCatching { if (output.exists()) output.delete() }
            copyVideo(video, output)
            MuxResult(audioIncluded = false)
        }
    }

    private fun remux(video: File, audio: File, output: File) {
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val videoExtractor = MediaExtractor().apply { setDataSource(video.absolutePath) }
        var audioExtractor: MediaExtractor? = null
        var muxerStarted = false
        var stopped = false
        try {
            val videoTrack = firstTrack(videoExtractor, "video/")
                ?: error("Recorded video has no video track")
            val videoFormat = videoExtractor.getTrackFormat(videoTrack)
            val videoIndex = muxer.addTrack(videoFormat)

            var audioTrack = -1
            var audioIndex = -1
            runCatching {
                val extractor = MediaExtractor().apply { setDataSource(audio.absolutePath) }
                val track = firstTrack(extractor, "audio/")
                if (track != null) {
                    val index = muxer.addTrack(extractor.getTrackFormat(track))
                    audioExtractor = extractor
                    audioTrack = track
                    audioIndex = index
                } else {
                    extractor.release()
                }
            }.onFailure {
                audioExtractor?.release()
                audioExtractor = null
            }

            muxer.start()
            muxerStarted = true
            copyTrack(videoExtractor, videoTrack, videoFormat, muxer, videoIndex)
            val extractor = audioExtractor
            if (extractor != null && audioTrack >= 0 && audioIndex >= 0) {
                copyTrack(
                    extractor,
                    audioTrack,
                    extractor.getTrackFormat(audioTrack),
                    muxer,
                    audioIndex
                )
            }
            muxer.stop()
            stopped = true
        } finally {
            if (muxerStarted && !stopped) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            runCatching { videoExtractor.release() }
            audioExtractor?.let { runCatching { it.release() } }
        }
    }

    private fun copyVideo(video: File, output: File) {
        if (output.exists()) output.delete()
        video.copyTo(output, overwrite = true)
        if (!output.exists() || output.length() <= 0L) {
            error("Could not save recorded video")
        }
    }

    private fun firstTrack(extractor: MediaExtractor, prefix: String): Int? =
        (0 until extractor.trackCount).firstOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
        }

    private fun copyTrack(
        extractor: MediaExtractor,
        track: Int,
        format: MediaFormat,
        muxer: MediaMuxer,
        outputTrack: Int
    ) {
        extractor.selectTrack(track)
        var buffer = newBuffer(format)
        val info = MediaCodec.BufferInfo()
        while (true) {
            buffer.clear()
            var sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            if (sampleSize > buffer.capacity()) {
                buffer = ByteBuffer.allocateDirect(sampleSize).order(ByteOrder.nativeOrder())
                sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
            }
            info.set(0, sampleSize, extractor.sampleTime, extractor.sampleFlags)
            muxer.writeSampleData(outputTrack, buffer, info)
            if (!extractor.advance()) break
        }
        extractor.unselectTrack(track)
    }

    private fun newBuffer(format: MediaFormat): ByteBuffer {
        val declared = runCatching {
            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            } else {
                0
            }
        }.getOrDefault(0)
        val size = maxOf(declared, MIN_BUFFER_BYTES)
        return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
    }
}
