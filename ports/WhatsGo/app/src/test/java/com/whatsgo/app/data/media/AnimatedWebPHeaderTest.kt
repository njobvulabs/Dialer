package com.whatsgo.app.data.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedWebPHeaderTest {
    private fun header(chunk: String, flags: Int): ByteArray =
        "RIFF".toByteArray() + ByteArray(4) + "WEBP".toByteArray() + chunk.toByteArray() + ByteArray(4) +
            byteArrayOf(flags.toByte()) + ByteArray(11)

    @Test fun animationFlagIsRead() {
        assertTrue(isAnimatedWebPHeader(header("VP8X", 0x02)))
        assertTrue(isAnimatedWebPHeader(header("VP8X", 0x12)))
    }

    @Test fun stillAndShortFilesAreNotAnimated() {
        assertFalse(isAnimatedWebPHeader(header("VP8X", 0x10)))
        assertFalse(isAnimatedWebPHeader(header("VP8 ", 0x02)))
        assertFalse(isAnimatedWebPHeader(ByteArray(10)))
    }
}
