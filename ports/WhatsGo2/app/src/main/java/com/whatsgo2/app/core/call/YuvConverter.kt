package com.whatsgo2.app.core.call

import java.nio.ByteBuffer

/** One plane of a YUV 4:2:0 picture, laid out the way Android's Image planes are. */
internal class YuvPlane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int)

/**
 * Turns a camera frame into an upright picture for the video encoder.
 *
 * The camera hands over frames in the sensor's orientation (landscape on most phones) and says how
 * far to turn them to be upright. The call sends no rotation the other side honours, so the turn is
 * done here and the encoder gets an upright picture of the right shape: tall in portrait, wide in
 * landscape.
 */
internal class YuvConverter {
    private var row = ByteArray(0)
    private var luma = ByteArray(0)

    /** The size of the upright picture for a camera frame turned by [rotationDegrees]. */
    fun uprightSize(width: Int, height: Int, rotationDegrees: Int): Pair<Int, Int> {
        val w = width and 1.inv()
        val h = height and 1.inv()
        return if ((rotationDegrees / 90) % 2 == 0) w to h else h to w
    }

    /**
     * Copies the frame, [rotationDegrees] clockwise, into the three planes of [dst] (Y, U, V).
     * [dst] must be as large as [uprightSize] says. U and V may share one buffer when interleaved,
     * so each byte is written on its own, never as a block that would overwrite its neighbour.
     */
    fun convert(src: Array<YuvPlane>, width: Int, height: Int, rotationDegrees: Int, dst: Array<YuvPlane>) {
        val turns = (rotationDegrees / 90) and 3
        val srcW = width and 1.inv()
        val srcH = height and 1.inv()
        val (outW, outH) = uprightSize(width, height, rotationDegrees)

        copyLuma(src[0], srcW, srcH, turns, outW, outH, dst[0])
        for (p in 1..2) copyChroma(src[p], srcW / 2, srcH / 2, turns, outW / 2, outH / 2, dst[p])
    }

    private fun copyLuma(s: YuvPlane, srcW: Int, srcH: Int, turns: Int, outW: Int, outH: Int, d: YuvPlane) {
        val need = s.rowStride * (srcH - 1) + (srcW - 1) * s.pixelStride + 1
        if (luma.size < need) luma = ByteArray(need)
        val sb = s.buffer.duplicate()
        sb.clear()
        sb.get(luma, 0, minOf(need, sb.remaining()))
        if (row.size < outW) row = ByteArray(outW)
        val rowStart = d.rowStride
        for (y in 0 until outH) {
            for (x in 0 until outW) {
                val sx: Int
                val sy: Int
                when (turns) {
                    0 -> { sx = x; sy = y }
                    1 -> { sx = y; sy = srcH - 1 - x }
                    2 -> { sx = srcW - 1 - x; sy = srcH - 1 - y }
                    else -> { sx = srcW - 1 - y; sy = x }
                }
                row[x] = luma[sy * s.rowStride + sx * s.pixelStride]
            }
            writeRow(d, y * rowStart, row, outW)
        }
    }

    private fun copyChroma(s: YuvPlane, srcW: Int, srcH: Int, turns: Int, outW: Int, outH: Int, d: YuvPlane) {
        val sb = s.buffer
        for (y in 0 until outH) {
            for (x in 0 until outW) {
                val sx: Int
                val sy: Int
                when (turns) {
                    0 -> { sx = x; sy = y }
                    1 -> { sx = y; sy = srcH - 1 - x }
                    2 -> { sx = srcW - 1 - x; sy = srcH - 1 - y }
                    else -> { sx = srcW - 1 - y; sy = x }
                }
                val from = sy * s.rowStride + sx * s.pixelStride
                // a plane may end a byte early; a missing sample is neutral grey, not a crash
                val v = if (from < sb.limit()) sb.get(from) else NEUTRAL
                val to = y * d.rowStride + x * d.pixelStride
                if (to < d.buffer.limit()) d.buffer.put(to, v)
            }
        }
    }

    private fun writeRow(d: YuvPlane, offset: Int, bytes: ByteArray, count: Int) {
        val db = d.buffer
        if (d.pixelStride == 1) {
            db.position(offset)
            db.put(bytes, 0, minOf(count, db.remaining()))
        } else {
            for (x in 0 until count) {
                val at = offset + x * d.pixelStride
                if (at < db.limit()) db.put(at, bytes[x])
            }
        }
    }

    private companion object {
        const val NEUTRAL: Byte = 128.toByte()
    }
}
