package com.whatsgo.app.data.media

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerEditingTest {
    private fun little(value: Int, bytes: Int) = ByteArray(bytes) { (value ushr (8 * it)).toByte() }

    private fun chunk(id: String, body: ByteArray): ByteArray =
        id.toByteArray() + little(body.size, 4) + body + ByteArray(body.size % 2)

    private fun riff(vararg chunks: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("WEBP".toByteArray())
        chunks.forEach { body.write(it) }
        return "RIFF".toByteArray() + little(body.size(), 4) + body.toByteArray()
    }

    private fun canvas(width: Int, height: Int) =
        chunk("VP8X", byteArrayOf(0x02, 0, 0, 0) + little(width - 1, 3) + little(height - 1, 3))

    private fun frame(x: Int, y: Int, width: Int, height: Int, ms: Int, flags: Int, vararg images: ByteArray) = chunk(
        "ANMF",
        little(x / 2, 3) + little(y / 2, 3) + little(width - 1, 3) + little(height - 1, 3) +
            little(ms, 3) + byteArrayOf(flags.toByte()) + images.fold(ByteArray(0)) { all, image -> all + image }
    )

    private val picture = chunk("VP8 ", byteArrayOf(1, 2, 3))
    private val alpha = chunk("ALPH", byteArrayOf(4, 5))

    @Test
    fun readsTheFramesOfAnAnimation() {
        val data = riff(
            canvas(512, 256), chunk("ANIM", ByteArray(6)),
            frame(0, 0, 512, 256, 80, 0x02, picture),
            frame(4, 6, 100, 50, 0, 0x01, alpha, picture)
        )
        val animation = parseAnimatedWebp(data)!!
        assertEquals(512 to 256, animation.width to animation.height)
        val (first, second) = animation.frames
        assertEquals(80L, first.durationMs)
        assertFalse(first.blend)
        assertFalse(first.dispose)
        assertEquals(listOf(4, 6, 100, 50), listOf(second.x, second.y, second.width, second.height))
        // an untimed frame shows for a tenth of a second
        assertEquals(100L, second.durationMs)
        assertTrue(second.blend)
        assertTrue(second.dispose)
        assertEquals(180L, animation.durationMs)
        assertEquals(listOf(0, 0, 1, 1), listOf(0L, 79L, 80L, 999L).map(animation::frameAt))
        assertArrayEquals(riff(picture), first.still())
        // separate alpha needs the extended header
        val extended = chunk("VP8X", byteArrayOf(0x10, 0, 0, 0) + little(99, 3) + little(49, 3))
        assertArrayEquals(riff(extended, alpha, picture), second.still())
    }

    @Test
    fun refusesBrokenAnimations() {
        val good = frame(0, 0, 16, 16, 50, 0, picture)
        assertNull(parseAnimatedWebp(ByteArray(4)))
        assertNull(parseAnimatedWebp(riff(canvas(16, 16))))
        assertNull(parseAnimatedWebp(riff(good)))
        assertNull(parseAnimatedWebp(riff(canvas(8, 8), good)))
        assertNull(parseAnimatedWebp(riff(canvas(16, 16), frame(0, 0, 16, 16, 50, 0, alpha))))
        val whole = riff(canvas(16, 16), good)
        assertNull(parseAnimatedWebp(whole.copyOf(whole.size - 6)))
    }

    @Test
    fun repeatedAnimationFramesAreJoined() {
        val frames = animationFrames(listOf(500L, 100L, 400L), MediaClip(0, 1_000), 10)
        assertEquals(listOf(0L to 500L, 500L to 100L, 600L to 400L), frames.map { it.timeMs to it.durationMs })
        val cut = animationFrames(listOf(500L, 500L), MediaClip(300, 500), 10)
        assertEquals(listOf(200L, 300L), cut.map { it.durationMs })
    }

    @Test
    fun longClipsHoldALimitedNumberOfFrames() {
        val frames = stickerFrames(MediaClip(0, 10_000), 15)
        assertEquals(STICKER_FRAME_LIMIT, frames.size)
        assertEquals(10_000L, frames.sumOf { it.durationMs })
    }

    @Test
    fun editedStickersMayKeepTenSeconds() {
        assertEquals(MediaClip(0, 5_000), fitClip(0, 9_000, 12_000))
        assertEquals(MediaClip(0, 9_000), fitClip(0, 9_000, 12_000, EDITED_STICKER_CLIP_LIMIT_MS))
    }

    @Test
    fun cropFollowsThePictureWhenTurnedOrFlipped() {
        val crop = CropFrame(left = 0.125f, top = 0.25f, right = 0.5f, bottom = 0.75f)
        assertEquals(CropFrame(0.25f, 0.125f, 0.75f, 0.5f), turnedCrop(crop))
        assertEquals(CropFrame(0.5f, 0.25f, 0.875f, 0.75f), mirroredCrop(crop))
        assertEquals(crop, turnedCrop(turnedCrop(turnedCrop(turnedCrop(crop)))))
        assertEquals(crop, mirroredCrop(mirroredCrop(crop)))
    }

    @Test
    fun touchesFollowTurnedText() {
        fun hit(x: Float, y: Float, degrees: Float) = insideTurnedBox(x, y, 100f, 100f, 40f, 10f, degrees)
        assertTrue(hit(135f, 100f, 0f))
        assertFalse(hit(100f, 135f, 0f))
        assertTrue(hit(100f, 135f, 90f))
        assertFalse(hit(135f, 100f, 90f))
        assertTrue(hit(125f, 125f, 45f))
        assertFalse(hit(125f, 75f, 45f))
    }

    @Test
    fun anglesStayWithinHalfATurn() {
        assertEquals(-170f, normalDegrees(190f), 0.001f)
        assertEquals(170f, normalDegrees(-190f), 0.001f)
        assertEquals(10f, normalDegrees(730f), 0.001f)
    }
}
