package com.whatsgo2.app.core.call

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Bundle

/** H.264 encoder for the camera picture: upright frames in, Annex-B access units out. */
internal class H264Encoder(
    val w: Int,
    val h: Int,
    private val fps: Int,
    bitrate: Int,
    private val sink: (ByteArray, Long) -> Unit
) {
    private val codec: MediaCodec = MediaCodec.createEncoderByType("video/avc")
    private val info = MediaCodec.BufferInfo()
    private var config: ByteArray? = null
    private var lastPtsUs = 0L

    init {
        val caps = codec.codecInfo.getCapabilitiesForType("video/avc")
        val f = MediaFormat.createVideoFormat("video/avc", w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            setInteger("prepend-sps-pps-to-idr-frames", 1)
            // a steady rate keeps the picture from collapsing to grey blocks when a scene changes
            if (caps.encoderCapabilities?.isBitrateModeSupported(
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) == true) {
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
            }
            // say how the colours are stored, so the other side decodes them the way they were made
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT601_PAL)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        }
        codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    @Synchronized
    fun encode(
        src: Array<YuvPlane>, srcWidth: Int, srcHeight: Int, rotationDegrees: Int,
        converter: YuvConverter, ptsUs: Long
    ) {
        val i = codec.dequeueInputBuffer(0)
        if (i < 0) { drain(); return }
        val dst = codec.getInputImage(i)
        if (dst == null) { codec.queueInputBuffer(i, 0, 0, ptsUs, 0); return }
        converter.convert(
            src = src, width = srcWidth, height = srcHeight, rotationDegrees = rotationDegrees,
            dst = Array(3) { YuvPlane(dst.planes[it].buffer, dst.planes[it].rowStride, dst.planes[it].pixelStride) }
        )
        codec.queueInputBuffer(i, 0, w * h * 3 / 2, ptsUs, 0)
        drain()
    }

    private fun drain() {
        while (true) {
            val o = codec.dequeueOutputBuffer(info, 0)
            if (o == MediaCodec.INFO_TRY_AGAIN_LATER) break
            if (o < 0) continue
            val buf = codec.getOutputBuffer(o)
            if (buf != null && info.size > 0) {
                buf.position(info.offset); buf.limit(info.offset + info.size)
                val bytes = ByteArray(info.size).also { buf.get(it) }
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                    config = bytes
                } else {
                    val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                    val cfg = config
                    val au = if (key && cfg != null && !CallVideoBridge.hasNal(bytes, 7)) cfg + bytes else bytes
                    val dur = if (lastPtsUs == 0L) 1000L / fps
                    else ((info.presentationTimeUs - lastPtsUs) / 1000).coerceIn(10, 200)
                    lastPtsUs = info.presentationTimeUs
                    sink(au, dur)
                }
            }
            codec.releaseOutputBuffer(o, false)
        }
    }

    fun requestKeyFrame() {
        runCatching {
            codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        }
    }

    @Synchronized
    fun release() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
    }
}
