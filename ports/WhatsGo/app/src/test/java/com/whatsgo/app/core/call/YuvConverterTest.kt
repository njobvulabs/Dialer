package com.whatsgo.app.core.call

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YuvConverterTest {
    /** A picture with its top-left quarter marked: bright, and tinted so the colour can be told apart. */
    private class Picture(val w: Int, val h: Int, interleaved: Boolean, pad: Int) {
        val y = YuvPlane(ByteBuffer.allocate((w + pad) * h), w + pad, 1)
        val u: YuvPlane
        val v: YuvPlane

        init {
            val cw = w / 2
            val ch = h / 2
            if (interleaved) {
                // NV12 style: one buffer, U at even bytes and V at odd bytes
                val shared = ByteBuffer.allocate((cw * 2 + pad) * ch)
                u = YuvPlane(shared.duplicate(), cw * 2 + pad, 2)
                v = YuvPlane(shared.duplicate().also { it.position(1) }.slice(), cw * 2 + pad, 2)
            } else {
                u = YuvPlane(ByteBuffer.allocate((cw + pad) * ch), cw + pad, 1)
                v = YuvPlane(ByteBuffer.allocate((cw + pad) * ch), cw + pad, 1)
            }
            for (py in 0 until h) for (px in 0 until w) {
                y.buffer.put(py * y.rowStride + px, if (px < w / 2 && py < h / 2) 250.toByte() else 20)
            }
            for (py in 0 until ch) for (px in 0 until cw) {
                val marked = px < cw / 2 && py < ch / 2
                u.buffer.put(py * u.rowStride + px * u.pixelStride, if (marked) 200.toByte() else 100)
                v.buffer.put(py * v.rowStride + px * v.pixelStride, if (marked) 60 else 150.toByte())
            }
        }

        val planes get() = arrayOf(y, u, v)
    }

    private fun run(rotation: Int, interleavedIn: Boolean, interleavedOut: Boolean, pad: Int): Picture {
        val src = Picture(32, 16, interleavedIn, pad)
        val (ow, oh) = YuvConverter().uprightSize(32, 16, rotation)
        val out = Picture(ow, oh, interleavedOut, pad)
        YuvConverter().convert(src.planes, 32, 16, rotation, out.planes)
        return out
    }

    private fun Picture.luma(px: Int, py: Int) = y.buffer.get(py * y.rowStride + px).toInt() and 0xff
    private fun Picture.u(px: Int, py: Int) = u.buffer.get(py * u.rowStride + px * u.pixelStride).toInt() and 0xff
    private fun Picture.v(px: Int, py: Int) = v.buffer.get(py * v.rowStride + px * v.pixelStride).toInt() and 0xff

    /** Where the marked quarter ended up: top-left is 0, top-right 1, bottom-left 2, bottom-right 3. */
    private fun Picture.markedCorner(): Int {
        val right = luma(w - 2, 1) > 128
        val bottom = luma(1, h - 2) > 128
        val topRight = luma(w - 2, 1) > 128
        val topLeft = luma(1, 1) > 128
        val bottomLeft = luma(1, h - 2) > 128
        val bottomRight = luma(w - 2, h - 2) > 128
        return when {
            topLeft -> 0
            topRight -> 1
            bottomLeft -> 2
            bottomRight -> 3
            else -> -1
        }.also { assertTrue("only one corner is marked", listOf(right, bottom).isNotEmpty()) }
    }

    @Test fun uprightShapeIsTallWhenTheFrameIsTurnedASideways() {
        assertEquals(32 to 16, YuvConverter().uprightSize(32, 16, 0))
        assertEquals(16 to 32, YuvConverter().uprightSize(32, 16, 90))
        assertEquals(32 to 16, YuvConverter().uprightSize(32, 16, 180))
        assertEquals(16 to 32, YuvConverter().uprightSize(32, 16, 270))
    }

    @Test fun oddSizesAreMadeEven() {
        assertEquals(30 to 16, YuvConverter().uprightSize(31, 17, 0))
    }

    @Test fun noTurnKeepsTheCorner() = assertEquals(0, run(0, false, false, 0).markedCorner())

    @Test fun turnedNinetyDegreesClockwiseTheTopLeftMovesToTheTopRight() =
        assertEquals(1, run(90, false, false, 0).markedCorner())

    @Test fun turnedHalfwayTheTopLeftMovesToTheBottomRight() =
        assertEquals(3, run(180, false, false, 0).markedCorner())

    @Test fun turnedTwoSeventyTheTopLeftMovesToTheBottomLeft() =
        assertEquals(2, run(270, false, false, 0).markedCorner())

    @Test fun coloursSurviveEveryTurnAndLayout() {
        for (rotation in listOf(0, 90, 180, 270)) for (inIl in listOf(false, true)) for (outIl in listOf(false, true)) {
            val out = run(rotation, inIl, outIl, pad = 8)
            val corner = out.markedCorner()
            val cx = if (corner == 1 || corner == 3) out.w / 2 - 2 else 1
            val cy = if (corner == 2 || corner == 3) out.h / 2 - 2 else 1
            val tag = "rotation=$rotation in=$inIl out=$outIl"
            assertEquals("U in marked area $tag", 200, out.u(cx, cy))
            assertEquals("V in marked area $tag", 60, out.v(cx, cy))
            val ox = if (corner == 1 || corner == 3) 1 else out.w / 2 - 2
            val oy = if (corner == 2 || corner == 3) 1 else out.h / 2 - 2
            assertEquals("U elsewhere $tag", 100, out.u(ox, oy))
            assertEquals("V elsewhere $tag", 150, out.v(ox, oy))
        }
    }

    @Test fun rowPaddingDoesNotShiftThePicture() {
        val out = run(90, false, false, pad = 16)
        assertEquals(250, out.luma(out.w - 2, 1))
        assertEquals(20, out.luma(1, 1))
    }
}
