package com.example.util

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File

object MediaRemuxer {
    fun mux(video: File, audio: File?, output: File) {
        if (output.exists()) output.delete()
val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val videoExtractor = MediaExtractor().apply { setDataSource(video.absolutePath) }
        var audioExtractor: MediaExtractor? = null
        var audioIndex = -1
        try {
            val videoTrack = firstTrack(videoExtractor, "video/")
                ?: error("Recorded video has no video track")
            val videoFormat = videoExtractor.getTrackFormat(videoTrack)
            val videoIndex = muxer.addTrack(videoFormat)

            if (audio != null && audio.exists() && audio.length() > 0) {
                audioExtractor = MediaExtractor().apply { setDataSource(audio.absolutePath) }
                firstTrack(audioExtractor, "audio/")?.let { track ->
                    audioIndex = muxer.addTrack(audioExtractor.getTrackFormat(track))
                }
            } else {
                audioIndex = -1
            }

            muxer.start()
            copyTrack(videoExtractor, videoTrack, muxer, videoIndex)
            audioExtractor?.let { extractor ->
                if (audioIndex >= 0) {
                    firstTrack(extractor, "audio/")?.let { track ->
                        copyTrack(extractor, track, muxer, audioIndex)
                    }
                }
            }
        } finally {
            muxer.stop()
            muxer.release()
            videoExtractor.release()
            audioExtractor?.let { it.release() }
        }
    }

    private fun firstTrack(extractor: MediaExtractor, prefix: String): Int? =
        (0 until extractor.trackCount).firstOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
        }

    private fun copyTrack(
        extractor: MediaExtractor,
        track: Int,
        muxer: MediaMuxer,
        outputTrack: Int
    ) {
        extractor.selectTrack(track)
        val buffer = java.nio.ByteBuffer.allocateDirect(256 * 1024).order(java.nio.ByteOrder.nativeOrder())
        val info = android.media.MediaCodec.BufferInfo()
        while (true) {
            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            val infoSize = info.apply { size = sampleSize }
            info.presentationTimeUs = extractor.sampleTime
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(outputTrack, buffer, info)
            if (!extractor.advance()) break
        }
        extractor.unselectTrack(track)
    }
}