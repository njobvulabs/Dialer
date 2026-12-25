package com.whatsgo.app.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioFormatLabelTest {
    @Test
    fun prefersTheFileExtension() {
        assertEquals("FLAC", audioFormatLabel("Take 2.flac", "audio/mpeg"))
        assertEquals("M4A", audioFormatLabel("memo.m4a", null))
    }

    @Test
    fun fallsBackToTheMimeType() {
        assertEquals("MP3", audioFormatLabel(null, "audio/mpeg"))
        assertEquals("OGG", audioFormatLabel("audio", "audio/ogg; codecs=opus"))
        assertEquals("AAC", audioFormatLabel("Mr. Smith interview", "audio/aac"))
    }

    @Test
    fun saysNothingWhenUnknown() {
        assertNull(audioFormatLabel(null, null))
        assertNull(audioFormatLabel("notes", "application/octet-stream"))
    }
}
